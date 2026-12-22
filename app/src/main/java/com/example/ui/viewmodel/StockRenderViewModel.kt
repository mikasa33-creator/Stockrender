package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.WebView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiAnimationRepository
import com.example.data.ai.AiAnimationStyle
import com.example.data.ai.AiGeneratedPreset
import com.example.data.ai.AiPresetRequest
import com.example.data.ai.FirebaseAiAnimationRepository
import com.example.data.local.RenderJobEntity
import com.example.data.local.RenderPresetEntity
import com.example.data.local.SavedHtmlTemplateEntity
import com.example.data.local.StockDatabase
import com.example.data.model.AspectTarget
import com.example.data.model.ComplianceReport
import com.example.data.model.FrameRateOption
import com.example.data.model.HtmlStockTemplates
import com.example.data.model.HtmlTemplate
import com.example.data.model.RenderConfig
import com.example.data.model.ResolutionTier
import com.example.data.model.VideoCodec
import com.example.data.repository.StockRepository
import com.example.domain.AdobeStockCompliance
import com.example.video.HtmlRenderCallback
import com.example.video.HtmlRenderSuccess
import com.example.video.HtmlVideoRenderEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class AppTab {
    STUDIO,
    UPSCALE,
    PRESETS,
    HISTORY
}

sealed interface RenderStatus {
    data object Idle : RenderStatus
    data class Rendering(
        val currentFrame: Int,
        val totalFrames: Int,
        val percent: Int,
        val elapsedMs: Long,
        val etaMs: Long,
        val targetSummary: String,
        val previewBitmap: Bitmap? = null
    ) : RenderStatus
    data class Success(
        val jobId: Long,
        val fileName: String,
        val outputUri: String,
        val width: Int,
        val height: Int,
        val durationMs: Long,
        val fileSizeBytes: Long,
        val actualFps: Int,
        val fallbackNote: String? = null
    ) : RenderStatus
    data class Error(val message: String) : RenderStatus
}

sealed interface AiGenerationState {
    data object Idle : AiGenerationState
    data object Generating : AiGenerationState
    data class Success(val preset: AiGeneratedPreset) : AiGenerationState
    data class Error(val message: String) : AiGenerationState
}

data class StudioUiState(
    val activeTab: AppTab = AppTab.STUDIO,
    val htmlCode: String = HtmlStockTemplates.DEFAULT.html,
    val activeTemplateId: String? = HtmlStockTemplates.DEFAULT.id,
    val suggestedTitle: String = HtmlStockTemplates.DEFAULT.name,
    val suggestedCategoryId: Int = HtmlStockTemplates.DEFAULT.suggestedCategoryId,
    val suggestedKeywords: String = HtmlStockTemplates.DEFAULT.suggestedKeywords,
    val previewReloadToken: Int = 0,
    val config: RenderConfig = RenderConfig(),
    val complianceReport: ComplianceReport = AdobeStockCompliance.evaluateHtml(
        HtmlStockTemplates.DEFAULT.html,
        RenderConfig()
    ),
    val renderStatus: RenderStatus = RenderStatus.Idle,
    val aiState: AiGenerationState = AiGenerationState.Idle,
    val showAiSheet: Boolean = false,
    val statusMessage: String? = null
)

class StockRenderViewModel(application: Application) : AndroidViewModel(application) {
    private val database = StockDatabase.getInstance(application)
    private val repository = StockRepository(
        presetDao = database.presetDao(),
        jobDao = database.jobDao(),
        htmlTemplateDao = database.htmlTemplateDao()
    )
    private val aiRepository: AiAnimationRepository = FirebaseAiAnimationRepository()
    private val renderEngine = HtmlVideoRenderEngine(application, viewModelScope)

    val presets: StateFlow<List<RenderPresetEntity>> = repository.presets
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = StockDatabase.BUILT_IN_PRESETS
        )

    val savedTemplates: StateFlow<List<SavedHtmlTemplateEntity>> = repository.savedHtmlTemplates
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val jobs: StateFlow<List<RenderJobEntity>> = repository.jobs
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureBuiltInPresets()
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun clearMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun dismissRenderStatus() {
        _uiState.update { it.copy(renderStatus = RenderStatus.Idle) }
    }

    fun openAiSheet() {
        _uiState.update { it.copy(showAiSheet = true) }
    }

    fun closeAiSheet() {
        _uiState.update { it.copy(showAiSheet = false) }
    }

    fun generateAiAnimation(prompt: String, style: AiAnimationStyle) {
        val current = _uiState.value
        _uiState.update { it.copy(aiState = AiGenerationState.Generating) }
        viewModelScope.launch {
            try {
                val result = aiRepository.generatePreset(
                    AiPresetRequest(
                        prompt = prompt,
                        style = style,
                        aspectTarget = current.config.aspectTarget,
                        durationSeconds = current.config.durationSeconds
                    )
                )
                result.onSuccess { generated ->
                    _uiState.update { it.copy(aiState = AiGenerationState.Success(generated)) }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            aiState = AiGenerationState.Error(
                                err.localizedMessage ?: "Gagal membuat kode animasi dengan Gemini AI."
                            )
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        aiState = AiGenerationState.Error(
                            e.localizedMessage ?: "Kesalahan tidak diketahui saat memanggil Gemini AI."
                        )
                    )
                }
            }
        }
    }

    fun applyAiPresetToStudio(preset: AiGeneratedPreset) {
        _uiState.update { state ->
            val slug = preset.name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "ai_motion" }
            val nextFileName = AdobeStockCompliance.suggestHtmlFilename(state.config, slug)
            val nextConfig = state.config.copy(outputFileName = nextFileName)
            state.copy(
                htmlCode = preset.htmlCode,
                activeTemplateId = null,
                suggestedTitle = preset.name,
                suggestedCategoryId = preset.suggestedCategoryId,
                suggestedKeywords = preset.suggestedKeywords,
                config = nextConfig,
                previewReloadToken = state.previewReloadToken + 1,
                complianceReport = AdobeStockCompliance.evaluateHtml(preset.htmlCode, nextConfig),
                showAiSheet = false,
                activeTab = AppTab.STUDIO,
                statusMessage = "Animasi AI \"${preset.name}\" dimuat ke Studio."
            )
        }
    }

    fun saveAiPresetAsTemplate(preset: AiGeneratedPreset) {
        viewModelScope.launch {
            val entity = SavedHtmlTemplateEntity(
                id = "ai_${UUID.randomUUID()}",
                name = preset.name,
                description = preset.description,
                htmlCode = preset.htmlCode,
                suggestedCategoryId = preset.suggestedCategoryId,
                suggestedKeywords = preset.suggestedKeywords,
                isAiGenerated = true
            )
            repository.saveHtmlTemplate(entity)
            _uiState.update { it.copy(statusMessage = "Disimpan ke Koleksi Animasi: \"${preset.name}\".") }
        }
    }

    fun selectSavedTemplate(entity: SavedHtmlTemplateEntity, navigateToStudio: Boolean = false) {
        _uiState.update { state ->
            val slug = entity.name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "ai_motion" }
            val nextFileName = AdobeStockCompliance.suggestHtmlFilename(state.config, slug)
            val nextConfig = state.config.copy(outputFileName = nextFileName)
            state.copy(
                htmlCode = entity.htmlCode,
                activeTemplateId = entity.id,
                suggestedTitle = entity.name,
                suggestedCategoryId = entity.suggestedCategoryId,
                suggestedKeywords = entity.suggestedKeywords,
                config = nextConfig,
                previewReloadToken = state.previewReloadToken + 1,
                complianceReport = AdobeStockCompliance.evaluateHtml(entity.htmlCode, nextConfig),
                activeTab = if (navigateToStudio) AppTab.STUDIO else state.activeTab,
                statusMessage = "Animasi \"${entity.name}\" dimuat."
            )
        }
    }

    fun deleteSavedTemplate(id: String) {
        viewModelScope.launch {
            repository.deleteHtmlTemplate(id)
            _uiState.update { it.copy(statusMessage = "Animasi tersimpan dihapus.") }
        }
    }

    fun updateHtmlCode(code: String) {
        _uiState.update { state ->
            state.copy(
                htmlCode = code,
                activeTemplateId = null,
                complianceReport = AdobeStockCompliance.evaluateHtml(code, state.config)
            )
        }
    }

    fun selectTemplate(template: HtmlTemplate) {
        _uiState.update { state ->
            val nextFileName = AdobeStockCompliance.suggestHtmlFilename(
                state.config,
                template.id
            )
            val nextConfig = state.config.copy(outputFileName = nextFileName)
            state.copy(
                htmlCode = template.html,
                activeTemplateId = template.id,
                suggestedTitle = template.name,
                suggestedCategoryId = template.suggestedCategoryId,
                suggestedKeywords = template.suggestedKeywords,
                config = nextConfig,
                previewReloadToken = state.previewReloadToken + 1,
                complianceReport = AdobeStockCompliance.evaluateHtml(template.html, nextConfig),
                statusMessage = "Template \"${template.name}\" dimuat."
            )
        }
    }

    fun clearHtmlCode() {
        val blank = """
<!DOCTYPE html>
<html>
<head>
<style>
  html, body { margin: 0; width: 100%; height: 100%; overflow: hidden; background: #090b10; }
</style>
</head>
<body>
  <!-- Tempel kode animasi HTML / CSS / Canvas / JS di sini -->
</body>
</html>
        """.trimIndent()
        _uiState.update { state ->
            state.copy(
                htmlCode = blank,
                activeTemplateId = null,
                suggestedTitle = "Custom Motion Footage",
                suggestedKeywords = "",
                previewReloadToken = state.previewReloadToken + 1,
                complianceReport = AdobeStockCompliance.evaluateHtml(blank, state.config)
            )
        }
    }

    fun importHtmlFromUri(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val context = getApplication<Application>()
                    val maxBytes = 1024 * 1024
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val bytes = stream.readBytes()
                        if (bytes.size > maxBytes) {
                            error("Ukuran file HTML terlalu besar (maks 1 MB).")
                        }
                        bytes.toString(Charsets.UTF_8)
                    } ?: error("Tidak dapat membaca file.")
                }
            }
            result.onSuccess { text ->
                _uiState.update { state ->
                    state.copy(
                        htmlCode = text,
                        activeTemplateId = null,
                        previewReloadToken = state.previewReloadToken + 1,
                        complianceReport = AdobeStockCompliance.evaluateHtml(text, state.config),
                        statusMessage = "File HTML berhasil diimpor."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(statusMessage = "Gagal impor HTML: ${err.localizedMessage ?: "kesalahan baca file"}")
                }
            }
        }
    }

    fun reloadPreview() {
        _uiState.update { it.copy(previewReloadToken = it.previewReloadToken + 1) }
    }

    fun applyPreset(preset: RenderPresetEntity, navigateToStudio: Boolean = false) {
        _uiState.update { state ->
            val updatedConfig = preset.applyTo(state.config)
            val baseStem = state.activeTemplateId ?: "html_footage"
            val finalConfig = updatedConfig.copy(
                outputFileName = AdobeStockCompliance.suggestHtmlFilename(updatedConfig, baseStem)
            )
            state.copy(
                config = finalConfig,
                complianceReport = AdobeStockCompliance.evaluateHtml(state.htmlCode, finalConfig),
                activeTab = if (navigateToStudio) AppTab.STUDIO else state.activeTab,
                statusMessage = if (navigateToStudio) "Preset \"${preset.name}\" diterapkan." else null
            )
        }
    }

    private fun updateConfig(transform: (RenderConfig) -> RenderConfig) {
        _uiState.update { state ->
            val updated = transform(state.config)
            state.copy(
                config = updated,
                complianceReport = AdobeStockCompliance.evaluateHtml(state.htmlCode, updated)
            )
        }
    }

    fun setResolutionTier(tier: ResolutionTier) {
        updateConfig { cfg ->
            val suggestedBitrate = when (tier) {
                ResolutionTier.UHD_4K -> if (cfg.bitrateMbps < 45) 55 else cfg.bitrateMbps
                ResolutionTier.FHD_1080 -> if (cfg.bitrateMbps > 45 || cfg.bitrateMbps < 18) 25 else cfg.bitrateMbps
                ResolutionTier.HD_720 -> 12
            }
            val next = cfg.copy(
                presetId = null,
                presetName = "Kustom",
                resolutionTier = tier,
                bitrateMbps = suggestedBitrate
            )
            val stem = _uiState.value.activeTemplateId ?: "html_footage"
            next.copy(outputFileName = AdobeStockCompliance.suggestHtmlFilename(next, stem))
        }
    }

    fun setAspectTarget(aspect: AspectTarget) {
        updateConfig {
            it.copy(presetId = null, presetName = "Kustom", aspectTarget = aspect)
        }
    }

    fun setCodec(codec: VideoCodec) {
        updateConfig { it.copy(presetId = null, presetName = "Kustom", codec = codec) }
    }

    fun setFrameRate(fps: FrameRateOption) {
        updateConfig { cfg ->
            val next = cfg.copy(presetId = null, presetName = "Kustom", frameRate = fps)
            val stem = _uiState.value.activeTemplateId ?: "html_footage"
            next.copy(outputFileName = AdobeStockCompliance.suggestHtmlFilename(next, stem))
        }
    }

    fun setBitrateMbps(mbps: Int) {
        updateConfig { it.copy(presetId = null, presetName = "Kustom", bitrateMbps = mbps.coerceIn(10, 100)) }
    }

    fun setDurationSeconds(seconds: Int) {
        updateConfig { it.copy(durationSeconds = seconds.coerceIn(5, 60)) }
    }

    fun setOutputFileName(name: String) {
        updateConfig { it.copy(outputFileName = name) }
    }

    fun setLowCpuMode(enabled: Boolean) {
        updateConfig { it.copy(lowCpuMode = enabled) }
    }

    fun startHtmlRender(hostWebView: WebView) {
        val state = _uiState.value
        if (state.htmlCode.isBlank()) {
            _uiState.update { it.copy(statusMessage = "Masukkan kode HTML terlebih dahulu.") }
            return
        }
        val (targetW, targetH) = AdobeStockCompliance.resolveHtmlTargetDimensions(state.config)
        val totalFrames = state.config.durationSeconds * state.config.frameRate.fps.toInt()
        val summary = "${targetW}×${targetH} • ${state.config.codec.shortLabel} • ${state.config.frameRate.label} • ${state.config.durationSeconds} dtk"

        _uiState.update {
            it.copy(
                renderStatus = RenderStatus.Rendering(
                    currentFrame = 0,
                    totalFrames = totalFrames,
                    percent = 0,
                    elapsedMs = 0L,
                    etaMs = 0L,
                    targetSummary = summary,
                    previewBitmap = null
                ),
                statusMessage = null
            )
        }

        renderEngine.startRender(
            rawHtml = state.htmlCode,
            config = state.config,
            hostWebView = hostWebView,
            callback = object : HtmlRenderCallback {
                override fun onProgress(
                    currentFrame: Int,
                    totalFrames: Int,
                    percent: Int,
                    elapsedMs: Long,
                    etaMs: Long,
                    previewBitmap: Bitmap?
                ) {
                    _uiState.update { s ->
                        val cur = s.renderStatus
                        if (cur is RenderStatus.Rendering) {
                            s.copy(
                                renderStatus = cur.copy(
                                    currentFrame = currentFrame,
                                    totalFrames = totalFrames,
                                    percent = percent,
                                    elapsedMs = elapsedMs,
                                    etaMs = etaMs,
                                    previewBitmap = previewBitmap ?: cur.previewBitmap
                                )
                            )
                        } else s
                    }
                }

                override fun onSuccess(result: HtmlRenderSuccess) {
                    val currentState = _uiState.value
                    val compliance = AdobeStockCompliance.evaluateHtml(currentState.htmlCode, currentState.config)
                    viewModelScope.launch {
                        val jobId = repository.insertRenderJob(
                            RenderJobEntity(
                                outputFileName = result.outputFileName,
                                outputUri = result.savedUri.toString(),
                                width = result.width,
                                height = result.height,
                                durationMs = result.durationMs,
                                codecLabel = currentState.config.codec.shortLabel,
                                bitrateMbps = result.actualBitrateMbps,
                                fpsLabel = "${result.actualFps} fps",
                                fileSizeBytes = result.fileSizeBytes,
                                audioRemoved = true,
                                toneMappedSdr = true,
                                complianceStatus = compliance.overallLevel.name,
                                title = currentState.suggestedTitle.ifBlank {
                                    result.outputFileName.substringBeforeLast('.').replace('_', ' ')
                                },
                                keywords = currentState.suggestedKeywords,
                                categoryId = currentState.suggestedCategoryId
                            )
                        )
                        _uiState.update {
                            it.copy(
                                renderStatus = RenderStatus.Success(
                                    jobId = jobId,
                                    fileName = result.outputFileName,
                                    outputUri = result.savedUri.toString(),
                                    width = result.width,
                                    height = result.height,
                                    durationMs = result.durationMs,
                                    fileSizeBytes = result.fileSizeBytes,
                                    actualFps = result.actualFps,
                                    fallbackNote = result.fallbackNote
                                )
                            )
                        }
                    }
                }

                override fun onError(message: String) {
                    _uiState.update { it.copy(renderStatus = RenderStatus.Error(message)) }
                }

                override fun onCancelled() {
                    _uiState.update {
                        it.copy(
                            renderStatus = RenderStatus.Idle,
                            statusMessage = "Render dibatalkan."
                        )
                    }
                }
            }
        )
    }

    fun cancelRender() {
        renderEngine.cancel()
    }

    fun saveCustomPreset(
        name: String,
        description: String,
        resolutionTier: ResolutionTier,
        aspectTarget: AspectTarget,
        codec: VideoCodec,
        frameRate: FrameRateOption,
        bitrateMbps: Int,
        durationSeconds: Int
    ) {
        viewModelScope.launch {
            val preset = RenderPresetEntity(
                id = "custom_${UUID.randomUUID()}",
                name = name.trim().ifBlank { "Preset Kustom" },
                description = description.trim().ifBlank {
                    "${resolutionTier.shortLabel} • ${aspectTarget.shortLabel} • ${frameRate.label} • ${durationSeconds} dtk"
                },
                resolutionTier = resolutionTier.name,
                aspectTarget = aspectTarget.name,
                codec = codec.name,
                frameRate = frameRate.name,
                bitrateMbps = bitrateMbps.coerceIn(10, 100),
                durationSeconds = durationSeconds.coerceIn(5, 60),
                removeAudio = true,
                isBuiltIn = false
            )
            repository.saveCustomPreset(preset)
            _uiState.update { it.copy(statusMessage = "Preset \"${preset.name}\" disimpan.") }
        }
    }

    fun deleteCustomPreset(id: String) {
        viewModelScope.launch {
            repository.deleteCustomPreset(id)
            _uiState.update { it.copy(statusMessage = "Preset kustom dihapus.") }
        }
    }

    fun updateJobMetadata(job: RenderJobEntity) {
        viewModelScope.launch {
            repository.updateRenderJob(job)
            _uiState.update { it.copy(statusMessage = "Metadata CSV diperbarui.") }
        }
    }

    fun deleteJob(job: RenderJobEntity) {
        viewModelScope.launch {
            repository.deleteRenderJob(job.id)
            _uiState.update { it.copy(statusMessage = "Riwayat render dihapus.") }
        }
    }

    fun buildBatchCsv(targetJobs: List<RenderJobEntity>): String {
        return AdobeStockCompliance.buildAdobeStockCsv(targetJobs)
    }

    override fun onCleared() {
        renderEngine.cancel()
        super.onCleared()
    }
}
