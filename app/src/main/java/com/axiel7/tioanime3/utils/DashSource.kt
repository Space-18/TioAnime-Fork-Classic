package com.axiel7.tioanime3.utils

import com.axiel7.tioanime3.BuildConfig
import com.axiel7.tioanime3.model.Videos

/** A direct video file for the native player / DownloadManager, with the headers it needs. */
/** [server] is the host it came from (e.g. "YourUpload", "Voe"), shown in the Downloads screen. */
data class DirectVideo(val url: String, val headers: Map<String, String>, val server: String)

/**
 * The "dash" server (native player) and native downloads, fed by the hosts that expose a direct
 * mp4, in order: YourUpload, then Voe as fallback when YourUpload is missing or fails.
 */
object DashSource {

    /** Original server id of the native player. The API no longer sends it. */
    const val DASH = "dash"

    private fun yourUploadEmbed(videos: List<Videos>?) =
        videos.orEmpty().firstOrNull { it.id.equals(YourUpload.SERVER_NAME, true) || YourUpload.isYourUpload(it.url) }

    private fun voeEmbed(videos: List<Videos>?) =
        videos.orEmpty().firstOrNull { it.id.equals(Voe.SERVER_NAME, true) || Voe.isVoe(it.url) }

    /**
     * Server list with a "dash" entry placed first, like the original server order. Its url is the
     * preferred embed (YourUpload, else Voe); the real servers stay as they are.
     */
    fun withDash(videos: List<Videos>?): List<Videos> {
        val list = videos.orEmpty()
        if (list.any { it.id.equals(DASH, true) }) return list
        val embed = yourUploadEmbed(list) ?: voeEmbed(list) ?: return list
        return listOf(Videos(DASH, embed.url)) + list
    }

    /** True when [url] is an embed this class can resolve (not an old dash api url). */
    fun canResolve(url: String?) = YourUpload.isYourUpload(url) || Voe.isVoe(url)

    /** Tries every available host in order; null when none gives a direct file. */
    suspend fun resolve(videos: List<Videos>?): DirectVideo? {
        val skipYourUpload = BuildConfig.DEBUG && BuildConfig.DASH_FORCE_VOE
        yourUploadEmbed(videos)?.takeUnless { skipYourUpload }?.let { embed ->
            YourUpload.resolve(embed.url)?.let { return DirectVideo(it, YourUpload.playbackHeaders, YourUpload.SERVER_NAME) }
        }
        voeEmbed(videos)?.let { embed ->
            Voe.resolve(embed.url)?.let { return DirectVideo(it, emptyMap(), Voe.SERVER_NAME) }
        }
        return null
    }

    /** Same as [resolve] for a single embed url (e.g. the "dash" entry when the episode is unknown). */
    suspend fun resolve(embedUrl: String): DirectVideo? = when {
        YourUpload.isYourUpload(embedUrl) -> resolve(listOf(Videos(YourUpload.SERVER_NAME, embedUrl)))
        Voe.isVoe(embedUrl) -> resolve(listOf(Videos(Voe.SERVER_NAME, embedUrl)))
        else -> null
    }
}
