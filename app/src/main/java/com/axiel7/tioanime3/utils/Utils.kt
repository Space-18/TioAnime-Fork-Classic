package com.axiel7.tioanime3.utils

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.core.app.ActivityOptionsCompat
import com.axiel7.tioanime3.R
import com.axiel7.tioanime3.activity.ui.details.DetailsActivity
import com.axiel7.tioanime3.api.Constants
import org.jsoup.Jsoup
import java.io.File
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Locale

/** Equivalent of commons-lang3 StringUtils.abbreviate(str, maxWidth) used by the original app. */
fun String?.abbreviate(maxWidth: Int): String? {
    if (this == null || length <= maxWidth) return this
    return substring(0, maxWidth - 3) + "..."
}

fun String?.stripHtml(): String = if (this == null) "" else Jsoup.parse(this).text()

fun Float.formatEpisode(): String = DecimalFormat("#.##").format(this)

/** "2021-4-05" -> "Lunes" (weekday, capitalized) */
fun weekdayOf(startDate: String?): String {
    if (startDate == null) return "Sin fecha"
    return try {
        val date = SimpleDateFormat("yyyy-M-dd", Locale.getDefault()).parse(startDate)!!
        val day = SimpleDateFormat("EEEE", Locale.getDefault()).format(date)
        day.substring(0, 1).uppercase(Locale.ROOT) + day.substring(1)
    } catch (e: Exception) {
        "Sin fecha"
    }
}

fun Activity.openDetails(animeId: Int, type: Int, title: String?) {
    val intent = Intent(this, DetailsActivity::class.java)
        .putExtra("animeTypeInt", type)
        .putExtra("animeId", animeId)
        .putExtra("animeTitle", title)
        .putExtra("animePosterUrl", Constants.posterUrl(animeId))
    startActivity(intent, ActivityOptionsCompat.makeSceneTransitionAnimation(this).toBundle())
}

fun Context.openUrl(url: String) {
    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
}

/** RecyclerView adapters call this when the last item is bound (j.b.a.b.h). */
fun interface EndListReachedListener {
    fun onBottomReached(position: Int)
}
