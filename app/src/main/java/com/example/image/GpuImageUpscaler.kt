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
import kotlin.math.abs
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
    val isLowEndDevice: Boolean = false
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
    val originalWidth: Int,
    val originalHeight: Int,
    val outputWidth: Int,
    val outputHeight: Int,
    val elapsedMs: Long,
    val engineUsed: String,
    val wasCapped: Boolean,
    val megapixels: Double
)

data class SavedUpscaleFile(
    val uri: Uri,
    val fileName: String,
    val fileSizeBytes: Long
)

object GpuImageUpscaler {
    const val MAX_OUTPUT_DIMENSION = 8192
    private const val TILE_OUT_GPU = 1024
    private const val TILE_OUT_CPU = 256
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
        val isLowEnd = totalRamGb <= 4.5 || cpuCores <= 4 || !hasVulkan || !supportsAgsl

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
            isLowEndDevice = isLowEnd
        )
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
    ): Triple<Int, Int, Boolean> {
        val rawW = srcW * factor.multiplier
        val rawH = srcH * factor.multiplier
        val safeMax = maxOutputDim.coerceIn(1024, MAX_OUTPUT_DIMENSION)
        val maxRaw = max(rawW, rawH)
        return if (maxRaw > safeMax) {
            val scale = safeMax.toFloat() / maxRaw.toFloat()
            val cappedW = (rawW * scale).roundToInt().coerceAtLeast(1)
            val cappedH = (rawH * scale).roundToInt().coerceAtLeast(1)
            Triple(cappedW, cappedH, true)
        } else {
            Triple(rawW, rawH, false)
        }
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
        try {
            val startMs = System.currentTimeMillis()
            val caps = detectVulkanCapabilities(context)
            val safeMaxDim = if (lowCpuMode) caps.recommendedMaxOutputDim else MAX_OUTPUT_DIMENSION
            val (outW, outH, wasCapped) = resolveTargetDimensions(
                srcW = source.width,
                srcH = source.height,
                factor = factor,
                maxOutputDim = safeMaxDim
            )

            val outputBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val wantsGpu = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                engineMode != UpscaleEngineMode.CPU_UNIVERSAL
            val useCompatVk12 = when (engineMode) {
                UpscaleEngineMode.VULKAN_1_2 -> true
                UpscaleEngineMode.VULKAN_1_3 -> false
                UpscaleEngineMode.AUTO -> !(caps.supportsVulkan && (caps.vulkanMajor > 1 || caps.vulkanMinor >= 3))
                UpscaleEngineMode.CPU_UNIVERSAL -> true
            }

            val gpuSuccess = if (wantsGpu) {
                runCatching {
                    upscaleWithAgslGpu(
                        source = source,
                        output = outputBitmap,
                        outW = outW,
                        outH = outH,
                        profile = profile,
                        lowCpuMode = lowCpuMode,
                        compatVk12 = useCompatVk12,
                        onProgress = onProgress
                    )
                }.isSuccess
            } else {
                false
            }

            val engineLabel = when {
                gpuSuccess && engineMode == UpscaleEngineMode.VULKAN_1_2 ->
                    "Vulkan 1.2 Compat • AGSL GPU"
                gpuSuccess && engineMode == UpscaleEngineMode.VULKAN_1_3 ->
                    "Vulkan 1.3 • AGSL GPU"
                gpuSuccess && useCompatVk12 && caps.supportsVulkan ->
                    "Vulkan ${caps.vulkanVersionLabel} Compat • AGSL GPU"
                gpuSuccess && caps.supportsVulkan ->
                    "Vulkan ${caps.vulkanVersionLabel} • AGSL GPU"
                gpuSuccess ->
                    "GPU AGSL Shader"
                else -> {
                    upscaleTiledCpu(
                        source = source,
                        output = outputBitmap,
                        outW = outW,
                        outH = outH,
                        profile = profile,
                        lowCpuMode = lowCpuMode || caps.isLowEndDevice,
                        isLowRam = caps.totalRamGb <= 4.5,
                        onProgress = onProgress
                    )
                    when {
                        engineMode == UpscaleEngineMode.CPU_UNIVERSAL ->
                            if (lowCpuMode) "CPU Universal (Hemat Daya)" else "CPU Universal (Bicubic+CAS)"
                        wantsGpu ->
                            "CPU Universal (Fallback GPU)"
                        else ->
                            if (lowCpuMode) "CPU Universal (Hemat Daya)" else "CPU Universal (Bicubic+CAS)"
                    }
                }
            }

            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val mp = (outW.toLong() * outH.toLong()) / 1_000_000.0
            Result.success(
                UpscaleResult(
                    outputBitmap = outputBitmap,
                    originalWidth = source.width,
                    originalHeight = source.height,
                    outputWidth = outW,
                    outputHeight = outH,
                    elapsedMs = elapsed,
                    engineUsed = engineLabel,
                    wasCapped = wasCapped,
                    megapixels = mp
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: OutOfMemoryError) {
            Result.failure(IllegalStateException("Memori tidak cukup untuk resolusi ini. Coba skala 2×."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private suspend fun upscaleWithAgslGpu(
        source: Bitmap,
        output: Bitmap,
        outW: Int,
        outH: Int,
        profile: UpscaleProfile,
        lowCpuMode: Boolean,
        compatVk12: Boolean,
        onProgress: (percent: Int, statusLabel: String) -> Unit
    ) = coroutineScope {
        val srcW = source.width
        val srcH = source.height
        val tileSize = when {
            compatVk12 && lowCpuMode -> 512
            compatVk12 -> 640
            lowCpuMode -> 768
            else -> TILE_OUT_GPU
        }
        val modeTag = if (compatVk12) "VK 1.2" else "VK 1.3"
        val cols = (outW + tileSize - 1) / tileSize
        val rows = (outH + tileSize - 1) / tileSize
        val totalTiles = cols * rows

        val outCanvas = Canvas(output)
        val blitPaint = Paint(Paint.FILTER_BITMAP_FLAG)
        val shader = RuntimeShader(UPSCALER_AGSL_SHADER)

        val renderer = HardwareRenderer().apply { isOpaque = true }
        val node = RenderNode("stockrender_upscale")
        val srgb = ColorSpace.get(ColorSpace.Named.SRGB)
        var doneTiles = 0

        try {
            for (ty in 0 until rows) {
                for (tx in 0 until cols) {
                    if (!isActive) throw CancellationException()

                    val dstX = tx * tileSize
                    val dstY = ty * tileSize
                    val tw = min(tileSize, outW - dstX)
                    val th = min(tileSize, outH - dstY)

                    // Compute source region with halo padding to avoid tile seams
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

                    val usageFlags = if (compatVk12) {
                        HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or
                            HardwareBuffer.USAGE_GPU_COLOR_OUTPUT or
                            HardwareBuffer.USAGE_CPU_READ_RARELY
                    } else {
                        HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or
                            HardwareBuffer.USAGE_GPU_COLOR_OUTPUT
                    }
                    val imageReader = ImageReader.newInstance(
                        tw,
                        th,
                        PixelFormat.RGBA_8888,
                        2,
                        usageFlags
                    )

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

                        node.setPosition(0, 0, tw, th)
                        val rec = node.beginRecording(tw, th)
                        val p = Paint().apply { this.shader = shader }
                        rec.drawRect(0f, 0f, tw.toFloat(), th.toFloat(), p)
                        node.endRecording()

                        renderer.setContentRoot(node)
                        renderer.setSurface(imageReader.surface)
                        renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()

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
                                        val crop = android.graphics.Rect(0, 0, tw, th)
                                        val dst = android.graphics.Rect(dstX, dstY, dstX + tw, dstY + th)
                                        outCanvas.drawBitmap(swBitmap, crop, dst, blitPaint)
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
                        }
                    } finally {
                        imageReader.close()
                        srcTile.recycle()
                    }

                    doneTiles++
                    val pct = ((doneTiles * 100f) / totalTiles).roundToInt().coerceIn(0, 100)
                    onProgress(pct, "$modeTag Shader • Tile $doneTiles/$totalTiles")
                    if (compatVk12 && lowCpuMode) {
                        delay(5L)
                    } else if (compatVk12 || lowCpuMode) {
                        delay(3L)
                    }
                }
            }
        } finally {
            runCatching { renderer.destroy() }
        }
    }

    private suspend fun upscaleTiledCpu(
        source: Bitmap,
        output: Bitmap,
        outW: Int,
        outH: Int,
        profile: UpscaleProfile,
        lowCpuMode: Boolean,
        isLowRam: Boolean = false,
        onProgress: (percent: Int, statusLabel: String) -> Unit
    ) = coroutineScope {
        val srcW = source.width
        val srcH = source.height
        val srcPixels = IntArray(srcW * srcH)
        source.getPixels(srcPixels, 0, srcW, 0, 0, srcW, srcH)

        val tileH = if (lowCpuMode || isLowRam) 128 else TILE_OUT_CPU
        val rowBands = (outH + tileH - 1) / tileH
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val workers = when {
            isLowRam && lowCpuMode -> 1.coerceAtLeast(min(2, cores / 2))
            lowCpuMode -> min(2, cores)
            else -> cores.coerceIn(1, 4)
        }

        var doneBands = 0
        var bandIdx = 0
        while (bandIdx < rowBands) {
            if (!isActive) throw CancellationException()
            val batchEnd = min(rowBands, bandIdx + workers)
            val jobs = (bandIdx until batchEnd).map { b ->
                async(Dispatchers.Default) {
                    val yStart = b * tileH
                    val yEnd = min(outH, yStart + tileH)
                    val bh = yEnd - yStart
                    val bandOut = IntArray(outW * bh)
                    renderCpuBand(
                        src = srcPixels,
                        srcW = srcW,
                        srcH = srcH,
                        dst = bandOut,
                        outW = outW,
                        outH = outH,
                        yStart = yStart,
                        yEnd = yEnd,
                        profile = profile
                    )
                    Triple(yStart, bh, bandOut)
                }
            }
            val completed = jobs.awaitAll()
            for ((yStart, bh, bandOut) in completed) {
                output.setPixels(bandOut, 0, outW, 0, yStart, outW, bh)
                doneBands++
            }
            val pct = ((doneBands * 100f) / rowBands).roundToInt().coerceIn(0, 100)
            onProgress(pct, "CPU Tiled • Blok $doneBands/$rowBands")
            if (lowCpuMode) delay(3L)
            bandIdx = batchEnd
        }
    }

    private fun renderCpuBand(
        src: IntArray,
        srcW: Int,
        srcH: Int,
        dst: IntArray,
        outW: Int,
        outH: Int,
        yStart: Int,
        yEnd: Int,
        profile: UpscaleProfile
    ) {
        val sharpness = profile.sharpness
        val denoise = profile.denoise
        val edgeClamp = profile.edgeClamp
        val thresh = 0.02f + denoise * 0.14f

        val scaleX = srcW.toFloat() / outW.toFloat()
        val scaleY = srcH.toFloat() / outH.toFloat()

        // Pre-compute horizontal tap positions and weights for every x in outW
        val xBaseIdx = IntArray(outW)
        val wx0 = FloatArray(outW)
        val wx1 = FloatArray(outW)
        val wx2 = FloatArray(outW)
        val wx3 = FloatArray(outW)
        for (x in 0 until outW) {
            val sx = (x + 0.5f) * scaleX - 0.5f
            val ix = kotlin.math.floor(sx).toInt()
            val fx = sx - ix
            xBaseIdx[x] = ix
            wx0[x] = catmullRom(-1f - fx)
            wx1[x] = catmullRom(-fx)
            wx2[x] = catmullRom(1f - fx)
            wx3[x] = catmullRom(2f - fx)
        }

        val maxX = srcW - 1
        val maxY = srcH - 1

        for (y in yStart until yEnd) {
            val sy = (y + 0.5f) * scaleY - 0.5f
            val iy = kotlin.math.floor(sy).toInt()
            val fy = sy - iy

            val wy0 = catmullRom(-1f - fy)
            val wy1 = catmullRom(-fy)
            val wy2 = catmullRom(1f - fy)
            val wy3 = catmullRom(2f - fy)

            val ry0 = (iy - 1).coerceIn(0, maxY) * srcW
            val ry1 = iy.coerceIn(0, maxY) * srcW
            val ry2 = (iy + 1).coerceIn(0, maxY) * srcW
            val ry3 = (iy + 2).coerceIn(0, maxY) * srcW
            val centerY = iy.coerceIn(0, maxY)
            val nY = (centerY - 1).coerceIn(0, maxY) * srcW
            val sY = (centerY + 1).coerceIn(0, maxY) * srcW
            val cY = centerY * srcW

            val dstRow = (y - yStart) * outW
            for (x in 0 until outW) {
                val ix = xBaseIdx[x]
                val cx0 = (ix - 1).coerceIn(0, maxX)
                val cx1 = ix.coerceIn(0, maxX)
                val cx2 = (ix + 1).coerceIn(0, maxX)
                val cx3 = (ix + 2).coerceIn(0, maxX)

                val lx0 = wx0[x]
                val lx1 = wx1[x]
                val lx2 = wx2[x]
                val lx3 = wx3[x]

                var r = 0f
                var g = 0f
                var b = 0f

                // 4x4 Catmull-Rom accumulation (inlined for Helio G99 cache efficiency)
                val p00 = src[ry0 + cx0]; val p01 = src[ry0 + cx1]; val p02 = src[ry0 + cx2]; val p03 = src[ry0 + cx3]
                val p10 = src[ry1 + cx0]; val p11 = src[ry1 + cx1]; val p12 = src[ry1 + cx2]; val p13 = src[ry1 + cx3]
                val p20 = src[ry2 + cx0]; val p21 = src[ry2 + cx1]; val p22 = src[ry2 + cx2]; val p23 = src[ry2 + cx3]
                val p30 = src[ry3 + cx0]; val p31 = src[ry3 + cx1]; val p32 = src[ry3 + cx2]; val p33 = src[ry3 + cx3]

                r += wy0 * (lx0 * ((p00 ushr 16) and 0xFF) + lx1 * ((p01 ushr 16) and 0xFF) + lx2 * ((p02 ushr 16) and 0xFF) + lx3 * ((p03 ushr 16) and 0xFF))
                r += wy1 * (lx0 * ((p10 ushr 16) and 0xFF) + lx1 * ((p11 ushr 16) and 0xFF) + lx2 * ((p12 ushr 16) and 0xFF) + lx3 * ((p13 ushr 16) and 0xFF))
                r += wy2 * (lx0 * ((p20 ushr 16) and 0xFF) + lx1 * ((p21 ushr 16) and 0xFF) + lx2 * ((p22 ushr 16) and 0xFF) + lx3 * ((p23 ushr 16) and 0xFF))
                r += wy3 * (lx0 * ((p30 ushr 16) and 0xFF) + lx1 * ((p31 ushr 16) and 0xFF) + lx2 * ((p32 ushr 16) and 0xFF) + lx3 * ((p33 ushr 16) and 0xFF))

                g += wy0 * (lx0 * ((p00 ushr 8) and 0xFF) + lx1 * ((p01 ushr 8) and 0xFF) + lx2 * ((p02 ushr 8) and 0xFF) + lx3 * ((p03 ushr 8) and 0xFF))
                g += wy1 * (lx0 * ((p10 ushr 8) and 0xFF) + lx1 * ((p11 ushr 8) and 0xFF) + lx2 * ((p12 ushr 8) and 0xFF) + lx3 * ((p13 ushr 8) and 0xFF))
                g += wy2 * (lx0 * ((p20 ushr 8) and 0xFF) + lx1 * ((p21 ushr 8) and 0xFF) + lx2 * ((p22 ushr 8) and 0xFF) + lx3 * ((p23 ushr 8) and 0xFF))
                g += wy3 * (lx0 * ((p30 ushr 8) and 0xFF) + lx1 * ((p31 ushr 8) and 0xFF) + lx2 * ((p32 ushr 8) and 0xFF) + lx3 * ((p33 ushr 8) and 0xFF))

                b += wy0 * (lx0 * (p00 and 0xFF) + lx1 * (p01 and 0xFF) + lx2 * (p02 and 0xFF) + lx3 * (p03 and 0xFF))
                b += wy1 * (lx0 * (p10 and 0xFF) + lx1 * (p11 and 0xFF) + lx2 * (p12 and 0xFF) + lx3 * (p13 and 0xFF))
                b += wy2 * (lx0 * (p20 and 0xFF) + lx1 * (p21 and 0xFF) + lx2 * (p22 and 0xFF) + lx3 * (p23 and 0xFF))
                b += wy3 * (lx0 * (p30 and 0xFF) + lx1 * (p31 and 0xFF) + lx2 * (p32 and 0xFF) + lx3 * (p33 and 0xFF))

                // Neighbor cross for adaptive denoise + CAS anti-ringing sharpening
                val pN = src[nY + cx1]
                val pS = src[sY + cx1]
                val pW = src[cY + cx0]
                val pE = src[cY + cx2]

                val nR = ((pN ushr 16) and 0xFF) / 255f; val nG = ((pN ushr 8) and 0xFF) / 255f; val nB = (pN and 0xFF) / 255f
                val sR = ((pS ushr 16) and 0xFF) / 255f; val sG = ((pS ushr 8) and 0xFF) / 255f; val sB = (pS and 0xFF) / 255f
                val wR = ((pW ushr 16) and 0xFF) / 255f; val wG = ((pW ushr 8) and 0xFF) / 255f; val wB = (pW and 0xFF) / 255f
                val eR = ((pE ushr 16) and 0xFF) / 255f; val eG = ((pE ushr 8) and 0xFF) / 255f; val eB = (pE and 0xFF) / 255f

                var cR = (r / 255f).coerceIn(0f, 1f)
                var cG = (g / 255f).coerceIn(0f, 1f)
                var cB = (b / 255f).coerceIn(0f, 1f)

                if (denoise > 0f) {
                    val lC = 0.2126f * cR + 0.7152f * cG + 0.0722f * cB
                    val dScale = denoise * 0.65f
                    val wn = (1f - (abs(0.2126f * nR + 0.7152f * nG + 0.0722f * nB - lC) / thresh)).coerceIn(0f, 1f) * dScale
                    val ws = (1f - (abs(0.2126f * sR + 0.7152f * sG + 0.0722f * sB - lC) / thresh)).coerceIn(0f, 1f) * dScale
                    val ww = (1f - (abs(0.2126f * wR + 0.7152f * wG + 0.0722f * wB - lC) / thresh)).coerceIn(0f, 1f) * dScale
                    val we = (1f - (abs(0.2126f * eR + 0.7152f * eG + 0.0722f * eB - lC) / thresh)).coerceIn(0f, 1f) * dScale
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
                dst[dstRow + x] = Color.rgb(ri, gi, bi)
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
            val safeStem = baseName.lowercase()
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
        }
    }
}
