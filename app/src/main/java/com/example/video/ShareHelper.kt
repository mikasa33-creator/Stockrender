package com.example.video

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object ShareHelper {
    fun shareVideo(context: Context, uriString: String, title: String) {
        val uri = Uri.parse(uriString)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Bagikan Video Footage"))
    }

    suspend fun shareCsv(context: Context, csvContent: String, fileName: String = "adobe_stock_metadata.csv") {
        val safeName = File(fileName).name
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "adobe_stock_metadata.csv" }
            .let { if (it.endsWith(".csv", ignoreCase = true)) it else "$it.csv" }
        val uri = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, safeName)
            file.writeText(csvContent, Charsets.UTF_8)
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Metadata CSV Adobe Stock")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Ekspor CSV Adobe Stock").apply {
            if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun shareImage(context: Context, uriString: String, title: String, mimeType: String) {
        val uri = Uri.parse(uriString)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Bagikan Gambar Upscale"))
    }

    suspend fun shareTextFile(
        context: Context,
        content: String,
        fileName: String = "stockrender_logcat.txt",
        chooserTitle: String = "Bagikan Logcat StockRender"
    ) {
        val safeName = File(fileName).name
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "stockrender_logcat.txt" }
            .let { if (it.endsWith(".txt", ignoreCase = true) || it.endsWith(".log", ignoreCase = true)) it else "$it.txt" }
        val uri = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, safeName)
            file.writeText(content, Charsets.UTF_8)
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, chooserTitle)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
