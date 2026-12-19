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
 * Stream selection priority:
 *   1. Explicit EXTRA_STREAM_URL launch extra
 *   2. Intent data URI
 *   3. Built-in stream configuration below
 *
 * The built-in URL is deliberately authoritative over stale saved preferences,
 * so rebuilding this app changes the stream target on existing installations.
 */
class MainActivity : ComponentActivity() {

    private var player: ExoPlayer? = null
    private var playerView: PlayerView? = null
    private var currentStreamUrl: String? = null

    private var monitorThread: Thread? = null
    @Volatile private var shouldMonitor = false
    private val monitorLock = Any()

    @Volatile
    private var isConnecting = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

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

        currentStreamUrl = resolveStreamUrl()
        Log.i(TAG, "Configured stream: $currentStreamUrl")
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

    private fun initializePlayer() {
        player = ExoPlayer.Builder(this).build().also { exoPlayer ->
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
            }
        })
    }

    private fun resolveStreamUrl(): String {
        return when {
            intent?.hasExtra(EXTRA_STREAM_URL) == true ->
                intent.getStringExtra(EXTRA_STREAM_URL)?.takeIf { it.isNotBlank() }
                    ?: DEFAULT_STREAM_URL
            !intent?.dataString.isNullOrBlank() ->
                intent.dataString ?: DEFAULT_STREAM_URL
            else -> DEFAULT_STREAM_URL
        }
    }

    private fun startMonitoring() {
        synchronized(monitorLock) {
            if (shouldMonitor) return
            shouldMonitor = true
        }
        monitorThread = Thread { monitorLoop() }.apply { start() }
    }

    private fun stopMonitoring() {
        synchronized(monitorLock) { shouldMonitor = false }
        monitorThread?.interrupt()
        monitorThread = null
    }

    private fun monitorLoop() {
        val url = currentStreamUrl ?: return
        while (shouldMonitor) {
            if (!isConnecting && isStreamAvailable(url)) {
                runOnUiThread {
                    // ExoPlayer must only be accessed from the application (main) thread.
                    if (!isConnecting && player?.isPlaying != true) {
                        Log.i(TAG, "Stream is available; connecting")
                        connectToStream(url)
                    }
                }
            }
            try {
                Thread.sleep(MONITOR_INTERVAL_MS)
            } catch (_: InterruptedException) {
                break
            }
        }
    }

    private fun isStreamAvailable(url: String): Boolean {
        return try {
            val uri = Uri.parse(url)
            val host = uri.host ?: return false
            val port = if (uri.port > 0) uri.port else 554
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), TCP_TIMEOUT_MS)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun connectToStream(streamUrl: String) {
        val normalizedUrl = streamUrl.trim()
        if (normalizedUrl.isBlank() || isConnecting) return
        if (normalizedUrl == currentStreamUrl && player?.isPlaying == true) return

        isConnecting = true
        Log.i(TAG, "Connecting to: $normalizedUrl")
        currentStreamUrl = normalizedUrl

        player?.stop()
        player?.clearMediaItems()

        try {
            val source = RtspMediaSource.Factory()
                .createMediaSource(MediaItem.fromUri(normalizedUrl))
            player?.setMediaSource(source)
            player?.prepare()
            player?.playWhenReady = true
            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(KEY_LAST_URL, normalizedUrl).apply()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create RTSP source", e)
            isConnecting = false
        }
    }

    companion object {
        const val EXTRA_STREAM_URL = "com.jinnvall.andrtsp.EXTRA_STREAM_URL"

        // Built-in target: Silver's public endpoint, reachable from outside its LAN.
        const val DEFAULT_STREAM_URL = "rtsp://76.121.5.80:8554/eyes"

        private const val TAG = "MainActivity"
        private const val PREFS_NAME = "AndrtspPrefs"
        private const val KEY_LAST_URL = "last_stream_url"
        private const val MONITOR_INTERVAL_MS = 5_000L
        private const val TCP_TIMEOUT_MS = 3_000
    }
}
