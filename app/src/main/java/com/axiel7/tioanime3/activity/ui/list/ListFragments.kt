package com.axiel7.tioanime3.activity.ui.list

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager.widget.ViewPager
import com.axiel7.tioanime3.MyApplication
import com.axiel7.tioanime3.R
import com.axiel7.tioanime3.activity.ui.SectionsPagerAdapter
import com.axiel7.tioanime3.adapter.MyListAdapter
import com.axiel7.tioanime3.adapter.OnItemClick
import com.axiel7.tioanime3.api.Constants
import com.axiel7.tioanime3.model.MyList
import com.axiel7.tioanime3.model.MyListResponse
import com.axiel7.tioanime3.utils.EndListReachedListener
import com.axiel7.tioanime3.utils.SharedPrefsHelpers
import com.axiel7.tioanime3.utils.openDetails
import com.google.android.material.tabs.TabLayout
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

/** User lists tabs. Original: j.b.a.a.b0.e.b */
class ListFragment : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_list, container, false)
        val viewPager = view.findViewById<ViewPager>(R.id.list_tab_viewPager)
        viewPager.offscreenPageLimit = 1
        val adapter = SectionsPagerAdapter(childFragmentManager)
        adapter.addFragment(MyListFragment.newInstance("favorites"), getString(R.string.title_fav))
        adapter.addFragment(MyListFragment.newInstance("finishes"), getString(R.string.finisheds))
        adapter.addFragment(MyListFragment.newInstance("pendings"), getString(R.string.pendings))
        viewPager.adapter = adapter
        view.findViewById<TabLayout>(R.id.list_tab_layout).setupWithViewPager(viewPager)
        return view
    }
}

/** One user list (favorites / finishes / pendings). Original: j.b.a.a.b0.e.a */
class MyListFragment : Fragment() {

    private lateinit var sharedPref: SharedPrefsHelpers
    private lateinit var recyclerView: RecyclerView
    private var adapter: MyListAdapter? = null
    private var animes: MutableList<MyList> = mutableListOf()
    private var listType = ""
    private var userId = 0
    private var page = 1
    private var totalPages = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        sharedPref = SharedPrefsHelpers.get(requireContext())
        userId = sharedPref.getInt("userId", 0)
        listType = arguments?.getString("listType").toString()
        super.onCreate(savedInstanceState)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_favorites, container, false)
        recyclerView = view.findViewById(R.id.recyclerview_favorites)
        page = 1
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        MyApplication.api.getMyList("${Constants.API_URL}user/$listType", userId, page, Constants.AUTH)
            .enqueue(object : Callback<MyListResponse> {
                override fun onResponse(call: Call<MyListResponse>, response: Response<MyListResponse>) {
                    if (!response.isSuccessful || !isAdded) return
                    val body = response.body()
                    animes = body?.data.orEmpty().toMutableList()
                    page = body?.pageInfo?.current ?: 1
                    totalPages = body?.pageInfo?.total_pages ?: 0
                    val ids = animes.map { it.id }
                    val layout = when (listType) {
                        "pendings" -> {
                            sharedPref.saveList("pendingsAnimesIds", ids); R.layout.list_item_anime_pending
                        }
                        "finishes" -> {
                            sharedPref.saveList("finishedAnimesIds", ids); R.layout.list_item_anime_finished
                        }
                        else -> {
                            sharedPref.saveList("favAnimesIds", ids); R.layout.list_item_anime_favorite
                        }
                    }
                    val newAdapter = MyListAdapter(animes, layout)
                    newAdapter.onItemClick = OnItemClick { _, pos ->
                        val item = animes[pos]
                        requireActivity().openDetails(item.id, item.type, item.title)
                    }
                    newAdapter.endListReachedListener = EndListReachedListener { loadNextPage() }
                    adapter = newAdapter
                    recyclerView.adapter = newAdapter
                    Log.d("nomames:", "Number of animes received: ${animes.size}")
                }

                override fun onFailure(call: Call<MyListResponse>, t: Throwable) {
                    Log.e("nomames:", t.toString())
                    if (isAdded) Toast.makeText(context, R.string.server_error, Toast.LENGTH_SHORT).show()
                }
            })
    }

    private fun loadNextPage() {
        page++
        if (page > totalPages) return
        MyApplication.api.getMyList("${Constants.API_URL}user/$listType", userId, page, Constants.AUTH)
            .enqueue(object : Callback<MyListResponse> {
                override fun onResponse(call: Call<MyListResponse>, response: Response<MyListResponse>) {
                    if (!response.isSuccessful || !isAdded) return
                    val body = response.body()
                    page = body?.pageInfo?.current ?: 0
                    val start = animes.size
                    animes.addAll(body?.data.orEmpty())
                    adapter?.notifyItemRangeInserted(start, animes.size - start)
                }

                override fun onFailure(call: Call<MyListResponse>, t: Throwable) {
                    Log.e("nomames:", t.toString())
                    if (isAdded) Toast.makeText(context, R.string.server_error, Toast.LENGTH_SHORT).show()
                }
            })
    }

    companion object {
        fun newInstance(type: String) = MyListFragment().apply {
            arguments = Bundle().apply { putString("listType", type) }
        }
    }
}
