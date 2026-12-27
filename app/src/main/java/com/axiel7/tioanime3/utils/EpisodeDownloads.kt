package com.axiel7.tioanime3.utils

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import com.axiel7.tioanime3.R
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File

/** A downloaded (or downloading) episode linked to its anime. */
data class EpisodeDownload(
    val episodeId: Int,
    val animeId: Int,
    val animeType: Int,
    val animeTitle: String,
    val episodeNumber: Float,
    val fileName: String,
    val downloadId: Long,
    val createdAt: Long,
    /** Server the file came from ("YourUpload", "Voe"); null for downloads made before it was saved. */
    val server: String? = null,
)

/**
 * Registry of episode downloads (prefs key [KEY], JSON). Files live in the app Movies folder,
 * the same folder the original app used, so the Downloads screen keeps listing older files too.
 */
object EpisodeDownloads {

    private const val KEY = "episodeDownloads"
    private val gson = Gson()

    fun dir(context: Context): File? = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)

    fun file(context: Context, item: EpisodeDownload): File? = dir(context)?.let { File(it, item.fileName) }

    fun all(context: Context): List<EpisodeDownload> {
        val json = SharedPrefsHelpers.get(context).getString(KEY, null) ?: return emptyList()
        return runCatching {
            gson.fromJson<List<EpisodeDownload>>(json, object : TypeToken<List<EpisodeDownload>>() {}.type)
        }.getOrNull().orEmpty()
    }

    private fun save(context: Context, items: List<EpisodeDownload>) {
        SharedPrefsHelpers.get(context).saveString(KEY, gson.toJson(items))
    }

    fun find(context: Context, episodeId: Int) = all(context).firstOrNull { it.episodeId == episodeId }

    fun remove(context: Context, item: EpisodeDownload) {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        runCatching { dm.remove(item.downloadId) } // also deletes the (partial) file
        file(context, item)?.delete()
        save(context, all(context).filterNot { it.episodeId == item.episodeId })
    }

    /** DownloadManager status for the entry, or null when the system no longer knows it. */
    fun status(context: Context, item: EpisodeDownload): Pair<Int, Int>? {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        return runCatching {
            dm.query(DownloadManager.Query().setFilterById(item.downloadId)).use { c ->
                if (!c.moveToFirst()) return@use null
                val status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                val percent = if (total > 0) (done * 100 / total).toInt() else 0
                status to percent
            }
        }.getOrNull()
    }

    /** Queue the download with the headers the host requires and register it. */
    fun enqueue(
        context: Context,
        fileUrl: String,
        headers: Map<String, String>,
        episodeId: Int,
        animeId: Int,
        animeType: Int,
        animeTitle: String,
        episodeNumber: Float,
        server: String? = null,
    ) {
        val folder = dir(context) ?: run {
            Toast.makeText(context, R.string.server_error, Toast.LENGTH_SHORT).show()
            return
        }
        find(context, episodeId)?.let { existing ->
            val exists = file(context, existing)?.exists() == true
            val running = status(context, existing)?.first.let {
                it == DownloadManager.STATUS_RUNNING || it == DownloadManager.STATUS_PENDING || it == DownloadManager.STATUS_PAUSED
            }
            if (exists || running) {
                Toast.makeText(context, R.string.already_downloaded, Toast.LENGTH_SHORT).show()
                return
            }
            remove(context, existing)
        }
        val fileName = "ep_${animeId}_${episodeId}.mp4"
        val title = "$animeTitle ${context.getString(R.string.episode)} ${episodeNumber.formatEpisode()}"
        val request = DownloadManager.Request(Uri.parse(fileUrl))
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationUri(Uri.fromFile(File(folder, fileName)))
            .setTitle(title)
            .setDescription(context.getString(R.string.downloads))
            .setMimeType("video/mp4")
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(true)
        headers.forEach { (k, v) -> request.addRequestHeader(k, v) }
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val id = runCatching { dm.enqueue(request) }.getOrElse {
            Toast.makeText(context, R.string.server_error, Toast.LENGTH_SHORT).show()
            return
        }
        val entry = EpisodeDownload(
            episodeId, animeId, animeType, animeTitle, episodeNumber, fileName, id, System.currentTimeMillis(), server
        )
        save(context, all(context).filterNot { it.episodeId == episodeId } + entry)
        Toast.makeText(context, R.string.begin_download, Toast.LENGTH_SHORT).show()
    }
}
