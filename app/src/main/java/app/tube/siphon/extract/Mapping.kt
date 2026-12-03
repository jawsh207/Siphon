package app.tube.siphon.extract

import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ListExtractor.InfoItemsPage
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.services.youtube.ItagItem
import org.schabi.newpipe.extractor.services.youtube.dashmanifestcreators.YoutubeProgressiveDashManifestCreator
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.Description
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.VideoStream

/*
 * Turning NewPipe Extractor's types into the app's own (Models.kt). This is the file that
 * changes when an extractor release renames or reshapes something.
 */

/** Thumbnails fill a list row; 480 px covers a full-width card on most phones. */
private const val THUMBNAIL_WIDTH = 480

/** Avatars are small circles. */
private const val AVATAR_WIDTH = 176

/** Banners span the screen. */
private const val BANNER_WIDTH = 1280

/** The extractor's image sizes, as the app's [ImageOption]s, choosing one for [width]. */
internal fun List<Image>.pick(width: Int): String? =
    pickImage(map { ImageOption(it.url, it.width, it.height) }, width)

/** A list entry from the extractor as the app's [ListItem], or null for kinds the app doesn't show. */
internal fun InfoItem.toListItem(): ListItem? = when (this) {
    is StreamInfoItem -> toVideo()
    is ChannelInfoItem -> ChannelSummary(
        url = url,
        name = name,
        avatarUrl = thumbnails.pick(AVATAR_WIDTH),
        subscriberCount = subscriberCount,
        verified = isVerified,
    )
    is PlaylistInfoItem -> PlaylistSummary(
        url = url,
        name = name,
        thumbnailUrl = thumbnails.pick(THUMBNAIL_WIDTH),
        channelName = uploaderName,
        videoCount = streamCount,
    )
    else -> null
}

/** A video in a list as the app's [Video]. */
internal fun StreamInfoItem.toVideo(): Video = Video(
    url = url,
    id = videoIdOf(url) ?: url,
    title = name,
    channelName = uploaderName.orEmpty(),
    channelUrl = uploaderUrl,
    thumbnailUrl = thumbnails.pick(THUMBNAIL_WIDTH),
    durationSeconds = duration,
    viewCount = viewCount,
    uploadedAt = uploadDate?.instant,
    uploadedText = textualUploadDate,
    // YouTube's RSS feed doesn't say which uploads are Shorts, but links to them as /shorts/.
    isShort = isShortFormContent || url.contains("/shorts/"),
    isLive = streamType == StreamType.LIVE_STREAM || streamType == StreamType.AUDIO_LIVE_STREAM,
)

/** One part of a list from the extractor, keeping only the kinds the app shows. */
internal fun InfoItemsPage<out InfoItem>.toResults(): Results<ListItem> =
    Results(items.mapNotNull { it.toListItem() }, nextPage.toNext())

/** The extractor's "next page" as the app's opaque [NextPage]; null when the list has ended. */
internal fun Page?.toNext(): NextPage? = if (Page.isValid(this)) NextPage(this!!) else null

/** The extractor's page back out of a [NextPage] this package made. */
internal val NextPage.page: Page get() = value as Page

/** A channel tab's kind, from the extractor's name for it. */
internal fun ListLinkHandler.tabKind(): ChannelTabKind = when (contentFilters.firstOrNull()) {
    ChannelTabs.VIDEOS -> ChannelTabKind.Videos
    ChannelTabs.SHORTS -> ChannelTabKind.Shorts
    ChannelTabs.LIVESTREAMS -> ChannelTabKind.Live
    ChannelTabs.PLAYLISTS -> ChannelTabKind.Playlists
    else -> ChannelTabKind.Other
}

/** Description text, and whether it's HTML (YouTube's are; other formats are shown as-is). */
internal fun Description?.parts(): Pair<String, Boolean> =
    (this?.content() ?: "") to (this?.type() == Description.Type.HTML)

/** A comment as the app's [Comment]. */
internal fun CommentsInfoItem.toComment(): Comment {
    val (text, html) = commentText.parts()
    return Comment(
        id = commentId.orEmpty(),
        author = uploaderName.orEmpty(),
        authorUrl = uploaderUrl,
        authorAvatarUrl = uploaderAvatars.pick(AVATAR_WIDTH),
        text = text,
        textIsHtml = html,
        likeCount = likeCount,
        publishedText = textualUploadDate,
        pinned = isPinned,
        heartedByCreator = isHeartedByUploader,
        byChannelOwner = isChannelOwner,
        replyCount = replyCount,
        replies = replies.toNext(),
    )
}

/** A video's page as the app's [VideoDetails]. */
internal fun StreamInfo.toDetails(): VideoDetails {
    val (text, html) = description.parts()
    return VideoDetails(
        video = Video(
            url = url,
            id = videoIdOf(url) ?: id,
            title = name,
            channelName = uploaderName.orEmpty(),
            channelUrl = uploaderUrl,
            thumbnailUrl = thumbnails.pick(THUMBNAIL_WIDTH),
            durationSeconds = duration,
            viewCount = viewCount,
            uploadedAt = uploadDate?.instant,
            uploadedText = textualUploadDate,
            isShort = false,
            isLive = streamType == StreamType.LIVE_STREAM || streamType == StreamType.AUDIO_LIVE_STREAM,
        ),
        description = text,
        descriptionIsHtml = html,
        likeCount = likeCount,
        channelAvatarUrl = uploaderAvatars.pick(AVATAR_WIDTH),
        channelSubscriberCount = uploaderSubscriberCount,
        streams = Streams(
            dashMpdUrl = dashMpdUrl?.ifEmpty { null },
            hlsUrl = hlsUrl?.ifEmpty { null },
            // Only streams fetched as plain files; YouTube's segmented ("OTF") ones need a
            // manifest built for them, which the player doesn't do.
            muxed = videoStreams.filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }.map { it.toOption(videoOnly = false, durationSeconds = duration) },
            videoOnly = videoOnlyStreams.filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }.map { it.toOption(videoOnly = true, durationSeconds = duration) },
            audio = audioStreams.filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }.map { it.toOption(duration) },
        ),
        // YouTube's own chapters when it gives them; otherwise a timestamp list in the description.
        chapters = streamSegments.map { Chapter(it.title, it.startTimeSeconds, it.previewUrl?.ifEmpty { null }) }
            .ifEmpty { chaptersFromDescription(text, html, duration) },
        // The extractor asks for TTML; WebVTT is the same text in the form the player reads best.
        captions = subtitles.filter { it.isUrl }.map {
            Caption(
                url = it.content.replace("&fmt=ttml", "&fmt=vtt"),
                language = it.languageTag,
                label = it.name?.ifBlank { null } ?: it.displayLanguageName,
                autoGenerated = it.isAutoGenerated,
            )
        },
        related = relatedItems.mapNotNull { it.toListItem() },
        startPositionSeconds = startPosition,
    )
}

/**
 * A DASH manifest for one of YouTube's separate video or audio files, built from what the
 * extractor knows about it (no network), or null if it can't be built. Playing the file through
 * it makes the player fetch it in small ranges, which YouTube's servers accept; a single request
 * for the whole file is refused.
 */
private fun dashManifestFor(url: String, itag: ItagItem?, durationSeconds: Long): String? = try {
    itag?.let { YoutubeProgressiveDashManifestCreator.fromProgressiveStreamingUrl(url, it, durationSeconds) }
} catch (_: Exception) {
    null
}

/** A video stream as a [StreamOption], labelled like "1080p60". */
private fun VideoStream.toOption(videoOnly: Boolean, durationSeconds: Long) = StreamOption(
    url = content,
    mimeType = format?.mimeType,
    height = height,
    fps = fps,
    bitrate = bitrate,
    codec = codec,
    isVideoOnly = videoOnly,
    isAudioOnly = false,
    label = resolution.orEmpty(),
    dashManifest = if (videoOnly) dashManifestFor(content, itagItem, durationSeconds) else null,
    width = width,
)

/** An audio stream as a [StreamOption], labelled with its bitrate, like "128 kbps". */
private fun AudioStream.toOption(durationSeconds: Long) = StreamOption(
    url = content,
    mimeType = format?.mimeType,
    height = 0,
    fps = 0,
    bitrate = bitrate,
    codec = codec,
    isVideoOnly = false,
    isAudioOnly = true,
    label = if (averageBitrate > 0) "$averageBitrate kbps" else audioTrackName.orEmpty(),
    audioKind = when (audioTrackType) {
        null -> null
        AudioTrackType.ORIGINAL -> AudioKind.Original
        AudioTrackType.DUBBED -> AudioKind.Dubbed
        AudioTrackType.DESCRIPTIVE -> AudioKind.Descriptive
        else -> AudioKind.Other
    },
    audioLanguage = audioLocale?.toLanguageTag(),
    dashManifest = dashManifestFor(content, itagItem, durationSeconds),
)
