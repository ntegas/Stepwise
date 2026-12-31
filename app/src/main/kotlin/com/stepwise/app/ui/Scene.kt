package com.stepwise.app.ui

import android.content.Context
import android.content.res.Configuration
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.app.Actions
import com.stepwise.app.AppModel
import com.stepwise.app.Moment
import com.stepwise.app.R
import com.stepwise.app.design.Button
import com.stepwise.app.design.StepwiseTheme
import com.stepwise.app.design.Txt
import com.stepwise.app.design.W700
import com.stepwise.app.design.colors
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
    val state = data ?: return LoadFailed(model)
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

/** The data could not be read: nothing else can be shown, only another try. */
@Composable
private fun LoadFailed(model: AppModel) {
    val failed by model.failed.collectAsStateWithLifecycle()
    val again = failed ?: return
    StepwiseTheme {
        Column(
            Modifier.fillMaxSize().background(colors.back).padding(24.dp),
            Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            Txt(stringResource(R.string.load_failed), size = 22, weight = W700)
            Txt(stringResource(R.string.load_failed_text), color = colors.second)
            Button(stringResource(R.string.failed_retry), Modifier.fillMaxWidth()) { again() }
        }
    }
}

private const val ENGLISH = "en"
private val LANGUAGES = setOf("ru", ENGLISH)

/**
 * The texts, dates and times are always in one language. A phone may speak one the app does not: then it is the next
 * language of the phone that the app knows, and English when there is none.
 */
fun localized(
    context: Context,
    configuration: Configuration,
    language: String?,
): Context {
    val phone = configuration.locales
    val own =
        language?.let(Locale::forLanguageTag)
            ?: (0 until phone.size()).map(phone::get).firstOrNull { it.language in LANGUAGES }
            ?: Locale.forLanguageTag(ENGLISH)
    return context.createConfigurationContext(Configuration(configuration).apply { setLocale(own) })
}
