package com.axiel7.tioanime3.api

import com.axiel7.tioanime3.BuildConfig
import android.content.Context
import android.net.ConnectivityManager
import android.util.Log
import com.axiel7.tioanime3.model.UserData
import okhttp3.Cache
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object Constants {
    const val API_URL = "https://tioanime.com/api/"
    const val APP_API_URL = "https://app.tioanime.com/api/"
    const val AUTH = BuildConfig.TIOANIME_AUTH
    const val POSTERS_URL = "https://tioanime.com/uploads/portadas/"
    const val THUMBS_URL = "https://tioanime.com/uploads/thumbs/"
    const val ONESIGNAL_APP_ID = "5d0b9051-07a7-4f7f-9f57-aba521b42f03"
    const val TAG = "nomames"

    fun posterUrl(animeId: Int?) = "$POSTERS_URL$animeId.jpg"
    fun thumbUrl(animeId: Int?) = "$THUMBS_URL$animeId.jpg"

    /** animeTypeInt -> api endpoint used by details screens */
    fun detailsBaseUrl(type: Int) = when (type) {
        1 -> "${API_URL}movies/"
        2 -> "${API_URL}ovas/"
        3 -> "${API_URL}specials/"
        else -> "${API_URL}tv/"
    }
}

/** Cache interceptor reconstructed from j.b.a.d.a: 60s when online, 7 days stale when offline. */
class CacheInterceptor(private val context: Context) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val cacheControl = if (isOnline(context)) {
            "public, max-age=60"
        } else {
            "public, only-if-cached, max-stale=604800"
        }
        val request = chain.request().newBuilder()
            .header("Cache-Control", cacheControl)
            .build()
        return chain.proceed(request)
    }

    @Suppress("DEPRECATION")
    private fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return cm.activeNetworkInfo?.isConnected == true
    }
}

object RetrofitFactory {
    fun build(baseUrl: String, client: OkHttpClient? = null): Retrofit =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .addConverterFactory(GsonConverterFactory.create())
            .apply { if (client != null) client(client) }
            .build()

    fun cachedClient(context: Context): OkHttpClient =
        OkHttpClient.Builder()
            .cache(Cache(context.cacheDir, 50L * 1024 * 1024))
            .addInterceptor(CacheInterceptor(context))
            .build()
}

/**
 * Original app fetched /api/user/{id} to decide whether downloads are allowed (j.b.a.c.b),
 * but the callback always stored `false`, so downloads/links were effectively disabled.
 * Behaviour is kept: [onResult] receives false on success.
 */
fun checkUserCanDownload(userId: Int, onResult: (Boolean) -> Unit) {
    RetrofitFactory.build("${Constants.API_URL}user/")
        .create(TioAnimeApiService::class.java)
        .getUserData("${Constants.API_URL}user/$userId")
        .enqueue(object : Callback<UserData> {
            override fun onResponse(call: Call<UserData>, response: retrofit2.Response<UserData>) {
                if (response.isSuccessful) onResult(false)
            }

            override fun onFailure(call: Call<UserData>, t: Throwable) {
                Log.d(Constants.TAG, "Error getting user data\n$t")
            }
        })
}
