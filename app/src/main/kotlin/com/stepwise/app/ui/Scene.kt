package com.stepwise.app.ui

import android.content.Context
import android.content.res.Configuration
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.app.Actions
import com.stepwise.app.AppModel
import com.stepwise.app.Moment
import com.stepwise.app.design.StepwiseTheme
import com.stepwise.app.text.LineWords
import com.stepwise.app.text.Words
import com.stepwise.domain.model.Data
import java.util.Locale

/** What every page needs: the data of this minute, the words for it, what can be done and where to go. */
class Scene(
    val moment: Moment,
    val words: Words,
    val model: AppModel,
    val go: Go,
) {
    val data: Data get() = moment.data
    val actions: Actions get() = model.actions
    val lineWords = LineWords(words, data, moment.now, moment.zone)

    fun text(
        id: Int,
        vararg args: Any,
    ): String = words.get(id, *args)
}

private val LocalScene = staticCompositionLocalOf<Scene> { error("No scene") }

val scene: Scene
    @Composable
    @ReadOnlyComposable
    get() = LocalScene.current

private const val MINUTE = 60L

/** Shows [content] once the data has been read; a new language or theme applies at once, without a restart. */
@Composable
fun SceneHost(
    model: AppModel,
    go: Go,
    content: @Composable () -> Unit,
) {
    val data by model.data.collectAsStateWithLifecycle()
    val now by model.now.collectAsStateWithLifecycle()
    val state = data ?: return
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val words =
        remember(state.settings, configuration) {
            Words(
                localized(context, configuration, state.settings.language).resources,
                state.settings,
                DateFormat.is24HourFormat(context),
            )
        }
    // Running clocks read the seconds themselves; everything else changes once a minute at most.
    val scene =
        remember(state, words, now.epochSeconds / MINUTE) { Scene(Moment(state, now, model.zone()), words, model, go) }
    StepwiseTheme(state.settings.theme) { CompositionLocalProvider(LocalScene provides scene, content = content) }
}

fun localized(
    context: Context,
    configuration: Configuration,
    language: String?,
): Context {
    if (language == null) return context
    val own = Configuration(configuration)
    own.setLocale(Locale.forLanguageTag(language))
    return context.createConfigurationContext(own)
}
