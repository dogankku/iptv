package com.dogankku.ekran.data

enum class SourceType { M3U, XTREAM }

enum class Section(val title: String) {
    LIVE("Canlı TV"),
    MOVIE("Filmler"),
    SERIES("Diziler"),
}

/** Kullanıcının eklediği kaynak. Uygulama hiçbir içerik barındırmaz. */
data class Playlist(
    val id: String,
    val name: String,
    val type: SourceType,
    /** M3U: liste adresi veya file:// yolu. Xtream: sunucu adresi (http://host:port) */
    val url: String,
    val username: String = "",
    val password: String = "",
)

/**
 * Tek bir oynatılabilir öğe (kanal, film, bölüm) ya da dizi kartı.
 * Dizi kartında [seriesId] doludur ve [streamUrl] boştur: tıklanınca bölümler yüklenir.
 */
data class Channel(
    val id: String,
    val name: String,
    val logo: String?,
    val group: String,
    val streamUrl: String,
    val section: Section,
    val tvgId: String? = null,
    val seriesId: String? = null,
) {
    val isSeriesCard: Boolean get() = seriesId != null && streamUrl.isEmpty()
}

data class Content(val items: Map<Section, List<Channel>>) {
    operator fun get(section: Section): List<Channel> = items[section].orEmpty()
}

/** Yetişkin kategorilerini tanımak için basit filtre. Varsayılan olarak gizlenir. */
val ADULT_REGEX = Regex("(?i)(xxx|adult|18\\+|\\+18|yeti[sş]kin|porn|for adults)")

fun Channel.isAdult(): Boolean = ADULT_REGEX.containsMatchIn(group)
