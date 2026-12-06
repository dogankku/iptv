package com.dogankku.ekran.data

/**
 * #EXTM3U / #EXTINF listelerini satır satır okur.
 * Büyük listeler (100 bin+ satır) için Sequence ile çalışır, hepsini belleğe almaz.
 */
object M3uParser {

    private val attrRegex = Regex("""([\w-]+)="([^"]*)"""")
    private val vodExt = Regex("""(?i)\.(mp4|mkv|avi|mov|wmv|flv)(\?.*)?$""")

    fun parse(lines: Sequence<String>): Content {
        val live = ArrayList<Channel>()
        val movies = ArrayList<Channel>()
        val series = ArrayList<Channel>()

        var info: String? = null
        var groupOverride: String? = null

        for (raw in lines) {
            val line = raw.trim()
            when {
                line.isEmpty() -> Unit
                line.startsWith("#EXTINF", ignoreCase = true) -> info = line
                line.startsWith("#EXTGRP:", ignoreCase = true) -> groupOverride = line.substringAfter(':').trim()
                line.startsWith("#") -> Unit
                else -> {
                    val inf = info
                    val attrs = if (inf != null) {
                        attrRegex.findAll(inf).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                    } else emptyMap()

                    val name = inf?.let(::titleOf)?.takeIf { it.isNotBlank() }
                        ?: attrs["tvg-name"]
                        ?: line.substringAfterLast('/')
                    val group = attrs["group-title"]?.takeIf { it.isNotBlank() }
                        ?: groupOverride
                        ?: "Diğer"

                    val section = when {
                        line.contains("/series/") -> Section.SERIES
                        line.contains("/movie/") || vodExt.containsMatchIn(line) -> Section.MOVIE
                        else -> Section.LIVE
                    }
                    val ch = Channel(
                        id = line, // URL kalıcı kimlik olarak yeterli (favoriler için)
                        name = name,
                        logo = attrs["tvg-logo"]?.takeIf { it.isNotBlank() },
                        group = group,
                        streamUrl = line,
                        section = section,
                        tvgId = attrs["tvg-id"]?.takeIf { it.isNotBlank() },
                    )
                    when (section) {
                        Section.LIVE -> live += ch
                        Section.MOVIE -> movies += ch
                        Section.SERIES -> series += ch
                    }
                    info = null
                    groupOverride = null
                }
            }
        }
        return Content(mapOf(Section.LIVE to live, Section.MOVIE to movies, Section.SERIES to series))
    }

    /** Başlık, son tırnaktan sonraki ilk virgülden sonra gelir (başlıkta virgül olabilir). */
    private fun titleOf(extinf: String): String {
        val lastQuote = extinf.lastIndexOf('"')
        val comma = extinf.indexOf(',', startIndex = maxOf(lastQuote, 0))
        return if (comma >= 0) extinf.substring(comma + 1).trim() else ""
    }
}
