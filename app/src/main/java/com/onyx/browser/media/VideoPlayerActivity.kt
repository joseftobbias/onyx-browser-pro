package com.onyx.browser.media

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.onyx.browser.R
import java.io.File

class VideoPlayerActivity : AppCompatActivity() {

    companion object {
        private const val EXTRA_FILE_PATH = "extra_file_path"
        private const val EXTRA_TITLE = "extra_title"

        fun start(context: Context, filePath: String, title: String) {
            context.startActivity(
                Intent(context, VideoPlayerActivity::class.java).apply {
                    putExtra(EXTRA_FILE_PATH, filePath)
                    putExtra(EXTRA_TITLE, title)
                }
            )
        }
    }

    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val filePath = intent.getStringExtra(EXTRA_FILE_PATH).orEmpty()
        if (filePath.isBlank()) {
            finish()
            return
        }

        playerView = PlayerView(this).apply {
            layoutParams = android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT
            )
            useController = true
            controllerAutoShow = true
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
        }
        setContentView(playerView)

        val file = File(filePath)
        val mediaUri = when {
            filePath.startsWith("content://", ignoreCase = true) -> Uri.parse(filePath)
            filePath.startsWith("file://", ignoreCase = true) -> Uri.parse(filePath)
            file.exists() -> runCatching {
                FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            }.getOrElse { Uri.fromFile(file) }
            else -> Uri.fromFile(file)
        }

        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this))
            .build()
            .also { exo ->
                playerView.player = exo
                exo.setMediaItem(MediaItem.fromUri(mediaUri))
                exo.prepare()
                exo.playWhenReady = true
                exo.addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        android.widget.Toast.makeText(
                            this@VideoPlayerActivity,
                            getString(R.string.video_player_error, error.errorCodeName),
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                })
            }

        // Immersive viewing: hide system bars, reveal with swipe
        WindowInsetsControllerCompat(window, playerView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onResume() {
        super.onResume()
        player?.play()
    }

    override fun onPause() {
        super.onPause()
        player?.pause()
    }

    override fun onDestroy() {
        playerView.player = null
        player?.release()
        player = null
        super.onDestroy()
    }
}
