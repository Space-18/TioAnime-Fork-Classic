package com.axiel7.tioanime3.activity.ui.details

import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.content.res.AppCompatResources
import androidx.appcompat.widget.Toolbar
import com.axiel7.tioanime3.R
import com.axiel7.tioanime3.api.Constants
import com.axiel7.tioanime3.utils.AnimeLinks
import com.google.android.material.transition.platform.MaterialSharedAxis

class DetailsActivity : AppCompatActivity() {

    private var animeId = 0
    private var animeType = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.AppTheme)
        window.enterTransition = MaterialSharedAxis(MaterialSharedAxis.X, true)
        window.returnTransition = MaterialSharedAxis(MaterialSharedAxis.X, false)
        window.allowEnterTransitionOverlap = true
        window.allowReturnTransitionOverlap = true
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_details)

        val toolbar = findViewById<Toolbar>(R.id.details_toolbar)
        toolbar.title = getString(R.string.details)
        toolbar.navigationIcon = AppCompatResources.getDrawable(this, R.drawable.ic_arrow_back_white_24dp)
        toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }

        if (savedInstanceState != null) return
        val data = intent.data
        when {
            intent.hasExtra("animeId") -> showDetails(
                intent.getIntExtra("animeId", 0),
                intent.getIntExtra("animeTypeInt", 0),
                intent.getStringExtra("animeTitle"),
            )
            // Share link: https://tioanime.com/anime/{slug}
            AnimeLinks.isWebAnimeLink(data) -> {
                val loading = Toast.makeText(this, "Abriendo anime…", Toast.LENGTH_SHORT).also { it.show() }
                AnimeLinks.resolve(data!!) { resolved ->
                    loading.cancel()
                    if (isFinishing || isDestroyed) return@resolve
                    if (resolved == null) {
                        Toast.makeText(this, R.string.server_error, Toast.LENGTH_SHORT).show()
                        finish()
                    } else showDetails(resolved.id, resolved.type, resolved.title)
                }
            }
            // Legacy Firebase Dynamic Link: https://tioanime.page.link/anime?id=123
            data != null && data.host == "tioanime.page.link" -> {
                Log.d(Constants.TAG, data.toString())
                showDetails(data.getQueryParameter("id")?.toIntOrNull() ?: 0, 0, null)
            }
            else -> finish()
        }
    }

    private fun showDetails(id: Int, type: Int, title: String?) {
        animeId = id
        animeType = type
        val args = Bundle().apply {
            putInt("animeId", id)
            putInt("animeTypeInt", type)
            putString("animeTitle", title)
            putString("animePosterUrl", Constants.posterUrl(id))
        }
        val fragment = DetailsFragment().apply { arguments = args }
        supportFragmentManager.beginTransaction()
            .replace(R.id.details_fragment_container, fragment)
            .commitAllowingStateLoss()
    }
}
