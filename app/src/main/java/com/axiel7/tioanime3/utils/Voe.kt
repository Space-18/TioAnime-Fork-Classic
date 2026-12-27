package com.axiel7.tioanime3.utils

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Extracts the direct mp4 of a Voe embed (`https://voe.sx/e/{id}`).
 *
 * - voe.sx only answers with `window.location.href = 'https://{mirror}/e/{id}'`; the mirror domain
 *   rotates, so the redirect is followed instead of hardcoding it.
 * - The mirror page keeps the player config in `<script type="application/json">["..."]</script>`,
 *   obfuscated as: ROT13 -> remove junk markers -> base64 -> shift chars by -3 -> reverse -> base64.
 * - The config has `source` (HLS, not used: needs the media3 HLS module) and `fallback`, a
 *   progressive mp4 that plays without extra headers (so Chromecast and downloads work too).
 *
 * Links are signed and expire (~4 h): resolve every time, never store them. Voe changes this
 * obfuscation from time to time; when decoding fails [resolve] returns null and the caller falls
 * back to the web embed.
 */
object Voe {

    const val SERVER_NAME = "Voe"
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 11) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"
    private const val MAX_REDIRECTS = 3

    private val redirectRegex = Regex("""window\.location\.href\s*=\s*['"](https?://[^'"]+)['"]""")
    private val configRegex = Regex(
        """<script type="application/json">\s*(\[.*?])\s*</script>""", RegexOption.DOT_MATCHES_ALL
    )
    private val junkMarkers = listOf("@$", "^^", "~@", "%?", "*~", "!!", "#&")

    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    fun isVoe(url: String?): Boolean = url?.contains("voe.sx", ignoreCase = true) == true

    /** Returns the direct mp4 url or null when the page can't be read or decoded. */
    suspend fun resolve(embedUrl: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            var url = embedUrl.replace("http://", "https://")
            repeat(MAX_REDIRECTS + 1) {
                val html = fetch(url) ?: return@runCatching null
                configRegex.find(html)?.let { match ->
                    val config = decode(JSONArray(match.groupValues[1]).getString(0))
                    return@runCatching mp4From(config)
                }
                url = redirectRegex.find(html)?.groupValues?.get(1) ?: return@runCatching null
            }
            null
        }.getOrNull()
    }

    private fun fetch(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()
        return http.newCall(request).execute().use { response ->
            if (response.isSuccessful) response.body?.string() else null
        }
    }

    private fun decode(raw: String): JSONObject {
        var text = rot13(raw)
        junkMarkers.forEach { text = text.replace(it, "") }
        val shifted = String(Base64.decode(text, Base64.DEFAULT), Charsets.ISO_8859_1)
            .map { (it.code - 3).toChar() }
            .joinToString("")
            .reversed()
        return JSONObject(String(Base64.decode(shifted, Base64.DEFAULT), Charsets.UTF_8))
    }

    private fun rot13(text: String): String = buildString(text.length) {
        for (c in text) append(
            when (c) {
                in 'a'..'z' -> 'a' + (c - 'a' + 13) % 26
                in 'A'..'Z' -> 'A' + (c - 'A' + 13) % 26
                else -> c
            }
        )
    }

    private fun mp4From(config: JSONObject): String? {
        config.optJSONArray("fallback")?.let { list ->
            for (i in 0 until list.length()) {
                val item = list.optJSONObject(i) ?: continue
                val file = item.optString("file")
                if (file.startsWith("http") && (item.optString("type") == "mp4" || file.contains(".mp4"))) {
                    return file
                }
            }
        }
        return config.optString("source").takeIf { it.startsWith("http") && it.contains(".mp4") }
    }
}
