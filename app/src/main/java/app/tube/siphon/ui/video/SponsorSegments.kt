package app.tube.siphon.ui.video

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import app.tube.siphon.R
import app.tube.siphon.extract.SegmentCategory

/** The name shown for a kind of SponsorBlock part, in Settings, the Skip button and "… skipped". */
@StringRes
fun categoryLabel(category: SegmentCategory): Int = when (category) {
    SegmentCategory.Sponsor -> R.string.sponsor_sponsor
    SegmentCategory.SelfPromo -> R.string.sponsor_selfpromo
    SegmentCategory.Interaction -> R.string.sponsor_interaction
    SegmentCategory.Intro -> R.string.sponsor_intro
    SegmentCategory.Outro -> R.string.sponsor_outro
    SegmentCategory.Preview -> R.string.sponsor_preview
    SegmentCategory.Filler -> R.string.sponsor_filler
    SegmentCategory.MusicOffTopic -> R.string.sponsor_music_offtopic
}

/** The colour SponsorBlock uses for a kind of part, so marks look as they do in its other apps. */
fun categoryColor(category: SegmentCategory): Color = Color(0xFF000000 or category.color)
