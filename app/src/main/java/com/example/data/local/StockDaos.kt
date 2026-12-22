package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RenderPresetDao {
    @Query("SELECT * FROM render_presets ORDER BY isBuiltIn DESC, createdAtMs DESC")
    fun observeAll(): Flow<List<RenderPresetEntity>>

    @Query("SELECT COUNT(*) FROM render_presets WHERE isBuiltIn = 1")
    suspend fun countBuiltIn(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(presets: List<RenderPresetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(preset: RenderPresetEntity)

    @Query("DELETE FROM render_presets WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomById(id: String)
}

@Dao
interface RenderJobDao {
    @Query("SELECT * FROM render_jobs ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<RenderJobEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(job: RenderJobEntity): Long

    @Update
    suspend fun update(job: RenderJobEntity)

    @Query("DELETE FROM render_jobs WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface SavedHtmlTemplateDao {
    @Query("SELECT * FROM saved_html_templates ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<SavedHtmlTemplateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(template: SavedHtmlTemplateEntity)

    @Query("DELETE FROM saved_html_templates WHERE id = :id")
    suspend fun deleteById(id: String)
}
