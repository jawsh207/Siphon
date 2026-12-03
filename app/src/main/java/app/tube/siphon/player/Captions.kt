package app.tube.siphon.player

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import java.util.Locale

/** A caption track the player has, for the CC button and the settings sheet. */
data class CaptionTrack(val group: Tracks.Group, val language: String?, val label: String) {
    /** Whether it's showing now. */
    val selected: Boolean get() = group.isSelected
}

/** The caption tracks of what's loaded, in the order YouTube lists them. */
fun captionTracks(tracks: Tracks): List<CaptionTrack> =
    tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT && it.length > 0 }.map { group ->
        val format = group.getTrackFormat(0)
        val language = format.language
        val name = format.label ?: language?.let { Locale.forLanguageTag(it).displayName } ?: "?"
        CaptionTrack(group, language, name)
    }

/**
 * Sets the player's captions to the default from Settings: off, or on in the phone's language
 * when the video has captions in it. Applied whenever a different video starts, so a choice made
 * in the player lasts only for that video.
 */
fun applyCaptionDefault(player: Player, prefs: PlayerPrefs) {
    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !prefs.captionsOn)
        .setPreferredTextLanguage(Locale.getDefault().language)
        .build()
}

/** Shows [track], or turns captions off for null, for the video that's playing. */
fun chooseCaptions(player: Player, track: CaptionTrack?) {
    val builder = player.trackSelectionParameters.buildUpon()
        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, track == null)
    if (track != null) builder.setOverrideForType(TrackSelectionOverride(track.group.mediaTrackGroup, 0))
    player.trackSelectionParameters = builder.build()
}

/**
 * The CC button: turns captions off if they're showing; otherwise shows the track in the phone's
 * language, preferring ones a person wrote over auto-generated, or else the first there is. For
 * this video only.
 */
fun toggleCaptions(player: Player, tracks: List<CaptionTrack>) {
    if (tracks.any { it.selected }) {
        chooseCaptions(player, null)
        return
    }
    val language = Locale.getDefault().language
    val inLanguage = tracks.filter { it.language?.substringBefore('-') == language }
    val pick = inLanguage.firstOrNull { !it.label.endsWith("(auto)") } ?: inLanguage.firstOrNull() ?: tracks.firstOrNull()
    chooseCaptions(player, pick)
}
