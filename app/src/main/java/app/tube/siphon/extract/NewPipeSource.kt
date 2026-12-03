package app.tube.siphon.extract

import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.StreamingService
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.kiosk.KioskInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeLiveLinkHandlerFactory
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeTrendingGamingVideosLinkHandlerFactory
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeTrendingMoviesAndShowsTrailersLinkHandlerFactory
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeTrendingMusicLinkHandlerFactory
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeTrendingPodcastsEpisodesLinkHandlerFactory
import org.schabi.newpipe.extractor.comments.CommentsInfo
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.ExtractionException
import org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException
import org.schabi.newpipe.extractor.exceptions.PaidContentException
import org.schabi.newpipe.extractor.exceptions.ParsingException
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException
import org.schabi.newpipe.extractor.feed.FeedInfo
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfo

/**
 * [VideoSource] backed by NewPipe Extractor, which reads YouTube's web pages and internal API
 * the way a browser would: no API key, no account. Each call runs on the IO dispatcher (the
 * extractor blocks while it fetches) and turns the extractor's errors into [SourceException]s.
 */
class NewPipeSource private constructor(private val youtube: StreamingService) : VideoSource {

    override suspend fun search(query: String, filter: SearchFilter) = call {
        val info = SearchInfo.getInfo(youtube, searchQuery(query, filter))
        Results(info.relatedItems.mapNotNull { it.toListItem() }, info.nextPage.toNext())
    }

    override suspend fun moreSearch(query: String, filter: SearchFilter, page: NextPage) = call {
        SearchInfo.getMoreItems(youtube, searchQuery(query, filter), page.page).toResults()
    }

    override suspend fun suggestions(query: String) = call {
        youtube.suggestionExtractor.suggestionList(query)
    }

    override suspend fun channel(url: String) = call {
        val info = ChannelInfo.getInfo(youtube, url)
        Channel(
            url = info.url,
            id = info.id,
            name = info.name,
            avatarUrl = info.avatars.pick(176),
            bannerUrl = info.banners.pick(1280),
            description = info.description.orEmpty(),
            subscriberCount = info.subscriberCount,
            verified = info.isVerified,
            tabs = info.tabs.map { ChannelTab(it.tabKind(), it.contentFilters.firstOrNull().orEmpty(), it) },
        )
    }

    override suspend fun channelTab(tab: ChannelTab, page: NextPage?) = call {
        val handler = tab.handle as ListLinkHandler
        if (page == null) {
            val info = ChannelTabInfo.getInfo(youtube, handler)
            Results(info.relatedItems.mapNotNull { it.toListItem() }, info.nextPage.toNext())
        } else {
            ChannelTabInfo.getMoreItems(youtube, handler, page.page).toResults()
        }
    }

    override suspend fun latestUploads(channelUrl: String) = call {
        FeedInfo.getInfo(youtube, channelUrl).relatedItems.map { it.toVideo() }
    }

    override suspend fun channelVideos(channelId: String) = call {
        val handler = youtube.channelTabLHFactory.fromQuery("channel/$channelId", listOf(ChannelTabs.VIDEOS), "")
        ChannelTabInfo.getInfo(youtube, handler).relatedItems.filterIsInstance<StreamInfoItem>().map { it.toVideo() }
    }

    override suspend fun channelShorts(channelId: String) = call {
        val handler = youtube.channelTabLHFactory.fromQuery("channel/$channelId", listOf(ChannelTabs.SHORTS), "")
        ChannelTabInfo.getInfo(youtube, handler).relatedItems.filterIsInstance<StreamInfoItem>().map { it.toVideo().copy(isShort = true) }
    }

    override suspend fun kiosk(kiosk: Kiosk, page: NextPage?) = call {
        val id = when (kiosk) {
            Kiosk.Music -> YoutubeTrendingMusicLinkHandlerFactory.KIOSK_ID
            Kiosk.Gaming -> YoutubeTrendingGamingVideosLinkHandlerFactory.KIOSK_ID
            Kiosk.Podcasts -> YoutubeTrendingPodcastsEpisodesLinkHandlerFactory.KIOSK_ID
            Kiosk.Movies -> YoutubeTrendingMoviesAndShowsTrailersLinkHandlerFactory.KIOSK_ID
            Kiosk.Live -> YoutubeLiveLinkHandlerFactory.KIOSK_ID
        }
        val extractor = youtube.kioskList.getExtractorById(id, page?.page)
        if (page == null) {
            extractor.fetchPage()
            val info = KioskInfo.getInfo(extractor)
            Results(info.relatedItems.mapNotNull { it.toListItem() }, info.nextPage.toNext())
        } else {
            extractor.getPage(page.page).toResults()
        }
    }

    override suspend fun playlist(url: String) = call {
        val info = PlaylistInfo.getInfo(youtube, url)
        PlaylistPage(
            url = info.url,
            name = info.name,
            channelName = info.uploaderName,
            channelUrl = info.uploaderUrl,
            thumbnailUrl = info.thumbnails.pick(480),
            videoCount = info.streamCount,
            first = Results(info.relatedItems.map { it.toVideo() }, info.nextPage.toNext()),
        )
    }

    override suspend fun morePlaylist(url: String, page: NextPage) = call {
        val part = PlaylistInfo.getMoreItems(youtube, url, page.page)
        Results(part.items.map { it.toVideo() }, part.nextPage.toNext())
    }

    override suspend fun video(url: String) = call {
        StreamInfo.getInfo(youtube, url).toDetails()
    }

    override suspend fun comments(videoUrl: String, page: NextPage?) = call {
        if (page == null) {
            val info = CommentsInfo.getInfo(youtube, videoUrl)
            Results(info.relatedItems.map { it.toComment() }, info.nextPage.toNext())
        } else {
            commentPage(videoUrl, page)
        }
    }

    override suspend fun replies(videoUrl: String, page: NextPage) = call { commentPage(videoUrl, page) }

    /** A later part of comments, or of a comment's replies; the extractor treats both the same. */
    private fun commentPage(videoUrl: String, page: NextPage): Results<Comment> {
        val part = CommentsInfo.getMoreItems(youtube, videoUrl, page.page)
        return Results(part.items.map { it.toComment() }, part.nextPage.toNext())
    }

    /** The extractor's query for [query] with YouTube's own filter for [filter]. */
    private fun searchQuery(query: String, filter: SearchFilter) = youtube.searchQHFactory.fromQuery(
        query,
        listOf(
            when (filter) {
                SearchFilter.All -> YoutubeSearchQueryHandlerFactory.ALL
                SearchFilter.Videos -> YoutubeSearchQueryHandlerFactory.VIDEOS
                SearchFilter.Channels -> YoutubeSearchQueryHandlerFactory.CHANNELS
                SearchFilter.Playlists -> YoutubeSearchQueryHandlerFactory.PLAYLISTS
            },
        ),
        "",
    )

    /** Sets up the extractor once and makes the source. */
    companion object {
        /**
         * Starts the extractor with the app's OkHttp [client] and the phone's language and
         * country, which YouTube uses for titles, "3 days ago" wording and what it recommends.
         */
        fun start(client: OkHttpClient, locale: Locale): NewPipeSource {
            NewPipe.init(
                HttpDownloader(client),
                Localization.fromLocale(locale),
                ContentCountry(locale.country.ifEmpty { "US" }),
            )
            return NewPipeSource(ServiceList.YouTube)
        }

        /**
         * The app's one HTTP client: pages for the extractor, thumbnails, and the player's video
         * requests (shaped by [StreamRequests]). Cacheable replies are kept in a small cache under
         * [cacheDir].
         */
        fun httpClient(cacheDir: File): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .cache(Cache(File(cacheDir, "http"), 16L * 1024 * 1024))
            // A network interceptor, so redirects between video servers are shaped too.
            .addNetworkInterceptor(StreamRequests())
            .build()

        /**
         * Runs [block] off the main thread and turns what the extractor throws into a
         * [SourceException]. The extractor also throws plain runtime errors (a missing field when
         * YouTube changes a page), which count as [SourceException.Broken].
         */
        private suspend fun <T> call(block: () -> T): T = withContext(Dispatchers.IO) {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: SourceException) {
                throw e
            } catch (e: ReCaptchaException) {
                throw SourceException.Blocked(e)
            } catch (e: SignInConfirmNotBotException) {
                throw SourceException.Blocked(e)
            } catch (e: ContentNotAvailableException) {
                throw SourceException.Unavailable(unavailableReason(e), e)
            } catch (e: ParsingException) {
                // YouTube answering a data request with a web page (its consent or "unusual
                // traffic" page) is it turning this connection away, not a change to its pages.
                if (e.message?.contains("Got HTML document") == true) throw SourceException.Blocked(e)
                throw SourceException.Broken(e)
            } catch (e: IOException) {
                throw SourceException.Offline(e)
            } catch (e: ExtractionException) {
                throw SourceException.Broken(e)
            } catch (e: RuntimeException) {
                throw SourceException.Broken(e)
            }
        }

        /** A short explanation of why a video can't be watched, for showing on screen. */
        private fun unavailableReason(e: ContentNotAvailableException): String = when (e) {
            is AgeRestrictedContentException -> "This video is age-restricted"
            is PrivateContentException -> "This video is private"
            is GeographicRestrictionException -> "This video isn't available in your country"
            is PaidContentException -> "This video is for paying members only"
            else -> e.message?.takeIf { it.isNotBlank() } ?: "This video isn't available"
        }
    }
}
