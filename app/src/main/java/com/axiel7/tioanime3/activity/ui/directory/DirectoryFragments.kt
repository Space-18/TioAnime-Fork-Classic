package com.axiel7.tioanime3.activity.ui.directory

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.Button
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager.widget.ViewPager
import com.axiel7.tioanime3.MyApplication
import com.axiel7.tioanime3.R
import com.axiel7.tioanime3.activity.ui.SectionsPagerAdapter
import com.axiel7.tioanime3.adapter.AnimeCategoryAdapter
import com.axiel7.tioanime3.adapter.OnItemClick
import com.axiel7.tioanime3.api.Constants
import com.axiel7.tioanime3.model.Category
import com.axiel7.tioanime3.model.LatestAnimesResponse
import com.axiel7.tioanime3.utils.EndListReachedListener
import com.axiel7.tioanime3.utils.openDetails
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import com.google.android.material.tabs.TabLayout
import com.google.android.material.textfield.TextInputEditText
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.util.Calendar

/** Directory tabs: TV / Movie / OVA / Special. Original: j.b.a.a.b0.b.h */
class DirectoryFragment : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_directory, container, false)
        val viewPager = view.findViewById<ViewPager>(R.id.directory_tab_viewPager)
        viewPager.offscreenPageLimit = 1
        val adapter = SectionsPagerAdapter(childFragmentManager)
        adapter.addFragment(DirectoryAnimesFragment.newInstance("tv"), getString(R.string.tv))
        adapter.addFragment(DirectoryAnimesFragment.newInstance("movie"), getString(R.string.movie))
        adapter.addFragment(DirectoryAnimesFragment.newInstance("ova"), getString(R.string.ova))
        adapter.addFragment(DirectoryAnimesFragment.newInstance("special"), getString(R.string.special))
        viewPager.adapter = adapter
        view.findViewById<TabLayout>(R.id.directory_tab_layout).setupWithViewPager(viewPager)
        return view
    }
}

/** Paged grid with filters bottom sheet. Original: j.b.a.a.b0.b.g */
class DirectoryAnimesFragment : Fragment(), AdapterView.OnItemSelectedListener {

    private lateinit var noResultText: TextView
    private lateinit var recyclerView: RecyclerView
    private var genresDialog: AlertDialog? = null
    private var adapter: AnimeCategoryAdapter? = null
    private var animes: MutableList<Category> = mutableListOf()
    private var fragmentType = ""

    private var page = 1
    private var totalPages = 0
    private var sort = "recent"
    private var status: Int? = 2
    private var startYear = 1950
    private var endYear = Calendar.getInstance().get(Calendar.YEAR)
    private var years = ""
    private val genres = mutableListOf<String>()
    private lateinit var genresNames: Array<String>
    private lateinit var genresValues: Array<String>
    private lateinit var checkedGenres: BooleanArray

    override fun onCreate(savedInstanceState: Bundle?) {
        fragmentType = arguments?.getString("fragmentType") ?: ""
        years = "$startYear,$endYear"
        genresNames = resources.getStringArray(R.array.genres)
        genresValues = resources.getStringArray(R.array.genres_values)
        checkedGenres = BooleanArray(genresValues.size)
        resetFilters()
        super.onCreate(savedInstanceState)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_directory_animes, container, false)
        noResultText = view.findViewById(R.id.no_result_text)
        val fab = view.findViewById<ExtendedFloatingActionButton>(R.id.filters_fab)

        val sheet = BottomSheetDialog(requireActivity())
        sheet.setContentView(R.layout.filters_bottom_sheet)
        fab.setOnClickListener {
            sheet.behavior.state = BottomSheetBehavior.STATE_COLLAPSED
            sheet.behavior.peekHeight = 1000
            sheet.show()
        }
        sheet.findViewById<TextView>(R.id.genres_text)?.setOnClickListener { genresDialog?.show() }
        sheet.findViewById<Spinner>(R.id.recent_selection)?.onItemSelectedListener = this
        sheet.findViewById<Spinner>(R.id.status_selection)?.onItemSelectedListener = this
        val startInput = sheet.findViewById<TextInputEditText>(R.id.start_year_input)!!
        val endInput = sheet.findViewById<TextInputEditText>(R.id.end_year_input)!!
        startInput.addTextChangedListener(yearWatcher { startYear = it })
        endInput.addTextChangedListener(yearWatcher { endYear = it })
        sheet.findViewById<Button>(R.id.apply_button)?.setOnClickListener {
            loadAnimes()
            sheet.dismiss()
        }
        sheet.findViewById<Button>(R.id.reset_button)?.setOnClickListener {
            startInput.text?.clear()
            endInput.text?.clear()
            startInput.clearFocus()
            endInput.clearFocus()
            resetFilters()
            loadAnimes()
        }

        recyclerView = view.findViewById(R.id.recyclerview_directory_animes)
        recyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dy > 0) fab.shrink() else if (dy < 0) fab.extend()
            }
        })
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        loadAnimes()
    }

    private fun yearWatcher(onYear: (Int) -> Unit) = object : TextWatcher {
        override fun afterTextChanged(s: Editable?) {
            val text = s?.toString().orEmpty()
            if (text.isEmpty()) return
            onYear(text.toIntOrNull() ?: return)
            years = "$startYear,$endYear"
        }

        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
    }

    private fun call(page: Int): Call<LatestAnimesResponse>? {
        val api = MyApplication.api
        return when (fragmentType) {
            "tv" -> api.getTv(page, sort, status, years, genres, Constants.AUTH)
            "movie" -> api.getMovies(page, sort, status, years, genres, Constants.AUTH)
            "ova" -> api.getOvas(page, sort, status, years, genres, Constants.AUTH)
            "special" -> api.getSpecials(page, sort, status, years, genres, Constants.AUTH)
            else -> null
        }
    }

    private fun loadAnimes() {
        call(page)?.enqueue(object : Callback<LatestAnimesResponse> {
            override fun onResponse(call: Call<LatestAnimesResponse>, response: Response<LatestAnimesResponse>) {
                Log.d("nomames:", call.request().toString())
                if (!response.isSuccessful || !isAdded) return
                val body = response.body()
                animes = body?.data.orEmpty().toMutableList()
                page = body?.pageInfo?.current ?: 0
                totalPages = body?.pageInfo?.total_pages ?: 0
                noResultText.visibility = if (totalPages == 0) View.VISIBLE else View.INVISIBLE
                val newAdapter = AnimeCategoryAdapter(animes, R.layout.list_item_anime_grid)
                newAdapter.onItemClick = OnItemClick { _, pos ->
                    requireActivity().openDetails(animes[pos].id, newAdapter.type(pos), newAdapter.title(pos))
                }
                newAdapter.endListReachedListener = EndListReachedListener { loadNextPage() }
                adapter = newAdapter
                recyclerView.adapter = newAdapter
                Log.d("nomames:", "Number of animes received: ${animes.size}")
            }

            override fun onFailure(call: Call<LatestAnimesResponse>, t: Throwable) {
                Log.e("nomames:", t.toString())
                if (isAdded) Toast.makeText(context, R.string.server_error, Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun loadNextPage() {
        page++
        if (page > totalPages) return
        Log.d("nomamespage", page.toString())
        call(page)?.enqueue(object : Callback<LatestAnimesResponse> {
            override fun onResponse(call: Call<LatestAnimesResponse>, response: Response<LatestAnimesResponse>) {
                if (!response.isSuccessful || !isAdded) return
                val body = response.body()
                page = body?.pageInfo?.current ?: page
                val start = animes.size
                animes.addAll(body?.data.orEmpty())
                adapter?.notifyItemRangeInserted(start, animes.size - start)
            }

            override fun onFailure(call: Call<LatestAnimesResponse>, t: Throwable) {
                Log.e("nomames:", t.toString())
                if (isAdded) Toast.makeText(context, R.string.server_error, Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun resetFilters() {
        page = 1
        sort = "recent"
        status = 2
        startYear = 1950
        endYear = Calendar.getInstance().get(Calendar.YEAR)
        years = "$startYear,$endYear"
        genres.clear()
        checkedGenres = BooleanArray(genresValues.size)
        genresDialog = MaterialAlertDialogBuilder(requireActivity(), R.style.AlertDialogTheme)
            .setTitle(R.string.genres)
            .setPositiveButton("OK") { _, _ -> genresDialog?.dismiss() }
            .setMultiChoiceItems(genresNames, checkedGenres) { _, which, isChecked ->
                if (isChecked) genres.add(genresValues[which]) else genres.remove(genresValues[which])
            }
            .create()
    }

    override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
        when (parent?.id) {
            R.id.recent_selection -> sort = when (position) {
                0 -> "recent"
                1 -> "-recent"
                else -> return
            }
            R.id.status_selection -> status = when (position) {
                0 -> 2
                1 -> 1
                2 -> 3
                else -> return
            }
        }
    }

    override fun onNothingSelected(parent: AdapterView<*>?) {}

    companion object {
        fun newInstance(type: String) = DirectoryAnimesFragment().apply {
            arguments = Bundle().apply { putString("fragmentType", type) }
        }
    }
}
