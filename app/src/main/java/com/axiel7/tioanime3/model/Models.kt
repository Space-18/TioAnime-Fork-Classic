package com.axiel7.tioanime3.model

import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.annotations.JsonAdapter
import com.google.gson.annotations.SerializedName
import java.lang.reflect.Type

// Gson models reconstructed from the decompiled APK (field names == JSON keys).

data class Anime(
    val id: Int,
    val title: String?,
    val alt_titles: List<String>?,
    val slug: String?,
    val synopsis: String?,
    val type: Int,
    val status: Int,
    val season: Int,
    val start_date: String?,
    val end_date: String?,
    val mal_id: Int?,
    val episodes: List<Episode>?,
    val episodes_count: Int,
    val episodes_count_guess: Int?,
    val genres: List<Genre>?,
    val relateds: List<Related>?,
    @JsonAdapter(UserListStatusAdapter::class) val users: UserListStatus?,
    val wait_days: Int,
    val created_at: Int,
    val uploaded_at: Int,
)

data class AnimeResponse(val data: Anime?)

data class ApAccount(val signin: Boolean, val signup: Boolean)
data class ApServers(val umi: Boolean)
data class UsAccount(val favorites: Boolean, val finished: Boolean, val pending: Boolean)
data class UserStates(
    @SerializedName("ap.account") val apAccount: ApAccount?,
    @SerializedName("ap.servers") val apServers: ApServers?,
    @SerializedName("us.account") val usAccount: UsAccount?,
)

data class AuthMeta(val status: Int, val title: String?)
data class AuthResponse(val data: UserData?, val meta: AuthMeta?)

data class Category(
    @SerializedName("_id") val id: Int,
    @SerializedName("_index") val index: String?,
    @SerializedName("_type") val indexType: String?,
    val slug: String?,
    val type: Int,
    val status: Int,
    @SerializedName("_score") val score: Int,
    val genres: List<Int>?,
    val start_date: String?,
    val end_date: String?,
    @SerializedName("_source") val source: CategorySource?,
    val created_at: Int,
    val updated_at: Int,
)

data class CategorySource(
    val main_title: String?,
    val titles: List<String>?,
    val slug: String?,
    val synopsis: String?,
    val type: Int,
    val status: Int,
    val genres: List<String>?,
    val start_date: String?,
    val end_date: String?,
    val created_at: Int,
    val updated_at: Int,
)

data class DashFile(val file: String?)

data class Downloads(val id: Int, val episode_id: Int, val title: String?, val url: String?)

data class Episode(
    val id: Int,
    val anime_id: Int,
    val number: Float,
    val filler: Int,
    val owner: Int,
    val links: Links?,
    val videos: List<Videos>?,
    val downloads: List<Downloads>?,
    val created_at: Int,
    val uploaded_at: Int,
)

data class EpisodeResponse(val data: Episode?)

data class FavAnime(val id: Int, val title: String?, val posterUrl: String?, val type: Int, val orderIndex: Int)

data class Genre(val id: Int, val slug: String?, val title: String?)
data class GenreResponse(val data: Genre?)

data class JikanResponse(val score: Float)

/** Jikan v4 wraps the anime in "data" (v3 used by the original app was shut down). */
data class JikanV4Response(val data: JikanResponse?)

data class LatestAnimesResponse(val data: List<Category>?, val pageInfo: PageInfo?)

data class LatestEpisode(
    val episode_id: Int,
    val anime_id: Int,
    val title: String?,
    val slug: String?,
    val number: Float,
    val type: Int,
    val created_at: Int,
)

data class LatestEpisodesResponse(
    val data: List<LatestEpisode>?,
    val current: Int,
    val limit: Int,
    val pages: Int,
    val status: Int,
    val title: String?,
)

data class Links(val next: Int, val previous: Int)

data class MyList(
    val id: Int,
    val mal_id: Int,
    val title: String?,
    val slug: String?,
    val synopsis: String?,
    val type: Int,
    val status: Int,
    val start_date: String?,
    val end_date: String?,
    val next_date: String?,
    val wait_days: Int,
    val created_at: Int,
    val updated_at: Int,
)

data class MyListResponse(val data: List<MyList>?, val pageInfo: PageInfo?)

data class PageInfo(val current: Int, val limit: Int, val total_pages: Int)

data class PostMyListResponse(val data: Boolean, val meta: AuthMeta?)

data class Related(
    val id: Int,
    val title: String?,
    val slug: String?,
    val synopsis: String?,
    val type: Int,
    val relation_type: Int,
    val start_date: String?,
)

data class UpdaterMeta(val version: String, val download_url: String?, val last_updated: String?, val states: UserStates?)
data class UpdaterResponse(val data: String?, val meta: UpdaterMeta?)

data class UserData(
    val id: Int,
    val name: String?,
    val email: String?,
    val password: String?,
    val bio: String?,
    val birth_date: String?,
    val country: String?,
    val gender: Int,
    val confirmed: Int,
    val is_admin: Int,
    val remember_me: String?,
    val created_at: Int,
    val updated_at: Int,
)

data class UserListStatus(val favorite: Boolean, val finished: Boolean, val pending: Boolean)

data class Videos(val id: String, val url: String)

/** The API sends `users: []` (array) when there is no logged user instead of an object. */
class UserListStatusAdapter : JsonDeserializer<UserListStatus?> {
    override fun deserialize(json: JsonElement?, typeOfT: Type?, ctx: JsonDeserializationContext?): UserListStatus? {
        if (json == null || !json.isJsonObject) return null
        val o = json.asJsonObject
        fun flag(name: String) = o.get(name)?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false
        return UserListStatus(flag("favorite"), flag("finished"), flag("pending"))
    }
}
