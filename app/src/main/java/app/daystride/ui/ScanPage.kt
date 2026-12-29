package app.daystride.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.net.toUri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.daystride.*
import app.daystride.R
import app.daystride.data.HttpFailure
import app.daystride.food.*
import kotlinx.coroutines.CancellationException

@Composable
fun ScanPage(model: JournalModel, state: Loaded, page: Page.Scan) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    fun allowed() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var permitted by remember { mutableStateOf(allowed()) }
    var denied by rememberSaveable { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var hasFlash by remember { mutableStateOf(false) }
    var torch by remember { mutableStateOf(false) }
    var code by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableStateOf<String?>(null) }
    var failure by rememberSaveable { mutableStateOf<String?>(null) }
    var attempt by rememberSaveable { mutableIntStateOf(0) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permitted = it
        denied = !it
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { permitted = allowed() }
    fun search(number: String) {
        if (!validBarcode(number)) return
        focus.clearFocus()
        code = number
        failure = null
        submitted = number
        attempt++
    }
    LaunchedEffect(submitted, attempt) {
        val number = submitted ?: return@LaunchedEffect
        if (failure != null) return@LaunchedEffect
        try {
            val product = model.lookup(number)
            if (product == null) {
                failure = "No complete label found. Enter the package values once to remember this barcode."
            } else {
                val recent = state.timeline.saved.find { it.key == product.key }
                model.back()
                model.push(Page.Portion(product, page.meal, recent?.amount ?: product.suggested))
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            failure = if (e is HttpFailure && e.status == 429) "Open Food Facts is busy. Try again later or enter a label."
                else "Couldn’t reach Open Food Facts. Check your connection or enter the label yourself."
        }
    }
    Frame("Scan barcode", model::back, action = {
        if (permitted && hasFlash && submitted == null && !failed) {
            RoundButton(if (torch) R.drawable.ic_flashlight_off else R.drawable.ic_flashlight, "Toggle flashlight") {
                torch = !torch
            }
        }
    }) {
        val number = submitted
        if (number == null) {
            if (permitted && !failed) {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(1.25f).clip(cardShape).background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    ScannerPreview(Modifier.matchParentSize(), torch, { hasFlash = it }, { failed = true }, ::search)
                    Box(Modifier.fillMaxWidth(.84f).fillMaxHeight(.48f).border(2.dp, Color.White, RoundedCornerShape(15.dp))) {
                        Box(Modifier.align(Alignment.Center).fillMaxWidth(.96f).height(1.dp).background(colors.glow))
                    }
                    Text("Center the barcode · Tap to focus", style = small, color = Color.White,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(13.dp)
                            .background(Color.Black.copy(alpha = .65f), controlShape).padding(horizontal = 12.dp, vertical = 7.dp))
                }
            } else {
                SurfaceCard {
                    Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        BadgeIcon(if (failed) R.drawable.ic_camera_off else R.drawable.ic_scan_barcode, colors.primary, 64.dp)
                        Text(if (failed) "Camera unavailable" else "Scan a package", style = section)
                        Text(
                            if (failed) "Enter the number under the barcode to look it up."
                            else if (denied) "Camera access is off. Allow it in Android settings or type the barcode below."
                            else "Allow camera access to scan a food label. Images never leave your phone.",
                            style = body, color = colors.muted, textAlign = TextAlign.Center,
                        )
                        if (!failed) ActionButton(if (denied) "Open app settings" else "Enable camera", icon = R.drawable.ic_camera) {
                            if (!denied) permission.launch(Manifest.permission.CAMERA)
                            else context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()))
                        }
                        if (failed) TextButton({ failed = false }) { Text("Retry camera") }
                    }
                }
            }
            SectionTitle("Enter barcode")
            TextFieldBox(code, "UPC or EAN", keyboard = KeyboardType.Number, maxLength = 14) {
                code = it.filter { c -> c in '0'..'9' }
            }
            if (code.isNotEmpty() && !validBarcode(code)) Hint("Use all 8, 12, 13 or 14 digits, including the check digit.")
            ActionButton("Look up food", icon = R.drawable.ic_search, enabled = validBarcode(code)) { search(code) }
        } else {
            SurfaceCard {
                Column(
                    Modifier.fillMaxWidth().padding(25.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(15.dp),
                ) {
                    if (failure == null) CircularProgressIndicator() else BadgeIcon(R.drawable.ic_barcode, colors.orange, 65.dp)
                    Text(number, style = title)
                    Text(failure ?: "Looking up product…", style = body, color = colors.muted, textAlign = TextAlign.Center)
                    if (failure != null) {
                        ActionButton("Enter nutrition label", icon = R.drawable.ic_square_pen) { model.push(Page.Custom(page.meal, code = number)) }
                        ActionButton("Try lookup again", quiet = true) { search(number) }
                    }
                    TextButton(onClick = { submitted = null; failure = null; code = "" }) { Text("Scan another barcode") }
                }
            }
        }
        Notice("New barcodes are sent to Open Food Facts. Saved labels are available offline. Always check the package.", R.drawable.ic_shield_check)
        TextButton(onClick = { model.push(Page.Custom(page.meal, code = code.takeIf(::validBarcode))) }) {
            Text("Enter a food manually")
        }
    }
}
