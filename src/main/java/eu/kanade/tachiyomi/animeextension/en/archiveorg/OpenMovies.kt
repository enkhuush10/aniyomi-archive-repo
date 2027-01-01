package eu.kanade.tachiyomi.animeextension.en.archiveorg

import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.network.GET
import okhttp3.Request
import okhttp3.Response

/** Blender open movies, using the sample torrents published by WebTorrent. Torrent only. */
class OpenMovies : AnimeHttpSource() {
    override val name = "Blender Open Movies"
    override val baseUrl = "https://webtorrent.io"
    override val lang = "en"
    override val supportsLatest = false

    private val films = mapOf(
        "big-buck-bunny" to "Big Buck Bunny",
        "cosmos-laundromat" to "Cosmos Laundromat",
        "sintel" to "Sintel",
        "tears-of-steel" to "Tears of Steel",
    )

    private fun film(slug: String) = SAnime.create().apply {
        url = "/films/$slug"
        title = films.getValue(slug)
        author = "Blender Foundation"
        description = "Blender open movie, shared under a Creative Commons license."
        status = SAnime.COMPLETED
    }

    // The list is fixed; the fragment carries the search text or film name to the parser
    private fun page(fragment: String) = GET("$baseUrl/free-torrents#$fragment", headers)

    private fun parseList(response: Response): AnimesPage {
        val query = response.request.url.fragment.orEmpty()
        val found = films.filterValues { it.contains(query, ignoreCase = true) }.keys
        return AnimesPage(found.map { film(it) }, false)
    }

    override fun popularAnimeRequest(page: Int) = page("")
    override fun popularAnimeParse(response: Response) = parseList(response)
    override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList) =
        page(query.trim())
    override fun searchAnimeParse(response: Response) = parseList(response)
    override fun latestUpdatesRequest(page: Int): Request = throw UnsupportedOperationException()
    override fun latestUpdatesParse(response: Response): AnimesPage =
        throw UnsupportedOperationException()

    override fun animeDetailsRequest(anime: SAnime) = page(anime.url.substringAfterLast('/'))
    override fun animeDetailsParse(response: Response) =
        film(response.request.url.fragment.orEmpty())

    override fun episodeListRequest(anime: SAnime) = page(anime.url.substringAfterLast('/'))
    override fun episodeListParse(response: Response): List<SEpisode> {
        val slug = response.request.url.fragment.orEmpty()
        return listOf(
            SEpisode.create().apply {
                url = "/torrents/$slug.torrent"
                name = films.getValue(slug)
                episode_number = 1f
            },
        )
    }

    override fun videoListRequest(episode: SEpisode) = GET("$baseUrl${episode.url}", headers)
    override fun videoListParse(response: Response): List<Video> {
        val torrent = Torrent(response.body.bytes())
        return torrent.files
            .filter { it.endsWith(".mp4") }
            .mapNotNull { torrent.magnet(it) }
            .map { Video(it, "Torrent", it) }
    }

    override fun videoUrlParse(response: Response): String = throw UnsupportedOperationException()
}
