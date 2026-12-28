package com.kan9774.musicapp

import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.ui.mobile.filterTracks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MobileSearchTest {

    private val tracks = listOf(
        Track(id = "1", title = "Canción de Verano", artist = "Los Andes", album = "Eclipse"),
        Track(id = "2", title = "Noche Fría", artist = "Mar Azul", album = "Puerto"),
        Track(id = "3", title = "Ritmo", artist = "Los Andes", album = null)
    )

    @Test
    fun `busca por titulo sin distinguir acentos ni mayusculas`() {
        assertEquals(listOf("1"), filterTracks(tracks, "cancion").map { it.id })
        assertEquals(listOf("2"), filterTracks(tracks, "FRIA").map { it.id })
    }

    @Test
    fun `busca por artista y por album`() {
        assertEquals(listOf("1", "3"), filterTracks(tracks, "andes").map { it.id })
        assertEquals(listOf("2"), filterTracks(tracks, "puerto").map { it.id })
        assertEquals(listOf("1"), filterTracks(tracks, "eclipse").map { it.id })
    }

    @Test
    fun `consulta vacia no devuelve resultados`() {
        assertTrue(filterTracks(tracks, "   ").isEmpty())
        assertTrue(filterTracks(tracks, "inexistente").isEmpty())
    }
}
