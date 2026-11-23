package com.fm.citywave.data

import android.content.Context
import com.fm.citywave.model.Filters
import com.fm.citywave.model.SavedStation
import org.json.JSONArray
import org.json.JSONObject

class Store(context: Context) {

    private val prefs = context.getSharedPreferences("citywave", Context.MODE_PRIVATE)

    fun favorites(): List<SavedStation> = read("favs")
    fun recents(): List<SavedStation> = read("recents")

    fun isFavorite(id: String, url: String): Boolean =
        favorites().any { it.id == id || it.url == url }

    /** 返回操作后是否处于收藏状态。 */
    fun toggleFavorite(s: SavedStation): Boolean {
        val list = favorites().toMutableList()
        val hit = list.indexOfFirst { it.id == s.id || it.url == s.url }
        return if (hit >= 0) {
            list.removeAt(hit)
            write("favs", list)
            false
        } else {
            list.add(0, s)
            write("favs", list)
            true
        }
    }

    fun pushRecent(s: SavedStation) {
        val list = recents().toMutableList()
        list.removeAll { it.id == s.id || it.url == s.url }
        list.add(0, s)
        write("recents", list.take(30))
    }

    var lastStation: SavedStation?
        get() = prefs.getString("last", null)?.let {
            runCatching { fromJson(JSONObject(it)) }.getOrNull()
        }
        set(value) {
            prefs.edit().apply {
                if (value == null) remove("last") else putString("last", toJson(value).toString())
            }.apply()
        }

    var lastCountry: String
        get() = prefs.getString("lastCountry", "CN") ?: "CN"
        set(value) = prefs.edit().putString("lastCountry", value).apply()

    var countrySort: Int
        get() = prefs.getInt("countrySort", 0)
        set(value) = prefs.edit().putInt("countrySort", value).apply()

    /**
     * 随机听范围：选中的国家 ISO2。空集合 = 不限国家。
     * 和筛选面板里的国家条件是「取交集」关系，这里只负责范围本身。
     */
    var randomCountries: Set<String>
        get() = prefs.getStringSet("randomCcs", null)?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet("randomCcs", value).apply()

    /** 无操作后进屏保的分钟数；0 = 关闭。 */
    var screensaverMinutes: Int
        get() = prefs.getInt("screensaverMin", 10)
        set(value) = prefs.edit().putInt("screensaverMin", value.coerceAtLeast(0)).apply()

    var filters: Filters
        get() = prefs.getString("filters", null)?.let { raw ->
            runCatching {
                val o = JSONObject(raw)
                Filters(
                    genres = o.optJSONArray("g").toIntSet(),
                    langs = o.optJSONArray("l").toIntSet(),
                    countries = o.optJSONArray("cs").toIntSet(),
                    cities = o.optJSONArray("ct").toStringSet(),
                    hlsOnly = o.optBoolean("h", false),
                )
            }.getOrNull()
        } ?: Filters()
        set(value) {
            val o = JSONObject()
                .put("g", JSONArray(value.genres.toList().sorted()))
                .put("l", JSONArray(value.langs.toList().sorted()))
                .put("cs", JSONArray(value.countries.toList().sorted()))
                .put("ct", JSONArray(value.cities.toList().sorted()))
                .put("h", value.hlsOnly)
            prefs.edit().putString("filters", o.toString()).apply()
        }

    fun clearFavorites() = prefs.edit().remove("favs").apply()
    fun clearRecents() = prefs.edit().remove("recents").apply()

    private fun read(key: String): List<SavedStation> = runCatching {
        val raw = prefs.getString(key, null) ?: return emptyList()
        val arr = JSONArray(raw)
        (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    private fun write(key: String, list: List<SavedStation>) {
        val arr = JSONArray()
        list.forEach { arr.put(toJson(it)) }
        prefs.edit().putString(key, arr.toString()).apply()
    }

    private fun toJson(s: SavedStation) = JSONObject()
        .put("id", s.id).put("url", s.url).put("name", s.name).put("cc", s.cc)
        .put("cz", s.countryZh).put("ct", s.cityZh).put("gz", s.genreZh)
        .put("lz", s.langZh).put("br", s.br).put("fl", s.flags)
        .put("pr", s.prec).put("po", s.pop).put("ts", s.ts)

    private fun fromJson(o: JSONObject) = SavedStation(
        id = o.optString("id"), url = o.optString("url"), name = o.optString("name"),
        cc = o.optString("cc"), countryZh = o.optString("cz"), cityZh = o.optString("ct"),
        genreZh = o.optString("gz"), langZh = o.optString("lz"),
        br = o.optInt("br"), flags = o.optInt("fl"), prec = o.optInt("pr"),
        pop = o.optInt("po"), ts = o.optLong("ts"),
    )

    private fun JSONArray?.toIntSet(): Set<Int> {
        if (this == null) return emptySet()
        return (0 until length()).map { getInt(it) }.toSet()
    }

    private fun JSONArray?.toStringSet(): Set<String> {
        if (this == null) return emptySet()
        return (0 until length()).map { getString(it) }.toSet()
    }
}
