package app.tube.siphon.ui.shorts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.Player
import app.tube.siphon.R
import app.tube.siphon.SiphonApplication
import app.tube.siphon.extract.SourceException
import app.tube.siphon.extract.VideoDetails
import app.tube.siphon.extract.choosePlayback
import app.tube.siphon.extract.videoUrlOf
import app.tube.siphon.player.LocalPlayer
import app.tube.siphon.player.mediaItemFor
import app.tube.siphon.player.playOrPause
import app.tube.siphon.player.rememberPlaybackState
import app.tube.siphon.ui.components.subscribersText
import app.tube.siphon.ui.components.viewsText
import app.tube.siphon.ui.rememberBroughtBack
import app.tube.siphon.ui.video.VideoSurface
import coil3.compose.AsyncImage

/** Shorts are tall and small; this height is plenty and loads quickly. */
private const val SHORTS_MAX_HEIGHT = 1080

/**
 * Full-screen Shorts: swipe up and down between them. The one on screen plays on a loop; tap to
 * pause or play. Its title, channel (tap to open) and views show at the bottom. Each Short's
 * details load as it comes near, a page ahead; until they have, nothing plays, and one that fails
 * offers to try again. Swiping near the end of [ids] calls [onNearEnd],
 * which may make the list longer. Leaving the viewer stops playback; leaving the app pauses it.
 */
@Composable
fun ShortsViewer(ids: List<String>, start: Int, app: SiphonApplication, onNearEnd: () -> Unit, onBack: () -> Unit, onOpenChannel: (String) -> Unit) {
    val player = LocalPlayer.current
    val playback = rememberPlaybackState(player)
    val pager = rememberPagerState(initialPage = start.coerceIn(0, (ids.size - 1).coerceAtLeast(0))) { ids.size }
    val details = remember { mutableStateMapOf<String, VideoDetails>() }
    val failed = remember { mutableStateMapOf<String, Boolean>() }
    var tries by remember { mutableIntStateOf(0) }

    LaunchedEffect(pager.currentPage, ids.size) { if (pager.currentPage >= ids.size - 5) onNearEnd() }
    // Load the Short on screen and the next one, so swiping on is quick. Runs again if the next
    // one only arrives now, but not each time the list grows, which would restart the loading.
    val hasNext = pager.currentPage < ids.lastIndex
    LaunchedEffect(pager.currentPage, hasNext, tries) {
        for (index in listOf(pager.currentPage, pager.currentPage + 1)) {
            val id = ids.getOrNull(index) ?: continue
            // One that failed is tried again when it's swiped to, not while it's only near.
            if (id in details || (failed[id] == true && index != pager.currentPage)) continue
            failed.remove(id)
            try {
                details[id] = app.source.video(videoUrlOf(id))
            } catch (_: SourceException) {
                failed[id] = true
            }
        }
    }
    // Play the Short that's settled on screen.
    var broughtBack by rememberBroughtBack(app.run)
    val currentId = ids.getOrNull(pager.settledPage)
    val current = currentId?.let { details[it] }
    LaunchedEffect(currentId, current, player) {
        val p = player ?: return@LaunchedEffect
        val id = currentId ?: return@LaunchedEffect
        // Whatever played before goes quiet while this one loads.
        val d = current ?: return@LaunchedEffect p.pause()
        if (p.currentMediaItem?.mediaId == d.video.url) return@LaunchedEffect p.play()
        val plan = choosePlayback(d.streams, d.video.isLive, minOf(app.playerPrefs.maxHeight, SHORTS_MAX_HEIGHT))
        if (plan == null) {
            p.pause()
            failed[id] = true
            return@LaunchedEffect
        }
        p.repeatMode = Player.REPEAT_MODE_ONE
        p.setMediaItem(mediaItemFor(d, plan))
        p.prepare()
        if (!broughtBack) p.play()
        broughtBack = false
    }
    DisposableEffect(player) {
        onDispose {
            // Only a Short is stopped: a link opened from here may have started its video already.
            val playing = player?.currentMediaItem?.mediaId
            if (details.values.any { it.video.url == playing }) {
                player?.stop()
                player?.clearMediaItems()
            }
            player?.repeatMode = Player.REPEAT_MODE_OFF
        }
    }
    // Out of sight a Short would go round and round.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player?.pause() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        VerticalPager(state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1) { page ->
            val id = ids[page]
            val d = details[id]
            val onScreen = page == pager.settledPage && player != null && d != null && playback.item?.mediaId == d.video.url
            Box(
                Modifier.fillMaxSize().pointerInput(player) {
                    detectTapGestures(onTap = { player?.playOrPause() })
                },
            ) {
                if (onScreen) {
                    VideoSurface(player!!, playback.isActive, Modifier.fillMaxSize())
                } else {
                    AsyncImage(
                        model = d?.video?.thumbnailUrl ?: "https://i.ytimg.com/vi/$id/hq720.jpg",
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                when {
                    failed[id] == true -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.play_failed), color = Color.White)
                        Button(
                            onClick = {
                                // Asked for afresh, not from what was kept.
                                app.source.forget(videoUrlOf(id))
                                details.remove(id)
                                failed.remove(id)
                                tries++
                            },
                            modifier = Modifier.padding(top = 8.dp),
                        ) { Text(stringResource(R.string.try_again)) }
                    }
                    d == null || (onScreen && playback.isBuffering) -> LoadingIndicator(Modifier.align(Alignment.Center), color = Color.White)
                    onScreen && !playback.playWhenReady -> Icon(
                        Icons.Rounded.PlayArrow,
                        stringResource(R.string.play),
                        tint = Color.White,
                        modifier = Modifier.align(Alignment.Center).size(72.dp),
                    )
                }
                if (d != null) {
                    Column(
                        Modifier.align(Alignment.BottomStart).fillMaxWidth()
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f))))
                            .navigationBarsPadding()
                            .padding(16.dp),
                    ) {
                        val channelUrl = d.video.channelUrl
                        Text(
                            listOfNotNull(d.video.channelName, subscribersText(d.channelSubscriberCount)).joinToString(" · "),
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            modifier = Modifier.clickable(enabled = channelUrl != null) { channelUrl?.let(onOpenChannel) },
                        )
                        Text(d.video.title, style = MaterialTheme.typography.bodyMedium, color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        viewsText(d.video.viewCount)?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f)) }
                    }
                }
            }
        }
        IconButton(onClick = onBack, modifier = Modifier.statusBarsPadding().padding(4.dp)) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), tint = Color.White)
        }
    }
}
