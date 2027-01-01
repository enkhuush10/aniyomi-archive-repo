package eu.kanade.tachiyomi.animeextension.en.archiveorg

import android.net.Uri
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.network.GET
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject

class ArchiveOrg : AnimeHttpSource() {
    override val name = "Internet Archive"
    override val baseUrl = "https://archive.org"
    override val lang = "en"
    override val supportsLatest = true

    private val pageSize = 40
    private val videoExt = listOf(".mp4", ".webm", ".mkv", ".ogv")

    // Listing and search
    private fun list(page: Int, sort: String, text: String = ""): Request {
        var q = "mediatype:movies AND collection:animationandcartoons AND licenseurl:*publicdomain*"
        val clean = text.replace(Regex("[^\\p{L}\\p{N} ]"), " ").trim()
        if (clean.isNotEmpty()) q += " AND title:(${clean.lowercase()})"
        val url = Uri.parse("$baseUrl/advancedsearch.php").buildUpon()
            .appendQueryParameter("q", q)
            .appendQueryParameter("fl[]", "identifier")
            .appendQueryParameter("fl[]", "title")
            .appendQueryParameter("sort[]", sort)
            .appendQueryParameter("rows", pageSize.toString())
            .appendQueryParameter("page", page.toString())
            .appendQueryParameter("output", "json")
        return GET(url.build().toString(), headers)
    }

    private fun parseList(response: Response): AnimesPage {
        val res = JSONObject(response.body.string()).getJSONObject("response")
        val docs = res.getJSONArray("docs")
        val items = (0 until docs.length()).map { i ->
            val d = docs.getJSONObject(i)
            val id = d.getString("identifier")
            SAnime.create().apply {
                url = "/details/$id"
                title = d.optString("title", id)
                thumbnail_url = "$baseUrl/services/img/$id"
            }
        }
        val more = res.getInt("start") + docs.length() < res.getInt("numFound")
        return AnimesPage(items, more)
    }

    override fun popularAnimeRequest(page: Int) = list(page, "downloads desc")
    override fun popularAnimeParse(response: Response) = parseList(response)
    override fun latestUpdatesRequest(page: Int) = list(page, "publicdate desc")
    override fun latestUpdatesParse(response: Response) = parseList(response)
    override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList) =
        list(page, "downloads desc", query)
    override fun searchAnimeParse(response: Response) = parseList(response)

    // Details, episodes, videos all come from the metadata API
    private fun meta(path: String) =
        GET("$baseUrl/metadata/${path.substringAfter("/details/")}", headers)

    override fun animeDetailsRequest(anime: SAnime) = meta(anime.url)
    override fun animeDetailsParse(response: Response): SAnime {
        val m = JSONObject(response.body.string()).getJSONObject("metadata")
        val id = m.getString("identifier")
        return SAnime.create().apply {
            url = "/details/$id"
            title = m.optString("title", id)
            author = text(m.opt("creator"))
            description = text(m.opt("description"))?.replace(Regex("<[^>]*>"), " ")
            genre = text(m.opt("subject"))
            thumbnail_url = "$baseUrl/services/img/$id"
            status = SAnime.COMPLETED
        }
    }

    private fun text(v: Any?): String? = when (v) {
        null -> null
        is JSONArray -> (0 until v.length()).joinToString(", ") { v.getString(it) }
        else -> v.toString()
    }

    private fun videoFiles(root: JSONObject): List<JSONObject> {
        val files = root.getJSONArray("files")
        return (0 until files.length()).map { files.getJSONObject(it) }.filter { f ->
            videoExt.any { f.getString("name").lowercase().endsWith(it) } &&
                f.optString("private") != "true"
        }
    }

    // Derivative files point at their source file through "original"
    private fun group(f: JSONObject) = f.optString("original").ifEmpty { f.getString("name") }

    override fun episodeListRequest(anime: SAnime) = meta(anime.url)
    override fun episodeListParse(response: Response): List<SEpisode> {
        val root = JSONObject(response.body.string())
        val id = root.getJSONObject("metadata").getString("identifier")
        return videoFiles(root).map { group(it) }.distinct().sorted()
            .mapIndexed { i, file ->
                SEpisode.create().apply {
                    url = "/details/$id#${Uri.encode(file)}"
                    name = file.substringAfterLast('/').substringBeforeLast('.')
                    episode_number = i + 1f
                }
            }.reversed()
    }

    override fun videoListRequest(episode: SEpisode): Request {
        val id = episode.url.substringAfter("/details/").substringBefore('#')
        // The fragment is not sent to the server; it tells the parser which file to use
        return GET("$baseUrl/metadata/$id#${episode.url.substringAfter('#')}", headers)
    }

    // The item's official torrent; null if it is missing or cannot be read
    private fun torrent(id: String): Torrent? = runCatching {
        client.newCall(GET("$baseUrl/download/$id/${id}_archive.torrent", headers)).execute().use {
            check(it.isSuccessful)
            Torrent(it.body.bytes())
        }
    }.getOrNull()

    override fun videoListParse(response: Response): List<Video> {
        val wanted = Uri.decode(response.request.url.encodedFragment.orEmpty())
        val root = JSONObject(response.body.string())
        val id = root.getJSONObject("metadata").getString("identifier")
        val files = videoFiles(root).filter { group(it) == wanted }
            .sortedByDescending { it.optString("height").toIntOrNull() ?: 0 }

        fun label(f: JSONObject): String {
            val height = f.optString("height").let { if (it.isEmpty()) "" else " ${it}p" }
            return f.optString("format", "video") + height
        }

        val direct = files.map { f ->
            val link = "$baseUrl/download/$id/${Uri.encode(f.getString("name"), "/")}"
            Video(link, label(f), link)
        }
        val torrent = torrent(id) ?: return direct
        val peer = files.mapNotNull { f ->
            torrent.magnet(f.getString("name"))?.let { Video(it, "Torrent: ${label(f)}", it) }
        }
        return direct + peer
    }

    override fun videoUrlParse(response: Response): String = throw UnsupportedOperationException()
}
