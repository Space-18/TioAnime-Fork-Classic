package com.axiel7.tioanime3.activity.ui.home

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import androidx.viewpager.widget.ViewPager
import com.axiel7.tioanime3.MyApplication
import com.axiel7.tioanime3.R
import com.axiel7.tioanime3.activity.VideoActivity
import com.axiel7.tioanime3.activity.ui.EpisodeOptions
import com.axiel7.tioanime3.activity.ui.SectionsPagerAdapter
import com.axiel7.tioanime3.adapter.AnimeCategoryAdapter
import com.axiel7.tioanime3.adapter.LatestEpisodesAdapter
import com.axiel7.tioanime3.adapter.OnItemClick
import com.axiel7.tioanime3.adapter.OnItemLongClick
import com.axiel7.tioanime3.api.Constants
import com.axiel7.tioanime3.api.checkUserCanDownload
import com.axiel7.tioanime3.model.LatestAnimesResponse
import com.axiel7.tioanime3.model.LatestEpisode
import com.axiel7.tioanime3.model.LatestEpisodesResponse
import com.axiel7.tioanime3.utils.SharedPrefsHelpers
import com.axiel7.tioanime3.utils.abbreviate
import com.axiel7.tioanime3.utils.openDetails
import com.google.android.material.tabs.TabLayout
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings
import com.skydoves.balloon.ArrowOrientation
import com.skydoves.balloon.Balloon
import com.skydoves.balloon.BalloonAnimation
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

/** Home: tabs "new episodes" + "latest animes". Original: j.b.a.a.b0.d.i */
class HomeFragment : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_home, container, false)
        val viewPager = view.findViewById<ViewPager>(R.id.main_tab_viewPager)
        val adapter = SectionsPagerAdapter(childFragmentManager)
        adapter.addFragment(LatestEpisodesFragment(), getString(R.string.new_episodes))
        adapter.addFragment(LatestAnimesFragment(), getString(R.string.latest_animes))
        viewPager.adapter = adapter
        view.findViewById<TabLayout>(R.id.main_tab_layout).setupWithViewPager(viewPager)
        return view
    }
}

/** Original: j.b.a.a.b0.d.k (+ callback j.b.a.a.b0.d.j) */
class LatestAnimesFragment : Fragment() {
    private lateinit var recyclerView: RecyclerView

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_latest_animes, container, false)
        recyclerView = view.findViewById(R.id.recyclerview_latest_animes)
        recyclerView.setHasFixedSize(true)
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        MyApplication.api.getLatestAnimes("recent", Constants.AUTH)
            .enqueue(object : Callback<LatestAnimesResponse> {
                override fun onResponse(call: Call<LatestAnimesResponse>, response: Response<LatestAnimesResponse>) {
                    if (!response.isSuccessful || !isAdded) return
                    val list = response.body()?.data.orEmpty().toMutableList()
                    val adapter = AnimeCategoryAdapter(list, R.layout.list_item_anime_grid)
                    adapter.onItemClick = OnItemClick { _, pos ->
                        requireActivity().openDetails(list[pos].id, adapter.type(pos), adapter.title(pos))
                    }
                    adapter.endListReachedListener = com.axiel7.tioanime3.utils.EndListReachedListener {
                        Log.d("nomames", "limite de pag")
                    }
                    recyclerView.adapter = adapter
                    Log.d("nomames:", "Number of animes received: ${list.size}")
                }

                override fun onFailure(call: Call<LatestAnimesResponse>, t: Throwable) {
                    Log.e("nomames:", t.toString())
                    if (isAdded) Toast.makeText(context, R.string.server_error, Toast.LENGTH_SHORT).show()
                }
            })
    }
}

/** Original: j.b.a.a.b0.d.o (+ callbacks l, m, n) */
class LatestEpisodesFragment : Fragment() {
    private lateinit var recyclerView: RecyclerView
    private lateinit var loadingBar: ProgressBar
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var remoteConfig: FirebaseRemoteConfig
    private lateinit var sharedPref: SharedPrefsHelpers
    private lateinit var balloon: Balloon
    private var episodes: List<LatestEpisode> = emptyList()
    private val watchedEpisodes = mutableListOf<Int>()
    private var firstLaunch = true
    private var canDownload = false
    private var episodeTitle: String? = null
    private var animeTitle: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        sharedPref = SharedPrefsHelpers.get(requireContext())
        balloon = Balloon.Builder(requireContext())
            .setArrowSize(10)
            .setArrowOrientation(ArrowOrientation.TOP)
            .setArrowPosition(0.5f)
            .setIsVisibleArrow(true)
            .setWidthRatio(0.7f)
            .setHeight(60)
            .setTextSize(15f)
            .setCornerRadius(5f)
            .setAlpha(1.0f)
            .setText("Mantén pulsado para más opciones")
            .setTextColor(android.graphics.Color.BLACK)
            .setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.colorAccent))
            .setBalloonAnimation(BalloonAnimation.FADE)
            .setLifecycleOwner(this)
            .build()
        sharedPref.getIntList("watchedEpisodesIds")?.let { watchedEpisodes.addAll(it) }
        firstLaunch = sharedPref.getBoolean("firstLaunch", true)
        checkUserCanDownload(sharedPref.getInt("userId", 0)) { canDownload = it }

        remoteConfig = FirebaseRemoteConfig.getInstance()
        remoteConfig.setConfigSettingsAsync(remoteConfigSettings { minimumFetchIntervalInSeconds = 21600 })
        remoteConfig.setDefaultsAsync(R.xml.remote_config_defaults)
        remoteConfig.fetchAndActivate().addOnCompleteListener(requireActivity()) { task ->
            if (!task.isSuccessful) Log.d("nomames", "config fetch failed")
            else Log.d("nomames:", "Config params updated: ${task.result}")
        }
        super.onCreate(savedInstanceState)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_latest_episodes, container, false)
        loadingBar = view.findViewById(R.id.loading_bar)
        recyclerView = view.findViewById(R.id.recyclerview_latest_episodes)
        swipeRefresh = view.findViewById(R.id.swipe_refresh_latest_episodes)
        swipeRefresh.setColorSchemeResources(R.color.colorAccent)
        // SwipeRefreshLayout only triggers when the list is already at the top.
        swipeRefresh.setOnRefreshListener { loadEpisodes(refresh = true) }
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        loadEpisodes(refresh = false)
    }

    private fun loadEpisodes(refresh: Boolean) {
        if (refresh) {
            // Pick up marks changed elsewhere (other screens / synced devices).
            sharedPref.getIntList("watchedEpisodesIds")?.let { watchedEpisodes.clear(); watchedEpisodes.addAll(it) }
        }
        MyApplication.api.getLatestEpisodes(Constants.AUTH)
            .enqueue(object : Callback<LatestEpisodesResponse> {
                override fun onResponse(call: Call<LatestEpisodesResponse>, response: Response<LatestEpisodesResponse>) {
                    if (!isAdded) return
                    swipeRefresh.isRefreshing = false
                    if (!response.isSuccessful) return
                    episodes = response.body()?.data.orEmpty()
                    val adapter = LatestEpisodesAdapter(episodes, R.layout.list_item_anime, requireActivity())
                    adapter.onItemClick = OnItemClick { _, pos -> onEpisodeClick(pos) }
                    adapter.onItemLongClick = OnItemLongClick { _, pos ->
                        setTitles(pos)
                        showOptions(pos)
                        true
                    }
                    recyclerView.adapter = adapter
                    if (!refresh) recyclerView.post { showFirstLaunchTip() }
                    Log.d("nomames:", "Number of animes received: ${episodes.size}")
                }

                override fun onFailure(call: Call<LatestEpisodesResponse>, t: Throwable) {
                    Log.e("nomames:", t.toString())
                    if (!isAdded) return
                    swipeRefresh.isRefreshing = false
                    Toast.makeText(context, R.string.server_error, Toast.LENGTH_SHORT).show()
                }
            })
    }

    private fun setTitles(pos: Int) {
        val ep = episodes[pos]
        animeTitle = ep.title.abbreviate(25)
        episodeTitle = "$animeTitle Episodio ${ep.number}"
    }

    private fun onEpisodeClick(pos: Int) {
        val ep = episodes[pos]
        setTitles(pos)
        if (remoteConfig.getBoolean("open_servers")) {
            showOptions(pos)
            return
        }
        sharedPref.getIntList("watchedEpisodesIds")?.let { watchedEpisodes.clear(); watchedEpisodes.addAll(it) }
        if (ep.episode_id !in watchedEpisodes) watchedEpisodes.add(ep.episode_id)
        sharedPref.saveList("watchedEpisodesIds", watchedEpisodes)
        val intent = Intent(requireActivity(), VideoActivity::class.java)
            .putExtra("episodeId", ep.episode_id)
            .putExtra("episodeTitle", episodeTitle)
            .putExtra("animeTitle", animeTitle)
        startActivity(intent)
    }

    private fun showOptions(pos: Int) {
        val ep = episodes[pos]
        EpisodeOptions.show(this, ep.episode_id, loadingBar, episodeTitle, animeTitle, canDownload, ep.type, ep.title) {
            requireActivity().openDetails(ep.anime_id, ep.type, ep.title)
        }
    }

    private fun showFirstLaunchTip() {
        if (!firstLaunch || !isAdded) return
        sharedPref.saveBoolean("firstLaunch", false)
        recyclerView.findViewHolderForAdapterPosition(0)?.itemView?.let { balloon.showAlignBottom(it) }
    }
}
