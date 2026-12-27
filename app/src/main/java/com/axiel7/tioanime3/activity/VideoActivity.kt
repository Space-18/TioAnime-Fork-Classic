package com.axiel7.tioanime3.activity

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.util.Rational
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.media3.common.Player
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Message
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.widget.ContentLoadingProgressBar
import androidx.lifecycle.lifecycleScope
import androidx.media3.cast.CastPlayer
import androidx.media3.cast.SessionAvailabilityListener
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.mediarouter.app.MediaRouteButton
import com.axiel7.tioanime3.R
import com.axiel7.tioanime3.api.Constants
import com.axiel7.tioanime3.api.RetrofitFactory
import com.axiel7.tioanime3.api.TioAnimeApiService
import com.axiel7.tioanime3.model.DashFile
import com.axiel7.tioanime3.model.Episode
import com.axiel7.tioanime3.model.EpisodeResponse
import com.axiel7.tioanime3.utils.PlayerGestures
import com.axiel7.tioanime3.utils.SharedPrefsHelpers
import com.axiel7.tioanime3.model.Videos
import com.axiel7.tioanime3.utils.DashSource
import com.axiel7.tioanime3.utils.formatEpisode
import com.google.android.gms.cast.framework.CastButtonFactory
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.gson.GsonBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.jsoup.Connection
import org.jsoup.Jsoup
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

@OptIn(UnstableApi::class)
class VideoActivity : AppCompatActivity() {

    private var webView: WebView? = null
    private lateinit var playerView: PlayerView
    private var player: ExoPlayer? = null
    private lateinit var loadingBar: ContentLoadingProgressBar
    private var castContext: CastContext? = null
    private var episode: Episode? = null
    private var videoUrl: String? = null
    private var animeTitle: String = ""
    private var videoTitle: String = ""
    private var nextEpisodeId = -1
    private var previousEpisodeId = -1
    /** 0 = prev+next, 1 = only prev, 2 = only next, 3 = none */
    private var linkType = 0
    private var currentServer: String? = null
    private var gestures: PlayerGestures? = null
    private var isLocked = false
    private lateinit var unlockButton: ImageView
    private val hideUnlock = Runnable { unlockButton.visibility = View.GONE }
    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ACTION_PIP_CONTROL) return
            val p = playerView.player ?: return
            if (p.isPlaying) p.pause() else p.play()
        }
    }
    private val watchedEpisodes = mutableListOf<Int>()
    private var initialWatched: List<Int> = emptyList()
    private var useExternalPlayer = false
    private var isCastAvailable = false
    private lateinit var sharedPref: SharedPrefsHelpers

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.AppTheme)
        super.onCreate(savedInstanceState)
        hideSystemUi()
        setContentView(if (Build.VERSION.SDK_INT >= 24) R.layout.video_layout_24 else R.layout.video_layout)

        playerView = findViewById(R.id.player_view)
        playerView.controllerAutoShow = false
        // Seek steps stay the player defaults (5 s back / 15 s forward), as before.
        player = ExoPlayer.Builder(this).build().also { playerView.player = it }
        setupSeekButtons()
        // Swipe up/down: left half brightness, right half volume.
        gestures = PlayerGestures(this, playerView, findViewById(R.id.gesture_indicator)).also {
            it.onLockedTouch = { showUnlockButton() }
            it.attach()
        }
        setupLock()
        setupPip()

        loadingBar = findViewById(R.id.loading_bar)
        loadingBar.post { loadingBar.show() }

        isCastAvailable = GoogleApiAvailability.getInstance()
            .isGooglePlayServicesAvailable(this) == ConnectionResult.SUCCESS
        if (isCastAvailable) {
            try {
                castContext = CastContext.getSharedInstance(this)
                val routeButton = playerView.findViewById<MediaRouteButton>(R.id.media_route_button)
                CastButtonFactory.setUpMediaRouteButton(applicationContext, routeButton)
            } catch (e: Exception) {
                isCastAvailable = false
            }
        }

        sharedPref = SharedPrefsHelpers.get(this)
        useExternalPlayer = sharedPref.getBoolean("useExternalPlayer", false)
        sharedPref.getIntList("watchedEpisodesIds")?.let { watchedEpisodes.addAll(it) }
        initialWatched = watchedEpisodes.toList()

        val episodeId = intent.getIntExtra("episodeId", 0)
        val embedUrl = intent.getStringExtra("embedUrl")
        animeTitle = intent.getStringExtra("animeTitle").toString()
        val serverName = intent.getStringExtra("serverName")

        if (!watchedEpisodes.contains(episodeId)) watchedEpisodes.add(episodeId)

        val noUrl = embedUrl.isNullOrEmpty()
        val noServer = serverName.isNullOrEmpty()
        when {
            noUrl && noServer -> getVideoServers(episodeId, true)
            noUrl || noServer -> Unit
            else -> when (serverName) {
                "dash" -> {
                    videoTitle = animeTitle
                    currentServer = "dash"
                    // With the episode known, load it so dash can fall back YourUpload -> Voe
                    // (currentServer keeps dash). Otherwise play the single embed we got.
                    if (episodeId != 0) getVideoServers(episodeId, true)
                    else playDash(listOf(Videos(DashSource.DASH, embedUrl!!)))
                }
                "Prime" -> {
                    videoTitle = animeTitle
                    val parts = embedUrl!!.split("#")
                    initPlayer("https://storage.googleapis.com/${parts[1]}.appspot.com/${parts[0]}.mp4")
                }
                "local" -> {
                    videoTitle = animeTitle
                    initPlayer(embedUrl!!)
                }
                "Fembed2" -> {
                    videoTitle = animeTitle
                    lifecycleScope.launch { initPlayer(convertFembedUrl(embedUrl!!)) }
                }
                else -> initWebView(embedUrl)
            }
        }
    }

    /** Fetch servers of an episode and pick one (setting "defaultServer", "Auto" = last one). */
    private fun getVideoServers(episodeId: Int?, load: Boolean, play: Boolean = true) {
        if (episodesApi == null) {
            val gson = GsonBuilder().serializeNulls().create()
            episodesApi = Retrofit.Builder()
                .baseUrl("${Constants.API_URL}episodes/")
                .addConverterFactory(GsonConverterFactory.create(gson))
                .build()
                .create(TioAnimeApiService::class.java)
        }
        if (!load || episodeId == null) return
        if (!watchedEpisodes.contains(episodeId)) watchedEpisodes.add(episodeId)

        episodesApi!!.getEpisode("${Constants.API_URL}episodes/$episodeId", Constants.AUTH)
            .enqueue(object : Callback<EpisodeResponse> {
                override fun onResponse(call: Call<EpisodeResponse>, response: Response<EpisodeResponse>) {
                    Log.d("nomames:", call.request().toString())
                    if (!response.isSuccessful) return
                    val ep = response.body()?.data ?: return
                    episode = ep
                    nextEpisodeId = ep.links?.next ?: -1
                    previousEpisodeId = ep.links?.previous ?: -1
                    linkType = when {
                        nextEpisodeId != -1 && previousEpisodeId != -1 -> 0
                        nextEpisodeId == -1 && previousEpisodeId != -1 -> 1
                        nextEpisodeId != -1 -> 2
                        else -> 3
                    }
                    videoTitle = "$animeTitle ${getString(R.string.episode)} ${ep.number.formatEpisode()}"
                    updateNavigation()
                    if (!play) return

                    val defaultServer = sharedPref.getString("defaultServer", "Auto") ?: "Auto"
                    val videos = DashSource.withDash(ep.videos)
                    var chosenId = ""
                    // Prev/next keeps the server in use (e.g. dash) when the episode has it.
                    val keep = videos.firstOrNull { it.id == currentServer }
                    if (keep != null) {
                        videoUrl = keep.url
                        chosenId = keep.id
                    } else for (video in videos) {
                        videoUrl = video.url
                        chosenId = video.id
                        if (defaultServer != "Auto" && video.id == defaultServer) break
                    }
                    currentServer = chosenId
                    when (chosenId) {
                        "dash" -> playDash(ep.videos.orEmpty().ifEmpty { listOf(Videos(DashSource.DASH, videoUrl.orEmpty())) })
                        "Fembed2" -> lifecycleScope.launch { initPlayer(convertFembedUrl(videoUrl!!)) }
                        else -> videoUrl?.let { initWebView(it) }
                    }
                }

                override fun onFailure(call: Call<EpisodeResponse>, t: Throwable) {
                    Log.e("nomames:", t.toString())
                    Toast.makeText(this@VideoActivity, R.string.server_error, Toast.LENGTH_SHORT).show()
                }
            })
    }

    private fun getDashFile(url: String) {
        episodesApi?.getDashFile(url)?.enqueue(object : Callback<DashFile> {
            override fun onResponse(call: Call<DashFile>, response: Response<DashFile>) {
                videoUrl = response.body()?.file ?: ""
                initPlayer(videoUrl!!)
            }

            override fun onFailure(call: Call<DashFile>, t: Throwable) {
                Log.e("nomames:", t.toString())
                Toast.makeText(this@VideoActivity, R.string.server_error, Toast.LENGTH_SHORT).show()
            }
        })
    }

    /** Prev/next buttons: enabled (alpha) only when the episode info says there is one. */
    private fun updateNavigation() {
        playerView.findViewById<Toolbar>(R.id.video_toolbar)?.title = videoTitle
        val prev = playerView.findViewById<ImageView>(R.id.previous_episode) ?: return
        val next = playerView.findViewById<ImageView>(R.id.next_episode) ?: return
        prev.setOnClickListener { if (previousEpisodeId != -1) changeEpisode(previousEpisodeId) }
        next.setOnClickListener { if (nextEpisodeId != -1) changeEpisode(nextEpisodeId) }
        prev.imageAlpha = if (previousEpisodeId != -1) 255 else 125
        next.imageAlpha = if (nextEpisodeId != -1) 255 else 125
    }

    private fun changeEpisode(episodeId: Int) {
        player?.stop()
        loadingBar.post { loadingBar.show() }
        getVideoServers(episodeId, true)
    }

    /**
     * "dash" = native player, fed by a direct mp4: YourUpload first, Voe as fallback (DashSource).
     * If none resolves, the first embed opens in the web player. Old dash api urls still go to
     * getDashFile.
     */
    private fun playDash(videos: List<Videos>) {
        val embeds = videos.filter { DashSource.canResolve(it.url) }
        if (embeds.isEmpty()) {
            videos.firstOrNull { it.url.isNotEmpty() }?.let { getDashFile(it.url) }
            return
        }
        loadingBar.post { loadingBar.show() }
        lifecycleScope.launch {
            val direct = DashSource.resolve(embeds)
            if (isFinishing || isDestroyed) return@launch
            if (direct != null) initPlayer(direct.url, direct.headers)
            else initWebView(embeds.first().url)
        }
    }

    /** Resolve a Fembed embed url into a direct mp4 redirector url. */
    private suspend fun convertFembedUrl(url: String): String = withContext(Dispatchers.IO) {
        val apiUrl = "https://femax20.com/api/source/" + url.split("/").last()
        val body = Jsoup.connect(apiUrl)
            .ignoreContentType(true)
            .header("X-Requested-With", "XMLHttpRequest")
            .method(Connection.Method.POST)
            .execute()
            .body()
        val data = JSONObject(body).getJSONArray("data")
        var last = ""
        for (i in 0 until data.length()) last = data.getJSONObject(i).toString()
        val first = last.split(",")[0]
        val file = first.substring(first.indexOf(":") + 2).dropLast(1)
        "https://fvs.io/redirector?token=" + file.substring(file.lastIndexOf("=") + 1)
    }

    private fun initPlayer(url: String, headers: Map<String, String> = emptyMap()) {
        val uri = Uri.parse(url.trim())
            ?: Uri.parse("https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4")

        if (useExternalPlayer) {
            val external = Intent(Intent.ACTION_VIEW, uri).setDataAndTypeAndNormalize(uri, "video/mp4")
            // MX Player style headers extra: [name1, value1, name2, value2...]
            if (headers.isNotEmpty()) external.putExtra("headers", headers.flatMap { listOf(it.key, it.value) }.toTypedArray())
            startActivity(external)
            finish()
            return
        }

        // Coming from a web embed (prev/next episode): bring the native player back.
        webView?.apply { stopLoading(); visibility = View.GONE }
        playerView.visibility = View.VISIBLE
        playerView.findViewById<Toolbar>(R.id.video_toolbar).title = videoTitle

        playerView.findViewById<ImageView>(R.id.change_ratio).setOnClickListener {
            val isFill = playerView.resizeMode == AspectRatioFrameLayout.RESIZE_MODE_FILL
            val isFit = playerView.resizeMode == AspectRatioFrameLayout.RESIZE_MODE_FIT
            if (isFit) playerView.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
            else if (isFill) playerView.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            player?.videoScalingMode =
                if (player?.videoScalingMode == C.VIDEO_SCALING_MODE_SCALE_TO_FIT && isFit)
                    C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                else C.VIDEO_SCALING_MODE_SCALE_TO_FIT
        }

        updateNavigation()

        val skipOp = playerView.findViewById<TextView>(R.id.skip_op)
        skipOp.setOnClickListener { player?.let { it.seekTo(it.currentPosition + 90_000) } }

        val versionName = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrDefault("?")
        val userAgent = "tioanime/$versionName (Linux;Android ${Build.VERSION.RELEASE}) ExoPlayerLib/2.13.3"
        val httpFactory = DefaultHttpDataSource.Factory().setUserAgent(userAgent).setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(headers)
        val mediaItem = MediaItem.fromUri(uri)
        val mediaSource = ProgressiveMediaSource.Factory(DefaultDataSource.Factory(this, httpFactory))
            .createMediaSource(mediaItem)

        player?.apply {
            setMediaSource(mediaSource)
            prepare()
            playWhenReady = true
        }
        loadingBar.post { loadingBar.hide() }

        // Chromecast can't send custom headers, so header-protected hosts can't be cast.
        if (isCastAvailable && headers.isEmpty()) castContext?.let { setupCast(it, uri, skipOp, mediaItem) }
    }

    private fun setupCast(castContext: CastContext, uri: Uri, skipOp: TextView, localItem: MediaItem) {
        val castPlayer = CastPlayer(castContext)
        castPlayer.setSessionAvailabilityListener(object : SessionAvailabilityListener {
            override fun onCastSessionAvailable() {
                skipOp.setOnClickListener { castPlayer.seekTo(castPlayer.currentPosition + 90_000) }
                val castItem = MediaItem.Builder()
                    .setUri(uri)
                    .setMimeType(MimeTypes.VIDEO_MP4)
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(videoTitle).build())
                    .build()
                castPlayer.setMediaItem(castItem)
                castPlayer.prepare()
                castPlayer.playWhenReady = true
                player?.stop()
                playerView.controllerHideOnTouch = false
                playerView.controllerShowTimeoutMs = 0
                playerView.player = castPlayer
                playerView.showController()
            }

            override fun onCastSessionUnavailable() {
                skipOp.setOnClickListener { player?.let { it.seekTo(it.currentPosition + 90_000) } }
                playerView.controllerHideOnTouch = true
                playerView.controllerShowTimeoutMs = 4000
                playerView.player = player
                player?.apply {
                    setMediaItem(localItem)
                    prepare()
                    playWhenReady = true
                }
            }
        })
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun initWebView(url: String?) {
        Log.d("nomames", "webview launched: $url")
        playerView.visibility = View.GONE
        val web = findViewById<WebView>(R.id.video_webView)
        webView = web
        web.setBackgroundColor(android.graphics.Color.BLACK)
        // Show the embed right away: ad-heavy hosts may never fire onPageFinished.
        web.visibility = View.VISIBLE
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true          // Mega / Voe need localStorage + IndexedDB
            databaseEnabled = true
            allowContentAccess = true
            mediaPlaybackRequiresUserGesture = false
            loadWithOverviewMode = true
            useWideViewPort = true
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(true)   // popups go to onCreateWindow and are dropped
            mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
        }
        // Hosts like Mega change behaviour when they detect an Android WebView ("; wv").
        web.settings.userAgentString = web.settings.userAgentString.replace("; wv", "")
        android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)

        val embedHost = url?.let { Uri.parse(it).host }
        // Video id = last path segment (Voe redirects to rotating domains keeping /e/<id>).
        val videoId = url?.let { Uri.parse(it).lastPathSegment }?.takeIf { it.length >= 6 }
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                loadingBar.post { loadingBar.hide() }
            }

            /** Keep the player page: block ad redirects that try to navigate the main frame elsewhere. */
            override fun shouldOverrideUrlLoading(view: WebView?, request: android.webkit.WebResourceRequest?): Boolean {
                if (request == null || !request.isForMainFrame) return false
                // Iframe mode: the wrapper page must never be replaced.
                if (needsIframe(embedHost)) return true
                val host = request.url.host ?: return true
                val sameHost = embedHost != null && (host == embedHost || host.endsWith(".$embedHost") || embedHost.endsWith(".$host"))
                val sameVideo = videoId != null && request.url.toString().contains(videoId)
                val allowed = sameHost || sameVideo
                if (!allowed) Log.d("nomames", "blocked redirect to $host")
                return !allowed
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            private var customView: View? = null
            private var customCallback: CustomViewCallback? = null

            override fun getDefaultVideoPoster(): Bitmap? =
                super.getDefaultVideoPoster()
                    ?: BitmapFactory.decodeResource(applicationContext.resources, R.mipmap.ic_launcher)

            override fun onCreateWindow(view: WebView?, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message?) = false

            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (newProgress >= 70) loadingBar.post { loadingBar.hide() }
            }

            override fun onConsoleMessage(msg: android.webkit.ConsoleMessage?): Boolean {
                Log.d("nomames-web", "${msg?.messageLevel()} ${msg?.message()}")
                return true
            }

            /** HTML5 fullscreen (the player's own fullscreen button). */
            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                customView = view
                customCallback = callback
                (window.decorView as android.widget.FrameLayout).addView(
                    view, android.widget.FrameLayout.LayoutParams(-1, -1)
                )
            }

            override fun onHideCustomView() {
                (window.decorView as android.widget.FrameLayout).removeView(customView)
                customView = null
                customCallback?.onCustomViewHidden()
                customCallback = null
                hideSystemUi()
            }
        }
        when {
            url == null -> Unit
            // Netu (hqq.tv/waaw) only plays inside an iframe of tioanime.com (checks referrer and
            // framing: "Sendworker: exit by bad_ref" -> 404). Embed it like the website does.
            needsIframe(embedHost) -> web.loadDataWithBaseURL("https://tioanime.com/", iframePage(url), "text/html", "UTF-8", null)
            else -> web.loadUrl(url, mapOf("Referer" to "https://tioanime.com/"))
        }
    }

    private fun needsIframe(host: String?) =
        host != null && listOf("hqq.", "netu.", "waaw.").any { host.contains(it) }

    private fun iframePage(src: String) = """
        <!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
        <meta name="referrer" content="origin">
        <style>html,body{margin:0;height:100%;background:#000;overflow:hidden}iframe{border:0;width:100%;height:100%}</style>
        </head><body><iframe src="${android.text.TextUtils.htmlEncode(src)}" allow="autoplay; fullscreen; encrypted-media" allowfullscreen></iframe></body></html>
    """.trimIndent()

    /** iPhone-like seek buttons: circular arrow spins in the seek direction, number pulses. */
    private fun setupSeekButtons() {
        val rew = playerView.findViewById<View>(R.id.exo_rew) ?: return
        val ffwd = playerView.findViewById<View>(R.id.exo_ffwd) ?: return
        val backLabel = playerView.findViewById<TextView>(R.id.seek_back_label)
        val forwardLabel = playerView.findViewById<TextView>(R.id.seek_forward_label)
        val p = player ?: return
        backLabel?.text = (p.seekBackIncrement / 1000).toString()
        forwardLabel?.text = (p.seekForwardIncrement / 1000).toString()
        rew.setOnClickListener {
            playerView.player?.seekBack()
            animateSeek(rew, backLabel, forward = false)
        }
        ffwd.setOnClickListener {
            playerView.player?.seekForward()
            animateSeek(ffwd, forwardLabel, forward = true)
        }
    }

    private fun animateSeek(arrow: View, label: View?, forward: Boolean) {
        arrow.animate().cancel()
        arrow.rotation = 0f
        arrow.animate()
            .rotation(if (forward) 360f else -360f)
            .setDuration(450)
            .setInterpolator(android.view.animation.DecelerateInterpolator(1.6f))
            .withEndAction { arrow.rotation = 0f }
            .start()
        label?.let {
            it.animate().cancel()
            it.scaleX = 1f; it.scaleY = 1f
            it.animate().scaleX(1.35f).scaleY(1.35f).setDuration(120).withEndAction {
                it.animate().scaleX(1f).scaleY(1f).setDuration(200)
                    .setInterpolator(android.view.animation.OvershootInterpolator()).start()
            }.start()
        }
        // Keep the controls visible while the user keeps tapping.
        playerView.showController()
    }

    /** Lock: hides the controls and ignores touches until the lock button is tapped. */
    private fun setupLock() {
        unlockButton = findViewById(R.id.unlock_button)
        playerView.findViewById<View>(R.id.lock_button)?.setOnClickListener { setLocked(true) }
        unlockButton.setOnClickListener { setLocked(false) }
    }

    private fun setLocked(locked: Boolean) {
        isLocked = locked
        gestures?.locked = locked
        playerView.useController = !locked
        if (locked) {
            playerView.hideController()
            Toast.makeText(this, R.string.player_locked, Toast.LENGTH_SHORT).show()
            showUnlockButton()
        } else {
            unlockButton.removeCallbacks(hideUnlock)
            unlockButton.visibility = View.GONE
            playerView.showController()
        }
    }

    private fun showUnlockButton() {
        if (!isLocked || isInPipMode()) return
        unlockButton.removeCallbacks(hideUnlock)
        unlockButton.visibility = View.VISIBLE
        unlockButton.postDelayed(hideUnlock, 2500)
    }

    // ---- Picture-in-picture (Android 8+) ----

    private fun pipSupported() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    private fun isInPipMode() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode

    /** PiP only for the native player (web embeds keep their own UI). */
    private fun canPip() = pipSupported() && playerView.visibility == View.VISIBLE &&
        webView?.visibility != View.VISIBLE && playerView.player?.currentMediaItem != null

    private fun setupPip() {
        val button = playerView.findViewById<View>(R.id.pip_button) ?: return
        if (!pipSupported()) { button.visibility = View.GONE; return }
        button.setOnClickListener { enterPip() }
        ContextCompat.registerReceiver(
            this, pipReceiver, IntentFilter(ACTION_PIP_CONTROL), ContextCompat.RECEIVER_NOT_EXPORTED
        )
        player?.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isInPipMode()) updatePipParams()
            }
        })
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun pipParams(): PictureInPictureParams {
        val size = playerView.player?.videoSize
        val ratio = if (size != null && size.width > 0 && size.height > 0) {
            val w = size.width * size.pixelWidthHeightRatio
            // Android only accepts ratios between 1:2.39 and 2.39:1.
            val r = (w / size.height).coerceIn(1 / 2.39f + 0.01f, 2.39f - 0.01f)
            Rational((r * 1000).toInt(), 1000)
        } else Rational(16, 9)
        val playing = playerView.player?.isPlaying == true
        val intent = Intent(ACTION_PIP_CONTROL).setPackage(packageName)
        val pending = PendingIntent.getBroadcast(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        val label = getString(if (playing) R.string.player_pause_action else R.string.player_play_action)
        val action = RemoteAction(
            Icon.createWithResource(this, if (playing) R.drawable.ic_pip_pause else R.drawable.ic_pip_play),
            label, label, pending
        )
        return PictureInPictureParams.Builder().setAspectRatio(ratio).setActions(listOf(action)).build()
    }

    private fun updatePipParams() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) runCatching { setPictureInPictureParams(pipParams()) }
    }

    private fun enterPip() {
        if (!canPip() || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching { enterPictureInPictureMode(pipParams()) }
    }

    /** Home button / switching apps while a video plays: continue in a floating window. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (playerView.player?.isPlaying == true) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (isInPictureInPictureMode) {
            playerView.hideController()
            playerView.useController = false
            gestures?.disabled = true
            unlockButton.visibility = View.GONE
            findViewById<View>(R.id.gesture_indicator)?.visibility = View.GONE
        } else {
            playerView.useController = !isLocked
            gestures?.disabled = false
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) hideSystemUi()
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("SourceLockedOrientationActivity")
    private fun hideSystemUi() {
        window.decorView.systemUiVisibility = 5894 // immersive sticky fullscreen
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onResume() {
        super.onResume()
        hideSystemUi()
        player?.playWhenReady = true
    }

    override fun onPause() {
        super.onPause()
        // In picture-in-picture the activity is paused but must keep playing.
        if (!isInPipMode()) player?.playWhenReady = false
    }

    override fun onStop() {
        super.onStop()
        // PiP window closed (or app left without PiP): stop playback.
        player?.playWhenReady = false
    }

    override fun onDestroy() {
        super.onDestroy()
        if (pipSupported()) runCatching { unregisterReceiver(pipReceiver) }
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Merge into the current saved list instead of overwriting it with this activity's
        // stale copy (marks may have changed meanwhile, e.g. synced from another device).
        val current = sharedPref.getIntList("watchedEpisodesIds") ?: mutableListOf()
        val loadedAtStart = initialWatched.toSet()
        watchedEpisodes.filter { it !in loadedAtStart && it !in current }.let { current.addAll(it) }
        sharedPref.saveList("watchedEpisodesIds", current)
        sharedPref.saveBoolean("fromVideoActivity", true)
        webView?.apply {
            visibility = View.GONE
            clearHistory()
            clearCache(false)
            removeAllViews()
            destroy()
        }
        player?.release()
        player = null
    }

    companion object {
        private var episodesApi: TioAnimeApiService? = null
        private const val ACTION_PIP_CONTROL = "com.axiel7.tioanime3.PIP_PLAY_PAUSE"
    }
}
