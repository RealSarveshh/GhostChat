package app.ghostchat.network

import app.ghostchat.BuildConfig
import app.ghostchat.data.PollResponse
import app.ghostchat.data.Signal
import app.ghostchat.data.RoomCreateResponse
import app.ghostchat.data.RoomLookupResponse
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class Video(val id: String?, val title: String?, val channel: String?)

data class LegalDoc(val title: String?, val body: String?)

/**
 * Calls the existing GhostChat room registry routes.
 * Set GHOSTCHAT_BASE_URL in gradle.properties.
 */
class CloudflareApi(baseUrl: String = BuildConfig.BASE_URL) {
    private val baseUrl = baseUrl.trim().trimEnd('/')
    private val gson = Gson()
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(25, TimeUnit.SECONDS).build()
    private val json = "application/json; charset=utf-8".toMediaType()

    val inviteBase = "${this.baseUrl}/invite/"

    suspend fun createRoom(peerId: String, ttlHours: Int): RoomCreateResponse = request(
        "/api/room/create", """{"peerId":${gson.toJson(peerId)},"ttlHours":$ttlHours}""", RoomCreateResponse::class.java
    )
    suspend fun registerRoom(code: String, peerId: String, creatorToken: String): Int = withContext(Dispatchers.IO) {
        val body = """{"peerId":${gson.toJson(peerId)},"creatorToken":${gson.toJson(creatorToken)}}"""
        val req = Request.Builder().url("$baseUrl/api/room/$code/register").post(body.toRequestBody(json)).build()
        client.newCall(req).execute().use { it.code }
    }
    suspend fun deleteRoom(code: String, creatorToken: String): Boolean = withContext(Dispatchers.IO) {
        val body = """{"creatorToken":${gson.toJson(creatorToken)}}"""
        val req = Request.Builder().url("$baseUrl/api/room/$code").delete(body.toRequestBody(json)).build()
        client.newCall(req).execute().use { it.isSuccessful }
    }
    suspend fun lookupRoom(code: String): RoomLookupResponse = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("$baseUrl/api/room/${URLEncoder.encode(code, "UTF-8")}").get().build()
        client.newCall(req).execute().use { response ->
            if (!response.isSuccessful) error("Room not found (${response.code})")
            gson.fromJson(response.body?.string() ?: error("Empty response"), RoomLookupResponse::class.java)
        }
    }
    suspend fun youtube(query: String): List<Video> = withContext(Dispatchers.IO) {
        val q = java.net.URLEncoder.encode(query, "UTF-8")
        client.newCall(Request.Builder().url("$baseUrl/api/yt/search?q=$q").get().build()).execute().use { response ->
            if (!response.isSuccessful) error("Search unavailable (${response.code})")
            gson.fromJson(response.body?.string() ?: "[]", Array<Video>::class.java).toList()
        }
    }
    suspend fun legal(page: String): LegalDoc = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("$baseUrl/api/legal/$page").get().build()
        client.newCall(req).execute().use { response ->
            if (!response.isSuccessful) error("Page unavailable (${response.code})")
            gson.fromJson(response.body?.string() ?: error("Empty response"), LegalDoc::class.java)
        }
    }
    suspend fun sendSignal(dst: String, signal: Signal) {
        val body = gson.toJson(mapOf("dst" to dst, "payload" to gson.toJson(signal)))
        request("/api/signal/send", body, Any::class.java)
    }
    suspend fun poll(id: String, after: Long): Pair<Long, List<Signal>> = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("$baseUrl/api/signal/poll?id=$id&after=$after&wait=5").build()
        client.newCall(req).execute().use { response ->
            if (!response.isSuccessful) throw java.io.IOException("Signal poll failed (${response.code})")
            val result = gson.fromJson(response.body?.string(), PollResponse::class.java)
            result.last to result.messages.mapNotNull { runCatching { gson.fromJson(it, Signal::class.java) }.getOrNull() }
        }
    }
    private suspend fun <T> request(path: String, body: String, type: Class<T>): T = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("$baseUrl$path").post(body.toRequestBody(json)).build()
        client.newCall(req).execute().use { response ->
            if (!response.isSuccessful) error("Backend request failed (${response.code})")
            gson.fromJson(response.body?.string() ?: error("Empty response"), type)
        }
    }
}
