package com.axiel7.tioanime3.activity.ui.details

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager.widget.ViewPager
import coil.load
import com.axiel7.tioanime3.MyApplication
import com.axiel7.tioanime3.R
import com.axiel7.tioanime3.activity.VideoActivity
import com.axiel7.tioanime3.activity.ui.EpisodeOptions
import com.axiel7.tioanime3.activity.ui.SectionsPagerAdapter
import com.axiel7.tioanime3.adapter.EpisodesAdapter
import com.axiel7.tioanime3.adapter.OnItemClick
import com.axiel7.tioanime3.adapter.OnItemLongClick
import com.axiel7.tioanime3.adapter.RelatedAdapter
import com.axiel7.tioanime3.api.Constants
import com.axiel7.tioanime3.api.RetrofitFactory
import com.axiel7.tioanime3.api.TioAnimeApiService
import com.axiel7.tioanime3.api.checkUserCanDownload
import com.axiel7.tioanime3.model.Anime
import com.axiel7.tioanime3.model.AnimeResponse
import com.axiel7.tioanime3.model.Episode
import com.axiel7.tioanime3.model.JikanV4Response
import okhttp3.ResponseBody
import com.axiel7.tioanime3.utils.AnimeLinks
import com.axiel7.tioanime3.activity.GalleryActivity
import com.axiel7.tioanime3.utils.SharedPrefsHelpers
import com.axiel7.tioanime3.utils.abbreviate
import com.axiel7.tioanime3.utils.openDetails
import com.axiel7.tioanime3.utils.stripHtml
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.tabs.TabLayout
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings
import me.zhanghai.android.fastscroll.FastScrollerBuilder
import okhttp3.MultipartBody
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

/** Hosts Info + Episodes tabs. Original: j.b.a.a.b0.a.n */
class DetailsFragment : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_details, container, false)
        val args = Bundle().apply {
            putInt("animeId", arguments?.getInt("animeId") ?: 0)
            putInt("animeTypeInt", arguments?.getInt("animeTypeInt", 0) ?: 0)
            putString("animeTitle", arguments?.getString("animeTitle") ?: "")
            putString("animePosterUrl", arguments?.getString("animePosterUrl"))
        }
        val viewPager = view.findViewById<ViewPager>(R.id.details_tab_viewPager)
        val adapter = SectionsPagerAdapter(childFragmentManager)
        adapter.addFragment(InfoFragment().apply { arguments = args }, getString(R.string.info))
        adapter.addFragment(EpisodesFragment().apply { arguments = args }, getString(R.string.episodes))
        viewPager.adapter = adapter
        view.findViewById<TabLayout>(R.id.details_tab_layout).setupWithViewPager(viewPager)
        return view
    }
}

/** Anime info, genres, related and list buttons. Original: j.b.a.a.b0.a.t (+ callbacks s, u) */
class InfoFragment : Fragment() {

    private var anime: Anime? = null
    private var animeId = 1
    private var userId = 0
    private var malId = 0
    private var isFavorite: Boolean? = false
    private var isPending: Boolean? = false
    private var isFinished: Boolean? = false
    private var animeTitle = ""
    private var animeTypeArg = 0
    private var posterUrl = ""
    private var email = ""
    private var password = ""
    private lateinit var baseUrl: String

    private lateinit var genresChipGroup: ChipGroup
    private lateinit var synopsisText: TextView
    private lateinit var yearText: TextView
    private lateinit var scoreText: TextView
    private lateinit var typeText: TextView
    private lateinit var seasonText: TextView
    private lateinit var emissionText: TextView
    private lateinit var favoriteText: TextView
    private lateinit var pendingText: TextView
    private lateinit var finishedText: TextView
    private lateinit var relatedRecycler: RecyclerView

    override fun onCreate(savedInstanceState: Bundle?) {
        animeId = arguments?.getInt("animeId", 1) ?: 1
        baseUrl = Constants.detailsBaseUrl(arguments?.getInt("animeTypeInt", 0) ?: 0)
        animeTitle = arguments?.getString("animeTitle") ?: ""
        animeTypeArg = arguments?.getInt("animeTypeInt", 0) ?: 0
        posterUrl = arguments?.getString("animePosterUrl") ?: ""
        val prefs = SharedPrefsHelpers.get(requireContext())
        email = prefs.getString("userEmail", "").toString()
        password = prefs.getString("userPassword", "").toString()
        userId = prefs.getInt("userId", 0)
        super.onCreate(savedInstanceState)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_info, container, false)
        view.findViewById<TextView>(R.id.main_title).text = animeTitle
        yearText = view.findViewById(R.id.text_year)
        genresChipGroup = view.findViewById(R.id.chip_group_genres)
        scoreText = view.findViewById(R.id.score_text)
        typeText = view.findViewById(R.id.type_text)
        seasonText = view.findViewById(R.id.season_text)
        emissionText = view.findViewById(R.id.emission_text)
        synopsisText = view.findViewById(R.id.synopsis)
        synopsisText.setOnClickListener {
            synopsisText.maxLines = if (synopsisText.maxLines == 6) Int.MAX_VALUE else 6
        }
        relatedRecycler = view.findViewById(R.id.recycler_related)
        view.findViewById<ImageView>(R.id.imageViewCollapsing).apply {
            load(posterUrl) {
                crossfade(300)
                error(R.drawable.ic_tioanime_white)
            }
            // Tap the poster to view it fullscreen.
            isClickable = true
            setOnClickListener {
                // Gallery: TioAnime poster first, then MyAnimeList poster + pictures (Tenrai).
                GalleryActivity.open(requireContext(), posterUrl.ifEmpty { Constants.posterUrl(animeId) }, anime?.mal_id ?: 0)
            }
        }

        val sheet = BottomSheetDialog(requireActivity())
        sheet.setContentView(R.layout.list_bottom_sheet)
        view.findViewById<FloatingActionButton>(R.id.fab).setOnClickListener {
            sheet.behavior.state = BottomSheetBehavior.STATE_COLLAPSED
            sheet.behavior.peekHeight = 1000
            sheet.show()
        }
        finishedText = sheet.findViewById(R.id.finished)!!
        pendingText = sheet.findViewById(R.id.pending)!!
        favoriteText = sheet.findViewById(R.id.favorite)!!

        favoriteText.setOnClickListener {
            isFavorite = toggle(isFavorite == true, "favorites", favoriteText, R.string.add_favorite, R.string.delete_favorite)
            sheet.hide()
        }
        pendingText.setOnClickListener {
            isPending = toggle(isPending == true, "pendings", pendingText, R.string.add_pending, R.string.delete_pending)
            sheet.hide()
        }
        sheet.findViewById<TextView>(R.id.share_anime)?.setOnClickListener {
            AnimeLinks.share(requireContext(), animeId, anime?.type ?: animeTypeArg, animeTitle, anime?.slug)
            sheet.hide()
        }
        finishedText.setOnClickListener {
            isFinished = toggle(isFinished == true, "finishes", finishedText, R.string.add_finished, R.string.delete_finished)
            sheet.hide()
        }
        return view
    }

    /** Add/remove from a user list; returns the new state. */
    private fun toggle(current: Boolean, list: String, text: TextView, addRes: Int, deleteRes: Int): Boolean {
        return if (current) {
            postToList(0, list)
            text.setTextColor(Color.WHITE)
            text.setText(addRes)
            false
        } else {
            postToList(1, list)
            text.setTextColor(Color.parseColor("#cf6679"))
            text.setText(deleteRes)
            true
        }
    }

    /** Without a session lists are kept only on this device (never sent to the API). */
    private val isLogged get() = userId != 0 && email.isNotEmpty()

    private fun localListKey(list: String) = "localList_$list"

    private fun postToList(status: Int, list: String) {
        if (!isLogged) {
            val prefs = SharedPrefsHelpers.get(requireContext())
            val ids = prefs.getIntList(localListKey(list)) ?: mutableListOf()
            if (status == 1) { if (animeId !in ids) ids.add(animeId) } else ids.remove(animeId)
            prefs.saveList(localListKey(list), ids)
            Toast.makeText(context, "${getString(if (status == 1) R.string.saved else R.string.deleted)} (solo en este dispositivo)", Toast.LENGTH_SHORT).show()
            return
        }
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("email", email)
            .addFormDataPart("password", password)
            .addFormDataPart("anime_id", animeId.toString())
            .addFormDataPart("status", status.toString())
            .addFormDataPart("auth", Constants.AUTH)
            .build()
        MyApplication.api.postMyList("${Constants.API_URL}user/$list", body)
            .enqueue(object : Callback<ResponseBody> {
                override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                    // The server sometimes answers 200 with a non-JSON body (it still saves),
                    // so success is decided by the HTTP code instead of parsing the JSON.
                    response.body()?.close()
                    if (!isAdded) return
                    val msg = if (response.isSuccessful) {
                        when (status) {
                            0 -> getString(R.string.deleted)
                            1 -> getString(R.string.saved)
                            else -> ""
                        }
                    } else "${response.code()} ${getString(R.string.error_anime_saving)}"
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }

                override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                    Log.e("auth", t.toString())
                    if (isAdded) Toast.makeText(context, R.string.server_error, Toast.LENGTH_SHORT).show()
                }
            })
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        MyApplication.api.getAnimeDetails("$baseUrl$animeId", userId, Constants.AUTH)
            .enqueue(object : Callback<AnimeResponse> {
                override fun onResponse(call: Call<AnimeResponse>, response: Response<AnimeResponse>) {
                    if (!response.isSuccessful || !isAdded) return
                    val data = response.body()?.data ?: return
                    anime = data
                    bindAnime(data)
                }

                override fun onFailure(call: Call<AnimeResponse>, t: Throwable) {
                    Log.e("nomames:", t.toString())
                    if (isAdded) Toast.makeText(context, R.string.server_error, Toast.LENGTH_SHORT).show()
                }
            })
    }

    private fun bindAnime(data: Anime) {
        if (isLogged) {
            isFavorite = data.users?.favorite
            isFinished = data.users?.finished
            isPending = data.users?.pending
        } else {
            val prefs = SharedPrefsHelpers.get(requireContext())
            fun inLocal(list: String) = prefs.getIntList(localListKey(list))?.contains(animeId) == true
            isFavorite = inLocal("favorites")
            isFinished = inLocal("finishes")
            isPending = inLocal("pendings")
        }
        val red = Color.parseColor("#cf6679")
        if (isFavorite == true) { favoriteText.setTextColor(red); favoriteText.setText(R.string.delete_favorite) }
        if (isPending == true) { pendingText.setTextColor(red); pendingText.setText(R.string.delete_pending) }
        if (isFinished == true) { finishedText.setTextColor(red); finishedText.setText(R.string.delete_finished) }

        val relateds = data.relateds.orEmpty()
        val relatedAdapter = RelatedAdapter(relateds, R.layout.list_item_anime_related)
        relatedAdapter.onItemClick = OnItemClick { _, pos ->
            val r = relateds[pos]
            requireActivity().openDetails(r.id, r.type, r.title)
        }
        relatedRecycler.adapter = relatedAdapter

        data.genres.orEmpty().forEach { genre ->
            val chip = Chip(genresChipGroup.context, null)
            chip.text = genre.title.stripHtml()
            genresChipGroup.addView(chip)
        }
        typeText.setText(
            when (data.type) {
                1 -> R.string.movie
                2 -> R.string.ova
                3 -> R.string.special
                else -> R.string.tv
            }
        )
        yearText.text = data.start_date
        when (data.season) {
            1 -> seasonText.setText(R.string.spring)
            2 -> seasonText.setText(R.string.summer)
            3 -> seasonText.setText(R.string.autumn)
            4 -> seasonText.setText(R.string.winter)
        }
        emissionText.setText(if (data.status == 1) R.string.status_airing else R.string.status_finished)
        synopsisText.text = data.synopsis.stripHtml()

        malId = data.mal_id ?: 0
        scoreText.text = "—" // until the score arrives (or if it isn't available)
        if (malId <= 0) return
        if (jikanApi == null) {
            jikanApi = RetrofitFactory.build(JIKAN_URL, RetrofitFactory.cachedClient(requireContext()))
                .create(TioAnimeApiService::class.java)
        }
        jikanApi?.getJikanAnime("$JIKAN_URL$malId")?.enqueue(object : Callback<JikanV4Response> {
            override fun onResponse(call: Call<JikanV4Response>, response: Response<JikanV4Response>) {
                if (!response.isSuccessful || !isAdded) return
                response.body()?.data?.score?.let { scoreText.text = String.format(java.util.Locale.US, "%.2f", it) }
            }

            override fun onFailure(call: Call<JikanV4Response>, t: Throwable) {
                Log.e("nomames:", t.toString())
            }
        })
    }

    companion object {
        // Score from MyAnimeList via Tenrai (Jikan v4-compatible mirror; api.jikan.moe times out).
        private const val JIKAN_URL = "https://api.tenrai.org/v1/anime/"
        private var jikanApi: TioAnimeApiService? = null
    }
}

/** Episode list with watched marks and fast scroller. Original: j.b.a.a.b0.a.r (+ callbacks o, p, q) */
class EpisodesFragment : Fragment() {

    private var episodes: MutableList<Episode> = mutableListOf()
    private var recyclerView: RecyclerView? = null
    private lateinit var loadingBar: ProgressBar
    private var adapter: EpisodesAdapter? = null
    private var animeId = 1
    private var userId = 0
    private var canDownload = false
    private var episodeTitle: String? = null
    private var animeTitle: String? = null
    private lateinit var baseUrl: String
    private lateinit var sharedPref: SharedPrefsHelpers
    private val watchedEpisodes = mutableListOf<Int>()
    private lateinit var remoteConfig: FirebaseRemoteConfig

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        animeId = arguments?.getInt("animeId", 1) ?: 1
        baseUrl = Constants.detailsBaseUrl(arguments?.getInt("animeTypeInt", 0) ?: 0)
        animeTitle = arguments?.getString("animeTitle") ?: ""
        sharedPref = SharedPrefsHelpers.get(requireContext())
        userId = sharedPref.getInt("userId", 0)
        sharedPref.getIntList("watchedEpisodesIds")?.let { watchedEpisodes.addAll(it) }
        checkUserCanDownload(userId) { canDownload = it }

        remoteConfig = FirebaseRemoteConfig.getInstance()
        remoteConfig.setConfigSettingsAsync(remoteConfigSettings { minimumFetchIntervalInSeconds = 21600 })
        remoteConfig.setDefaultsAsync(R.xml.remote_config_defaults)
        remoteConfig.fetchAndActivate().addOnCompleteListener(requireActivity()) { task ->
            if (!task.isSuccessful) Log.d("nomames", "config fetch failed")
            else Log.d("nomames:", "Config params updated: ${task.result}")
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_episodes, container, false)
        val fab = view.findViewById<FloatingActionButton>(R.id.swap_fab)
        fab.setOnClickListener {
            episodes.reverse()
            adapter?.notifyDataSetChanged()
        }
        loadingBar = view.findViewById(R.id.loading_bar)
        val recycler = view.findViewById<RecyclerView>(R.id.recycler_episodes)
        recyclerView = recycler
        recycler.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dy > 0) fab.hide() else if (dy < 0) fab.show()
            }
        })
        FastScrollerBuilder(recycler).useMd2Style().build()
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        MyApplication.api.getAnimeDetails("$baseUrl$animeId", userId, Constants.AUTH)
            .enqueue(object : Callback<AnimeResponse> {
                override fun onResponse(call: Call<AnimeResponse>, response: Response<AnimeResponse>) {
                    if (!response.isSuccessful || !isAdded) return
                    episodes = response.body()?.data?.episodes.orEmpty().toMutableList()
                    val newAdapter = EpisodesAdapter(episodes, watchedEpisodes, R.layout.list_item_episode, requireActivity())
                    newAdapter.onItemClick = OnItemClick { itemView, pos ->
                        val id = episodes[pos].id
                        setTitles(pos)
                        if (remoteConfig.getBoolean("open_servers")) {
                            showOptions(id)
                            return@OnItemClick
                        }
                        markWatched(false, id, itemView, itemView.findViewById(R.id.eye))
                        startActivity(
                            Intent(requireActivity(), VideoActivity::class.java)
                                .putExtra("episodeId", id)
                                .putExtra("episodeTitle", episodeTitle)
                                .putExtra("animeTitle", animeTitle)
                        )
                    }
                    newAdapter.onItemLongClick = OnItemLongClick { _, pos ->
                        setTitles(pos)
                        showOptions(episodes[pos].id)
                        true
                    }
                    newAdapter.onEyeClick = OnItemClick { _, pos ->
                        val row = recyclerView?.layoutManager?.findViewByPosition(pos)
                        val watched = row?.alpha == 1.0f
                        markWatched(!watched, episodes[pos].id, row, row?.findViewById(R.id.eye))
                    }
                    adapter = newAdapter
                    recyclerView?.adapter = newAdapter
                }

                override fun onFailure(call: Call<AnimeResponse>, t: Throwable) {
                    Log.e("nomames:", t.toString())
                    if (isAdded) Toast.makeText(context, R.string.server_error, Toast.LENGTH_SHORT).show()
                }
            })
    }

    private fun setTitles(pos: Int) {
        animeTitle = animeTitle.abbreviate(25)
        episodeTitle = animeTitle + (adapter?.episodeSuffix(pos) ?: "")
    }

    private fun showOptions(episodeId: Int) {
        EpisodeOptions.show(
            this, episodeId, loadingBar, episodeTitle, animeTitle, canDownload,
            animeType = arguments?.getInt("animeTypeInt", 0) ?: 0,
            fullAnimeTitle = arguments?.getString("animeTitle") ?: animeTitle,
            onDetails = null,
        )
    }

    /** unwatch=true removes the mark (alpha 1), false marks as watched (alpha 0.5). */
    private fun markWatched(unwatch: Boolean, episodeId: Int, row: View?, eye: ImageView?) {
        // Refresh from storage first: marks may have been synced from another device meanwhile.
        sharedPref.getIntList("watchedEpisodesIds")?.let { watchedEpisodes.clear(); watchedEpisodes.addAll(it) }
        if (unwatch) {
            row?.alpha = 1.0f
            eye?.setImageResource(R.drawable.ic_outline_remove_red_eye_24)
            watchedEpisodes.remove(episodeId)
        } else {
            row?.alpha = 0.5f
            eye?.setImageResource(R.drawable.ic_baseline_remove_red_eye_24)
            if (!watchedEpisodes.contains(episodeId)) watchedEpisodes.add(episodeId)
        }
        sharedPref.saveList("watchedEpisodesIds", watchedEpisodes)
    }
}
