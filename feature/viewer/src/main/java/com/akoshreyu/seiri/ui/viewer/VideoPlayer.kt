/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.viewer

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.annotation.OptIn
import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.PlaybackParameters
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.net.toUri
import androidx.core.util.Consumer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem as PlaybackItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.ContentFrame
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.ui.LocalNavAnimatedVisibilityScope
import com.akoshreyu.seiri.viewer.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private const val PIP_CONTROL = "com.akoshreyu.seiri.PIP_PLAY_PAUSE"

/** Platform picture-in-picture window is limited to about 0.42–2.39. */
private const val PIP_MAX_NUMERATOR = 239
private const val PIP_MAX_DENOMINATOR = 100

/** True only when the pager has settled on a video page. */
internal fun shouldPlay(item: MediaItem, pageSettled: Boolean): Boolean =
    pageSettled && item.isVideo

/** True only while that settled page is a video and playback is running. */
internal fun pipAutoEnter(item: MediaItem, pageSettled: Boolean, isPlaying: Boolean): Boolean =
    shouldPlay(item, pageSettled) && isPlaying

/** Home leaves the activity stopped. PiP stays visible, so playback continues. */
internal fun pauseOnStop(inPip: Boolean): Boolean = !inPip

/** Width over height, reduced, or null when either side is 0. Clamped to 100:239–239:100. */
internal fun pipAspect(width: Int, height: Int): PipAspect? {
    if (width <= 0 || height <= 0) return null
    if (width.toLong() * PIP_MAX_DENOMINATOR > PIP_MAX_NUMERATOR.toLong() * height) {
        return PipAspect(PIP_MAX_NUMERATOR, PIP_MAX_DENOMINATOR)
    }
    if (width.toLong() * PIP_MAX_NUMERATOR < PIP_MAX_DENOMINATOR.toLong() * height) {
        return PipAspect(PIP_MAX_DENOMINATOR, PIP_MAX_NUMERATOR)
    }
    val divisor = gcd(width, height)
    return PipAspect(width / divisor, height / divisor)
}

internal data class PipAspect(val numerator: Int, val denominator: Int)

/** Transport hides after this long while a video is playing. Shreyas: 5 s. */
internal const val VIDEO_CONTROLS_HIDE_MS = 5_000L

internal const val SEEK_DELTA_MS = 5_000L
internal const val SEEK_OVERLAY_MS = 650L
internal const val SEEK_LEFT_FRACTION = 0.33333334f
internal const val SEEK_RIGHT_FRACTION = 0.6666666f

internal val PLAYBACK_SPEEDS = floatArrayOf(0.25f, 0.5f, 1f, 1.5f, 2f)
internal const val PLAYBACK_PITCH = 1f

internal enum class VideoSeekSide { Rewind, None, Forward }

/** Left third rewinds, right third advances, middle does not seek. */
internal fun videoSeekSide(xPx: Float, widthPx: Float): VideoSeekSide {
    if (widthPx <= 0f) return VideoSeekSide.None
    return when {
        xPx <= widthPx * SEEK_LEFT_FRACTION -> VideoSeekSide.Rewind
        xPx >= widthPx * SEEK_RIGHT_FRACTION -> VideoSeekSide.Forward
        else -> VideoSeekSide.None
    }
}

/** "-5s" on the left third, "+5s" on the right. The middle does not seek. */
internal fun seekOverlayText(side: VideoSeekSide, seconds: Int): String? = when (side) {
    VideoSeekSide.Rewind -> "-${seconds}s"
    VideoSeekSide.Forward -> "+${seconds}s"
    VideoSeekSide.None -> null
}

/** Seek delta clamped to the clip. */
internal fun clampedSeek(positionMs: Long, durationMs: Long, deltaMs: Long): Long {
    val end = durationMs.coerceAtLeast(0L)
    return (positionMs + deltaMs).coerceIn(0L, end)
}

internal fun speedLabel(speed: Float): String = when (speed) {
    0.25f -> "0.25X"
    0.5f -> "0.5X"
    1f -> "1X"
    1.5f -> "1.5X"
    2f -> "2X"
    else -> speed.toString()
}

/** Playback position as `m:ss`, or `h:mm:ss` once an hour is reached. */
internal fun formatClock(positionMs: Long): String {
    val totalSeconds = (positionMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

/**
 * Plays only a settled video. A photo page pauses and drops the item. A swipe pauses
 * without dropping it, so settling back on the same video resumes.
 */
@OptIn(UnstableApi::class)
internal fun syncPlayback(player: Player, item: MediaItem, pageSettled: Boolean) {
    if (shouldPlay(item, pageSettled)) {
        val uri = item.contentUri.toUri()
        val loaded = player.currentMediaItem?.localConfiguration?.uri
        if (loaded != uri) {
            player.setMediaItem(PlaybackItem.fromUri(uri))
            player.prepare()
        }
        player.playWhenReady = true
    } else if (pageSettled) {
        player.pause()
        player.clearMediaItems()
    } else {
        player.pause()
    }
}

/** Application context. Released when the viewer leaves; not on stop, so PiP can keep it. */
@Composable
internal fun rememberViewerPlayer(): Player {
    val appContext = LocalContext.current.applicationContext
    val player = remember(appContext) {
        ExoPlayer.Builder(appContext).build()
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    return player
}

@Composable
internal fun BindViewerPlayback(
    player: Player,
    item: MediaItem,
    pageSettled: Boolean,
    isMuted: Boolean = false,
) {
    LaunchedEffect(player, isMuted) {
        player.volume = if (isMuted) 0f else 1f
    }
    LaunchedEffect(item.id, item.contentUri, item.isVideo, pageSettled) {
        syncPlayback(player, item, pageSettled)
    }
}

/**
 * Auto-enters only for a playing settled video. One play/pause action, registered here
 * rather than in the manifest. Returns whether the activity is currently in PiP.
 */
@Composable
internal fun rememberViewerPictureInPicture(
    player: Player,
    item: MediaItem,
    pageSettled: Boolean,
): Boolean {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var inPip by remember { mutableStateOf(activity?.isInPictureInPictureMode == true) }
    if (activity == null) return inPip

    var playing by remember(player) { mutableStateOf(player.isPlaying) }
    var decodedWidth by remember(player) { mutableIntStateOf(player.videoSize.width) }
    var decodedHeight by remember(player) { mutableIntStateOf(player.videoSize.height) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                playing = player.isPlaying
                decodedWidth = player.videoSize.width
                decodedHeight = player.videoSize.height
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    val aspect = pipAspect(item.width, item.height) ?: pipAspect(decodedWidth, decodedHeight)
    val autoEnter = pipAutoEnter(item, pageSettled, playing)
    val playLabel = stringResource(R.string.play)
    val pauseLabel = stringResource(R.string.pause)
    val control = remember(activity) {
        PendingIntent.getBroadcast(
            activity,
            0,
            Intent(PIP_CONTROL).setPackage(activity.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
    LaunchedEffect(activity, autoEnter, aspect, playing, playLabel, pauseLabel) {
        activity.applyPipParams(
            pipParams(activity, autoEnter, aspect, playing, playLabel, pauseLabel, control),
        )
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(activity, player, lifecycle) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == PIP_CONTROL) togglePlay(player)
            }
        }
        activity.registerReceiver(receiver, IntentFilter(PIP_CONTROL), Context.RECEIVER_NOT_EXPORTED)
        val modeListener = Consumer<PictureInPictureModeChangedInfo> { info ->
            inPip = info.isInPictureInPictureMode
        }
        activity.addOnPictureInPictureModeChangedListener(modeListener)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && pauseOnStop(activity.isInPictureInPictureMode)) {
                player.pause()
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            activity.removeOnPictureInPictureModeChangedListener(modeListener)
            activity.unregisterReceiver(receiver)
            activity.applyPipParams(PictureInPictureParams.Builder().setAutoEnterEnabled(false).build())
        }
    }
    return inPip
}

@OptIn(UnstableApi::class)
@Composable
internal fun VideoPage(
    item: MediaItem,
    player: Player?,
    shareKey: String?,
    onToggleChrome: () -> Unit,
    showControls: Boolean,
    modifier: Modifier = Modifier,
    thumbnail: @Composable (MediaItem, Modifier, String?) -> Unit,
) {
    // Pop target, not isRunning: the enter transition must keep the surface so the
    // first frame can land. SurfaceView does not draw in the shared-element overlay.
    val popping = LocalNavAnimatedVisibilityScope.current
        ?.transition
        ?.targetState == EnterExitState.PostExit
    val bakePose = LocalBakeDismissPose.current
    Box(modifier.background(Color.Black)) {
        thumbnail(item, Modifier.fillMaxSize(), shareKey)
        if (!popping && !bakePose) {
            // Stays composed for the settled video page, shutter included. Removing it
            // while the player prepares means the first frame never arrives.
            ContentFrame(
                player = player,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
        }
        var skipSide by remember { mutableStateOf<VideoSeekSide?>(null) }
        LaunchedEffect(skipSide) {
            if (skipSide == null) return@LaunchedEffect
            delay(SEEK_OVERLAY_MS)
            skipSide = null
        }
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(player) {
                    detectTapGestures(
                        onTap = { onToggleChrome() },
                        onDoubleTap = { offset ->
                            val side = videoSeekSide(offset.x, size.width.toFloat())
                            val active = player
                            if (side == VideoSeekSide.None || active == null) {
                                onToggleChrome()
                                return@detectTapGestures
                            }
                            val duration = active.duration.let { if (it < 0L) 0L else it }
                            val delta = if (side == VideoSeekSide.Rewind) -SEEK_DELTA_MS else SEEK_DELTA_MS
                            active.seekTo(clampedSeek(active.currentPosition, duration, delta))
                            skipSide = side
                        },
                    )
                },
        )
        if (showControls && player != null) {
            CenterTransport(player, Modifier.align(Alignment.Center))
        }
        val overlay = seekOverlayText(skipSide ?: VideoSeekSide.None, (SEEK_DELTA_MS / 1000L).toInt())
        if (overlay != null && skipSide != null) {
            val rewind = skipSide == VideoSeekSide.Rewind
            Text(
                text = overlay,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(if (rewind) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 32.dp),
            )
        }
    }
}

/** Hides video chrome after [VIDEO_CONTROLS_HIDE_MS] while playback is running. */
@Composable
internal fun VideoChromeAutoHide(enabled: Boolean, onHide: () -> Unit) {
    LaunchedEffect(enabled) {
        if (!enabled) return@LaunchedEffect
        delay(VIDEO_CONTROLS_HIDE_MS)
        onHide()
    }
}

@Composable
internal fun rememberPlaying(player: Player): Boolean {
    var playing by remember(player) { mutableStateOf(player.isPlaying) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }
        }
        player.addListener(listener)
        playing = player.isPlaying
        onDispose { player.removeListener(listener) }
    }
    return playing
}

/** True once the current item has reached the end. Starting another item clears it. */
@Composable
internal fun rememberPlaybackEnded(player: Player): Boolean {
    var ended by remember(player) { mutableStateOf(player.playbackState == Player.STATE_ENDED) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                ended = playbackState == Player.STATE_ENDED
            }
        }
        player.addListener(listener)
        ended = player.playbackState == Player.STATE_ENDED
        onDispose { player.removeListener(listener) }
    }
    return ended
}

@Composable
private fun CenterTransport(player: Player, modifier: Modifier = Modifier) {
    var showPause by remember(player) { mutableStateOf(false) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                showPause = player.playWhenReady && player.playbackState != Player.STATE_ENDED
            }
        }
        player.addListener(listener)
        showPause = player.playWhenReady && player.playbackState != Player.STATE_ENDED
        onDispose { player.removeListener(listener) }
    }
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(Color(0x89000000))
            .clickable(onClick = { togglePlay(player) }),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (showPause) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = stringResource(if (showPause) R.string.pause else R.string.play),
            tint = Color.White,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
internal fun VideoControls(
    player: Player,
    modifier: Modifier = Modifier,
    isMuted: Boolean = false,
    onToggleMute: (Boolean) -> Unit = {},
) {
    var showPause by remember(player) { mutableStateOf(false) }
    var positionMs by remember(player) { mutableLongStateOf(0L) }
    var durationMs by remember(player) { mutableLongStateOf(0L) }
    var fraction by remember(player) { mutableFloatStateOf(0f) }
    var scrubbing by remember(player) { mutableStateOf(false) }
    fun pull() {
        showPause = player.playWhenReady && player.playbackState != Player.STATE_ENDED
        val duration = player.duration
        durationMs = if (duration < 0L) 0L else duration
        if (!scrubbing) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
            fraction = if (durationMs <= 0L) {
                0f
            } else {
                (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            }
        }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) = pull()
        }
        player.addListener(listener)
        pull()
        onDispose { player.removeListener(listener) }
    }
    LaunchedEffect(player, showPause) {
        while (isActive && showPause) {
            pull()
            delay(200)
        }
    }
    var speed by remember(player) { mutableFloatStateOf(player.playbackParameters.speed) }
    var speedOpen by remember(player) { mutableStateOf(false) }
    val seekLabel = stringResource(R.string.seek)
    val clock = MaterialTheme.typography.labelLarge.copy(
        color = Color.White,
        fontFeatureSettings = "tnum",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x80000000))))
            .padding(start = 8.dp, end = 4.dp)
            .height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = formatClock(positionMs),
            style = clock,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Slider(
            value = fraction,
            onValueChange = { next ->
                scrubbing = true
                fraction = next
                if (durationMs > 0L) positionMs = (next * durationMs.toFloat()).toLong()
            },
            onValueChangeFinished = {
                val duration = player.duration
                if (duration > 0L) {
                    player.seekTo((fraction.coerceIn(0f, 1f) * duration.toFloat()).toLong())
                }
                scrubbing = false
                pull()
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
            text = formatClock(durationMs),
            style = clock,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        val speedDescription = stringResource(R.string.playback_speed)
        Box {
            TextButton(
                onClick = { speedOpen = true },
                modifier = Modifier.semantics { contentDescription = speedDescription },
            ) {
                Text(speedLabel(speed), color = Color.White)
            }
            DropdownMenu(expanded = speedOpen, onDismissRequest = { speedOpen = false }) {
                PLAYBACK_SPEEDS.forEach { rate ->
                    DropdownMenuItem(
                        text = { Text(speedLabel(rate)) },
                        onClick = {
                            speed = rate
                            speedOpen = false
                            player.playbackParameters = PlaybackParameters(rate, PLAYBACK_PITCH)
                        },
                    )
                }
            }
        }
        IconButton(
            onClick = {
                val nextMuted = !isMuted
                player.volume = if (nextMuted) 0f else 1f
                onToggleMute(nextMuted)
            },
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = stringResource(if (isMuted) R.string.unmute else R.string.mute),
                tint = Color.White,
            )
        }
    }
}

private fun Context.findActivity(): ComponentActivity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is ComponentActivity) return current
        if (current.baseContext === current) return null
        current = current.baseContext
    }
    return null
}

private fun ComponentActivity.applyPipParams(params: PictureInPictureParams) {
    try {
        setPictureInPictureParams(params)
    } catch (_: IllegalStateException) {
        // Host has not declared supportsPictureInPicture. Screenshot tests use one.
    }
}

private fun pipParams(
    context: Context,
    autoEnter: Boolean,
    aspect: PipAspect?,
    playing: Boolean,
    playLabel: String,
    pauseLabel: String,
    control: PendingIntent,
): PictureInPictureParams {
    val label = if (playing) pauseLabel else playLabel
    val icon = Icon.createWithResource(
        context,
        if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
    )
    val builder = PictureInPictureParams.Builder()
        .setAutoEnterEnabled(autoEnter)
        .setActions(listOf(RemoteAction(icon, label, label, control)))
    if (aspect != null) {
        builder.setAspectRatio(Rational(aspect.numerator, aspect.denominator))
    }
    return builder.build()
}

private fun gcd(a: Int, b: Int): Int {
    var x = a
    var y = b
    while (y != 0) {
        val remainder = x % y
        x = y
        y = remainder
    }
    return x.coerceAtLeast(1)
}

private fun togglePlay(player: Player) {
    if (player.playbackState == Player.STATE_ENDED || !player.playWhenReady) {
        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
        player.playWhenReady = true
    } else {
        player.pause()
    }
}
