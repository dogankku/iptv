package com.dogankku.ekran.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.dogankku.ekran.data.Channel
import com.dogankku.ekran.data.Section
import com.dogankku.ekran.data.SourceType

// ======================= Listeler =======================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistsScreen(vm: AppViewModel) {
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Listelerim") },
                actions = { IconButton(onClick = vm::openAdd) { Icon(Icons.Default.Add, "Liste ekle") } },
            )
        },
    ) { pad ->
        if (playlists.isEmpty()) {
            EmptyState(
                Modifier.padding(pad),
                title = "Henüz liste yok",
                text = "IPTV sağlayıcınızdan aldığınız M3U adresini veya Xtream bilgilerini ekleyin.\n" +
                    "Bu uygulama kanal veya içerik sağlamaz.",
                action = "Liste ekle",
                onAction = vm::openAdd,
            )
        } else {
            LazyColumn(Modifier.padding(pad)) {
                items(playlists, key = { it.id }) { p ->
                    ListItem(
                        headlineContent = { Text(p.name) },
                        supportingContent = { Text(if (p.type == SourceType.XTREAM) "Xtream Codes" else "M3U") },
                        leadingContent = { Icon(Icons.Default.Tv, null) },
                        trailingContent = {
                            IconButton(onClick = { vm.delete(p) }) { Icon(Icons.Default.Delete, "Sil") }
                        },
                        modifier = Modifier.combinedClickableCompat(onClick = { vm.open(p) }),
                    )
                }
            }
        }
    }
}

// ======================= Liste ekleme =======================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddPlaylistScreen(vm: AppViewModel) {
    val state by vm.add.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var server by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) vm.addM3uFile(name, uri)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Liste ekle") },
                navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } },
            )
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).padding(16.dp).fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("M3U") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Xtream Codes") })
            }
            OutlinedTextField(name, { name = it }, label = { Text("Liste adı") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            if (tab == 0) {
                OutlinedTextField(
                    url, { url = it }, label = { Text("M3U adresi (http://…)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.addM3uUrl(name, url) }, enabled = !state.busy) { Text("Ekle") }
                    OutlinedButton(onClick = { picker.launch("*/*") }, enabled = !state.busy) { Text("Dosyadan seç") }
                }
            } else {
                OutlinedTextField(
                    server, { server = it }, label = { Text("Sunucu (http://adres:port)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(user, { user = it }, label = { Text("Kullanıcı adı") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    pass, { pass = it }, label = { Text("Şifre") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(onClick = { vm.addXtream(name, server, user, pass) }, enabled = !state.busy) { Text("Bağlan ve ekle") }
            }

            if (state.busy) CircularProgressIndicator()
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

// ======================= Gezinme (Canlı / Film / Dizi) =======================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseScreen(vm: AppViewModel) {
    val state by vm.browse.collectAsStateWithLifecycle()
    val adult by vm.showAdult.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pinDialog by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }

    val groups = remember(state.content, state.section, adult) { vm.groups(state, adult) }
    val items = remember(state.content, state.section, state.group, state.query, state.favorites, state.recent, adult) {
        vm.visible(state, adult)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(vm.current?.name ?: "") },
                navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } },
                actions = {
                    IconButton(onClick = { searchOpen = !searchOpen }) { Icon(Icons.Default.Search, "Ara") }
                    IconButton(onClick = { vm.load(force = true) }) { Icon(Icons.Default.Refresh, "Yenile") }
                    IconButton(onClick = { pinDialog = true }) {
                        Icon(if (adult) Icons.Default.LockOpen else Icons.Default.Lock, "Ebeveyn kilidi")
                    }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            PrimaryTabRow(selectedTabIndex = state.section.ordinal) {
                Section.entries.forEach { s ->
                    val count = state.content?.get(s)?.size ?: 0
                    Tab(
                        selected = s == state.section,
                        onClick = { vm.setSection(s) },
                        text = { Text(if (count > 0) "${s.title} ($count)" else s.title) },
                    )
                }
            }

            if (searchOpen) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = vm::setQuery,
                    placeholder = { Text("${state.section.title} içinde ara") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val fixed = listOf(GROUP_ALL to "Tümü", GROUP_FAV to "★ Favoriler", GROUP_RECENT to "Son izlenen")
                items(fixed, key = { it.first }) { (key, label) ->
                    FilterChip(selected = state.group == key, onClick = { vm.setGroup(key) }, label = { Text(label) })
                }
                items(groups, key = { "g:$it" }) { g ->
                    FilterChip(selected = state.group == g, onClick = { vm.setGroup(g) }, label = { Text(g, maxLines = 1) })
                }
            }

            when {
                state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                state.error != null -> EmptyState(
                    title = "Liste yüklenemedi", text = state.error!!, action = "Tekrar dene",
                    onAction = { vm.load(force = true) },
                )
                items.isEmpty() -> EmptyState(title = "Burada bir şey yok", text = "Başka bir kategori seçin veya aramayı değiştirin.")
                else -> ChannelGrid(
                    items = items,
                    section = state.section,
                    favorites = state.favorites,
                    onClick = { i -> vm.play(context, items, i) },
                    onLongClick = { ch -> vm.toggleFavorite(ch) },
                )
            }
        }
    }

    if (pinDialog) {
        PinDialog(
            title = if (vm.hasPin) "PIN girin" else "Yeni PIN belirleyin",
            onDismiss = { pinDialog = false },
            onConfirm = { pin -> vm.toggleAdult(pin).also { if (it) pinDialog = false } },
        )
    }
}

@Composable
private fun ChannelGrid(
    items: List<Channel>,
    section: Section,
    favorites: Set<String>,
    onClick: (Int) -> Unit,
    onLongClick: (Channel) -> Unit,
) {
    val poster = section != Section.LIVE
    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (poster) 120.dp else 150.dp),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(items, key = { _, ch -> ch.id }) { i, ch ->
            ChannelCard(ch, poster, ch.id in favorites, onClick = { onClick(i) }, onLongClick = { onLongClick(ch) })
        }
    }
}

@Composable
private fun ChannelCard(ch: Channel, poster: Boolean, favorite: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.combinedClickableCompat(onClick = onClick, onLongClick = onLongClick),
    ) {
        Box {
            AsyncImage(
                model = ch.logo,
                contentDescription = null,
                contentScale = if (poster) ContentScale.Crop else ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(if (poster) 2f / 3f else 16f / 9f)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(if (poster) 0.dp else 12.dp),
            )
            if (favorite) {
                Icon(
                    Icons.Default.Star, "Favori", tint = Accent,
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(18.dp),
                )
            }
        }
        Text(
            ch.name,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(8.dp),
        )
    }
}

// ======================= Dizi bölümleri =======================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EpisodesScreen(vm: AppViewModel, series: Channel) {
    val state by vm.episodes.collectAsStateWithLifecycle()
    val context = LocalContext.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(series.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } },
            )
        },
    ) { pad ->
        when {
            state.loading -> Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            state.items.isEmpty() -> EmptyState(Modifier.padding(pad), "Bölüm bulunamadı", state.error ?: "Bu dizi için bölüm yok.")
            else -> LazyColumn(Modifier.padding(pad)) {
                items(state.items.size, key = { state.items[it].id }) { i ->
                    val ep = state.items[i]
                    ListItem(
                        headlineContent = { Text(ep.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(ep.group) },
                        leadingContent = {
                            AsyncImage(
                                model = ep.logo, contentDescription = null, contentScale = ContentScale.Crop,
                                modifier = Modifier.width(96.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                            )
                        },
                        modifier = Modifier.combinedClickableCompat(onClick = { vm.play(context, state.items, i) }),
                    )
                }
            }
        }
    }
}

// ======================= Ortak parçalar =======================

@Composable
private fun EmptyState(
    modifier: Modifier = Modifier,
    title: String,
    text: String,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
private fun PinDialog(title: String, onDismiss: () -> Unit, onConfirm: (String) -> Boolean) {
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Text("Yetişkin kategorilerini göstermek/gizlemek için 4 haneli PIN.")
                OutlinedTextField(
                    pin, { if (it.length <= 4 && it.all(Char::isDigit)) pin = it },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    isError = wrong,
                    modifier = Modifier.padding(top = 12.dp),
                )
                if (wrong) Text("PIN yanlış", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(enabled = pin.length == 4, onClick = { wrong = !onConfirm(pin) }) { Text("Tamam") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(onClick: () -> Unit, onLongClick: (() -> Unit)? = null): Modifier =
    this.combinedClickable(onClick = onClick, onLongClick = onLongClick)
