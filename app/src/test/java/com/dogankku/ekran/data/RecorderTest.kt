package com.dogankku.ekran.data

import org.junit.Assert.assertEquals
import org.junit.Test

class RecorderTest {

    @Test
    fun picks_highest_bandwidth_variant() {
        val master = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=640x360
            low/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=4500000,RESOLUTION=1920x1080
            hd/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2000000
            mid/index.m3u8
        """.trimIndent()
        assertEquals("hd/index.m3u8", StreamRecorder.pickVariant(master))
    }

    @Test
    fun resolves_relative_segments() {
        val base = "http://h:8080/live/abc/index.m3u8?token=1"
        assertEquals("http://h:8080/live/abc/seg1.ts", StreamRecorder.resolve(base, "seg1.ts"))
        assertEquals("http://h:8080/x/seg2.ts", StreamRecorder.resolve(base, "/x/seg2.ts"))
        assertEquals("http://cdn/s.ts", StreamRecorder.resolve(base, "http://cdn/s.ts"))
    }

    @Test
    fun lists_segments() {
        val media = "#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXTINF:6.0,\na.ts\n#EXTINF:6.0,\nb.ts\n"
        assertEquals(listOf("a.ts", "b.ts"), StreamRecorder.segments(media))
    }
}
