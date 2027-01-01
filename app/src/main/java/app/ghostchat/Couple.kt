package app.ghostchat

import android.app.DatePickerDialog
import android.content.Context
import android.os.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.gson.Gson
import java.time.LocalDate
import java.util.UUID

data class Entry(val v: String = "", val t: Long = 0)
data class CoupleData(var key: String = "", var on: Boolean? = null, val me: String = UUID.randomUUID().toString().take(8),
    val e: MutableMap<String, Entry> = mutableMapOf())
data class Packet(val op: String? = null, val key: String? = null, val e: Map<String, Entry>? = null,
    val data: String? = null, val i: Int = 0, val n: Int = 0)

/** Couple data lives on both phones; entries sync peer to peer and the newest one wins. */
object Couple {
    private lateinit var app: Context
    private val prefs get() = app.getSharedPreferences("couple", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val main = Handler(Looper.getMainLooper())
    var send: (String) -> Boolean = { false }
    var version by mutableStateOf(0)
        private set
    var paired by mutableStateOf(false)   // partner proved the key on this connection
        private set
    var invite by mutableStateOf<String?>(null)
        private set

    fun init(context: Context) { app = context.applicationContext }

    // View-once photo: sent in parts, held only in memory.
    var photo by mutableStateOf<String?>(null)
    var photoStatus by mutableStateOf("")
    private val parts = StringBuilder()
    private var nextPart = 0
    fun sendPhoto(data: String): Boolean {
        val chunks = data.chunked(12000)
        return paired && chunks.size <= 60 && chunks.withIndex().all { packet(Packet("photo", data = it.value, i = it.index, n = chunks.size)) }
    }
    fun applyTheme(name: String) {
        theme = themes.firstOrNull { it.name == name } ?: return
        app.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putString("theme", name).apply()
    }
    fun data(code: String) = runCatching { gson.fromJson(prefs.getString(code, null), CoupleData::class.java) }.getOrNull() ?: CoupleData()
    private fun save(code: String, d: CoupleData) { prefs.edit().putString(code, gson.toJson(d)).apply(); version++ }
    private fun packet(p: Packet) = send(gson.toJson(p))
    private fun sync(d: CoupleData) = d.e.entries.chunked(40).forEach { part -> packet(Packet("sync", e = part.associate { it.key to it.value })) }

    fun reset() = main.post { paired = false; invite = null; photo = null; photoStatus = ""; parts.clear(); nextPart = 0 }
    /** Couple mode is switched per room; paired rooms are on unless turned off. */
    fun isOn(code: String) = data(code).let { it.on ?: it.key.isNotEmpty() }
    fun setOn(code: String, on: Boolean, host: Boolean) {
        val d = data(code)
        d.on = on
        save(code, d)
        if (on && invite != null) accept(code) else if (on && host && !paired) start(code)
    }
    fun connected(code: String, host: Boolean) = main.post {
        val key = data(code).key
        if (host && key.isNotEmpty() && isOn(code)) packet(Packet("invite", key))
        if (!host && key.isNotEmpty()) packet(Packet("hello", key))
    }
    fun start(code: String) {
        val d = data(code)
        if (d.key.isEmpty()) d.key = UUID.randomUUID().toString()
        save(code, d)
        packet(Packet("invite", d.key))
    }
    fun accept(code: String) {
        val d = data(code)
        d.key = invite ?: return
        d.on = true
        invite = null
        save(code, d)
        packet(Packet("hello", d.key))
    }
    fun put(code: String, k: String, v: String) {
        val d = data(code)
        // Always newer than what it replaces, even if the two phones’ clocks differ.
        val entry = Entry(v, maxOf(System.currentTimeMillis(), (d.e[k]?.t ?: 0) + 1))
        d.e[k] = entry
        save(code, d)
        if (paired) packet(Packet("sync", e = mapOf(k to entry)))
    }
    fun ping() = paired && packet(Packet("ping"))
    fun forget(code: String) { prefs.edit().remove(code).apply(); version++ }
    fun unpair(code: String) {
        if (paired) packet(Packet("unpair"))
        paired = false
        forget(code)
    }

    fun receive(code: String, raw: String, host: Boolean) = main.post {
        val p = runCatching { gson.fromJson(raw, Packet::class.java) }.getOrNull() ?: return@post
        val d = data(code)
        val keyOk = p.key != null && p.key == d.key
        when {
            p.op == "invite" && !host && p.key != null -> { if (keyOk) { packet(Packet("hello", d.key)) } else { invite = p.key } }
            p.op == "hello" && host && keyOk -> { paired = true; sync(d) }
            p.op == "sync" && d.key.isNotEmpty() -> {
                // The host only accepts data after a valid hello. The guest hears from the host after sending one.
                if (!paired && host) return@post
                val first = !paired
                paired = true
                p.e?.forEach { (k, n) ->
                    if (k.length <= 60 && n.v.length <= 500 && d.e.size < 600 && n.t > (d.e[k]?.t ?: 0)) d.e[k] = n
                }
                save(code, d)
                if (p.e?.containsKey("theme") == true) applyTheme(d.e["theme"]?.v.orEmpty())
                if (first) sync(d)
            }
            p.op == "photo" && paired && p.data != null && p.n in 1..60 -> {
                if (p.i == 0) { parts.clear(); nextPart = 0 }
                if (p.i == nextPart && p.data.length <= 12000) {
                    parts.append(p.data); nextPart++
                    if (nextPart == p.n) { photo = parts.toString(); parts.clear() }
                }
            }
            p.op == "ping" && paired && isOn(code) -> app.getSystemService(Vibrator::class.java)
                ?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 120, 100, 250), -1))
            p.op == "unpair" && paired -> { paired = false; forget(code) }
            else -> {}
        }
    }
}

private val questions = listOf("What made you smile today?", "What’s your favourite memory of us?",
    "Where should we go next?", "What is one thing I do that you love?", "What are you looking forward to?",
    "Which song reminds you of us?", "What would our perfect Sunday look like?", "What can I do for you this week?")
private val games = listOf("This or that: beach or mountains?", "This or that: call or text?",
    "Truth: what did you first notice about me?", "Dare: send your silliest nickname for me.",
    "This or that: cook at home or eat out?", "Truth: what is a small fear of yours?")

@Composable
fun CoupleScreen(code: String, host: Boolean, section: String, say: (String) -> Unit, back: () -> Unit) {
    BackHandler(onBack = back)
    val context = LocalContext.current
    val d = remember(code, Couple.version) { Couple.data(code) }
    fun v(k: String) = d.e[k]?.v.orEmpty()
    fun put(k: String, value: String) = Couple.put(code, k, value)
    var text by remember { mutableStateOf("") }
    val today = LocalDate.now().toEpochDay()
    val partner = d.e.keys.firstOrNull { it.startsWith("name:") && it != "name:${d.me}" }?.removePrefix("name:")
    val them = partner?.let { v("name:$it") }?.ifEmpty { null } ?: "Partner"
    fun use(action: (String) -> Unit) { if (text.isNotBlank()) { action(text.trim()); text = "" } }
    @Composable
    fun field(label: String) = OutlinedTextField(text, { text = it.take(300) }, label = { Text(label) },
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
    val title = mapOf("list" to "Shared list", "games" to "Mini games", "daily" to "Mood and question",
        "days" to "Our dates", "photo" to "View-once photo", "music" to "Listen together").getOrElse(section) { "Us" }

    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
        TopBar(title, back)
        Subtitle(if (Couple.paired) "Connected with $them" else "Partner not connected. Changes sync later.")
        when (section) {
            "us" -> {
                if (Couple.invite != null) Button({ Couple.accept(code) }) { Text("Accept couple invite") }
                else if (host && !Couple.paired) TextButton({ Couple.start(code) }) { Text("Send invite") }
                field("My nickname")
                TextButton({ use { put("name:${d.me}", it.take(24)) } }) { Text("Save nickname") }
                OurTheme(code, d)
                if (d.key.isNotEmpty()) TextButton({ Couple.unpair(code); back() }) {
                    Text("Unpair and delete couple data", color = theme.error)
                }
            }
            "list" -> {
                field("Movie, place, date idea…")
                TextButton({ use { put("list:${UUID.randomUUID().toString().take(8)}", "0$it") } }) { Text("Add to list") }
                d.e.filter { it.key.startsWith("list:") && it.value.v.isNotEmpty() }.forEach { (k, item) ->
                    val done = item.v.startsWith("1")
                    SettingRow(null, item.v.drop(1), if (done) "Done" else null, { put(k, (if (done) "0" else "1") + item.v.drop(1)) }) {
                        TextButton({ put(k, "") }) { Text("Remove") }
                    }
                }
            }
            "daily" -> {
                Heading("Mood today")
                Row {
                    listOf("Happy", "Calm", "Tired", "Low").forEach { m ->
                        FilterChip(v("mood:$today:${d.me}") == m, { put("mood:$today:${d.me}", m) }, { Text(m) }, Modifier.padding(end = 6.dp))
                    }
                }
                Subtitle("$them: ${v("mood:$today:$partner").ifEmpty { "not shared yet" }}")
                Heading("Daily question")
                Text(questions[(today % questions.size).toInt()])
                val mine = v("answer:$today:${d.me}")
                if (mine.isEmpty()) {
                    field("Your answer")
                    TextButton({ use { put("answer:$today:${d.me}", it) } }) { Text("Save answer") }
                } else {
                    Subtitle("You: $mine")
                    Subtitle("$them: ${v("answer:$today:$partner").ifEmpty { "waiting…" }}")
                }
            }
            "days" -> {
                val since = v("since").toLongOrNull()
                Heading("Days together")
                if (since != null) {
                    var next = LocalDate.ofEpochDay(since).withYear(LocalDate.now().year)
                    if (next.toEpochDay() < today) next = next.plusYears(1)
                    ScreenTitle("${today - since} days")
                    Subtitle("Anniversary in ${next.toEpochDay() - today} days")
                }
                TextButton({
                    val s = since?.let(LocalDate::ofEpochDay) ?: LocalDate.now()
                    DatePickerDialog(context, { _, y, m, day -> put("since", LocalDate.of(y, m + 1, day).toEpochDay().toString()) },
                        s.year, s.monthValue - 1, s.dayOfMonth).apply { datePicker.maxDate = System.currentTimeMillis() }.show()
                }) { Text(if (since == null) "Set our date" else "Change date") }
                Birthdays(code, d)
                Heading("Time capsule")
                field("Note to open later")
                Row {
                    listOf(1, 7, 30).forEach { n ->
                        TextButton({ use { put("note:${UUID.randomUUID().toString().take(8)}", "${today + n}|$it") } }) { Text("Seal $n d") }
                    }
                }
                d.e.filter { it.key.startsWith("note:") }.values.forEach {
                    val unlock = it.v.substringBefore('|').toLongOrNull() ?: 0
                    Subtitle(if (unlock <= today) it.v.substringAfter('|') else "Sealed for ${unlock - today} more days")
                }
            }
            "games" -> {
                TicTacToe(code, d)
                Heading("Chat games")
                TextButton({ say(games.random()); back() }, enabled = Couple.paired) { Text("Send a truth, dare or this-or-that") }
            }
            "photo" -> PhotoOnce()
            "music" -> ListenTogether(code, d)
        }
    }
}
