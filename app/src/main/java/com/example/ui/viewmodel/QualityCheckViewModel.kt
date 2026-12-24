package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.license.ProLicenseManager
import com.example.quality.QcAssetReport
import com.example.quality.QcBatchSummary
import com.example.quality.QcCluster
import com.example.quality.QcFilter
import com.example.quality.QcVerdict
import com.example.quality.SimilaritySensitivity
import com.example.quality.StockQualityAnalyzer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class QualityCheckUiState(
    val isAnalyzing: Boolean = false,
    val progressDone: Int = 0,
    val progressTotal: Int = 0,
    val reports: List<QcAssetReport> = emptyList(),
    val clusters: List<QcCluster> = emptyList(),
    val summary: QcBatchSummary = QcBatchSummary(),
    val sensitivity: SimilaritySensitivity = SimilaritySensitivity.NORMAL,
    val activeFilter: QcFilter = QcFilter.ALL,
    val selectedForZoom: QcAssetReport? = null,
    val zoomBitmap: Bitmap? = null,
    val isLoadingZoom: Boolean = false,
    val message: String? = null
)

class QualityCheckViewModel(application: Application) : AndroidViewModel(application) {
    private val licenseManager = ProLicenseManager.getInstance(application)
    private val _uiState = MutableStateFlow(QualityCheckUiState())
    val uiState: StateFlow<QualityCheckUiState> = _uiState.asStateFlow()

    private var analyzeJob: Job? = null
    private var zoomJob: Job? = null

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }

    fun analyzeUris(
        uris: List<Uri>,
        onRequirePro: (String) -> Unit = {}
    ) {
        if (uris.isEmpty()) return
        val maxAllowed = if (licenseManager.isPro) PRO_MAX_BATCH else FREE_MAX_BATCH
        val limitedUris = if (uris.size > maxAllowed) {
            if (!licenseManager.isPro) {
                onRequirePro("Batch > $FREE_MAX_BATCH gambar eksklusif untuk StockRender Pro (maks $PRO_MAX_BATCH gambar per cek).")
            }
            uris.take(maxAllowed)
        } else {
            uris
        }

        analyzeJob?.cancel()
        // Recycle old thumbnails before starting a new batch
        val oldReports = _uiState.value.reports
        _uiState.update {
            it.copy(
                isAnalyzing = true,
                progressDone = 0,
                progressTotal = limitedUris.size,
                reports = emptyList(),
                clusters = emptyList(),
                summary = QcBatchSummary(),
                activeFilter = QcFilter.ALL,
                selectedForZoom = null,
                zoomBitmap = null,
                message = if (uris.size > maxAllowed && !licenseManager.isPro) {
                    "Mode Gratis menganalisis $FREE_MAX_BATCH gambar pertama. Aktifkan Pro untuk hingga $PRO_MAX_BATCH gambar sekaligus."
                } else {
                    null
                }
            )
        }
        oldReports.forEach { rep ->
            rep.thumbnail?.takeIf { !it.isRecycled }?.recycle()
        }

        analyzeJob = viewModelScope.launch {
            try {
                val rawReports = mutableListOf<QcAssetReport>()
                val app = getApplication<Application>()
                limitedUris.forEachIndexed { index, uri ->
                    val res = withContext(Dispatchers.IO) {
                        StockQualityAnalyzer.analyzeSingleAsset(
                            context = app,
                            uri = uri,
                            id = "${index}_${UUID.randomUUID()}"
                        )
                    }
                    res.onSuccess { rawReports.add(it) }
                    _uiState.update {
                        it.copy(progressDone = index + 1)
                    }
                }

                if (rawReports.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            isAnalyzing = false,
                            message = "Tidak ada gambar yang berhasil dianalisis. Coba pilih file JPG/PNG/WebP lain."
                        )
                    }
                    return@launch
                }

                val sensitivity = _uiState.value.sensitivity
                val (clustered, clusters) = withContext(Dispatchers.Default) {
                    StockQualityAnalyzer.applySimilarityClustering(rawReports, sensitivity.thresholdPercent)
                }
                val summary = StockQualityAnalyzer.summarize(clustered, clusters)

                val message = when {
                    summary.duplicateCount > 0 ->
                        "Selesai: ${summary.readyCount} siap upload, ${summary.duplicateCount} terdeteksi mirip di ${summary.clusterCount} kelompok."
                    summary.rejectRiskCount > 0 ->
                        "Selesai: ${summary.readyCount} siap upload, ${summary.rejectRiskCount} berisiko ditolak."
                    else ->
                        "Selesai menganalisis ${summary.totalCount} gambar — ${summary.readyCount} siap upload!"
                }

                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        reports = clustered,
                        clusters = clusters,
                        summary = summary,
                        message = message
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        message = "Gagal menganalisis batch: ${e.localizedMessage ?: "kesalahan tidak diketahui"}"
                    )
                }
            }
        }
    }

    fun setSensitivity(sensitivity: SimilaritySensitivity) {
        val current = _uiState.value
        if (current.sensitivity == sensitivity) return
        if (current.reports.isEmpty()) {
            _uiState.update { it.copy(sensitivity = sensitivity) }
            return
        }
        val (clustered, clusters) = StockQualityAnalyzer.applySimilarityClustering(
            current.reports,
            sensitivity.thresholdPercent
        )
        val summary = StockQualityAnalyzer.summarize(clustered, clusters)
        _uiState.update {
            it.copy(
                sensitivity = sensitivity,
                reports = clustered,
                clusters = clusters,
                summary = summary
            )
        }
    }

    fun setFilter(filter: QcFilter) {
        _uiState.update { it.copy(activeFilter = filter) }
    }

    fun removeAsset(id: String) {
        val current = _uiState.value
        val removed = current.reports.find { it.id == id }
        val remaining = current.reports.filterNot { it.id == id }
        val (clustered, clusters) = StockQualityAnalyzer.applySimilarityClustering(
            remaining,
            current.sensitivity.thresholdPercent
        )
        val summary = StockQualityAnalyzer.summarize(clustered, clusters)
        _uiState.update {
            it.copy(
                reports = clustered,
                clusters = clusters,
                summary = summary,
                selectedForZoom = if (it.selectedForZoom?.id == id) null else it.selectedForZoom
            )
        }
        removed?.thumbnail?.takeIf { !it.isRecycled }?.recycle()
    }

    fun clearBatch() {
        analyzeJob?.cancel()
        closeZoomInspector()
        val old = _uiState.value.reports
        _uiState.update {
            QualityCheckUiState(sensitivity = it.sensitivity)
        }
        old.forEach { it.thumbnail?.takeIf { b -> !b.isRecycled }?.recycle() }
    }

    fun openZoomInspector(report: QcAssetReport) {
        zoomJob?.cancel()
        val oldZoom = _uiState.value.zoomBitmap
        _uiState.update {
            it.copy(
                selectedForZoom = report,
                zoomBitmap = null,
                isLoadingZoom = true
            )
        }
        if (oldZoom != null && !oldZoom.isRecycled) {
            runCatching { oldZoom.recycle() }
        }
        zoomJob = viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                StockQualityAnalyzer.decodeForZoomInspector(getApplication(), report.uri)
            }
            res.onSuccess { bmp ->
                _uiState.update {
                    if (it.selectedForZoom?.id == report.id) {
                        it.copy(zoomBitmap = bmp, isLoadingZoom = false)
                    } else {
                        if (!bmp.isRecycled) bmp.recycle()
                        it
                    }
                }
            }.onFailure {
                _uiState.update {
                    it.copy(
                        isLoadingZoom = false,
                        message = "Gagal memuat pratinjau zoom penuh."
                    )
                }
            }
        }
    }

    fun closeZoomInspector() {
        zoomJob?.cancel()
        val oldZoom = _uiState.value.zoomBitmap
        _uiState.update {
            it.copy(selectedForZoom = null, zoomBitmap = null, isLoadingZoom = false)
        }
        if (oldZoom != null && !oldZoom.isRecycled) {
            runCatching { oldZoom.recycle() }
        }
    }

    fun filteredReports(state: QualityCheckUiState = _uiState.value): List<QcAssetReport> {
        return when (state.activeFilter) {
            QcFilter.ALL -> state.reports.sortedByDescending {
                when (it.verdict) {
                    QcVerdict.REJECT_RISK -> 3
                    QcVerdict.DUPLICATE -> 2
                    QcVerdict.CHECK -> 1
                    QcVerdict.READY -> 0
                }
            }
            QcFilter.READY -> state.reports.filter { it.verdict == QcVerdict.READY }
                .sortedByDescending { it.qualityScore }
            QcFilter.SIMILAR -> state.reports.filter { it.clusterId != null }
                .sortedWith(compareBy({ it.clusterId }, { !it.isClusterWinner }, { -it.qualityScore }))
            QcFilter.ISSUES -> state.reports.filter {
                it.verdict == QcVerdict.REJECT_RISK || it.verdict == QcVerdict.CHECK
            }.sortedBy { it.qualityScore }
        }
    }

    override fun onCleared() {
        analyzeJob?.cancel()
        zoomJob?.cancel()
        _uiState.value.reports.forEach { it.thumbnail?.takeIf { b -> !b.isRecycled }?.recycle() }
        _uiState.value.zoomBitmap?.takeIf { !it.isRecycled }?.recycle()
        super.onCleared()
    }

    companion object {
        const val FREE_MAX_BATCH = 3
        const val PRO_MAX_BATCH = 30
    }
}
