package com.example.quality

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Offline computer-vision analyzer for microstock pre-flight checks.
 * Measures real sharpness (Laplacian variance), smooth-region noise, exposure clipping,
 * banding risk, resolution megapixels, and visual similarity (dHash + color histogram).
 */
object StockQualityAnalyzer {

    private const val ANALYSIS_MAX_SIDE = 320
    private const val THUMB_MAX_SIDE = 220
    private const val ZOOM_MAX_SIDE = 3072
    private const val HIST_BINS_PER_CHANNEL = 8
    private const val HIST_SIZE = HIST_BINS_PER_CHANNEL * 3 // R(8) + G(8) + B(8)

    fun analyzeSingleAsset(
        context: Context,
        uri: Uri,
        id: String
    ): Result<QcAssetReport> = runCatching {
        val displayName = queryDisplayName(context, uri)
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: "aset_$id"

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: error("Tidak dapat membuka file gambar.")

        val origW = bounds.outWidth
        val origH = bounds.outHeight
        if (origW <= 0 || origH <= 0) {
            error("Format gambar tidak terbaca.")
        }

        val working = decodeSampledBitmap(context, uri, ANALYSIS_MAX_SIDE, knownW = origW, knownH = origH)
            ?: error("Gagal mendekode gambar untuk analisis.")

        val pixels = IntArray(working.width * working.height)
        working.getPixels(pixels, 0, working.width, 0, 0, working.width, working.height)

        val metrics = computeMetricsFromArgb(
            argb = pixels,
            sampleWidth = working.width,
            sampleHeight = working.height,
            originalWidth = origW,
            originalHeight = origH
        )

        val thumbnail = createThumbnail(working, THUMB_MAX_SIDE)
        if (thumbnail !== working && !working.isRecycled) {
            working.recycle()
        }

        val (score, issues, baseVerdict) = evaluateQuality(metrics)
        QcAssetReport(
            id = id,
            uri = uri,
            displayName = displayName,
            thumbnail = thumbnail,
            metrics = metrics,
            qualityScore = score,
            issues = issues,
            verdict = baseVerdict
        )
    }

    fun decodeForZoomInspector(context: Context, uri: Uri): Result<Bitmap> = runCatching {
        decodeSampledBitmap(context, uri, ZOOM_MAX_SIDE)
            ?: error("Gagal memuat gambar resolusi tinggi.")
    }

    /**
     * Re-clusters an already-analyzed batch using the selected similarity threshold.
     * Pure in-memory operation so changing sensitivity is instant with zero image re-decode.
     */
    fun applySimilarityClustering(
        reports: List<QcAssetReport>,
        thresholdPercent: Int
    ): Pair<List<QcAssetReport>, List<QcCluster>> {
        val n = reports.size
        if (n == 0) return emptyList<QcAssetReport>() to emptyList()

        val parent = IntArray(n) { it }
        fun find(x: Int): Int {
            var cur = x
            while (parent[cur] != cur) {
                parent[cur] = parent[parent[cur]]
                cur = parent[cur]
            }
            return cur
        }
        fun union(a: Int, b: Int) {
            val ra = find(a)
            val rb = find(b)
            if (ra != rb) parent[rb] = ra
        }

        val bestSim = IntArray(n) { 0 }
        val bestPeer = arrayOfNulls<String>(n)
        // Cache pairwise similarity once so cluster max-similarity lookup doesn't recompute O(k²) work
        val simMatrix = IntArray(n * n)

        for (i in 0 until n) {
            val rowOff = i * n
            for (j in i + 1 until n) {
                val sim = computeSimilarityPercent(reports[i].metrics, reports[j].metrics)
                simMatrix[rowOff + j] = sim
                simMatrix[j * n + i] = sim
                if (sim > bestSim[i]) {
                    bestSim[i] = sim
                    bestPeer[i] = reports[j].displayName
                }
                if (sim > bestSim[j]) {
                    bestSim[j] = sim
                    bestPeer[j] = reports[i].displayName
                }
                if (sim >= thresholdPercent) {
                    union(i, j)
                }
            }
        }

        val groupedIndices = (0 until n).groupBy { find(it) }
        val clusters = mutableListOf<QcCluster>()
        val clusterIdByIndex = HashMap<Int, Int>()
        val winnerByIndex = HashSet<Int>()
        var nextClusterNumber = 1

        groupedIndices.values
            .filter { it.size > 1 }
            .sortedByDescending { group -> group.maxOf { bestSim[it] } }
            .forEach { group ->
                val cid = nextClusterNumber++
                val winnerIdx = group.maxWithOrNull(
                    compareBy<Int> { reports[it].qualityScore }
                        .thenBy { reports[it].metrics.megapixels }
                ) ?: group.first()
                winnerByIndex.add(winnerIdx)
                var maxPairSim = 0
                for (a in group.indices) {
                    val rowOff = group[a] * n
                    for (b in a + 1 until group.size) {
                        val s = simMatrix[rowOff + group[b]]
                        if (s > maxPairSim) maxPairSim = s
                    }
                }
                group.forEach { idx -> clusterIdByIndex[idx] = cid }
                clusters.add(
                    QcCluster(
                        clusterId = cid,
                        winnerId = reports[winnerIdx].id,
                        memberIds = group.sortedByDescending { reports[it].qualityScore }.map { reports[it].id },
                        maxSimilarityPercent = maxPairSim
                    )
                )
            }

        val updated = reports.mapIndexed { idx, item ->
            val (_, _, baseVerdict) = evaluateQuality(item.metrics)
            val cid = clusterIdByIndex[idx]
            val isWinner = idx in winnerByIndex
            val verdict = when {
                cid != null && !isWinner -> QcVerdict.DUPLICATE
                baseVerdict == QcVerdict.READY && bestSim[idx] >= (thresholdPercent - 10) -> QcVerdict.CHECK
                else -> baseVerdict
            }
            item.copy(
                verdict = verdict,
                clusterId = cid,
                isClusterWinner = isWinner,
                highestSimilarityPercent = bestSim[idx],
                mostSimilarName = bestPeer[idx]
            )
        }

        return updated to clusters
    }

    fun summarize(reports: List<QcAssetReport>, clusters: List<QcCluster>): QcBatchSummary {
        return QcBatchSummary(
            totalCount = reports.size,
            readyCount = reports.count { it.verdict == QcVerdict.READY },
            checkCount = reports.count { it.verdict == QcVerdict.CHECK },
            duplicateCount = reports.count { it.verdict == QcVerdict.DUPLICATE },
            rejectRiskCount = reports.count { it.verdict == QcVerdict.REJECT_RISK },
            clusterCount = clusters.size
        )
    }

    internal fun evaluateQuality(
        m: QcRawMetrics
    ): Triple<Int, List<QcMetricIssue>, QcVerdict> {
        val issues = mutableListOf<QcMetricIssue>()

        // Resolution (Adobe Stock photo minimum is 4 MP)
        val resSeverity = when {
            m.megapixels >= 4.0 -> QcIssueSeverity.PASS
            m.megapixels >= 2.0 -> QcIssueSeverity.WARN
            else -> QcIssueSeverity.FAIL
        }
        val mpLabel = String.format(Locale.US, "%.1f MP", m.megapixels)
        issues.add(
            QcMetricIssue(
                label = "Resolusi",
                detail = when (resSeverity) {
                    QcIssueSeverity.PASS -> "${m.width}×${m.height} ($mpLabel) — memenuhi standar 4 MP+"
                    QcIssueSeverity.WARN -> "${m.width}×${m.height} ($mpLabel) — di bawah 4 MP Adobe Stock"
                    QcIssueSeverity.FAIL -> "${m.width}×${m.height} ($mpLabel) — terlalu kecil (risiko ditolak)"
                },
                severity = resSeverity
            )
        )

        // Sharpness
        val sharpSeverity = when {
            m.sharpnessScore >= 52 -> QcIssueSeverity.PASS
            m.sharpnessScore >= 28 -> QcIssueSeverity.WARN
            else -> QcIssueSeverity.FAIL
        }
        issues.add(
            QcMetricIssue(
                label = "Ketajaman",
                detail = when (sharpSeverity) {
                    QcIssueSeverity.PASS -> "Skor ${m.sharpnessScore}/100 — detail cukup tajam"
                    QcIssueSeverity.WARN -> "Skor ${m.sharpnessScore}/100 — agak soft, cek zoom 100%"
                    QcIssueSeverity.FAIL -> "Skor ${m.sharpnessScore}/100 — blur / kurang fokus"
                },
                severity = sharpSeverity
            )
        )

        // Noise cleanliness
        val noiseSeverity = when {
            m.noiseCleanScore >= 60 -> QcIssueSeverity.PASS
            m.noiseCleanScore >= 35 -> QcIssueSeverity.WARN
            else -> QcIssueSeverity.FAIL
        }
        issues.add(
            QcMetricIssue(
                label = "Noise & Grain",
                detail = when (noiseSeverity) {
                    QcIssueSeverity.PASS -> "Kebersihan ${m.noiseCleanScore}/100 — area halus bersih"
                    QcIssueSeverity.WARN -> "Kebersihan ${m.noiseCleanScore}/100 — ada grain ringan"
                    QcIssueSeverity.FAIL -> "Kebersihan ${m.noiseCleanScore}/100 — noise tinggi / artefak"
                },
                severity = noiseSeverity
            )
        )

        // Exposure clipping
        val maxClip = max(m.shadowClipPercent, m.highlightClipPercent)
        val expSeverity = when {
            maxClip < 8.0 && m.meanLuma in 35..225 -> QcIssueSeverity.PASS
            maxClip < 20.0 && m.meanLuma in 20..240 -> QcIssueSeverity.WARN
            else -> QcIssueSeverity.FAIL
        }
        val expDetail = when {
            m.highlightClipPercent >= 12.0 -> "Highlight pecah ${String.format(Locale.US, "%.1f", m.highlightClipPercent)}% (overexposed)"
            m.shadowClipPercent >= 12.0 -> "Shadow pekat ${String.format(Locale.US, "%.1f", m.shadowClipPercent)}% (underexposed)"
            expSeverity == QcIssueSeverity.PASS -> "Pencahayaan seimbang (luma ${m.meanLuma})"
            else -> "Periksa kontras gelap/terang (luma ${m.meanLuma})"
        }
        issues.add(QcMetricIssue("Eksposur", expDetail, expSeverity))

        // Gradient banding
        val bandSeverity = when {
            m.bandingRiskScore <= 35 -> QcIssueSeverity.PASS
            m.bandingRiskScore <= 65 -> QcIssueSeverity.WARN
            else -> QcIssueSeverity.FAIL
        }
        issues.add(
            QcMetricIssue(
                label = "Gradasi / Banding",
                detail = when (bandSeverity) {
                    QcIssueSeverity.PASS -> "Risiko banding rendah (${m.bandingRiskScore}%)"
                    QcIssueSeverity.WARN -> "Potensi garis gradasi ringan (${m.bandingRiskScore}%)"
                    QcIssueSeverity.FAIL -> "Risiko banding tinggi di area halus (${m.bandingRiskScore}%)"
                },
                severity = bandSeverity
            )
        )

        val resScore = when {
            m.megapixels >= 8.0 -> 100.0
            m.megapixels >= 4.0 -> 82.0 + ((m.megapixels - 4.0) / 4.0) * 18.0
            m.megapixels >= 2.0 -> 45.0 + ((m.megapixels - 2.0) / 2.0) * 35.0
            else -> (m.megapixels / 2.0) * 40.0
        }.coerceIn(0.0, 100.0)

        val expScore = (100.0 - maxClip * 2.5 - abs(m.meanLuma - 128) * 0.25).coerceIn(0.0, 100.0)
        val bandCleanScore = (100.0 - m.bandingRiskScore).coerceIn(0.0, 100.0)

        var total = (resScore * 0.28 +
            m.sharpnessScore * 0.30 +
            m.noiseCleanScore * 0.20 +
            expScore * 0.14 +
            bandCleanScore * 0.08).toInt().coerceIn(0, 100)

        if (m.megapixels < 2.0) total = min(total, 42)
        if (m.sharpnessScore < 20) total = min(total, 45)

        val hasFail = issues.any { it.severity == QcIssueSeverity.FAIL }

        val verdict = when {
            total < 50 || resSeverity == QcIssueSeverity.FAIL || (hasFail && sharpSeverity == QcIssueSeverity.FAIL) -> QcVerdict.REJECT_RISK
            total >= 74 && !hasFail -> QcVerdict.READY
            else -> QcVerdict.CHECK
        }
        return Triple(total, issues, verdict)
    }

    internal fun computeSimilarityPercent(a: QcRawMetrics, b: QcRawMetrics): Int {
        val hamming = java.lang.Long.bitCount(a.dHash xor b.dHash)
        val dHashSim = 1.0 - (hamming / 64.0)
        var histIntersection = 0.0
        val len = min(a.colorHistogram.size, b.colorHistogram.size)
        for (i in 0 until len) {
            histIntersection += min(a.colorHistogram[i], b.colorHistogram[i])
        }
        // Each channel sums to 1.0 (3 channels total = 3.0)
        val colorSim = (histIntersection / 3.0).coerceIn(0.0, 1.0)
        val combined = dHashSim * 0.65 + colorSim * 0.35
        return (combined * 100.0).toInt().coerceIn(0, 100)
    }

    internal fun computeMetricsFromArgb(
        argb: IntArray,
        sampleWidth: Int,
        sampleHeight: Int,
        originalWidth: Int,
        originalHeight: Int
    ): QcRawMetrics {
        val totalPixels = max(1, sampleWidth * sampleHeight)
        val luma = IntArray(totalPixels)
        val histogram = FloatArray(HIST_SIZE)
        var sumLuma = 0L
        var shadowCount = 0
        var highlightCount = 0

        for (i in 0 until totalPixels) {
            val px = argb[i]
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            val y = ((r * 299 + g * 587 + b * 114) / 1000).coerceIn(0, 255)
            luma[i] = y
            sumLuma += y
            if (y <= 8) shadowCount++
            if (y >= 247) highlightCount++

            val rb = min(HIST_BINS_PER_CHANNEL - 1, r * HIST_BINS_PER_CHANNEL / 256)
            val gb = min(HIST_BINS_PER_CHANNEL - 1, g * HIST_BINS_PER_CHANNEL / 256)
            val bb = min(HIST_BINS_PER_CHANNEL - 1, b * HIST_BINS_PER_CHANNEL / 256)
            histogram[rb] += 1f
            histogram[HIST_BINS_PER_CHANNEL + gb] += 1f
            histogram[HIST_BINS_PER_CHANNEL * 2 + bb] += 1f
        }
        val invTotal = 1f / totalPixels.toFloat()
        for (i in histogram.indices) histogram[i] *= invTotal

        // Laplacian variance for focus/sharpness
        var lapSum = 0.0
        var lapSqSum = 0.0
        var interiorCount = 0

        // Smooth-region residual for noise estimation + banding step counting
        var noiseSum = 0.0
        var smoothCount = 0
        var smallStepPairs = 0
        var flatOrGradPairs = 0

        for (y in 1 until sampleHeight - 1) {
            val rowOff = y * sampleWidth
            for (x in 1 until sampleWidth - 1) {
                val idx = rowOff + x
                val c = luma[idx]
                val up = luma[idx - sampleWidth]
                val down = luma[idx + sampleWidth]
                val left = luma[idx - 1]
                val right = luma[idx + 1]

                val lap = (up + down + left + right - 4 * c).toDouble()
                lapSum += lap
                lapSqSum += lap * lap
                interiorCount++

                val localSpread = max(max(abs(up - c), abs(down - c)), max(abs(left - c), abs(right - c)))
                if (localSpread <= 18) {
                    val avg4 = (up + down + left + right) * 0.25
                    noiseSum += abs(c - avg4)
                    smoothCount++
                }

                val stepR = abs(right - c)
                if (stepR in 0..4) {
                    flatOrGradPairs++
                    if (stepR in 1..2) smallStepPairs++
                }
            }
        }

        val sharpnessScore = if (interiorCount > 0) {
            val mean = lapSum / interiorCount
            val variance = max(0.0, (lapSqSum / interiorCount) - mean * mean)
            // Log-like smooth mapping tuned for 320px analysis buffers
            (sqrt(variance) * 1.45).toInt().coerceIn(0, 100)
        } else 50

        val noiseCleanScore = if (smoothCount > 16) {
            val meanResidual = noiseSum / smoothCount
            (100.0 - meanResidual * 14.0).toInt().coerceIn(0, 100)
        } else {
            // Very textured image without smooth regions — don't falsely penalize as noisy
            80
        }

        val bandingRiskScore = if (flatOrGradPairs > totalPixels / 10) {
            val ratio = smallStepPairs.toDouble() / flatOrGradPairs.toDouble()
            // High ratio of 1–2 luma micro-steps across flat areas correlates with posterization/banding
            ((ratio - 0.15) * 180.0).toInt().coerceIn(0, 100)
        } else 0

        val dHash = computeDHash(luma, sampleWidth, sampleHeight)
        val mp = (originalWidth.toLong() * originalHeight.toLong()) / 1_000_000.0

        return QcRawMetrics(
            width = originalWidth,
            height = originalHeight,
            megapixels = mp,
            sharpnessScore = sharpnessScore,
            noiseCleanScore = noiseCleanScore,
            meanLuma = (sumLuma / totalPixels).toInt(),
            shadowClipPercent = (shadowCount * 100.0) / totalPixels,
            highlightClipPercent = (highlightCount * 100.0) / totalPixels,
            bandingRiskScore = bandingRiskScore,
            dHash = dHash,
            colorHistogram = histogram
        )
    }

    internal fun computeDHash(luma: IntArray, width: Int, height: Int): Long {
        if (width < 2 || height < 2) return 0L
        val gridW = 9
        val gridH = 8
        val sampled = IntArray(gridW * gridH)
        for (gy in 0 until gridH) {
            val sy = min(height - 1, (gy * height) / gridH)
            for (gx in 0 until gridW) {
                val sx = min(width - 1, (gx * width) / gridW)
                sampled[gy * gridW + gx] = luma[sy * width + sx]
            }
        }
        var hash = 0L
        var bit = 0
        for (gy in 0 until gridH) {
            val off = gy * gridW
            for (gx in 0 until gridW - 1) {
                if (sampled[off + gx] < sampled[off + gx + 1]) {
                    hash = hash or (1L shl bit)
                }
                bit++
            }
        }
        return hash
    }

    private fun decodeSampledBitmap(
        context: Context,
        uri: Uri,
        maxSide: Int,
        knownW: Int = -1,
        knownH: Int = -1
    ): Bitmap? {
        val srcW: Int
        val srcH: Int
        if (knownW > 0 && knownH > 0) {
            srcW = knownW
            srcH = knownH
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return null
            srcW = bounds.outWidth
            srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return null
        }

        var inSampleSize = 1
        while (max(srcW, srcH) / inSampleSize > maxSide * 2) {
            inSampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
        } ?: return null

        val maxDim = max(decoded.width, decoded.height)
        if (maxDim <= maxSide) return decoded
        val scale = maxSide.toFloat() / maxDim.toFloat()
        val targetW = max(1, (decoded.width * scale).toInt())
        val targetH = max(1, (decoded.height * scale).toInt())
        val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
        if (scaled !== decoded && !decoded.isRecycled) {
            decoded.recycle()
        }
        return scaled
    }

    private fun createThumbnail(src: Bitmap, maxSide: Int): Bitmap {
        val maxDim = max(src.width, src.height)
        if (maxDim <= maxSide) return src
        val scale = maxSide.toFloat() / maxDim.toFloat()
        return Bitmap.createScaledBitmap(
            src,
            max(1, (src.width * scale).toInt()),
            max(1, (src.height * scale).toInt()),
            true
        )
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()
}
