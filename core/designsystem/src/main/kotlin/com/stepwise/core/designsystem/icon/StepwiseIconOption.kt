package com.stepwise.core.designsystem.icon

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Work
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * One selectable catalog entry. [key] is what's actually persisted (e.g. on `LifeArea.icon`) —
 * never [icon] itself, so a future catalog reshuffle can't corrupt already-saved data. Carries no
 * display name: `:core:designsystem` owns no string resources (DESIGN_SYSTEM.md's "no component
 * contains a string literal" rule), so callers supply a localized label for [key] themselves (see
 * [com.stepwise.core.designsystem.component.StepwiseIconPickerField]'s `iconLabel` parameter).
 */
data class StepwiseIconOption(
    val key: String,
    val icon: ImageVector,
)

/**
 * The curated set a [com.stepwise.core.designsystem.component.StepwiseIconPickerField] offers.
 * `:core:designsystem` has no `:core:model` dependency (this module's own build.gradle.kts
 * comment), so this catalog knows nothing about `LifeArea` or any other domain entity — callers
 * persist [StepwiseIconOption.key] on whatever field they own and look it up again with
 * [stepwiseIconForKey].
 */
val StepwiseIconCatalog: List<StepwiseIconOption> =
    listOf(
        StepwiseIconOption("fitness_center", Icons.Filled.FitnessCenter),
        StepwiseIconOption("attach_money", Icons.Filled.AttachMoney),
        StepwiseIconOption("work", Icons.Filled.Work),
        StepwiseIconOption("favorite", Icons.Filled.Favorite),
        StepwiseIconOption("people", Icons.Filled.People),
        StepwiseIconOption("psychology", Icons.Filled.Psychology),
        StepwiseIconOption("family_restroom", Icons.Filled.FamilyRestroom),
        StepwiseIconOption("celebration", Icons.Filled.Celebration),
        StepwiseIconOption("checklist", Icons.Filled.Checklist),
        StepwiseIconOption("flag", Icons.Filled.Flag),
        StepwiseIconOption("emoji_events", Icons.Filled.EmojiEvents),
        StepwiseIconOption("school", Icons.Filled.School),
        StepwiseIconOption("self_improvement", Icons.Filled.SelfImprovement),
        StepwiseIconOption("home", Icons.Filled.Home),
        StepwiseIconOption("restaurant", Icons.Filled.Restaurant),
        StepwiseIconOption("directions_run", Icons.Filled.DirectionsRun),
        StepwiseIconOption("menu_book", Icons.Filled.MenuBook),
        StepwiseIconOption("savings", Icons.Filled.Savings),
        StepwiseIconOption("palette", Icons.Filled.Palette),
        StepwiseIconOption("music_note", Icons.Filled.MusicNote),
        StepwiseIconOption("flight", Icons.Filled.Flight),
        StepwiseIconOption("pets", Icons.Filled.Pets),
        StepwiseIconOption("spa", Icons.Filled.Spa),
        StepwiseIconOption("public", Icons.Filled.Public),
        StepwiseIconOption("lightbulb", Icons.Filled.Lightbulb),
    )

fun stepwiseIconForKey(key: String?): ImageVector? = StepwiseIconCatalog.firstOrNull { it.key == key }?.icon
