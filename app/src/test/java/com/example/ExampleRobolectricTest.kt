package com.example

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.image.GpuImageUpscaler
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun `decodeBoundedBitmap reads valid image dimensions`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val tmp = File(context.cacheDir, "test_upscale_input.png")
    val src = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888)
    FileOutputStream(tmp).use { out ->
      assertTrue(src.compress(Bitmap.CompressFormat.PNG, 100, out))
    }
    src.recycle()

    val res = GpuImageUpscaler.decodeBoundedBitmap(context, Uri.fromFile(tmp), maxSide = 2560)
    tmp.delete()
    assertTrue("Expected decode success, got: ${res.exceptionOrNull()}", res.isSuccess)
    val bmp = res.getOrThrow()
    assertEquals(64, bmp.width)
    assertEquals(48, bmp.height)
    bmp.recycle()
  }

  @Test
  fun `parseAiPresetJson handles fenced json and rejects blank html`() {
    val fenced = """
      ```json
      {
        "name": "Neon Pulse Loop",
        "description": "Animasi neon futuristik halus",
        "htmlCode": "<!DOCTYPE html><html><body></body></html>",
        "suggestedCategoryId": 19,
        "suggestedKeywords": "neon, abstract, loop"
      }
      ```
    """.trimIndent()
    val parsed = com.example.data.ai.parseAiPresetJson(fenced, "ChatGPT")
    assertTrue("Expected valid preset parse", parsed.isSuccess)
    assertEquals("Neon Pulse Loop", parsed.getOrThrow().name)
    assertEquals(19, parsed.getOrThrow().suggestedCategoryId)

    val emptyHtml = com.example.data.ai.parseAiPresetJson("""{"name":"Test","htmlCode":""}""", "Gemini API")
    assertTrue("Expected failure on blank htmlCode", emptyHtml.isFailure)
  }

  @Test
  fun `ai provider lookup defaults safely to firebase`() {
    assertEquals(
      com.example.data.ai.AiProvider.FIREBASE_GEMINI,
      com.example.data.ai.AiProvider.fromId("unknown_provider")
    )
    assertEquals(
      com.example.data.ai.AiProvider.OPENAI_CHATGPT,
      com.example.data.ai.AiProvider.fromId("openai_chatgpt")
    )
    assertEquals(
      com.example.data.ai.AiProvider.GEMINI_API,
      com.example.data.ai.AiProvider.fromId("gemini_api")
    )
  }

  @Test
  fun `license masking hides sensitive parts`() {
    assertEquals("ABCD••••WXYZ", com.example.license.ProLicenseManager.maskKey("ABCD-1234-WXYZ"))
    assertEquals("••••", com.example.license.ProLicenseManager.maskKey("123456"))
    assertEquals("ae•••@gmail.com", com.example.license.ProLicenseManager.maskEmail("aeckerman33@gmail.com"))
  }

  @Test
  fun `html sandbox injects color grade and vignette when enabled`() {
    val html = "<!DOCTYPE html><html><head></head><body></body></html>"
    val plain = com.example.video.HtmlSandbox.wrapHtml(html, deterministicClock = false)
    assertTrue(!plain.contains("radial-gradient"))

    val graded = com.example.video.HtmlSandbox.wrapHtml(
      rawHtml = html,
      deterministicClock = false,
      colorGrade = com.example.data.model.CinemaColorGrade.LUXURY_GOLD,
      vignetteEnabled = true
    )
    assertTrue(graded.contains("sepia(0.22)"))
    assertTrue(graded.contains("radial-gradient"))
  }

  @Test
  fun `parseVerifyResponse handles valid, refunded, disputed, expired, limit, and 404 mismatch`() {
    val validJson = """
      {"success":true,"uses":2,"purchase":{"email":"buyer@example.com","refunded":false,"chargebacked":false,"disputed":false}}
    """.trimIndent()
    val ok = com.example.license.ProLicenseManager.parseVerifyResponse(200, validJson, enforceMaxUsesBeforeIncrement = true)
    assertTrue("Expected success for active license", ok.isSuccess)
    assertEquals("buyer@example.com", ok.getOrThrow().email)
    assertEquals(2, ok.getOrThrow().uses)

    val maxedJson = """
      {"success":true,"uses":5,"purchase":{"email":"buyer@example.com","refunded":false,"chargebacked":false,"disputed":false}}
    """.trimIndent()
    val maxed = com.example.license.ProLicenseManager.parseVerifyResponse(200, maxedJson, enforceMaxUsesBeforeIncrement = true)
    assertTrue("Expected rejection when uses reached max before increment", maxed.isFailure)
    val allowedAfterIncrement = com.example.license.ProLicenseManager.parseVerifyResponse(200, maxedJson, enforceMaxUsesBeforeIncrement = false)
    assertTrue("Expected success on post-increment step at exact limit", allowedAfterIncrement.isSuccess)

    val refundedJson = """
      {"success":true,"uses":1,"purchase":{"email":"buyer@example.com","refunded":true}}
    """.trimIndent()
    val refunded = com.example.license.ProLicenseManager.parseVerifyResponse(200, refundedJson, enforceMaxUsesBeforeIncrement = true)
    assertTrue("Expected rejection for refunded license", refunded.isFailure)
    assertTrue(refunded.exceptionOrNull()?.message?.contains("refund", ignoreCase = true) == true)

    val disputedJson = """
      {"success":true,"uses":1,"purchase":{"email":"buyer@example.com","chargebacked":false,"disputed":true}}
    """.trimIndent()
    val disputed = com.example.license.ProLicenseManager.parseVerifyResponse(200, disputedJson, enforceMaxUsesBeforeIncrement = true)
    assertTrue("Expected rejection for disputed license", disputed.isFailure)

    val expiredSubJson = """
      {"success":true,"uses":1,"purchase":{"email":"buyer@example.com","subscription_ended_at":"2026-01-01T00:00:00Z"}}
    """.trimIndent()
    val expiredSub = com.example.license.ProLicenseManager.parseVerifyResponse(200, expiredSubJson, enforceMaxUsesBeforeIncrement = false)
    assertTrue("Expected rejection for ended subscription", expiredSub.isFailure)

    val notFoundJson = """
      {"success":false,"message":"That license does not exist for the provided product."}
    """.trimIndent()
    val notFound = com.example.license.ProLicenseManager.parseVerifyResponse(404, notFoundJson, enforceMaxUsesBeforeIncrement = true)
    assertTrue("Expected rejection for 404 product mismatch", notFound.isFailure)
    assertTrue(notFound.exceptionOrNull()?.message?.contains("produk", ignoreCase = true) == true)
  }

  @Test
  fun `quality analyzer separates sharp vs flat images and clusters duplicates`() {
    val w = 32
    val h = 32
    val sharpPixels = IntArray(w * h) { idx ->
      val x = idx % w
      val y = idx / w
      val v = if ((x / 2 + y / 2) % 2 == 0) 220 else 35
      android.graphics.Color.rgb(v, v, v)
    }
    val flatBrightPixels = IntArray(w * h) { android.graphics.Color.rgb(252, 252, 252) }

    val sharpMetrics = com.example.quality.StockQualityAnalyzer.computeMetricsFromArgb(
      argb = sharpPixels,
      sampleWidth = w,
      sampleHeight = h,
      originalWidth = 4000,
      originalHeight = 3000
    )
    val brightMetrics = com.example.quality.StockQualityAnalyzer.computeMetricsFromArgb(
      argb = flatBrightPixels,
      sampleWidth = w,
      sampleHeight = h,
      originalWidth = 800,
      originalHeight = 600
    )

    assertTrue("Sharp pattern should score higher sharpness than flat image", sharpMetrics.sharpnessScore > brightMetrics.sharpnessScore)
    assertTrue("Overexposed white image should show high highlight clipping", brightMetrics.highlightClipPercent > 90.0)

    val (sharpScore, _, _) = com.example.quality.StockQualityAnalyzer.evaluateQuality(sharpMetrics)
    val (brightScore, _, brightVerdict) = com.example.quality.StockQualityAnalyzer.evaluateQuality(brightMetrics)
    assertTrue("Sharp 12MP image should score higher than tiny overexposed image", sharpScore > brightScore)
    assertEquals(com.example.quality.QcVerdict.REJECT_RISK, brightVerdict)

    // Clustering: two identical high-res shots vs one low-res duplicate + one distinct bright shot
    val highResReport = com.example.quality.QcAssetReport(
      id = "a",
      uri = Uri.EMPTY,
      displayName = "sharp_12mp.jpg",
      thumbnail = null,
      metrics = sharpMetrics,
      qualityScore = sharpScore,
      issues = emptyList(),
      verdict = com.example.quality.QcVerdict.READY
    )
    val dupLowScore = highResReport.copy(
      id = "b",
      displayName = "sharp_copy.jpg",
      qualityScore = (sharpScore - 15).coerceAtLeast(1)
    )
    val otherReport = com.example.quality.QcAssetReport(
      id = "c",
      uri = Uri.EMPTY,
      displayName = "white_bg.jpg",
      thumbnail = null,
      metrics = brightMetrics,
      qualityScore = brightScore,
      issues = emptyList(),
      verdict = brightVerdict
    )

    val (clustered, clusters) = com.example.quality.StockQualityAnalyzer.applySimilarityClustering(
      listOf(dupLowScore, highResReport, otherReport),
      thresholdPercent = 78
    )
    assertEquals(1, clusters.size)
    assertEquals("a", clusters.first().winnerId)
    val copyOut = clustered.first { it.id == "b" }
    assertEquals(com.example.quality.QcVerdict.DUPLICATE, copyOut.verdict)
    val winnerOut = clustered.first { it.id == "a" }
    assertTrue(winnerOut.isClusterWinner)
  }

  @Test
  fun `mapFirebaseAiError produces actionable messages`() {
    val appCheck = com.example.data.ai.mapFirebaseAiError(Exception("HTTP 403 App Check token is invalid"))
    assertTrue(appCheck.contains("App Check", ignoreCase = true))
    assertTrue(appCheck.contains("Gemini API", ignoreCase = true))

    val quota = com.example.data.ai.mapFirebaseAiError(Exception("HTTP 429 RESOURCE_EXHAUSTED quota exceeded"))
    assertTrue(quota.contains("429"))

    val busy = com.example.data.ai.mapFirebaseAiError(Exception("HTTP 503 Service unavailable"))
    assertTrue(busy.contains("sibuk", ignoreCase = true))
  }

  @Test
  fun `resolveSafeTargetDimensions caps by max dimension and pixel budget`() {
    val (dimW, dimH, dimCapped) = GpuImageUpscaler.resolveSafeTargetDimensions(
      srcW = 2400,
      srcH = 1600,
      factor = com.example.image.UpscaleFactor.X4,
      maxOutputDim = 6144,
      maxPixelCount = Long.MAX_VALUE
    )
    assertTrue("Expected dimension cap", dimCapped)
    assertEquals(6144, dimW)
    assertEquals(4096, dimH)

    val (pixW, pixH, pixCapped) = GpuImageUpscaler.resolveSafeTargetDimensions(
      srcW = 2000,
      srcH = 2000,
      factor = com.example.image.UpscaleFactor.X4,
      maxOutputDim = 8192,
      maxPixelCount = 16_000_000L
    )
    assertTrue("Expected pixel budget cap", pixCapped)
    assertTrue("Expected total pixels within budget, got ${pixW.toLong() * pixH}", pixW.toLong() * pixH <= 16_000_000L)
    assertEquals(pixW, pixH)

    val (okW, okH, okCapped) = GpuImageUpscaler.resolveSafeTargetDimensions(
      srcW = 1000,
      srcH = 800,
      factor = com.example.image.UpscaleFactor.X2,
      maxOutputDim = 6144,
      maxPixelCount = 24_000_000L
    )
    assertTrue("Expected no cap for modest 2x target", !okCapped)
    assertEquals(2000, okW)
    assertEquals(1600, okH)
  }

  @Test
  fun `buildSafePreviewBitmap bounds oversized 4x bitmaps`() {
    val big = Bitmap.createBitmap(2400, 1200, Bitmap.Config.ARGB_8888)
    val preview = GpuImageUpscaler.buildSafePreviewBitmap(big, maxSide = 1600)
    assertEquals(1600, preview.width)
    assertEquals(800, preview.height)
    preview.recycle()
    big.recycle()
  }

  @Test
  fun `upscaleTiledCpu renders multiple 2D tiles seamlessly without boundary jumps`() = kotlinx.coroutines.test.runTest {
    val srcW = 120
    val srcH = 100
    val src = Bitmap.createBitmap(srcW, srcH, Bitmap.Config.ARGB_8888)
    val pixels = IntArray(srcW * srcH)
    for (y in 0 until srcH) {
      for (x in 0 until srcW) {
        val r = (x * 255) / (srcW - 1)
        val g = (y * 255) / (srcH - 1)
        val b = ((x + y) * 127) / (srcW + srcH - 2)
        pixels[y * srcW + x] = android.graphics.Color.rgb(r, g, b)
      }
    }
    src.setPixels(pixels, 0, srcW, 0, 0, srcW, srcH)

    val outW = srcW * 4 // 480 -> crosses 192px tile boundary at x=192 and x=384
    val outH = srcH * 4 // 400 -> crosses 192px tile boundary at y=192 and y=384
    val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)

    val stats = GpuImageUpscaler.upscaleTiledCpu(
      source = src,
      output = out,
      outW = outW,
      outH = outH,
      factor = com.example.image.UpscaleFactor.X4,
      profile = com.example.image.UpscaleProfile.PHOTO,
      lowCpuMode = true,
      isLowRam = true,
      onProgress = { _, _ -> }
    )

    assertEquals("Expected 3x3 2D tile grid for 480x400 with 192px tiles", "3×3", stats.gridLabel)
    assertEquals(9, stats.totalTiles)

    // Check smooth gradient continuity across vertical seam x = 191 <-> 192 and horizontal seam y = 191 <-> 192
    for (y in 20 until outH - 20 step 15) {
      val left = out.getPixel(191, y)
      val right = out.getPixel(192, y)
      val diff = kotlin.math.abs(android.graphics.Color.red(left) - android.graphics.Color.red(right)) +
        kotlin.math.abs(android.graphics.Color.green(left) - android.graphics.Color.green(right)) +
        kotlin.math.abs(android.graphics.Color.blue(left) - android.graphics.Color.blue(right))
      assertTrue("Vertical tile seam discontinuity at y=$y diff=$diff", diff <= 6)
    }
    for (x in 20 until outW - 20 step 15) {
      val top = out.getPixel(x, 191)
      val bottom = out.getPixel(x, 192)
      val diff = kotlin.math.abs(android.graphics.Color.red(top) - android.graphics.Color.red(bottom)) +
        kotlin.math.abs(android.graphics.Color.green(top) - android.graphics.Color.green(bottom)) +
        kotlin.math.abs(android.graphics.Color.blue(top) - android.graphics.Color.blue(bottom))
      assertTrue("Horizontal tile seam discontinuity at x=$x diff=$diff", diff <= 6)
    }

    out.recycle()
    src.recycle()
  }
}
