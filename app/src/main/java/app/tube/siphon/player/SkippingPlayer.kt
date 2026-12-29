@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package app.tube.siphon.player

import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.Player
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/**
 * The player as the notification, lock screen, headphones and watches see it: [wrapped] with a
 * Next button, and a Previous button that can go back a video, as in Pluck. They need this
 * because the player only ever holds one video, so by itself it has nothing to skip to; what
 * comes next or before is worked out by [skipper].
 *
 * Previous starts the video again, or goes to the one before if it's pressed in the first few
 * seconds and there is one. Shorts have no Next, since their own viewer moves between them.
 */
class SkippingPlayer(private val wrapped: Player, private val skipper: VideoSkipper) : ForwardingSimpleBasePlayer(wrapped) {
    override fun getState(): State {
        val state = super.getState()
        // Only the Shorts viewer repeats what's playing.
        if (wrapped.currentMediaItem == null || wrapped.repeatMode == Player.REPEAT_MODE_ONE) return state
        val commands = state.availableCommands.buildUpon().add(Player.COMMAND_SEEK_TO_NEXT).build()
        return state.buildUpon().setAvailableCommands(commands).build()
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        val shorts = wrapped.repeatMode == Player.REPEAT_MODE_ONE
        val handled = when (seekCommand) {
            Player.COMMAND_SEEK_TO_NEXT -> !shorts && skipper.next(wrapped)
            Player.COMMAND_SEEK_TO_PREVIOUS ->
                !shorts && wrapped.currentPosition <= wrapped.maxSeekToPreviousPosition && skipper.previous(wrapped)
            else -> false
        }
        return if (handled) Futures.immediateVoidFuture() else super.handleSeek(mediaItemIndex, positionMs, seekCommand)
    }
}
