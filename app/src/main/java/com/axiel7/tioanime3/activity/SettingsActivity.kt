package com.axiel7.tioanime3.activity

import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.view.MenuItem
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceManager
import com.axiel7.tioanime3.BuildConfig
import com.axiel7.tioanime3.R
import com.axiel7.tioanime3.utils.SharedPrefsHelpers

class SettingsActivity : AppCompatActivity(), SharedPreferences.OnSharedPreferenceChangeListener {

    private lateinit var preferences: SharedPreferences
    private lateinit var sharedPref: SharedPrefsHelpers

    class SettingsFragment : PreferenceFragmentCompat() {
        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            setPreferencesFromResource(R.xml.main_preferences, rootKey)

            findPreference<Preference>("about")?.title = getString(R.string.version) + " " + BuildConfig.VERSION_NAME

            findPreference<Preference>("feedback")?.setOnPreferenceClickListener {
                val intent = Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.parse("mailto:")
                    putExtra(Intent.EXTRA_EMAIL, arrayOf("contacto.tioanime@gmail.com"))
                }
                startActivity(intent)
                true
            }
            findPreference<Preference>("discord")?.setOnPreferenceClickListener {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://discord.gg/9YHVCTv")))
                true
            }
            findPreference<Preference>("username")?.summary = username
            findPreference<Preference>("change_password")?.setOnPreferenceClickListener {
                Toast.makeText(context, R.string.change_password_toast, Toast.LENGTH_SHORT).show()
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://tioanime.com")))
                true
            }
            findPreference<Preference>("logout")?.setOnPreferenceClickListener {
                val prefs = SharedPrefsHelpers.get(requireContext())
                val intent = Intent(context, LoginActivity::class.java)
                    .putExtra("isUserLogged", false)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
                com.axiel7.tioanime3.utils.WatchedSync.stop()
                listOf("userEmail", "userPassword", "userId", "username", "rememberMe").forEach { prefs.removeValue(it) }
                prefs.saveBoolean("isUserLogged", false)
                requireActivity().startActivity(intent)
                requireActivity().finish()
                true
            }
            findPreference<Preference>("rate_us")?.setOnPreferenceClickListener {
                startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.axiel7.tioanime"))
                )
                true
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        sharedPref = SharedPrefsHelpers.get(this)
        username = sharedPref.getString("userEmail", "")
        supportFragmentManager.beginTransaction().replace(R.id.settings, SettingsFragment()).commit()
        setSupportActionBar(findViewById<Toolbar>(R.id.setting_toolbar))
        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(true)
            setDisplayShowHomeEnabled(true)
        }
        @Suppress("DEPRECATION")
        window.navigationBarColor = ContextCompat.getColor(this, R.color.colorPrimaryDark)
        preferences = PreferenceManager.getDefaultSharedPreferences(applicationContext)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId != android.R.id.home) return super.onOptionsItemSelected(item)
        onBackPressedDispatcher.onBackPressed()
        return true
    }

    override fun onResume() {
        super.onResume()
        preferences.registerOnSharedPreferenceChangeListener(this)
    }

    override fun onPause() {
        super.onPause()
        preferences.unregisterOnSharedPreferenceChangeListener(this)
    }

    override fun onSharedPreferenceChanged(prefs: SharedPreferences?, key: String?) {
        when (key) {
            "useExternalPlayer" ->
                sharedPref.saveBoolean("useExternalPlayer", prefs?.getBoolean("useExternalPlayer", false) == true)
            "searchUpdates" ->
                sharedPref.saveBoolean("searchUpdates", prefs?.getBoolean("searchUpdates", true) == true)
        }
    }

    companion object {
        var username: String? = null
    }
}
