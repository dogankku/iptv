package com.dogankku.ekran.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dogankku.ekran.data.PremiumFeature
import com.dogankku.ekran.data.Profile
import com.dogankku.ekran.data.RecStatus
import com.dogankku.ekran.data.Recording
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val dateTime = SimpleDateFormat("d MMM HH:mm", Locale.getDefault())

internal fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
    return null
}

// ======================= Premium tanıtımı =======================

@Composable
fun PaywallDialog(vm: AppViewModel) {
    val feature by vm.paywall.collectAsStateWithLifecycle()
    val price by vm.premiumPrice.collectAsStateWithLifecycle()
    val active by vm.premium.collectAsStateWithLifecycle()
    val f = feature ?: return
    val context = LocalContext.current
    var failed by remember { mutableStateOf(false) }

    LaunchedEffect(active) { if (active) vm.dismissPaywall() }

    AlertDialog(
        onDismissRequest = vm::dismissPaywall,
        icon = { Icon(Icons.Default.WorkspacePremium, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Premium") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${f.title} Premium ile açılır. Tek seferlik ödeme, abonelik yok.")
                PremiumFeature.entries.forEach { pf ->
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp).padding(top = 2.dp))
                        Column(Modifier.padding(start = 8.dp)) {
                            Text(pf.title, fontWeight = if (pf == f) FontWeight.Bold else FontWeight.Medium)
                            Text(pf.desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (failed) {
                    Text(
                        "Mağazaya şu an ulaşılamadı. Uygulama Google Play'den yüklendiyse biraz sonra tekrar deneyin.",
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { failed = !(context.findActivity()?.let(vm::buy) ?: false) }) {
                Text(price?.let { "Satın al · $it" } ?: "Satın al")
            }
        },
        dismissButton = { TextButton(onClick = vm::dismissPaywall) { Text("Daha sonra") } },
    )
}

// ======================= Profil seçimi =======================

@Composable
fun ProfilesScreen(vm: AppViewModel) {
    val profiles by vm.profiles.collectAsStateWithLifecycle()
    val current by vm.profile.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Profile?>(null) }
    var creating by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Kim izliyor?", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(24.dp))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(120.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(profiles, key = { it.id }) { p ->
                ProfileTile(p, selected = p.id == current.id, onClick = { vm.selectProfile(p) }, onLongClick = { editing = p })
            }
            item(key = "add") {
                Column(
                    Modifier.clip(MaterialTheme.shapes.medium).combinedClickableCompat(onClick = { creating = true }).padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(84.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Default.Add, "Profil ekle", modifier = Modifier.size(36.dp)) }
                    Spacer(Modifier.height(8.dp))
                    Text("Profil ekle")
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "Düzenlemek için profile uzun basın",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (creating) ProfileDialog(vm, null) { creating = false }
    editing?.let { p -> ProfileDialog(vm, p) { editing = null } }
}

@Composable
private fun ProfileTile(p: Profile, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val color = ACCENTS.getOrElse(p.accent) { ACCENTS[0] }.second
    Column(
        Modifier.clip(MaterialTheme.shapes.medium).combinedClickableCompat(onClick = onClick, onLongClick = onLongClick).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(84.dp).clip(CircleShape).background(color)
                .border(if (selected) 3.dp else 0.dp, if (selected) Color.White else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (p.kids) Icon(Icons.Default.ChildCare, null, tint = Color.White, modifier = Modifier.size(40.dp))
            else Text(p.name.take(1).uppercase(), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        Text(p.name, maxLines = 1)
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ProfileDialog(vm: AppViewModel, profile: Profile?, onClose: () -> Unit) {
    val premium by vm.premium.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf(profile?.name ?: "") }
    var accent by remember { mutableStateOf(profile?.accent ?: 0) }
    var amoled by remember { mutableStateOf(profile?.amoled ?: false) }
    var kids by remember { mutableStateOf(profile?.kids ?: false) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (profile == null) "Yeni profil" else "Profili düzenle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it.take(20) }, label = { Text("Ad") }, singleLine = true)
                Text("Tema rengi" + if (!premium) " (Premium)" else "", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ACCENTS.forEachIndexed { i, (label, c) ->
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).background(c)
                                .border(if (accent == i) 3.dp else 0.dp, if (accent == i) Color.White else Color.Transparent, CircleShape)
                                .combinedClickableCompat(onClick = { accent = i }),
                            contentAlignment = Alignment.Center,
                        ) { if (accent == i) Icon(Icons.Default.Check, label, tint = Color.White, modifier = Modifier.size(18.dp)) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Saf siyah (OLED)", Modifier.weight(1f))
                    Switch(amoled, { amoled = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Çocuk profili")
                        Text("Yetişkin kategorileri her zaman gizli", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(kids, { kids = it })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (vm.saveProfile(profile?.id, name, accent, amoled, kids)) onClose() }) { Text("Kaydet") }
        },
        dismissButton = {
            Row {
                if (profile != null && profile.id != "default") {
                    TextButton(onClick = { vm.deleteProfile(profile); onClose() }) { Text("Sil", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onClose) { Text("Vazgeç") }
            }
        },
    )
}

// ======================= Ayarlar =======================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: AppViewModel) {
    val premium by vm.premium.collectAsStateWithLifecycle()
    val profile by vm.profile.collectAsStateWithLifecycle()
    val sync by vm.sync.collectAsStateWithLifecycle()
    var editProfile by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ayarlar") },
                navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } },
            )
        },
    ) { pad ->
        LazyColumn(Modifier.padding(pad)) {
            item {
                ListItem(
                    headlineContent = { Text(if (premium) "Premium etkin" else "Premium'a geç") },
                    supportingContent = { Text(if (premium) "Tüm özellikler açık. Teşekkürler!" else "Kayıt, profiller, temalar, senkron, 4'lü ekran") },
                    leadingContent = { Icon(Icons.Default.WorkspacePremium, null, tint = MaterialTheme.colorScheme.primary) },
                    modifier = Modifier.combinedClickableCompat(onClick = { if (!premium) vm.showPaywall(PremiumFeature.RECORDING) }),
                )
                HorizontalDivider()
            }
            item { SectionTitle("Profil") }
            item {
                ListItem(
                    headlineContent = { Text(profile.name) },
                    supportingContent = { Text("Ad, tema rengi, çocuk profili") },
                    trailingContent = { Icon(Icons.Default.Edit, null) },
                    modifier = Modifier.combinedClickableCompat(onClick = { editProfile = true }),
                )
                ListItem(
                    headlineContent = { Text("Profil değiştir / ekle") },
                    modifier = Modifier.combinedClickableCompat(onClick = vm::openProfiles),
                )
            }
            item { SectionTitle("Kayıtlar") }
            item {
                ListItem(
                    headlineContent = { Text("Kayıtlarım") },
                    supportingContent = { Text("Planlı ve tamamlanan kayıtlar") },
                    leadingContent = { Icon(Icons.Default.FiberManualRecord, null, tint = Color(0xFFE53935)) },
                    modifier = Modifier.combinedClickableCompat(onClick = vm::openRecordings),
                )
            }
            item { SectionTitle("Senkron") }
            item { SyncSection(vm, sync) }
            item {
                Spacer(Modifier.height(24.dp))
                Text(
                    "Ekran IPTV bir oynatıcıdır; kanal veya içerik sağlamaz.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                )
            }
        }
    }

    if (editProfile) ProfileDialog(vm, profile) { editProfile = false }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 4.dp),
    )
}

@Composable
private fun SyncSection(vm: AppViewModel, sync: SyncState) {
    var email by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var secrets by remember { mutableStateOf(vm.syncSecrets) }

    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when {
            !vm.syncConfigured -> Text(
                "Senkron sunucusu bu sürümde yapılandırılmadı.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            sync.email != null -> {
                Text("Giriş: ${sync.email}")
                Text(
                    if (sync.lastSync > 0) "Son eşitleme: ${dateTime.format(Date(sync.lastSync))}" else "Henüz eşitlenmedi",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = vm::syncNow, enabled = !sync.busy) { Text("Şimdi eşitle") }
                    OutlinedButton(onClick = vm::syncSignOut) { Text("Çıkış") }
                }
            }
            sync.codeSentTo != null -> {
                Text("${sync.codeSentTo} adresine gelen 6 haneli kodu girin.")
                OutlinedTextField(
                    code, { code = it.filter(Char::isDigit).take(6) }, label = { Text("Kod") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                )
                Button(onClick = { vm.syncVerify(code) }, enabled = code.length == 6 && !sync.busy) { Text("Doğrula") }
            }
            else -> {
                Text(
                    "Listeleriniz, profilleriniz ve favorileriniz tüm cihazlarınızda. Şifre gerekmez; e-postanıza kod gelir.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    email, { email = it }, label = { Text("E-posta") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(onClick = { vm.syncSendCode(email) }, enabled = !sync.busy) { Text("Kod gönder") }
            }
        }
        if (vm.syncConfigured) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(secrets, { secrets = it; vm.setSyncSecrets(it) })
                Text("Xtream şifrelerini de eşitle", style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (sync.busy) CircularProgressIndicator(Modifier.size(24.dp))
        sync.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

// ======================= Kayıtlar =======================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordingsScreen(vm: AppViewModel) {
    val list by vm.recordings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.watchRecordings() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Kayıtlarım") },
                navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (!vm.canScheduleExact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ListItem(
                    headlineContent = { Text("Planlı kayıtlar gecikebilir") },
                    supportingContent = { Text("Tam zamanında başlaması için \"Alarmlar ve hatırlatıcılar\" iznini verin.") },
                    trailingContent = {
                        TextButton(onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                            )
                        }) { Text("İzin ver") }
                    },
                )
                HorizontalDivider()
            }
            if (list.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        "Henüz kayıt yok.\nOynatıcıdaki kayıt düğmesiyle veya TV rehberinden bir programa dokunarak kayıt başlatın.",
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn {
                    items(list, key = { it.id }) { r -> RecordingRow(vm, r, onPlay = { vm.playRecording(context, r) }) }
                }
            }
        }
    }
}

@Composable
private fun RecordingRow(vm: AppViewModel, r: Recording, onPlay: () -> Unit) {
    val playable = r.status == RecStatus.DONE || (r.status == RecStatus.FAILED && r.bytes > 0) || r.status == RecStatus.RECORDING
    ListItem(
        headlineContent = { Text("${r.channelName} · ${r.title}", maxLines = 2) },
        supportingContent = {
            val size = if (r.bytes > 0) " · ${r.bytes / 1_048_576} MB" else ""
            Text("${dateTime.format(Date(r.start))}–${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(r.end))} · ${r.status.title}$size" +
                (r.error?.let { "\n$it" } ?: ""))
        },
        leadingContent = {
            Icon(
                Icons.Default.FiberManualRecord, null,
                tint = when (r.status) {
                    RecStatus.RECORDING -> Color(0xFFE53935)
                    RecStatus.SCHEDULED -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        },
        trailingContent = {
            Row {
                if (playable) IconButton(onClick = onPlay) { Icon(Icons.Default.PlayArrow, "Oynat") }
                if (r.status == RecStatus.RECORDING || r.status == RecStatus.SCHEDULED) {
                    IconButton(onClick = { vm.stopRecording(r) }) { Icon(Icons.Default.Stop, "Durdur") }
                }
                IconButton(onClick = { vm.deleteRecording(r) }) { Icon(Icons.Default.Delete, "Sil") }
            }
        },
    )
}
