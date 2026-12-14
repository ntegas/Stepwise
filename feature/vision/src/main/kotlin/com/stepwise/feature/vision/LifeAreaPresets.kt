package com.stepwise.feature.vision

/**
 * PRODUCT_CANON.md §6's own "Стандартные примеры" (Health/Finance/Career/Relationships/Personal
 * Development/Family/Lifestyle/Projects/Education/Spirituality) offered as quick-fill chips in
 * Create mode - Life Areas stay "полностью настраиваемы" (canon §6), so picking one only
 * pre-fills name + icon; nothing here restricts what the user can still type or change.
 */
data class LifeAreaPreset(
    val key: String,
    val nameRes: Int,
    val iconKey: String,
)

val LifeAreaPresets: List<LifeAreaPreset> =
    listOf(
        LifeAreaPreset("health", R.string.life_area_preset_health, "fitness_center"),
        LifeAreaPreset("finance", R.string.life_area_preset_finance, "attach_money"),
        LifeAreaPreset("career", R.string.life_area_preset_career, "work"),
        LifeAreaPreset("relationships", R.string.life_area_preset_relationships, "favorite"),
        LifeAreaPreset(
            "personal_development",
            R.string.life_area_preset_personal_development,
            "psychology",
        ),
        LifeAreaPreset("family", R.string.life_area_preset_family, "family_restroom"),
        LifeAreaPreset("lifestyle", R.string.life_area_preset_lifestyle, "celebration"),
        LifeAreaPreset("projects", R.string.life_area_preset_projects, "flag"),
        LifeAreaPreset("education", R.string.life_area_preset_education, "school"),
        LifeAreaPreset("spirituality", R.string.life_area_preset_spirituality, "self_improvement"),
    )
