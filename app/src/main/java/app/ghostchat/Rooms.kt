package app.ghostchat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.ghostchat.data.NativeChatState
import app.ghostchat.viewmodel.ChatViewModel

@Composable
fun RoomsPage(state: NativeChatState, vm: ChatViewModel) {
    var deleting by remember { mutableStateOf<String?>(null) }
    BackHandler { page = null }
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        TopBar("My rooms") { page = null }
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Subtitle(if (state.savedRooms.isEmpty()) "No permanent rooms yet. Create one with Forever." else state.status)
        LazyColumn(Modifier.weight(1f)) {
            items(state.savedRooms, key = { it }) { code ->
                SettingRow(lu(R.drawable.lu_messages_square), code, "Tap to open", { vm.openSavedRoom(code) }) {
                    IconButton(onClick = { deleting = code }, enabled = !state.busy) {
                        Icon(lu(R.drawable.lu_trash_2), "Delete $code")
                    }
                }
            }
        }
    }
    deleting?.let { code ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete room?") },
            text = { Text("The invite link for $code will stop working.") },
            confirmButton = { TextButton(onClick = { deleting = null; vm.deleteSavedRoom(code) }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }
}
