package com.dogankku.ekran.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParsersTest {

    @Test
    fun m3u_basic_with_header_epg_and_catchup() {
        val text = """
            #EXTM3U url-tvg="http://epg.example/guide.xml.gz,http://x/y.xml"
            #EXTINF:-1 tvg-id="trt1.tr" tvg-logo="http://l/trt1.png" group-title="Ulusal" catchup="shift" catchup-days="3",TRT 1 HD
            http://srv/live/u/p/1.ts
            #EXTINF:-1 group-title="Filmler",Bir Film, Uzun Ad
            http://srv/movie/u/p/9.mkv
            #EXTINF:-1,Bölüm
            #EXTGRP:Diziler
            http://srv/series/u/p/5.mp4
        """.trimIndent()
        val c = M3uParser.parse(text.lineSequence())
        assertEquals("http://epg.example/guide.xml.gz", c.epgUrl)
        val live = c[Section.LIVE].single()
        assertEquals("TRT 1 HD", live.name)
        assertEquals("trt1.tr", live.tvgId)
        assertEquals("Ulusal", live.group)
        assertEquals(3, live.catchupDays)
        assertEquals("shift", live.catchupType)
        assertEquals("Bir Film, Uzun Ad", c[Section.MOVIE].single().name)
        assertEquals("Diziler", c[Section.SERIES].single().group)
    }

    @Test
    fun xmltv_time_parsing() {
        // 12:00 +03:00 == 09:00 UTC
        val t = XmltvParser.parseTime("20261206120000 +0300")
        assertEquals(1796547600000L, t)
        assertEquals(1796558400000L, XmltvParser.parseTime("20261206120000"))
        assertEquals(0L, XmltvParser.parseTime("bozuk"))
    }

    @Test
    fun epg_name_normalize() {
        assertEquals(EpgData.normalize("TRT 1 HD"), EpgData.normalize("trt1.tr"))
        assertEquals(EpgData.normalize("TR: TRT 1 FHD"), EpgData.normalize("TRT1"))
    }

    @Test
    fun xtream_catchup_url() {
        val ch = Channel(
            id = "live:42", name = "X", logo = null, group = "G",
            streamUrl = "http://s:8080/live/u/p/42.ts", section = Section.LIVE,
            catchupDays = 2, catchupType = "default",
            catchupSource = "http://s:8080/timeshift/u/p/{duration:60}/{Y}-{m}-{d}:{H}-{M}/42.ts",
            catchupTz = "Europe/Istanbul",
        )
        val start = XmltvParser.parseTime("20261205200000 +0300")
        val end = start + 90 * 60_000L
        val url = Catchup.url(ch, start, end, nowMs = start + 86_400_000L)
        assertEquals("http://s:8080/timeshift/u/p/90/2026-12-05:20-00/42.ts", url)
    }

    @Test
    fun shift_catchup_and_availability() {
        val ch = Channel("a", "A", null, "G", "http://h/a.m3u8?token=1", Section.LIVE, catchupType = "shift")
        val start = 1_000_000_000_000L
        val url = Catchup.url(ch, start, start + 3_600_000, nowMs = start + 7_200_000)!!
        assertEquals("http://h/a.m3u8?token=1&utc=1000000000&lutc=1000007200", url)
        assertTrue(Catchup.isAvailable(ch, start, nowMs = start + 86_400_000L)) // varsayılan 7 gün
        val none = ch.copy(catchupType = null)
        assertNull(Catchup.url(none, start, start + 1, start + 2))
    }
}
