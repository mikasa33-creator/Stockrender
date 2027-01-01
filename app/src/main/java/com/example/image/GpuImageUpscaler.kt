package com.example.image

import android.app.ActivityManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.HardwareRenderer
import android.graphics.ImageDecoder
import android.graphics.ImageFormat
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.hardware.HardwareBuffer
import android.media.ImageReader
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import com.example.diagnostics.AppLogStore
import com.example.diagnostics.AppLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.time.Duration
import android.graphics.Rect
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class UpscaleProfile(
    val id: String,
    val label: String,
    val subtitle: String,
    val sharpness: Float,
    val denoise: Float,
    val edgeClamp: Float
) {
    PHOTO(
        id = "photo",
        label = "Foto Realistis",
        subtitle = "Seimbang untuk lanskap, produk & stok foto",
        sharpness = 0.45f,
        denoise = 0.25f,
        edgeClamp = 0.85f
    ),
    DIGITAL_ART(
        id = "digital_art",
        label = "Grafis & Vektor",
        subtitle = "Tepi tegas bebas blur untuk render HTML & ilustrasi",
        sharpness = 0.70f,
        denoise = 0.35f,
        edgeClamp = 0.96f
    ),
    ULTRA_SHARP(
        id = "ultra_sharp",
        label = "Detail Tajam",
        subtitle = "Kontras mikro tinggi untuk tekstur & arsitektur",
        sharpness = 0.88f,
        denoise = 0.14f,
        edgeClamp = 0.78f
    ),
    DENOISE_CLEAN(
        id = "denoise_clean",
        label = "Halus & Bersih",
        subtitle = "Reduksi noise JPEG kuat sebelum diperbesar",
        sharpness = 0.38f,
        denoise = 0.65f,
        edgeClamp = 0.90f
    )
}

enum class UpscaleFactor(val multiplier: Int, val label: String) {
    X2(2, "2×"),
    X4(4, "4×")
}

enum class UpscaleOutputFormat(val label: String, val extension: String, val mimeType: String) {
    JPEG_95("JPEG 95% (Stock)", "jpg", "image/jpeg"),
    PNG_LOSSLESS("PNG Lossless", "png", "image/png")
}

enum class UpscaleEngineMode(
    val id: String,
    val label: String,
    val shortLabel: String,
    val subtitle: String
) {
    AUTO(
        id = "auto",
        label = "Otomatis",
        shortLabel = "AUTO",
        subtitle = "Deteksi terbaik, fallback CPU aman"
    ),
    VULKAN_1_3(
        id = "vulkan_1_3",
        label = "Vulkan 1.3",
        shortLabel = "VK 1.3",
        subtitle = "Tile penuh untuk driver 1.3 / mod"
    ),
    VULKAN_1_2(
        id = "vulkan_1_2",
        label = "Vulkan 1.2",
        shortLabel = "VK 1.2",
        subtitle = "Tile aman untuk driver 1.2 / mod"
    ),
    CPU_UNIVERSAL(
        id = "cpu_universal",
        label = "CPU Universal",
        shortLabel = "CPU",
        subtitle = "Stabil di semua chipset kentang"
    )
}

data class GpuCapabilityInfo(
    val supportsVulkan: Boolean,
    val vulkanMajor: Int,
    val vulkanMinor: Int,
    val vulkanVersionLabel: String,
    val vulkanLevel: Int,
    val glEsVersion: String,
    val supportsAgslGpuShader: Boolean,
    val totalRamGb: Double = 6.0,
    val cpuCores: Int = 8,
    val isLowEndDevice: Boolean = false,
    val isIncompleteVulkanDriver: Boolean = false
) {
    val recommendedMaxInputSide: Int
        get() = when {
            totalRamGb <= 3.5 -> 1600
            totalRamGb <= 4.5 -> 2048
            else -> 2560
        }

    val recommendedMaxOutputDim: Int
        get() = when {
            totalRamGb <= 3.5 -> 4096
            totalRamGb <= 4.5 -> 6144
            else -> GpuImageUpscaler.MAX_OUTPUT_DIMENSION
        }

    val activeEngineLabel: String
        get() = effectiveEngineLabel(UpscaleEngineMode.AUTO)

    fun effectiveEngineLabel(mode: UpscaleEngineMode): String = when (mode) {
        UpscaleEngineMode.CPU_UNIVERSAL -> "CPU Universal (Bicubic + CAS)"
        UpscaleEngineMode.VULKAN_1_2 -> if (supportsAgslGpuShader) {
            "Vulkan 1.2 Compat • AGSL GPU"
        } else {
            "CPU Universal (OS < Android 13)"
        }
        UpscaleEngineMode.VULKAN_1_3 -> if (supportsAgslGpuShader) {
            "Vulkan 1.3 • AGSL GPU"
        } else {
            "CPU Universal (OS < Android 13)"
        }
        UpscaleEngineMode.AUTO -> when {
            isIncompleteVulkanDriver ->
                "CPU Ubin Aman (Vulkan Parsial)"
            supportsAgslGpuShader && supportsVulkan && (vulkanMajor > 1 || vulkanMinor >= 3) ->
                "Vulkan $vulkanVersionLabel • AGSL GPU"
            supportsAgslGpuShader && supportsVulkan ->
                "Vulkan $vulkanVersionLabel Compat • AGSL GPU"
            supportsAgslGpuShader -> "GPU AGSL Shader (Auto)"
            supportsVulkan -> "Vulkan $vulkanVersionLabel • CPU Universal"
            else -> "CPU Universal (Bicubic + CAS)"
        }
    }
}

data class UpscaleResult(
    val outputBitmap: Bitmap,
    val previewBitmap: Bitmap,
    val originalWidth: Int,
    val originalHeight: Int,
    val outputWidth: Int,
    val outputHeight: Int,
    val elapsedMs: Long,
    val engineUsed: String,
    val wasCapped: Boolean,
    val megapixels: Double,
    val tilesRendered: Int = 0,
    val tileGridLabel: String = ""
)

data class SavedUpscaleFile(
    val uri: Uri,
    val fileName: String,
    val fileSizeBytes: Long
)

object GpuImageUpscaler {
    const val MAX_OUTPUT_DIMENSION = 8192
    const val MAX_PREVIEW_SIDE = 1600
    private const val MAX_OUTPUT_BITMAP_BYTES_STANDARD = 100L * 1024L * 1024L // ~25 MP ARGB_8888 (safe on phones)
    private const val MAX_OUTPUT_BITMAP_BYTES_LOW_CPU = 64L * 1024L * 1024L   // ~16 MP ARGB_8888 (low-RAM / 4x safe)
    private const val MIN_OUTPUT_BITMAP_BYTES = 16L * 1024L * 1024L           // ~4 MP minimum safety floor
    private const val MIN_AVAILABLE_RAM_BYTES_GUARD = 320L * 1024L * 1024L    // bail out before Android LMK kills app
    private const val TILE_OUT_GPU_STANDARD = 512
    private const val TILE_OUT_GPU_SAFE = 384
    private const val TILE_OUT_GPU_LOW = 320
    private const val TILE_OUT_CPU_STANDARD = 256
    private const val TILE_OUT_CPU_SAFE = 192
    private const val HALO_SRC_PX = 4

    // Real AGSL shader executed on Skia's Vulkan backend on Android 13+ Vulkan devices (incl. Helio G99).
    // Performs 16-tap Catmull-Rom bicubic super-sampling, adaptive noise damping, and
    // FidelityFX CAS-inspired contrast-adaptive sharpening with anti-ringing clamping.
    private const val UPSCALER_AGSL_SHADER = """
        uniform shader uSrc;
        uniform float2 uSrcSize;
        uniform float2 uPatchSize;
        uniform float2 uDstSize;
        uniform float2 uTileOffset;
        uniform float2 uSrcOffset;
        uniform float uSharpness;
        uniform float uDenoise;
        uniform float uEdgeClamp;

        half luma(half3 c) {
            return dot(c, half3(0.2126, 0.7152, 0.0722));
        }

        float cubicWeight(float x) {
            float ax = abs(x);
            if (ax < 1.0) {
                return 1.5 * ax * ax * ax - 2.5 * ax * ax + 1.0;
            } else if (ax < 2.0) {
                return -0.5 * ax * ax * ax + 2.5 * ax * ax - 4.0 * ax + 2.0;
            }
            return 0.0;
        }

        half3 sampleSrc(float2 p) {
            float2 clamped = clamp(p, float2(0.5), uPatchSize - float2(0.5));
            return uSrc.eval(clamped).rgb;
        }

        half3 sampleCatmullRom(float2 srcPos) {
            float2 coord = srcPos - float2(0.5);
            float2 base = floor(coord);
            float2 f = coord - base;

            half3 sum = half3(0.0);
            half wSum = 0.0;
            for (int j = -1; j <= 2; j++) {
                float wy = cubicWeight(float(j) - f.y);
                for (int i = -1; i <= 2; i++) {
                    float wx = cubicWeight(float(i) - f.x);
                    float w = wx * wy;
                    half3 c = sampleSrc(base + float2(float(i), float(j)) + float2(0.5));
                    sum += c * half(w);
                    wSum += half(w);
                }
            }
            return (wSum != 0.0) ? (sum / wSum) : sampleSrc(srcPos);
        }

        half4 main(float2 fragCoord) {
            float2 globalDst = fragCoord + uTileOffset;
            float2 srcPos = (globalDst / uDstSize) * uSrcSize - uSrcOffset;

            half3 baseColor = sampleCatmullRom(srcPos);

            // Neighbor samples for adaptive denoise & CAS sharpening
            half3 n = sampleSrc(srcPos + float2(0.0, -1.0));
            half3 s = sampleSrc(srcPos + float2(0.0, 1.0));
            half3 w = sampleSrc(srcPos + float2(-1.0, 0.0));
            half3 e = sampleSrc(srcPos + float2(1.0, 0.0));

            half lC = luma(baseColor);
            half lN = luma(n);
            half lS = luma(s);
            half lW = luma(w);
            half lE = luma(e);

            // Soft bilateral denoise on flat regions only (preserves crisp edges)
            half thresh = half(0.02 + uDenoise * 0.14);
            half wN = half(1.0) - smoothstep(half(0.0), thresh, abs(lN - lC));
            half wS = half(1.0) - smoothstep(half(0.0), thresh, abs(lS - lC));
            half wW = half(1.0) - smoothstep(half(0.0), thresh, abs(lW - lC));
            half wE = half(1.0) - smoothstep(half(0.0), thresh, abs(lE - lC));
            half dSum = half(1.0) + (wN + wS + wW + wE) * half(uDenoise * 0.65);
            half3 denoised = (baseColor + (n * wN + s * wS + w * wW + e * wE) * half(uDenoise * 0.65)) / dSum;

            // Contrast Adaptive Sharpening (FidelityFX CAS style)
            half3 minRGB = min(denoised, min(min(n, s), min(w, e)));
            half3 maxRGB = max(denoised, max(max(n, s), max(w, e)));
            half3 amp = clamp(min(minRGB, half3(1.0) - maxRGB) / max(maxRGB, half3(0.001)), half3(0.0), half3(1.0));
            half3 wCas = -sqrt(amp) * mix(half3(0.0), half3(0.22), half(uSharpness));

            half3 avg = (n + s + w + e) * half(0.25);
            half3 detail = denoised - avg;
            half3 sharpened = denoised + detail * (half(uSharpness) * half(1.15) - wCas * half(0.6));

            // Anti-ringing clamp tailored by profile (Vector/UI clamps tightly)
            half3 lo = mix(minRGB - half3(0.03), minRGB, half(uEdgeClamp));
            half3 hi = mix(maxRGB + half3(0.03), maxRGB, half(uEdgeClamp));
            half3 finalRGB = clamp(sharpened, max(lo, half3(0.0)), min(hi, half3(1.0)));

            return half4(finalRGB, 1.0);
        }
    """

    fun detectVulkanCapabilities(context: Context): GpuCapabilityInfo {
        val pm = context.packageManager
        val hasVulkan = pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)
        var vulkanLevel = -1
        var vulkanMajor = 0
        var vulkanMinor = 0
        var vulkanVersionLabel = "Tidak Tersedia"

        if (hasVulkan) {
            val levelFeature = pm.systemAvailableFeatures.firstOrNull {
                it.name == PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL
            }
            val versionFeature = pm.systemAvailableFeatures.firstOrNull {
                it.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION
            }
            vulkanLevel = levelFeature?.version ?: 0
            val ver = versionFeature?.version ?: 0
            if (ver > 0) {
                vulkanMajor = (ver shr 22) and 0x3FF
                vulkanMinor = (ver shr 12) and 0x3FF
                vulkanVersionLabel = "$vulkanMajor.$vulkanMinor"
            } else {
                vulkanMajor = 1
                vulkanMinor = 0
                vulkanVersionLabel = "1.0+"
            }
        }

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val glEs = am?.deviceConfigurationInfo?.glEsVersion ?: "2.0"
        val memInfo = ActivityManager.MemoryInfo()
        val totalRamGb = if (am != null) {
            am.getMemoryInfo(memInfo)
            memInfo.totalMem.toDouble() / (1024.0 * 1024.0 * 1024.0)
        } else {
            6.0
        }
        val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val supportsAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        val incompleteVulkan = isIncompleteVulkanHardware(
            hasVulkan = hasVulkan,
            vulkanMajor = vulkanMajor,
            vulkanMinor = vulkanMinor,
            vulkanLevel = vulkanLevel,
            hardware = Build.HARDWARE.orEmpty(),
            board = Build.BOARD.orEmpty(),
            model = Build.MODEL.orEmpty(),
            product = Build.PRODUCT.orEmpty()
        )
        val isLowEnd = totalRamGb <= 4.5 || cpuCores <= 4 || !hasVulkan || !supportsAgsl || incompleteVulkan

        return GpuCapabilityInfo(
            supportsVulkan = hasVulkan,
            vulkanMajor = vulkanMajor,
            vulkanMinor = vulkanMinor,
            vulkanVersionLabel = vulkanVersionLabel,
            vulkanLevel = vulkanLevel,
            glEsVersion = glEs,
            supportsAgslGpuShader = supportsAgsl,
            totalRamGb = totalRamGb,
            cpuCores = cpuCores,
            isLowEndDevice = isLowEnd,
            isIncompleteVulkanDriver = incompleteVulkan
        )
    }

    internal fun isIncompleteVulkanHardware(
        hasVulkan: Boolean,
        vulkanMajor: Int,
        vulkanMinor: Int,
        vulkanLevel: Int,
        hardware: String,
        board: String,
        model: String,
        product: String
    ): Boolean {
        val fingerprint = "$hardware $board $model $product".lowercase()
        val isIvyBridgeOrWaydroid = listOf(
            "ivy", "ivybridge", "hd graphics 2500", "hd graphics 4000",
            "waydroid", "crocus", "llvmpipe", "swiftshader", "goldfish", "ranchu"
        ).any { fingerprint.contains(it) }
        if (isIvyBridgeOrWaydroid && (!hasVulkan || vulkanLevel <= 0 || (vulkanMajor == 1 && vulkanMinor <= 2))) {
            return true
        }
        return hasVulkan && (vulkanMajor < 1 || (vulkanMajor == 1 && vulkanMinor < 2) || (vulkanLevel <= 0 && vulkanMajor == 1 && vulkanMinor <= 2))
    }

    fun decodeBoundedBitmap(context: Context, uri: Uri, maxSide: Int = 2560): Result<Bitmap> =
        runCatching {
            val resolver = context.contentResolver

            // Primary path on API 28+: ImageDecoder handles HEIC/HEIF/AVIF, WebP,
            // and automatic EXIF orientation rotation while allowing bounded decoding.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val decoded = runCatching {
                    val src = ImageDecoder.createSource(resolver, uri)
                    ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        decoder.isMutableRequired = false
                        decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
                        val maxDim = max(info.size.width, info.size.height)
                        if (maxDim > maxSide && maxDim > 0) {
                            val scale = maxSide.toFloat() / maxDim.toFloat()
                            val targetW = (info.size.width * scale).roundToInt().coerceAtLeast(1)
                            val targetH = (info.size.height * scale).roundToInt().coerceAtLeast(1)
                            decoder.setTargetSize(targetW, targetH)
                        }
                    }
                }.getOrNull()
                if (decoded != null) {
                    return@runCatching ensureArgb8888Software(decoded)
                }
            }

            // Fallback (and API 24–27): BitmapFactory bounds pass.
            // decodeStream() always returns null when inJustDecodeBounds = true,
            // so validate openInputStream(uri) separately instead of the return value.
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val boundsStream = resolver.openInputStream(uri)
                ?: error("Tidak dapat membuka file gambar dari galeri.")
            boundsStream.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }

            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
                error("File gambar tidak valid atau format belum didukung.")
            }

            var sampleSize = 1
            while (max(boundsOpts.outWidth / sampleSize, boundsOpts.outHeight / sampleSize) > maxSide) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decodeStream = resolver.openInputStream(uri)
                ?: error("Tidak dapat membuka ulang file gambar.")
            val bitmap = decodeStream.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: error("Gagal memuat gambar dari galeri.")

            ensureArgb8888Software(bitmap)
        }

    private fun ensureArgb8888Software(bitmap: Bitmap): Bitmap {
        val isHardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            bitmap.config == Bitmap.Config.HARDWARE
        return if (!isHardware && bitmap.config == Bitmap.Config.ARGB_8888) {
            bitmap
        } else {
            val copy = bitmap.copy(Bitmap.Config.ARGB_8888, false)
            if (copy != null) {
                if (copy != bitmap && !bitmap.isRecycled) {
                    bitmap.recycle()
                }
                copy
            } else {
                bitmap
            }
        }
    }

    fun resolveTargetDimensions(
        srcW: Int,
        srcH: Int,
        factor: UpscaleFactor,
        maxOutputDim: Int = MAX_OUTPUT_DIMENSION
    ): Triple<Int, Int, Boolean> = resolveSafeTargetDimensions(
        srcW = srcW,
        srcH = srcH,
        factor = factor,
        maxOutputDim = maxOutputDim,
        maxPixelCount = Long.MAX_VALUE
    )

    internal fun resolveSafeTargetDimensions(
        srcW: Int,
        srcH: Int,
        factor: UpscaleFactor,
        maxOutputDim: Int = MAX_OUTPUT_DIMENSION,
        maxPixelCount: Long = Long.MAX_VALUE
    ): Triple<Int, Int, Boolean> {
        val safeSrcW = srcW.coerceAtLeast(1)
        val safeSrcH = srcH.coerceAtLeast(1)
        val rawW = safeSrcW.toLong() * factor.multiplier.toLong()
        val rawH = safeSrcH.toLong() * factor.multiplier.toLong()
        val safeMaxDim = maxOutputDim.coerceIn(1024, MAX_OUTPUT_DIMENSION).toDouble()
        var scale = 1.0

        val maxRaw = max(rawW, rawH).toDouble()
        if (maxRaw > safeMaxDim) {
            scale = min(scale, safeMaxDim / maxRaw)
        }

        val rawPixels = rawW.toDouble() * rawH.toDouble()
        if (maxPixelCount > 0L && rawPixels > maxPixelCount.toDouble()) {
            val pixelScale = kotlin.math.sqrt(maxPixelCount.toDouble() / rawPixels)
            scale = min(scale, pixelScale)
        }

        return if (scale < 0.9999) {
            val cappedW = (rawW * scale).toInt().coerceAtLeast(1)
            val cappedH = (rawH * scale).toInt().coerceAtLeast(1)
            Triple(cappedW, cappedH, true)
        } else {
            Triple(rawW.toInt().coerceAtLeast(1), rawH.toInt().coerceAtLeast(1), false)
        }
    }

    fun resolveTargetDimensionsForDevice(
        context: Context,
        srcW: Int,
        srcH: Int,
        factor: UpscaleFactor,
        lowCpuMode: Boolean
    ): Triple<Int, Int, Boolean> {
        val caps = detectVulkanCapabilities(context)
        val safeMaxDim = if (lowCpuMode) caps.recommendedMaxOutputDim else MAX_OUTPUT_DIMENSION
        val maxPixels = computeSafeMaxOutputPixels(context, lowCpuMode || caps.isLowEndDevice)
        return resolveSafeTargetDimensions(
            srcW = srcW,
            srcH = srcH,
            factor = factor,
            maxOutputDim = safeMaxDim,
            maxPixelCount = maxPixels
        )
    }

    private fun computeSafeMaxOutputPixels(context: Context, constrained: Boolean): Long {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        val hasMemInfo = if (am != null) {
            am.getMemoryInfo(memInfo)
            true
        } else {
            false
        }

        val runtime = Runtime.getRuntime()
        val javaUsed = (runtime.totalMemory() - runtime.freeMemory()).coerceAtLeast(0L)
        val javaFree = (runtime.maxMemory() - javaUsed).coerceAtLeast(0L)

        val ceilingBytes = if (constrained || (hasMemInfo && memInfo.lowMemory)) {
            MAX_OUTPUT_BITMAP_BYTES_LOW_CPU
        } else {
            MAX_OUTPUT_BITMAP_BYTES_STANDARD
        }

        val budgetBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && hasMemInfo) {
            // Android 8+ stores Bitmap pixels in native heap; bound conservatively against availMem so LMK never kills the app
            val ratio = if (constrained || memInfo.lowMemory) 0.14 else 0.18
            val availBudget = (memInfo.availMem * ratio).toLong()
            min(availBudget, ceilingBytes).coerceAtLeast(MIN_OUTPUT_BITMAP_BYTES)
        } else {
            // Pre-Oreo allocates Bitmap pixels inside the Dalvik/ART Java heap
            val heapBudget = (javaFree * 0.35).toLong()
            min(heapBudget, ceilingBytes).coerceAtLeast(MIN_OUTPUT_BITMAP_BYTES)
        }

        return (budgetBytes / 4L).coerceAtLeast(1_048_576L)
    }

    private fun isDeviceMemoryTight(context: Context): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        return memInfo.lowMemory || memInfo.availMem < 700L * 1024L * 1024L
    }

    internal fun buildSafePreviewBitmap(output: Bitmap, maxSide: Int = MAX_PREVIEW_SIDE): Bitmap {
        val srcW = output.width.coerceAtLeast(1)
        val srcH = output.height.coerceAtLeast(1)
        val maxDim = max(srcW, srcH)
        val (pW, pH) = if (maxDim > maxSide) {
            val scale = maxSide.toFloat() / maxDim.toFloat()
            (srcW * scale).roundToInt().coerceAtLeast(1) to (srcH * scale).roundToInt().coerceAtLeast(1)
        } else {
            srcW to srcH
        }
        val preview = Bitmap.createBitmap(pW, pH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(preview)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        canvas.drawBitmap(
            output,
            Rect(0, 0, srcW, srcH),
            Rect(0, 0, pW, pH),
            paint
        )
        return preview
    }

    internal data class TileStats(
        val totalTiles: Int,
        val cols: Int,
        val rows: Int
    ) {
        val gridLabel: String get() = "${cols}×${rows}"
    }

    suspend fun upscale(
        context: Context,
        source: Bitmap,
        factor: UpscaleFactor,
        profile: UpscaleProfile,
        lowCpuMode: Boolean,
        engineMode: UpscaleEngineMode = UpscaleEngineMode.AUTO,
        onProgress: (percent: Int, statusLabel: String) -> Unit
    ): Result<UpscaleResult> = withContext(Dispatchers.Default) {
        var outputBitmap: Bitmap? = null
        var previewBitmap: Bitmap? = null
        try {
            if (source.isRecycled) {
                return@withContext Result.failure(
                    IllegalStateException("Gambar sumber sudah tidak tersedia di memori. Pilih ulang gambar.")
                )
            }
            val startMs = System.currentTimeMillis()
            val caps = detectVulkanCapabilities(context)
            val memoryTight = isDeviceMemoryTight(context)
            val safeMaxDim = if (lowCpuMode || memoryTight || factor == UpscaleFactor.X4 && caps.totalRamGb <= 6.5) {
                caps.recommendedMaxOutputDim
            } else {
                MAX_OUTPUT_DIMENSION
            }
            val maxPixels = computeSafeMaxOutputPixels(
                context,
                lowCpuMode || caps.isLowEndDevice || memoryTight || factor == UpscaleFactor.X4
            )
            val (outW, outH, wasCapped) = resolveSafeTargetDimensions(
                srcW = source.width,
                srcH = source.height,
                factor = factor,
                maxOutputDim = safeMaxDim,
                maxPixelCount = maxPixels
            )

            val needMb = (outW.toLong() * outH.toLong() * 4L) / (1024L * 1024L)
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            val availMb = if (am != null) {
                am.getMemoryInfo(memInfo)
                memInfo.availMem / (1024L * 1024L)
            } else -1L
            AppLogStore.beginOperation(
                "Upscale",
                "${factor.label} ${source.width}x${source.height} -> ${outW}x${outH} (~${needMb}MB, capped=$wasCapped, avail=${availMb}MB, mode=${engineMode.shortLabel}, vk=${caps.vulkanVersionLabel})"
            )

            // Guard allocation with one GC retry if device is near heap threshold
            val allocated = try {
                Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            } catch (oom: OutOfMemoryError) {
                AppLogger.w("Upscale", "OOM saat alokasi ${outW}x${outH}, mencoba GC lalu ulang: ${oom.message}")
                System.gc()
                Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            }
            outputBitmap = allocated

            val gpuFlaggedUnstable = AppLogStore.gpuSafeFallbackEnabled.value
            val autoPrefersSafeCpu = engineMode == UpscaleEngineMode.AUTO && (
                caps.isIncompleteVulkanDriver ||
                    gpuFlaggedUnstable ||
                    memoryTight ||
                    (factor == UpscaleFactor.X4 && caps.totalRamGb <= 6.5)
                )
            val wantsGpu = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                engineMode != UpscaleEngineMode.CPU_UNIVERSAL &&
                !autoPrefersSafeCpu
            val useCompatVk12 = when (engineMode) {
                UpscaleEngineMode.VULKAN_1_2 -> true
                UpscaleEngineMode.VULKAN_1_3 -> false
                UpscaleEngineMode.AUTO -> !(caps.supportsVulkan && (caps.vulkanMajor > 1 || caps.vulkanMinor >= 3))
                UpscaleEngineMode.CPU_UNIVERSAL -> true
            }

            if (autoPrefersSafeCpu) {
                AppLogger.i(
                    "Upscale",
                    "AUTO memilih CPU Ubin Aman (vkParsial=${caps.isIncompleteVulkanDriver}, gpuGuard=$gpuFlaggedUnstable, ram=${"%.1f".format(java.util.Locale.US, caps.totalRamGb)}GB, factor=${factor.label})"
                )
            }

            val gpuTileStats: TileStats? = if (wantsGpu) {
                AppLogStore.updateOperation(
                    "GPU_AGSL",
                    "${factor.label} ${source.width}x${source.height} -> ${outW}x${outH} (compatVk12=$useCompatVk12, vk=${caps.vulkanVersionLabel})"
                )
                runCatching {
                    upscaleWithAgslGpu(
                        context = context,
                        source = source,
                        output = allocated,
                        outW = outW,
                        outH = outH,
                        factor = factor,
                        profile = profile,
                        lowCpuMode = lowCpuMode || memoryTight,
                        isLowRam = caps.totalRamGb <= 4.5 || memoryTight,
                        compatVk12 = useCompatVk12,
                        onProgress = onProgress
                    )
                }.onFailure { gpuErr ->
                    AppLogger.e("GPU_AGSL", "Fallback ke CPU Ubin Aman karena error GPU", gpuErr)
                }.getOrNull()
            } else {
                null
            }

            val finalTileStats: TileStats
            val engineLabel: String
            if (gpuTileStats != null) {
                finalTileStats = gpuTileStats
                engineLabel = when {
                    engineMode == UpscaleEngineMode.VULKAN_1_2 -> "Vulkan 1.2 Compat • AGSL GPU"
                    engineMode == UpscaleEngineMode.VULKAN_1_3 -> "Vulkan 1.3 • AGSL GPU"
                    useCompatVk12 && caps.supportsVulkan -> "Vulkan ${caps.vulkanVersionLabel} Compat • AGSL GPU"
                    caps.supportsVulkan -> "Vulkan ${caps.vulkanVersionLabel} • AGSL GPU"
                    else -> "GPU AGSL Shader"
                }
            } else {
                AppLogStore.updateOperation(
                    "CPU_TILED",
                    "${factor.label} ${source.width}x${source.height} -> ${outW}x${outH} (lowCpu=$lowCpuMode, lowRam=${caps.totalRamGb <= 4.5 || memoryTight})"
                )
                finalTileStats = upscaleTiledCpu(
                    context = context,
                    source = source,
                    output = allocated,
                    outW = outW,
                    outH = outH,
                    factor = factor,
                    profile = profile,
                    lowCpuMode = lowCpuMode || caps.isLowEndDevice || memoryTight,
                    isLowRam = caps.totalRamGb <= 4.5 || memoryTight,
                    onProgress = onProgress
                )
                engineLabel = when {
                    gpuFlaggedUnstable && engineMode == UpscaleEngineMode.AUTO ->
                        "CPU Ubin Aman (Guard GPU)"
                    caps.isIncompleteVulkanDriver && engineMode == UpscaleEngineMode.AUTO ->
                        "CPU Ubin Aman (Vulkan Parsial)"
                    autoPrefersSafeCpu ->
                        "CPU Ubin Aman (${factor.label})"
                    engineMode == UpscaleEngineMode.CPU_UNIVERSAL ->
                        if (lowCpuMode) "CPU Ubin (Hemat Daya)" else "CPU Ubin (Bicubic+CAS)"
                    wantsGpu ->
                        "CPU Ubin (Fallback GPU)"
                    else ->
                        if (lowCpuMode) "CPU Ubin (Hemat Daya)" else "CPU Ubin (Bicubic+CAS)"
                }
            }

            // Build a lightweight preview bitmap so Compose UI never hits the 100 MB Canvas / texture limit on 4×
            previewBitmap = buildSafePreviewBitmap(allocated, MAX_PREVIEW_SIDE)

            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val mp = (outW.toLong() * outH.toLong()) / 1_000_000.0
            AppLogStore.endOperation(
                "Upscale",
                "${outW}x${outH} (${String.format(java.util.Locale.US, "%.1f", mp)}MP) • ${finalTileStats.gridLabel} (${finalTileStats.totalTiles} ubin) • ${elapsed}ms • $engineLabel"
            )
            val result = UpscaleResult(
                outputBitmap = allocated,
                previewBitmap = previewBitmap,
                originalWidth = source.width,
                originalHeight = source.height,
                outputWidth = outW,
                outputHeight = outH,
                elapsedMs = elapsed,
                engineUsed = engineLabel,
                wasCapped = wasCapped,
                megapixels = mp,
                tilesRendered = finalTileStats.totalTiles,
                tileGridLabel = finalTileStats.gridLabel
            )
            // Transfer ownership to caller so catch blocks won't recycle returned bitmaps
            outputBitmap = null
            previewBitmap = null
            Result.success(result)
        } catch (e: CancellationException) {
            AppLogStore.endOperation("Upscale", "Dibatalkan pengguna.")
            previewBitmap?.takeIf { !it.isRecycled }?.recycle()
            outputBitmap?.takeIf { !it.isRecycled }?.recycle()
            throw e
        } catch (oom: OutOfMemoryError) {
            AppLogger.e("Upscale", "OutOfMemoryError saat upscale", oom)
            AppLogStore.endOperation("Upscale")
            previewBitmap?.takeIf { !it.isRecycled }?.recycle()
            outputBitmap?.takeIf { !it.isRecycled }?.recycle()
            Result.failure(
                IllegalStateException("Memori tidak cukup untuk resolusi ini. Aktifkan Mode Hemat CPU atau coba skala 2×.")
            )
        } catch (e: Exception) {
            AppLogger.e("Upscale", "Error saat upscale", e)
            AppLogStore.endOperation("Upscale")
            previewBitmap?.takeIf { !it.isRecycled }?.recycle()
            outputBitmap?.takeIf { !it.isRecycled }?.recycle()
            Result.failure(e)
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private suspend fun upscaleWithAgslGpu(
        context: Context,
        source: Bitmap,
        output: Bitmap,
        outW: Int,
        outH: Int,
        factor: UpscaleFactor,
        profile: UpscaleProfile,
        lowCpuMode: Boolean,
        isLowRam: Boolean,
        compatVk12: Boolean,
        onProgress: (percent: Int, statusLabel: String) -> Unit
    ): TileStats = coroutineScope {
        val srcW = source.width
        val srcH = source.height
        val tileSize = when {
            isLowRam || factor == UpscaleFactor.X4 -> TILE_OUT_GPU_LOW
            compatVk12 || lowCpuMode -> TILE_OUT_GPU_SAFE
            else -> TILE_OUT_GPU_STANDARD
        }
        val modeTag = if (compatVk12) "VK 1.2" else "VK 1.3"
        val cols = (outW + tileSize - 1) / tileSize
        val rows = (outH + tileSize - 1) / tileSize
        val totalTiles = cols * rows

        val outCanvas = Canvas(output)
        val blitPaint = Paint(Paint.FILTER_BITMAP_FLAG)
        val shaderPaint = Paint()
        val shader = RuntimeShader(UPSCALER_AGSL_SHADER)
        val cropRect = Rect()
        val dstRect = Rect()

        val usageFlags = if (compatVk12) {
            HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or
                HardwareBuffer.USAGE_GPU_COLOR_OUTPUT or
                HardwareBuffer.USAGE_CPU_READ_RARELY
        } else {
            HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or
                HardwareBuffer.USAGE_GPU_COLOR_OUTPUT
        }

        // Pool ImageReaders by exact (tw, th) so we create at most 1–4 readers instead of churning 100+ GraphicBuffers on 4×
        val readerPool = HashMap<Long, ImageReader>(4)
        fun getOrCreateReader(w: Int, h: Int): ImageReader {
            val key = (w.toLong() shl 32) or (h.toLong() and 0xFFFFFFFFL)
            return readerPool.getOrPut(key) {
                ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2, usageFlags)
            }
        }

        val renderer = HardwareRenderer().apply { isOpaque = true }
        val node = RenderNode("stockrender_upscale")
        val srgb = ColorSpace.get(ColorSpace.Named.SRGB)
        var lastReaderKey = -1L
        var doneTiles = 0

        try {
            for (ty in 0 until rows) {
                for (tx in 0 until cols) {
                    if (!isActive) throw CancellationException()

                    val dstX = tx * tileSize
                    val dstY = ty * tileSize
                    val tw = min(tileSize, outW - dstX)
                    val th = min(tileSize, outH - dstY)

                    // Source patch with halo padding to avoid seams at tile boundaries
                    val srcX0 = ((dstX.toFloat() / outW) * srcW).toInt() - HALO_SRC_PX
                    val srcY0 = ((dstY.toFloat() / outH) * srcH).toInt() - HALO_SRC_PX
                    val srcX1 = (((dstX + tw).toFloat() / outW) * srcW).toInt() + HALO_SRC_PX + 1
                    val srcY1 = (((dstY + th).toFloat() / outH) * srcH).toInt() + HALO_SRC_PX + 1

                    val clampedX0 = srcX0.coerceIn(0, srcW - 1)
                    val clampedY0 = srcY0.coerceIn(0, srcH - 1)
                    val clampedX1 = srcX1.coerceIn(clampedX0 + 1, srcW)
                    val clampedY1 = srcY1.coerceIn(clampedY0 + 1, srcH)

                    val patchW = clampedX1 - clampedX0
                    val patchH = clampedY1 - clampedY0
                    val srcTile = Bitmap.createBitmap(source, clampedX0, clampedY0, patchW, patchH)

                    val readerKey = (tw.toLong() shl 32) or (th.toLong() and 0xFFFFFFFFL)
                    val imageReader = getOrCreateReader(tw, th)
                    if (readerKey != lastReaderKey) {
                        renderer.setSurface(imageReader.surface)
                        lastReaderKey = readerKey
                    }

                    try {
                        shader.setInputShader(
                            "uSrc",
                            BitmapShader(srcTile, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                        )
                        shader.setFloatUniform("uSrcSize", srcW.toFloat(), srcH.toFloat())
                        shader.setFloatUniform("uPatchSize", patchW.toFloat(), patchH.toFloat())
                        shader.setFloatUniform("uDstSize", outW.toFloat(), outH.toFloat())
                        shader.setFloatUniform("uTileOffset", dstX.toFloat(), dstY.toFloat())
                        shader.setFloatUniform("uSrcOffset", clampedX0.toFloat(), clampedY0.toFloat())
                        shader.setFloatUniform("uSharpness", profile.sharpness)
                        shader.setFloatUniform("uDenoise", profile.denoise)
                        shader.setFloatUniform("uEdgeClamp", profile.edgeClamp)

                        shaderPaint.shader = shader
                        node.setPosition(0, 0, tw, th)
                        val rec = node.beginRecording(tw, th)
                        rec.drawRect(0f, 0f, tw.toFloat(), th.toFloat(), shaderPaint)
                        node.endRecording()

                        renderer.setContentRoot(node)
                        renderer.createRenderRequest().syncAndDraw()

                        val img = imageReader.acquireLatestImage()
                            ?: error("GPU ImageReader tidak mengembalikan frame.")
                        try {
                            // Wait for GPU shader completion before reading back the HardwareBuffer.
                            // Use Bitmap.wrapHardwareBuffer() + copy(ARGB_8888) so ARM Mali AFBC
                            // compressed buffers (e.g. Helio G99) and padded rowStrides are decoded
                            // cleanly by the GPU instead of yielding striped/corrupted noise.
                            runCatching { img.fence.await(Duration.ofSeconds(2)) }
                            val hwBuffer = img.hardwareBuffer
                                ?: error("HardwareBuffer GPU tidak tersedia.")
                            try {
                                val hwBitmap = Bitmap.wrapHardwareBuffer(hwBuffer, srgb)
                                    ?: error("Gagal membungkus HardwareBuffer menjadi Bitmap.")
                                try {
                                    val swBitmap = hwBitmap.copy(Bitmap.Config.ARGB_8888, false)
                                        ?: error("Gagal menyalin hasil shader GPU ke memori CPU.")
                                    try {
                                        cropRect.set(0, 0, tw, th)
                                        dstRect.set(dstX, dstY, dstX + tw, dstY + th)
                                        outCanvas.drawBitmap(swBitmap, cropRect, dstRect, blitPaint)
                                    } finally {
                                        swBitmap.recycle()
                                    }
                                } finally {
                                    hwBitmap.recycle()
                                }
                            } finally {
                                hwBuffer.close()
                            }
                        } finally {
                            img.close()
                            runCatching { renderer.setContentRoot(null) }
                        }
                    } finally {
                        srcTile.recycle()
                    }

                    doneTiles++
                    val pct = ((doneTiles * 100f) / totalTiles).roundToInt().coerceIn(0, 100)
                    onProgress(pct, "$modeTag Ubin • $doneTiles/$totalTiles (${cols}×${rows})")
                    if (doneTiles % 8 == 0 || doneTiles == totalTiles) {
                        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                        val mi = ActivityManager.MemoryInfo()
                        val availMb = if (am != null) {
                            am.getMemoryInfo(mi)
                            mi.availMem / (1024L * 1024L)
                        } else -1L
                        AppLogStore.updateOperation("GPU_AGSL", "Ubin $doneTiles/$totalTiles (${outW}x${outH}) • sisa RAM ${availMb}MB")
                        if (am != null && (mi.lowMemory || mi.availMem < MIN_AVAILABLE_RAM_BYTES_GUARD)) {
                            AppLogger.w("GPU_AGSL", "Memori menipis (${availMb}MB) di ubin $doneTiles/$totalTiles, beralih aman.")
                            error("RAM tersisa sangat rendah (${availMb} MB) saat render GPU.")
                        }
                    }
                    if (compatVk12 && lowCpuMode) {
                        delay(4L)
                    } else if (compatVk12 || lowCpuMode || factor == UpscaleFactor.X4) {
                        delay(2L)
                    }
                }
            }
            TileStats(totalTiles = totalTiles, cols = cols, rows = rows)
        } finally {
            runCatching { renderer.setSurface(null) }
            runCatching { renderer.stop() }
            readerPool.values.forEach { reader -> runCatching { reader.close() } }
            readerPool.clear()
            runCatching { renderer.destroy() }
        }
    }

    private data class CpuTileJob(
        val dstX: Int,
        val dstY: Int,
        val tw: Int,
        val th: Int,
        val patchOriginX: Int,
        val patchOriginY: Int,
        val patchW: Int,
        val patchH: Int,
        val patchPixels: IntArray
    )

    private data class CpuTileOutput(
        val dstX: Int,
        val dstY: Int,
        val tw: Int,
        val th: Int,
        val pixels: IntArray
    )

    internal suspend fun upscaleTiledCpu(
        source: Bitmap,
        output: Bitmap,
        outW: Int,
        outH: Int,
        factor: UpscaleFactor,
        profile: UpscaleProfile,
        lowCpuMode: Boolean,
        isLowRam: Boolean = false,
        context: Context? = null,
        onProgress: (percent: Int, statusLabel: String) -> Unit
    ): TileStats = coroutineScope {
        val srcW = source.width
        val srcH = source.height
        val scaleX = srcW.toFloat() / outW.toFloat()
        val scaleY = srcH.toFloat() / outH.toFloat()

        // True 2D square tiling ("ubin-ubin"): each tile reads only its halo-padded source patch
        // so we never allocate a full-source IntArray or giant full-width row bands.
        val tileSize = if (lowCpuMode || isLowRam || factor == UpscaleFactor.X4) {
            TILE_OUT_CPU_SAFE
        } else {
            TILE_OUT_CPU_STANDARD
        }
        val cols = (outW + tileSize - 1) / tileSize
        val rows = (outH + tileSize - 1) / tileSize
        val totalTiles = cols * rows

        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val workers = when {
            isLowRam || lowCpuMode -> 1
            else -> min(2, cores)
        }

        val coords = ArrayList<Pair<Int, Int>>(totalTiles)
        for (ty in 0 until rows) {
            for (tx in 0 until cols) {
                coords.add(tx to ty)
            }
        }

        var doneTiles = 0
        var idx = 0
        while (idx < coords.size) {
            if (!isActive) throw CancellationException()
            val batchEnd = min(coords.size, idx + workers)

            // Extract only the tiny halo-padded source patches on a single thread before parallel compute
            val batchJobs = ArrayList<CpuTileJob>(batchEnd - idx)
            for (i in idx until batchEnd) {
                val (tx, ty) = coords[i]
                val dstX = tx * tileSize
                val dstY = ty * tileSize
                val tw = min(tileSize, outW - dstX)
                val th = min(tileSize, outH - dstY)

                val firstSrcX = floor((dstX + 0.5f) * scaleX - 0.5f).toInt()
                val lastSrcX = floor((dstX + tw - 1 + 0.5f) * scaleX - 0.5f).toInt()
                val firstSrcY = floor((dstY + 0.5f) * scaleY - 0.5f).toInt()
                val lastSrcY = floor((dstY + th - 1 + 0.5f) * scaleY - 0.5f).toInt()

                val clampedX0 = (firstSrcX - HALO_SRC_PX).coerceIn(0, srcW - 1)
                val clampedY0 = (firstSrcY - HALO_SRC_PX).coerceIn(0, srcH - 1)
                val clampedX1 = (lastSrcX + HALO_SRC_PX + 1).coerceIn(clampedX0 + 1, srcW)
                val clampedY1 = (lastSrcY + HALO_SRC_PX + 1).coerceIn(clampedY0 + 1, srcH)

                val patchW = clampedX1 - clampedX0
                val patchH = clampedY1 - clampedY0
                val patchPixels = IntArray(patchW * patchH)
                source.getPixels(patchPixels, 0, patchW, clampedX0, clampedY0, patchW, patchH)

                batchJobs.add(
                    CpuTileJob(
                        dstX = dstX,
                        dstY = dstY,
                        tw = tw,
                        th = th,
                        patchOriginX = clampedX0,
                        patchOriginY = clampedY0,
                        patchW = patchW,
                        patchH = patchH,
                        patchPixels = patchPixels
                    )
                )
            }

            val completed = if (batchJobs.size == 1) {
                listOf(processCpuTile(batchJobs[0], srcW, srcH, outW, outH, profile))
            } else {
                batchJobs.map { job ->
                    async(Dispatchers.Default) {
                        processCpuTile(job, srcW, srcH, outW, outH, profile)
                    }
                }.awaitAll()
            }

            for (tileOut in completed) {
                output.setPixels(tileOut.pixels, 0, tileOut.tw, tileOut.dstX, tileOut.dstY, tileOut.tw, tileOut.th)
                doneTiles++
            }

            val pct = ((doneTiles * 100f) / totalTiles).roundToInt().coerceIn(0, 100)
            onProgress(pct, "Ubin CPU • $doneTiles/$totalTiles (${cols}×${rows})")
            if (context != null && (doneTiles % 16 == 0 || doneTiles == totalTiles)) {
                val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                val mi = ActivityManager.MemoryInfo()
                if (am != null) {
                    am.getMemoryInfo(mi)
                    AppLogStore.updateOperation("CPU_TILED", "Ubin $doneTiles/$totalTiles • sisa RAM ${mi.availMem / (1024L * 1024L)}MB")
                    if (mi.lowMemory || mi.availMem < MIN_AVAILABLE_RAM_BYTES_GUARD) {
                        AppLogger.w("CPU_TILED", "Memori menipis (${mi.availMem / (1024L * 1024L)}MB) di ubin $doneTiles/$totalTiles, menghentikan agar bebas force close.")
                        error("RAM tersisa sangat rendah (${mi.availMem / (1024L * 1024L)} MB). Tutup aplikasi lain atau gunakan skala 2×.")
                    }
                }
            }
            if (lowCpuMode) delay(2L)
            idx = batchEnd
        }

        TileStats(totalTiles = totalTiles, cols = cols, rows = rows)
    }

    private fun processCpuTile(
        job: CpuTileJob,
        srcW: Int,
        srcH: Int,
        outW: Int,
        outH: Int,
        profile: UpscaleProfile
    ): CpuTileOutput {
        val dst = IntArray(job.tw * job.th)
        renderCpuTile(
            patch = job.patchPixels,
            patchOriginX = job.patchOriginX,
            patchOriginY = job.patchOriginY,
            patchW = job.patchW,
            patchH = job.patchH,
            srcW = srcW,
            srcH = srcH,
            dst = dst,
            outW = outW,
            outH = outH,
            dstX = job.dstX,
            dstY = job.dstY,
            tw = job.tw,
            th = job.th,
            profile = profile
        )
        return CpuTileOutput(job.dstX, job.dstY, job.tw, job.th, dst)
    }

    private fun renderCpuTile(
        patch: IntArray,
        patchOriginX: Int,
        patchOriginY: Int,
        patchW: Int,
        patchH: Int,
        srcW: Int,
        srcH: Int,
        dst: IntArray,
        outW: Int,
        outH: Int,
        dstX: Int,
        dstY: Int,
        tw: Int,
        th: Int,
        profile: UpscaleProfile
    ) {
        val sharpness = profile.sharpness
        val denoise = profile.denoise
        val edgeClamp = profile.edgeClamp
        val thresh = 0.02f + denoise * 0.14f

        val scaleX = srcW.toFloat() / outW.toFloat()
        val scaleY = srcH.toFloat() / outH.toFloat()
        val maxSrcX = srcW - 1
        val maxSrcY = srcH - 1
        val maxPatchX = patchW - 1
        val maxPatchY = patchH - 1

        // Pre-compute horizontal tap positions (in patch-local coordinates) and Catmull-Rom weights for this tile
        val localX0 = IntArray(tw)
        val localX1 = IntArray(tw)
        val localX2 = IntArray(tw)
        val localX3 = IntArray(tw)
        val wx0 = FloatArray(tw)
        val wx1 = FloatArray(tw)
        val wx2 = FloatArray(tw)
        val wx3 = FloatArray(tw)
        for (lx in 0 until tw) {
            val gx = dstX + lx
            val sx = (gx + 0.5f) * scaleX - 0.5f
            val ix = floor(sx).toInt()
            val fx = sx - ix
            localX0[lx] = ((ix - 1).coerceIn(0, maxSrcX) - patchOriginX).coerceIn(0, maxPatchX)
            localX1[lx] = (ix.coerceIn(0, maxSrcX) - patchOriginX).coerceIn(0, maxPatchX)
            localX2[lx] = ((ix + 1).coerceIn(0, maxSrcX) - patchOriginX).coerceIn(0, maxPatchX)
            localX3[lx] = ((ix + 2).coerceIn(0, maxSrcX) - patchOriginX).coerceIn(0, maxPatchX)
            wx0[lx] = catmullRom(-1f - fx)
            wx1[lx] = catmullRom(-fx)
            wx2[lx] = catmullRom(1f - fx)
            wx3[lx] = catmullRom(2f - fx)
        }

        for (ly in 0 until th) {
            val gy = dstY + ly
            val sy = (gy + 0.5f) * scaleY - 0.5f
            val iy = floor(sy).toInt()
            val fy = sy - iy

            val wy0 = catmullRom(-1f - fy)
            val wy1 = catmullRom(-fy)
            val wy2 = catmullRom(1f - fy)
            val wy3 = catmullRom(2f - fy)

            val ry0 = ((iy - 1).coerceIn(0, maxSrcY) - patchOriginY).coerceIn(0, maxPatchY) * patchW
            val ry1 = (iy.coerceIn(0, maxSrcY) - patchOriginY).coerceIn(0, maxPatchY) * patchW
            val ry2 = ((iy + 1).coerceIn(0, maxSrcY) - patchOriginY).coerceIn(0, maxPatchY) * patchW
            val ry3 = ((iy + 2).coerceIn(0, maxSrcY) - patchOriginY).coerceIn(0, maxPatchY) * patchW
            val centerY = iy.coerceIn(0, maxSrcY)
            val nY = ((centerY - 1).coerceIn(0, maxSrcY) - patchOriginY).coerceIn(0, maxPatchY) * patchW
            val sY = ((centerY + 1).coerceIn(0, maxSrcY) - patchOriginY).coerceIn(0, maxPatchY) * patchW
            val cY = (centerY - patchOriginY).coerceIn(0, maxPatchY) * patchW

            val dstRow = ly * tw
            for (lx in 0 until tw) {
                val cx0 = localX0[lx]
                val cx1 = localX1[lx]
                val cx2 = localX2[lx]
                val cx3 = localX3[lx]

                val kx0 = wx0[lx]
                val kx1 = wx1[lx]
                val kx2 = wx2[lx]
                val kx3 = wx3[lx]

                // 4x4 Catmull-Rom accumulation within compact patch cache
                val p00 = patch[ry0 + cx0]; val p01 = patch[ry0 + cx1]; val p02 = patch[ry0 + cx2]; val p03 = patch[ry0 + cx3]
                val p10 = patch[ry1 + cx0]; val p11 = patch[ry1 + cx1]; val p12 = patch[ry1 + cx2]; val p13 = patch[ry1 + cx3]
                val p20 = patch[ry2 + cx0]; val p21 = patch[ry2 + cx1]; val p22 = patch[ry2 + cx2]; val p23 = patch[ry2 + cx3]
                val p30 = patch[ry3 + cx0]; val p31 = patch[ry3 + cx1]; val p32 = patch[ry3 + cx2]; val p33 = patch[ry3 + cx3]

                val r = wy0 * (kx0 * ((p00 ushr 16) and 0xFF) + kx1 * ((p01 ushr 16) and 0xFF) + kx2 * ((p02 ushr 16) and 0xFF) + kx3 * ((p03 ushr 16) and 0xFF)) +
                    wy1 * (kx0 * ((p10 ushr 16) and 0xFF) + kx1 * ((p11 ushr 16) and 0xFF) + kx2 * ((p12 ushr 16) and 0xFF) + kx3 * ((p13 ushr 16) and 0xFF)) +
                    wy2 * (kx0 * ((p20 ushr 16) and 0xFF) + kx1 * ((p21 ushr 16) and 0xFF) + kx2 * ((p22 ushr 16) and 0xFF) + kx3 * ((p23 ushr 16) and 0xFF)) +
                    wy3 * (kx0 * ((p30 ushr 16) and 0xFF) + kx1 * ((p31 ushr 16) and 0xFF) + kx2 * ((p32 ushr 16) and 0xFF) + kx3 * ((p33 ushr 16) and 0xFF))

                val g = wy0 * (kx0 * ((p00 ushr 8) and 0xFF) + kx1 * ((p01 ushr 8) and 0xFF) + kx2 * ((p02 ushr 8) and 0xFF) + kx3 * ((p03 ushr 8) and 0xFF)) +
                    wy1 * (kx0 * ((p10 ushr 8) and 0xFF) + kx1 * ((p11 ushr 8) and 0xFF) + kx2 * ((p12 ushr 8) and 0xFF) + kx3 * ((p13 ushr 8) and 0xFF)) +
                    wy2 * (kx0 * ((p20 ushr 8) and 0xFF) + kx1 * ((p21 ushr 8) and 0xFF) + kx2 * ((p22 ushr 8) and 0xFF) + kx3 * ((p23 ushr 8) and 0xFF)) +
                    wy3 * (kx0 * ((p30 ushr 8) and 0xFF) + kx1 * ((p31 ushr 8) and 0xFF) + kx2 * ((p32 ushr 8) and 0xFF) + kx3 * ((p33 ushr 8) and 0xFF))

                val b = wy0 * (kx0 * (p00 and 0xFF) + kx1 * (p01 and 0xFF) + kx2 * (p02 and 0xFF) + kx3 * (p03 and 0xFF)) +
                    wy1 * (kx0 * (p10 and 0xFF) + kx1 * (p11 and 0xFF) + kx2 * (p12 and 0xFF) + kx3 * (p13 and 0xFF)) +
                    wy2 * (kx0 * (p20 and 0xFF) + kx1 * (p21 and 0xFF) + kx2 * (p22 and 0xFF) + kx3 * (p23 and 0xFF)) +
                    wy3 * (kx0 * (p30 and 0xFF) + kx1 * (p31 and 0xFF) + kx2 * (p32 and 0xFF) + kx3 * (p33 and 0xFF))

                // Neighbor cross for adaptive denoise + CAS anti-ringing sharpening
                val pN = patch[nY + cx1]
                val pS = patch[sY + cx1]
                val pW = patch[cY + cx0]
                val pE = patch[cY + cx2]

                val inv255 = 1f / 255f
                val nR = ((pN ushr 16) and 0xFF) * inv255; val nG = ((pN ushr 8) and 0xFF) * inv255; val nB = (pN and 0xFF) * inv255
                val sR = ((pS ushr 16) and 0xFF) * inv255; val sG = ((pS ushr 8) and 0xFF) * inv255; val sB = (pS and 0xFF) * inv255
                val wR = ((pW ushr 16) and 0xFF) * inv255; val wG = ((pW ushr 8) and 0xFF) * inv255; val wB = (pW and 0xFF) * inv255
                val eR = ((pE ushr 16) and 0xFF) * inv255; val eG = ((pE ushr 8) and 0xFF) * inv255; val eB = (pE and 0xFF) * inv255

                var cR = (r * inv255).coerceIn(0f, 1f)
                var cG = (g * inv255).coerceIn(0f, 1f)
                var cB = (b * inv255).coerceIn(0f, 1f)

                if (denoise > 0f) {
                    val lC = 0.2126f * cR + 0.7152f * cG + 0.0722f * cB
                    val dScale = denoise * 0.65f
                    val invThresh = 1f / thresh
                    val wn = (1f - (abs(0.2126f * nR + 0.7152f * nG + 0.0722f * nB - lC) * invThresh)).coerceIn(0f, 1f) * dScale
                    val ws = (1f - (abs(0.2126f * sR + 0.7152f * sG + 0.0722f * sB - lC) * invThresh)).coerceIn(0f, 1f) * dScale
                    val ww = (1f - (abs(0.2126f * wR + 0.7152f * wG + 0.0722f * wB - lC) * invThresh)).coerceIn(0f, 1f) * dScale
                    val we = (1f - (abs(0.2126f * eR + 0.7152f * eG + 0.0722f * eB - lC) * invThresh)).coerceIn(0f, 1f) * dScale
                    val norm = 1f / (1f + wn + ws + ww + we)
                    cR = (cR + nR * wn + sR * ws + wR * ww + eR * we) * norm
                    cG = (cG + nG * wn + sG * ws + wG * ww + eG * we) * norm
                    cB = (cB + nB * wn + sB * ws + wB * ww + eB * we) * norm
                }

                // CAS-style adaptive sharpening + anti-ringing clamp
                val avgR = (nR + sR + wR + eR) * 0.25f
                val avgG = (nG + sG + wG + eG) * 0.25f
                val avgB = (nB + sB + wB + eB) * 0.25f
                val gain = sharpness * 1.15f

                val minR = min(cR, min(min(nR, sR), min(wR, eR)))
                val maxR = max(cR, max(max(nR, sR), max(wR, eR)))
                val minG = min(cG, min(min(nG, sG), min(wG, eG)))
                val maxG = max(cG, max(max(nG, sG), max(wG, eG)))
                val minB = min(cB, min(min(nB, sB), min(wB, eB)))
                val maxB = max(cB, max(max(nB, sB), max(wB, eB)))

                val margin = (1f - edgeClamp) * 0.04f
                val fR = (cR + (cR - avgR) * gain).coerceIn(max(0f, minR - margin), min(1f, maxR + margin))
                val fG = (cG + (cG - avgG) * gain).coerceIn(max(0f, minG - margin), min(1f, maxG + margin))
                val fB = (cB + (cB - avgB) * gain).coerceIn(max(0f, minB - margin), min(1f, maxB + margin))

                val ri = (fR * 255f + 0.5f).toInt().coerceIn(0, 255)
                val gi = (fG * 255f + 0.5f).toInt().coerceIn(0, 255)
                val bi = (fB * 255f + 0.5f).toInt().coerceIn(0, 255)
                dst[dstRow + lx] = (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
            }
        }
    }

    private fun catmullRom(x: Float): Float {
        val ax = abs(x)
        return when {
            ax < 1f -> 1.5f * ax * ax * ax - 2.5f * ax * ax + 1f
            ax < 2f -> -0.5f * ax * ax * ax + 2.5f * ax * ax - 4f * ax + 2f
            else -> 0f
        }
    }

    suspend fun saveToGallery(
        context: Context,
        bitmap: Bitmap,
        format: UpscaleOutputFormat,
        baseName: String = "stockrender_upscale"
    ): Result<SavedUpscaleFile> = withContext(Dispatchers.IO) {
        runCatching {
            if (bitmap.isRecycled) {
                error("Gambar hasil sudah dibersihkan dari memori. Silakan upscale ulang.")
            }
            val safeStem = baseName.lowercase(java.util.Locale.US)
                .replace(Regex("[^a-z0-9_-]+"), "_")
                .trim('_')
                .ifBlank { "stockrender_upscale" }
            val fileName = "${safeStem}_${bitmap.width}x${bitmap.height}.${format.extension}"
            val compressFormat = when (format) {
                UpscaleOutputFormat.JPEG_95 -> Bitmap.CompressFormat.JPEG
                UpscaleOutputFormat.PNG_LOSSLESS -> Bitmap.CompressFormat.PNG
            }
            val quality = when (format) {
                UpscaleOutputFormat.JPEG_95 -> 95
                UpscaleOutputFormat.PNG_LOSSLESS -> 100
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/StockRender"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("MediaStore tidak mengembalikan URI tujuan.")
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        if (!bitmap.compress(compressFormat, quality, out)) {
                            error("Gagal mengompres gambar output.")
                        }
                    } ?: error("Tidak dapat membuka aliran output.")
                    val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                    resolver.update(uri, done, null, null)
                    val size = resolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: 0L
                    SavedUpscaleFile(uri, fileName, size)
                } catch (e: Exception) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw e
                }
            } else {
                val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "StockRender")
                    .apply { mkdirs() }
                val dest = File(dir, fileName)
                FileOutputStream(dest).use { out ->
                    if (!bitmap.compress(compressFormat, quality, out)) {
                        error("Gagal mengompres gambar output.")
                    }
                }
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    dest
                )
                SavedUpscaleFile(uri, fileName, dest.length())
            }
        }.onFailure { err ->
            AppLogger.e("UpscaleSave", "Gagal menyimpan hasil upscale ${bitmap.width}x${bitmap.height}", err)
        }
    }
}
