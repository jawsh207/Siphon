package app.tube.siphon.data

import app.tube.siphon.extract.Video
import app.tube.siphon.extract.videoIdOf

/** How long feed videos are kept: older ones are dropped at each refresh. */
const val FEED_KEEP_DAYS = 90

/**
 * Combines a channel's freshly fetched uploads with what the feed already holds for it, giving
 * the rows to save. What the fresh fetch doesn't know is kept from before: the RSS feed gives
 * no duration, so a duration learned elsewhere survives, and [FeedVideo.firstSeenAt] stays as
 * when the video first appeared, so it's only "new" once. A video with no upload time is
 * placed at [now]. Videos without a recognisable id are skipped. Videos older than
 * [FEED_KEEP_DAYS] aren't added.
 */
fun mergeFeed(channelId: String, existing: List<FeedVideo>, fresh: List<Video>, now: Long): List<FeedVideo> {
    val before = existing.associateBy { it.videoId }
    val cutoff = feedCutoff(now)
    return fresh.mapNotNull { video ->
        val id = videoIdOf(video.url) ?: return@mapNotNull null
        val old = before[id]
        val uploadedAt = video.uploadedAt?.toEpochMilli() ?: old?.uploadedAt ?: now
        if (uploadedAt < cutoff) return@mapNotNull null
        FeedVideo(
            videoId = id,
            channelId = channelId,
            url = video.url,
            title = video.title,
            channelName = video.channelName.ifEmpty { old?.channelName.orEmpty() },
            thumbnailUrl = video.thumbnailUrl ?: old?.thumbnailUrl,
            durationSeconds = if (video.durationSeconds >= 0) video.durationSeconds else old?.durationSeconds ?: -1,
            uploadedAt = uploadedAt,
            isShort = video.isShort || old?.isShort == true,
            isLive = video.isLive,
            firstSeenAt = old?.firstSeenAt ?: now,
            viewCount = if (video.viewCount >= 0) video.viewCount else old?.viewCount ?: -1,
        )
    }
}

/** The upload time before which feed videos are dropped, [FEED_KEEP_DAYS] before [now]. */
fun feedCutoff(now: Long): Long = now - FEED_KEEP_DAYS * 24L * 60 * 60 * 1000

/**
 * Fills in feed videos' lengths from a list that has them (a channel's Videos tab), matching by
 * video id. Returns only the rows that changed. Videos the list doesn't have keep -1.
 */
fun fillDurations(rows: List<FeedVideo>, withLengths: List<Video>): List<FeedVideo> {
    val lengths = withLengths.mapNotNull { v -> videoIdOf(v.url)?.let { it to v.durationSeconds } }.filter { it.second >= 0 }.toMap()
    return rows.mapNotNull { row ->
        val length = lengths[row.videoId]
        if (row.durationSeconds < 0 && length != null) row.copy(durationSeconds = length) else null
    }
}

/** Marks the feed videos whose ids are in [shortIds] as Shorts; the others are left as they are. */
fun markShorts(rows: List<FeedVideo>, shortIds: Set<String>): List<FeedVideo> =
    rows.map { if (!it.isShort && it.videoId in shortIds) it.copy(isShort = true) else it }
