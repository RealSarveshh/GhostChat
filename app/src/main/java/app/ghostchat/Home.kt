package app.ghostchat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ghostchat.data.NativeChatState
import app.ghostchat.viewmodel.ChatViewModel

/** Warm Linen home: one screen of open pill rows. */
@Composable
fun Home(state: NativeChatState, vm: ChatViewModel) {
    var code by remember { mutableStateOf("") }
    val muted = theme.text.copy(alpha = 0.65f)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = theme.elevated, border = outline()) {
                Icon(painterResource(R.drawable.ic_ghost), null, Modifier.padding(10.dp).size(24.dp), tint = theme.accent)
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text("GhostChat", fontFamily = Serif, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
                Subtitle("Private chats that disappear.")
            }
            Surface(onClick = { page = "settings" }, shape = CircleShape, color = theme.elevated, border = outline()) {
                Icon(lu(R.drawable.lu_settings), "Settings", Modifier.padding(11.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        if (state.savedRooms.isNotEmpty()) {
            PillRow(R.drawable.lu_messages_square, "My rooms", "${state.savedRooms.size}", !state.busy) { page = "rooms" }
        }
        Heading("New room")
        Subtitle("Tap a duration to open a room right away.")
        PillRow(R.drawable.lu_timer, "1 hour", "Quick chat", !state.busy) { vm.createRoom(1) }
        PillRow(R.drawable.lu_moon, "24 hours", "Full day", !state.busy) { vm.createRoom(24) }
        PillRow(R.drawable.lu_infinity, "Forever", "Saved room", !state.busy) { vm.createRoom(0) }
        Heading("Join a friend")
        OutlinedTextField(code, { code = it }, placeholder = { Text("Code or invite link") }, singleLine = true,
            enabled = !state.busy, shape = CircleShape, modifier = Modifier.fillMaxWidth())
        Button(onClick = { vm.joinRoom(code) }, enabled = !state.busy && code.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Join room", fontSize = 15.sp) }
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(state.status, fontSize = 12.sp, color = if (state.error != null) MaterialTheme.colorScheme.error else muted)
    }
}

@Composable
private fun outline() = BorderStroke(1.dp, theme.line)

@Composable
private fun PillRow(icon: Int, title: String, hint: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, enabled = enabled, shape = CircleShape, color = theme.elevated, border = outline(),
        modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(lu(icon), null, tint = theme.accent)
            Text(title, Modifier.weight(1f).padding(horizontal = 14.dp), fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Subtitle(hint)
        }
    }
}
