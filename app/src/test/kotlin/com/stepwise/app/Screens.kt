package com.stepwise.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stepwise.app.ui.Root
import com.stepwise.app.ui.Route
import com.stepwise.data.Store
import com.stepwise.domain.model.Record
import com.stepwise.domain.model.Settings
import com.stepwise.domain.model.put
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import kotlin.time.Instant

/** Draws the pages of the design with the same data into build/screens, to be compared by eye with the mockups. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w390dp-h1110dp-xhdpi", application = android.app.Application::class)
abstract class Screens {
    @get:Rule
    val screen = createAndroidComposeRule<ComponentActivity>()

    protected var now: Instant = Sample.at(13, 20)

    protected fun open(
        route: Route = Route.Today,
        records: List<Record> = Sample.all,
    ): AppModel {
        val store = Store.open(ApplicationProvider.getApplicationContext<Context>())
        runBlocking { store.update { (listOf(Settings(welcomed = true)) + records).map(::put) } }
        val model = AppModel(store, CoroutineScope(Dispatchers.Unconfined), { now }, { Sample.zone })
        runBlocking { model.beat() }
        screen.setContent { Root(model, route) }
        screen.waitForIdle()
        return model
    }

    protected fun shoot(name: String) {
        screen.waitForIdle()
        val view = screen.activity.window.decorView
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        screen.runOnUiThread { view.draw(Canvas(picture)) }
        val file = File(checkNotNull(System.getProperty("stepwise.screens")), "$name.png")
        file.parentFile?.mkdirs()
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    protected fun tap(text: String) = screen.onNodeWithText(text).performClick()

    /** Saving takes a moment, and the page follows it. */
    protected fun await(text: String) =
        screen.waitUntil { screen.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    protected fun type(
        field: String,
        text: String,
    ) = screen.onNodeWithContentDescription(field).performTextInput(text)

    protected fun tapIcon(label: String) = screen.onNodeWithContentDescription(label).performClick()
}
