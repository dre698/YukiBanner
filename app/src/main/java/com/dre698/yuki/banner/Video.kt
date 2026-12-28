package com.dre698.yuki.banner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.SurfaceTexture
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import java.io.File
import java.io.FileInputStream
import kotlin.math.abs
import kotlin.math.max

class VideoInfo(val file: File, val width: Int, val height: Int, val frame: Bitmap?)

fun videoInfo(file: File): VideoInfo? = runCatching {
    MediaMetadataRetriever().use { r ->
        FileInputStream(file).use { r.setDataSource(it.fd) }
        fun meta(key: Int) = r.extractMetadata(key)?.toIntOrNull() ?: 0
        val w = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
        val h = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
        val turned = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0
        if (w <= 0 || h <= 0) null
        else VideoInfo(file, if (turned) h else w, if (turned) w else h, r.frameAtTime)
    }
}.getOrNull()

// Muted loop. The surface owns the player, so detaching the view releases it
class BannerVideo(context: Context, private val info: VideoInfo) : TextureView(context), TextureView.SurfaceTextureListener {
    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var ready = false
    private var shown = true
    private var zoom = 1f
    private var cropX = .5f
    private var cropY = .5f

    init {
        isOpaque = false
        surfaceTextureListener = this
    }

    fun style(zoom: Float, cropX: Float, cropY: Float, opacity: Int, light: Int) {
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

    private fun crop() {
        if (width == 0 || height == 0) return
        val s = max(width / info.width.toFloat(), height / info.height.toFloat()) * zoom
        setTransform(Matrix().apply {
            setScale(info.width * s / width, info.height * s / height)
            postTranslate((width - info.width * s) * cropX, (height - info.height * s) * cropY)
        })
        invalidate()
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, w: Int, h: Int) {
        crop()
        val target = Surface(texture).also { surface = it }
        player = runCatching {
            MediaPlayer().apply {
                FileInputStream(info.file).use { setDataSource(it.fd) }
                setSurface(target)
                setVolume(0f, 0f)
                isLooping = true
                setOnPreparedListener {
                    ready = true
                    if (shown) it.start()
                }
                prepareAsync()
            }
        }.getOrNull()
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, w: Int, h: Int) = crop()

    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) {}

    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        ready = false
        player?.release()
        player = null
        surface?.release()
        surface = null
        return true
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        shown = isVisible
        if (ready) player?.let { if (isVisible) it.start() else it.pause() }
    }
}
