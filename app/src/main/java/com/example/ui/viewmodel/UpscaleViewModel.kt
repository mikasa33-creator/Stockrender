package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.image.GpuCapabilityInfo
import com.example.image.GpuImageUpscaler
import com.example.image.SavedUpscaleFile
import com.example.image.UpscaleEngineMode
import com.example.image.UpscaleFactor
import com.example.image.UpscaleOutputFormat
import com.example.image.UpscaleProfile
import com.example.image.UpscaleResult
import com.example.license.ProLicenseManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

sealed interface UpscaleStatus {
    data object Idle : UpscaleStatus
    data class Processing(val percent: Int, val stageLabel: String) : UpscaleStatus
    data class Done(val result: UpscaleResult) : UpscaleStatus
    data class Error(val message: String) : UpscaleStatus
}

data class UpscaleUiState(
    val gpuCapability: GpuCapabilityInfo,
    val sourceUri: Uri? = null,
    val sourceBitmap: Bitmap? = null,
    val sourceLabel: String = "",
    val factor: UpscaleFactor = UpscaleFactor.X2,
    val profile: UpscaleProfile = UpscaleProfile.PHOTO,
    val outputFormat: UpscaleOutputFormat = UpscaleOutputFormat.JPEG_95,
    val engineMode: UpscaleEngineMode = UpscaleEngineMode.AUTO,
    val lowCpuMode: Boolean = true,
    val status: UpscaleStatus = UpscaleStatus.Idle,
    val savedFile: SavedUpscaleFile? = null,
    val isSaving: Boolean = false,
    val message: String? = null
)

class UpscaleViewModel(application: Application) : AndroidViewModel(application) {
    private val licenseManager = ProLicenseManager.getInstance(application)
    private val _uiState = MutableStateFlow(
        UpscaleUiState(
            gpuCapability = GpuImageUpscaler.detectVulkanCapabilities(application)
        )
    )
    val uiState: StateFlow<UpscaleUiState> = _uiState.asStateFlow()

    private var upscaleJob: Job? = null
    private var pickJob: Job? = null

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }

    fun pickImage(uri: Uri) {
        val previousUpscale = upscaleJob
        previousUpscale?.cancel()
        upscaleJob = null
        pickJob?.cancel()
        pickJob = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                GpuImageUpscaler.decodeBoundedBitmap(
                    context = getApplication(),
                    uri = uri,
                    maxSide = _uiState.value.gpuCapability.recommendedMaxInputSide
                )
            }
            result.onSuccess { bmp ->
                val label = uri.lastPathSegment?.substringAfterLast('/') ?: "gambar_input"
                val prevSource = _uiState.value.sourceBitmap
                val prevDone = (_uiState.value.status as? UpscaleStatus.Done)?.result
                _uiState.update { state ->
                    state.copy(
                        sourceUri = uri,
                        sourceBitmap = bmp,
                        sourceLabel = label,
                        status = UpscaleStatus.Idle,
                        savedFile = null,
                        message = "Gambar dimuat (${bmp.width}×${bmp.height} px)."
                    )
                }
                scheduleSafeRecycle(
                    waitForJob = previousUpscale,
                    prevSource,
                    prevDone?.outputBitmap,
                    prevDone?.previewBitmap
                )
            }.onFailure { err ->
                _uiState.update {
                    it.copy(message = "Gagal memuat gambar: ${err.localizedMessage ?: "format tidak didukung"}")
                }
            }
        }
    }

    private fun scheduleSafeRecycle(waitForJob: Job? = null, vararg candidates: Bitmap?) {
        val toRecycle = candidates.filterNotNull().distinct()
        if (toRecycle.isEmpty()) return
        viewModelScope.launch(Dispatchers.Main.immediate) {
            waitForJob?.join()
            // Wait a couple of frames so Compose stops drawing the old ImageBitmap before recycle()
            delay(180L)
            val state = _uiState.value
            val activeDone = (state.status as? UpscaleStatus.Done)?.result
            val activeSet = setOfNotNull(
                state.sourceBitmap,
                activeDone?.outputBitmap,
                activeDone?.previewBitmap
            )
            toRecycle.forEach { bmp ->
                if (bmp !in activeSet && !bmp.isRecycled) {
                    runCatching { bmp.recycle() }
                }
            }
        }
    }

    fun setFactor(factor: UpscaleFactor, onRequirePro: (String) -> Unit = {}) {
        if (factor == UpscaleFactor.X4 && !licenseManager.isPro) {
            onRequirePro("Upscale 4× Ekstra Tajam eksklusif untuk StockRender Pro.")
            return
        }
        _uiState.update { it.copy(factor = factor, savedFile = null) }
    }

    fun setProfile(profile: UpscaleProfile, onRequirePro: (String) -> Unit = {}) {
        val isProProfile = profile == UpscaleProfile.DIGITAL_ART || profile == UpscaleProfile.ULTRA_SHARP
        if (isProProfile && !licenseManager.isPro) {
            onRequirePro("Shader \"${profile.label}\" eksklusif untuk StockRender Pro.")
            return
        }
        _uiState.update { it.copy(profile = profile, savedFile = null) }
    }

    fun enforceFreeLimitsIfNeeded() {
        if (licenseManager.isPro) return
        _uiState.update { s ->
            val safeFactor = if (s.factor == UpscaleFactor.X4) UpscaleFactor.X2 else s.factor
            val safeProfile = if (s.profile == UpscaleProfile.DIGITAL_ART || s.profile == UpscaleProfile.ULTRA_SHARP) {
                UpscaleProfile.PHOTO
            } else s.profile
            if (safeFactor == s.factor && safeProfile == s.profile) s
            else s.copy(factor = safeFactor, profile = safeProfile, savedFile = null)
        }
    }

    fun setOutputFormat(format: UpscaleOutputFormat) {
        _uiState.update { it.copy(outputFormat = format, savedFile = null) }
    }

    fun setEngineMode(mode: UpscaleEngineMode) {
        _uiState.update { it.copy(engineMode = mode) }
    }

    fun setLowCpuMode(enabled: Boolean) {
        _uiState.update { it.copy(lowCpuMode = enabled) }
    }

    fun startUpscale() {
        val current = _uiState.value
        val src = current.sourceBitmap?.takeIf { !it.isRecycled } ?: run {
            _uiState.update { it.copy(message = "Pilih gambar dari galeri terlebih dahulu.") }
            return
        }

        val safeFactor = if (!licenseManager.isPro && current.factor == UpscaleFactor.X4) {
            UpscaleFactor.X2
        } else {
            current.factor
        }
        val safeProfile = if (!licenseManager.isPro &&
            (current.profile == UpscaleProfile.DIGITAL_ART || current.profile == UpscaleProfile.ULTRA_SHARP)
        ) {
            UpscaleProfile.PHOTO
        } else {
            current.profile
        }
        if (safeFactor != current.factor || safeProfile != current.profile) {
            enforceFreeLimitsIfNeeded()
        }

        val previousUpscale = upscaleJob
        previousUpscale?.cancel()
        val prevDone = (current.status as? UpscaleStatus.Done)?.result
        _uiState.update {
            it.copy(
                status = UpscaleStatus.Processing(0, "Menyiapkan ubin render…"),
                savedFile = null,
                message = null
            )
        }
        // Release previous huge 4× output & preview bitmaps immediately after leaving Done state
        // so running 4× repeatedly never doubles peak RAM
        scheduleSafeRecycle(waitForJob = previousUpscale, prevDone?.outputBitmap, prevDone?.previewBitmap)

        upscaleJob = viewModelScope.launch {
            try {
                val res = GpuImageUpscaler.upscale(
                    context = getApplication(),
                    source = src,
                    factor = safeFactor,
                    profile = safeProfile,
                    lowCpuMode = current.lowCpuMode,
                    engineMode = current.engineMode,
                    onProgress = { pct, label ->
                        _uiState.update { s ->
                            if (s.status is UpscaleStatus.Processing) {
                                s.copy(status = UpscaleStatus.Processing(pct, label))
                            } else s
                        }
                    }
                )
                res.onSuccess { upscaleResult ->
                    val sec = String.format(Locale.US, "%.2f", upscaleResult.elapsedMs / 1000.0)
                    val tileSuffix = if (upscaleResult.tileGridLabel.isNotBlank()) {
                        " • ${upscaleResult.tileGridLabel} ubin"
                    } else ""
                    val capSuffix = if (upscaleResult.wasCapped) " • auto-aman RAM" else ""
                    _uiState.update {
                        it.copy(
                            status = UpscaleStatus.Done(upscaleResult),
                            message = "Selesai $sec dtk$tileSuffix$capSuffix (${upscaleResult.engineUsed})."
                        )
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            status = UpscaleStatus.Error(
                                err.localizedMessage ?: "Gagal memproses upscale gambar."
                            )
                        )
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(
                        status = UpscaleStatus.Idle,
                        message = "Proses upscale dibatalkan."
                    )
                }
            }
        }
    }

    fun cancelUpscale() {
        upscaleJob?.cancel()
        upscaleJob = null
    }

    fun saveResult() {
        val current = _uiState.value
        val done = current.status as? UpscaleStatus.Done ?: return
        if (current.isSaving) return
        if (done.result.outputBitmap.isRecycled) {
            _uiState.update {
                it.copy(message = "Gambar hasil sudah dibersihkan dari memori. Silakan upscale ulang.")
            }
            return
        }

        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val stem = current.sourceLabel.substringBeforeLast('.').ifBlank { "stockrender_upscale" }
            val saved = GpuImageUpscaler.saveToGallery(
                context = getApplication(),
                bitmap = done.result.outputBitmap,
                format = current.outputFormat,
                baseName = stem
            )
            saved.onSuccess { file ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        savedFile = file,
                        message = "Disimpan ke Pictures/StockRender/${file.fileName}"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        message = "Gagal menyimpan gambar: ${err.localizedMessage ?: "kesalahan penyimpanan"}"
                    )
                }
            }
        }
    }

    override fun onCleared() {
        pickJob?.cancel()
        upscaleJob?.cancel()
        val state = _uiState.value
        val done = (state.status as? UpscaleStatus.Done)?.result
        // Only recycle the full-resolution outputBitmap here so any departing Compose frame
        // finishing on previewBitmap/sourceBitmap never throws a recycled-bitmap draw error.
        done?.outputBitmap?.takeIf { !it.isRecycled }?.let { runCatching { it.recycle() } }
        super.onCleared()
    }
}
