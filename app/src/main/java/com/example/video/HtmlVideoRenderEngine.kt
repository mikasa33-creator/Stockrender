package com.example.video

import android.app.ActivityManager
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.View
import android.webkit.WebView
import androidx.core.content.FileProvider
import com.example.data.model.RenderConfig
import com.example.data.model.VideoCodec
import com.example.domain.AdobeStockCompliance
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.math.roundToInt

data class HtmlRenderSuccess(
    val savedUri: Uri,
    val outputFileName: String,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val actualBitrateMbps: Int,
    val actualFps: Int,
    val fallbackNote: String? = null
)

interface HtmlRenderCallback {
    fun onProgress(
        currentFrame: Int,
        totalFrames: Int,
        percent: Int,
        elapsedMs: Long,
        etaMs: Long,
        previewBitmap: Bitmap?
    )
    fun onSuccess(result: HtmlRenderSuccess)
    fun onError(message: String)
    fun onCancelled()
}

class HtmlVideoRenderEngine(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private var renderJob: Job? = null

    fun startRender(
        rawHtml: String,
        config: RenderConfig,
        hostWebView: WebView,
        callback: HtmlRenderCallback
    ) {
        cancel()
        val appContext = context.applicationContext
        val startWallMs = System.currentTimeMillis()

        renderJob = scope.launch(Dispatchers.Main) {
            var tempFile: File? = null
            var encoder: MediaCodec? = null
            var muxer: MediaMuxer? = null
            var muxerStarted = false
            var captureBitmap: Bitmap? = null
            var encodeBitmap: Bitmap? = null
            var previewBitmap: Bitmap? = null

            try {
                val (requestedW, requestedH) = AdobeStockCompliance.resolveHtmlTargetDimensions(config)
                val targetFps = config.frameRate.fps.roundToInt().coerceIn(24, 60)
                val durationSec = config.durationSeconds.coerceIn(5, 60)
                val totalFrames = durationSec * targetFps
                val safeFileName = AdobeStockCompliance.sanitizeOutputFilename(
                    config.outputFileName.ifBlank {
                        AdobeStockCompliance.suggestHtmlFilename(config)
                    }
                )

                val preferredMime = when (config.codec) {
                    VideoCodec.H264 -> MediaFormat.MIMETYPE_VIDEO_AVC
                    VideoCodec.H265 -> MediaFormat.MIMETYPE_VIDEO_HEVC
                }

                // Resolve hardware/software encoder + safe supported resolution
                val (selectedMime, codecInfo, finalW, finalH, fallbackNote) =
                    resolveEncoderAndSize(preferredMime, requestedW, requestedH)

                val bitrateBps = (config.bitrateMbps.coerceIn(8, 100)) * 1_000_000
                // Adaptive capture resolution: Eco Mode reduces WebView rasterization work
                // universally (960px on <=4.5GB RAM devices, 1280px on 6GB+ eco, 1920px normal)
                // while still encoding the full target MP4 resolution.
                val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                val memInfo = ActivityManager.MemoryInfo()
                val totalRamGb = if (am != null) {
                    am.getMemoryInfo(memInfo)
                    memInfo.totalMem.toDouble() / (1024.0 * 1024.0 * 1024.0)
                } else {
                    6.0
                }
                val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
                val maxCaptureLong = when {
                    config.lowCpuMode && totalRamGb <= 4.5 -> 960
                    config.lowCpuMode -> 1280
                    else -> 1920
                }
                val scaleToCapture = minOf(
                    1f,
                    maxCaptureLong.toFloat() / maxOf(finalW, finalH).toFloat()
                )
                val captureW = (((finalW * scaleToCapture).roundToInt() + 1) and 1.inv()).coerceAtLeast(320)
                val captureH = (((finalH * scaleToCapture).roundToInt() + 1) and 1.inv()).coerceAtLeast(320)
                val stripeCount = when {
                    config.lowCpuMode && (totalRamGb <= 4.5 || cores <= 4) -> 1
                    config.lowCpuMode -> minOf(2, cores)
                    else -> cores.coerceIn(2, 4)
                }

                // Prepare sandboxed WebView with deterministic frame clock.
                // Software layer is critical so hostWebView.draw(captureCanvas) actually rasterizes
                // 2D <canvas>, SVG, and CSS @keyframes instead of producing a blackscreen on Mali/Helio G99.
                val lowerHtml = rawHtml.lowercase()
                val usesWebGl = lowerHtml.contains("webgl") ||
                    lowerHtml.contains("three.min") ||
                    lowerHtml.contains("three.js")
                hostWebView.setLayerType(
                    if (usesWebGl) View.LAYER_TYPE_HARDWARE else View.LAYER_TYPE_SOFTWARE,
                    null
                )
                hostWebView.setWillNotDraw(false)
                hostWebView.alpha = 1f
                hostWebView.translationX = 0f
                hostWebView.translationY = 0f
                hostWebView.scrollTo(0, 0)
                hostWebView.setInitialScale(100)
                hostWebView.onResume()

                HtmlSandbox.applySandboxSettings(hostWebView)
                layoutWebViewExact(hostWebView, captureW, captureH)
                val wrappedHtml = HtmlSandbox.wrapHtml(
                    rawHtml = rawHtml,
                    deterministicClock = true,
                    colorGrade = config.colorGrade,
                    vignetteEnabled = config.vignetteEnabled
                )

                val pageLoaded = withTimeoutOrNull(8_000L) {
                    loadHtmlAndAwait(hostWebView, wrappedHtml)
                } ?: false
                if (!pageLoaded) {
                    throw IllegalStateException("Halaman HTML gagal dimuat dalam batas waktu.")
                }
                // Re-apply exact bounds after load and allow initial JS/layout/compositor commit
                layoutWebViewExact(hostWebView, captureW, captureH)
                delay(if (config.lowCpuMode) 220 else 160)
                withTimeoutOrNull(1_500L) { evaluateStep(hostWebView, 0.0, forceResize = true) }
                hostWebView.invalidate()
                withTimeoutOrNull(250L) { awaitVisualState(hostWebView, 1L) }

                // Prepare MediaCodec & MediaMuxer
                val exportCacheDir = File(appContext.cacheDir, "exports").apply { mkdirs() }
                tempFile = File(exportCacheDir, "html_${System.currentTimeMillis()}_$safeFileName")

                val format = MediaFormat.createVideoFormat(selectedMime, finalW, finalH).apply {
                    setInteger(
                        MediaFormat.KEY_COLOR_FORMAT,
                        MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible
                    )
                    setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps)
                    setInteger(MediaFormat.KEY_FRAME_RATE, targetFps)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, if (config.lowCpuMode) 2 else 1)
                    setInteger(MediaFormat.KEY_PRIORITY, if (config.lowCpuMode) 1 else 0)
                    setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709)
                    setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
                    setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
                }

                val mediaCodec = if (codecInfo != null) {
                    MediaCodec.createByCodecName(codecInfo.name)
                } else {
                    MediaCodec.createEncoderByType(selectedMime)
                }
                encoder = mediaCodec
                mediaCodec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                mediaCodec.start()

                val mediaMuxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                muxer = mediaMuxer
                var trackIndex = -1
                val bufferInfo = MediaCodec.BufferInfo()

                captureBitmap = Bitmap.createBitmap(captureW, captureH, Bitmap.Config.ARGB_8888)
                val captureCanvas = Canvas(captureBitmap)
                val needScale = (captureW != finalW || captureH != finalH)
                if (needScale) {
                    encodeBitmap = Bitmap.createBitmap(finalW, finalH, Bitmap.Config.ARGB_8888)
                }
                val activeEncodeBitmap = encodeBitmap ?: captureBitmap
                val scaleCanvas = if (needScale) Canvas(activeEncodeBitmap) else null
                val scalePaint = Paint(Paint.FILTER_BITMAP_FLAG)
                val srcRect = Rect(0, 0, captureW, captureH)
                val dstRect = Rect(0, 0, finalW, finalH)

                val argbPixels = IntArray(finalW * finalH)
                // Pre-allocated per-stripe reusable row buffers (zero allocation per frame)
                val yRowScratch = Array(stripeCount) { ByteArray(finalW) }
                val uRowScratch = Array(stripeCount) { ByteArray(finalW / 2) }
                val vRowScratch = Array(stripeCount) { ByteArray(finalW / 2) }

                // Small live preview bitmap for progress dialog (throttled in Eco mode)
                val previewMax = if (config.lowCpuMode) 320 else 480
                val previewEveryN = if (config.lowCpuMode) 10 else 4
                val pScale = minOf(1f, previewMax.toFloat() / maxOf(captureW, captureH))
                val pW = (captureW * pScale).roundToInt().coerceAtLeast(160)
                val pH = (captureH * pScale).roundToInt().coerceAtLeast(120)
                previewBitmap = Bitmap.createBitmap(pW, pH, Bitmap.Config.ARGB_8888)
                val previewCanvas = Canvas(previewBitmap)
                val previewDstRect = Rect(0, 0, pW, pH)

                val frameIntervalMs = 1000.0 / targetFps.toDouble()
                val frameIntervalUs = 1_000_000L / targetFps.toLong()

                fun drainOutput(endOfStream: Boolean) {
                    var eosRetries = 0
                    while (true) {
                        val outIndex = mediaCodec.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
                        when {
                            outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                                if (!endOfStream || ++eosRetries >= 120) break
                            }
                            outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                if (muxerStarted) {
                                    throw IllegalStateException("Format encoder berubah saat muxing.")
                                }
                                trackIndex = mediaMuxer.addTrack(mediaCodec.outputFormat)
                                mediaMuxer.start()
                                muxerStarted = true
                            }
                            outIndex >= 0 -> {
                                val outBuffer = mediaCodec.getOutputBuffer(outIndex)
                                if (outBuffer != null && bufferInfo.size > 0 && muxerStarted) {
                                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                        outBuffer.position(bufferInfo.offset)
                                        outBuffer.limit(bufferInfo.offset + bufferInfo.size)
                                        mediaMuxer.writeSampleData(trackIndex, outBuffer, bufferInfo)
                                    }
                                }
                                mediaCodec.releaseOutputBuffer(outIndex, false)
                                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                    break
                                }
                            }
                        }
                    }
                }

                for (frameIdx in 0 until totalFrames) {
                    if (!isActive) throw CancellationException()

                    val virtualTimeMs = frameIdx * frameIntervalMs
                    // Step deterministic JS/CSS clock & wait for WebView paint commit before draw()
                    withTimeoutOrNull(1_500L) {
                        evaluateStep(hostWebView, virtualTimeMs, forceResize = (frameIdx == 0))
                    }
                    hostWebView.invalidate()
                    withTimeoutOrNull(if (frameIdx == 0) 220L else 80L) {
                        awaitVisualState(hostWebView, frameIdx.toLong() + 10L)
                    }

                    // Draw current WebView frame onto ARGB bitmap on Main thread
                    captureCanvas.drawColor(Color.BLACK)
                    hostWebView.draw(captureCanvas)

                    // Recovery pass if frame 0 is still pure black (first-frame software raster warm-up)
                    if (frameIdx == 0 && isBitmapLikelyAllBlack(captureBitmap)) {
                        layoutWebViewExact(hostWebView, captureW, captureH)
                        withTimeoutOrNull(1_500L) {
                            evaluateStep(hostWebView, virtualTimeMs, forceResize = true)
                        }
                        hostWebView.invalidate()
                        delay(160L)
                        withTimeoutOrNull(300L) {
                            awaitVisualState(hostWebView, 9_999L)
                        }
                        captureCanvas.drawColor(Color.BLACK)
                        hostWebView.draw(captureCanvas)
                    }

                    // Encode pixels on background thread
                    val ptsUs = frameIdx * frameIntervalUs
                    withContext(Dispatchers.Default) {
                        if (scaleCanvas != null) {
                            scaleCanvas.drawBitmap(captureBitmap, srcRect, dstRect, scalePaint)
                        }
                        activeEncodeBitmap.getPixels(argbPixels, 0, finalW, 0, 0, finalW, finalH)

                        // Queue into MediaCodec input image (handles NV12 & I420 strides automatically)
                        var queued = false
                        var retries = 0
                        while (!queued && isActive && retries < 200) {
                            val inIdx = mediaCodec.dequeueInputBuffer(10_000L)
                            if (inIdx >= 0) {
                                val image: Image? = mediaCodec.getInputImage(inIdx)
                                val bufferSize: Int
                                if (image != null) {
                                    fillYuv420ImageBT709Fast(
                                        image = image,
                                        argb = argbPixels,
                                        width = finalW,
                                        height = finalH,
                                        stripeCount = stripeCount,
                                        yRowScratch = yRowScratch,
                                        uRowScratch = uRowScratch,
                                        vRowScratch = vRowScratch
                                    )
                                    val ySize = finalW * finalH
                                    bufferSize = ySize + ySize / 2
                                    image.close()
                                } else {
                                    val inBuf = mediaCodec.getInputBuffer(inIdx)
                                    if (inBuf != null) {
                                        inBuf.clear()
                                        fillNv12BufferBT709(inBuf, argbPixels, finalW, finalH)
                                        bufferSize = finalW * finalH * 3 / 2
                                    } else {
                                        bufferSize = 0
                                    }
                                }
                                mediaCodec.queueInputBuffer(inIdx, 0, bufferSize, ptsUs, 0)
                                queued = true
                            } else {
                                drainOutput(endOfStream = false)
                                retries++
                            }
                        }
                        if (!queued) {
                            throw IllegalStateException("Buffer encoder penuh. Coba resolusi lebih rendah.")
                        }
                        drainOutput(endOfStream = false)
                    }

                    // Update preview thumbnail periodically & progress every frame
                    val elapsedMs = System.currentTimeMillis() - startWallMs
                    val doneCount = frameIdx + 1
                    val avgPerFrameMs = elapsedMs.toDouble() / doneCount.toDouble()
                    val etaMs = ((totalFrames - doneCount) * avgPerFrameMs).toLong().coerceAtLeast(0L)
                    val pct = ((doneCount * 100f) / totalFrames).roundToInt().coerceIn(0, 99)

                    val updatedPreview = if (frameIdx == 0 || frameIdx % previewEveryN == 0 || doneCount == totalFrames) {
                        previewCanvas.drawBitmap(captureBitmap, srcRect, previewDstRect, scalePaint)
                        previewBitmap.copy(Bitmap.Config.ARGB_8888, false)
                    } else null

                    callback.onProgress(
                        currentFrame = doneCount,
                        totalFrames = totalFrames,
                        percent = pct,
                        elapsedMs = elapsedMs,
                        etaMs = etaMs,
                        previewBitmap = updatedPreview
                    )

                    if (config.lowCpuMode && frameIdx % 2 == 1) {
                        // Brief cooperative yield so Helio G99 UI/compositor stays responsive & cool
                        delay(4L)
                    }
                }

                // Signal End of Stream
                var eosQueued = false
                for (attempt in 0 until 60) {
                    val inIdx = mediaCodec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        mediaCodec.queueInputBuffer(
                            inIdx,
                            0,
                            0,
                            totalFrames * frameIntervalUs,
                            MediaCodec.BUFFER_FLAG_END_OF_STREAM
                        )
                        eosQueued = true
                        break
                    }
                    withContext(Dispatchers.Default) { drainOutput(endOfStream = false) }
                }
                if (eosQueued) {
                    withContext(Dispatchers.Default) { drainOutput(endOfStream = true) }
                }

                runCatching { mediaCodec.stop() }
                runCatching { mediaCodec.release() }
                encoder = null

                if (muxerStarted) {
                    runCatching { mediaMuxer.stop() }
                }
                runCatching { mediaMuxer.release() }
                muxer = null

                val outputTemp = tempFile ?: error("File output sementara tidak ditemukan.")
                if (!outputTemp.exists() || outputTemp.length() < 1024L) {
                    throw IllegalStateException("Hasil render kosong. Pastikan HTML dapat dirender tanpa error.")
                }

                val savedResult = withContext(Dispatchers.IO) {
                    saveToMediaStore(appContext, outputTemp, safeFileName)
                }
                runCatching { outputTemp.delete() }
                tempFile = null

                savedResult.onSuccess { (uri, bytes) ->
                    val actualDurationMs = (durationSec * 1000L)
                    val approxMbps = if (durationSec > 0) {
                        ((bytes * 8.0) / (durationSec * 1_000_000.0)).roundToInt().coerceAtLeast(1)
                    } else config.bitrateMbps
                    callback.onSuccess(
                        HtmlRenderSuccess(
                            savedUri = uri,
                            outputFileName = safeFileName,
                            width = finalW,
                            height = finalH,
                            durationMs = actualDurationMs,
                            fileSizeBytes = bytes,
                            actualBitrateMbps = approxMbps,
                            actualFps = targetFps,
                            fallbackNote = fallbackNote
                        )
                    )
                }.onFailure { err ->
                    callback.onError("Gagal menyimpan ke Galeri: ${err.localizedMessage ?: "kesalahan penyimpanan"}")
                }
            } catch (_: CancellationException) {
                callback.onCancelled()
            } catch (e: Exception) {
                callback.onError("Render gagal: ${e.localizedMessage ?: "kesalahan encoder perangkat"}")
            } finally {
                runCatching { encoder?.stop() }
                runCatching { encoder?.release() }
                if (muxerStarted) {
                    runCatching { muxer?.stop() }
                }
                runCatching { muxer?.release() }
                runCatching { tempFile?.delete() }
                captureBitmap?.recycle()
                encodeBitmap?.recycle()
                previewBitmap?.recycle()
            }
        }
    }

    fun cancel() {
        renderJob?.cancel()
        renderJob = null
    }

    private fun layoutWebViewExact(webView: WebView, width: Int, height: Int) {
        val lp = webView.layoutParams
        if (lp != null && (lp.width != width || lp.height != height)) {
            lp.width = width
            lp.height = height
            webView.layoutParams = lp
        }
        val wSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY)
        val hSpec = View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        webView.measure(wSpec, hSpec)
        webView.layout(0, 0, width, height)
    }

    private fun isBitmapLikelyAllBlack(bitmap: Bitmap): Boolean {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return true
        val cols = 8
        val rows = 8
        for (ry in 0 until rows) {
            val y = ((ry + 0.5f) * h / rows).toInt().coerceIn(0, h - 1)
            for (rx in 0 until cols) {
                val x = ((rx + 0.5f) * w / cols).toInt().coerceIn(0, w - 1)
                val px = bitmap.getPixel(x, y)
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                if (r > 3 || g > 3 || b > 3) return false
            }
        }
        return true
    }

    private suspend fun awaitVisualState(webView: WebView, requestId: Long): Unit =
        suspendCancellableCoroutine { cont ->
            try {
                webView.postVisualStateCallback(
                    requestId,
                    object : WebView.VisualStateCallback() {
                        override fun onComplete(id: Long) {
                            if (cont.isActive) cont.resume(Unit)
                        }
                    }
                )
            } catch (_: Throwable) {
                if (cont.isActive) cont.resume(Unit)
            }
        }

    private suspend fun loadHtmlAndAwait(webView: WebView, wrappedHtml: String): Boolean =
        suspendCancellableCoroutine { cont ->
            webView.webViewClient = HtmlSandbox.createSandboxClient(
                onPageFinished = {
                    if (cont.isActive) cont.resume(true)
                }
            )
            webView.loadDataWithBaseURL(
                HtmlSandbox.SAFE_BASE_URL,
                wrappedHtml,
                "text/html",
                "UTF-8",
                null
            )
        }

    private suspend fun evaluateStep(
        webView: WebView,
        timeMs: Double,
        forceResize: Boolean = false
    ): Unit =
        suspendCancellableCoroutine { cont ->
            val script = "if (window.__srStep) { window.__srStep($timeMs, $forceResize); }"
            webView.evaluateJavascript(script) {
                if (cont.isActive) cont.resume(Unit)
            }
        }

    private data class EncoderChoice(
        val mimeType: String,
        val codecInfo: MediaCodecInfo?,
        val width: Int,
        val height: Int,
        val fallbackNote: String?
    )

    private fun resolveEncoderAndSize(
        preferredMime: String,
        reqW: Int,
        reqH: Int
    ): EncoderChoice {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            .filter { it.isEncoder }

        fun isHardwareCodec(info: MediaCodecInfo): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                info.isHardwareAccelerated && !info.isSoftwareOnly
            } else {
                val n = info.name.lowercase()
                !n.startsWith("omx.google.") && !n.startsWith("c2.android.") && !n.contains("sw")
            }
        }

        fun findCodec(mime: String, w: Int, h: Int): MediaCodecInfo? {
            val candidates = list.filter { info ->
                info.supportedTypes.any { it.equals(mime, ignoreCase = true) } && runCatching {
                    val caps = info.getCapabilitiesForType(mime)
                    caps.videoCapabilities?.isSizeSupported(w, h) == true
                }.getOrDefault(false)
            }
            // Strongly prefer hardware encoders (e.g., MediaTek Vcodec on Helio G99) over software codecs
            return candidates.firstOrNull { isHardwareCodec(it) } ?: candidates.firstOrNull()
        }

        findCodec(preferredMime, reqW, reqH)?.let {
            return EncoderChoice(preferredMime, it, reqW, reqH, null)
        }

        // Try H.264 at requested resolution if HEVC isn't supported
        if (preferredMime != MediaFormat.MIMETYPE_VIDEO_AVC) {
            findCodec(MediaFormat.MIMETYPE_VIDEO_AVC, reqW, reqH)?.let {
                return EncoderChoice(
                    MediaFormat.MIMETYPE_VIDEO_AVC,
                    it,
                    reqW,
                    reqH,
                    "HEVC tidak didukung perangkat, otomatis memakai H.264."
                )
            }
        }

        // Graceful fallback to 1080p equivalent keeping exact aspect ratio
        val ratio = reqW.toFloat() / reqH.toFloat()
        val fhdShort = 1080
        val (fhdW, fhdH) = if (ratio >= 1f) {
            (((fhdShort * ratio).roundToInt() + 1) and 1.inv()) to fhdShort
        } else {
            fhdShort to (((fhdShort / ratio).roundToInt() + 1) and 1.inv())
        }
        findCodec(MediaFormat.MIMETYPE_VIDEO_AVC, fhdW, fhdH)?.let {
            val note = if (reqW != fhdW || reqH != fhdH) {
                "Encoder perangkat membatasi ${reqW}×${reqH}, otomatis disesuaikan ke ${fhdW}×${fhdH}."
            } else null
            return EncoderChoice(MediaFormat.MIMETYPE_VIDEO_AVC, it, fhdW, fhdH, note)
        }

        // Last resort 720p for low-end emulators
        val hdShort = 720
        val (hdW, hdH) = if (ratio >= 1f) {
            (((hdShort * ratio).roundToInt() + 1) and 1.inv()) to hdShort
        } else {
            hdShort to (((hdShort / ratio).roundToInt() + 1) and 1.inv())
        }
        val anyAvc = findCodec(MediaFormat.MIMETYPE_VIDEO_AVC, hdW, hdH)
        return EncoderChoice(
            MediaFormat.MIMETYPE_VIDEO_AVC,
            anyAvc,
            hdW,
            hdH,
            "Encoder perangkat membatasi resolusi tinggi, otomatis dirender pada ${hdW}×${hdH}."
        )
    }

    /**
     * Multi-core row-striped BT.709 limited-range ARGB -> YUV420 converter.
     * Uses bulk ByteArray row writes into duplicated ByteBuffer slices (API 24+ safe)
     * to avoid millions of single-byte JNI put() calls on CPUs like Helio G99.
     */
    private suspend fun fillYuv420ImageBT709Fast(
        image: Image,
        argb: IntArray,
        width: Int,
        height: Int,
        stripeCount: Int,
        yRowScratch: Array<ByteArray>,
        uRowScratch: Array<ByteArray>,
        vRowScratch: Array<ByteArray>
    ) = coroutineScope {
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val yBufBase = yPlane.buffer
        val uBufBase = uPlane.buffer
        val vBufBase = vPlane.buffer
        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride
        val uRowStride = uPlane.rowStride
        val uPixelStride = uPlane.pixelStride
        val vRowStride = vPlane.rowStride
        val vPixelStride = vPlane.pixelStride

        yBufBase.clear()
        uBufBase.clear()
        vBufBase.clear()

        val evenStripes = stripeCount.coerceIn(1, 4)
        val halfH = height / 2
        val halfW = width / 2
        val uvRowsPerStripe = ((halfH + evenStripes - 1) / evenStripes).coerceAtLeast(1)

        val planarY = yPixelStride == 1
        val planarUv = uPixelStride == 1 && vPixelStride == 1

        (0 until evenStripes).map { stripeIdx ->
            async(Dispatchers.Default) {
                val uvRowStart = stripeIdx * uvRowsPerStripe
                val uvRowEnd = minOf(halfH, uvRowStart + uvRowsPerStripe)
                if (uvRowStart >= uvRowEnd) return@async

                val yBuf = yBufBase.duplicate()
                val uBuf = uBufBase.duplicate()
                val vBuf = vBufBase.duplicate()
                val yRow = yRowScratch[stripeIdx]
                val uRow = uRowScratch[stripeIdx]
                val vRow = vRowScratch[stripeIdx]

                for (uvRow in uvRowStart until uvRowEnd) {
                    val y0 = uvRow shl 1
                    val y1 = y0 + 1

                    // Row y0 (also computes U/V subsampled at even x)
                    val srcOffset0 = y0 * width
                    val yBase0 = y0 * yRowStride
                    val uBase = uvRow * uRowStride
                    val vBase = uvRow * vRowStride

                    if (planarY && planarUv) {
                        var uvCol = 0
                        var x = 0
                        while (x < width) {
                            val c = argb[srcOffset0 + x]
                            val r = (c shr 16) and 0xFF
                            val g = (c shr 8) and 0xFF
                            val b = c and 0xFF
                            val lum = (((47 * r + 157 * g + 16 * b) + 128) shr 8) + 16
                            yRow[x] = lum.coerceIn(16, 235).toByte()

                            val uVal = (((-26 * r - 87 * g + 112 * b) + 128) shr 8) + 128
                            val vVal = (((112 * r - 102 * g - 10 * b) + 128) shr 8) + 128
                            uRow[uvCol] = uVal.coerceIn(16, 240).toByte()
                            vRow[uvCol] = vVal.coerceIn(16, 240).toByte()
                            uvCol++

                            val xNext = x + 1
                            if (xNext < width) {
                                val c2 = argb[srcOffset0 + xNext]
                                val r2 = (c2 shr 16) and 0xFF
                                val g2 = (c2 shr 8) and 0xFF
                                val b2 = c2 and 0xFF
                                val lum2 = (((47 * r2 + 157 * g2 + 16 * b2) + 128) shr 8) + 16
                                yRow[xNext] = lum2.coerceIn(16, 235).toByte()
                            }
                            x += 2
                        }
                        yBuf.position(yBase0)
                        yBuf.put(yRow, 0, width)
                        uBuf.position(uBase)
                        uBuf.put(uRow, 0, halfW)
                        vBuf.position(vBase)
                        vBuf.put(vRow, 0, halfW)
                    } else {
                        var uvCol = 0
                        var x = 0
                        while (x < width) {
                            val c = argb[srcOffset0 + x]
                            val r = (c shr 16) and 0xFF
                            val g = (c shr 8) and 0xFF
                            val b = c and 0xFF
                            val lum = (((47 * r + 157 * g + 16 * b) + 128) shr 8) + 16
                            if (planarY) {
                                yRow[x] = lum.coerceIn(16, 235).toByte()
                            } else {
                                yBuf.put(yBase0 + x * yPixelStride, lum.coerceIn(16, 235).toByte())
                            }

                            val uVal = (((-26 * r - 87 * g + 112 * b) + 128) shr 8) + 128
                            val vVal = (((112 * r - 102 * g - 10 * b) + 128) shr 8) + 128
                            uBuf.put(uBase + uvCol * uPixelStride, uVal.coerceIn(16, 240).toByte())
                            vBuf.put(vBase + uvCol * vPixelStride, vVal.coerceIn(16, 240).toByte())
                            uvCol++

                            val xNext = x + 1
                            if (xNext < width) {
                                val c2 = argb[srcOffset0 + xNext]
                                val r2 = (c2 shr 16) and 0xFF
                                val g2 = (c2 shr 8) and 0xFF
                                val b2 = c2 and 0xFF
                                val lum2 = (((47 * r2 + 157 * g2 + 16 * b2) + 128) shr 8) + 16
                                if (planarY) {
                                    yRow[xNext] = lum2.coerceIn(16, 235).toByte()
                                } else {
                                    yBuf.put(yBase0 + xNext * yPixelStride, lum2.coerceIn(16, 235).toByte())
                                }
                            }
                            x += 2
                        }
                        if (planarY) {
                            yBuf.position(yBase0)
                            yBuf.put(yRow, 0, width)
                        }
                    }

                    // Row y1 (luminance only)
                    if (y1 < height) {
                        val srcOffset1 = y1 * width
                        val yBase1 = y1 * yRowStride
                        if (planarY) {
                            for (x in 0 until width) {
                                val c = argb[srcOffset1 + x]
                                val r = (c shr 16) and 0xFF
                                val g = (c shr 8) and 0xFF
                                val b = c and 0xFF
                                val lum = (((47 * r + 157 * g + 16 * b) + 128) shr 8) + 16
                                yRow[x] = lum.coerceIn(16, 235).toByte()
                            }
                            yBuf.position(yBase1)
                            yBuf.put(yRow, 0, width)
                        } else {
                            for (x in 0 until width) {
                                val c = argb[srcOffset1 + x]
                                val r = (c shr 16) and 0xFF
                                val g = (c shr 8) and 0xFF
                                val b = c and 0xFF
                                val lum = (((47 * r + 157 * g + 16 * b) + 128) shr 8) + 16
                                yBuf.put(yBase1 + x * yPixelStride, lum.coerceIn(16, 235).toByte())
                            }
                        }
                    }
                }
            }
        }.awaitAll()
    }

    private fun fillNv12BufferBT709(buf: java.nio.ByteBuffer, argb: IntArray, width: Int, height: Int) {
        val ySize = width * height
        val yRow = ByteArray(width)
        val uvRow = ByteArray(width)
        buf.position(0)
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                val c = argb[rowOffset + x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val lum = (((47 * r + 157 * g + 16 * b) + 128) shr 8) + 16
                yRow[x] = lum.coerceIn(16, 235).toByte()
            }
            buf.put(yRow, 0, width)
        }
        buf.position(ySize)
        var y = 0
        while (y < height) {
            val rowOffset = y * width
            var x = 0
            while (x < width) {
                val c = argb[rowOffset + x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val uVal = (((-26 * r - 87 * g + 112 * b) + 128) shr 8) + 128
                val vVal = (((112 * r - 102 * g - 10 * b) + 128) shr 8) + 128
                uvRow[x] = uVal.coerceIn(16, 240).toByte()
                if (x + 1 < width) {
                    uvRow[x + 1] = vVal.coerceIn(16, 240).toByte()
                }
                x += 2
            }
            buf.put(uvRow, 0, width)
            y += 2
        }
        buf.position(0)
        buf.limit(ySize + ySize / 2)
    }

    private fun saveToMediaStore(
        context: Context,
        sourceFile: File,
        fileName: String
    ): Result<Pair<Uri, Long>> = runCatching {
        val fileSize = sourceFile.length()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(
                    MediaStore.Video.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_MOVIES}/StockRender"
                )
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("MediaStore tidak mengembalikan URI tujuan.")
            try {
                resolver.openOutputStream(uri)?.use { output ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                } ?: error("Tidak dapat membuka aliran output.")
                val doneValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
                uri to fileSize
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "StockRender")
                .apply { mkdirs() }
            val destFile = File(dir, fileName)
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                destFile
            )
            uri to destFile.length()
        }
    }
}
