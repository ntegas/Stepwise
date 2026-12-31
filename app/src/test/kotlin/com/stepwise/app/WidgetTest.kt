package com.stepwise.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.withTranslation
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.provideContent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stepwise.app.phone.wordsOf
import com.stepwise.app.widget.AnyRow
import com.stepwise.app.widget.DayContent
import com.stepwise.app.widget.WidgetFrame
import com.stepwise.app.widget.WidgetRow
import com.stepwise.app.widget.shownDay
import com.stepwise.domain.engine.plusDays
import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Record
import com.stepwise.domain.model.Settings
import com.stepwise.domain.model.ThemeMode
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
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
        private val day: LocalDate,
        private val content: @Composable (List<WidgetRow>) -> Unit,
    ) : GlanceAppWidget() {
        override suspend fun provideGlance(
            context: Context,
            id: GlanceId,
        ) = provideContent {
            WidgetFrame(moment, wordsOf(context, moment.data.settings), turned, day, content)
        }
    }

    private fun shoot(
        name: String,
        records: List<Record>,
        now: Instant = Sample.at(13, 20),
        turned: Set<String> = emptySet(),
        ahead: Int = 0,
        height: Int = HEIGHT,
    ) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val moment = Moment(Data.of(records), now, Sample.zone)
        val day = moment.today.plusDays(ahead)
        val size = DpSize(WIDTH.dp, height.dp)
        val draw = { content: @Composable (List<WidgetRow>) -> Unit ->
            runBlocking { Shown(moment, turned, day, content).compose(context, size = size) }
        }
        var rows = 0
        // The computer has no home screen with a list, so each row is drawn alone and measured as a list does it.
        val head = draw { all -> DayContent(all) { rows = it.size } }
        val parts = List(rows) { at -> draw { AnyRow(it[at]) } }
        ActivityScenario.launch(androidx.activity.ComponentActivity::class.java).onActivity { activity ->
            val density = activity.resources.displayMetrics.density
            val (width, tall) = (WIDTH * density).toInt() to (height * density).toInt()
            // Nothing is attached to the window, which would lay the parts out in its own way.
            val frame = FrameLayout(activity)
            val whole = head.apply(activity, frame)
            lay(whole, width, tall, 0)
            var y = bottomOf(whole as ViewGroup)
            val drawn =
                parts.map { part ->
                    part.apply(activity, frame).also { y = lay(it, width, null, y) }
                }
            val picture = Bitmap.createBitmap(width, tall, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(picture)
            (listOf(whole) + drawn).forEach { view ->
                canvas.withTranslation(0f, view.top.toFloat()) { view.draw(this) }
            }
            val file = File(checkNotNull(System.getProperty("stepwise.screens")), "$name.png")
            file.parentFile?.mkdirs()
            file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun lay(
        view: View,
        width: Int,
        height: Int?,
        top: Int,
    ): Int {
        repeat(2) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            view.measure(
                MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(
                    height ?: 0,
                    if (height ==
                        null
                    ) {
                        MeasureSpec.UNSPECIFIED
                    } else {
                        MeasureSpec.EXACTLY
                    },
                ),
            )
            view.layout(0, top, width, top + view.measuredHeight)
        }
        return view.bottom
    }

    /** Where the head ends and the rows begin. */
    private fun bottomOf(whole: ViewGroup): Int {
        var column = whole
        while (column.childCount == 1) column = column.getChildAt(0) as? ViewGroup ?: break
        return List(column.childCount) { column.getChildAt(it).bottom }.max()
    }

    @Test
    fun day() = shoot("Widget", Sample.all, turned = setOf("+report|once", "+note:report|once"))

    @Test
    fun running() = shoot("WidgetRun", Sample.all + Sample.plankRun)

    @Test
    fun dark() = shoot("WidgetDark", Sample.all + Sample.plankRun + Settings(theme = ThemeMode.DARK))

    @Test
    fun empty() = shoot("WidgetEmpty", emptyList())

    @Test
    fun tomorrow() = shoot("WidgetTomorrow", Sample.all, ahead = 1)

    @Test
    fun later() = shoot("WidgetLater", Sample.all, ahead = 4, height = 300)

    @Test
    fun small() = shoot("WidgetSmall", Sample.all, height = 150)

    @Test
    fun turnedDayLastsTillMidnight() {
        val today = LocalDate(2026, 12, 31)
        assertEquals(LocalDate(2027, 1, 2), shownDay("2026-12-31>2027-01-02", today))
        assertEquals(today, shownDay("2026-12-30>2027-01-02", today))
        assertEquals(today, shownDay(null, today))
    }

    private companion object {
        const val WIDTH = 380
        const val HEIGHT = 590
    }
}
