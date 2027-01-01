package eu.kanade.tachiyomi.animeextension.en.archiveorg

import eu.kanade.tachiyomi.animesource.AnimeSourceFactory

class ArchiveFactory : AnimeSourceFactory {
    override fun createSources() = listOf(ArchiveOrg(), OpenMovies())
}
