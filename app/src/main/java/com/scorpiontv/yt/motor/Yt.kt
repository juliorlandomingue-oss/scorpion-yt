package com.scorpiontv.yt.motor

import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.kiosk.KioskInfo
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Lo que la ayudante sabe hacer, todo devuelto como JSON (texto) para las apps de Scorpion:
 * inicio, búsqueda (con "más"), canal y los enlaces de un video.
 */
object Yt {
    private val yt get() = ServiceList.YouTube

    /** Páginas siguientes guardadas en memoria: la app pide "más" con el código que se le dio. */
    private class Next(val page: Page, val fetch: (Page) -> Pair<List<InfoItem>, Page?>)
    private val pages = ConcurrentHashMap<String, Next>()

    private fun keep(page: Page?, fetch: (Page) -> Pair<List<InfoItem>, Page?>): String? {
        if (page == null) return null
        if (pages.size > 300) pages.clear()
        val k = UUID.randomUUID().toString()
        pages[k] = Next(page, fetch)
        return k
    }

    private fun result(items: List<InfoItem>, next: String?) =
        JSONObject().put("items", items(items)).put("next", next ?: JSONObject.NULL)

    fun home(): JSONObject {
        return try {
            val kioskUrl = yt.kioskList.defaultKioskExtractor.url
            val info = KioskInfo.getInfo(yt, kioskUrl)
            if (info.relatedItems.isEmpty()) search("tendencias Paraguay")
            else result(info.relatedItems, keep(info.nextPage) { p -> KioskInfo.getMoreItems(yt, kioskUrl, p).let { it.items to it.nextPage } })
        } catch (_: Exception) {
            search("tendencias Paraguay")
        }
    }

    fun search(query: String): JSONObject {
        val handler = yt.searchQHFactory.fromQuery(query, emptyList(), "")
        val info = SearchInfo.getInfo(yt, handler)
        return result(info.relatedItems, keep(info.nextPage) { p -> SearchInfo.getMoreItems(yt, handler, p).let { it.items to it.nextPage } })
    }

    fun more(token: String): JSONObject {
        val n = pages.remove(token) ?: return result(emptyList(), null)
        val (items, page) = n.fetch(n.page)
        return result(items, keep(page, n.fetch))
    }

    fun channel(url: String): JSONObject {
        val info = ChannelInfo.getInfo(yt, url)
        val tab = info.tabs.firstOrNull { it.contentFilters.contains(ChannelTabs.VIDEOS) } ?: info.tabs.firstOrNull()
        val out = JSONObject()
            .put("name", info.name)
            .put("avatar", best(info.avatars, 176) ?: "")
            .put("banner", best(info.banners, 400) ?: "")
            .put("subscribers", info.subscriberCount)
        if (tab == null) return out.put("items", JSONArray()).put("next", JSONObject.NULL)
        val t = ChannelTabInfo.getInfo(yt, tab)
        val next = keep(t.nextPage) { p -> ChannelTabInfo.getMoreItems(yt, tab, p).let { it.items to it.nextPage } }
        return out.put("items", items(t.relatedItems)).put("next", next ?: JSONObject.NULL)
    }

    fun stream(url: String): JSONObject {
        val s = StreamInfo.getInfo(yt, url)
        val o = JSONObject()
            .put("id", s.id)
            .put("title", s.name)
            .put("channel", s.uploaderName ?: "")
            .put("channelUrl", s.uploaderUrl ?: "")
            .put("channelAvatar", best(s.uploaderAvatars, 88) ?: "")
            .put("views", s.viewCount)
            .put("duration", s.duration)
            .put("live", s.streamType == StreamType.LIVE_STREAM || s.streamType == StreamType.AUDIO_LIVE_STREAM)
            .put("thumb", best(s.thumbnails, 720) ?: "")
            .put("description", s.description?.content?.take(1500) ?: "")
            .put("hls", s.hlsUrl ?: "")
            .put("dash", s.dashMpdUrl ?: "")
        o.put("muxed", JSONArray().apply {
            s.videoStreams.filter { it.isUrl }.forEach { v ->
                put(JSONObject().put("url", v.content).put("height", v.height).put("mime", v.format?.mimeType ?: ""))
            }
        })
        o.put("video", JSONArray().apply {
            s.videoOnlyStreams.filter { it.isUrl }.forEach { v ->
                put(JSONObject().put("url", v.content).put("height", v.height).put("fps", v.fps)
                    .put("mime", v.format?.mimeType ?: "").put("codec", v.codec ?: "").put("bitrate", v.bitrate))
            }
        })
        o.put("audio", JSONArray().apply {
            s.audioStreams.filter { it.isUrl }.forEach { a ->
                put(JSONObject().put("url", a.content).put("bitrate", a.averageBitrate)
                    .put("mime", a.format?.mimeType ?: "").put("codec", a.codec ?: "")
                    .put("lang", a.audioLocale?.language ?: "").put("original", a.audioTrackType?.name == "ORIGINAL"))
            }
        })
        o.put("subs", JSONArray().apply {
            s.subtitles.filter { it.isUrl }.forEach { t ->
                put(JSONObject().put("url", t.content).put("lang", t.languageTag ?: "").put("auto", t.isAutoGenerated)
                    .put("mime", t.format?.mimeType ?: "").put("name", t.displayLanguageName ?: t.languageTag ?: ""))
            }
        })
        o.put("related", items(s.relatedItems.filterIsInstance<InfoItem>()))
        return o
    }

    private fun items(list: List<InfoItem>): JSONArray = JSONArray().apply {
        list.forEach { it ->
            when (it) {
                is StreamInfoItem -> put(JSONObject()
                    .put("type", "video")
                    .put("url", it.url)
                    .put("title", it.name)
                    .put("thumb", best(it.thumbnails, 360) ?: "")
                    .put("channel", it.uploaderName ?: "")
                    .put("channelUrl", it.uploaderUrl ?: "")
                    .put("avatar", best(it.uploaderAvatars, 88) ?: "")
                    .put("duration", it.duration)
                    .put("views", it.viewCount)
                    .put("date", it.textualUploadDate ?: "")
                    .put("live", it.streamType == StreamType.LIVE_STREAM)
                    .put("short", it.isShortFormContent))
                is ChannelInfoItem -> put(JSONObject()
                    .put("type", "channel")
                    .put("url", it.url)
                    .put("title", it.name)
                    .put("thumb", best(it.thumbnails, 176) ?: "")
                    .put("subscribers", it.subscriberCount)
                    .put("videos", it.streamCount))
                else -> {}
            }
        }
    }

    /** La imagen más cercana al alto pedido (sin pasarse mucho, para no bajar de más). */
    private fun best(images: List<Image>?, height: Int): String? {
        if (images.isNullOrEmpty()) return null
        val known = images.filter { it.height > 0 }
        val pick = if (known.isEmpty()) images.last() else known.minBy { kotlin.math.abs(it.height - height) }
        return pick.url.let { if (it.startsWith("//")) "https:$it" else it }
    }
}
