package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.WebView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiAnimationRepository
import com.example.data.ai.AiAnimationStyle
import com.example.data.ai.AiApiKeyStore
import com.example.data.ai.AiGeneratedPreset
import com.example.data.ai.AiPresetRequest
import com.example.data.ai.AiProvider
import com.example.data.ai.DirectApiAiAnimationRepository
import com.example.data.ai.FirebaseAiAnimationRepository
import com.example.data.local.RenderJobEntity
import com.example.data.local.RenderPresetEntity
import com.example.data.local.SavedHtmlTemplateEntity
import com.example.data.local.StockDatabase
import com.example.data.model.AspectTarget
import com.example.data.model.CinemaColorGrade
import com.example.data.model.ComplianceReport
import com.example.data.model.FrameRateOption
import com.example.data.model.HtmlStockTemplates
import com.example.data.model.HtmlTemplate
import com.example.data.model.RenderConfig
import com.example.data.model.ResolutionTier
import com.example.data.model.VideoCodec
import com.example.data.repository.StockRepository
import com.example.domain.AdobeStockCompliance
import com.example.license.ProLicenseManager
import com.example.license.ProLicenseState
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
    QUALITY,
    PRESETS,
    HISTORY,
    LOGCAT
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
    val aiProvider: AiProvider = AiProvider.FIREBASE_GEMINI,
    val hasGeminiKey: Boolean = false,
    val hasOpenAiKey: Boolean = false,
    val aiKeyMessage: String? = null,
    val aiKeyMessageIsError: Boolean = false,
    val showAiSheet: Boolean = false,
    val aiInitialPrompt: String = "",
    val showMarketSheet: Boolean = false,
    val showProSheet: Boolean = false,
    val statusMessage: String? = null
)

class StockRenderViewModel(application: Application) : AndroidViewModel(application) {
    private val database = StockDatabase.getInstance(application)
    private val repository = StockRepository(
        presetDao = database.presetDao(),
        jobDao = database.jobDao(),
        htmlTemplateDao = database.htmlTemplateDao()
    )
    val licenseManager = ProLicenseManager.getInstance(application)
    val proLicenseState: StateFlow<ProLicenseState> = licenseManager.state
    private val aiApiKeyStore = AiApiKeyStore(application)
    private val firebaseAiRepository: AiAnimationRepository = FirebaseAiAnimationRepository()
    private val directAiRepository: AiAnimationRepository = DirectApiAiAnimationRepository(aiApiKeyStore)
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

    private val _uiState = MutableStateFlow(
        StudioUiState(
            aiProvider = aiApiKeyStore.getSelectedProvider(),
            hasGeminiKey = aiApiKeyStore.hasApiKey(AiProvider.GEMINI_API),
            hasOpenAiKey = aiApiKeyStore.hasApiKey(AiProvider.OPENAI_CHATGPT)
        )
    )
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureBuiltInPresets()
        }
        viewModelScope.launch {
            licenseManager.revalidateStoredLicense(showFeedback = false)
        }
    }

    fun openProSheet(reasonMessage: String? = null) {
        licenseManager.clearFeedback()
        _uiState.update {
            it.copy(
                showProSheet = true,
                statusMessage = reasonMessage ?: it.statusMessage
            )
        }
    }

    fun closeProSheet() {
        licenseManager.clearFeedback()
        _uiState.update { it.copy(showProSheet = false) }
    }

    fun activateProLicense(rawKey: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val ok = licenseManager.activateLicense(rawKey)
            if (ok) {
                onSuccess()
                _uiState.update { it.copy(statusMessage = "StockRender Pro aktif. Semua fitur terbuka.") }
            }
        }
    }

    fun revalidateProLicense() {
        viewModelScope.launch {
            licenseManager.revalidateStoredLicense(showFeedback = true)
        }
    }

    fun deactivateProLicense() {
        licenseManager.deactivateLocalLicense()
        enforceFreeLimitsIfNeeded(statusMessage = "Lisensi Pro dilepas. Pengaturan kembali ke mode Gratis.")
    }

    fun enforceFreeLimitsIfNeeded(statusMessage: String? = null) {
        if (licenseManager.isPro) return
        _uiState.update { state ->
            val safeConfig = sanitizeConfigForTier(state.config, isPro = false)
            if (safeConfig == state.config) {
                if (statusMessage != null) state.copy(statusMessage = statusMessage) else state
            } else {
                state.copy(
                    config = safeConfig,
                    complianceReport = AdobeStockCompliance.evaluateHtml(state.htmlCode, safeConfig),
                    statusMessage = statusMessage ?: state.statusMessage
                )
            }
        }
    }

    private fun sanitizeConfigForTier(cfg: RenderConfig, isPro: Boolean): RenderConfig {
        if (isPro) return cfg
        val safeRes = if (cfg.resolutionTier == ResolutionTier.UHD_4K) ResolutionTier.FHD_1080 else cfg.resolutionTier
        val safeFps = if (cfg.frameRate == FrameRateOption.FPS_60) FrameRateOption.FPS_30 else cfg.frameRate
        val safeBitrate = cfg.bitrateMbps.coerceAtMost(ProLicenseManager.FREE_MAX_BITRATE_MBPS)
        val safeGrade = if (cfg.colorGrade.isPro) CinemaColorGrade.NONE else cfg.colorGrade
        return cfg.copy(
            resolutionTier = safeRes,
            frameRate = safeFps,
            bitrateMbps = safeBitrate,
            colorGrade = safeGrade,
            vignetteEnabled = false
        )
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

    fun openMarketSheet() {
        _uiState.update { it.copy(showMarketSheet = true) }
    }

    fun closeMarketSheet() {
        _uiState.update { it.copy(showMarketSheet = false) }
    }

    fun openAiSheet(initialPrompt: String = "") {
        _uiState.update {
            it.copy(
                showAiSheet = true,
                showMarketSheet = false,
                aiInitialPrompt = initialPrompt,
                activeTab = if (initialPrompt.isNotBlank()) AppTab.STUDIO else it.activeTab,
                aiProvider = aiApiKeyStore.getSelectedProvider(),
                hasGeminiKey = aiApiKeyStore.hasApiKey(AiProvider.GEMINI_API),
                hasOpenAiKey = aiApiKeyStore.hasApiKey(AiProvider.OPENAI_CHATGPT),
                aiKeyMessage = null,
                aiKeyMessageIsError = false
            )
        }
    }

    fun closeAiSheet() {
        _uiState.update {
            it.copy(
                showAiSheet = false,
                aiInitialPrompt = "",
                aiKeyMessage = null,
                aiKeyMessageIsError = false
            )
        }
    }

    fun selectAiProvider(provider: AiProvider) {
        aiApiKeyStore.setSelectedProvider(provider)
        _uiState.update {
            it.copy(
                aiProvider = provider,
                aiKeyMessage = null,
                aiKeyMessageIsError = false,
                aiState = if (it.aiState is AiGenerationState.Error) AiGenerationState.Idle else it.aiState
            )
        }
    }

    fun saveAiApiKey(provider: AiProvider, rawKey: String): Boolean {
        val result = aiApiKeyStore.saveApiKey(provider, rawKey)
        return result.fold(
            onSuccess = {
                _uiState.update {
                    it.copy(
                        hasGeminiKey = aiApiKeyStore.hasApiKey(AiProvider.GEMINI_API),
                        hasOpenAiKey = aiApiKeyStore.hasApiKey(AiProvider.OPENAI_CHATGPT),
                        aiKeyMessage = "API key ${provider.shortLabel} disimpan terenkripsi di perangkat.",
                        aiKeyMessageIsError = false,
                        aiState = if (it.aiState is AiGenerationState.Error) AiGenerationState.Idle else it.aiState
                    )
                }
                true
            },
            onFailure = { err ->
                _uiState.update {
                    it.copy(
                        aiKeyMessage = err.localizedMessage ?: "Gagal menyimpan API key.",
                        aiKeyMessageIsError = true
                    )
                }
                false
            }
        )
    }

    fun clearAiApiKey(provider: AiProvider) {
        aiApiKeyStore.clearApiKey(provider)
        _uiState.update {
            it.copy(
                hasGeminiKey = aiApiKeyStore.hasApiKey(AiProvider.GEMINI_API),
                hasOpenAiKey = aiApiKeyStore.hasApiKey(AiProvider.OPENAI_CHATGPT),
                aiKeyMessage = "API key ${provider.shortLabel} dihapus dari perangkat.",
                aiKeyMessageIsError = false
            )
        }
    }

    fun generateAiAnimation(prompt: String, style: AiAnimationStyle) {
        val current = _uiState.value
        val activeProvider = current.aiProvider
        val activeRepo = if (activeProvider.supportsKeyInput) directAiRepository else firebaseAiRepository
        _uiState.update { it.copy(aiState = AiGenerationState.Generating) }
        viewModelScope.launch {
            try {
                val result = activeRepo.generatePreset(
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
                                err.localizedMessage ?: "Gagal membuat kode animasi dengan ${activeProvider.label}."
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
                            e.localizedMessage ?: "Kesalahan tidak diketahui saat memanggil ${activeProvider.label}."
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
        val requiresPro = preset.resolutionTier == ResolutionTier.UHD_4K.name ||
            preset.frameRate == FrameRateOption.FPS_60.name ||
            preset.bitrateMbps > ProLicenseManager.FREE_MAX_BITRATE_MBPS
        if (requiresPro && !licenseManager.isPro) {
            openProSheet("Preset \"${preset.name}\" memerlukan StockRender Pro.")
            return
        }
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
        if (tier == ResolutionTier.UHD_4K && !licenseManager.isPro) {
            openProSheet("Render 4K UHD eksklusif untuk StockRender Pro.")
            return
        }
        updateConfig { cfg ->
            val maxBitrate = if (licenseManager.isPro) ProLicenseManager.PRO_MAX_BITRATE_MBPS else ProLicenseManager.FREE_MAX_BITRATE_MBPS
            val suggestedBitrate = when (tier) {
                ResolutionTier.UHD_4K -> if (cfg.bitrateMbps < 45) 55 else cfg.bitrateMbps
                ResolutionTier.FHD_1080 -> if (cfg.bitrateMbps > 45 || cfg.bitrateMbps < 18) 25 else cfg.bitrateMbps
                ResolutionTier.HD_720 -> 12
            }.coerceAtMost(maxBitrate)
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
        if (fps == FrameRateOption.FPS_60 && !licenseManager.isPro) {
            openProSheet("Frame rate 60 fps eksklusif untuk StockRender Pro.")
            return
        }
        updateConfig { cfg ->
            val next = cfg.copy(presetId = null, presetName = "Kustom", frameRate = fps)
            val stem = _uiState.value.activeTemplateId ?: "html_footage"
            next.copy(outputFileName = AdobeStockCompliance.suggestHtmlFilename(next, stem))
        }
    }

    fun setBitrateMbps(mbps: Int) {
        val maxAllowed = if (licenseManager.isPro) {
            ProLicenseManager.PRO_MAX_BITRATE_MBPS
        } else {
            ProLicenseManager.FREE_MAX_BITRATE_MBPS
        }
        updateConfig { it.copy(presetId = null, presetName = "Kustom", bitrateMbps = mbps.coerceIn(10, maxAllowed)) }
    }

    fun setColorGrade(grade: CinemaColorGrade) {
        if (grade.isPro && !licenseManager.isPro) {
            openProSheet("Color Grading \"${grade.label}\" eksklusif untuk StockRender Pro.")
            return
        }
        updateConfig { it.copy(colorGrade = grade) }
    }

    fun setVignetteEnabled(enabled: Boolean) {
        if (enabled && !licenseManager.isPro) {
            openProSheet("Cinema Vignette eksklusif untuk StockRender Pro.")
            return
        }
        updateConfig { it.copy(vignetteEnabled = enabled) }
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
        val effectiveConfig = sanitizeConfigForTier(state.config, licenseManager.isPro)
        if (effectiveConfig != state.config) {
            enforceFreeLimitsIfNeeded("Fitur Pro tidak aktif. Render dilanjutkan dengan batas mode Gratis.")
        }
        val (targetW, targetH) = AdobeStockCompliance.resolveHtmlTargetDimensions(effectiveConfig)
        val totalFrames = effectiveConfig.durationSeconds * effectiveConfig.frameRate.fps.toInt()
        val summary = "${targetW}×${targetH} • ${effectiveConfig.codec.shortLabel} • ${effectiveConfig.frameRate.label} • ${effectiveConfig.durationSeconds} dtk"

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
            config = effectiveConfig,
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
        val allowedJobs = if (licenseManager.isPro) targetJobs else targetJobs.take(1)
        return AdobeStockCompliance.buildAdobeStockCsv(allowedJobs)
    }

    override fun onCleared() {
        renderEngine.cancel()
        super.onCleared()
    }
}
