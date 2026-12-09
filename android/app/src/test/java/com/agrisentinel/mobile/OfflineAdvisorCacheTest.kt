package com.agrisentinel.mobile

import com.agrisentinel.mobile.data.OfflineAdvisorCache
import com.agrisentinel.mobile.network.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OfflineAdvisorCacheTest {

    @get:Rule
    val tmpDir = TemporaryFolder()

    @Test
    fun `crops catalog and recommendations round-trip cleanly`() {
        val cache = OfflineAdvisorCache(tmpDir.newFolder("offline_cache"))
        assertFalse(cache.hasCachedAdvisorData())

        val catalog = CropsCatalogResponse(
            status = "success",
            active_crop = "rice",
            crops = listOf(
                CropCatalogEntry(
                    key = "rice",
                    name = "Rice (Oryza sativa)",
                    pests = listOf(CropSpeciesItem("brown_plant_hopper", "Brown plant hopper", "Nilaparvata lugens"))
                )
            )
        )
        cache.saveCropsCatalog(catalog)
        assertTrue(cache.hasCachedAdvisorData())
        assertEquals("Rice (Oryza sativa)", cache.loadCropsCatalog()?.crops?.first()?.name)

        val advice = AdvisorResponse(
            status = "success",
            recommendation = RecommendationItem(
                crop_type = "rice",
                detected_pest = "Brown plant hopper",
                recommended_pesticide = "Pymetrozine 50% WG",
                organic_alternative = "Neem 1%"
            )
        )
        cache.saveRecommendation("rice", "brown_plant_hopper", advice)
        val loaded = cache.loadRecommendation("rice", "brown_plant_hopper")
        assertNotNull(loaded)
        assertEquals("Pymetrozine 50% WG", loaded?.recommendation?.recommended_pesticide)
    }
}
