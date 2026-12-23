package com.axiel7.tioanime3.activity.ui

import android.content.Intent
import android.net.Uri
import android.util.Log
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.FragmentPagerAdapter
import com.axiel7.tioanime3.MyApplication
import com.axiel7.tioanime3.R
import com.axiel7.tioanime3.activity.VideoActivity
import com.axiel7.tioanime3.api.Constants
import com.axiel7.tioanime3.model.Episode
import com.axiel7.tioanime3.model.EpisodeResponse
import com.axiel7.tioanime3.utils.EpisodeDownloads
import com.axiel7.tioanime3.utils.YourUpload
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

/** Tabs pager used by home/directory/list/details (original anonymous FragmentPagerAdapter). */
@Suppress("DEPRECATION")
class SectionsPagerAdapter(fm: FragmentManager) :
    FragmentPagerAdapter(fm, BEHAVIOR_RESUME_ONLY_CURRENT_FRAGMENT) {
    private val fragments = mutableListOf<Fragment>()
    private val titles = mutableListOf<String>()

    fun addFragment(fragment: Fragment, title: String) {
        fragments.add(fragment)
        titles.add(title)
    }

    override fun getCount() = fragments.size
    override fun getItem(position: Int) = fragments[position]
    override fun getPageTitle(position: Int): CharSequence = titles[position]
}

/**
 * "More options" bottom sheet for an episode (servers / download / links / details).
 * Shared by LatestEpisodesFragment and EpisodesFragment (duplicated code in the original).
 */
object EpisodeOptions {

    fun show(
        fragment: Fragment,
        episodeId: Int,
        progressBar: ProgressBar,
        episodeTitle: String?,
        animeTitle: String?,
        canDownload: Boolean,
        animeType: Int = 0,
        fullAnimeTitle: String? = animeTitle,
        onDetails: (() -> Unit)?,
    ) {
        progressBar.visibility = View.VISIBLE
        MyApplication.api.getEpisode("${Constants.API_URL}episodes/$episodeId", Constants.AUTH)
            .enqueue(object : Callback<EpisodeResponse> {
                override fun onResponse(call: Call<EpisodeResponse>, response: Response<EpisodeResponse>) {
                    Log.d("nomames:", call.request().toString())
                    if (!response.isSuccessful || !fragment.isAdded) return
                    progressBar.visibility = View.GONE
                    val ep = response.body()?.data ?: return
                    buildDialog(fragment, ep, progressBar, episodeTitle, animeTitle, canDownload, animeType, fullAnimeTitle, onDetails)
                }

                override fun onFailure(call: Call<EpisodeResponse>, t: Throwable) {
                    Log.e("nomames:", t.toString())
                    progressBar.visibility = View.GONE
                    Toast.makeText(fragment.context, R.string.server_error, Toast.LENGTH_SHORT).show()
                }
            })
    }

    private fun buildDialog(
        fragment: Fragment,
        ep: Episode,
        progressBar: ProgressBar,
        episodeTitle: String?,
        animeTitle: String?,
        canDownload: Boolean,
        animeType: Int,
        fullAnimeTitle: String?,
        onDetails: (() -> Unit)?,
    ) {
        val activity = fragment.requireActivity()
        val servers = YourUpload.withDash(ep.videos)
        val serverNames = servers.map { it.id }
        val serverUrls = servers.map { it.url }
        val downloadTitles = ep.downloads.orEmpty().map { it.title.orEmpty() }
        val downloadUrls = ep.downloads.orEmpty().map { it.url }

        val dialog = BottomSheetDialog(activity)
        dialog.setContentView(R.layout.dialog_more)

        dialog.findViewById<TextView>(R.id.details)?.let { details ->
            if (onDetails == null) details.visibility = View.GONE
            else details.setOnClickListener { onDetails() }
        }
        dialog.findViewById<TextView>(R.id.servers)?.setOnClickListener {
            progressBar.visibility = View.INVISIBLE
            MaterialAlertDialogBuilder(activity, R.style.AlertDialogTheme)
                .setItems(serverNames.toTypedArray()) { _, which ->
                    val intent = Intent(fragment.context, VideoActivity::class.java)
                        .putExtra("embedUrl", serverUrls[which])
                        .putExtra("serverName", serverNames[which])
                        .putExtra("episodeId", ep.id)
                        .putExtra("episodeTitle", episodeTitle)
                        .putExtra("animeTitle", animeTitle)
                    fragment.startActivity(intent)
                }
                .create().show()
        }
        dialog.findViewById<TextView>(R.id.download)?.setOnClickListener {
            // Native download: only YourUpload exposes a direct mp4 (needs its Referer header).
            val embed = ep.videos.orEmpty().firstOrNull {
                it.id.equals(YourUpload.SERVER_NAME, true) || YourUpload.isYourUpload(it.url)
            }?.url
            if (embed == null) {
                Toast.makeText(activity, R.string.download_unavailable, Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            dialog.dismiss()
            val appContext = activity.applicationContext
            progressBar.visibility = View.VISIBLE
            activity.lifecycleScope.launch {
                val file = YourUpload.resolve(embed)
                progressBar.visibility = View.GONE
                if (file == null) {
                    Toast.makeText(appContext, R.string.download_failed, Toast.LENGTH_SHORT).show()
                    return@launch
                }
                EpisodeDownloads.enqueue(
                    appContext, file, YourUpload.playbackHeaders,
                    episodeId = ep.id,
                    animeId = ep.anime_id,
                    animeType = animeType,
                    animeTitle = fullAnimeTitle ?: animeTitle.orEmpty(),
                    episodeNumber = ep.number,
                )
            }
        }
        dialog.findViewById<TextView>(R.id.links)?.setOnClickListener {
            if (canDownload) {
                progressBar.visibility = View.INVISIBLE
                MaterialAlertDialogBuilder(activity, R.style.AlertDialogTheme)
                    .setItems(downloadTitles.toTypedArray()) { _, which ->
                        fragment.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrls[which])))
                    }
                    .create().show()
            }
        }
        dialog.show()
    }
}
