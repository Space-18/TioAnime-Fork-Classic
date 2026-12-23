package com.axiel7.tioanime3

import android.app.Activity
import android.os.Bundle
import androidx.multidex.MultiDexApplication
import com.axiel7.tioanime3.activity.LinkActivity
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.request.CachePolicy
import com.axiel7.tioanime3.api.Constants
import com.axiel7.tioanime3.api.RetrofitFactory
import com.axiel7.tioanime3.api.TioAnimeApiService
import com.axiel7.tioanime3.utils.SharedPrefsHelpers
import com.axiel7.tioanime3.utils.WatchedSync
import com.onesignal.OneSignal
import retrofit2.Retrofit

class MyApplication : MultiDexApplication(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        SharedPrefsHelpers.init(this)
        SharedPrefsHelpers.get(this).migrateCredentials()
        // Remove diagnostic files written by older test builds.
        listOf("netu_debug.txt", "list_debug.txt").forEach { filesDir.resolve(it).delete() }
        retrofit = RetrofitFactory.build(Constants.API_URL, RetrofitFactory.cachedClient(this))
        OneSignal.initWithContext(this, Constants.ONESIGNAL_APP_ID)
        WatchedSync.init(this)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(a: Activity, b: Bundle?) { if (a !is LinkActivity) openActivities++ }
            override fun onActivityDestroyed(a: Activity) { if (a !is LinkActivity) openActivities-- }
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
        })
    }

    /** Coil singleton config: 100ms crossfade + disk cache (same as original). */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .crossfade(100)
            .diskCachePolicy(CachePolicy.ENABLED)
            .diskCache {
                DiskCache.Builder().directory(cacheDir.resolve("image_cache")).build()
            }
            .build()

    companion object {
        /** Live activities of the app (excluding the link trampoline): > 0 means the app is open. */
        var openActivities = 0
            private set

        lateinit var retrofit: Retrofit
            private set

        val api: TioAnimeApiService by lazy { retrofit.create(TioAnimeApiService::class.java) }
    }
}
