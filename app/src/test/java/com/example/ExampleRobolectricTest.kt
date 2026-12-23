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
}
