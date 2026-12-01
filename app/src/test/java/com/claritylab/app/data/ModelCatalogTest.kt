package com.claritylab.app.data

import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test

class ModelCatalogTest {
    @Test
    fun recommendedModelsAppearFirstForSelectedCategory() {
        ImageCategory.entries.forEach { category ->
            val models = ModelCatalog.recommendedFirst(category)
            val firstNotRecommended = models.indexOfFirst { !it.isRecommendedFor(category) }
            if (firstNotRecommended >= 0) {
                assertTrue(models.drop(firstNotRecommended).none { it.isRecommendedFor(category) })
            }
        }
    }

    @Test
    fun modelMetadataIncludesExpectedAnimeAndPortraitChoices() {
        assertTrue(ModelCatalog.all.any {
            it.id == "realcugan" && it.isRecommendedFor(ImageCategory.ANIME)
        })
        assertTrue(ModelCatalog.all.any {
            it.id == "gfpgan" && it.isRecommendedFor(ImageCategory.PORTRAIT)
        })
    }

    @Test
    fun onlyTheIntegratedAnimeAdapterIsAvailableInThisMilestone() {
        val available = ModelCatalog.all.filter { it.availableInApp }
        assertEquals(1, available.size)
        assertEquals("realesrgan_anime", available.single().id)
        assertTrue(!available.single().supportsDenoiseControl)
        assertTrue(available.single().isRecommendedFor(ImageCategory.ANIME))
    }
}
