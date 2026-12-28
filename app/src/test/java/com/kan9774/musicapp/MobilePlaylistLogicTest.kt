package com.kan9774.musicapp

import com.kan9774.musicapp.playback.PlaybackUiState
import com.kan9774.musicapp.ui.InterFontFamily
import com.kan9774.musicapp.ui.mobile.detailSourceKey
import com.kan9774.musicapp.ui.mobile.insertTrackAt
import com.kan9774.musicapp.ui.mobile.isSourceActive
import com.kan9774.musicapp.ui.mobile.isSourcePlaying
import com.kan9774.musicapp.ui.mobile.moveTrackIds
import com.kan9774.musicapp.ui.mobile.playButtonShowsPause
import com.kan9774.musicapp.ui.mobile.playlistSourceKey
import com.kan9774.musicapp.ui.mobile.showsNowPlaying
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MobilePlaylistLogicTest {

    @Test
    fun `mover tema reordena y respeta limites`() {
        val ids = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "a", "c", "d"), moveTrackIds(ids, 0, 1))
        assertEquals(listOf("a", "c", "d", "b"), moveTrackIds(ids, 1, 3))
        assertEquals(listOf("a", "b", "d", "c"), moveTrackIds(ids, 3, 2))
        assertEquals(ids, moveTrackIds(ids, 3, 99))
        assertEquals(ids, moveTrackIds(ids, 2, 2))
        assertEquals(ids, moveTrackIds(ids, -1, 1))
    }

    @Test
    fun `deshacer inserta el tema en su posicion original`() {
        assertEquals(listOf("a", "b", "c"), insertTrackAt(listOf("a", "c"), "b", 1))
        assertEquals(listOf("b", "a", "c"), insertTrackAt(listOf("a", "c"), "b", 0))
        assertEquals(listOf("a", "c", "b"), insertTrackAt(listOf("a", "c"), "b", 9))
        // Si por alguna razón ya estaba, no se duplica.
        assertEquals(listOf("b", "a", "c"), insertTrackAt(listOf("a", "b", "c"), "b", 0))
    }

    @Test
    fun `claves de origen distinguen playlist y detalle`() {
        assertEquals("playlist:7", playlistSourceKey(7))
        assertEquals("detail:album:Rock", detailSourceKey("album:Rock"))
        assertFalse(playlistSourceKey(7) == detailSourceKey("7"))
    }

    @Test
    fun `play grande y sonando ahora siguen a la lista que suena`() {
        val key = playlistSourceKey(3)
        val playing = PlaybackUiState(
            connected = true,
            currentTrackId = "t1",
            isPlaying = true,
            sourceKey = key
        )
        assertTrue(isSourceActive(playing, key))
        assertTrue(isSourcePlaying(playing, key))
        assertTrue(playButtonShowsPause(playing, key))
        assertTrue(showsNowPlaying(playing, key))

        // Pausa: el botón vuelve a ▶ y "Sonando ahora" se oculta.
        val paused = playing.copy(isPlaying = false)
        assertTrue(isSourceActive(paused, key))
        assertFalse(playButtonShowsPause(paused, key))
        assertFalse(showsNowPlaying(paused, key))

        // Otra lista suena: esta muestra ▶ y no muestra "Sonando ahora".
        val other = playing.copy(sourceKey = playlistSourceKey(4))
        assertFalse(isSourceActive(other, key))
        assertFalse(playButtonShowsPause(other, key))
        assertFalse(showsNowPlaying(other, key))
    }

    @Test
    fun `tipografia Inter incluida en la app`() {
        assertNotNull(InterFontFamily)
    }
}
