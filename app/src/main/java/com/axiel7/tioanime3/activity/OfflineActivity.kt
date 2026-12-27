package com.axiel7.tioanime3.activity

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.axiel7.tioanime3.R
import com.axiel7.tioanime3.api.Constants
import com.axiel7.tioanime3.utils.EpisodeDownload
import com.axiel7.tioanime3.utils.EpisodeDownloads
import com.axiel7.tioanime3.utils.formatEpisode
import com.axiel7.tioanime3.utils.openDetails
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File

/**
 * Downloads screen: episodes grouped under their anime (tap the anime → details, tap an episode
 * → play offline, long press → delete). Files without registry entry (older downloads) are
 * listed at the end under "Other files".
 */
class OfflineActivity : AppCompatActivity() {

    private sealed class Row {
        data class AnimeHeader(val animeId: Int, val animeType: Int, val title: String, val count: Int) : Row()
        data class EpisodeRow(val item: EpisodeDownload, val file: File?, val status: Int?, val percent: Int) : Row()
        data class OtherHeader(val title: String) : Row()
        data class OtherFile(val file: File) : Row()
    }

    private lateinit var recyclerView: RecyclerView
    private lateinit var emptyView: TextView
    private val adapter = RowsAdapter()
    private val handler = Handler(Looper.getMainLooper())
    private val refresher = object : Runnable {
        override fun run() {
            if (reload()) handler.postDelayed(this, 2000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.AppTheme)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_offline)
        setSupportActionBar(findViewById<Toolbar>(R.id.setting_toolbar))
        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(true)
            setDisplayShowHomeEnabled(true)
        }
        recyclerView = findViewById(R.id.recycler_episodes)
        emptyView = findViewById(R.id.offline_empty)
        recyclerView.adapter = adapter
        dirCache = EpisodeDownloads.dir(this)
    }

    override fun onResume() {
        super.onResume()
        handler.removeCallbacks(refresher)
        handler.post(refresher)
    }

    override fun onPause() {
        handler.removeCallbacks(refresher)
        super.onPause()
    }

    /** Rebuilds the rows; returns true while some download is still in progress. */
    @SuppressLint("NotifyDataSetChanged")
    private fun reload(): Boolean {
        val rows = mutableListOf<Row>()
        var inProgress = false
        val known = mutableSetOf<String>()

        val entries = EpisodeDownloads.all(this).mapNotNull { item ->
            known += item.fileName
            val file = EpisodeDownloads.file(this, item)
            val st = EpisodeDownloads.status(this, item)
            val exists = file?.exists() == true
            if (st == null && !exists) {
                // Neither the system nor the disk knows it anymore (cleared/deleted elsewhere).
                EpisodeDownloads.remove(this, item)
                return@mapNotNull null
            }
            val status = st?.first ?: DownloadManager.STATUS_SUCCESSFUL
            if (status == DownloadManager.STATUS_RUNNING || status == DownloadManager.STATUS_PENDING ||
                status == DownloadManager.STATUS_PAUSED
            ) inProgress = true
            Row.EpisodeRow(item, file, status, st?.second ?: 100)
        }

        entries.groupBy { it.item.animeId }
            .values
            .sortedByDescending { group -> group.maxOf { it.item.createdAt } }
            .forEach { group ->
                val first = group.first().item
                rows += Row.AnimeHeader(first.animeId, first.animeType, first.animeTitle, group.size)
                rows += group.sortedBy { it.item.episodeNumber }
            }

        val others = EpisodeDownloads.dir(this)?.listFiles()
            ?.filter { it.isFile && it.name !in known }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
        if (others.isNotEmpty()) {
            rows += Row.OtherHeader(getString(R.string.other_downloads))
            rows += others.map { Row.OtherFile(it) }
        }

        adapter.rows = rows
        adapter.notifyDataSetChanged()
        emptyView.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
        return inProgress
    }

    private fun episodeLabel(item: EpisodeDownload) =
        "${getString(R.string.episode)} ${item.episodeNumber.formatEpisode()}"

    private fun onEpisodeClick(row: Row.EpisodeRow) {
        when (row.status) {
            DownloadManager.STATUS_SUCCESSFUL -> {
                val file = row.file ?: return
                startActivity(
                    Intent(this, VideoActivity::class.java)
                        .putExtra("embedUrl", file.toURI().toString())
                        .putExtra("serverName", "local")
                        .putExtra("episodeId", row.item.episodeId)
                        .putExtra("animeTitle", "${row.item.animeTitle} ${episodeLabel(row.item)}")
                )
            }
            DownloadManager.STATUS_FAILED -> confirmDelete { EpisodeDownloads.remove(this, row.item) }
            else -> Toast.makeText(this, getString(R.string.download_progress, row.percent), Toast.LENGTH_SHORT).show()
        }
    }

    private fun confirmDelete(onDelete: () -> Unit) {
        MaterialAlertDialogBuilder(this, R.style.AlertDialogTheme)
            .setTitle(getString(R.string.confirm_delete))
            .setNegativeButton(getString(R.string.no)) { _, _ -> }
            .setPositiveButton(getString(R.string.yes)) { _, _ ->
                onDelete()
                handler.removeCallbacks(refresher)
                handler.post(refresher)
            }
            .create().show()
    }

    private inner class RowsAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        var rows: List<Row> = emptyList()

        override fun getItemCount() = rows.size

        override fun getItemViewType(position: Int) = when (rows[position]) {
            is Row.AnimeHeader, is Row.OtherHeader -> 0
            else -> 1
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val layout = if (viewType == 0) R.layout.list_item_offline_header else R.layout.list_item_offline
            val view = LayoutInflater.from(parent.context).inflate(layout, parent, false)
            return object : RecyclerView.ViewHolder(view) {}
        }

        @SuppressLint("SetTextI18n")
        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val v = holder.itemView
            when (val row = rows[position]) {
                is Row.AnimeHeader -> {
                    v.findViewById<ImageView>(R.id.offline_anime_poster).load(Constants.posterUrl(row.animeId)) {
                        error(R.drawable.ic_tioanime_white)
                    }
                    v.findViewById<TextView>(R.id.offline_anime_title).text = row.title
                    v.findViewById<TextView>(R.id.offline_anime_count).apply {
                        visibility = View.VISIBLE
                        text = getString(R.string.downloaded_count, row.count)
                    }
                    v.findViewById<View>(R.id.offline_anime_chevron).visibility = View.VISIBLE
                    v.setOnClickListener { openDetails(row.animeId, row.animeType, row.title) }
                }
                is Row.OtherHeader -> {
                    v.findViewById<ImageView>(R.id.offline_anime_poster).setImageResource(R.drawable.ic_tioanime_white)
                    v.findViewById<TextView>(R.id.offline_anime_title).text = row.title
                    v.findViewById<TextView>(R.id.offline_anime_count).visibility = View.GONE
                    v.findViewById<View>(R.id.offline_anime_chevron).visibility = View.GONE
                    v.setOnClickListener(null)
                    v.isClickable = false
                }
                is Row.EpisodeRow -> {
                    v.findViewById<ImageView>(R.id.movie_image).load(Constants.thumbUrl(row.item.animeId)) {
                        error(R.drawable.ic_tioanime_white)
                    }
                    v.findViewById<TextView>(R.id.episode_number).text = episodeLabel(row.item)
                    val state = when (row.status) {
                        DownloadManager.STATUS_SUCCESSFUL -> "${(row.file?.length() ?: 0) / 1_000_000} MB"
                        DownloadManager.STATUS_FAILED -> getString(R.string.download_failed)
                        DownloadManager.STATUS_PENDING -> getString(R.string.download_pending)
                        else -> getString(R.string.download_progress, row.percent)
                    }
                    // Server used for the download (older entries don't have it).
                    v.findViewById<TextView>(R.id.size).text =
                        row.item.server?.let { getString(R.string.download_server, state, it) } ?: state
                    v.alpha = if (row.status == DownloadManager.STATUS_SUCCESSFUL) 1f else 0.7f
                    v.setOnClickListener { onEpisodeClick(row) }
                    v.setOnLongClickListener {
                        confirmDelete { EpisodeDownloads.remove(this@OfflineActivity, row.item) }
                        true
                    }
                }
                is Row.OtherFile -> {
                    v.findViewById<ImageView>(R.id.movie_image).setImageResource(R.drawable.ic_tioanime_white)
                    v.findViewById<TextView>(R.id.episode_number).text = row.file.name
                    v.findViewById<TextView>(R.id.size).text = "${row.file.length() / 1_000_000} MB"
                    v.alpha = 1f
                    v.setOnClickListener {
                        startActivity(
                            Intent(this@OfflineActivity, VideoActivity::class.java)
                                .putExtra("embedUrl", Uri.fromFile(row.file).toString())
                                .putExtra("serverName", "local")
                                .putExtra("animeTitle", row.file.name)
                        )
                    }
                    v.setOnLongClickListener {
                        confirmDelete { row.file.delete() }
                        true
                    }
                }
            }
        }
    }

    companion object {
        var dirCache: File? = null
    }
}
