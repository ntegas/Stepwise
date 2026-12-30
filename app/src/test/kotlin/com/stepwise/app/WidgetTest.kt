package com.stepwise.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.View.MeasureSpec
import android.widget.FrameLayout
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Column
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stepwise.app.phone.wordsOf
import com.stepwise.app.widget.AnyRow
import com.stepwise.app.widget.DayContent
import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Record
import com.stepwise.domain.model.Settings
import com.stepwise.domain.model.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import kotlin.time.Instant

/** Draws the widget with the data of the design, to be compared with the mockups by eye. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w390dp-h1110dp-xhdpi", application = android.app.Application::class)
class WidgetTest {
    private class Shown(
        private val moment: Moment,
        private val turned: Set<String>,
    ) : GlanceAppWidget() {
        override suspend fun provideGlance(
            context: Context,
            id: GlanceId,
        ) = provideContent {
            DayContent(moment, wordsOf(context, moment.data.settings), turned) { rows ->
                // The computer has no home screen to scroll the rows, and one column holds ten.
                Column { rows.chunked(10).forEach { part -> Column { part.forEach { AnyRow(it) } } } }
            }
        }
    }

    private fun shoot(
        name: String,
        records: List<Record>,
        now: Instant = Sample.at(13, 20),
        turned: Set<String> = emptySet(),
    ) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val widget = Shown(Moment(Data.of(records), now, Sample.zone), turned)
        val views = runBlocking { widget.compose(context, size = DpSize(WIDTH.dp, HEIGHT.dp)) }
        ActivityScenario.launch(androidx.activity.ComponentActivity::class.java).onActivity { activity ->
            val density = activity.resources.displayMetrics.density
            val (width, height) = (WIDTH * density).toInt() to (HEIGHT * density).toInt()
            val frame = FrameLayout(activity)
            activity.setContentView(frame, android.view.ViewGroup.LayoutParams(width, height))
            val view: View = views.apply(activity, frame)
            frame.addView(view, FrameLayout.LayoutParams(width, height))
            repeat(3) {
                shadowOf(android.os.Looper.getMainLooper()).idle()
                frame.measure(
                    MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY),
                )
                frame.layout(0, 0, width, height)
            }
            val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            frame.draw(Canvas(picture))
            val file = File(checkNotNull(System.getProperty("stepwise.screens")), "$name.png")
            file.parentFile?.mkdirs()
            file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test
    fun day() = shoot("Widget", Sample.all, turned = setOf("note:report|once"))

    @Test
    fun running() = shoot("WidgetRun", Sample.all + Sample.plankRun)

    @Test
    fun dark() = shoot("WidgetDark", Sample.all + Sample.plankRun + Settings(theme = ThemeMode.DARK))

    @Test
    fun empty() = shoot("WidgetEmpty", emptyList())

    private companion object {
        const val WIDTH = 380
        const val HEIGHT = 590
    }
}
