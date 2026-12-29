package app.daystride.ui

import android.Manifest
import android.content.Intent
import androidx.core.net.toUri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.daystride.*
import app.daystride.R
import app.daystride.data.*
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun SettingsPage(model: JournalModel, state: Loaded) {
    val appName = stringResource(R.string.app_name)
    val p = state.prefs
    val update by model.updates.state.collectAsState()
    Frame("Settings", model::back) {
        SurfaceCard {
            InfoRow(R.drawable.ic_swatch_book, "Appearance", "${themes[p.accent] ?: "Custom color"} · ${p.appearance}") { model.push(Page.Theme) }
            Line(68.dp)
            InfoRow(R.drawable.ic_salad, "Nutrition profile",
                if (p.profile == null) "Set up personalized nutrition goals" else "Edit your details and review suggested goals",
                colors.berry) { model.push(Page.Profile) }
            Line(68.dp)
            InfoRow(R.drawable.ic_target, "Goals and units", "Nutrition, activity, rest and measurements", colors.orange) { model.push(Page.Goals) }
            Line(68.dp)
            InfoRow(R.drawable.ic_footprints, "Step tracking", p.stepSource.label, colors.blue) { model.push(Page.Steps) }
            Line(68.dp)
            InfoRow(R.drawable.ic_bell, "Daily reminder", p.dailyReminder?.asTime() ?: "Off", colors.purple) { model.push(Page.Reminder) }
        }
        SectionTitle("Privacy and storage")
        SurfaceCard {
            SwitchRow(R.drawable.ic_eye_off, "Screen privacy", "Block screenshots and hide Recents previews and widget totals.", p.privateScreen) {
                model.change { before -> before.copy(privateScreen = it) }
            }
            Line(68.dp)
            InfoRow(R.drawable.ic_database, "Your data", "Back up, restore, export or erase") { model.push(Page.Data) }
            Line(68.dp)
            InfoRow(R.drawable.ic_shield_check, "Privacy and permissions") { model.push(Page.Privacy) }
        }
        SectionTitle(appName)
        SurfaceCard {
            InfoRow(R.drawable.ic_download, "App updates", update.release?.let { "Version ${it.name} available" }
                ?: "GitHub · ${BuildConfig.VERSION_NAME}", colors.primary) { model.push(Page.Updates) }
            Line(68.dp)
            InfoRow(R.drawable.ic_info, "About $appName", "Food sources, licenses and feedback") { model.push(Page.About) }
        }
    }
}

@Composable
fun GoalsPage(model: JournalModel, state: Loaded) {
    val p = state.prefs
    var kcal by rememberSaveable { mutableStateOf(p.calories.toString()) }
    var protein by rememberSaveable { mutableStateOf(p.protein.toString()) }
    var carbs by rememberSaveable { mutableStateOf(p.carbs.toString()) }
    var fat by rememberSaveable { mutableStateOf(p.fat.toString()) }
    var steps by rememberSaveable { mutableStateOf(p.steps.toString()) }
    var active by rememberSaveable { mutableStateOf(p.activity.toString()) }
    var sleep by rememberSaveable { mutableStateOf((p.sleep / 60.0).short(2)) }
    var pounds by rememberSaveable { mutableStateOf(p.usePounds) }
    var miles by rememberSaveable { mutableStateOf(p.useMiles) }
    var ounces by rememberSaveable { mutableStateOf(p.useOunces) }
    val units = p.copy(usePounds = pounds, useOunces = ounces, useMiles = miles)
    var weight by rememberSaveable { mutableStateOf(p.weightGoalKg?.let { p.weight(it).short(2) }.orEmpty()) }
    // Converting the displayed text back on every save can move a goal across a BMI boundary.
    var weightKg by rememberSaveable { mutableStateOf(p.weightGoalKg) }
    var water by rememberSaveable { mutableStateOf(p.volume(p.water.toDouble()).short(2)) }
    val candidate = units.copy(
        calories = kcal.toIntOrNull() ?: 0, protein = protein.toIntOrNull() ?: 0,
        carbs = carbs.toIntOrNull() ?: 0, fat = fat.toIntOrNull() ?: 0,
        steps = steps.toIntOrNull() ?: 0, activity = active.toIntOrNull() ?: 0,
        sleep = ((sleep.number() ?: 0.0) * 60).roundToInt(),
        water = units.ml(water.number() ?: 0.0).roundToInt(),
        weightGoalKg = weightKg,
        welcomeDismissed = true,
    )
    Frame("Goals and units", model::back, footer = {
        if (!candidate.valid()) Hint("Use positive goal values. Check the ranges below.", Modifier.padding(bottom = 7.dp), colors.danger)
        ActionButton("Save goals", icon = R.drawable.ic_check, enabled = !model.saving && candidate.valid()) {
            model.saveGoals { before ->
                candidate.copy(
                    stepSource = before.stepSource, appearance = before.appearance, accent = before.accent,
                    dailyReminder = before.dailyReminder, privateScreen = before.privateScreen, previews = before.previews,
                    autoUpdate = before.autoUpdate,
                )
            }
        }
    }) {
        Hint("Set your own daily targets here. Editing them leaves your nutrition profile unchanged.")
        Text("Nutrition", style = section)
        NumberBox(kcal, "Daily calories", suffix = "kcal", whole = true) { kcal = it }
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            NumberBox(protein, "Protein", Modifier.weight(1f), "g", true) { protein = it }
            NumberBox(carbs, "Carbs", Modifier.weight(1f), "g", true) { carbs = it }
            NumberBox(fat, "Fat", Modifier.weight(1f), "g", true) { fat = it }
        }
        if (candidate.calories !in 1..99999 || listOf(candidate.protein, candidate.carbs, candidate.fat).any { it !in 1..9999 }) {
            Hint("Use positive whole numbers with up to 5 digits for calories and 4 for each macro.", color = colors.danger)
        } else {
            if (candidate.calories !in DietProfile.suggestedKcal) {
                Notice("This calorie goal is outside Avocado’s range for suggestions. Check the value with a health professional.", R.drawable.ic_circle_alert)
            }
            val macroKcal = 4 * (candidate.protein + candidate.carbs) + 9 * candidate.fat
            // Rounding each macro to the nearest gram can account for up to (4 + 4 + 9) / 2 kcal.
            if (abs(macroKcal - candidate.calories) > 8.5) {
                Hint("Your macro goals add up to about ${macroKcal.grouped()} kcal. Your calorie goal is set separately.")
            }
        }
        Text("Activity and sleep", style = section)
        NumberBox(steps, "Steps", whole = true) { steps = it }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberBox(active, "Active time", Modifier.weight(1f), "min", true) { active = it }
            NumberBox(sleep, "Sleep", Modifier.weight(1f), "hours") { sleep = it }
        }
        if (candidate.steps !in 1..999999 || candidate.activity !in 1..1440 || candidate.sleep !in 1..1440) {
            Hint("Use 1–999,999 steps and up to 24 hours in a day.", color = colors.danger)
        }
        Text("Water", style = section)
        Segments(listOf(false, true), ounces, { if (it) "US fluid oz" else "Milliliters" }) { next ->
            if (next != ounces) {
                water = water.number()?.let { units.copy(useOunces = next).volume(units.ml(it)).short(2) }.orEmpty()
                ounces = next
            }
        }
        NumberBox(water, "Water goal", suffix = units.waterUnit) { water = it }
        if (candidate.water !in 1..30000) Hint("Enter a volume between 1 and 30,000 ml.", color = colors.danger)
        Text("Weight", style = section)
        Segments(listOf(false, true), pounds, { if (it) "Pounds" else "Kilograms" }) { next ->
            if (next != pounds) {
                weight = weightKg?.let { units.copy(usePounds = next).weight(it).short(2) }.orEmpty()
                pounds = next
            }
        }
        NumberBox(weight, "Goal weight (optional)", suffix = units.weightUnit) {
            weight = it
            weightKg = if (it.isBlank()) null else units.kg(it.number() ?: 0.0)
        }
        if (candidate.weightGoalKg != null) {
            when {
                candidate.weightGoalKg !in 0.1..1500.0 -> Hint("Check your goal weight and units.", color = colors.danger)
                p.profile?.atOrBelowLossBoundary(candidate.weightGoalKg) == true ->
                    Notice("At your profile height, this goal would mean a BMI of 18.5 or lower. Avocado won’t suggest weight loss. Check with a health professional.", R.drawable.ic_circle_alert)
                else -> Hint("Changing your goal weight won’t recalculate your calorie goal.")
            }
        }
        Text("Distance", style = section)
        Segments(listOf(false, true), miles, { if (it) "Miles" else "Kilometers" }) { miles = it }
    }
}

@Composable
fun ReminderPage(model: JournalModel, state: Loaded) {
    val context = LocalContext.current
    var enabled by rememberSaveable { mutableStateOf(state.prefs.dailyReminder != null) }
    var minute by rememberSaveable { mutableIntStateOf(state.prefs.dailyReminder ?: (19 * 60)) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) { model.setReminder(minute); denied = false } else denied = true
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (Reminder.allowed(context)) denied = false }
    Frame("Daily reminder", model::back, footer = {
        ActionButton("Save reminder", enabled = !model.saving) {
            when {
                !enabled -> model.setReminder(null)
                Build.VERSION.SDK_INT >= 33 && !Reminder.allowed(context) -> permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else -> model.setReminder(minute)
            }
        }
    }) {
        SurfaceCard {
            SwitchRow(R.drawable.ic_bell_ring, "Daily check-in", "A quiet prompt to update your journal.", enabled) { enabled = it }
        }
        if (enabled) {
            TimeRow(minute, "Remind me around") { minute = it }
            Notice("Your reminder never includes health details. Android battery settings may delay delivery.")
            if (denied) {
                Hint("Notifications are off. Allow them in Android settings, then save the reminder.", color = colors.danger)
                ActionButton("Notification settings", quiet = true) {
                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                }
            }
        }
    }
}

@Composable
fun DataPage(model: JournalModel) {
    val appName = stringResource(R.string.app_name)
    val createJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        it?.let { uri -> model.export(uri, false) }
    }
    val createCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {
        it?.let { uri -> model.export(uri, true) }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        it?.let(model::read)
    }
    var erase by remember { mutableStateOf(false) }
    val name = "$appName-${java.time.LocalDate.now()}"
    Frame("Your data", model::back) {
        Notice("Your journal stays on this phone. Save a backup before uninstalling or switching devices.", R.drawable.ic_database)
        if (model.saving) LinearProgressIndicator(Modifier.fillMaxWidth())
        SurfaceCard {
            InfoRow(R.drawable.ic_file_down, "Save backup", "A restorable JSON file with your journal, nutrition profile, saved foods, steps and settings.") {
                if (!model.saving) createJson.launch("$name.json")
            }
            Line(67.dp)
            InfoRow(R.drawable.ic_file_up, "Restore backup", "Choose an $appName JSON backup to review.") {
                if (!model.saving) restore.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
            }
            Line(67.dp)
            InfoRow(R.drawable.ic_file_spreadsheet, "Export CSV", "Entries and one step total per day in metric units.") {
                if (!model.saving) createCsv.launch("$name.csv")
            }
        }
        Hint("Exported files contain private information in plain text. Choose a location you trust.")
        SurfaceCard {
            InfoRow(R.drawable.ic_trash_2, "Erase local data", "Delete your entries, saved foods and preferences.", colors.danger) {
                if (!model.saving) erase = true
            }
        }
    }
    model.import?.let { backup ->
        Confirm(
            "Replace this journal?",
            "The backup contains ${backup.entries.size} entries, ${backup.foods.size} saved foods and ${backup.readings.size} step records. It will replace your $appName journal and settings on this phone. Reminders and automatic tracking will be off.",
            "Restore", model::cancelImport, true, model::restore,
        )
    }
    if (erase) Confirm(
        "Erase local data?",
        "Your journal, nutrition profile, saved foods, step history and preferences will be deleted. Files you exported and Health Connect records will stay. This can’t be undone.",
        "Erase all", { erase = false }, true,
    ) { erase = false; model.clear() }
}

@Composable
fun PrivacyPage(back: () -> Unit) {
    val appName = stringResource(R.string.app_name)
    Frame("Privacy and permissions", back) {
        Notice("No account, advertising or analytics. $appName keeps your journal in the app’s private storage on this device.", R.drawable.ic_shield_check)
        listOf(
            "Daily steps" to "If you connect Health Connect, $appName reads up to 30 days of aggregate step totals to show your activity and trends. It doesn’t write to Health Connect or share those totals. You can revoke access in Health Connect at any time.",
            "Phone sensor" to "If you choose the phone sensor, physical activity access lets $appName count new steps. A foreground service runs until you turn it off. Location isn’t requested.",
            "Barcode scanner" to "The camera decodes package barcodes on this phone. For new product lookups, $appName sends the barcode to Open Food Facts. Images, diary entries and goals stay here.",
            "Updates" to "When enabled, $appName checks GitHub for updates when you open the app, about once a day. You can check manually or turn this off. You choose when to download and install.",
            "Network requests" to "Like other web requests, GitHub and Open Food Facts receive your IP address, the requested resource and app version when you use their services.",
            "Nutrition profile" to "Your details and goals stay on this device. Nutrition estimates are calculated here. JSON backups include your profile. CSV exports leave it out. You can remove your profile in Settings without deleting your journal.",
            "Backups and deletion" to "Android cloud backup is disabled. You can save an unencrypted file to a location you choose or erase your local journal in Settings → Your data. Removing this app clears local records, leaving exported files and Health Connect unchanged.",
            "Personal use" to "Food values and device readings can be incomplete. $appName is a personal journal. It doesn’t diagnose conditions or prescribe nutrition or exercise goals.",
        ).forEach { (heading, text) -> Text(heading, style = section); Text(text, style = body, color = colors.muted) }
    }
}

@Composable
fun AboutPage(model: JournalModel) {
    val appName = stringResource(R.string.app_name)
    val context = LocalContext.current
    var license by rememberSaveable { mutableStateOf<String?>(null) }
    fun visit(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
            .onFailure { model.message("No browser available.") }
    }
    Frame("About $appName", model::back) {
        SurfaceCard {
            Box(Modifier.fillMaxWidth().heightIn(min = 135.dp)) {
                Hills(Modifier.matchParentSize())
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(appName, style = title, color = androidx.compose.ui.graphics.Color.White)
                    Text(BuildConfig.VERSION_NAME, style = label, color = androidx.compose.ui.graphics.Color.White)
                }
            }
            InfoRow(R.drawable.ic_github, "Source on GitHub", "Report an issue or suggest a feature") { visit(REPOSITORY) }
        }
        SectionTitle("Food data")
        SurfaceCard {
            InfoRow(R.drawable.ic_wheat, "USDA FoodData Central", "SR Legacy · April 2018 · Public domain") { visit("https://fdc.nal.usda.gov/") }
            Line(67.dp)
            InfoRow(R.drawable.ic_scan_barcode, "Open Food Facts", "Product data © Open Food Facts contributors · ODbL 1.0") { visit("https://world.openfoodfacts.org/data") }
        }
        SectionTitle("Design credits")
        SurfaceCard {
            InfoRow(R.drawable.ic_swatch_book, "Lucide icons", "ISC and MIT") { license = "Lucide.txt" }
            Line(67.dp)
            InfoRow(R.drawable.ic_file_text, "Plus Jakarta Sans", "SIL Open Font License") { license = "PlusJakartaSans-OFL.txt" }
        }
        Hint("Built for personal tracking. Check package labels and device readings. The starting goals are examples.")
    }
    license?.let { path ->
        val text = remember(path) { context.assets.open(path).bufferedReader().use { it.readText() } }
        AlertDialog(
            onDismissRequest = { license = null },
            title = { Text("License") },
            text = { Text(text, Modifier.verticalScroll(rememberScrollState()), style = detail) },
            confirmButton = { TextButton({ license = null }) { Text("Done") } },
        )
    }
}
