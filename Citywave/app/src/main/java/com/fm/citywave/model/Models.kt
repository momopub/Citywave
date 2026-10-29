package com.fm.citywave.model

data class Country(
    val cc: String,
    val zh: String,
    val en: String,
    val n: Int,
    val cities: Int,
)

data class Genre(val zh: String, val en: String, val n: Int)
data class Lang(val zh: String, val en: String, val n: Int)
data class Region(val key: String, val zh: String, val n: Int)

data class City(
    val index: Int,
    val raw: String,
    val zh: String,
    val n: Int,
    val kind: String,
) {
    val name: String get() = zh.ifEmpty { raw }
    val isOthers: Boolean get() = kind == "none"
}

/** 筛选面板里「城市」列的候选项，带国家信息方便定位。 */
data class CityFilter(
    val cc: String,
    val index: Int,
    val name: String,
    val n: Int,
    val countryZh: String,
) {
    val key: String get() = "$cc:$index"
}

/** 一行电台在界面上需要的东西；来自 catalog 或收藏快照。 */
data class Station(
    val index: Int,
    val id: String,
    val name: String,
    val url: String,
    val cc: String,
    val countryZh: String,
    val cityZh: String,
    val genreZh: String,
    val langZh: String,
    val regionZh: String,
    val br: Int,
    val flags: Int,
    val prec: Int,
    val pop: Int,
    val genre: Int = -1,
    val lang: Int = -1,
) {
    val isHls: Boolean get() = flags and 1 != 0
    val bitrate: String get() = if (br > 0) "${br}k" else "码率未知"
}

data class SavedStation(
    val id: String,
    val url: String,
    val name: String,
    val cc: String,
    val countryZh: String,
    val cityZh: String,
    val genreZh: String,
    val langZh: String,
    val br: Int,
    val flags: Int,
    val prec: Int,
    val pop: Int,
    val ts: Long,
)

data class Filters(
    val genres: Set<Int> = emptySet(),
    val langs: Set<Int> = emptySet(),
    val countries: Set<Int> = emptySet(),
    /** 城市用 "ISO2:城市下标" 做键，跨国家也不会撞。 */
    val cities: Set<String> = emptySet(),
    val hlsOnly: Boolean = false,
) {
    val activeCount: Int
        get() = (if (genres.isNotEmpty()) 1 else 0) +
            (if (langs.isNotEmpty()) 1 else 0) +
            (if (countries.isNotEmpty()) 1 else 0) +
            (if (cities.isNotEmpty()) 1 else 0) +
            (if (hlsOnly) 1 else 0)

    val isDefault: Boolean
        get() = genres.isEmpty() && langs.isEmpty() && countries.isEmpty() &&
            cities.isEmpty() && !hlsOnly
}
