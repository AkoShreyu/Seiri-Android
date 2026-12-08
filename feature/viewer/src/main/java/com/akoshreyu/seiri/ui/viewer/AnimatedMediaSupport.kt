/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

@file:Suppress("DEPRECATION")

package com.akoshreyu.seiri.ui.viewer

import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.Movie
import android.graphics.drawable.AnimatedImageDrawable
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem as PlaybackItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.compose.ContentFrame
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.viewer.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile

internal data class MotionPhotoRange(
    val startOffset: Long,
    val length: Long,
)

internal sealed interface AnimatedMediaKind {
    data object None : AnimatedMediaKind
    data class Gif(val path: String, val movie: Movie) : AnimatedMediaKind
    data class AnimatedDrawable(val path: String) : AnimatedMediaKind
    data class MotionPhoto(val path: String, val startOffset: Long, val length: Long) : AnimatedMediaKind
}

private val MICRO_VIDEO_REGEX = Regex("""MicroVideoOffset="(\d+)"""")
private val CONTAINER_ITEM_REGEX = Regex("""<Container:Item\b([^>]+)/?>""")
private val MIME_VIDEO_REGEX = Regex("""Mime="video/mp4"""")
private val ITEM_LENGTH_REGEX = Regex("""Length="(\d+)"""")
private const val HEADER_SCAN_BYTES = 65_536

internal fun parseMotionPhotoLength(headerBytes: ByteArray): Long? {
    if (headerBytes.isEmpty()) return null
    val text = headerBytes.toString(Charsets.ISO_8859_1)
    CONTAINER_ITEM_REGEX.findAll(text).forEach { match ->
        val attrs = match.groupValues[1]
        if (MIME_VIDEO_REGEX.containsMatchIn(attrs)) {
            val len = ITEM_LENGTH_REGEX.find(attrs)?.groupValues?.get(1)?.toLongOrNull()
            if (len != null && len > 8L) return len
        }
    }
    val legacyOffset = MICRO_VIDEO_REGEX.find(text)?.groupValues?.get(1)?.toLongOrNull()
    if (legacyOffset != null && legacyOffset > 8L) return legacyOffset
    return null
}

internal fun findMotionPhotoRange(headerBytes: ByteArray, fileLength: Long, tailHeader: ByteArray): MotionPhotoRange? {
    val videoLen = parseMotionPhotoLength(headerBytes) ?: return null
    if (videoLen >= fileLength) return null
    val startOffset = fileLength - videoLen
    if (startOffset <= 0L || !hasMp4FtypBox(tailHeader)) return null
    return MotionPhotoRange(startOffset = startOffset, length = videoLen)
}

internal fun hasMp4FtypBox(bytes: ByteArray): Boolean {
    if (bytes.size < 8) return false
    return bytes[4] == 'f'.code.toByte() &&
        bytes[5] == 't'.code.toByte() &&
        bytes[6] == 'y'.code.toByte() &&
        bytes[7] == 'p'.code.toByte()
}

internal fun hasWebpAnimChunk(bytes: ByteArray): Boolean {
    if (bytes.size < 20) return false
    val isRiff = bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
        bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte()
    val isWebp = bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
        bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
    if (!isRiff || !isWebp) return false
    val text = bytes.toString(Charsets.ISO_8859_1)
    return text.contains("ANIM")
}

internal fun detectAnimatedMedia(path: String, mimeType: String): AnimatedMediaKind {
    val file = File(path)
    if (!file.isFile || !file.canRead()) return AnimatedMediaKind.None
    val lowerMime = mimeType.lowercase()
    val ext = file.extension.lowercase()
    if (lowerMime == "image/gif" || ext == "gif") {
        val movie = Movie.decodeFile(path)
        if (movie != null && movie.duration() > 0 && movie.width() > 0 && movie.height() > 0) {
            return AnimatedMediaKind.Gif(path = path, movie = movie)
        }
        return AnimatedMediaKind.None
    }
    if (lowerMime == "image/webp" || ext == "webp") {
        val header = ByteArray(128)
        val read = runCatching {
            file.inputStream().use { it.read(header) }
        }.getOrDefault(0)
        if (read >= 20 && hasWebpAnimChunk(header.copyOf(read))) {
            return AnimatedMediaKind.AnimatedDrawable(path)
        }
        return AnimatedMediaKind.None
    }
    if (lowerMime == "image/jpeg" || ext == "jpg" || ext == "jpeg" || ext == "heic" || ext == "heif") {
        val len = file.length()
        if (len <= 64L) return AnimatedMediaKind.None
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val headSize = minOf(len.toInt(), HEADER_SCAN_BYTES)
                val head = ByteArray(headSize)
                raf.readFully(head)
                val videoLen = parseMotionPhotoLength(head) ?: return@use AnimatedMediaKind.None
                if (videoLen >= len) return@use AnimatedMediaKind.None
                val startOffset = len - videoLen
                raf.seek(startOffset)
                val tailHead = ByteArray(12)
                raf.readFully(tailHead)
                if (hasMp4FtypBox(tailHead)) {
                    AnimatedMediaKind.MotionPhoto(path = path, startOffset = startOffset, length = videoLen)
                } else {
                    AnimatedMediaKind.None
                }
            }
        }.getOrDefault(AnimatedMediaKind.None)
    }
    return AnimatedMediaKind.None
}

@Composable
internal fun rememberAnimatedMediaController(
    item: MediaItem,
    enabled: Boolean,
    settled: Boolean,
): AnimatedMediaController? {
    val context = LocalContext.current
    var detected by remember(item.id, enabled) { mutableStateOf<AnimatedMediaKind>(AnimatedMediaKind.None) }

    LaunchedEffect(item.id, item.path, item.mimeType, enabled, settled) {
        if (!enabled || item.isVideo || !settled) {
            detected = AnimatedMediaKind.None
            return@LaunchedEffect
        }
        detected = withContext(Dispatchers.IO) {
            detectAnimatedMedia(item.path, item.mimeType)
        }
    }

    return when (val kind = detected) {
        AnimatedMediaKind.None -> null
        is AnimatedMediaKind.Gif -> rememberGifController(kind)
        is AnimatedMediaKind.AnimatedDrawable -> rememberDrawableController(kind.path)
        is AnimatedMediaKind.MotionPhoto -> rememberMotionPhotoController(context, kind)
    }
}

internal sealed interface AnimatedMediaController {
    val playing: Boolean
    val supportsSeek: Boolean
    val positionMs: Long
    val durationMs: Long

    /** A platform view would take pinch and double-tap if it were drawn above the photo. */
    val coversPhoto: Boolean
    fun togglePlay()
    fun seekTo(positionMs: Long)
}

private class GifControllerImpl(
    val movie: Movie,
) : AnimatedMediaController {
    override var playing by mutableStateOf(true)
    override val supportsSeek: Boolean = true
    override val coversPhoto: Boolean = false
    override var positionMs by mutableLongStateOf(0L)
    override val durationMs: Long = movie.duration().coerceAtLeast(1).toLong()

    override fun togglePlay() {
        playing = !playing
    }

    override fun seekTo(positionMs: Long) {
        this.positionMs = positionMs.coerceIn(0L, durationMs)
    }
}

@Composable
private fun rememberGifController(kind: AnimatedMediaKind.Gif): AnimatedMediaController {
    val controller = remember(kind) { GifControllerImpl(kind.movie) }

    LaunchedEffect(controller, controller.playing) {
        if (!controller.playing) return@LaunchedEffect
        var lastNanos = withFrameNanos { it }
        while (isActive && controller.playing) {
            val now = withFrameNanos { it }
            val deltaMs = ((now - lastNanos) / 1_000_000L).coerceAtLeast(0L)
            lastNanos = now
            controller.positionMs = (controller.positionMs + deltaMs) % controller.durationMs
        }
    }

    return controller
}

private class DrawableControllerImpl(
    val path: String,
    initialPlaying: Boolean = true,
) : AnimatedMediaController {
    override var playing by mutableStateOf(initialPlaying)
    override val supportsSeek: Boolean = false
    override val coversPhoto: Boolean = false
    override val positionMs: Long = 0L
    override val durationMs: Long = 0L
    var drawable: AnimatedImageDrawable? by mutableStateOf(null)

    override fun togglePlay() {
        val next = !playing
        playing = next
        drawable?.let { if (next) it.start() else it.stop() }
    }

    override fun seekTo(positionMs: Long) = Unit
}

@Composable
private fun rememberDrawableController(path: String): AnimatedMediaController {
    val controller = remember(path) { DrawableControllerImpl(path) }
    LaunchedEffect(path) {
        val decoded = withContext(Dispatchers.IO) {
            runCatching {
                val source = ImageDecoder.createSource(File(path))
                ImageDecoder.decodeDrawable(source) as? AnimatedImageDrawable
            }.getOrNull()
        }
        controller.drawable = decoded
        if (controller.playing) decoded?.start() else decoded?.stop()
    }
    DisposableEffect(path) {
        onDispose {
            controller.drawable?.stop()
            controller.drawable = null
        }
    }
    return controller
}

private class MotionPhotoControllerImpl(
    val player: ExoPlayer,
    override val supportsSeek: Boolean = true,
    override val coversPhoto: Boolean = true,
) : AnimatedMediaController {
    override var playing by mutableStateOf(true)
    override var positionMs by mutableLongStateOf(0L)
    override var durationMs by mutableLongStateOf(0L)

    fun refresh() {
        playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED
        durationMs = player.duration.coerceAtLeast(0L)
        positionMs = player.currentPosition.coerceAtLeast(0L)
    }

    override fun togglePlay() {
        if (player.playbackState == Player.STATE_ENDED || !player.playWhenReady) {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
            player.playWhenReady = true
        } else {
            player.pause()
        }
        refresh()
    }

    override fun seekTo(positionMs: Long) {
        val target = if (durationMs > 0L) positionMs.coerceIn(0L, durationMs) else positionMs.coerceAtLeast(0L)
        player.seekTo(target)
        this.positionMs = target
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun rememberMotionPhotoController(
    context: Context,
    kind: AnimatedMediaKind.MotionPhoto,
): AnimatedMediaController {
    val player = remember(kind.path, kind.startOffset, kind.length) {
        val sourceFactory = DataSource.Factory {
            FileSliceDataSource(kind.path, kind.startOffset, kind.length)
        }
        val mediaSource = ProgressiveMediaSource.Factory(sourceFactory)
            .createMediaSource(PlaybackItem.fromUri(File(kind.path).toUri()))
        ExoPlayer.Builder(context.applicationContext).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
            volume = 0f
            setMediaSource(mediaSource)
            playWhenReady = true
            prepare()
        }
    }
    val controller = remember(player) { MotionPhotoControllerImpl(player) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                controller.refresh()
            }
        }
        player.addListener(listener)
        controller.refresh()
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(player, controller.playing) {
        while (isActive && controller.playing) {
            controller.refresh()
            delay(80L)
        }
    }
    return controller
}

@OptIn(UnstableApi::class)
@Composable
internal fun AnimatedMediaPageOverlay(
    controller: AnimatedMediaController,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        when (controller) {
            is MotionPhotoControllerImpl -> {
                ContentFrame(
                    player = controller.player,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            }
            is DrawableControllerImpl -> {
                val drawable = controller.drawable
                var frame by remember(drawable) { mutableIntStateOf(0) }
                LaunchedEffect(drawable, controller.playing) {
                    if (drawable == null) return@LaunchedEffect
                    if (controller.playing) drawable.start() else drawable.stop()
                    while (isActive && controller.playing) {
                        withFrameNanos { frame++ }
                    }
                }
                if (drawable != null) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        // Read [frame] so each animation tick redraws the current drawable time.
                        if (frame < 0) return@Canvas
                        val dw = drawable.intrinsicWidth.toFloat().coerceAtLeast(1f)
                        val dh = drawable.intrinsicHeight.toFloat().coerceAtLeast(1f)
                        val scale = minOf(size.width / dw, size.height / dh)
                        val dx = (size.width - dw * scale) / 2f
                        val dy = (size.height - dh * scale) / 2f
                        drawIntoCanvas { canvas ->
                            canvas.nativeCanvas.save()
                            canvas.nativeCanvas.translate(dx, dy)
                            canvas.nativeCanvas.scale(scale, scale)
                            drawable.setBounds(0, 0, dw.toInt(), dh.toInt())
                            drawable.draw(canvas.nativeCanvas)
                            canvas.nativeCanvas.restore()
                        }
                    }
                }
            }
            is GifControllerImpl -> {
                val movieField = controller.movie
                val timeMs = controller.positionMs.toInt()
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val mw = movieField.width().toFloat().coerceAtLeast(1f)
                    val mh = movieField.height().toFloat().coerceAtLeast(1f)
                    val scale = minOf(size.width / mw, size.height / mh)
                    val dx = (size.width - mw * scale) / 2f
                    val dy = (size.height - mh * scale) / 2f
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.save()
                        canvas.nativeCanvas.translate(dx, dy)
                        canvas.nativeCanvas.scale(scale, scale)
                        movieField.setTime(timeMs)
                        movieField.draw(canvas.nativeCanvas, 0f, 0f)
                        canvas.nativeCanvas.restore()
                    }
                }
            }
        }
    }
}

@Composable
internal fun AnimatedMediaControlsBar(
    controller: AnimatedMediaController,
    modifier: Modifier = Modifier,
) {
    val seekLabel = stringResource(R.string.seek)
    var scrubbing by remember(controller) { mutableStateOf(false) }
    var scrubFraction by remember(controller) { mutableFloatStateOf(0f) }
    val durationMs = controller.durationMs
    val positionMs = controller.positionMs
    val liveFraction = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val shownFraction = if (scrubbing) scrubFraction else liveFraction
    val displayedPosition = if (scrubbing && durationMs > 0L) (scrubFraction * durationMs).toLong() else positionMs

    Surface(
        modifier = modifier.padding(horizontal = 16.dp),
        shape = RoundedCornerShape(24.dp),
        color = Color(0xCC1E1E1E),
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp)
                .height(44.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = controller::togglePlay,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = if (controller.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(if (controller.playing) R.string.pause else R.string.play),
                    tint = Color.White,
                )
            }
            if (controller.supportsSeek) {
                Text(
                    text = formatAnimatedClock(displayedPosition),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Slider(
                    value = shownFraction,
                    onValueChange = { next ->
                        scrubbing = true
                        scrubFraction = next
                    },
                    onValueChangeFinished = {
                        if (durationMs > 0L) {
                            controller.seekTo((scrubFraction.coerceIn(0f, 1f) * durationMs).toLong())
                        }
                        scrubbing = false
                    },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color(0xFF9AA0A6),
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .semantics { contentDescription = seekLabel },
                )
                Text(
                    text = formatAnimatedClock(durationMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            } else {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.animated_image_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.padding(end = 12.dp),
                )
            }
        }
    }
}

private fun formatAnimatedClock(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}

@UnstableApi
private class FileSliceDataSource(
    private val filePath: String,
    private val sliceOffset: Long,
    private val sliceLength: Long,
) : BaseDataSource(/* isNetwork = */ false) {
    private var file: RandomAccessFile? = null
    private var uri: Uri? = null
    private var bytesRemaining: Long = 0L
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)
        val raf = RandomAccessFile(filePath, "r")
        file = raf
        val pos = dataSpec.position.coerceIn(0L, sliceLength)
        raf.seek(sliceOffset + pos)
        val available = (sliceLength - pos).coerceAtLeast(0L)
        bytesRemaining = if (dataSpec.length == C.LENGTH_UNSET.toLong()) {
            available
        } else {
            minOf(dataSpec.length, available)
        }
        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
        val toRead = minOf(length.toLong(), bytesRemaining).toInt()
        val read = file?.read(buffer, offset, toRead) ?: -1
        if (read <= 0) return C.RESULT_END_OF_INPUT
        bytesRemaining -= read
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        uri = null
        try {
            file?.close()
        } finally {
            file = null
            if (opened) {
                opened = false
                transferEnded()
            }
        }
    }
}
