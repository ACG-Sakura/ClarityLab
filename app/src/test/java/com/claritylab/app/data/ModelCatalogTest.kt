package com.claritylab.app.data

import org.junit.Assert.assertTrue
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
}
