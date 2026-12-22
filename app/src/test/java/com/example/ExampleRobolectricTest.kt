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
}
