package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.AspectTarget
import com.example.data.model.FrameRateOption
import com.example.data.model.ResolutionTier
import com.example.data.model.VideoCodec

@Database(
    entities = [RenderPresetEntity::class, RenderJobEntity::class, SavedHtmlTemplateEntity::class],
    version = 3,
    exportSchema = false
)
abstract class StockDatabase : RoomDatabase() {
    abstract fun presetDao(): RenderPresetDao
    abstract fun jobDao(): RenderJobDao
    abstract fun htmlTemplateDao(): SavedHtmlTemplateDao

    companion object {
        @Volatile
        private var INSTANCE: StockDatabase? = null

        fun getInstance(context: Context): StockDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StockDatabase::class.java,
                    "stockrender_db"
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        val BUILT_IN_PRESETS: List<RenderPresetEntity> = listOf(
            RenderPresetEntity(
                id = "preset_eco_g99",
                name = "Hemat CPU • Universal",
                description = "Dioptimalkan untuk semua chipset kentang hingga menengah (Unisoc / Helio / Snapdragon): 1080p 24fps H.264 stabil & adem.",
                resolutionTier = ResolutionTier.FHD_1080.name,
                aspectTarget = AspectTarget.LANDSCAPE_16_9.name,
                codec = VideoCodec.H264.name,
                frameRate = FrameRateOption.FPS_24.name,
                bitrateMbps = 18,
                durationSeconds = 10,
                isBuiltIn = true,
                createdAtMs = 1008L
            ),
            RenderPresetEntity(
                id = "preset_fhd_30",
                name = "FHD 1080p 30fps",
                description = "Paling cepat & direkomendasikan untuk mulai render animasi HTML ke MP4 Adobe Stock.",
                resolutionTier = ResolutionTier.FHD_1080.name,
                aspectTarget = AspectTarget.LANDSCAPE_16_9.name,
                codec = VideoCodec.H264.name,
                frameRate = FrameRateOption.FPS_30.name,
                bitrateMbps = 25,
                durationSeconds = 10,
                isBuiltIn = true,
                createdAtMs = 1007L
            ),
            RenderPresetEntity(
                id = "preset_4k_30",
                name = "4K UHD 30fps",
                description = "Resolusi maksimal 3840×2160 untuk nilai jual tinggi di Adobe Stock (lebih lambat dirender).",
                resolutionTier = ResolutionTier.UHD_4K.name,
                aspectTarget = AspectTarget.LANDSCAPE_16_9.name,
                codec = VideoCodec.H264.name,
                frameRate = FrameRateOption.FPS_30.name,
                bitrateMbps = 55,
                durationSeconds = 10,
                isBuiltIn = true,
                createdAtMs = 1006L
            ),
            RenderPresetEntity(
                id = "preset_4k_24",
                name = "4K Cinema 24fps",
                description = "Nuansa sinematik untuk latar gerak abstrak, title loop, dan presentasi komersial.",
                resolutionTier = ResolutionTier.UHD_4K.name,
                aspectTarget = AspectTarget.LANDSCAPE_16_9.name,
                codec = VideoCodec.H264.name,
                frameRate = FrameRateOption.FPS_24.name,
                bitrateMbps = 50,
                durationSeconds = 12,
                isBuiltIn = true,
                createdAtMs = 1005L
            ),
            RenderPresetEntity(
                id = "preset_fhd_60",
                name = "FHD 60fps Halus",
                description = "Gerakan ultra-halus untuk partikel cepat, grid futuristik, dan motion graphics modern.",
                resolutionTier = ResolutionTier.FHD_1080.name,
                aspectTarget = AspectTarget.LANDSCAPE_16_9.name,
                codec = VideoCodec.H264.name,
                frameRate = FrameRateOption.FPS_60.name,
                bitrateMbps = 35,
                durationSeconds = 8,
                isBuiltIn = true,
                createdAtMs = 1004L
            ),
            RenderPresetEntity(
                id = "preset_vertical_fhd",
                name = "Vertikal 1080p 9:16",
                description = "Format vertikal 1080×1920 untuk latar iklan mobile, stories, dan reels.",
                resolutionTier = ResolutionTier.FHD_1080.name,
                aspectTarget = AspectTarget.VERTICAL_9_16.name,
                codec = VideoCodec.H264.name,
                frameRate = FrameRateOption.FPS_30.name,
                bitrateMbps = 22,
                durationSeconds = 10,
                isBuiltIn = true,
                createdAtMs = 1003L
            ),
            RenderPresetEntity(
                id = "preset_square_fhd",
                name = "Persegi 1080×1080",
                description = "Rasio 1:1 rapi untuk latar produk e-commerce dan konten media sosial.",
                resolutionTier = ResolutionTier.FHD_1080.name,
                aspectTarget = AspectTarget.SQUARE_1_1.name,
                codec = VideoCodec.H264.name,
                frameRate = FrameRateOption.FPS_30.name,
                bitrateMbps = 20,
                durationSeconds = 10,
                isBuiltIn = true,
                createdAtMs = 1002L
            ),
            RenderPresetEntity(
                id = "preset_draft_720",
                name = "Draf Uji 720p",
                description = "Hanya untuk mengecek hasil animasi HTML secara cepat sebelum render 1080p/4K.",
                resolutionTier = ResolutionTier.HD_720.name,
                aspectTarget = AspectTarget.LANDSCAPE_16_9.name,
                codec = VideoCodec.H264.name,
                frameRate = FrameRateOption.FPS_24.name,
                bitrateMbps = 12,
                durationSeconds = 6,
                isBuiltIn = true,
                createdAtMs = 1001L
            )
        )
    }
}
