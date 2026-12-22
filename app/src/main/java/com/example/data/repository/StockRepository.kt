package com.example.data.repository

import com.example.data.local.RenderJobDao
import com.example.data.local.RenderJobEntity
import com.example.data.local.RenderPresetDao
import com.example.data.local.RenderPresetEntity
import com.example.data.local.SavedHtmlTemplateDao
import com.example.data.local.SavedHtmlTemplateEntity
import com.example.data.local.StockDatabase
import kotlinx.coroutines.flow.Flow

class StockRepository(
    private val presetDao: RenderPresetDao,
    private val jobDao: RenderJobDao,
    private val htmlTemplateDao: SavedHtmlTemplateDao
) {
    val presets: Flow<List<RenderPresetEntity>> = presetDao.observeAll()
    val jobs: Flow<List<RenderJobEntity>> = jobDao.observeAll()
    val savedHtmlTemplates: Flow<List<SavedHtmlTemplateEntity>> = htmlTemplateDao.observeAll()

    suspend fun ensureBuiltInPresets() {
        if (presetDao.countBuiltIn() < StockDatabase.BUILT_IN_PRESETS.size) {
            presetDao.insertAll(StockDatabase.BUILT_IN_PRESETS)
        }
    }

    suspend fun saveCustomPreset(preset: RenderPresetEntity) {
        presetDao.insert(preset)
    }

    suspend fun deleteCustomPreset(id: String) {
        presetDao.deleteCustomById(id)
    }

    suspend fun insertRenderJob(job: RenderJobEntity): Long = jobDao.insert(job)

    suspend fun updateRenderJob(job: RenderJobEntity) = jobDao.update(job)

    suspend fun deleteRenderJob(id: Long) = jobDao.deleteById(id)

    suspend fun saveHtmlTemplate(template: SavedHtmlTemplateEntity) = htmlTemplateDao.insert(template)

    suspend fun deleteHtmlTemplate(id: String) = htmlTemplateDao.deleteById(id)
}
