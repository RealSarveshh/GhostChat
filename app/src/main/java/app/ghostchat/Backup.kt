package app.ghostchat

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.google.gson.JsonParser
import com.google.gson.Gson
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.*
import kotlinx.coroutines.*

/** .gc file = "GC1" + salt(16) + iv(12) + AES-GCM encrypted rooms. */
private fun crypt(mode: Int, password: String, salt: ByteArray, iv: ByteArray, data: ByteArray): ByteArray {
    val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        .generateSecret(PBEKeySpec(password.toCharArray(), salt, 200_000, 256)).encoded
    return Cipher.getInstance("AES/GCM/NoPadding").run {
        init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        doFinal(data)
    }
}

private fun pack(context: Context, password: String): ByteArray {
    val rooms = context.getSharedPreferences("rooms", 0).all
    val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
    val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
    return "GC1".toByteArray() + salt + iv +
        crypt(Cipher.ENCRYPT_MODE, password, salt, iv, Gson().toJson(rooms + ("couple" to context.getSharedPreferences("couple", 0).all)).toByteArray())
}

private fun unpack(context: Context, password: String, file: ByteArray) {
    require(file.size > 31 && String(file, 0, 3) == "GC1")
    val plain = crypt(Cipher.DECRYPT_MODE, password, file.copyOfRange(3, 19), file.copyOfRange(19, 31),
        file.copyOfRange(31, file.size))
    val json = JsonParser.parseString(String(plain)).asJsonObject
    val rooms = json.entrySet().filter { it.key.startsWith("token_") }
        .associate { it.key.removePrefix("token_") to it.value.asString }.toMutableMap()
    if (json.has("code")) rooms[json.get("code").asString] = json.get("token").asString   // older backup
    require(rooms.isNotEmpty() && rooms.keys.all { it.matches(Regex("[A-Za-z0-9-]{4,64}")) })
    val edit = context.getSharedPreferences("rooms", 0).edit()
    rooms.forEach { (code, token) ->
        edit.putString("token_$code", token)
        json.get("ttl_$code")?.let { edit.putInt("ttl_$code", it.asInt) }
    }
    edit.commit()
    json.getAsJsonObject("couple")?.let { saved ->
        val couple = context.getSharedPreferences("couple", 0).edit()
        saved.entrySet().forEach { couple.putString(it.key, it.value.asString) }
        couple.commit()
    }
}

private var backupPassword = ""

@Composable
fun BackupRows(onRestored: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf("") }   // "", "backup" or "restore"
    var password by remember { mutableStateOf("") }
    var file by remember { mutableStateOf<ByteArray?>(null) }
    var message by remember { mutableStateOf("") }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(pack(context, backupPassword)) } }.isSuccess
            }
            backupPassword = ""
            message = if (ok) "Backup saved." else "Backup failed."
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            file = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)!!.use { input ->
                        val buffer = ByteArray(65536)
                        var size = 0
                        while (size < buffer.size) {
                            val n = input.read(buffer, size, buffer.size - size)
                            if (n < 0) break
                            size += n
                        }
                        buffer.copyOf(size)
                    }
                }.getOrNull()
            }
            if (file != null) { asking = "restore" } else { message = "Couldn’t read that file." }
        }
    }

    SettingRow(lu(R.drawable.lu_download), "Back up rooms", "Save an encrypted .gc file", {
        if (context.getSharedPreferences("rooms", 0).all.keys.any { it == "code" || it.startsWith("token_") }) { password = ""; asking = "backup" }
        else { message = "No saved room to back up." }
    })
    SettingRow(lu(R.drawable.lu_upload), "Restore rooms", "Open a .gc backup file", {
        AppLock.picking = true; open.launch(arrayOf("*/*"))
    })
    if (message.isNotEmpty()) Subtitle(message)

    if (asking.isNotEmpty()) AlertDialog(
        onDismissRequest = { asking = "" },
        title = { Text(if (asking == "backup") "Set backup password" else "Enter backup password") },
        text = {
            Column {
                Subtitle(if (asking == "backup") "At least 6 characters. It can’t be recovered."
                    else "Rooms in the file are added to this phone.")
                OutlinedTextField(password, { password = it }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation())
            }
        },
        confirmButton = {
            TextButton(enabled = password.length >= 6, onClick = {
                if (asking == "backup") {
                    backupPassword = password; AppLock.picking = true; save.launch("ghostchat-backup.gc")
                } else {
                    val bytes = file
                    val pass = password
                    if (bytes != null) scope.launch {
                        val ok = withContext(Dispatchers.IO) { runCatching { unpack(context, pass, bytes) }.isSuccess }
                        message = if (ok) "Rooms restored." else "Wrong password or damaged file."
                        if (ok) onRestored()
                    }
                }
                asking = ""
            }) { Text("Continue") }
        },
        dismissButton = { TextButton(onClick = { asking = "" }) { Text("Cancel") } }
    )
}
