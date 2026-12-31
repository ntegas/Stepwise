package com.stepwise.app

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stepwise.app.ui.localized
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Texts and dates in one language, whatever the phone speaks. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = android.app.Application::class)
class LanguageTest {
    private fun shown(
        phone: String,
        chosen: String? = null,
    ): Pair<String, String> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocales(LocaleList.forLanguageTags(phone))
        val resources = localized(context, configuration, chosen).resources
        return resources.configuration.locales[0].toLanguageTag() to resources.getString(R.string.pause)
    }

    @Test
    fun oneLanguageForTextsAndDates() {
        assertEquals("en" to "Pause", shown("el-GR"))
        assertEquals("ru-RU" to "Пауза", shown("el-GR,ru-RU"))
        assertEquals("en-GB" to "Pause", shown("en-GB,ru-RU"))
        assertEquals("ru" to "Пауза", shown("el-GR", "ru"))
    }
}
