package com.dogankku.ekran.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dogankku.ekran.App
import com.dogankku.ekran.PlaybackQueue
import com.dogankku.ekran.data.Catchup
import com.dogankku.ekran.data.Channel
import com.dogankku.ekran.data.EpgData
import com.dogankku.ekran.data.Programme
import com.dogankku.ekran.data.Content
import com.dogankku.ekran.data.Playlist
import com.dogankku.ekran.data.Premium
import com.dogankku.ekran.data.PremiumFeature
import com.dogankku.ekran.data.Profile
import com.dogankku.ekran.data.Recording
import com.dogankku.ekran.data.Section
import com.dogankku.ekran.data.SourceType
import com.dogankku.ekran.data.isAdult
import com.dogankku.ekran.player.MultiViewActivity
import com.dogankku.ekran.player.PlayerActivity
import android.app.Activity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface Screen {
    data object Playlists : Screen
    data object AddPlaylist : Screen
    data object Browse : Screen
    data object Guide : Screen
    data class Episodes(val series: Channel) : Screen
    data object Profiles : Screen
    data object Settings : Screen
    data object Recordings : Screen
}

data class SyncState(
    val email: String? = null,
    val codeSentTo: String? = null,
    val busy: Boolean = false,
    val error: String? = null,
    val lastSync: Long = 0,
)

const val GROUP_ALL = "__all"
const val GROUP_FAV = "__fav"
const val GROUP_RECENT = "__recent"

data class BrowseState(
    val loading: Boolean = false,
    val error: String? = null,
    val content: Content? = null,
    val section: Section = Section.LIVE,
    val group: String = GROUP_ALL,
    val query: String = "",
    val favorites: Set<String> = emptySet(),
    val recent: List<String> = emptyList(),
)

data class EpisodesState(val loading: Boolean = true, val items: List<Channel> = emptyList(), val error: String? = null)

data class AddState(val busy: Boolean = false, val error: String? = null)

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val store = (app as App).store
    private val repo = (app as App).repository
    private val premiumMgr = (app as App).premium
    private val recStore = (app as App).recordings
    private val syncClient = (app as App).sync

    val premium: StateFlow<Boolean> = premiumMgr.active
    val premiumPrice: StateFlow<String?> = premiumMgr.price

    /** Gösterilecek Premium tanıtımı (null = kapalı). */
    private val _paywall = MutableStateFlow<PremiumFeature?>(null)
    val paywall: StateFlow<PremiumFeature?> = _paywall.asStateFlow()

    private val _profiles = MutableStateFlow(store.profiles())
    val profiles: StateFlow<List<Profile>> = _profiles.asStateFlow()
    private val _profile = MutableStateFlow(store.currentProfile)
    val profile: StateFlow<Profile> = _profile.asStateFlow()

    private val _recordings = MutableStateFlow<List<Recording>>(emptyList())
    val recordings: StateFlow<List<Recording>> = _recordings.asStateFlow()

    private val _sync = MutableStateFlow(SyncState(email = syncClient.session?.email, lastSync = store.lastSyncAt))
    val sync: StateFlow<SyncState> = _sync.asStateFlow()
    val syncConfigured: Boolean get() = syncClient.configured
    val syncSecrets: Boolean get() = store.syncSecrets

    private val _playlists = MutableStateFlow(store.playlists())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    private val stack = ArrayDeque<Screen>().apply { add(Screen.Playlists) }
    private val _screen = MutableStateFlow<Screen>(Screen.Playlists)
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    private val _browse = MutableStateFlow(BrowseState())
    val browse: StateFlow<BrowseState> = _browse.asStateFlow()

    private val _episodes = MutableStateFlow(EpisodesState())
    val episodes: StateFlow<EpisodesState> = _episodes.asStateFlow()

    private val _add = MutableStateFlow(AddState())
    val add: StateFlow<AddState> = _add.asStateFlow()

    private val _epg = MutableStateFlow(EpgData.EMPTY)
    val epg: StateFlow<EpgData> = _epg.asStateFlow()

    /** Çoklu ekran için seçilen canlı kanallar (en fazla 4). */
    private val _multi = MutableStateFlow<List<Channel>?>(null)
    val multi: StateFlow<List<Channel>?> = _multi.asStateFlow()

    private val _showAdult = MutableStateFlow(store.showAdult)
    val showAdult: StateFlow<Boolean> = _showAdult.asStateFlow()

    var current: Playlist? = null
        private set

    init {
        if (_profiles.value.size > 1) push(Screen.Profiles)
        else _playlists.value.singleOrNull()?.let(::open) // Tek liste varsa doğrudan aç
    }

    // ---------- Gezinme ----------
    private fun push(s: Screen) { stack.addLast(s); _screen.value = s }

    fun back(): Boolean {
        if (stack.size <= 1) return false
        stack.removeLast()
        _screen.value = stack.last()
        return true
    }

    fun openAdd() { _add.value = AddState(); push(Screen.AddPlaylist) }

    fun open(p: Playlist) {
        current = p
        _browse.value = BrowseState()
        _epg.value = repo.cachedEpg(p.id) ?: EpgData.EMPTY
        _multi.value = null
        push(Screen.Browse)
        load(force = false)
    }

    fun load(force: Boolean) {
        val p = current ?: return
        viewModelScope.launch {
            _browse.update { it.copy(loading = true, error = null) }
            runCatching { repo.load(p, force) }
                .onSuccess { c ->
                    _browse.update {
                        it.copy(loading = false, content = c, favorites = store.favorites(p.id), recent = store.recent(p.id))
                    }
                    loadEpg(p, c, force)
                }
                .onFailure { e -> _browse.update { it.copy(loading = false, error = e.message ?: "Bilinmeyen hata") } }
        }
    }

    private fun loadEpg(p: Playlist, c: Content, force: Boolean) {
        viewModelScope.launch {
            // EPG hatası listeyi engellemesin: sessizce boş kalır
            runCatching { repo.loadEpg(p, c, force) }.onSuccess { if (current?.id == p.id) _epg.value = it }
        }
    }

    fun openGuide() = push(Screen.Guide)

    // ---------- Filtreler ----------
    fun setSection(s: Section) = _browse.update { it.copy(section = s, group = GROUP_ALL, query = "") }
    fun setGroup(g: String) = _browse.update { it.copy(group = g) }
    fun setQuery(q: String) = _browse.update { it.copy(query = q) }

    fun groups(state: BrowseState, adult: Boolean): List<String> =
        state.content?.get(state.section).orEmpty()
            .asSequence()
            .filter { adult || !it.isAdult() }
            .map { it.group }
            .distinct()
            .toList()

    fun visible(state: BrowseState, adult: Boolean): List<Channel> {
        val all = state.content?.get(state.section).orEmpty().filter { adult || !it.isAdult() }
        val byGroup = when (state.group) {
            GROUP_ALL -> all
            GROUP_FAV -> all.filter { it.id in state.favorites }
            GROUP_RECENT -> {
                val byId = all.associateBy { it.id }
                state.recent.mapNotNull { byId[it] }
            }
            else -> all.filter { it.group == state.group }
        }
        val q = state.query.trim()
        return if (q.isEmpty()) byGroup else byGroup.filter { it.name.contains(q, ignoreCase = true) }
    }

    fun toggleFavorite(ch: Channel) {
        val p = current ?: return
        val favs = store.toggleFavorite(p.id, ch.id)
        _browse.update { it.copy(favorites = favs) }
    }

    // ---------- Oynatma ----------
    fun play(context: Context, list: List<Channel>, index: Int) {
        val ch = list.getOrNull(index) ?: return
        val p = current ?: return
        if (ch.isSeriesCard) { openSeries(ch); return }
        store.pushRecent(p.id, ch.id)
        _browse.update { it.copy(recent = store.recent(p.id)) }
        PlaybackQueue.set(list, index)
        PlaybackQueue.epg = _epg.value
        context.startActivity(Intent(context, PlayerActivity::class.java))
    }

    private fun openSeries(series: Channel) {
        val p = current ?: return
        _episodes.value = EpisodesState()
        push(Screen.Episodes(series))
        viewModelScope.launch {
            runCatching { repo.episodes(p, series) }
                .onSuccess { _episodes.value = EpisodesState(loading = false, items = it) }
                .onFailure { _episodes.value = EpisodesState(loading = false, error = it.message) }
        }
    }

    /** Rehberden programa tıklama: yayındaysa canlı, geçmişteyse catch-up. */
    fun playProgramme(context: Context, list: List<Channel>, index: Int, prog: Programme): Boolean {
        val ch = list.getOrNull(index) ?: return false
        val now = System.currentTimeMillis()
        return when {
            prog.isLive(now) -> { play(context, list, index); true }
            prog.stop <= now && Catchup.isAvailable(ch, prog.start, now) -> {
                val url = Catchup.url(ch, prog.start, prog.stop, now) ?: return false
                val replay = ch.copy(
                    id = "catchup:${ch.id}:${prog.start}",
                    name = "${ch.name} · ${prog.title}",
                    streamUrl = url,
                    section = Section.MOVIE, // ileri/geri sarılabilsin
                )
                PlaybackQueue.set(listOf(replay), 0)
                context.startActivity(Intent(context, PlayerActivity::class.java))
                true
            }
            else -> false
        }
    }

    // ---------- Çoklu ekran ----------
    fun toggleMultiMode() { _multi.value = if (_multi.value == null) emptyList() else null }

    fun toggleMultiPick(ch: Channel) {
        val cur = _multi.value ?: return
        val max = if (premium.value) 4 else Premium.FREE_MULTIVIEW
        _multi.value = when {
            cur.any { it.id == ch.id } -> cur.filterNot { it.id == ch.id }
            cur.size >= max -> { if (!premium.value) _paywall.value = PremiumFeature.MULTIVIEW; cur }
            else -> cur + ch
        }
    }

    fun startMulti(context: Context) {
        val picks = _multi.value?.takeIf { it.isNotEmpty() } ?: return
        MultiViewActivity.channels = picks
        _multi.value = null
        context.startActivity(Intent(context, MultiViewActivity::class.java))
    }

    // ---------- Liste ekleme / silme ----------
    fun addM3uUrl(name: String, url: String, epgUrl: String = "") {
        if (url.isBlank()) { _add.value = AddState(error = "Liste adresi gerekli"); return }
        finishAdd(Playlist(newId(), name.ifBlank { "M3U Listem" }, SourceType.M3U, url.trim(), epgUrl = epgUrl.trim()))
    }

    fun addM3uFile(name: String, uri: Uri, epgUrl: String = "") {
        viewModelScope.launch {
            _add.value = AddState(busy = true)
            val id = newId()
            runCatching { repo.importM3uFile(uri, id) }
                .onSuccess { path -> finishAdd(Playlist(id, name.ifBlank { "M3U Dosyam" }, SourceType.M3U, path, epgUrl = epgUrl.trim())) }
                .onFailure { _add.value = AddState(error = it.message ?: "Dosya okunamadı") }
        }
    }

    fun addXtream(name: String, server: String, user: String, pass: String, epgUrl: String = "") {
        if (server.isBlank() || user.isBlank() || pass.isBlank()) {
            _add.value = AddState(error = "Sunucu, kullanıcı adı ve şifre gerekli"); return
        }
        val p = Playlist(newId(), name.ifBlank { "Xtream" }, SourceType.XTREAM, server.trim(), user.trim(), pass.trim(), epgUrl.trim())
        viewModelScope.launch {
            _add.value = AddState(busy = true)
            runCatching { repo.checkXtream(p) }
                .onSuccess { ok ->
                    if (ok) finishAdd(p) else _add.value = AddState(error = "Giriş başarısız: bilgileri kontrol edin")
                }
                .onFailure { _add.value = AddState(error = "Sunucuya ulaşılamadı: ${it.message}") }
        }
    }

    private fun finishAdd(p: Playlist) {
        store.savePlaylist(p)
        _playlists.value = store.playlists()
        _add.value = AddState()
        back() // ekleme ekranını kapat
        open(p)
    }

    fun delete(p: Playlist) {
        store.deletePlaylist(p.id)
        repo.forget(p.id)
        _playlists.value = store.playlists()
    }

    // ---------- Ebeveyn kontrolü ----------
    val hasPin: Boolean get() = store.pin != null

    /** PIN doğruysa (veya ilk kez belirleniyorsa) yetişkin görünürlüğünü değiştirir. */
    fun toggleAdult(pin: String): Boolean {
        val saved = store.pin
        if (saved == null) store.pin = pin else if (saved != pin) return false
        val v = !store.showAdult
        store.showAdult = v
        _showAdult.value = v
        return true
    }

    private fun newId() = UUID.randomUUID().toString().take(8)

    // =================== Premium ===================

    /** Özellik Premium değilse tanıtımı açar ve false döner. */
    fun requirePremium(f: PremiumFeature): Boolean {
        if (premium.value) return true
        _paywall.value = f
        return false
    }

    fun showPaywall(f: PremiumFeature? = PremiumFeature.RECORDING) { _paywall.value = f }
    fun dismissPaywall() { _paywall.value = null }

    fun buy(activity: Activity): Boolean = premiumMgr.buy(activity)

    // =================== Profiller ===================

    fun openSettings() = push(Screen.Settings)
    fun openProfiles() = push(Screen.Profiles)

    fun selectProfile(p: Profile) {
        store.currentProfileId = p.id
        _profile.value = store.currentProfile
        _showAdult.value = store.showAdult
        current?.let { pl -> _browse.update { it.copy(favorites = store.favorites(pl.id), recent = store.recent(pl.id)) } }
        // Profil seçiminden sonra kök ekrana dön
        while (stack.size > 1 && stack.last() == Screen.Profiles) stack.removeLast()
        _screen.value = stack.last()
        if (_screen.value == Screen.Playlists) _playlists.value.singleOrNull()?.let(::open)
    }

    /** @return kaydedildiyse true; Premium gerekiyorsa tanıtımı açar. */
    fun saveProfile(id: String?, name: String, accent: Int, amoled: Boolean, kids: Boolean): Boolean {
        val isNew = id == null
        if (isNew && !requirePremium(PremiumFeature.PROFILES)) return false
        if ((accent != 0 || amoled) && !requirePremium(PremiumFeature.THEMES)) return false
        val p = Profile(id ?: UUID.randomUUID().toString().take(8), name.ifBlank { "Profil" }, accent, amoled, kids)
        store.saveProfile(p)
        _profiles.value = store.profiles()
        if (p.id == store.currentProfileId) {
            _profile.value = p
            _showAdult.value = store.showAdult
        }
        return true
    }

    fun deleteProfile(p: Profile) {
        store.deleteProfile(p.id)
        _profiles.value = store.profiles()
        _profile.value = store.currentProfile
        _showAdult.value = store.showAdult
    }

    // =================== Kayıtlar ===================

    fun openRecordings() { refreshRecordings(); push(Screen.Recordings) }

    fun refreshRecordings() { _recordings.value = recStore.all() }

    /** Ekran açıkken kayıt durumunu tazeler. */
    suspend fun watchRecordings() {
        while (true) { refreshRecordings(); delay(3_000) }
    }

    val canScheduleExact: Boolean get() = recStore.canScheduleExact()

    /** Programı kaydet: yayındaysa hemen başlar, ileri tarihliyse planlanır. */
    fun record(ch: Channel, title: String, start: Long, end: Long): Boolean {
        if (!requirePremium(PremiumFeature.RECORDING)) return false
        recStore.schedule(ch, title, maxOf(start, System.currentTimeMillis()), end)
        refreshRecordings()
        return true
    }

    fun stopRecording(r: Recording) { recStore.stop(r.id); refreshRecordings() }
    fun deleteRecording(r: Recording) { recStore.delete(r.id); refreshRecordings() }

    fun playRecording(context: Context, r: Recording) {
        val ch = Channel(
            id = "rec:${r.id}", name = "${r.channelName} · ${r.title}", logo = null, group = "Kayıtlar",
            streamUrl = android.net.Uri.fromFile(java.io.File(r.file)).toString(), section = Section.MOVIE,
        )
        PlaybackQueue.set(listOf(ch), 0)
        context.startActivity(Intent(context, PlayerActivity::class.java))
    }

    // =================== Senkron ===================

    fun syncSendCode(email: String) {
        if (!requirePremium(PremiumFeature.SYNC)) return
        if (!email.contains('@')) { _sync.update { it.copy(error = "Geçerli bir e-posta girin") }; return }
        viewModelScope.launch {
            _sync.update { it.copy(busy = true, error = null) }
            runCatching { syncClient.sendCode(email) }
                .onSuccess { _sync.update { it.copy(busy = false, codeSentTo = email.trim()) } }
                .onFailure { e -> _sync.update { it.copy(busy = false, error = e.message) } }
        }
    }

    fun syncVerify(code: String) {
        val email = _sync.value.codeSentTo ?: return
        viewModelScope.launch {
            _sync.update { it.copy(busy = true, error = null) }
            runCatching { syncClient.verify(email, code) }
                .onSuccess {
                    _sync.update { it.copy(busy = false, codeSentTo = null, email = syncClient.session?.email) }
                    syncNow()
                }
                .onFailure { e -> _sync.update { it.copy(busy = false, error = e.message) } }
        }
    }

    fun syncNow() {
        if (!requirePremium(PremiumFeature.SYNC)) return
        viewModelScope.launch {
            _sync.update { it.copy(busy = true, error = null) }
            runCatching { syncClient.syncNow() }
                .onSuccess { t ->
                    _sync.update { it.copy(busy = false, lastSync = t) }
                    // Uzaktan gelen profil/liste/favorileri ekrana yansıt
                    _profiles.value = store.profiles()
                    _profile.value = store.currentProfile
                    _playlists.value = store.playlists()
                    current?.let { pl -> _browse.update { it.copy(favorites = store.favorites(pl.id), recent = store.recent(pl.id)) } }
                }
                .onFailure { e -> _sync.update { it.copy(busy = false, error = e.message) } }
        }
    }

    fun syncSignOut() {
        syncClient.signOut()
        _sync.value = SyncState(lastSync = store.lastSyncAt)
    }

    fun setSyncSecrets(v: Boolean) { store.syncSecrets = v }
}
