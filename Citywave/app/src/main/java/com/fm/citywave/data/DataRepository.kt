package com.fm.citywave.data

import android.content.Context
import com.fm.citywave.model.City
import com.fm.citywave.model.CityFilter
import com.fm.citywave.model.Country
import com.fm.citywave.model.Filters
import com.fm.citywave.model.Genre
import com.fm.citywave.model.Lang
import com.fm.citywave.model.Region
import com.fm.citywave.model.SavedStation
import com.fm.citywave.model.Station
import org.json.JSONArray
import org.json.JSONObject
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.nio.charset.StandardCharsets
import kotlin.random.Random

/**
 * 索引 + 定长目录 + 字符串池。启动只解析 index.json（约 19KB），
 * 目录和字符串用 mmap，冷启动不碰 4MB 原始 JSON。
 */
class DataRepository(context: Context) {

    private val assets = context.assets
    private val keep = ArrayList<FileInputStream>()

    val countries = ArrayList<Country>(215)
    val genres = ArrayList<Genre>(11)
    val langs = ArrayList<Lang>(99)
    val regions = ArrayList<Region>(8)
    val hot = ArrayList<String>(6)
    val total: Int
    val builtAt: String
    val hlsTotal: Int

    private val catalog: ByteBuffer
    private val strings: ByteBuffer
    private val cityCache = HashMap<String, List<City>>()
    private var cityOptionsCache: List<CityFilter>? = null
    private val countryByCc = HashMap<String, Country>()
    private val countryIndexByCc = HashMap<String, Int>()
    private var citiesJson: JSONObject? = null

    init {
        val index = JSONObject(assets.open("data/index.json").use {
            String(it.readBytes(), StandardCharsets.UTF_8)
        })
        total = index.getInt("total")
        builtAt = index.optString("builtAt", "")
        hlsTotal = index.optInt("hls", 0)
        index.getJSONArray("countries").forEachObject {
            val c = Country(
                getString("cc"), getString("zh"), optString("en", ""),
                optInt("n"), optInt("cities")
            )
            countries += c
            countryByCc[c.cc] = c
            countryIndexByCc[c.cc] = countries.size - 1
        }
        index.getJSONArray("genres").forEachObject {
            genres += Genre(getString("zh"), optString("en", ""), optInt("n"))
        }
        index.getJSONArray("langs").forEachObject {
            langs += Lang(getString("zh"), optString("en", ""), optInt("n"))
        }
        index.getJSONArray("regions").forEachObject {
            regions += Region(getString("k"), getString("zh"), optInt("n"))
        }
        index.optJSONArray("hot")?.let { a ->
            for (i in 0 until a.length()) hot += a.getString(i)
        }
        catalog = open("data/catalog.bin")
        strings = open("data/strings.bin")
    }

    private fun open(name: String): ByteBuffer = try {
        val afd = assets.openFd(name)
        val fis = FileInputStream(afd.fileDescriptor)
        keep += fis
        fis.channel.map(FileChannel.MapMode.READ_ONLY, afd.startOffset, afd.length)
            .order(ByteOrder.LITTLE_ENDIAN)
    } catch (e: Exception) {
        ByteBuffer.wrap(assets.open(name).use { it.readBytes() }).order(ByteOrder.LITTLE_ENDIAN)
    }

    val size: Int get() = catalog.capacity() / REC

    fun country(cc: String): Country? = countryByCc[cc]
    fun countryIndex(cc: String): Int = countryIndexByCc[cc] ?: -1

    fun countryList(mode: Int): List<Country> = when (mode) {
        1 -> countries.sortedByDescending { it.n }
        2 -> countries.sortedBy { it.en.ifEmpty { it.zh } }
        else -> {
            val china = countryByCc["CN"]
            val rest = countries.filter { it.cc != "CN" }.sortedByDescending { it.n }
            if (china != null) listOf(china) + rest else rest
        }
    }

    fun cities(cc: String): List<City> = cityCache.getOrPut(cc) {
        val root = citiesJson ?: JSONObject(
            assets.open("data/cities.json").use { String(it.readBytes(), StandardCharsets.UTF_8) }
        ).also { citiesJson = it }
        val arr = root.optJSONArray(cc) ?: return@getOrPut emptyList()
        val out = ArrayList<City>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out += City(
                i, o.optString("raw"), o.optString("zh"), o.optInt("n"), o.optString("kind")
            )
        }
        out
    }

    fun station(index: Int): Station {
        val p = index * REC
        val c = catalog.getShort(p).toInt() and 0xFFFF
        val g = catalog.get(p + 2).toInt() and 0xFF
        val l = catalog.get(p + 3).toInt() and 0xFF
        val region = catalog.get(p + 4).toInt() and 0xFF
        val flags = catalog.get(p + 5).toInt() and 0xFF
        val pop = catalog.get(p + 6).toInt() and 0xFF
        val prec = catalog.get(p + 7).toInt() and 0xFF
        val br = catalog.getShort(p + 8).toInt() and 0xFFFF
        val city = catalog.getShort(p + 10).toInt() and 0xFFFF
        val off = catalog.getInt(p + 12)
        val name = cstr(off)
        val url = cstr(off + name.toByteArray(StandardCharsets.UTF_8).size + 1)
        val id = cstr(off + name.toByteArray(StandardCharsets.UTF_8).size + 1 +
            url.toByteArray(StandardCharsets.UTF_8).size + 1)
        val cc = countries[c].cc
        val cityList = cities(cc)
        // 「其他与全国」这类兜底分组不当城市显示
        val cityName = if (city < cityList.size && prec <= 2 && cityList[city].kind != "none") {
            cityList[city].name
        } else ""
        return Station(
            index = index, id = id, name = name, url = url, cc = cc,
            countryZh = countries[c].zh, cityZh = cityName,
            genreZh = genres[g].zh, langZh = langs[l].zh,
            regionZh = regions.getOrNull(region)?.zh ?: regions.last().zh,
            br = br, flags = flags, prec = prec, pop = pop, genre = g, lang = l,
        )
    }

    // ---------------------------------------------------------------- 搜索

    @Volatile
    private var nameIndex: Array<String>? = null

    /**
     * 台名索引：33,583 条只建一次（约 200~500ms），之后每敲一个字只是扫字符串。
     * 放在启动线程里预热，避免第一次搜索时卡一下。
     */
    fun warmSearch() {
        index()
    }

    private fun index(): Array<String> = nameIndex ?: synchronized(this) {
        nameIndex ?: Array(size) { i -> cstr(catalog.getInt(i * REC + 12)).lowercase() }
            .also { nameIndex = it }
    }

    /** 按台名模糊匹配，命中多的排前面。 */
    fun search(query: String, limit: Int = 300): IntArray {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return IntArray(0)
        val names = index()
        val hits = ArrayList<Int>(64)
        for (i in names.indices) {
            if (names[i].contains(q)) {
                hits += i
                if (hits.size >= 4000) break
            }
        }
        if (hits.isEmpty()) return IntArray(0)
        // 完全前缀命中的排前面，再按热度
        val prefix = ArrayList<Int>(hits.size)
        val rest = ArrayList<Int>(hits.size)
        for (i in hits) if (names[i].startsWith(q)) prefix += i else rest += i
        val ordered = ArrayList<Int>(hits.size)
        ordered.addAll(sortedByHeat(prefix).toList())
        ordered.addAll(sortedByHeat(rest).toList())
        return ordered.take(limit).toIntArray()
    }

    fun saved(s: SavedStation): Station = Station(
        index = -1, id = s.id, name = s.name, url = s.url, cc = s.cc,
        countryZh = s.countryZh, cityZh = s.cityZh, genreZh = s.genreZh,
        langZh = s.langZh, regionZh = "", br = s.br, flags = s.flags,
        prec = s.prec, pop = s.pop,
    )

    fun toSaved(s: Station, ts: Long = System.currentTimeMillis()) = SavedStation(
        id = s.id, url = s.url, name = s.name, cc = s.cc, countryZh = s.countryZh,
        cityZh = s.cityZh, genreZh = s.genreZh, langZh = s.langZh, br = s.br,
        flags = s.flags, prec = s.prec, pop = s.pop, ts = ts,
    )

    fun countryStations(cc: String): IntArray {
        val ci = countryIndex(cc)
        if (ci < 0) return IntArray(0)
        val out = ArrayList<Int>(256)
        for (i in 0 until size) {
            if ((catalog.getShort(i * REC).toInt() and 0xFFFF) == ci) out += i
        }
        return sortedByHeat(out)
    }

    fun cityStations(cc: String, city: Int): IntArray {
        val ci = countryIndex(cc)
        if (ci < 0) return IntArray(0)
        val out = ArrayList<Int>(64)
        for (i in 0 until size) {
            val p = i * REC
            if ((catalog.getShort(p).toInt() and 0xFFFF) == ci &&
                (catalog.getShort(p + 10).toInt() and 0xFFFF) == city
            ) out += i
        }
        return sortedByHeat(out)
    }

    fun matches(index: Int, f: Filters): Boolean {
        val p = index * REC
        if (f.genres.isNotEmpty() && (catalog.get(p + 2).toInt() and 0xFF) !in f.genres) return false
        if (f.langs.isNotEmpty() && (catalog.get(p + 3).toInt() and 0xFF) !in f.langs) return false
        if (f.countries.isNotEmpty() &&
            (catalog.getShort(p).toInt() and 0xFFFF) !in f.countries
        ) return false
        if (f.cities.isNotEmpty() && cityKey(index) !in f.cities) return false
        if (f.hlsOnly && (catalog.get(p + 5).toInt() and 1) == 0) return false
        return true
    }

    /** 城市列用的键：国家 ISO2 + 城市下标。 */
    private fun cityKey(index: Int): String {
        val p = index * REC
        val c = catalog.getShort(p).toInt() and 0xFFFF
        val city = catalog.getShort(p + 10).toInt() and 0xFFFF
        return "${countries[c].cc}:$city"
    }

    /**
     * 城市列的候选项。选了国家就只列这些国家的城市，没选就按台数取全球前 N。
     * 数据来自 cities.json 自带的分组台数，不用再扫目录。
     */
    fun cityOptions(selected: Set<Int>, limit: Int): List<CityFilter> {
        val all = cityOptionsCache ?: buildCityOptions().also { cityOptionsCache = it }
        if (selected.isEmpty()) return all.take(limit)
        val wanted = selected.mapNotNull { countries.getOrNull(it)?.cc }.toHashSet()
        return all.filter { it.cc in wanted }.take(limit)
    }

    private fun buildCityOptions(): List<CityFilter> {
        val out = ArrayList<CityFilter>(4096)
        countries.forEach { c ->
            cities(c.cc).forEach { city ->
                if (city.n <= 0 || city.isOthers) return@forEach
                out += CityFilter(c.cc, city.index, city.name, city.n, c.zh)
            }
        }
        return out.sortedWith(
            compareByDescending<CityFilter> { it.n }.thenBy { it.name }
        )
    }

    fun count(f: Filters): Int {
        if (f.isDefault) return total
        var n = 0
        for (i in 0 until size) if (matches(i, f)) n++
        return n
    }

    /** 国家页的类型/码率筛选：只扫定长目录，不构造 Station。 */
    fun countryCounts(genre: Int, minBr: Int): IntArray {
        val out = IntArray(countries.size)
        for (i in 0 until size) {
            val p = i * REC
            if (genre >= 0 && (catalog.get(p + 2).toInt() and 0xFF) != genre) continue
            if (minBr > 0 && (catalog.getShort(p + 8).toInt() and 0xFFFF) < minBr) continue
            out[catalog.getShort(p).toInt() and 0xFFFF]++
        }
        return out
    }

    fun filtered(f: Filters): IntArray {
        if (f.isDefault) return IntArray(size) { it }
        val out = ArrayList<Int>(1024)
        for (i in 0 until size) if (matches(i, f)) out += i
        return sortedByHeat(out)
    }

    /** 随机听：优先选「已探 CORS + 码率够」的，其次热度 ≥3，最后兜底全量。 */
    fun random(f: Filters): Station? {
        val t1 = ArrayList<Int>()
        val t2 = ArrayList<Int>()
        val t3 = ArrayList<Int>()
        for (i in 0 until size) {
            if (!matches(i, f)) continue
            val p = i * REC
            val fl = catalog.get(p + 5).toInt() and 0xFF
            val br = catalog.getShort(p + 8).toInt() and 0xFFFF
            val pop = catalog.get(p + 6).toInt() and 0xFF
            t3 += i
            if (pop >= 3) t2 += i
            if (fl and 8 != 0 && (br >= 128 || br == 0)) t1 += i
        }
        val pool = when {
            t1.isNotEmpty() -> t1
            t2.isNotEmpty() -> t2
            else -> t3
        }
        if (pool.isEmpty()) return null
        return station(pool[Random.nextInt(pool.size)])
    }

    fun randomFrom(indices: IntArray): Station? {
        if (indices.isEmpty()) return null
        return station(indices[Random.nextInt(indices.size)])
    }

    private fun sortedByHeat(src: List<Int>): IntArray =
        src.sortedWith(
            compareByDescending<Int> { catalog.get(it * REC + 6).toInt() and 0xFF }
                .thenByDescending { catalog.getShort(it * REC + 8).toInt() and 0xFFFF }
        ).toIntArray()

    private fun cstr(off: Int): String {
        var p = off
        while (p < strings.capacity() && strings.get(p).toInt() != 0) p++
        val bytes = ByteArray(p - off)
        // Android 的 ByteBuffer 没有绝对批量 get，只能逐个取（每台几十字节，够用）。
        for (i in bytes.indices) bytes[i] = strings.get(off + i)
        return String(bytes, StandardCharsets.UTF_8)
    }

    private inline fun JSONArray.forEachObject(block: JSONObject.() -> Unit) {
        for (i in 0 until length()) getJSONObject(i).block()
    }

    companion object {
        private const val REC = 16
    }
}
