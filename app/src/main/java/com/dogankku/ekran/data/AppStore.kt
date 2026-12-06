package com.dogankku.ekran.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Kullanıcı profili: kendi favorileri, son izlenenleri ve teması olur. */
data class Profile(
    val id: String,
    val name: String,
    /** Avatar rengi / tema vurgu rengi sırası (bkz. ui/Theme.kt ACCENTS) */
    val accent: Int = 0,
    /** Saf siyah arka plan (OLED ekranlar için) */
    val amoled: Boolean = false,
    /** Çocuk profili: yetişkin kategorileri her zaman gizli, PIN ile bile açılmaz */
    val kids: Boolean = false,
)

/**
 * Yerel depolama (SharedPreferences + JSON).
 * - Profil başına veri: varsayılan profil eski anahtarları kullanır (geriye uyumlu),
 *   diğerleri "p:<profil>|" önekiyle saklanır.
 * - Xtream şifreleri Android Keystore ile şifrelenir.
 */
class AppStore(context: Context) {

    private val prefs = context.getSharedPreferences("ekran", Context.MODE_PRIVATE)

    // ================= Profiller =================

    fun profiles(): List<Profile> {
        val raw = prefs.getString("profiles", null) ?: return listOf(DEFAULT_PROFILE)
        val arr = JSONArray(raw)
        return (0 until arr.length()).map { i -> profileFrom(arr.getJSONObject(i)) }.ifEmpty { listOf(DEFAULT_PROFILE) }
    }

    fun saveProfile(p: Profile) {
        val all = profiles().let { list ->
            if (list.any { it.id == p.id }) list.map { if (it.id == p.id) p else it } else list + p
        }
        writeProfiles(all)
    }

    fun deleteProfile(id: String) {
        if (id == DEFAULT_PROFILE.id) return
        writeProfiles(profiles().filterNot { it.id == id })
        prefs.edit().apply { prefs.all.keys.filter { it.startsWith("p:$id|") }.forEach(::remove) }.apply()
        if (currentProfileId == id) currentProfileId = DEFAULT_PROFILE.id
    }

    private fun writeProfiles(list: List<Profile>) {
        prefs.edit().putString("profiles", JSONArray(list.map(::profileJson)).toString()).apply()
        touch()
    }

    var currentProfileId: String
        get() = prefs.getString("currentProfile", DEFAULT_PROFILE.id)!!
        set(v) = prefs.edit().putString("currentProfile", v).apply()

    val currentProfile: Profile
        get() = profiles().firstOrNull { it.id == currentProfileId } ?: profiles().first()

    /** Profil anahtarı: varsayılan profil önceki sürümle aynı anahtarları kullanır. */
    private fun k(base: String, profileId: String = currentProfileId) =
        if (profileId == DEFAULT_PROFILE.id) base else "p:$profileId|$base"

    // ================= Listeler =================

    fun playlists(): List<Playlist> {
        val arr = JSONArray(prefs.getString("playlists", "[]"))
        return (0 until arr.length()).map { i -> playlistFrom(arr.getJSONObject(i), decrypt = true) }
    }

    fun savePlaylist(p: Playlist) {
        writePlaylists(playlists().filterNot { it.id == p.id } + p)
    }

    private fun writePlaylists(list: List<Playlist>) {
        val arr = JSONArray()
        list.forEach { arr.put(playlistJson(it, password = SecretCrypto.encrypt(it.password))) }
        prefs.edit().putString("playlists", arr.toString()).apply()
        touch()
    }

    fun deletePlaylist(id: String) {
        writePlaylists(playlists().filterNot { it.id == id })
        prefs.edit().apply {
            prefs.all.keys.filter { it.endsWith("fav:$id") || it.endsWith("recent:$id") }.forEach(::remove)
        }.apply()
    }

    // ================= Favoriler / son izlenenler (profil başına) =================

    fun favorites(playlistId: String): Set<String> =
        prefs.getStringSet(k("fav:$playlistId"), emptySet())!!.toSet()

    fun toggleFavorite(playlistId: String, channelId: String): Set<String> {
        val set = favorites(playlistId).toMutableSet()
        if (!set.add(channelId)) set.remove(channelId)
        prefs.edit().putStringSet(k("fav:$playlistId"), set).apply()
        touch()
        return set
    }

    fun recent(playlistId: String): List<String> {
        val arr = JSONArray(prefs.getString(k("recent:$playlistId"), "[]"))
        return (0 until arr.length()).map { arr.getString(it) }
    }

    fun pushRecent(playlistId: String, channelId: String) {
        val list = (listOf(channelId) + recent(playlistId).filterNot { it == channelId }).take(30)
        prefs.edit().putString(k("recent:$playlistId"), JSONArray(list).toString()).apply()
        touch()
    }

    // ================= Kaldığın yerden devam =================

    fun position(url: String): Long = prefs.getLong("pos:${url.hashCode()}", 0L)

    fun savePosition(url: String, ms: Long) {
        prefs.edit().putLong("pos:${url.hashCode()}", ms).apply()
    }

    // ================= Ebeveyn kontrolü =================

    /** Profil başına. Çocuk profilinde her zaman false. */
    var showAdult: Boolean
        get() = !currentProfile.kids && prefs.getBoolean(k("showAdult"), false)
        set(v) = prefs.edit().putBoolean(k("showAdult"), v).apply()

    /** Ebeveyn PIN'i tüm profiller için ortaktır. */
    var pin: String?
        get() = prefs.getString("pin", null)
        set(v) = prefs.edit().putString("pin", v).apply()

    // ================= Premium önbelleği =================

    var premiumCached: Boolean
        get() = prefs.getBoolean("premium", false)
        set(v) = prefs.edit().putBoolean("premium", v).apply()

    // ================= Senkron =================

    /** Son yerel değişiklik zamanı (senkronda hangisinin yeni olduğunu anlamak için). */
    val modifiedAt: Long get() = prefs.getLong("modifiedAt", 0L)
    private fun touch() = prefs.edit().putLong("modifiedAt", System.currentTimeMillis()).apply()

    var syncSecrets: Boolean
        get() = prefs.getBoolean("syncSecrets", false)
        set(v) = prefs.edit().putBoolean("syncSecrets", v).apply()

    var syncSession: String?
        get() = prefs.getString("syncSession", null)?.let(SecretCrypto::decrypt)?.ifBlank { null }
        set(v) = prefs.edit().putString("syncSession", v?.let(SecretCrypto::encrypt)).apply()

    var lastSyncAt: Long
        get() = prefs.getLong("lastSyncAt", 0L)
        set(v) = prefs.edit().putLong("lastSyncAt", v).apply()

    /** Senkron için anlık görüntü. Şifreler yalnızca kullanıcı izin verdiyse eklenir. */
    fun exportSnapshot(): JSONObject {
        val data = JSONObject()
        prefs.all.forEach { (key, value) ->
            val base = key.substringAfter('|')
            when {
                base.startsWith("fav:") && value is Set<*> -> data.put(key, JSONArray(value.toList()))
                base.startsWith("recent:") && value is String -> data.put(key, JSONArray(value))
            }
        }
        return JSONObject()
            .put("v", 1)
            .put("updatedAt", modifiedAt)
            .put("profiles", JSONArray(profiles().map(::profileJson)))
            .put("playlists", JSONArray(playlists().map { playlistJson(it, if (syncSecrets) it.password else "") }))
            .put("data", data)
    }

    /**
     * Uzak veriyi yerelle birleştirir:
     * profiller ve listeler kimliğe göre birleşir (yeni olan alanları kazanır),
     * favoriler birleşim kümesi olur, son izlenenlerde yeni olan kazanır.
     */
    fun importSnapshot(remote: JSONObject) {
        val remoteNewer = remote.optLong("updatedAt") > modifiedAt

        // Profiller
        val rp = remote.optJSONArray("profiles")?.let { a -> (0 until a.length()).map { profileFrom(a.getJSONObject(it)) } }.orEmpty()
        val mergedProfiles = LinkedHashMap<String, Profile>().apply {
            profiles().forEach { put(it.id, it) }
            rp.forEach { if (remoteNewer || !containsKey(it.id)) put(it.id, it) }
        }

        // Listeler (uzakta şifre yoksa yereldekini koru)
        val local = playlists().associateBy { it.id }
        val rl = remote.optJSONArray("playlists")?.let { a -> (0 until a.length()).map { playlistFrom(a.getJSONObject(it), decrypt = false) } }.orEmpty()
        val mergedPlaylists = LinkedHashMap<String, Playlist>().apply {
            local.values.forEach { put(it.id, it) }
            rl.forEach { r ->
                val l = local[r.id]
                if (l == null || remoteNewer) put(r.id, if (r.password.isEmpty() && l != null) r.copy(password = l.password) else r)
            }
        }

        val editor = prefs.edit()
        remote.optJSONObject("data")?.let { data ->
            data.keys().forEach { key ->
                val base = key.substringAfter('|')
                val arr = data.optJSONArray(key) ?: return@forEach
                val remoteList = (0 until arr.length()).map { arr.getString(it) }
                when {
                    base.startsWith("fav:") -> {
                        val mine = prefs.getStringSet(key, emptySet())!!
                        editor.putStringSet(key, mine + remoteList)
                    }
                    base.startsWith("recent:") -> if (remoteNewer || !prefs.contains(key)) {
                        editor.putString(key, JSONArray(remoteList).toString())
                    }
                }
            }
        }
        editor.putString("profiles", JSONArray(mergedProfiles.values.map(::profileJson)).toString())
        editor.apply()
        writePlaylists(mergedPlaylists.values.toList())
    }

    // ================= JSON yardımcıları =================

    private fun profileJson(p: Profile) = JSONObject()
        .put("id", p.id).put("name", p.name).put("accent", p.accent).put("amoled", p.amoled).put("kids", p.kids)

    private fun profileFrom(o: JSONObject) = Profile(
        id = o.getString("id"),
        name = o.optString("name", "Profil"),
        accent = o.optInt("accent", 0),
        amoled = o.optBoolean("amoled", false),
        kids = o.optBoolean("kids", false),
    )

    private fun playlistJson(p: Playlist, password: String) = JSONObject()
        .put("id", p.id).put("name", p.name).put("type", p.type.name)
        .put("url", p.url).put("username", p.username).put("password", password)
        .put("epgUrl", p.epgUrl)

    private fun playlistFrom(o: JSONObject, decrypt: Boolean) = Playlist(
        id = o.getString("id"),
        name = o.getString("name"),
        type = SourceType.valueOf(o.getString("type")),
        url = o.getString("url"),
        username = o.optString("username"),
        password = o.optString("password").let { if (decrypt) SecretCrypto.decrypt(it) else it },
        epgUrl = o.optString("epgUrl"),
    )

    companion object {
        val DEFAULT_PROFILE = Profile(id = "default", name = "Ben")
    }
}
