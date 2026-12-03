package app.tube.siphon.ui.components

import android.icu.text.CompactDecimalFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import app.tube.siphon.R
import java.util.Locale

/** The phone's current language. */
@Composable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

/**
 * A big number written short, the way the phone's language does it: "1.2M", "34K" in English,
 * "1,2 Mio." in German. Android's own formatter knows each language's abbreviations.
 */
fun compactCount(count: Long, locale: Locale): String =
    CompactDecimalFormat.getInstance(locale, CompactDecimalFormat.CompactStyle.SHORT).format(count)

/** "1.2M views", or null when YouTube didn't give a count. */
@Composable
fun viewsText(count: Long): String? =
    if (count < 0) null else pluralStringResource(R.plurals.views, count.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), compactCount(count, currentLocale()))

/** "34K subscribers", or null when YouTube didn't give a count. */
@Composable
fun subscribersText(count: Long): String? =
    if (count < 0) null else pluralStringResource(R.plurals.subscribers, count.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), compactCount(count, currentLocale()))

/** "24 videos", or null when YouTube didn't give a count. */
@Composable
fun videoCountText(count: Long): String? =
    if (count < 0) null else pluralStringResource(R.plurals.video_count, count.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), compactCount(count, currentLocale()))
