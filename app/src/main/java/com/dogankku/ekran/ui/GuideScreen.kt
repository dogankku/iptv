package com.dogankku.ekran.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.dogankku.ekran.data.Catchup
import com.dogankku.ekran.data.Channel
import com.dogankku.ekran.data.Programme
import com.dogankku.ekran.data.Section
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val CHANNEL_COL = 132.dp
private val ROW_H = 60.dp
private val DP_PER_MIN = 4.dp // saatte 240dp
private const val MIN = 60_000L
private const val HOUR = 60 * MIN

private val hhmm = SimpleDateFormat("HH:mm", Locale.getDefault())
private val dayFmt = SimpleDateFormat("d MMM EEE", Locale("tr"))

/** Zaman çizelgeli TV rehberi (EPG grid). Geçmiş programlar catch-up varsa izlenebilir. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuideScreen(vm: AppViewModel) {
    val state by vm.browse.collectAsStateWithLifecycle()
    val adult by vm.showAdult.collectAsStateWithLifecycle()
    val epg by vm.epg.collectAsStateWithLifecycle()
    val minute by produceMinuteTicker()
    val context = LocalContext.current

    // Gezinme ekranındaki kategori seçimi rehberde de geçerli
    val channels = remember(state.content, state.group, state.favorites, state.recent, adult) {
        vm.visible(state.copy(section = Section.LIVE, query = ""), adult)
    }

    val now = minute * MIN
    val backHours = remember(channels) {
        val days = channels.maxOfOrNull { Catchup.days(it) } ?: 0
        if (days > 0) (days * 24).coerceAtMost(72) else 2
    }
    val windowStart = remember(backHours) { ((System.currentTimeMillis() - backHours * HOUR) / (30 * MIN)) * 30 * MIN }
    val windowEnd = windowStart + (backHours + 24) * HOUR
    val totalWidth = DP_PER_MIN * ((windowEnd - windowStart) / MIN).toFloat()

    val hScroll = rememberScrollState()
    val density = LocalDensity.current
    LaunchedEffect(windowStart) {
        val px = with(density) { (DP_PER_MIN * ((System.currentTimeMillis() - 30 * MIN - windowStart) / MIN).toFloat()).toPx() }
        hScroll.scrollTo(px.toInt())
    }

    var selected by remember { mutableStateOf<Pair<Int, Programme>?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("TV Rehberi") },
                navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } },
            )
        },
    ) { pad ->
        if (epg.isEmpty) {
            Box(Modifier.padding(pad).fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "Yayın akışı yok.\nListeniz EPG adresi içermiyorsa liste eklerken XMLTV adresi girebilirsiniz.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Scaffold
        }

        Column(Modifier.padding(pad).fillMaxSize()) {
            // Saat cetveli
            Row(Modifier.height(32.dp)) {
                Box(Modifier.width(CHANNEL_COL).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Text(dayFmt.format(Date(now)), style = MaterialTheme.typography.labelMedium)
                }
                Box(Modifier.horizontalScroll(hScroll)) {
                    Box(Modifier.width(totalWidth).fillMaxHeight()) {
                        var t = windowStart
                        while (t < windowEnd) {
                            Text(
                                if (t % (24 * HOUR) == 0L) dayFmt.format(Date(t)) else hhmm.format(Date(t)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.offset(x = xOf(t, windowStart)).padding(start = 4.dp, top = 8.dp),
                            )
                            t += 30 * MIN
                        }
                        NowLine(xOf(now, windowStart))
                    }
                }
            }

            LazyColumn(Modifier.fillMaxSize()) {
                itemsIndexed(channels, key = { _, ch -> ch.id }) { index, ch ->
                    val progs = remember(ch.id, epg, windowStart) { epg.range(ch, windowStart, windowEnd) }
                    Row(Modifier.height(ROW_H).fillMaxWidth()) {
                        ChannelCell(ch, onClick = { vm.play(context, channels, index) })
                        Box(Modifier.horizontalScroll(hScroll)) {
                            Box(Modifier.width(totalWidth).fillMaxHeight()) {
                                if (progs.isEmpty()) {
                                    ProgCell(
                                        title = "Yayın bilgisi yok", time = "", x = xOf(now - HOUR, windowStart),
                                        width = DP_PER_MIN * 180f, live = true, past = false, catchup = false,
                                        onClick = { vm.play(context, channels, index) },
                                    )
                                }
                                progs.forEach { p ->
                                    val start = maxOf(p.start, windowStart)
                                    val end = minOf(p.stop, windowEnd)
                                    val live = p.isLive(now)
                                    val past = p.stop <= now
                                    ProgCell(
                                        title = p.title,
                                        time = "${hhmm.format(Date(p.start))}–${hhmm.format(Date(p.stop))}",
                                        x = xOf(start, windowStart),
                                        width = DP_PER_MIN * ((end - start) / MIN).toFloat(),
                                        live = live,
                                        past = past,
                                        catchup = past && Catchup.isAvailable(ch, p.start, now),
                                        onClick = {
                                            if (live) vm.play(context, channels, index) else selected = index to p
                                        },
                                    )
                                }
                                NowLine(xOf(now, windowStart))
                            }
                        }
                    }
                }
            }
        }
    }

    selected?.let { (index, p) ->
        val ch = channels.getOrNull(index)
        val canReplay = ch != null && p.stop <= now && Catchup.isAvailable(ch, p.start, now)
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(p.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "${ch?.name.orEmpty()} · ${dayFmt.format(Date(p.start))} ${hhmm.format(Date(p.start))}–${hhmm.format(Date(p.stop))}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    p.desc?.takeIf { it.isNotBlank() }?.let { Text(it, maxLines = 8, overflow = TextOverflow.Ellipsis) }
                    if (p.start > now) Text("Bu program henüz başlamadı.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else if (!canReplay) Text("Bu kanal geçmiş yayın desteklemiyor.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                if (canReplay) {
                    TextButton(onClick = {
                        vm.playProgramme(context, channels, index, p)
                        selected = null
                    }) { Text("Geçmiş yayını izle") }
                } else if (ch != null && p.stop > now) {
                    // İleri tarihli (veya süren) programı kaydet — Premium
                    TextButton(onClick = {
                        if (vm.record(ch, p.title, p.start, p.stop)) {
                            Toast.makeText(context, if (p.start > now) "Kayıt planlandı" else "Kayıt başladı", Toast.LENGTH_SHORT).show()
                            selected = null
                        }
                    }) { Text(if (p.start > now) "Kaydet (planla)" else "Kaydet") }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    vm.play(context, channels, index)
                    selected = null
                }) { Text("Canlı izle") }
            },
        )
    }
}

private fun xOf(t: Long, windowStart: Long): Dp = DP_PER_MIN * ((t - windowStart) / MIN).toFloat()

@Composable
private fun NowLine(x: Dp) {
    Box(Modifier.offset(x = x).width(2.dp).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
}

@Composable
private fun ChannelCell(ch: Channel, onClick: () -> Unit) {
    Row(
        Modifier
            .width(CHANNEL_COL)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surface)
            .combinedClickableCompat(onClick = onClick)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        AsyncImage(
            model = ch.logo, contentDescription = null, contentScale = ContentScale.Fit,
            modifier = Modifier.size(36.dp),
        )
        Text(ch.name, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ProgCell(
    title: String,
    time: String,
    x: Dp,
    width: Dp,
    live: Boolean,
    past: Boolean,
    catchup: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val bg = when {
        live -> MaterialTheme.colorScheme.surfaceVariant
        past -> MaterialTheme.colorScheme.background
        else -> MaterialTheme.colorScheme.surface
    }
    Box(
        Modifier
            .offset(x = x)
            .width(width)
            .fillMaxHeight()
            .padding(1.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .border(if (focused) 2.dp else 0.dp, if (focused) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(4.dp))
            .combinedClickableCompat(onClick = onClick, interaction = interaction)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (catchup) Icon(Icons.Default.History, null, modifier = Modifier.size(12.dp).padding(end = 2.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (live) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (past && !catchup) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (time.isNotEmpty()) {
                Text(time, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}
