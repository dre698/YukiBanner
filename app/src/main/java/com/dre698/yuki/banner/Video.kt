package com.dre698.yuki.banner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.view.TextureView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.io.File
import java.io.FileInputStream
import kotlin.math.abs
import kotlin.math.max

class VideoInfo(val file: File, val width: Int, val height: Int) {
    // Decoding a frame is the slow part, so it only happens when somebody needs it
    val frame: Bitmap? by lazy {
        retrieve(file) { it.getScaledFrameAtTime(-1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 512, 512) }
    }
}

private fun <T> retrieve(file: File, block: (MediaMetadataRetriever) -> T?): T? = runCatching {
    MediaMetadataRetriever().use { r ->
        FileInputStream(file).use { r.setDataSource(it.fd) }
        block(r)
    }
}.getOrNull()

fun videoInfo(file: File): VideoInfo? = retrieve(file) { r ->
    fun meta(key: Int) = r.extractMetadata(key)?.toIntOrNull() ?: 0
    val w = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
    val h = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
    val turned = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0
    if (w <= 0 || h <= 0) null else VideoInfo(file, if (turned) h else w, if (turned) w else h)
}

// Looping video, muted unless sound is on. The player lives only while the view is attached
class BannerVideo(context: Context, private val info: VideoInfo) : TextureView(context) {
    private var player: ExoPlayer? = null
    private var shown = true
    private var zoom = 1f
    private var cropX = .5f
    private var cropY = .5f
    private var volume = 0f

    init {
        isOpaque = false
    }

    fun style(zoom: Float, cropX: Float, cropY: Float, opacity: Int, light: Int, sound: Int) {
        volume = sound / 100f
        applySound()
        this.zoom = zoom
        this.cropX = cropX
        this.cropY = cropY
        alpha = opacity / 100f
        setLayerPaint(Paint().apply {
            val base = if (light > 0) 255 else 0
            if (light != 0) colorFilter = PorterDuffColorFilter(
                Color.argb(abs(light) * 255 / 100, base, base, base), PorterDuff.Mode.SRC_ATOP)
        })
        crop()
    }

    // No audio focus is requested, so music that is already playing keeps going
    private fun applySound() {
        val p = player ?: return
        p.volume = volume
        // the audio track is only decoded when it can be heard
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, volume == 0f)
            .build()
    }

    private fun crop() {
        if (width == 0 || height == 0) return
        val s = max(width / info.width.toFloat(), height / info.height.toFloat()) * zoom
        setTransform(Matrix().apply {
            setScale(info.width * s / width, info.height * s / height)
            postTranslate((width - info.width * s) * cropX, (height - info.height * s) * cropY)
        })
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        player = ExoPlayer.Builder(context).build().also {
            it.repeatMode = Player.REPEAT_MODE_ONE
            it.setMediaItem(MediaItem.fromUri(Uri.fromFile(info.file)))
            it.setVideoTextureView(this)
            it.playWhenReady = shown
            it.prepare()
        }
        applySound()
    }

    override fun onDetachedFromWindow() {
        player?.release()
        player = null
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        crop()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        shown = isVisible
        player?.playWhenReady = isVisible
    }
}
