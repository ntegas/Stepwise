package com.stepwise.feature.vision

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/**
 * `:core:designsystem`'s `StepwiseIconPickerField`/`StepwiseIconCatalog` own no string
 * resources (DESIGN_SYSTEM.md's "no component contains a string literal" rule) - this is this
 * module's own localized label for each catalog key, passed in as the `iconLabel` callback.
 * Falls back to the raw key for a key this map doesn't (yet) cover, rather than crashing.
 */
private val LifeAreaIconLabelRes: Map<String, Int> =
    mapOf(
        "fitness_center" to R.string.life_area_icon_fitness_center,
        "attach_money" to R.string.life_area_icon_attach_money,
        "work" to R.string.life_area_icon_work,
        "favorite" to R.string.life_area_icon_favorite,
        "people" to R.string.life_area_icon_people,
        "psychology" to R.string.life_area_icon_psychology,
        "family_restroom" to R.string.life_area_icon_family_restroom,
        "celebration" to R.string.life_area_icon_celebration,
        "checklist" to R.string.life_area_icon_checklist,
        "flag" to R.string.life_area_icon_flag,
        "emoji_events" to R.string.life_area_icon_emoji_events,
        "school" to R.string.life_area_icon_school,
        "self_improvement" to R.string.life_area_icon_self_improvement,
        "home" to R.string.life_area_icon_home,
        "restaurant" to R.string.life_area_icon_restaurant,
        "directions_run" to R.string.life_area_icon_directions_run,
        "menu_book" to R.string.life_area_icon_menu_book,
        "savings" to R.string.life_area_icon_savings,
        "palette" to R.string.life_area_icon_palette,
        "music_note" to R.string.life_area_icon_music_note,
        "flight" to R.string.life_area_icon_flight,
        "pets" to R.string.life_area_icon_pets,
        "spa" to R.string.life_area_icon_spa,
        "public" to R.string.life_area_icon_public,
        "lightbulb" to R.string.life_area_icon_lightbulb,
    )

@Composable
fun lifeAreaIconLabel(key: String): String = LifeAreaIconLabelRes[key]?.let { stringResource(it) } ?: key
