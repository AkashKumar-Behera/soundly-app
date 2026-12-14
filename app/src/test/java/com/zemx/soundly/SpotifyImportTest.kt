package com.zemx.soundly

import com.zemx.soundly.util.SpotifyImport
import com.zemx.soundly.util.SpotifyTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SpotifyImportTest {
    @Test fun readsIds() {
        assertEquals("37i9dQZF1DXcBWIGoYBM5M", SpotifyImport.playlistId("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc"))
        assertEquals("37i9dQZF1DXcBWIGoYBM5M", SpotifyImport.playlistId("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"))
        assertNull(SpotifyImport.playlistId("https://example.com"))
    }

    @Test fun normalizesNoise() {
        assertEquals("blinding lights", SpotifyImport.normalize("Blinding Lights (feat. X)"))
        assertEquals("yesterday", SpotifyImport.normalize("Yesterday - Remastered 2009"))
        assertEquals("song", SpotifyImport.normalize("Song (Remastered 2011)"))
    }

    @Test fun parsesEmbed() {
        val html = """<html><script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"state":{"data":{"entity":{"name":"Mix","trackList":[{"title":"Blinding Lights","subtitle":"The Weeknd","duration":200000},{"title":"Yesterday","subtitle":"The Beatles","duration":125000}]}}}}}}</script></html>"""
        val (name, tracks) = SpotifyImport.parseEmbed(html)!!
        assertEquals("Mix", name); assertEquals(2, tracks.size); assertEquals(200, tracks[0].durationSec); assertEquals(listOf("The Weeknd"), tracks[0].artists)
        assertNull(SpotifyImport.parseEmbed("<html></html>"))
    }

    @Test fun matchesFuzzyButRejectsOthers() {
        val t = SpotifyTrack("Yesterday - Remastered 2009", listOf("The Beatles"), 125)
        val c = listOf(Triple("Yesterday", "The Beatles", 126), Triple("Yesterday (Live)", "Some Cover Band", 240), Triple("Tomorrow", "The Beatles", 125))
        assertEquals("Yesterday", SpotifyImport.best(t, c, { it.first }, { it.second }, { it.third })?.first)
        assertNull(SpotifyImport.best(SpotifyTrack("Nothing Else", listOf("Nobody"), 100), c, { it.first }, { it.second }, { it.third }))
        assertNotNull(SpotifyImport.query(t))
    }

    @Test fun durationDecidesSureUncertainOrRejected() {
        val t = SpotifyTrack("Song", listOf("Artist"), 200)
        fun pick(d: Int, title: String = "Song") = SpotifyImport.pick(t, listOf(Triple(title, "Artist", d)), { it.first }, { it.second }, { it.third })
        assertEquals(false, pick(202)!!.uncertain)
        assertEquals(true, pick(206)!!.uncertain)
        assertNull(pick(230))
        assertNull(pick(200, "Song (Live)"))
        assertNull(pick(200, "Song (Sped Up)"))
        assertNull(pick(200, "Song - Remix"))
    }
}
