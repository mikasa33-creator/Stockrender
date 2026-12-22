package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.AspectTarget
import com.example.data.model.FrameRateOption
import com.example.data.model.RenderConfig
import com.example.data.model.ResolutionTier
import com.example.data.model.VideoCodec

@Entity(tableName = "render_presets")
data class RenderPresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val resolutionTier: String,
    val aspectTarget: String,
    val codec: String,
    val frameRate: String,
    val bitrateMbps: Int,
    val durationSeconds: Int = 10,
    val removeAudio: Boolean = true,
    val isBuiltIn: Boolean,
    val createdAtMs: Long = System.currentTimeMillis()
) {
    fun toResolutionTier(): ResolutionTier =
        runCatching { ResolutionTier.valueOf(resolutionTier) }.getOrDefault(ResolutionTier.FHD_1080)

    fun toAspectTarget(): AspectTarget =
        runCatching { AspectTarget.valueOf(aspectTarget) }.getOrDefault(AspectTarget.LANDSCAPE_16_9)

    fun toCodec(): VideoCodec =
        runCatching { VideoCodec.valueOf(codec) }.getOrDefault(VideoCodec.H264)

    fun toFrameRate(): FrameRateOption =
        runCatching { FrameRateOption.valueOf(frameRate) }.getOrDefault(FrameRateOption.FPS_30)

    fun applyTo(current: RenderConfig): RenderConfig = current.copy(
        presetId = id,
        presetName = name,
        resolutionTier = toResolutionTier(),
        aspectTarget = toAspectTarget(),
        codec = toCodec(),
        frameRate = toFrameRate(),
        bitrateMbps = bitrateMbps,
        durationSeconds = durationSeconds.coerceIn(5, 60),
        removeAudio = removeAudio
    )
}

@Entity(tableName = "render_jobs")
data class RenderJobEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val outputFileName: String,
    val outputUri: String,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val codecLabel: String,
    val bitrateMbps: Int,
    val fpsLabel: String,
    val fileSizeBytes: Long,
    val audioRemoved: Boolean,
    val toneMappedSdr: Boolean,
    val complianceStatus: String,
    val createdAtMs: Long = System.currentTimeMillis(),
    val title: String = "",
    val keywords: String = "",
    val categoryId: Int = 8, // Graphic Resources default for HTML motion graphics
    val releases: String = ""
)

@Entity(tableName = "saved_html_templates")
data class SavedHtmlTemplateEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val htmlCode: String,
    val suggestedCategoryId: Int = 8,
    val suggestedKeywords: String = "",
    val isAiGenerated: Boolean = true,
    val createdAtMs: Long = System.currentTimeMillis()
)
