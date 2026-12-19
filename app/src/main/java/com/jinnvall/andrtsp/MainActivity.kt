package com.jinnvall.andrtsp

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.View
import androidx.activity.ComponentActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.ui.PlayerView
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Fullscreen RTSP client for Android TV.
 *
 * The screen shows NOTHING but the RTSP video feed: no player controls,
 * no URL input, no buttons, no status bar. The controller UI is disabled
 * (app:use_controller="false") and the entire layout is a single
 * [PlayerView] that fills the screen.
 *
 * On launch the app resolves a stream URL from (in priority order):
 *   1. Intent extra [EXTRA_STREAM_URL]
 *   2. Intent data URI
 *   3. Last-used URL saved in SharedPreferences
 *   4. [DEFAULT_STREAM_URL]
 *
 * Instead of blindly connecting and letting ExoPlayer time out on a
 * down server, a background monitor performs a fast TCP reachability
 * check against the RTSP server's port. When the server comes online
 * the player connects automatically. Only the known stream URL is ever
 * connected — unknown or unexpected sources are never scanned for or
 * connected to.
 *
 * When the stream is unavailable the surface stays black. If the stream
 * goes away during playback the player errors, the monitor resumes, and
 * re-connects automatically when the server returns.
 */
class MainActivity : ComponentActivity() {

    private var player: ExoPlayer? = null
    private var playerView: PlayerView? = null
    private var currentStreamUrl: String? = null

    // --- Stream availability monitor --------------------------------------- //
    private var monitorThread: Thread? = null
    private var shouldMonitor = false
    private val monitorLock = Any()

    /**
     * Guards against the monitor and the error callback both trying to
     * connect at the same time.  Volatile because it is read from the
     * monitor thread and written from the ExoPlayer callback thread.
     */
    @Volatile
    private var isConnecting = false

    // -- Lifecycle --------------------------------------------------------- #

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Fullscreen: hide system UI and keep it hidden.
        window.decorView.systemUiVisibility =
            (View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)

        setContentView(R.layout.activity_main)
        playerView = findViewById(R.id.player_view)
        initializePlayer()

        val streamUrl = resolveStreamUrl()
        if (streamUrl != null) {
            currentStreamUrl = streamUrl
            Log.i(TAG, "Configured stream: $streamUrl")
        }
    }

    override fun onStart() {
        super.onStart()
        player?.playWhenReady = true
        startMonitoring()
    }

    override fun onStop() {
        super.onStop()
        player?.pause()
        stopMonitoring()
    }

    override fun onDestroy() {
        stopMonitoring()
        playerView?.player = null
        player?.release()
        player = null
        super.onDestroy()
    }

    // -- Player setup ------------------------------------------------------ #

    private fun initializePlayer() {
        player = ExoPlayer.Builder(this)
            .build()
            .also { exoPlayer ->
                playerView?.player = exoPlayer
                playerView?.keepScreenOn = true
            }
        bindPlayerEvents()
    }

    private fun bindPlayerEvents() {
        player?.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                Log.e(TAG, "Playback error: ${error.message}", error)
                isConnecting = false
                // Monitor will retry automatically when the stream returns.
            }
        })
    }

    // -- URL resolution ---------------------------------------------------- #

    /**
     * Resolve the stream URL from intent extras, saved prefs, or the
     * hardcoded default.  This is always a *known* source.
     */
    private fun resolveStreamUrl(): String? {
        return when {
            intent?.hasExtra(EXTRA_STREAM_URL) == true ->
                intent.getStringExtra(EXTRA_STREAM_URL)?.takeIf { it.isNotBlank() }
            intent?.dataString?.isNotBlank() == true ->
                intent.dataString
            else ->
                loadLastUsedStreamUrl() ?: DEFAULT_STREAM_URL
        }
    }

    // -- Stream monitoring ------------------------------------------------- #

    /**
     * Background thread that periodically checks whether the known RTSP
     * server is listening on its TCP port.  When it is, and the player
     * is not already playing, we connect.  Unknown streams are never
     * probed or connected to.
     */
    private fun startMonitoring() {
        synchronized(monitorLock) {
            if (shouldMonitor) return
            shouldMonitor = true
        }
        monitorThread = Thread { monitorLoop() }
        monitorThread?.start()
    }

    private fun stopMonitoring() {
        synchronized(monitorLock) {
            shouldMonitor = false
        }
        monitorThread?.interrupt()
        monitorThread = null
    }

    private fun monitorLoop() {
        val url = currentStreamUrl ?: return
        while (shouldMonitor) {
            if (!isConnecting && player?.isPlaying != true) {
                if (isStreamAvailable(url)) {
                    Log.i(TAG, "Stream is available — connecting")
                    runOnUiThread { connectToStream(url) }
                    // Give ExoPlayer time to settle before the next check.
                    try {
                        Thread.sleep(MONITOR_INTERVAL_MS)
                    } catch (e: InterruptedException) {
                        break
                    }
                    continue
                }
            }
            try {
                Thread.sleep(MONITOR_INTERVAL_MS)
            } catch (e: InterruptedException) {
                break
            }
        }
    }

    /**
     * Fast TCP reachability check against the RTSP server's port.
     *
     * This avoids the long ExoPlayer timeout: we only hand the URL to
     * ExoPlayer when we know the server is listening, so connection
     * failures are almost instant rather than delayed by a 5-10s timeout.
     */
    private fun isStreamAvailable(url: String): Boolean {
        return try {
            val uri = Uri.parse(url)
            val host = uri.host
            if (host == null) {
                Log.w(TAG, "Stream URL has no host: $url")
                return false
            }
            val port = if (uri.port > 0) uri.port else 554
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), TCP_TIMEOUT_MS)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    // -- Connection -------------------------------------------------------- #

    /**
     * Connect the player to a known RTSP URL.
     *
     * Called from the monitor thread (via [runOnUiThread]) when the stream
     * is detected as available, or directly from [onCreate] if the intent
     * supplies an explicit URL.
     */
    private fun connectToStream(streamUrl: String) {
        val normalizedUrl = streamUrl.trim()
        if (normalizedUrl.isBlank()) return
        if (isConnecting) return
        if (normalizedUrl == currentStreamUrl && player?.isPlaying == true) return

        isConnecting = true
        Log.i(TAG, "Connecting to: $normalizedUrl")
        currentStreamUrl = normalizedUrl

        player?.stop()
        player?.clearMediaItems()

        try {
            val rtspMediaSource = RtspMediaSource.Factory()
                .createMediaSource(MediaItem.fromUri(normalizedUrl))
            player?.setMediaSource(rtspMediaSource)
            player?.prepare()
            player?.playWhenReady = true
            saveLastUsedStreamUrl(normalizedUrl)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create RTSP source", e)
            isConnecting = false
        }
    }

    // -- Preferences ------------------------------------------------------- #

    private fun loadLastUsedStreamUrl(): String? {
        val sharedPrefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return sharedPrefs.getString(KEY_LAST_URL, null)
    }

    private fun saveLastUsedStreamUrl(url: String) {
        val sharedPrefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        sharedPrefs.edit().putString(KEY_LAST_URL, url).apply()
    }

    // -- Companion --------------------------------------------------------- #

    companion object {
        const val EXTRA_STREAM_URL = "com.jinnvall.andrtsp.EXTRA_STREAM_URL"

        /**
         * Default stream for the uncanny eyes renderer on the local network.
         * Override by launching with [EXTRA_STREAM_URL] or setting the
         * intent data URI.
         */
        const val DEFAULT_STREAM_URL = "rtsp://10.0.0.147:8554/eyes"

        private const val TAG = "MainActivity"
        private const val PREFS_NAME = "AndrtspPrefs"
        private const val KEY_LAST_URL = "last_stream_url"
        private const val MONITOR_INTERVAL_MS = 5_000L
        private const val TCP_TIMEOUT_MS = 3_000
    }
}
