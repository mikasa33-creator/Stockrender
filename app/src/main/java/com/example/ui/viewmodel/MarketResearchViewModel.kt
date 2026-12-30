package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.market.AppliedMetadataPack
import com.example.market.GeneratedStockBrief
import com.example.market.MarketBuyerPersona
import com.example.market.MarketFilter
import com.example.market.MarketFormat
import com.example.market.MarketMoodStyle
import com.example.market.MarketNiche
import com.example.market.MarketNicheCardState
import com.example.market.MarketResearchEngine
import com.example.market.MarketTab
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Calendar

data class MarketResearchUiState(
    val activeTab: MarketTab = MarketTab.RADAR,
    val currentMonth: Int = Calendar.getInstance().get(Calendar.MONTH) + 1,
    val searchQuery: String = "",
    val activeFilter: MarketFilter = MarketFilter.ALL,
    val allCards: List<MarketNicheCardState> = emptyList(),
    val selectedNiche: MarketNicheCardState? = null,
    val briefTopic: String = "",
    val briefFormat: MarketFormat = MarketFormat.PHOTO,
    val briefBuyer: MarketBuyerPersona = MarketBuyerPersona.DESIGNER,
    val briefMood: MarketMoodStyle = MarketMoodStyle.MINIMAL_CLEAN,
    val generatedBrief: GeneratedStockBrief? = null,
    val freeBriefUsed: Boolean = false,
    val appliedMetadataForQc: AppliedMetadataPack? = null
)

class MarketResearchViewModel(application: Application) : AndroidViewModel(application) {
    private val initialMonth = Calendar.getInstance().get(Calendar.MONTH) + 1
    private val _uiState = MutableStateFlow(
        MarketResearchUiState(
            currentMonth = initialMonth,
            allCards = MarketResearchEngine.evaluateAndSortNiches(initialMonth)
        )
    )
    val uiState: StateFlow<MarketResearchUiState> = _uiState.asStateFlow()

    fun selectTab(tab: MarketTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectFilter(filter: MarketFilter) {
        _uiState.update { it.copy(activeFilter = filter) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun filteredCards(state: MarketResearchUiState = _uiState.value): List<MarketNicheCardState> {
        return MarketResearchEngine.filterNiches(state.allCards, state.activeFilter, state.searchQuery)
    }

    fun openNiche(card: MarketNicheCardState) {
        _uiState.update { it.copy(selectedNiche = card) }
    }

    fun dismissNiche() {
        _uiState.update { it.copy(selectedNiche = null) }
    }

    fun updateBriefTopic(topic: String) {
        _uiState.update { it.copy(briefTopic = topic) }
    }

    fun setBriefFormat(format: MarketFormat) {
        _uiState.update { it.copy(briefFormat = format) }
    }

    fun setBriefBuyer(buyer: MarketBuyerPersona) {
        _uiState.update { it.copy(briefBuyer = buyer) }
    }

    fun setBriefMood(mood: MarketMoodStyle) {
        _uiState.update { it.copy(briefMood = mood) }
    }

    fun generateBrief(isPro: Boolean, onRequirePro: (String) -> Unit): Boolean {
        val state = _uiState.value
        if (!isPro && state.freeBriefUsed) {
            onRequirePro("Generator Brief & SEO tanpa batas eksklusif untuk StockRender Pro.")
            return false
        }
        val brief = MarketResearchEngine.generateBrief(
            rawTopic = state.briefTopic,
            format = state.briefFormat,
            buyer = state.briefBuyer,
            mood = state.briefMood
        )
        _uiState.update {
            it.copy(
                generatedBrief = brief,
                freeBriefUsed = if (!isPro) true else it.freeBriefUsed
            )
        }
        return true
    }

    fun buildPackFromNiche(niche: MarketNiche): AppliedMetadataPack {
        return AppliedMetadataPack(
            label = niche.title,
            title = "${niche.title}, Clean Commercial ${niche.format.label} with Copy Space",
            keywords = niche.keywords.joinToString(", "),
            categoryId = niche.categoryId
        )
    }

    fun buildPackFromBrief(brief: GeneratedStockBrief, selectedTitleIndex: Int = 0): AppliedMetadataPack {
        val title = brief.titles.getOrElse(selectedTitleIndex) { brief.titles.firstOrNull().orEmpty() }
        return AppliedMetadataPack(
            label = brief.topic.replaceFirstChar { it.uppercase() },
            title = title,
            keywords = brief.keywords.joinToString(", "),
            categoryId = brief.categoryId
        )
    }

    fun applyMetadataPackForQc(pack: AppliedMetadataPack) {
        _uiState.update { it.copy(appliedMetadataForQc = pack, selectedNiche = null) }
    }
}
