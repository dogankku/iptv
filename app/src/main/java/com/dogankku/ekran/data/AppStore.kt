package com.dogankku.ekran.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Basit yerel depolama (SharedPreferences + JSON).
 * TODO: Şifreler için Android Keystore ile şifreleme; v2'de Supabase senkronu.
 */
class AppStore(context: Context) {

    private val prefs = context.getSharedPreferences("ekran", Context.MODE_PRIVATE)

    // ---- Listeler ----
    fun playlists(): List<Playlist> {
        val arr = JSONArray(prefs.getString("playlists", "[]"))
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Playlist(
                id = o.getString("id"),
                name = o.getString("name"),
                type = SourceType.valueOf(o.getString("type")),
                url = o.getString("url"),
                username = o.optString("username"),
                password = o.optString("password"),
                epgUrl = o.optString("epgUrl"),
            )
        }
    }

    fun savePlaylist(p: Playlist) {
        val all = playlists().filterNot { it.id == p.id } + p
        val arr = JSONArray()
        all.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id).put("name", it.name).put("type", it.type.name)
                    .put("url", it.url).put("username", it.username).put("password", it.password)
                    .put("epgUrl", it.epgUrl)
            )
        }
        prefs.edit().putString("playlists", arr.toString()).apply()
    }

    fun deletePlaylist(id: String) {
        val rest = playlists().filterNot { it.id == id }
        prefs.edit().putString("playlists", "[]").remove("fav:$id").remove("recent:$id").apply()
        rest.forEach(::savePlaylist)
    }

    // ---- Favoriler ----
    fun favorites(playlistId: String): Set<String> =
        prefs.getStringSet("fav:$playlistId", emptySet())!!.toSet()

    fun toggleFavorite(playlistId: String, channelId: String): Set<String> {
        val set = favorites(playlistId).toMutableSet()
        if (!set.add(channelId)) set.remove(channelId)
        prefs.edit().putStringSet("fav:$playlistId", set).apply()
        return set
    }

    // ---- Son izlenenler ----
    fun recent(playlistId: String): List<String> {
        val arr = JSONArray(prefs.getString("recent:$playlistId", "[]"))
        return (0 until arr.length()).map { arr.getString(it) }
    }

    fun pushRecent(playlistId: String, channelId: String) {
        val list = (listOf(channelId) + recent(playlistId).filterNot { it == channelId }).take(30)
        prefs.edit().putString("recent:$playlistId", JSONArray(list).toString()).apply()
    }

    // ---- Kaldığın yerden devam (film/bölüm) ----
    fun position(url: String): Long = prefs.getLong("pos:${url.hashCode()}", 0L)

    fun savePosition(url: String, ms: Long) {
        prefs.edit().putLong("pos:${url.hashCode()}", ms).apply()
    }

    // ---- Ebeveyn kontrolü ----
    var showAdult: Boolean
        get() = prefs.getBoolean("showAdult", false)
        set(v) = prefs.edit().putBoolean("showAdult", v).apply()

    var pin: String?
        get() = prefs.getString("pin", null)
        set(v) = prefs.edit().putString("pin", v).apply()
}
