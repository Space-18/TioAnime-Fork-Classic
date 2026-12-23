package com.axiel7.tioanime3.utils

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.preference.PreferenceManager
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken

/** Default SharedPreferences wrapper, reconstructed from j.b.a.d.c */
class SharedPrefsHelpers private constructor() {

    fun isKeyExists(key: String): Boolean {
        if (prefs!!.all.containsKey(key)) return true
        Log.e("SharedPreferences", "No element founded in sharedPrefs with the key $key")
        return false
    }

    fun removeValue(key: String): Boolean {
        if (!isKeyExists(key)) return false
        prefs!!.edit().remove(key).apply()
        return true
    }

    fun getBoolean(key: String, default: Boolean): Boolean =
        if (isKeyExists(key)) prefs!!.getBoolean(key, default) else default

    fun getInt(key: String, default: Int): Int =
        if (isKeyExists(key)) prefs!!.getInt(key, default) else default

    fun getString(key: String, default: String?): String? {
        if (!isKeyExists(key)) return default
        val raw = prefs!!.getString(key, default)
        // Credentials are stored encrypted (Android Keystore); undecryptable -> default (log in again).
        return if (key in ENCRYPTED_KEYS) CredentialCipher.decrypt(raw) ?: default else raw
    }

    fun saveBoolean(key: String, value: Boolean) = prefs!!.edit().putBoolean(key, value).apply()
    fun saveInt(key: String, value: Int) = prefs!!.edit().putInt(key, value).apply()
    fun saveString(key: String, value: String?) {
        // If the Keystore fails (rare, broken devices) keep it as before rather than losing the session.
        val stored = if (key in ENCRYPTED_KEYS) CredentialCipher.encrypt(value) ?: value else value
        prefs!!.edit().putString(key, stored).apply()
    }

    /** Re-saves legacy plaintext credentials encrypted. Call once at startup. */
    fun migrateCredentials() {
        ENCRYPTED_KEYS.forEach { key ->
            val raw = prefs!!.getString(key, null)
            if (!raw.isNullOrEmpty() && !CredentialCipher.isEncrypted(raw)) saveString(key, raw)
        }
    }

    fun <T> saveList(key: String, list: List<T>?) {
        if (key == WatchedSync.KEY) {
            val old = getIntList(key).orEmpty()
            saveListRaw(key, list)
            WatchedSync.onLocalChange(old, list.orEmpty().filterIsInstance<Int>())
            return
        }
        saveListRaw(key, list)
    }

    /** Saves without notifying the sync (used when applying remote changes). */
    fun <T> saveListRaw(key: String, list: List<T>?) {
        val gson = GsonBuilder().serializeNulls().create()
        prefs!!.edit().putString(key, gson.toJson(list)).apply()
    }

    fun getIntList(key: String): MutableList<Int>? {
        if (!isKeyExists(key)) return null
        val json = prefs!!.getString(key, null) ?: return null
        val type = object : TypeToken<List<Double>>() {}.type
        val raw: List<Double>? = Gson().fromJson(json, type)
        return raw?.map { it.toInt() }?.toMutableList()
    }

    companion object {
        private val ENCRYPTED_KEYS = setOf("userEmail", "userPassword")
        private var instance: SharedPrefsHelpers? = null
        private var prefs: SharedPreferences? = null

        fun init(context: Context) {
            prefs = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
        }

        fun get(context: Context): SharedPrefsHelpers {
            if (prefs == null) init(context)
            return instance ?: synchronized(this) {
                instance ?: SharedPrefsHelpers().also { instance = it }
            }
        }
    }
}
