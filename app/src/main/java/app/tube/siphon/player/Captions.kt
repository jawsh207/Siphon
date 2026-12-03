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
 * Sets the player's caption choice from the saved preference: off, or the remembered language
 * (the phone's when none was chosen). Applied to whatever plays next as well, since it's how
 * the player picks among each video's tracks.
 */
fun applyCaptionPreference(player: Player, prefs: PlayerPrefs) {
    val language = prefs.captionLanguage ?: Locale.getDefault().language
    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !prefs.captionsOn)
        .setPreferredTextLanguage(language)
        .build()
}

/**
 * Shows [track] (or turns captions off for null), and remembers the choice for later videos:
 * captions on or off, and in which language.
 */
fun chooseCaptions(player: Player, prefs: PlayerPrefs, track: CaptionTrack?) {
    prefs.captionsOn = track != null
    if (track?.language != null) prefs.captionLanguage = track.language
    val builder = player.trackSelectionParameters.buildUpon()
        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, track == null)
    if (track != null) {
        builder.setOverrideForType(TrackSelectionOverride(track.group.mediaTrackGroup, 0))
        track.language?.let(builder::setPreferredTextLanguage)
    }
    player.trackSelectionParameters = builder.build()
}

/**
 * The CC button: turns captions off if they're showing; otherwise shows the track in the
 * remembered language (or the phone's), preferring ones a person wrote over auto-generated, or
 * else the first there is.
 */
fun toggleCaptions(player: Player, prefs: PlayerPrefs, tracks: List<CaptionTrack>) {
    if (tracks.any { it.selected }) {
        chooseCaptions(player, prefs, null)
        return
    }
    val language = prefs.captionLanguage ?: Locale.getDefault().language
    val inLanguage = tracks.filter { it.language?.substringBefore('-') == language.substringBefore('-') }
    val pick = inLanguage.firstOrNull { !it.label.endsWith("(auto)") } ?: inLanguage.firstOrNull() ?: tracks.firstOrNull()
    chooseCaptions(player, prefs, pick)
}
