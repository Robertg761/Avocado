package app.daystride

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.daystride.data.*
import app.daystride.food.*
import app.daystride.steps.StepTracker
import app.daystride.update.UpdateController
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*

enum class Tab(val icon: Int) {
    Today(R.drawable.ic_house), Food(R.drawable.ic_utensils), Activity(R.drawable.ic_activity), Trends(R.drawable.ic_chart_no_axes_combined)
}

sealed class Page {
    data object Settings : Page()
    data object Theme : Page()
    data object Profile : Page()
    data object Goals : Page()
    data object Steps : Page()
    data object Updates : Page()
    data object Privacy : Page()
    data object Data : Page()
    data object Reminder : Page()
    data object About : Page()
    data object Timer : Page()
    data object Nutrition : Page()
    data class Edit(val kind: Kind, val previous: Entry? = null, val duration: Int? = null, val activity: String? = null) : Page()
    data class Search(val meal: Meal = Meal.now()) : Page()
    data class Scan(val meal: Meal = Meal.now()) : Page()
    data class Portion(val food: Food, val meal: Meal, val amount: Double = food.suggested, val old: Entry? = null) : Page()
    data class Custom(
        val meal: Meal, val original: Food? = null, val code: String? = original?.barcode,
        val old: Entry? = null, val initialName: String = "", val portionAmount: Double? = old?.amount,
    ) : Page()
    data class Recipe(val meal: Meal) : Page()
}

data class Destination(val key: Long, val page: Page)
data class Loaded(val date: Long, val timeline: Timeline, val latestWeight: Entry? = timeline.lastWeight) {
    val prefs get() = timeline.preferences
    val day get() = timeline[date]
}
data class Feedback(val text: String, val undo: (suspend () -> Unit)? = null)

class JournalModel(private val app: Application) : AndroidViewModel(app) {
    val dao = JournalDatabase.get(app).journal()
    val updates = UpdateController(app, viewModelScope)
    private val selected = MutableStateFlow(today())
    private var lastToday = today()
    var now by mutableLongStateOf(lastToday)
        private set
    @OptIn(ExperimentalCoroutinesApi::class)
    val state = selected.flatMapLatest { date ->
        val current = today()
        val timeline = dao.timeline(date)
        if (date == current) timeline.map { Loaded(date, it) }
        else {
            // History shows weight as of the selected day. Profile review always needs the latest
            // weigh-in, including on the first frame after restoring the review screen.
            combine(timeline, dao.weight(current)) { history, weight -> Loaded(date, history, weight) }
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val foods = viewModelScope.async(Dispatchers.IO, start = CoroutineStart.LAZY) {
        app.assets.open("foods.tsv").bufferedReader().use(::FoodLibrary)
    }
    var preview by mutableStateOf<Pair<Appearance, Int>?>(null)
    var tab by mutableStateOf(Tab.Today)
    var addMenu by mutableStateOf(false)
    var showCalendar by mutableStateOf(false)
    var profileDeferred by mutableStateOf(false)
    var saving by mutableStateOf(false)
        private set
    private val messages = Channel<Feedback>(Channel.BUFFERED)
    val feedback = messages.receiveAsFlow()
    var import by mutableStateOf<Backup?>(null)
        private set
    var stepStatus by mutableStateOf<String?>(null)
    private var sync: Job? = null
    private var lastSync = 0L
    private var serial = 0L
    val stack = mutableStateListOf<Destination>()
    val current get() = stack.lastOrNull()?.page

    fun push(page: Page) {
        addMenu = false
        stack.add(Destination(++serial, page))
    }

    fun back() {
        if (!saving && stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
    }

    fun root(newTab: Tab = tab) {
        addMenu = false
        stack.clear()
        tab = newTab
    }

    fun select(date: Long) {
        selected.value = date.coerceIn(java.time.LocalDate.of(1900, 1, 1).toEpochDay(), today())
        showCalendar = false
    }

    fun edit(entry: Entry) {
        if (entry.food != null) push(Page.Portion(entry.food, entry.meal, entry.amount, entry))
        else push(Page.Edit(entry.kind, entry))
    }

    fun save(entry: Entry, quick: Boolean = false) = operation {
        val id = dao.save(entry)
        if (!quick) root()
        if (entry.id == 0L) {
            val name = when (entry.kind) {
                Kind.Food -> "Added to ${entry.meal.name.lowercase()}"
                Kind.Journal -> "Check-in saved"
                Kind.Steps -> "Daily steps updated"
                else -> "${entry.kind} logged"
            }
            if (entry.kind == Kind.Steps) message(name)
            else message(name) { dao.delete(entry.copy(id = id)) }
        } else message("Changes saved")
    }

    fun delete(entry: Entry) = operation {
        dao.delete(entry)
        root()
        message("Entry deleted") { dao.save(entry) }
    }

    fun saveRecipe(food: Food) = operation {
        require(food.valid() && food.validAmount(1.0))
        dao.store(SavedFood(food.key, food, 1.0, pinned = true))
        backAfterSave()
        message("Recipe saved to favorites")
    }

    fun toggle(food: Food) = runAction { dao.togglePin(food) }
    fun forget(item: SavedFood) = runAction {
        dao.delete(item)
        message("Removed from your library") { dao.store(item) }
    }

    fun change(block: (Preferences) -> Preferences) = runAction { dao.change(block) }
    fun saveProfile(profile: DietProfile, applyGoals: Boolean) = operation {
        dao.change { it.withProfile(profile, applyGoals) }
        // Initial setup sits above any pending widget shortcut. Only pop an explicit Settings page.
        if (current == Page.Profile) backAfterSave()
        message(if (applyGoals) "Profile and nutrition goals saved" else "Profile saved. Your goals are unchanged.")
    }

    fun removeProfile() = operation {
        dao.change { it.copy(profile = null) }
        profileDeferred = true
        backAfterSave()
        message("Profile removed. Your goals are unchanged.")
    }

    fun saveGoals(block: (Preferences) -> Preferences) = operation {
        dao.change(block)
        backAfterSave()
        message("Goals updated")
    }
    private fun backAfterSave() {
        if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
    }

    fun saveTheme(appearance: Appearance, accent: Int) = operation {
        dao.change { it.copy(appearance = appearance, accent = accent) }
        backAfterSave()
    }

    fun setReminder(minute: Int?) = operation {
        dao.change { it.copy(dailyReminder = minute) }
        Reminder.schedule(app, minute)
        backAfterSave()
        message(if (minute == null) "Reminder turned off" else "Daily reminder set")
    }

    fun updateDay() {
        val currentDay = today()
        now = currentDay
        if ((lastToday != currentDay && selected.value == lastToday && stack.isEmpty()) || selected.value > currentDay) {
            select(currentDay)
        }
        lastToday = currentDay
    }

    fun refresh() = runAction {
        updateDay()
        val prefs = dao.current() ?: Preferences()
        if (prefs.autoUpdate) updates.check(prefs.previews, automatic = true)
        when (prefs.stepSource) {
            StepSource.Phone -> runCatching { StepTracker.start(app) }.onFailure {
                stepStatus = "Phone counting stopped. Check activity permission and reconnect."
            }
            StepSource.HealthConnect -> syncHealth()
            StepSource.Manual -> Unit
        }
    }

    fun selectSource(source: StepSource) = runAction {
        sync?.cancel()
        stepStatus = null
        if (source != StepSource.Phone) StepTracker.stop(app)
        dao.change { it.copy(stepSource = source) }
        when (source) {
            StepSource.Phone -> {
                try {
                    StepTracker.start(app)
                    stepStatus = "Counting from now. The first reading sets the starting point."
                } catch (_: Exception) {
                    dao.change { it.copy(stepSource = StepSource.Manual) }
                    stepStatus = "Couldn’t start the sensor. Allow physical activity or use manual steps."
                }
            }
            StepSource.HealthConnect -> syncHealth(true)
            StepSource.Manual -> stepStatus = "Automatic tracking is off. Previous totals stay in your history."
        }
    }

    fun syncHealth(force: Boolean = false) {
        val time = System.currentTimeMillis()
        if (sync?.isActive == true || (!force && time - lastSync in 0..60_000L)) return
        sync = viewModelScope.launch {
            stepStatus = "Syncing daily steps…"
            try {
                val count = StepTracker.sync(app, dao)
                stepStatus = if (count == 0) "Connected. No steps found in the last 30 days." else "Daily totals synced from Health Connect."
                lastSync = time
            } catch (_: SecurityException) {
                stepStatus = "Steps permission is off. Reconnect or manage access in Health Connect."
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                stepStatus = "Sync unavailable. Try again or enter a daily total."
            }
        }
    }

    suspend fun lookup(code: String): Food? = withContext(Dispatchers.IO) {
        dao.findFood("code:$code")?.food ?: Products.fetch(code)
    }

    fun export(uri: Uri, csv: Boolean) = operation("Couldn’t write this file. Choose a different location.") {
        withContext(Dispatchers.IO) {
            val backup = dao.backup()
            val stream = requireNotNull(app.contentResolver.openOutputStream(uri, "wt"))
            stream.use { if (csv) backup.csv(it) else backup.writeTo(it) }
        }
        message(if (csv) "CSV exported" else "Backup saved")
    }

    fun read(uri: Uri) = operation("Couldn’t read this ${app.getString(R.string.app_name)} backup. Your journal is unchanged.") {
        import = withContext(Dispatchers.IO) {
            requireNotNull(app.contentResolver.openInputStream(uri)).use { Backup.read(it) }
        }
    }

    fun cancelImport() { import = null }

    fun restore() = operation("Couldn’t restore the backup.") {
        val data = import ?: return@operation
        sync?.cancel()
        dao.restore(data)
        stopExtras()
        message("Backup restored")
    }

    fun clear() = operation {
        sync?.cancel()
        dao.clear()
        stopExtras()
        message("This device’s journal was erased")
    }

    private fun stopExtras() {
        import = null
        profileDeferred = false
        StepTracker.stop(app)
        Reminder.schedule(app, null)
        select(today())
        root(Tab.Today)
    }

    fun message(text: String, undo: (suspend () -> Unit)? = null) {
        messages.trySend(Feedback(text, undo))
    }

    private fun runAction(block: suspend () -> Unit) {
        viewModelScope.launch {
            try { block() } catch (e: Exception) {
                if (e is CancellationException) throw e
                message("Couldn’t finish that action. Please try again.")
            }
        }
    }

    private fun operation(error: String = "Couldn’t save. Check the details and try again.", block: suspend () -> Unit) {
        if (saving) return
        saving = true
        viewModelScope.launch {
            try { block() } catch (e: Exception) {
                if (e is CancellationException) throw e
                message(error)
            } finally { saving = false }
        }
    }
}
