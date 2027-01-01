package app.ghostchat

import android.app.DatePickerDialog
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import kotlinx.coroutines.*

/** Shrinks a photo to 1024 px JPEG so it fits through the peer connection. */
private fun shrink(context: android.content.Context, uri: Uri): String? = runCatching {
    require(Build.VERSION.SDK_INT >= 28)
    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
        val scale = minOf(1f, 1024f / maxOf(info.size.width, info.size.height))
        decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
    val out = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, 70, out)
    Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}.getOrNull()

@Composable
fun Birthdays(code: String, d: CoupleData) {
    val context = LocalContext.current
    val today = LocalDate.now()

    Heading("Birthdays")
    d.e.filter { it.key.startsWith("bday:") }.forEach { (k, entry) ->
        val born = LocalDate.ofEpochDay(entry.v.toLongOrNull() ?: 0)
        var next = born.withYear(today.year)
        if (next < today) next = born.withYear(today.year + 1)
        val who = if (k == "bday:${d.me}") "You" else d.e["name:${k.removePrefix("bday:")}"]?.v ?: "Partner"
        Subtitle("$who: in ${next.toEpochDay() - today.toEpochDay()} days")
    }
    TextButton({
        DatePickerDialog(context, { _, y, m, day -> Couple.put(code, "bday:${d.me}", LocalDate.of(y, m + 1, day).toEpochDay().toString()) },
            2000, 0, 1).apply { datePicker.maxDate = System.currentTimeMillis() }.show()
    }) { Text("Set my birthday") }

}

@Composable
fun OurTheme(code: String, d: CoupleData) {
    Heading("Our theme")
    Row {
        themes.forEach { t ->
            FilterChip(d.e["theme"]?.v == t.name, { Couple.put(code, "theme", t.name); Couple.applyTheme(t.name) },
                { Text(t.name) }, Modifier.padding(end = 8.dp))
        }
    }

}

@Composable
fun PhotoOnce() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val data = withContext(Dispatchers.IO) { shrink(context, uri) }
            Couple.photoStatus = if (data != null && Couple.sendPhoto(data)) "Photo sent" else "Couldn’t send the photo"
        }
    }
    TextButton({
        AppLock.picking = true
        pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }, enabled = Couple.paired && Build.VERSION.SDK_INT >= 28) { Text("Send a photo") }
    if (Couple.photoStatus.isNotEmpty()) Subtitle(Couple.photoStatus)
    var shown by remember { mutableStateOf<Bitmap?>(null) }
    if (Couple.photo != null) Button({
        shown = runCatching { Base64.decode(Couple.photo.orEmpty(), Base64.NO_WRAP).let { BitmapFactory.decodeByteArray(it, 0, it.size) } }.getOrNull()
        Couple.photo = null
    }) { Text("Open photo once") }
    shown?.let { bitmap ->
        AlertDialog(onDismissRequest = { shown = null }, confirmButton = { TextButton({ shown = null }) { Text("Close") } },
            text = { Image(bitmap.asImageBitmap(), "Photo from partner") })
    }

}

@Composable
fun TicTacToe(code: String, d: CoupleData) {
    Heading("Tic-tac-toe")
    val round = d.e["round"]?.v?.toIntOrNull() ?: 0
    val moves = d.e.filter { it.key.startsWith("ttt:$round:") }
    val board = List(9) { moves["ttt:$round:$it"]?.v }
    val lines = listOf("012", "345", "678", "036", "147", "258", "048", "246")
    val winner = lines.firstNotNullOfOrNull { line ->
        val cells = line.map { board[it - '0'] }
        cells[0]?.takeIf { first -> cells.all { it == first } }
    }
    val myTurn = moves.values.maxByOrNull { it.t }?.v != d.me
    val over = winner != null || moves.size == 9
    Subtitle(when {
        winner == d.me -> "You won"
        winner != null -> "Your partner won"
        over -> "Draw"
        myTurn -> "Your move"
        else -> "Partner’s move"
    })
    for (r in 0..2) Row {
        for (c in 0..2) {
            val i = r * 3 + c
            OutlinedButton({ Couple.put(code, "ttt:$round:$i", d.me) }, Modifier.size(72.dp).padding(3.dp),
                enabled = !over && myTurn && board[i] == null) {
                Text(if (board[i] == null) "" else if (board[i] == d.me) "♥" else "○")
            }
        }
    }
    if (over) TextButton({ Couple.put(code, "round", "${round + 1}") }) { Text("Play again") }
}
