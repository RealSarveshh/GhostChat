package app.ghostchat

import android.content.Context
import android.content.DialogInterface
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.withResumed
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.*

/** PIN lock. Only a salted PBKDF2 hash of the PIN is stored. */
object AppLock {
    private lateinit var app: Context
    private val prefs get() = app.getSharedPreferences("lock", Context.MODE_PRIVATE)
    var locked by mutableStateOf(false)
    var enabled by mutableStateOf(false)
        private set
    private var leftAt = 0L
    private var waitUntil = 0L

    fun init(context: Context) {
        if (::app.isInitialized) return
        app = context.applicationContext
        enabled = prefs.contains("hash")
        locked = enabled
        startWait()
    }
    var scramble: Boolean
        get() = prefs.getBoolean("scramble", false)
        set(v) = prefs.edit().putBoolean("scramble", v).apply()
    var biometric: Boolean
        get() = prefs.getBoolean("bio", false)
        set(v) = prefs.edit().putBoolean("bio", v).apply()
    var delaySeconds: Int
        get() = prefs.getInt("delay", 0)
        set(v) = prefs.edit().putInt("delay", v).apply()

    /** True while a file picker is open, so backup and restore aren't cut off (2 min limit). */
    var picking = false
    fun onStop() {
        leftAt = SystemClock.elapsedRealtime()
        if (enabled && delaySeconds == 0 && !picking) locked = true
    }
    fun onStart() {
        val limit = if (picking) maxOf(delaySeconds, 120) else delaySeconds
        if (enabled && leftAt > 0 && SystemClock.elapsedRealtime() - leftAt >= limit * 1000L) locked = true
        leftAt = 0
        picking = false
    }

    private fun hash(pin: String, salt: ByteArray): String {
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(pin.toCharArray(), salt, 120_000, 256))
        return Base64.encodeToString(key.encoded, Base64.NO_WRAP)
    }
    fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.edit().putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("hash", hash(pin, salt)).putInt("fails", 0).apply()
        enabled = true
    }
    fun disable() {
        prefs.edit().clear().apply()
        enabled = false
        locked = false
    }
    fun waitSeconds() = ((waitUntil - SystemClock.elapsedRealtime() + 999) / 1000).coerceAtLeast(0)
    // 30 s after 5 wrong tries, doubling up to 16 min. Restarting the app restarts the wait.
    private fun startWait() {
        val fails = prefs.getInt("fails", 0)
        if (fails >= 5) waitUntil = SystemClock.elapsedRealtime() + (30_000L shl (fails - 5).coerceAtMost(5))
    }
    fun verify(pin: String): Boolean {
        if (waitSeconds() > 0) return false
        val salt = Base64.decode(prefs.getString("salt", ""), Base64.NO_WRAP)
        val ok = hash(pin, salt) == prefs.getString("hash", null)
        prefs.edit().putInt("fails", if (ok) 0 else prefs.getInt("fails", 0) + 1).commit()
        if (!ok) startWait()
        return ok
    }

    fun canUseBiometric(context: Context) = Build.VERSION.SDK_INT >= 29 &&
        context.getSystemService(BiometricManager::class.java)?.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS

    fun askBiometric(activity: ComponentActivity, onOk: () -> Unit) {
        if (!canUseBiometric(activity) || Build.VERSION.SDK_INT < 29) return
        BiometricPrompt.Builder(activity).setTitle("Unlock GhostChat")
            .setNegativeButton("Use PIN", activity.mainExecutor, DialogInterface.OnClickListener { _, _ -> })
            .build()
            .authenticate(CancellationSignal(), activity.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = onOk()
            })
    }
}

@Composable
fun PinPad(title: String, message: String, onSubmit: (String) -> Unit, busy: Boolean = false) {
    var pin by remember { mutableStateOf("") }
    var round by remember { mutableStateOf(0) }
    val digits = remember(round, title) {
        val d = "1234567890".map { it.toString() }
        if (AppLock.scramble) d.shuffled(java.util.Random(SecureRandom().nextLong())) else d
    }
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        ScreenTitle(title)
        Subtitle(message)
        Text("●".repeat(pin.length).ifEmpty { " " }, fontSize = 28.sp, color = theme.accent)
        val keys = digits.take(9) + "⌫" + digits[9] + "✓"
        keys.chunked(3).forEach { row ->
            Row {
                row.forEach { key ->
                    FilledTonalButton(enabled = !busy, modifier = Modifier.padding(6.dp).size(76.dp), onClick = {
                        when (key) {
                            "⌫" -> pin = pin.dropLast(1)
                            "✓" -> if (pin.length >= 4) { onSubmit(pin); pin = ""; round++ }
                            else -> if (pin.length < 6) pin += key
                        }
                    }) {
                        when (key) {
                            "⌫" -> Icon(lu(R.drawable.lu_delete), "Delete")
                            "✓" -> Icon(lu(R.drawable.lu_check), "Confirm")
                            else -> Text(key, fontSize = 22.sp)
                        }
                    }
                }
            }
        }
    }
}

/** Checks a PIN off the main thread and reports wrong tries or the remaining wait. */
@Composable
fun VerifyPin(title: String, onOk: () -> Unit) {
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf("Enter 4–6 digits, then confirm") }
    var busy by remember { mutableStateOf(false) }
    PinPad(title, message, busy = busy, onSubmit = { pin ->
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.Default) { AppLock.verify(pin) }
            busy = false
            if (ok) onOk() else message =
                if (AppLock.waitSeconds() > 0) "Too many tries. Wait ${AppLock.waitSeconds()} s" else "Wrong PIN"
        }
    })
}

@Composable
fun LockScreen() {
    val activity = LocalContext.current as ComponentActivity
    fun bio() = AppLock.askBiometric(activity) { AppLock.locked = false }
    BackHandler { activity.moveTaskToBack(true) }
    LaunchedEffect(Unit) { if (AppLock.biometric) activity.lifecycle.withResumed { bio() } }
    Surface(Modifier.fillMaxSize(), color = theme.bg, contentColor = theme.text) {
        Box(Modifier.safeDrawingPadding()) {
            VerifyPin("GhostChat is locked") { AppLock.locked = false }
            if (AppLock.biometric) TextButton(onClick = ::bio, modifier = Modifier.align(Alignment.BottomCenter)) {
                Text("Use fingerprint / face")
            }
        }
    }
}
