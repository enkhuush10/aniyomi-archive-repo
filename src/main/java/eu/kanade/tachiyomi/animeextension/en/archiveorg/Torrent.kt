package eu.kanade.tachiyomi.animeextension.en.archiveorg

import android.net.Uri
import java.security.MessageDigest

/** Reads a .torrent file and builds magnet links that point at one file inside it. */
class Torrent(private val data: ByteArray) {
    private var pos = 0
    private var infoStart = 0
    private var infoEnd = 0

    private val root = read(0) as Map<*, *>
    private val info = root["info"] as Map<*, *>

    private val hash = MessageDigest.getInstance("SHA-1")
        .digest(data.copyOfRange(infoStart, infoEnd))
        .joinToString("") { "%02x".format(it) }

    /** Paths inside the torrent, sorted the way TorrServer numbers them (from 1). */
    val files: List<String> = (info["files"] as List<*>?)
        ?.map { f -> ((f as Map<*, *>)["path"] as List<*>).joinToString("/") { text(it) } }
        ?.sorted()
        ?: listOf(text(info["name"]))

    fun magnet(file: String): String? {
        val index = files.indexOf(file) + 1
        if (index == 0) return null
        val trackers = (root["announce-list"] as List<*>?)?.flatMap { it as List<*> }
            ?: listOfNotNull(root["announce"])
        val seeds = when (val s = root["url-list"]) {
            is List<*> -> s
            null -> emptyList<Any>()
            else -> listOf(s)
        }
        return buildString {
            append("magnet:?xt=urn:btih:").append(hash)
            trackers.forEach { append("&tr=").append(Uri.encode(text(it))) }
            seeds.forEach { append("&ws=").append(Uri.encode(text(it))) }
            append("&index=").append(index)
        }
    }

    private fun text(v: Any?) = String(v as ByteArray, Charsets.UTF_8)

    // Bencode: i<number>e, l...e, d...e, <length>:<bytes>
    private fun read(depth: Int): Any = when (data[pos].toInt().toChar()) {
        'i' -> {
            pos++
            number('e')
        }
        'l' -> {
            pos++
            val list = mutableListOf<Any>()
            while (data[pos].toInt().toChar() != 'e') list.add(read(depth + 1))
            pos++
            list
        }
        'd' -> {
            pos++
            val map = mutableMapOf<String, Any>()
            while (data[pos].toInt().toChar() != 'e') {
                val key = text(read(depth + 1))
                val start = pos
                map[key] = read(depth + 1)
                if (depth == 0 && key == "info") {
                    infoStart = start
                    infoEnd = pos
                }
            }
            pos++
            map
        }
        else -> {
            val length = number(':').toInt()
            data.copyOfRange(pos, pos + length).also { pos += length }
        }
    }

    private fun number(end: Char): Long {
        val start = pos
        while (data[pos].toInt().toChar() != end) pos++
        return String(data, start, pos++ - start).toLong()
    }
}
