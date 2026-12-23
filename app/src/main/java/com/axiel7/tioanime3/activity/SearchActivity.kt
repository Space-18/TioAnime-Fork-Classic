package com.axiel7.tioanime3.activity

import android.os.Bundle
import android.util.Log
import android.view.Menu
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SearchView
import androidx.appcompat.widget.Toolbar
import androidx.recyclerview.widget.RecyclerView
import com.axiel7.tioanime3.MyApplication
import com.axiel7.tioanime3.R
import com.axiel7.tioanime3.adapter.AnimeCategoryAdapter
import com.axiel7.tioanime3.api.Constants
import com.axiel7.tioanime3.model.Category
import com.axiel7.tioanime3.model.LatestAnimesResponse
import com.axiel7.tioanime3.utils.openDetails
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class SearchActivity : AppCompatActivity() {

    private var query: String = ""
    /** null = API default (most recent first), "-recent" = oldest first. */
    private var sort: String? = null
    private lateinit var recyclerView: RecyclerView
    private lateinit var noResultText: TextView
    private var adapter: AnimeCategoryAdapter? = null
    private var currentPage = 1
    private var totalPages = 0
    private var results: MutableList<Category> = mutableListOf()

    private val firstPageCallback = object : Callback<LatestAnimesResponse> {
        override fun onResponse(call: Call<LatestAnimesResponse>, response: Response<LatestAnimesResponse>) {
            Log.d("nomames:", call.request().toString())
            if (!response.isSuccessful) return
            // Ignore late responses for an old/cleared query.
            if (call.request().url.queryParameter("q") != query) return
            val body = response.body() ?: return
            results = body.data.orEmpty().toMutableList()
            currentPage = body.pageInfo?.current ?: 1
            totalPages = body.pageInfo?.total_pages ?: 0
            val newAdapter = AnimeCategoryAdapter(results, R.layout.list_item_anime_grid)
            newAdapter.onItemClick = com.axiel7.tioanime3.adapter.OnItemClick { _, pos ->
                openDetails(results[pos].id, newAdapter.type(pos), newAdapter.title(pos))
            }
            newAdapter.endListReachedListener = com.axiel7.tioanime3.utils.EndListReachedListener {
                currentPage++
                if (currentPage <= totalPages) {
                    MyApplication.api.searchAnime(query, currentPage, Constants.AUTH, sort).enqueue(nextPageCallback)
                }
            }
            adapter = newAdapter
            recyclerView.adapter = newAdapter
            if (newAdapter.itemCount == 0) {
                noResultText.text = getString(R.string.no_results)
                noResultText.visibility = View.VISIBLE
            } else {
                noResultText.visibility = View.INVISIBLE
            }
            Log.d("nomames:", "Number of animes received: ${results.size}")
        }

        override fun onFailure(call: Call<LatestAnimesResponse>, t: Throwable) {
            Log.e("nomames:", t.toString())
            Toast.makeText(applicationContext, R.string.server_error, Toast.LENGTH_SHORT).show()
        }
    }

    private val nextPageCallback = object : Callback<LatestAnimesResponse> {
        override fun onResponse(call: Call<LatestAnimesResponse>, response: Response<LatestAnimesResponse>) {
            if (!response.isSuccessful) return
            val body = response.body() ?: return
            currentPage = body.pageInfo?.current ?: currentPage
            val start = results.size
            results.addAll(body.data.orEmpty())
            adapter?.notifyItemRangeInserted(start, results.size - start)
        }

        override fun onFailure(call: Call<LatestAnimesResponse>, t: Throwable) {
            Log.e("nomames:", t.toString())
            Toast.makeText(applicationContext, R.string.server_error, Toast.LENGTH_SHORT).show()
        }
    }

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.AppTheme)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_search)
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        setSupportActionBar(findViewById<Toolbar>(R.id.search_toolbar))
        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(true)
            setHomeButtonEnabled(true)
            setDisplayShowTitleEnabled(false)
        }
        noResultText = findViewById(R.id.no_result_text)
        recyclerView = findViewById(R.id.recyclerview_search_results)
        recyclerView.setHasFixedSize(true)
        currentPage = 1
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.toolbar_menu, menu)
        val searchView = menu?.findItem(R.id.app_bar_search)?.actionView as SearchView
        searchView.queryHint = getString(R.string.title_search)
        searchView.maxWidth = Int.MAX_VALUE
        searchView.isIconified = false
        searchView.requestFocus()
        // X: clear the text but keep the search box open (it was disabled before).
        searchView.findViewById<ImageView>(androidx.appcompat.R.id.search_close_btn)?.setOnClickListener {
            searchView.setQuery("", false)
            searchView.requestFocus()
        }
        searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextChange(newText: String?): Boolean {
                if (newText.isNullOrEmpty()) {
                    clearResults()
                } else if (newText.length >= 2) {
                    query = newText
                    search()
                }
                return true
            }

            override fun onQueryTextSubmit(text: String?): Boolean {
                if (text != null) {
                    query = text
                    currentPage = 1
                    searchView.clearFocus()
                }
                return true
            }
        })
        // Sort: the only filter the search API supports (type/status/year/genres make it fail).
        menu.add(0, MENU_SORT, 0, R.string.sort_oldest_first)
            .setIcon(R.drawable.ic_baseline_swap_vert_24)
            .setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS)
        return super.onCreateOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: android.view.MenuItem): Boolean {
        if (item.itemId != MENU_SORT) return super.onOptionsItemSelected(item)
        sort = if (sort == null) "-recent" else null
        item.setTitle(if (sort == null) R.string.sort_oldest_first else R.string.sort_newest_first)
        Toast.makeText(this, if (sort == null) R.string.sort_newest_first_on else R.string.sort_oldest_first_on, Toast.LENGTH_SHORT).show()
        if (query.length >= 2) search()
        return true
    }

    private fun search() {
        currentPage = 1
        noResultText.visibility = View.VISIBLE
        MyApplication.api.searchAnime(query, currentPage, Constants.AUTH, sort).enqueue(firstPageCallback)
    }

    private fun clearResults() {
        query = ""
        results = mutableListOf()
        adapter = null
        recyclerView.adapter = null
        noResultText.text = getString(R.string.search_hint)
        noResultText.visibility = View.VISIBLE
    }

    private companion object {
        const val MENU_SORT = 1001
    }
}
