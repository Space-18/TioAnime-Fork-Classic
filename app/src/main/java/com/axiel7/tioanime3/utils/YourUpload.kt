package com.axiel7.tioanime3.utils

import com.axiel7.tioanime3.model.Videos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Extracts the direct mp4 of a YourUpload embed (`file: 'https://vidcache.net:8161/.../video.mp4'`).
 * The mp4 host only answers when the request carries [REFERER]; the link contains a date token
 * and expires, so it must be resolved again every time (never stored).
 */
object YourUpload {

    const val REFERER = "https://www.yourupload.com/"
    const val SERVER_NAME = "YourUpload"
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 11) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"

    private val fileRegex = Regex("""file\s*:\s*['"](https?://[^'"]+\.mp4[^'"]*)['"]""")
    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    /** Original server id of the native player. The API no longer sends it. */
    const val DASH = "dash"

    /**
     * Server list with a "dash" entry (native player) built from the YourUpload embed, placed first
     * like the original server order. The real servers (YourUpload included) stay as they are.
     */
    fun withDash(videos: List<Videos>?): List<Videos> {
        val list = videos.orEmpty()
        if (list.any { it.id.equals(DASH, true) }) return list
        val embed = list.firstOrNull { it.id.equals(SERVER_NAME, true) || isYourUpload(it.url) } ?: return list
        return listOf(Videos(DASH, embed.url)) + list
    }

    fun isYourUpload(url: String?): Boolean = url?.contains("yourupload.com", ignoreCase = true) == true

    /** Returns the direct mp4 url or null when the page can't be read/parsed. */
    suspend fun resolve(embedUrl: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(embedUrl.replace("http://", "https://"))
                .header("User-Agent", USER_AGENT)
                .header("Referer", REFERER)
                .build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val html = response.body?.string() ?: return@use null
                fileRegex.find(html)?.groupValues?.get(1)
            }
        }.getOrNull()
    }

    /** Headers the player / DownloadManager must send for the mp4. */
    val playbackHeaders: Map<String, String> get() = mapOf("Referer" to REFERER, "User-Agent" to USER_AGENT)
}
