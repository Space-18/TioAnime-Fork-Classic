package com.axiel7.tioanime3.activity

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.util.Log
import android.view.Menu
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SearchView
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import com.axiel7.tioanime3.BuildConfig
import com.axiel7.tioanime3.R
import com.axiel7.tioanime3.activity.ui.directory.DirectoryFragment
import com.axiel7.tioanime3.activity.ui.emission.EmissionFragment
import com.axiel7.tioanime3.activity.ui.home.HomeFragment
import com.axiel7.tioanime3.activity.ui.list.ListFragment
import com.axiel7.tioanime3.api.Constants
import com.axiel7.tioanime3.api.RetrofitFactory
import com.axiel7.tioanime3.api.TioAnimeApiService
import com.axiel7.tioanime3.model.UpdaterResponse
import com.axiel7.tioanime3.utils.HolidayAnimation
import com.axiel7.tioanime3.utils.SharedPrefsHelpers
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.transition.MaterialFadeThrough
import com.google.firebase.messaging.FirebaseMessaging
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var bottomSheetDialog: BottomSheetDialog
    private lateinit var sharedPref: SharedPrefsHelpers
    private var downloadId: Long? = null
    private lateinit var updateFilePath: String

    private val homeFragment: Fragment = HomeFragment()
    private val directoryFragment: Fragment = DirectoryFragment()
    private val emissionFragment: Fragment = EmissionFragment()
    private val listFragment: Fragment = ListFragment()

    /** Installs the downloaded update apk when DownloadManager finishes. */
    private val onDownloadComplete = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (downloadId == intent?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)) {
                val uri = FileProvider.getUriForFile(
                    this@MainActivity, "$packageName.provider", File(updateFilePath)
                )
                val install = Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .setFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                startActivity(install)
                finish()
            }
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.AppTheme)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN

        sharedPref = SharedPrefsHelpers.get(this)
        val isUserLogged = sharedPref.getBoolean("isUserLogged", false)
        // Also "no session" if the stored credentials can't be decrypted (e.g. restored backup).
        val noUserId = sharedPref.getInt("userId", 0) == 0 || sharedPref.getString("userPassword", "").isNullOrEmpty()
        if (!isUserLogged || noUserId) {
            if (noUserId) {
                Toast.makeText(this, "Por favor vuelve a iniciar sesión", Toast.LENGTH_SHORT).show()
            }
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }

        ContextCompat.registerReceiver(
            this, onDownloadComplete,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_EXPORTED
        )
        updateFilePath = "${getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)}/app-update.apk"
        File(updateFilePath).let { if (it.exists()) it.delete() }

        checkForUpdates()

        if (savedInstanceState == null && !isFinishing) HolidayAnimation.maybeShow(this)

        val toolbar = findViewById<Toolbar>(R.id.main_toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(true)
            setHomeButtonEnabled(true)
            setDisplayShowTitleEnabled(false)
        }
        bottomSheetDialog = BottomSheetDialog(this)
        bottomSheetDialog.setContentView(R.layout.main_bottom_sheet)
        toolbar.setNavigationOnClickListener { bottomSheetDialog.show() }

        val fade = MaterialFadeThrough()
        listOf(homeFragment, directoryFragment, emissionFragment, listFragment).forEach {
            it.enterTransition = fade
            it.exitTransition = fade
        }

        val navView = findViewById<BottomNavigationView>(R.id.nav_view)
        // The original listener body was stripped by R8; rebuilt from the menu/fragment mapping.
        navView.setOnItemSelectedListener { item ->
            val target = when (item.itemId) {
                R.id.navigation_home -> homeFragment
                R.id.navigation_directory -> directoryFragment
                R.id.navigation_emission -> emissionFragment
                R.id.navigation_list -> listFragment
                else -> return@setOnItemSelectedListener false
            }
            supportFragmentManager.beginTransaction()
                .replace(R.id.nav_host_fragment, target)
                .commit()
            true
        }

        if (savedInstanceState == null) {
            if (intent.action == "openFavorites") {
                supportFragmentManager.beginTransaction()
                    .replace(R.id.nav_host_fragment, listFragment).commit()
                navView.selectedItemId = R.id.navigation_list
            } else {
                supportFragmentManager.beginTransaction()
                    .replace(R.id.nav_host_fragment, homeFragment).commit()
            }
        }

        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            if (task.isSuccessful) Log.d(Constants.TAG, task.result)
            else Log.w(Constants.TAG, "Fetching FCM registration token failed", task.exception)
        }
    }

    private fun checkForUpdates() {
        val dialogBuilder = MaterialAlertDialogBuilder(this, R.style.AlertDialogTheme)
        RetrofitFactory.build(Constants.APP_API_URL)
            .create(TioAnimeApiService::class.java)
            .getLatestRelease()
            .enqueue(object : Callback<UpdaterResponse> {
                override fun onResponse(call: Call<UpdaterResponse>, response: Response<UpdaterResponse>) {
                    if (!response.isSuccessful) return
                    val meta = response.body()?.meta ?: return
                    if (meta.version <= CURRENT_VERSION || isFinishing) return
                    dialogBuilder.setTitle("Nueva versión ${meta.version}")
                        .setMessage("¿Desea descargarla?")
                        .setNegativeButton(getString(R.string.no)) { _, _ -> }
                        .setPositiveButton(getString(R.string.yes)) { _, _ ->
                            Toast.makeText(applicationContext, "Descargando nueva versión", Toast.LENGTH_SHORT).show()
                            val request = DownloadManager.Request(Uri.parse(meta.download_url))
                                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                .setDestinationUri(Uri.fromFile(File(updateFilePath)))
                                .setTitle("TioAnime update")
                                .setDescription("Downloading")
                                .setAllowedOverMetered(true)
                                .setAllowedOverRoaming(true)
                            val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                            downloadId = dm.enqueue(request)
                        }
                        .create().show()
                }

                override fun onFailure(call: Call<UpdaterResponse>, t: Throwable) {
                    Log.e(Constants.TAG, t.toString())
                    Toast.makeText(applicationContext, R.string.server_error, Toast.LENGTH_SHORT).show()
                }
            })
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.toolbar_menu, menu)
        val searchView = menu?.findItem(R.id.app_bar_search)?.actionView as SearchView
        searchView.queryHint = getString(R.string.title_search)
        searchView.maxWidth = Int.MAX_VALUE
        searchView.setOnSearchClickListener {
            searchView.isIconified = true
            searchView.clearFocus()
            startActivity(Intent(this, SearchActivity::class.java))
        }
        return true
    }

    @Suppress("DEPRECATION")
    override fun onResume() {
        super.onResume()
        if (sharedPref.getBoolean("fromVideoActivity", false)) {
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            sharedPref.saveBoolean("fromVideoActivity", false)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        runCatching { unregisterReceiver(onDownloadComplete) }
    }

    // ---- main_bottom_sheet.xml android:onClick handlers ----

    fun openMusic(view: View) {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://themes.moe/list/popular/100")))
        bottomSheetDialog.dismiss()
    }

    fun openOffline(view: View) {
        startActivity(Intent(this, OfflineActivity::class.java))
        bottomSheetDialog.dismiss()
    }

    fun openSettings(view: View) {
        startActivity(Intent(this, SettingsActivity::class.java))
        bottomSheetDialog.dismiss()
    }

    fun openWallpapers(view: View) {
        startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.reddit.com/r/Animewallpaper/?f=flair_name%3A%22Mobile%22"))
        )
        bottomSheetDialog.dismiss()
    }

    fun shareApp(view: View) {
        val share = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "https://app.tioanime.com")
        startActivity(Intent.createChooser(share, ""))
        bottomSheetDialog.dismiss()
    }

    companion object {
        // Compared with the updater api version: must stay above it (api says 3.1) or the app would
        // offer to "update" to the original apk.
        const val CURRENT_VERSION = BuildConfig.VERSION_NAME
    }
}
