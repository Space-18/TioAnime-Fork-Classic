package com.axiel7.tioanime3.adapter

import android.annotation.SuppressLint
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.axiel7.tioanime3.R
import com.axiel7.tioanime3.api.Constants
import com.axiel7.tioanime3.model.Category
import com.axiel7.tioanime3.model.Episode
import com.axiel7.tioanime3.model.LatestEpisode
import com.axiel7.tioanime3.model.MyList
import com.axiel7.tioanime3.model.Related
import com.axiel7.tioanime3.utils.AnimeLinks
import com.axiel7.tioanime3.utils.EndListReachedListener
import com.axiel7.tioanime3.utils.formatEpisode
import com.axiel7.tioanime3.utils.weekdayOf
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date

fun interface OnItemClick {
    fun onClick(view: View, position: Int)
}

fun interface OnItemLongClick {
    fun onLongClick(view: View, position: Int): Boolean
}

private fun ImageView.loadPoster(url: Any?) {
    clipToOutline = true
    load(url) {
        crossfade(300)
        error(R.drawable.ic_tioanime_white)
    }
}

private fun ViewGroup.inflate(layout: Int): View =
    LayoutInflater.from(context).inflate(layout, this, false)

/** Grid of Category (latest animes, directory, search). Original: j.b.a.b.e / j.b.a.b.j */
class AnimeCategoryAdapter(
    val items: MutableList<Category>,
    private val layout: Int,
) : RecyclerView.Adapter<AnimeCategoryAdapter.Holder>() {

    var onItemClick: OnItemClick? = null
    var endListReachedListener: EndListReachedListener? = null

    inner class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val image: ImageView = view.findViewById(R.id.movie_image)
        val title: TextView = view.findViewById(R.id.title)
        val date: TextView? = view.findViewById(R.id.date)

        init {
            view.setOnClickListener { onItemClick?.onClick(it, bindingAdapterPosition) }
            // Long press: share the anime link
            view.setOnLongClickListener { v ->
                val pos = bindingAdapterPosition
                if (pos == RecyclerView.NO_POSITION) return@setOnLongClickListener false
                val item = items[pos]
                AnimeLinks.share(v.context, item.id, item.source?.type ?: item.type, item.source?.main_title, item.slug ?: item.source?.slug)
                true
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(parent.inflate(layout))
    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        holder.date?.let { if (it.visibility == View.VISIBLE) it.text = weekdayOf(item.source?.start_date) }
        holder.image.loadPoster(Constants.posterUrl(item.id))
        holder.title.text = item.source?.main_title
        if (position == items.size - 1) endListReachedListener?.onBottomReached(position)
    }

    fun posterUrl(position: Int) = Constants.posterUrl(items[position].id)
    fun title(position: Int) = items[position].source?.main_title
    fun type(position: Int) = if (position < 0) 0 else items[position].source?.type ?: 0
}

/** Weekly schedule rows. Original: j.b.a.b.b */
class AnimeEmissionAdapter(
    val items: List<Category>,
    private val layout: Int,
) : RecyclerView.Adapter<AnimeEmissionAdapter.Holder>() {

    var onItemClick: OnItemClick? = null

    inner class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val image: ImageView = view.findViewById(R.id.movie_image)
        val title: TextView = view.findViewById(R.id.title)

        init {
            view.setOnClickListener { onItemClick?.onClick(it, bindingAdapterPosition) }
            // Long press: share the anime link
            view.setOnLongClickListener { v ->
                val pos = bindingAdapterPosition
                if (pos == RecyclerView.NO_POSITION) return@setOnLongClickListener false
                val item = items[pos]
                AnimeLinks.share(v.context, item.id, item.source?.type ?: item.type, item.source?.main_title, item.slug ?: item.source?.slug)
                true
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(parent.inflate(layout))
    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        holder.image.loadPoster(Constants.posterUrl(item.id))
        holder.title.text = item.source?.main_title
    }
}

/** Episode list in details with "watched" eye toggle. Original: j.b.a.b.c */
class EpisodesAdapter(
    val items: MutableList<Episode>,
    private val watchedIds: List<Int>,
    private val layout: Int,
    private val context: Context,
) : RecyclerView.Adapter<EpisodesAdapter.Holder>() {

    var onItemClick: OnItemClick? = null
    var onEyeClick: OnItemClick? = null
    var onItemLongClick: OnItemLongClick? = null
    private val dateFormat: DateFormat = SimpleDateFormat.getDateInstance()

    inner class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val layout: LinearLayout = view.findViewById(R.id.anime_layout)
        val image: ImageView = view.findViewById(R.id.movie_image)
        val eye: ImageView = view.findViewById(R.id.eye)
        val number: TextView = view.findViewById(R.id.episode_number)
        val date: TextView = view.findViewById(R.id.date)

        init {
            view.setOnClickListener { onItemClick?.onClick(it, bindingAdapterPosition) }
            view.isLongClickable = true
            view.setOnLongClickListener { onItemLongClick?.onLongClick(it, bindingAdapterPosition) ?: false }
            eye.setOnClickListener { onEyeClick?.onClick(it, bindingAdapterPosition) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(parent.inflate(layout))
    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val ep = items[position]
        holder.image.loadPoster(Constants.thumbUrl(ep.anime_id))
        holder.date.text = dateFormat.format(Date(ep.created_at.toLong() * 1000))
        holder.number.text = "${context.getString(R.string.episode)} ${ep.number.formatEpisode()}"
        if (watchedIds.contains(ep.id)) {
            holder.layout.alpha = 0.5f
            holder.eye.setImageResource(R.drawable.ic_baseline_remove_red_eye_24)
        } else {
            holder.layout.alpha = 1.0f
            holder.eye.setImageResource(R.drawable.ic_outline_remove_red_eye_24)
        }
    }

    fun episodeSuffix(position: Int) =
        " ${context.getString(R.string.episode)} ${items[position].number.formatEpisode()}"
}

/** User lists (favorites / pending / finished). Original: j.b.a.b.d */
class MyListAdapter(
    val items: MutableList<MyList>,
    private val layout: Int,
) : RecyclerView.Adapter<MyListAdapter.Holder>() {

    var onItemClick: OnItemClick? = null
    var endListReachedListener: EndListReachedListener? = null

    inner class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val image: ImageView = view.findViewById(R.id.movie_image)
        val title: TextView = view.findViewById(R.id.title)

        init {
            view.setOnClickListener { onItemClick?.onClick(it, bindingAdapterPosition) }
            // Long press: share the anime link
            view.setOnLongClickListener { v ->
                val pos = bindingAdapterPosition
                if (pos == RecyclerView.NO_POSITION) return@setOnLongClickListener false
                val item = items[pos]
                AnimeLinks.share(v.context, item.id, item.type, item.title, item.slug)
                true
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(parent.inflate(layout))
    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        holder.image.loadPoster(Constants.posterUrl(item.id))
        holder.title.text = item.title
        if (position == items.size - 1) endListReachedListener?.onBottomReached(position)
    }
}

/** Latest episodes on home. Original: j.b.a.b.f */
class LatestEpisodesAdapter(
    val items: List<LatestEpisode>,
    private val layout: Int,
    private val context: Context,
) : RecyclerView.Adapter<LatestEpisodesAdapter.Holder>() {

    var onItemClick: OnItemClick? = null
    var onItemLongClick: OnItemLongClick? = null
    private val dateFormat: DateFormat = SimpleDateFormat.getDateInstance()

    inner class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val image: ImageView = view.findViewById(R.id.movie_image)
        val title: TextView = view.findViewById(R.id.title)
        val number: TextView = view.findViewById(R.id.episode_number)
        val date: TextView = view.findViewById(R.id.date)

        init {
            view.setOnClickListener { onItemClick?.onClick(it, bindingAdapterPosition) }
            view.isLongClickable = true
            view.setOnLongClickListener { onItemLongClick?.onLongClick(it, bindingAdapterPosition) ?: false }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(parent.inflate(layout))
    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val ep = items[position]
        holder.image.loadPoster(Constants.thumbUrl(ep.anime_id))
        holder.title.text = ep.title
        holder.date.text = dateFormat.format(Date(ep.created_at.toLong() * 1000))
        holder.number.text = "${context.getString(R.string.episode)} ${ep.number.formatEpisode()}"
    }
}

/** Related animes in info tab. Original: j.b.a.b.i */
class RelatedAdapter(
    val items: List<Related>,
    private val layout: Int,
) : RecyclerView.Adapter<RelatedAdapter.Holder>() {

    var onItemClick: OnItemClick? = null

    inner class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val image: ImageView = view.findViewById(R.id.movie_image)
        val title: TextView = view.findViewById(R.id.title)

        init {
            view.setOnClickListener { onItemClick?.onClick(it, bindingAdapterPosition) }
            // Long press: share the anime link
            view.setOnLongClickListener { v ->
                val pos = bindingAdapterPosition
                if (pos == RecyclerView.NO_POSITION) return@setOnLongClickListener false
                val item = items[pos]
                AnimeLinks.share(v.context, item.id, item.type, item.title, item.slug)
                true
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(parent.inflate(layout))
    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.image.loadPoster(Constants.posterUrl(items[position].id))
        holder.title.text = items[position].title
    }
}
