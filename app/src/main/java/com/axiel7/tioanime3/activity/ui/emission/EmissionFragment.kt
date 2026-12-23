package com.axiel7.tioanime3.activity.ui.emission

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.RecyclerView
import com.axiel7.tioanime3.MyApplication
import com.axiel7.tioanime3.R
import com.axiel7.tioanime3.adapter.AnimeEmissionAdapter
import com.axiel7.tioanime3.adapter.OnItemClick
import com.axiel7.tioanime3.api.Constants
import com.axiel7.tioanime3.model.Category
import com.axiel7.tioanime3.model.LatestAnimesResponse
import com.axiel7.tioanime3.utils.openDetails
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Airing animes grouped by weekday of their start date. Original: j.b.a.a.b0.c.b */
class EmissionFragment : Fragment() {

    private val recyclers = arrayOfNulls<RecyclerView>(7) // monday..sunday
    private val days = List(7) { mutableListOf<Category>() }
    private var page = 1

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_emission, container, false)
        val warning = view.findViewById<TextView>(R.id.schedule_warning)
        warning.setOnClickListener { warning.visibility = View.GONE }
        val ids = intArrayOf(
            R.id.recyclerview_emission_monday, R.id.recyclerview_emission_tuesday,
            R.id.recyclerview_emission_wednesday, R.id.recyclerview_emission_thursday,
            R.id.recyclerview_emission_friday, R.id.recyclerview_emission_saturday,
            R.id.recyclerview_emission_sunday,
        )
        ids.forEachIndexed { i, id -> recyclers[i] = view.findViewById(id) }
        days.forEach { it.clear() }
        page = 1
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        MyApplication.api.getAnimesByStatus(1, page, Constants.AUTH)
            .enqueue(object : Callback<LatestAnimesResponse> {
                override fun onResponse(call: Call<LatestAnimesResponse>, response: Response<LatestAnimesResponse>) {
                    if (!response.isSuccessful || !isAdded) return
                    val animes = response.body()?.data.orEmpty()
                    for (anime in animes) {
                        val index = weekdayIndex(anime.source?.start_date ?: "1970-01-01") ?: continue
                        if (!days[index].contains(anime)) days[index].add(anime)
                    }
                    page = response.body()?.pageInfo?.current ?: page
                    days.forEachIndexed { i, list ->
                        val adapter = AnimeEmissionAdapter(list, R.layout.list_item_anime_emission)
                        adapter.onItemClick = OnItemClick { _, pos ->
                            val item = list[pos]
                            requireActivity().openDetails(item.id, item.source?.type ?: 0, item.source?.main_title.orEmpty())
                        }
                        recyclers[i]?.adapter = adapter
                    }
                    Log.d("nomames:", "Number of animes received: ${animes.size}")
                }

                override fun onFailure(call: Call<LatestAnimesResponse>, t: Throwable) {
                    Log.e("nomames:", t.toString())
                    if (isAdded) Toast.makeText(context, R.string.server_error, Toast.LENGTH_SHORT).show()
                }
            })
    }

    /**
     * 0 = monday ... 6 = sunday.
     * The original used DAY_OF_WEEK - 1 and so never placed sunday animes; fixed here.
     */
    private fun weekdayIndex(startDate: String): Int? = try {
        val date = SimpleDateFormat("yyyy-M-dd", Locale.getDefault()).parse(startDate)!!
        val cal = Calendar.getInstance().apply { time = date }
        (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
    } catch (e: Exception) {
        null
    }
}
