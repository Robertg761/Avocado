package app.daystride

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.*
import app.daystride.data.*
import app.daystride.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

class MainActivity : ComponentActivity() {
    private val model by viewModels<JournalModel>()

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openShortcut(intent)
    }

    private fun openShortcut(intent: Intent) {
        val action = Shortcut.entries.firstOrNull { it.action == intent.action } ?: return
        if (model.saving) return
        model.select(today())
        model.root(if (action == Shortcut.Food) Tab.Food else Tab.Today)
        when (action) {
            Shortcut.Scan -> model.push(Page.Scan())
            Shortcut.Steps -> model.push(Page.Steps)
            Shortcut.Water -> model.push(Page.Edit(Kind.Water))
            Shortcut.Food, Shortcut.Today -> Unit
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ProfileUpdateReceiver.onAppOpened(this)
        if (savedInstanceState == null) openShortcut(intent)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            val state by model.state.collectAsStateWithLifecycle()
            val loaded = state
            AvocadoTheme(
                model.preview?.first ?: loaded?.prefs?.appearance ?: Appearance.System,
                model.preview?.second ?: loaded?.prefs?.accent ?: DUSK,
            ) {
                Surface(Modifier.fillMaxSize(), color = colors.paper) {
                    if (loaded != null) {
                        LaunchedEffect(loaded.prefs.privateScreen) {
                            if (loaded.prefs.privateScreen) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                            else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        }
                        App(model, loaded)
                    } else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
            }
        }
    }
}

class PermissionsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AvocadoTheme(Appearance.System) {
                Surface(Modifier.fillMaxSize(), color = colors.paper) {
                    Box(Modifier.safeDrawingPadding()) { PrivacyPage(::finish) }
                }
            }
        }
    }
}

@Composable
private fun App(model: JournalModel, state: Loaded) {
    val snackbar = remember { SnackbarHostState() }
    val holder = rememberSaveableStateHolder()
    val destination = model.stack.lastOrNull()
    val needsProfile = state.prefs.profile == null && !model.profileDeferred
    val pages = model.stack.map { it.key }
    var previous by remember { mutableStateOf(emptyList<Long>()) }
    LaunchedEffect(pages) {
        (previous - pages.toSet()).forEach { holder.removeState(it) }
        previous = pages
    }
    LaunchedEffect(destination?.key) {
        // A confirmation from Settings can otherwise cover the weight goal controls.
        if (destination?.page == Page.Profile) {
            snackbar.currentSnackbarData?.takeIf { it.visuals.actionLabel == null }?.dismiss()
        }
    }
    LaunchedEffect(model) {
        model.feedback.collectLatest {
            val action = it.undo
            val result = snackbar.showSnackbar(it.text, if (action == null) null else "Undo", duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) action?.invoke()
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val active by lifecycle.currentStateAsState()
    LaunchedEffect(model, state.prefs.stepSource, active) {
        if (!active.isAtLeast(Lifecycle.State.RESUMED)) return@LaunchedEffect
        model.refresh()
        while (true) {
            delay(60_000)
            model.updateDay()
            if (state.prefs.stepSource == StepSource.HealthConnect) model.syncHealth()
        }
    }
    BackHandler(enabled = !needsProfile && (destination != null || model.tab != Tab.Today)) {
        if (destination != null) model.back() else model.root(Tab.Today)
    }
    Box(Modifier.fillMaxSize().displayCutoutPadding().statusBarsPadding().navigationBarsPadding(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = 680.dp).fillMaxSize()) {
            if (needsProfile) {
                ProfilePage(model, state, initial = true)
            } else if (destination == null) {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f)) {
                        holder.SaveableStateProvider(model.tab.name) {
                            when (model.tab) {
                                Tab.Today -> TodayScreen(model, state)
                                Tab.Food -> FoodScreen(model, state)
                                Tab.Activity -> ActivityScreen(model, state)
                                Tab.Trends -> TrendsScreen(model, state)
                            }
                        }
                    }
                    NavigationBar(model)
                }
            } else {
                holder.SaveableStateProvider(destination.key) {
                    when (val page = destination.page) {
                        Page.Settings -> SettingsPage(model, state)
                        Page.Theme -> ThemePage(model, state)
                        Page.Profile -> ProfilePage(model, state, initial = false)
                        Page.Goals -> GoalsPage(model, state)
                        Page.Updates -> UpdatesPage(model, state)
                        Page.Steps -> StepsPage(model, state)
                        Page.Data -> DataPage(model)
                        Page.Reminder -> ReminderPage(model, state)
                        Page.Privacy -> PrivacyPage(model::back)
                        Page.About -> AboutPage(model)
                        Page.Timer -> TimerPage(model)
                        Page.Nutrition -> NutritionPage(model, state)
                        is Page.Edit -> EditPage(model, state, page)
                        is Page.Scan -> ScanPage(model, state, page)
                        is Page.Search -> SearchPage(model, state, page)
                        is Page.Portion -> PortionPage(model, state, page)
                        is Page.Custom -> CustomPage(model, state, page)
                        is Page.Recipe -> RecipePage(model, state, page)
                    }
                }
            }
            SnackbarHost(
                snackbar, Modifier.align(Alignment.BottomCenter).imePadding().padding(bottom = if (destination == null) 82.dp else 74.dp)
            ) { data ->
                Snackbar(data, shape = controlShape, containerColor = colors.landscape, contentColor = androidx.compose.ui.graphics.Color.White,
                    actionColor = colors.glow, actionContentColor = colors.glow)
            }
        }
    }
    if (model.addMenu) QuickAdd(model, state)
    if (model.showCalendar) CalendarPicker(model, state.date)
}

@Composable
private fun NavigationBar(model: JournalModel) {
    Column(Modifier.fillMaxWidth().background(colors.card)) {
        Line()
        Row(
            Modifier.fillMaxWidth().heightIn(min = 78.dp).padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tab.entries.forEach { tab ->
                if (tab == Tab.Activity) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.size(55.dp).clip(CircleShape).background(colors.primary)
                                .clickable(role = Role.Button) { model.addMenu = true },
                            contentAlignment = Alignment.Center,
                        ) { Glyph(R.drawable.ic_plus, colors.onPrimary, 29.dp, "Add entry") }
                    }
                }
                val active = model.tab == tab
                val color = if (active) colors.primary else colors.muted
                Column(
                    Modifier.weight(1f).clip(controlShape).clickable(role = Role.Tab) { model.tab = tab }
                        .semantics(mergeDescendants = true) { selected = active }.padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Box(
                        Modifier.size(49.dp, 30.dp).background(if (active) colors.tint(color) else androidx.compose.ui.graphics.Color.Transparent, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Glyph(tab.icon, color, 22.dp) }
                    Text(tab.name, style = caption, color = color, maxLines = 1, autoSize = fit(7, 11), modifier = Modifier.padding(horizontal = 3.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickAdd(model: JournalModel, state: Loaded) {
    ModalBottomSheet(
        onDismissRequest = { model.addMenu = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.card,
    ) {
        Column(
            Modifier.widthIn(max = 640.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = inset),
            verticalArrangement = Arrangement.spacedBy(15.dp),
        ) {
            Text("Add to ${state.date.dayName(model.now).let { if (state.date == model.now) "today" else it }}", style = title)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionButton("Find food", Modifier.weight(1f), R.drawable.ic_search) { model.push(Page.Search()) }
                ActionButton("Scan", Modifier.weight(1f), R.drawable.ic_scan_barcode, quiet = true) { model.push(Page.Scan()) }
            }
            val options = listOf(Kind.Water, Kind.Workout, Kind.Weight, Kind.Steps, Kind.Sleep, Kind.Journal)
            options.chunked(3).forEach { group ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    group.forEach { kind ->
                        val tint = kind.tint()
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(colors.tint(tint))
                                .clickable { model.push(if (kind == Kind.Steps) Page.Steps else Page.Edit(kind)) }
                                .padding(horizontal = 5.dp, vertical = 17.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Glyph(kind.icon(), tint, 25.dp)
                            Text(if (kind == Kind.Journal) "Check-in" else kind.name, style = label)
                        }
                    }
                }
            }
            ActionButton("Enter calories or a custom food", quiet = true) { model.push(Page.Custom(Meal.now())) }
            Spacer(Modifier.height(14.dp))
        }
    }
}
