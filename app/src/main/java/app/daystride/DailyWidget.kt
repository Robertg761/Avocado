package app.daystride

import android.app.Application
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import app.daystride.data.*
import app.daystride.ui.Palette
import app.daystride.ui.dateString
import app.daystride.ui.grouped
import app.daystride.ui.short
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.abs
import kotlin.math.roundToInt

enum class Shortcut {
    Today, Food, Steps, Water, Scan;

    val action get() = "app.daystride.OPEN_$name"
    fun pending(context: Context): PendingIntent = PendingIntent.getActivity(
        context, ordinal,
        Intent(context, MainActivity::class.java).setAction(action)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

class AvocadoApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DailyWidget.connect(this)
    }
}

/** The widget only reads local totals. It never starts a sensor, performs a sync or changes the journal. */
class DailyWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        connect(context.applicationContext) { pending?.finish() }
    }

    override fun onDisabled(context: Context) {
        service.launch {
            lock.withLock {
                observer?.cancel()
                observer = null
            }
        }
    }

    companion object {
        private val service = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val lock = Mutex()
        private var observer: Job? = null

        fun connect(context: Context, done: () -> Unit = {}) {
            service.launch {
                try {
                    lock.withLock {
                        val manager = AppWidgetManager.getInstance(context) ?: return@withLock
                        val component = ComponentName(context, DailyWidget::class.java)
                        if (manager.getAppWidgetIds(component).isEmpty()) return@withLock
                        val db = JournalDatabase.get(context)
                        suspend fun refresh() {
                            val date = today()
                            val snapshot = db.journal().summary(date)
                            manager.updateAppWidget(component, views(context, snapshot, date))
                        }
                        if (observer?.isActive != true) {
                            observer = service.launch {
                                var steps: Job? = null
                                db.invalidationTracker.createFlow("preferences", "steps", "entries", emitInitialState = false)
                                    .collect { tables ->
                                        // Batch sensor events, but immediately honor edits and privacy changes.
                                        if (tables == setOf("steps")) {
                                            if (steps?.isActive != true) steps = launch {
                                                delay(15_000)
                                                lock.withLock { runCatching { refresh() } }
                                            }
                                        } else {
                                            steps?.cancel()
                                            lock.withLock { runCatching { refresh() } }
                                        }
                                    }
                            }
                        }
                        refresh()
                    }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    // A launcher or an unavailable widget service must never prevent journal access.
                } finally {
                    done()
                }
            }
        }

        internal fun views(context: Context, data: Timeline, date: Long): RemoteViews {
            val p = data.preferences
            val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            val dark = p.appearance == Appearance.Dark ||
                (p.appearance == Appearance.System && night == Configuration.UI_MODE_NIGHT_YES)
            val palette = Palette(dark, p.accent)
            return RemoteViews(context.packageName, R.layout.daily_widget).apply {
                setInt(R.id.widget_background, "setColorFilter", palette.landscape.toArgb())
                setTextViewText(R.id.widget_title, "${context.getString(R.string.app_name)}  ·  ${date.dateString()}")
                setOnClickPendingIntent(R.id.widget_root, Shortcut.Today.pending(context))
                setOnClickPendingIntent(R.id.widget_scan, Shortcut.Scan.pending(context))
                setViewVisibility(R.id.widget_totals, if (p.privateScreen) View.GONE else View.VISIBLE)
                setViewVisibility(R.id.widget_privacy, if (p.privateScreen) View.VISIBLE else View.GONE)
                fun progress(id: Int, value: Number, goal: Int) {
                    val ratio = if (p.privateScreen) 0.0 else (value.toDouble() / goal).coerceIn(0.0, 1.0)
                    setProgressBar(id, 1000, (ratio * 1000).roundToInt(), false)
                }
                val day = data[date]
                progress(R.id.widget_kcal_progress, day.kcal, p.calories)
                progress(R.id.widget_steps_progress, day.steps, p.steps)
                progress(R.id.widget_water_progress, day.water, p.water)
                if (!p.privateScreen) {
                    val left = p.calories - day.kcal
                    setTextViewText(R.id.widget_kcal, abs(left).grouped())
                    setTextViewText(R.id.widget_kcal_label, context.getString(if (left >= 0) R.string.widget_kcal else R.string.widget_over))
                    setTextViewText(R.id.widget_steps, day.steps.grouped())
                    setTextViewText(R.id.widget_water, if (p.useOunces) p.volume(day.water).short() else day.water.roundToInt().grouped())
                    setTextViewText(R.id.widget_water_label, "Water · ${p.waterUnit}")
                    setOnClickPendingIntent(R.id.widget_kcal_button, Shortcut.Food.pending(context))
                    setOnClickPendingIntent(R.id.widget_steps_button, Shortcut.Steps.pending(context))
                    setOnClickPendingIntent(R.id.widget_water_button, Shortcut.Water.pending(context))
                } else {
                    // Launchers may recycle layouts across updates. Clear values even in hidden views.
                    listOf(R.id.widget_kcal, R.id.widget_steps, R.id.widget_water, R.id.widget_kcal_label, R.id.widget_water_label)
                        .forEach { setTextViewText(it, "") }
                }
            }
        }
    }
}
