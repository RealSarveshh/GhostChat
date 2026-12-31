package app.ghostchat

import android.content.Context
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ghostchat.network.CloudflareApi
import app.ghostchat.network.LegalDoc
import com.google.gson.Gson
import kotlin.math.*

/** null = home. */
var page by mutableStateOf<String?>(null)

@Composable
fun SettingsPages(current: String, onRestored: () -> Unit) {
    val back = { page = if (current == "settings") null else "settings" }
    BackHandler(onBack = back)
    if (current == "lock") { LockSettings(back); return }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
        when (current) {
            "settings" -> {
                TopBar("Settings", back)
                val prefs = LocalContext.current.getSharedPreferences("ui", Context.MODE_PRIVATE)
                Heading("Appearance")
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    themes.forEach { t ->
                        Column(Modifier.clickable { theme = t; prefs.edit().putString("theme", t.name).apply() }.padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(40.dp).border(2.dp, if (t.name == theme.name) theme.accent else Color.Transparent, CircleShape)
                                .padding(5.dp).background(t.bg, CircleShape).padding(8.dp).background(t.accent, CircleShape))
                            Text(t.name, fontSize = 11.sp)
                        }
                    }
                }
                Heading("Security")
                SettingRow(lu(R.drawable.lu_lock), "App lock", "PIN, fingerprint and auto-lock", { page = "lock" })
                Heading("Backup")
                BackupRows(onRestored)
                Heading("More")
                SettingRow(lu(R.drawable.lu_info), "About", onClick = { page = "about" })
                Spacer(Modifier.height(24.dp))
                SettingRow(lu(R.drawable.lu_shield), "Privacy policy", onClick = { page = "privacy" })
                SettingRow(lu(R.drawable.lu_scale), "Disclaimer", onClick = { page = "disclaimer" })
            }
            "about" -> {
                TopBar("About", back)
                GhostHeader("GhostChat")
                Subtitle("Private chats that disappear.")
                Subtitle("Version ${BuildConfig.VERSION_NAME}")
            }
            else -> { TopBar(if (current == "privacy") "Privacy policy" else "Disclaimer", back); LegalPage(current) }
        }
    }
}

/** Server text, with the last downloaded copy shown when offline. */
@Composable
private fun LegalPage(id: String) {
    val prefs = LocalContext.current.getSharedPreferences("legal", Context.MODE_PRIVATE)
    var doc by remember(id) {
        mutableStateOf(runCatching { Gson().fromJson(prefs.getString(id, null), LegalDoc::class.java) }.getOrNull())
    }
    var status by remember(id) { mutableStateOf("Updating…") }
    var attempt by remember { mutableStateOf(0) }
    LaunchedEffect(id, attempt) {
        status = "Updating…"
        runCatching { CloudflareApi().legal(id) }
            .onSuccess { doc = it; status = ""; prefs.edit().putString(id, Gson().toJson(it)).apply() }
            .onFailure { status = if (doc == null) "Couldn’t load. Check your connection." else "Offline: showing saved copy." }
    }
    doc?.title?.takeIf { it != "Privacy policy" && it != "Disclaimer" }?.let { Heading(it) }
    Text(status, fontSize = 12.sp, color = theme.text.copy(alpha = 0.65f))
    Text(doc?.body.orEmpty())
    if (status.isNotEmpty() && status != "Updating…") TextButton(onClick = { attempt++ }) { Text("Retry") }
}

/**
 * Particles gather into a ghost while the title "decrypts", then drift apart.
 * Every 4th cycle is the rare one: they leave in a spiral. Tap to replay.
 */
@Composable
private fun GhostHeader(title: String) {
    val resolver = LocalContext.current.contentResolver
    val still = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    var replay by remember { mutableStateOf(0) }
    var time by remember { mutableStateOf(if (still) 3f else 0f) }
    LaunchedEffect(replay, still) {
        if (still) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (true) withFrameNanos { time = (it - start) / 1e9f }
    }
    val dots = remember {
        (0..30).flatMap { i -> (0..30).map { j -> i / 30f to j / 30f } }.filter { (x, y) ->
            val inside = if (y < .42f) hypot(x - .5f, y - .42f) < .36f
                else x in .14f..<.86f && y < .86f + .07f * sin(x * 26f)
            inside && hypot(x - .37f, y - .4f) > .075f && hypot(x - .63f, y - .4f) > .075f
        }
    }
    val phase = time % 8f
    val rare = (time / 8f).toInt() % 4 == 3
    val apart = when { phase < 1.6f -> 1f - phase / 1.6f; phase > 6.6f -> (phase - 6.6f) / 1.4f; else -> 0f }
    val spread = apart * apart
    Column(Modifier.fillMaxWidth().clickable { replay++ }, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(150.dp)) {
            dots.forEachIndexed { n, (x, y) ->
                val a = n * 2.4f + if (rare) spread * 7f else 0f
                val far = spread * size.width * (.3f + (n % 7) / 10f)
                val bob = sin(time * 2f + y * 4f) * 4.dp.toPx()
                drawCircle(if (rare && n % 3 == 0) theme.text else theme.accent, 1.6.dp.toPx(),
                    Offset(x * size.width + cos(a) * far, y * size.height + sin(a) * far + bob), alpha = 1f - spread * .85f)
            }
        }
        val shown = (phase / 1.6f * title.length).toInt()
        val noise = "#%&@*+=?<>01"
        Text(title.mapIndexed { i, ch -> if (still || i < shown) ch else noise[(i * 7 + (time * 14).toInt()) % noise.length] }
            .joinToString(""), fontSize = 28.sp, fontWeight = FontWeight.Medium, color = theme.accent)
    }
}

@Composable
private fun LockSettings(back: () -> Unit) {
    val activity = LocalContext.current as ComponentActivity
    // step: "" list, "off"/"change" verify first, "new", "confirm"
    var step by remember { mutableStateOf("") }
    var first by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("Choose 4–6 digits, then confirm") }
    var scramble by remember { mutableStateOf(AppLock.scramble) }
    var bio by remember { mutableStateOf(AppLock.biometric) }
    var delay by remember { mutableStateOf(AppLock.delaySeconds) }
    if (step != "") BackHandler { step = "" }
    when (step) {
        "off" -> VerifyPin("Enter current PIN") { AppLock.disable(); bio = false; scramble = false; delay = 0; step = "" }
        "change" -> VerifyPin("Enter current PIN") { step = "new" }
        "new" -> PinPad("New PIN", note, { first = it; step = "confirm" })
        "confirm" -> PinPad("Repeat PIN", "Then confirm", {
            if (it == first) { AppLock.setPin(it); step = "" } else { note = "PINs didn’t match. Try again"; step = "new" }
        })
        else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
            TopBar("App lock", back)
            val toggle = { step = if (AppLock.enabled) "off" else "new" }
            SettingRow(lu(R.drawable.lu_lock), "App lock", "Require a PIN to open", toggle) { Switch(AppLock.enabled, onCheckedChange = { toggle() }) }
            if (AppLock.enabled) {
                SettingRow(lu(R.drawable.lu_shuffle), "Scramble PIN pad", "Shuffle the number positions", { scramble = !scramble; AppLock.scramble = scramble }) { Switch(scramble, null) }
                if (AppLock.canUseBiometric(activity)) SettingRow(lu(R.drawable.lu_fingerprint), "Fingerprint / face unlock", "Skip typing the PIN", {
                    if (bio) { bio = false; AppLock.biometric = false }
                    else AppLock.askBiometric(activity) { bio = true; AppLock.biometric = true }
                }) { Switch(bio, null) }
                val delays = listOf(0 to "Immediately", 30 to "30 sec", 60 to "1 min", 300 to "5 min")
                SettingRow(lu(R.drawable.lu_clock), "Auto-lock", "Lock after leaving the app", {
                    delay = delays[(delays.indexOfFirst { it.first == delay } + 1) % delays.size].first
                    AppLock.delaySeconds = delay
                }) { Text(delays.first { it.first == delay }.second, color = theme.accent) }
                SettingRow(lu(R.drawable.lu_key_round), "Change PIN", onClick = { step = "change" })
                Text("Forgot your PIN? Clearing app data is the only reset, and it also removes your saved room.",
                    fontSize = 12.sp, color = theme.text.copy(alpha = 0.65f))
            }
        }
    }
}
