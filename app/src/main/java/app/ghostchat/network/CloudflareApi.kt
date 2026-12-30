package app.ghostchat.network

import app.ghostchat.BuildConfig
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

    suspend fun createRoom(peerId: String): RoomCreateResponse = request(
        "/api/room/create", """{"peerId":${gson.toJson(peerId)}}""", RoomCreateResponse::class.java
    )
    suspend fun registerRoom(code: String, peerId: String, creatorToken: String): Boolean = withContext(Dispatchers.IO) {
        val body = """{"peerId":${gson.toJson(peerId)},"creatorToken":${gson.toJson(creatorToken)}}"""
        val req = Request.Builder().url("$baseUrl/api/room/$code/register").post(body.toRequestBody(json)).build()
        client.newCall(req).execute().use { it.isSuccessful }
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
    private suspend fun <T> request(path: String, body: String, type: Class<T>): T = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("$baseUrl$path").post(body.toRequestBody(json)).build()
        client.newCall(req).execute().use { response ->
            if (!response.isSuccessful) error("Backend request failed (${response.code})")
            gson.fromJson(response.body?.string() ?: error("Empty response"), type)
        }
    }
}
