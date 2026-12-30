package app.ghostchat

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
private val Panel = Color(0xFF171F29)
private val Mint = Color(0xFF83E0B7)
private val TextMain = Color(0xFFEAF2F7)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE,
            android.view.WindowManager.LayoutParams.FLAG_SECURE)
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Mint, background = Bg, surface = Panel)) {
            GhostChatScreen()
        } }
    }
}

@Composable
fun GhostChatScreen(vm: ChatViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    var roomInput by remember { mutableStateOf("") }
    var messageInput by remember { mutableStateOf("") }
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
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text("Start a private room", color = TextMain, fontWeight = FontWeight.Bold)
                    Text("Create a room code using your existing Cloudflare room registry.", color = Color.LightGray, fontSize = 13.sp)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = vm::createRoom, modifier = Modifier.fillMaxWidth()) { Text("CREATE ROOM") }
                    state.roomCode?.let { Text("Room: $it", color = Mint, modifier = Modifier.padding(top=8.dp)) }
                }
            }
            Spacer(Modifier.height(12.dp))
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text("Join a room", color = TextMain, fontWeight = FontWeight.Bold)
                    OutlinedTextField(roomInput, { roomInput = it }, label = { Text("Room code") }, modifier = Modifier.fillMaxWidth())
                    Button(onClick = { vm.joinRoom(roomInput.trim()) }, modifier = Modifier.fillMaxWidth()) { Text("JOIN") }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(state.status, color = if(state.error != null) Color(0xFFFF8585) else Color.LightGray, fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
            Text("SESSION MESSAGES", color = Mint, fontSize = 11.sp, letterSpacing = 2.sp)
            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(vertical=8.dp)) {
                items(state.messages) { msg ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if(msg.self) Arrangement.End else Arrangement.Start) {
                        Surface(color = if(msg.self) Color(0xFF244638) else Panel, shape = RoundedCornerShape(14.dp)) {
                            Text(msg.text, color = TextMain, modifier = Modifier.padding(12.dp))
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(messageInput, { messageInput = it }, modifier = Modifier.weight(1f),
                    placeholder = { Text("Ephemeral message…") }, singleLine = true)
                Spacer(Modifier.width(8.dp))
                Button(onClick = { vm.sendMessage(messageInput); messageInput = "" }, enabled = state.connected) { Text("SEND") }
            }
            TextButton(onClick = vm::clearSession, modifier = Modifier.align(Alignment.End)) { Text("Clear session", color = Color.LightGray) }
        }
    }
}
