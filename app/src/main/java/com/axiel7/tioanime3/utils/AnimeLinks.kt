package com.axiel7.tioanime3.utils

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.axiel7.tioanime3.MyApplication
import com.axiel7.tioanime3.R
import com.axiel7.tioanime3.api.Constants
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.Executors

/**
 * Share links use the public web page (https://tioanime.com/anime/{slug}), so they also work for
 * people without the app. The original used Firebase Dynamic Links (tioanime.page.link), which
 * Google shut down in 2025; those links are still accepted when opened.
 */
object AnimeLinks {

    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val http by lazy { OkHttpClient() }
    private val animeInfo = Regex("""anime_info\s*=\s*\[\s*"(\d+)"\s*,\s*"([^"]*)"\s*,\s*"([^"]*)"""")

    fun webUrl(slug: String) = "https://tioanime.com/anime/$slug"

    fun isWebAnimeLink(uri: Uri?) =
        uri != null && uri.host?.removePrefix("www.") == "tioanime.com" &&
            uri.pathSegments.size >= 2 && uri.pathSegments[0] == "anime"

    data class Resolved(val id: Int, val type: Int, val title: String?)

    /** Web link -> anime id/type/title (background; callback on main thread, null if it fails). */
    fun resolve(uri: Uri, callback: (Resolved?) -> Unit) {
        val slug = uri.pathSegments[1]
        io.execute {
            val result = runCatching {
                val html = http.newCall(
                    Request.Builder().url(webUrl(slug)).header("User-Agent", "Mozilla/5.0").build()
                ).execute().use { it.body?.string().orEmpty() }
                val match = animeInfo.find(html) ?: return@runCatching null
                val id = match.groupValues[1].toInt()
                // The web page doesn't expose the type in a stable way: probe the API endpoints.
                val anime = (0..3).firstNotNullOfOrNull { type ->
                    runCatching {
                        MyApplication.api.getAnimeDetails("${Constants.detailsBaseUrl(type)}$id", null, Constants.AUTH)
                            .execute().body()?.data
                    }.getOrNull()
                }
                Resolved(id, anime?.type ?: 0, anime?.title ?: match.groupValues[3])
            }.getOrNull()
            main.post { callback(result) }
        }
    }

    /** Opens the Android share sheet with the anime link. Fetches the slug when not known. */
    fun share(context: Context, id: Int, type: Int, title: String?, slug: String?) {
        if (!slug.isNullOrEmpty()) {
            send(context, title, slug)
            return
        }
        io.execute {
            val fetched = runCatching {
                MyApplication.api.getAnimeDetails("${Constants.detailsBaseUrl(type)}$id", null, Constants.AUTH)
                    .execute().body()?.data?.slug
            }.getOrNull()
            main.post {
                if (fetched.isNullOrEmpty()) Toast.makeText(context, R.string.server_error, Toast.LENGTH_SHORT).show()
                else send(context, title, fetched)
            }
        }
    }

    private fun send(context: Context, title: String?, slug: String) {
        val url = webUrl(slug)
        val text = if (title.isNullOrBlank()) url else "${title.stripHtml()}\n$url"
        val intent = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, title)
            .putExtra(Intent.EXTRA_TEXT, text)
        context.startActivity(Intent.createChooser(intent, "Compartir anime"))
    }
}
