package com.example.ui.components

import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.TvOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.local.DisplaySettings
import com.example.data.local.MediaItemEntity
import com.example.data.local.MediaType
import com.example.ui.theme.CinemaBlack
import com.example.ui.theme.EmeraldLiveDot
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SignagePlayerBox(
    media: List<MediaItemEntity>,
    settings: DisplaySettings,
    isMuted: Boolean,
    isPaused: Boolean = false,
    isPreviewMode: Boolean = false,
    currentIndex: Int? = null,
    onIndexChange: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var isScreenResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isScreenResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val effectivePaused = isPaused || !isScreenResumed

    var internalIndex by remember { mutableIntStateOf(0) }
    val activeIndex = (currentIndex ?: internalIndex).let { idx ->
        if (media.isEmpty()) 0 else idx.coerceIn(0, media.lastIndex)
    }

    val setIndex: (Int) -> Unit = { newIdx ->
        val safeIdx = if (media.isEmpty()) 0 else ((newIdx % media.size) + media.size) % media.size
        if (onIndexChange != null) {
            onIndexChange(safeIdx)
        } else {
            internalIndex = safeIdx
        }
    }

    val currentItem = media.getOrNull(activeIndex)
    val latestMediaSize by rememberUpdatedState(media.size)
    val latestActiveIndex by rememberUpdatedState(activeIndex)
    val hasAnyVideo = remember(media) { media.any { it.mediaType == MediaType.VIDEO } }

    LaunchedEffect(
        currentItem?.id,
        currentItem?.mediaType,
        activeIndex,
        settings.imageDurationSeconds,
        effectivePaused,
        media.size,
    ) {
        if (currentItem != null && currentItem.mediaType == MediaType.IMAGE && !effectivePaused) {
            val durationMs = settings.imageDurationSeconds.coerceAtLeast(3) * 1000L
            delay(durationMs)
            if (latestMediaSize > 1) {
                setIndex((latestActiveIndex + 1) % latestMediaSize)
            }
        }
    }

    Box(
        modifier = modifier.background(CinemaBlack),
    ) {
        if (hasAnyVideo) {
            SignageVideoLayer(
                currentItem = currentItem,
                isMuted = isMuted,
                effectivePaused = effectivePaused,
                mediaSize = media.size,
                activeIndex = activeIndex,
                onAdvanceIndex = setIndex,
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (currentItem == null) {
            EmptySignageStandby(isPreviewMode = isPreviewMode)
        } else if (currentItem.mediaType != MediaType.VIDEO) {
            AnimatedContent(
                targetState = currentItem,
                contentKey = { it.id },
                transitionSpec = {
                    fadeIn(animationSpec = tween(750)) togetherWith fadeOut(animationSpec = tween(750))
                },
                label = "signage_slide_transition",
                modifier = Modifier.fillMaxSize(),
            ) { item ->
                KenBurnsImageSlide(
                    item = item,
                    enableKenBurns = settings.enableKenBurns,
                    durationSeconds = settings.imageDurationSeconds,
                    isPaused = effectivePaused,
                )
            }
        }

        val logoPath = settings.logoPath
        if (!logoPath.isNullOrBlank()) {
            val logoSize: Dp = if (isPreviewMode) 34.dp else 64.dp
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(if (isPreviewMode) 10.dp else 20.dp),
            ) {
                AsyncImage(
                    model = logoPath,
                    contentDescription = stringResource(R.string.logo_branding_label),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(logoSize)
                        .clip(CircleShape),
                )
            }
        } else if (!isPreviewMode) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color.Black.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(20.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_layartv_fg_1797443726989),
                        contentDescription = stringResource(R.string.app_name),
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(6.dp)),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = settings.screenName,
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }

        if (settings.showClock) {
            DigitalClockOverlay(
                compact = isPreviewMode,
                isActive = isScreenResumed,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(if (isPreviewMode) 10.dp else 20.dp),
            )
        }

        if (isPreviewMode && currentItem?.mediaType == MediaType.VIDEO && isMuted && !effectivePaused) {
            MutedAudioIndicator(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
            )
        }
    }
}

@Composable
private fun SignageVideoLayer(
    currentItem: MediaItemEntity?,
    isMuted: Boolean,
    effectivePaused: Boolean,
    mediaSize: Int,
    activeIndex: Int,
    onAdvanceIndex: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val latestMediaSize by rememberUpdatedState(mediaSize)
    val latestActiveIndex by rememberUpdatedState(activeIndex)
    val latestEffectivePaused by rememberUpdatedState(effectivePaused)
    var consecutiveErrorCount by remember { mutableIntStateOf(0) }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    consecutiveErrorCount = 0
                } else if (playbackState == Player.STATE_ENDED && latestMediaSize > 0) {
                    if (latestMediaSize == 1) {
                        exoPlayer.seekTo(0)
                        exoPlayer.playWhenReady = !latestEffectivePaused
                    } else {
                        onAdvanceIndex((latestActiveIndex + 1) % latestMediaSize)
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                consecutiveErrorCount += 1
                if (latestMediaSize > 1 && consecutiveErrorCount < latestMediaSize) {
                    onAdvanceIndex((latestActiveIndex + 1) % latestMediaSize)
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(isMuted) {
        exoPlayer.volume = if (isMuted) 0f else 1f
    }

    LaunchedEffect(mediaSize) {
        consecutiveErrorCount = 0
    }

    LaunchedEffect(currentItem?.id, currentItem?.fileUri, currentItem?.mediaType, effectivePaused) {
        if (currentItem?.mediaType == MediaType.VIDEO) {
            val targetUri = Uri.parse(currentItem.fileUri)
            val currentMediaUri = exoPlayer.currentMediaItem?.localConfiguration?.uri
            if (currentMediaUri != targetUri) {
                exoPlayer.setMediaItem(MediaItem.fromUri(targetUri))
                exoPlayer.prepare()
            }
            exoPlayer.playWhenReady = !effectivePaused
        } else {
            consecutiveErrorCount = 0
            exoPlayer.playWhenReady = false
            if (exoPlayer.playbackState != Player.STATE_IDLE) {
                exoPlayer.stop()
            }
        }
    }

    if (currentItem?.mediaType == MediaType.VIDEO) {
        // Single persistent PlayerView avoids dual Surface attachment flicker across consecutive videos
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setBackgroundColor(AndroidColor.BLACK)
                    player = exoPlayer
                }
            },
            update = { playerView ->
                if (playerView.player !== exoPlayer) {
                    playerView.player = exoPlayer
                }
            },
            onRelease = { playerView ->
                playerView.player = null
            },
            modifier = modifier,
        )
    }
}

@Composable
private fun KenBurnsImageSlide(
    item: MediaItemEntity,
    enableKenBurns: Boolean,
    durationSeconds: Int,
    isPaused: Boolean,
) {
    val context = LocalContext.current
    val scale = remember(item.id, enableKenBurns) { Animatable(1.0f) }

    LaunchedEffect(item.id) {
        scale.snapTo(1.0f)
    }

    LaunchedEffect(item.id, enableKenBurns, durationSeconds, isPaused) {
        if (enableKenBurns && !isPaused) {
            val targetScale = 1.16f
            val remainingFraction = ((targetScale - scale.value) / (targetScale - 1.0f)).coerceIn(0f, 1f)
            val remainingMs = (durationSeconds.coerceAtLeast(3) * 1000f * remainingFraction)
                .toInt()
                .coerceAtLeast(1)
            if (remainingFraction > 0f) {
                scale.animateTo(
                    targetValue = targetScale,
                    animationSpec = tween(
                        durationMillis = remainingMs,
                        easing = LinearEasing,
                    ),
                )
            }
        } else if (!enableKenBurns) {
            scale.snapTo(1.0f)
        }
    }

    val imageRequest = remember(item.fileUri, context) {
        ImageRequest.Builder(context)
            .data(item.fileUri)
            .crossfade(false)
            .build()
    }

    AsyncImage(
        model = imageRequest,
        contentDescription = item.title,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            },
    )
}

@Composable
private fun DigitalClockOverlay(
    compact: Boolean,
    isActive: Boolean,
    modifier: Modifier = Modifier,
) {
    var timeText by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf("") }

    LaunchedEffect(isActive) {
        val localeId = Locale.forLanguageTag("id-ID")
        val timeFmt = SimpleDateFormat("HH:mm", localeId)
        val dateFmt = SimpleDateFormat("EEEE, d MMM yyyy", localeId)
        val now = Date()
        timeText = timeFmt.format(now)
        dateText = dateFmt.format(now).uppercase(localeId)
        while (isActive) {
            delay(1_000L)
            val tick = Date()
            timeText = timeFmt.format(tick)
            dateText = dateFmt.format(tick).uppercase(localeId)
        }
    }

    Surface(
        shape = RoundedCornerShape(if (compact) 10.dp else 16.dp),
        color = Color.Black.copy(alpha = 0.82f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
        modifier = modifier,
    ) {
        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier.padding(
                horizontal = if (compact) 10.dp else 18.dp,
                vertical = if (compact) 6.dp else 10.dp,
            ),
        ) {
            Text(
                text = timeText,
                color = Color.White,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = if (compact) 16.sp else 34.sp,
                lineHeight = if (compact) 18.sp else 38.sp,
            )
            Text(
                text = dateText,
                color = Color.White.copy(alpha = 0.90f),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = if (compact) 8.sp else 11.sp,
                    letterSpacing = 0.4.sp,
                ),
            )
        }
    }
}

@Composable
private fun MutedAudioIndicator(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color.Black.copy(alpha = 0.82f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(EmeraldLiveDot),
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.VolumeOff,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = stringResource(R.string.audio_playing_muted),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            )
        }
    }
}

@Composable
private fun EmptySignageStandby(isPreviewMode: Boolean) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.TvOff,
            contentDescription = stringResource(R.string.no_active_playlist),
            tint = Color.White.copy(alpha = 0.82f),
            modifier = Modifier.size(if (isPreviewMode) 36.dp else 56.dp),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.no_active_playlist),
            color = Color.White.copy(alpha = 0.92f),
            style = if (isPreviewMode) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        if (!isPreviewMode) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.no_active_playlist_hint),
                color = Color.White.copy(alpha = 0.82f),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }
    }
}
