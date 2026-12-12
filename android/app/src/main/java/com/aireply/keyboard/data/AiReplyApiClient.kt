package com.aireply.keyboard.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class SuggestResult(
    val suggestions: List<String>,
    val autoReply: String
)

class AiReplyApiClient(private val prefs: PrefsManager) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun fetchSuggestions(
        incomingMessage: String,
        examples: List<ChatPair>
    ): SuggestResult? = withContext(Dispatchers.IO) {
        val examplesJson = JSONArray().apply {
            examples.forEach { pair ->
                put(
                    JSONObject().apply {
                        put("incoming", pair.incoming)
                        put("reply", pair.reply)
                    }
                )
            }
        }

        val body = JSONObject().apply {
            put("incoming_message", LocalChatStore.scrubPii(incomingMessage, prefs.lastIncomingSender))
            put("contact_alias", "Friend")
            put("style_profile", prefs.styleProfile)
            put("examples", examplesJson)
            put("app_name", "Instagram")
        }

        val request = Request.Builder()
            .url("${prefs.backendUrl}/api/v1/suggest")
            .post(body.toString().toRequestBody(jsonMediaType))
            .build()

        runCatching {
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val raw = resp.body?.string() ?: return@withContext null
                val json = JSONObject(raw)
                val arr = json.getJSONArray("suggestions")
                val list = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    list.add(arr.getString(i))
                }
                SuggestResult(
                    suggestions = list,
                    autoReply = json.optString("auto_reply", list.firstOrNull().orEmpty())
                )
            }
        }.getOrNull()
    }

    suspend fun generateStyleProfile(examples: List<ChatPair>): String? = withContext(Dispatchers.IO) {
        if (examples.size < 3) return@withContext null
        val examplesJson = JSONArray().apply {
            examples.forEach { pair ->
                put(
                    JSONObject().apply {
                        put("incoming", pair.incoming)
                        put("reply", pair.reply)
                    }
                )
            }
        }
        val body = JSONObject().apply {
            put("examples", examplesJson)
        }

        val request = Request.Builder()
            .url("${prefs.backendUrl}/api/v1/style-profile")
            .post(body.toString().toRequestBody(jsonMediaType))
            .build()

        runCatching {
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val raw = resp.body?.string() ?: return@withContext null
                JSONObject(raw).optString("style_profile").takeIf { it.isNotBlank() }
            }
        }.getOrNull()
    }
}
