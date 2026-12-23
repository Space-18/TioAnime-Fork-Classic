package com.axiel7.tioanime3.utils

import android.content.Context
import android.util.Log
import com.axiel7.tioanime3.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import java.security.MessageDigest

/**
 * Syncs the local "watchedEpisodesIds" list with a Firestore document on a SECOND Firebase
 * project (the original project keeps handling push/analytics/remote config).
 *
 * Document: watched/{sha256("tioanime:" + userId + ":" + email)} = { episodes: [Int], updatedAt }
 * The hash keeps the TioAnime account as identity while making document ids unguessable.
 *
 * - First sync of an account on a device: local ∪ remote, so no marks are lost.
 * - Afterwards remote is the source of truth (Firestore's offline cache includes pending local writes).
 * - Local changes are pushed as arrayUnion / arrayRemove from [SharedPrefsHelpers.saveList].
 */
object WatchedSync {

    private const val TAG = "WatchedSync"
    const val KEY = "watchedEpisodesIds"

    private var firestore: FirebaseFirestore? = null
    private var doc: DocumentReference? = null
    private var listener: ListenerRegistration? = null

    val isConfigured get() = BuildConfig.WATCHED_PROJECT_ID.isNotEmpty()

    /** Call from Application.onCreate. Starts syncing if a user is logged in. */
    fun init(context: Context) {
        if (!isConfigured) return
        runCatching {
            val options = FirebaseOptions.Builder()
                .setProjectId(BuildConfig.WATCHED_PROJECT_ID)
                .setApplicationId(BuildConfig.WATCHED_APP_ID)
                .setApiKey(BuildConfig.WATCHED_API_KEY)
                .build()
            val app = FirebaseApp.getApps(context).firstOrNull { it.name == "watched" }
                ?: FirebaseApp.initializeApp(context.applicationContext, options, "watched")
            firestore = FirebaseFirestore.getInstance(app)
        }.onFailure { Log.e(TAG, "init failed", it) }
        start(context)
    }

    /** Call after login (and from [init]). */
    fun start(context: Context) {
        val db = firestore ?: return
        val prefs = SharedPrefsHelpers.get(context)
        val userId = prefs.getInt("userId", 0)
        val email = prefs.getString("userEmail", "").orEmpty().trim().lowercase()
        if (userId == 0 || email.isEmpty()) return
        stop()
        val docId = sha256("tioanime:$userId:$email")
        val ref = db.collection("watched").document(docId)
        doc = ref
        val mergedKey = "watchedSyncMerged_$docId"

        listener = ref.addSnapshotListener { snapshot, error ->
            if (error != null) {
                Log.e(TAG, "listen failed", error)
                return@addSnapshotListener
            }
            @Suppress("UNCHECKED_CAST")
            val remote = (snapshot?.get("episodes") as? List<Number>).orEmpty().map { it.toInt() }
            val local = prefs.getIntList(KEY).orEmpty()
            if (!prefs.getBoolean(mergedKey, false)) {
                // First time for this account on this device: keep everything from both sides.
                val missingRemote = local - remote.toSet()
                if (missingRemote.isNotEmpty()) push(missingRemote, emptyList())
                prefs.saveListRaw(KEY, (remote + missingRemote).distinct())
                prefs.saveBoolean(mergedKey, true)
            } else if (remote.toSet() != local.toSet()) {
                prefs.saveListRaw(KEY, remote)
            }
        }
    }

    fun stop() {
        listener?.remove()
        listener = null
        doc = null
    }

    /** Called by SharedPrefsHelpers when the watched list changes locally. */
    fun onLocalChange(old: List<Int>, new: List<Int>) {
        if (doc == null) return
        val oldSet = old.toSet()
        val newSet = new.toSet()
        push(added = (newSet - oldSet).toList(), removed = (oldSet - newSet).toList())
    }

    private fun push(added: List<Int>, removed: List<Int>) {
        val ref = doc ?: return
        if (added.isNotEmpty()) {
            ref.set(
                mapOf("episodes" to FieldValue.arrayUnion(*added.toTypedArray()), "updatedAt" to FieldValue.serverTimestamp()),
                SetOptions.merge(),
            ).addOnFailureListener { Log.e(TAG, "add failed", it) }
        }
        if (removed.isNotEmpty()) {
            ref.set(
                mapOf("episodes" to FieldValue.arrayRemove(*removed.toTypedArray()), "updatedAt" to FieldValue.serverTimestamp()),
                SetOptions.merge(),
            ).addOnFailureListener { Log.e(TAG, "remove failed", it) }
        }
    }

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
            .joinToString("") { "%02x".format(it) }
}
