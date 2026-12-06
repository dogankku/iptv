package com.dogankku.ekran.data

import com.dogankku.ekran.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/**
 * Supabase ile senkron (SDK'sız, REST):
 * - Giriş: e-postaya gelen 6 haneli kod (şifre yok)
 * - Veri: kullanıcı başına tek satır, `ekran_sync.data` JSON (RLS: herkes yalnız kendi satırını görür)
 *
 * Adres ve anahtar derlemede verilir: gradle.properties veya ortam değişkeni
 * SUPABASE_URL / SUPABASE_KEY (yayınlanabilir "publishable" anahtar).
 */
class SyncClient(private val http: OkHttpClient, private val store: AppStore) {

    private val base = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val key = BuildConfig.SUPABASE_KEY
    private val jsonType = "application/json".toMediaType()

    val configured: Boolean get() = base.isNotEmpty() && key.isNotEmpty()

    data class Session(val access: String, val refresh: String, val expiresAt: Long, val email: String)

    var session: Session?
        get() = store.syncSession?.let { s ->
            runCatching {
                val o = JSONObject(s)
                Session(o.getString("access"), o.getString("refresh"), o.getLong("expiresAt"), o.optString("email"))
            }.getOrNull()
        }
        private set(v) {
            store.syncSession = v?.let {
                JSONObject().put("access", it.access).put("refresh", it.refresh).put("expiresAt", it.expiresAt).put("email", it.email).toString()
            }
        }

    fun signOut() { session = null }

    /** E-postaya giriş kodu gönderir (yoksa hesabı oluşturur). */
    suspend fun sendCode(email: String) = withContext(Dispatchers.IO) {
        post("/auth/v1/otp", JSONObject().put("email", email.trim()).put("create_user", true), auth = null)
    }

    suspend fun verify(email: String, code: String) = withContext(Dispatchers.IO) {
        val o = post(
            "/auth/v1/verify",
            JSONObject().put("type", "email").put("email", email.trim()).put("token", code.trim()),
            auth = null,
        )
        session = sessionFrom(o, email.trim())
    }

    private fun sessionFrom(o: JSONObject, email: String) = Session(
        access = o.getString("access_token"),
        refresh = o.getString("refresh_token"),
        expiresAt = System.currentTimeMillis() + o.optLong("expires_in", 3600) * 1000,
        email = o.optJSONObject("user")?.optString("email")?.ifBlank { null } ?: email,
    )

    private fun accessToken(): String {
        val s = session ?: throw IOException("Giriş yapılmadı")
        if (System.currentTimeMillis() < s.expiresAt - 60_000) return s.access
        val o = post("/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", s.refresh), auth = null)
        val fresh = sessionFrom(o, s.email)
        session = fresh
        return fresh.access
    }

    private fun userId(token: String): String {
        // JWT gövdesindeki "sub" alanı kullanıcı kimliğidir
        val payload = token.split('.').getOrNull(1) ?: throw IOException("Geçersiz oturum")
        val json = String(android.util.Base64.decode(payload, android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP))
        return JSONObject(json).getString("sub")
    }

    /**
     * Çek → birleştir → gönder. Favoriler iki taraftan birleşir, diğer alanlarda daha yeni olan kazanır.
     * @return senkron sonrası yerel anlık görüntü zamanı
     */
    suspend fun syncNow(): Long = withContext(Dispatchers.IO) {
        val token = accessToken()
        val uid = userId(token)

        val rows = request(
            Request.Builder().url("$base/rest/v1/ekran_sync?select=data&user_id=eq.$uid").get(), token,
        )
        JSONArray(rows).optJSONObject(0)?.optJSONObject("data")?.let(store::importSnapshot)

        val snapshot = store.exportSnapshot()
        val body = JSONObject().put("user_id", uid).put("data", snapshot).toString().toRequestBody(jsonType)
        request(
            Request.Builder().url("$base/rest/v1/ekran_sync?on_conflict=user_id").post(body)
                .header("Prefer", "resolution=merge-duplicates,return=minimal"),
            token,
        )
        store.lastSyncAt = System.currentTimeMillis()
        store.lastSyncAt
    }

    private fun post(path: String, json: JSONObject, auth: String?): JSONObject {
        val text = request(Request.Builder().url(base + path).post(json.toString().toRequestBody(jsonType)), auth)
        return if (text.isBlank()) JSONObject() else JSONObject(text)
    }

    private fun request(b: Request.Builder, token: String?): String {
        if (!configured) throw IOException("Senkron yapılandırılmadı")
        val req = b.header("apikey", key).header("Authorization", "Bearer ${token ?: key}").build()
        http.newCall(req).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) {
                val msg = runCatching { JSONObject(text).let { it.optString("msg").ifBlank { it.optString("message") }.ifBlank { it.optString("error_description") } } }
                    .getOrNull()?.ifBlank { null }
                throw IOException(msg ?: "Sunucu hatası: HTTP ${r.code}")
            }
            return text
        }
    }
}
