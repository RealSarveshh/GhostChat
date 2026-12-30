package app.ghostchat

import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.ui.platform.LocalContext
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import app.ghostchat.data.NativeChatState
import app.ghostchat.data.Screen
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.ghostchat.viewmodel.ChatViewModel

private val Bg = Color(0xFF0C1117)
private val PanelColor = Color(0xFF171F29)
private val Mint = Color(0xFF83E0B7)
private val TextMain = Color(0xFFEAF2F7)

class MainActivity : ComponentActivity() {
    private val vm: ChatViewModel by viewModels()

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.data?.lastPathSegment?.let(vm::openInvite)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE,
            android.view.WindowManager.LayoutParams.FLAG_SECURE)
        if (savedInstanceState == null) intent.data?.lastPathSegment?.let(vm::openInvite)
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Mint, background = Bg, surface = PanelColor)) {
            GhostChatScreen(vm)
        } }
    }
}

@Composable
fun GhostChatScreen(vm: ChatViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    var roomInput by remember { mutableStateOf("") }
    var messageInput by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    BackHandler(enabled = state.screen != Screen.HOME || state.busy) { vm.leaveRoom() }
    val context = LocalContext.current
    Surface(Modifier.fillMaxSize(), color = Bg) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("GHOSTCHAT", color = Mint, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                    Text("Private. Direct. Ephemeral.", color = TextMain, fontSize = 23.sp, fontWeight = FontWeight.SemiBold)
                }
                Text(if(state.connected) "● CONNECTED" else "● OFFLINE", color = if(state.connected) Mint else Color.Gray, fontSize = 11.sp)
            }
            Spacer(Modifier.height(22.dp))
            if (state.screen == Screen.HOME) {
                Panel {
                    Text("Start a private room", color = TextMain, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    listOf("TEMPORARY · 1 HOUR" to 1, "TEMPORARY · 24 HOURS" to 24, "PERMANENT" to 0).forEach { (label, hours) ->
                        // One saved permanent room per phone.
                        if (hours != 0 || state.savedRoom == null) {
                            Button(onClick = { vm.createRoom(hours) }, enabled = !state.busy,
                                modifier = Modifier.fillMaxWidth()) { Text(label) }
                        }
                    }
                    state.savedRoom?.let { code ->
                        OutlinedButton(onClick = vm::openSavedRoom, enabled = !state.busy,
                            modifier = Modifier.fillMaxWidth()) { Text("OPEN MY ROOM · $code") }
                        TextButton(onClick = vm::deleteSavedRoom, enabled = !state.busy) { Text("Delete permanent room") }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Panel {
                    Text("Join a room", color = TextMain, fontWeight = FontWeight.Bold)
                    OutlinedTextField(roomInput, { roomInput = it }, label = { Text("Room code") }, singleLine = true,
                        enabled = !state.busy, modifier = Modifier.fillMaxWidth())
                    Button(onClick = { vm.joinRoom(roomInput) }, enabled = !state.busy && roomInput.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()) { Text("JOIN") }
                }
                Spacer(Modifier.height(12.dp))
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                Status(state)
            } else {
                val host = state.screen == Screen.HOST
                Panel {
                    Text(if (host) "Your room" else "Joined room", color = Color.LightGray, fontSize = 13.sp)
                    Text(state.roomCode.orEmpty(), color = Mint, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    if (host) {
                        Button(onClick = { clipboard.setText(AnnotatedString(state.roomCode.orEmpty())) },
                            modifier = Modifier.fillMaxWidth()) { Text("COPY CODE") }
                        Button(onClick = {
                            val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, vm.inviteBase + state.roomCode)
                            context.startActivity(Intent.createChooser(send, "Share invite"))
                        }, modifier = Modifier.fillMaxWidth()) { Text("SHARE INVITE LINK") }
                    }
                    OutlinedButton(onClick = vm::leaveRoom, modifier = Modifier.fillMaxWidth()) {
                        Text(if (!host) "LEAVE ROOM" else if (state.permanent) "GO OFFLINE (KEEP ROOM)" else "CLOSE ROOM")
                    }
                }
                Spacer(Modifier.height(12.dp))
                Status(state)
                val timers = listOf(0 to "Off", 10 to "10s", 60 to "1m", 3600 to "1h")
                Text("Self-delete (new messages)", color = Color.LightGray, fontSize = 12.sp)
                if (host) {
                    Row {
                        timers.forEach { (seconds, label) ->
                            TextButton(onClick = { vm.setDeleteAfter(seconds) }) {
                                Text(if (state.deleteAfter == seconds) "● $label" else label)
                            }
                        }
                    }
                } else {
                    Text(timers.firstOrNull { it.first == state.deleteAfter }?.second ?: "${state.deleteAfter}s", color = Mint)
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp)) {
                    items(state.messages) { msg ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (msg.self) Arrangement.End else Arrangement.Start) {
                            Surface(color = if (msg.self) Color(0xFF244638) else PanelColor, shape = RoundedCornerShape(14.dp)) {
                                Text(msg.text, color = TextMain, modifier = Modifier.padding(12.dp))
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(messageInput, { messageInput = it }, enabled = state.connected,
                        modifier = Modifier.weight(1f), placeholder = { Text("Ephemeral message…") }, singleLine = true)
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { vm.sendMessage(messageInput); messageInput = "" }, enabled = state.connected) { Text("SEND") }
                }
            }
        }
    }
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = PanelColor), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), content = content)
    }
}

@Composable
private fun Status(state: NativeChatState) {
    Text(state.status, color = if (state.error != null) Color(0xFFFF8585) else Color.LightGray, fontSize = 13.sp)
}
