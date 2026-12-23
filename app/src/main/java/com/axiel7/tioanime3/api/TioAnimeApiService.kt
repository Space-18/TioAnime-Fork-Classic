package com.axiel7.tioanime3.api

import com.axiel7.tioanime3.model.AnimeResponse
import com.axiel7.tioanime3.model.AuthResponse
import com.axiel7.tioanime3.model.DashFile
import com.axiel7.tioanime3.model.EpisodeResponse
import com.axiel7.tioanime3.model.JikanV4Response
import com.axiel7.tioanime3.model.LatestAnimesResponse
import com.axiel7.tioanime3.model.LatestEpisodesResponse
import com.axiel7.tioanime3.model.MyListResponse
import com.axiel7.tioanime3.model.PostMyListResponse
import com.axiel7.tioanime3.model.UpdaterResponse
import com.axiel7.tioanime3.model.UserData
import okhttp3.RequestBody
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import retrofit2.http.Url

/** Retrofit service, reconstructed from j.b.a.c.a */
@JvmSuppressWildcards
interface TioAnimeApiService {

    @GET("tv")
    fun getTv(
        @Query("page") page: Int,
        @Query("sort") sort: String?,
        @Query("status") status: Int?,
        @Query("year") year: String?,
        @Query("genres") genres: List<String>?,
        @Query("auth") auth: String,
    ): Call<LatestAnimesResponse>

    @GET("movies")
    fun getMovies(
        @Query("page") page: Int,
        @Query("sort") sort: String?,
        @Query("status") status: Int?,
        @Query("year") year: String?,
        @Query("genres") genres: List<String>?,
        @Query("auth") auth: String,
    ): Call<LatestAnimesResponse>

    @GET("ovas")
    fun getOvas(
        @Query("page") page: Int,
        @Query("sort") sort: String?,
        @Query("status") status: Int?,
        @Query("year") year: String?,
        @Query("genres") genres: List<String>?,
        @Query("auth") auth: String,
    ): Call<LatestAnimesResponse>

    @GET("specials")
    fun getSpecials(
        @Query("page") page: Int,
        @Query("sort") sort: String?,
        @Query("status") status: Int?,
        @Query("year") year: String?,
        @Query("genres") genres: List<String>?,
        @Query("auth") auth: String,
    ): Call<LatestAnimesResponse>

    @FormUrlEncoded
    @POST("signin")
    fun signIn(@Field("email") email: String, @Field("password") password: String): Call<okhttp3.ResponseBody>

    @POST
    fun postMyList(@Url url: String, @Body body: RequestBody): Call<okhttp3.ResponseBody>

    @GET
    fun getDashFile(@Url url: String): Call<DashFile>

    @GET
    fun getJikanAnime(@Url url: String): Call<JikanV4Response>

    @GET
    fun getEpisode(@Url url: String, @Query("auth") auth: String): Call<EpisodeResponse>

    @GET
    fun getUserData(@Url url: String): Call<UserData>

    @GET("animes")
    fun getLatestAnimes(@Query("sort") sort: String, @Query("auth") auth: String): Call<LatestAnimesResponse>

    @GET("animes")
    fun getAnimesByStatus(
        @Query("status") status: Int,
        @Query("page") page: Int,
        @Query("auth") auth: String,
    ): Call<LatestAnimesResponse>

    @GET("episodes")
    fun getLatestEpisodes(@Query("auth") auth: String): Call<LatestEpisodesResponse>

    @GET
    fun getMyList(
        @Url url: String,
        @Query("id") userId: Int,
        @Query("page") page: Int,
        @Query("auth") auth: String,
    ): Call<MyListResponse>

    @GET
    fun getAnimeDetails(
        @Url url: String,
        @Query("user") userId: Int?,
        @Query("auth") auth: String,
    ): Call<AnimeResponse>

    @GET("browser")
    fun searchAnime(
        @Query("q") query: String,
        @Query("page") page: Int,
        @Query("auth") auth: String,
        /** "recent" or "-recent" (the only filter the search endpoint accepts). */
        @Query("sort") sort: String? = null,
    ): Call<LatestAnimesResponse>

    @GET("releases/details")
    fun getLatestRelease(): Call<UpdaterResponse>
}
