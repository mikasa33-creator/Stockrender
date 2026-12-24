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
}
