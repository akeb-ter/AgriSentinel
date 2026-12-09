package com.agrisentinel.mobile.data

import android.content.Context
import com.agrisentinel.mobile.network.AdvisorResponse
import com.agrisentinel.mobile.network.CropsCatalogResponse
import com.agrisentinel.mobile.network.FarmStatsData
import com.google.gson.Gson
import java.io.File

/**
 * Persists crops catalog, pest recommendations, and latest farm stats under filesDir/offline_cache
 * so farmers can consult the Pesticide Advisor even when disconnected from the Raspberry Pi.
 */
class OfflineAdvisorCache(private val cacheDirRoot: File) {
    constructor(context: Context) : this(File(context.filesDir, "offline_cache"))

    private val gson = Gson()

    init {
        if (!cacheDirRoot.exists()) {
            cacheDirRoot.mkdirs()
        }
    }

    fun saveCropsCatalog(catalog: CropsCatalogResponse) {
        writeJson("crops_catalog.json", catalog)
    }

    fun loadCropsCatalog(): CropsCatalogResponse? =
        readJson("crops_catalog.json", CropsCatalogResponse::class.java)

    fun saveRecommendation(cropKey: String, pestKey: String, response: AdvisorResponse) {
        val safeCrop = cropKey.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val safePest = pestKey.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        writeJson("rec_${safeCrop}_${safePest}.json", response)
    }

    fun loadRecommendation(cropKey: String, pestKey: String): AdvisorResponse? {
        val safeCrop = cropKey.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val safePest = pestKey.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return readJson("rec_${safeCrop}_${safePest}.json", AdvisorResponse::class.java)
    }

    fun saveStats(stats: FarmStatsData) {
        writeJson("last_stats.json", stats)
    }

    fun loadStats(): FarmStatsData? =
        readJson("last_stats.json", FarmStatsData::class.java)

    fun hasCachedAdvisorData(): Boolean = File(cacheDirRoot, "crops_catalog.json").exists()

    private fun <T> writeJson(filename: String, value: T) {
        try {
            File(cacheDirRoot, filename).writeText(gson.toJson(value), Charsets.UTF_8)
        } catch (_: Exception) {
        }
    }

    private fun <T> readJson(filename: String, clazz: Class<T>): T? {
        val file = File(cacheDirRoot, filename)
        if (!file.exists()) return null
        return try {
            gson.fromJson(file.readText(Charsets.UTF_8), clazz)
        } catch (_: Exception) {
            null
        }
    }
}
