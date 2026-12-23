package com.axiel7.tioanime3.activity

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import coil.load
import com.axiel7.tioanime3.R
import com.axiel7.tioanime3.utils.ZoomImageView
import com.google.gson.JsonParser
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.Executors

/**
 * Anime image gallery (iPhone Photos style): swipe between images, thumbnail strip, pinch zoom.
 * Images: TioAnime poster first, then the MyAnimeList poster and pictures from Tenrai.
 * Tap toggles the controls; the X (top-right) or Back closes it.
 */
class GalleryActivity : AppCompatActivity() {

    private val images = mutableListOf<String>()
    private lateinit var pager: ViewPager2
    private lateinit var thumbs: RecyclerView
    private lateinit var counter: TextView
    private lateinit var closeButton: ImageButton
    private var controlsVisible = true

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.AppTheme)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_gallery)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK

        pager = findViewById(R.id.gallery_pager)
        thumbs = findViewById(R.id.gallery_thumbs)
        counter = findViewById(R.id.gallery_counter)
        closeButton = findViewById(R.id.gallery_close)
        closeButton.setOnClickListener { finish() }

        intent.getStringExtra(EXTRA_POSTER)?.let { images.add(it) }

        pager.adapter = PagerAdapter()
        pager.offscreenPageLimit = 1
        thumbs.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        thumbs.adapter = ThumbAdapter()
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                thumbs.adapter?.notifyDataSetChanged()
                thumbs.smoothScrollToPosition(position)
                updateCounter()
            }
        })
        updateCounter()

        val malId = intent.getIntExtra(EXTRA_MAL_ID, 0)
        if (malId > 0) loadTenraiImages(malId)
    }

    private fun updateCounter() {
        counter.text = if (images.size > 1) "${pager.currentItem + 1} / ${images.size}" else ""
    }

    private fun toggleControls() {
        controlsVisible = !controlsVisible
        val alpha = if (controlsVisible) 1f else 0f
        listOf(thumbs, counter, closeButton).forEach { v ->
            if (controlsVisible) v.visibility = View.VISIBLE
            v.animate().alpha(alpha).setDuration(180).withEndAction {
                if (!controlsVisible) v.visibility = View.INVISIBLE
            }.start()
        }
        val insets = WindowCompat.getInsetsController(window, window.decorView)
        if (controlsVisible) insets.show(WindowInsetsCompat.Type.systemBars())
        else {
            insets.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insets.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    /** MAL poster (anime/{id}) + pictures (anime/{id}/pictures) from Tenrai, large size. */
    private fun loadTenraiImages(malId: Int) {
        io.execute {
            val found = mutableListOf<String>()
            fun large(img: com.google.gson.JsonObject?): String? =
                img?.getAsJsonObject("jpg")?.let { jpg ->
                    listOf("large_image_url", "image_url").firstNotNullOfOrNull { k ->
                        jpg.get(k)?.takeIf { !it.isJsonNull }?.asString?.takeIf { it.isNotBlank() }
                    }
                }
            runCatching {
                val anime = get("$TENRAI/anime/$malId")
                large(anime.getAsJsonObject("data")?.getAsJsonObject("images"))?.let { found.add(it) }
            }
            runCatching {
                get("$TENRAI/anime/$malId/pictures").getAsJsonArray("data")?.forEach { pic ->
                    large(pic.asJsonObject)?.let { found.add(it) }
                }
            }
            main.post {
                if (isFinishing || isDestroyed) return@post
                val new = found.distinct().filter { it !in images }
                if (new.isEmpty()) return@post
                val start = images.size
                images.addAll(new)
                pager.adapter?.notifyItemRangeInserted(start, new.size)
                thumbs.adapter?.notifyItemRangeInserted(start, new.size)
                updateCounter()
            }
        }
    }

    private fun get(url: String) = http.newCall(Request.Builder().url(url).build()).execute().use {
        JsonParser.parseString(it.body?.string().orEmpty()).asJsonObject
    }

    private inner class PagerAdapter : RecyclerView.Adapter<PagerAdapter.Holder>() {
        inner class Holder(val image: ZoomImageView) : RecyclerView.ViewHolder(image)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(
            ZoomImageView(parent.context).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                setBackgroundColor(Color.BLACK)
                onTap = { toggleControls() }
            }
        )

        override fun getItemCount() = images.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            holder.image.load(images[position]) {
                crossfade(150)
                error(R.drawable.ic_tioanime_white)
            }
        }

        override fun onViewRecycled(holder: Holder) = holder.image.resetToFit()
    }

    private inner class ThumbAdapter : RecyclerView.Adapter<ThumbAdapter.Holder>() {
        inner class Holder(val image: ImageView) : RecyclerView.ViewHolder(image)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val d = parent.resources.displayMetrics.density
            return Holder(ImageView(parent.context).apply {
                layoutParams = RecyclerView.LayoutParams((44 * d).toInt(), (64 * d).toInt()).apply {
                    marginStart = (3 * d).toInt(); marginEnd = (3 * d).toInt()
                }
                scaleType = ImageView.ScaleType.CENTER_CROP
                clipToOutline = true
                setBackgroundResource(R.drawable.gallery_thumb_bg)
            })
        }

        override fun getItemCount() = images.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val selected = position == pager.currentItem
            holder.image.load(images[position]) { error(R.drawable.ic_tioanime_white) }
            holder.image.alpha = if (selected) 1f else 0.45f
            holder.image.isSelected = selected
            holder.image.scaleX = if (selected) 1.12f else 1f
            holder.image.scaleY = holder.image.scaleX
            holder.image.setOnClickListener { pager.setCurrentItem(holder.bindingAdapterPosition, true) }
        }
    }

    companion object {
        private const val EXTRA_POSTER = "poster"
        private const val EXTRA_MAL_ID = "malId"
        private const val TENRAI = "https://api.tenrai.org/v1"
        private val io = Executors.newSingleThreadExecutor()
        private val main = Handler(Looper.getMainLooper())
        private val http by lazy { OkHttpClient() }

        fun open(context: Context, posterUrl: String, malId: Int) {
            context.startActivity(
                Intent(context, GalleryActivity::class.java)
                    .putExtra(EXTRA_POSTER, posterUrl)
                    .putExtra(EXTRA_MAL_ID, malId)
            )
        }
    }
}
