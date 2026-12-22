package com.example.video

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object VideoInspector {
    private val thumbnailCache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    suspend fun loadThumbnail(context: Context, uriString: String, frameTimeUs: Long = 500_000L): Bitmap? =
        withContext(Dispatchers.IO) {
            thumbnailCache.get(uriString)?.let { return@withContext it }
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context.applicationContext, Uri.parse(uriString))
                val raw = retriever.getFrameAtTime(frameTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(0L)
                if (raw != null) {
                    val maxDim = 320
                    val scale = minOf(
                        maxDim.toFloat() / raw.width.coerceAtLeast(1),
                        maxDim.toFloat() / raw.height.coerceAtLeast(1),
                        1f
                    )
                    val scaled = if (scale < 1f) {
                        Bitmap.createScaledBitmap(
                            raw,
                            (raw.width * scale).toInt().coerceAtLeast(1),
                            (raw.height * scale).toInt().coerceAtLeast(1),
                            true
                        ).also { if (it !== raw) raw.recycle() }
                    } else {
                        raw
                    }
                    thumbnailCache.put(uriString, scaled)
                    scaled
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }
}
