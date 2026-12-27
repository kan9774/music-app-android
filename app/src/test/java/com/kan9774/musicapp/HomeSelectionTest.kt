package com.kan9774.musicapp

import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.ui.HOME_ROW_ITEM_LIMIT
import com.kan9774.musicapp.ui.HomeCardModel
import com.kan9774.musicapp.ui.HomeRowKind
import com.kan9774.musicapp.ui.SINGLES_TITLE
import com.kan9774.musicapp.ui.buildHomeRows
import com.kan9774.musicapp.ui.selectUpToLimit
import com.kan9774.musicapp.ui.singles
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeSelectionTest {

    private fun track(id: String, album: String? = null): Track =
        Track(id = id, title = id, artist = null, album = album)

    private fun card(index: Int): HomeCardModel = HomeCardModel(
        key = "k$index",
        title = "t$index",
        tracks = listOf(track("t$index")),
        kind = HomeRowKind.LISTS
    )

    @Test
    fun `la selección de la fila respeta el máximo de 8`() {
        val cards = (1..12).map { card(it) }
        val selected = selectUpToLimit(cards)
        assertEquals(8, selected.size)
        assertEquals(cards.take(8), selected)
    }

    @Test
    fun `selectUpToLimit devuelve todo cuando hay menos de 8`() {
        val cards = (1..3).map { card(it) }
        assertEquals(3, selectUpToLimit(cards).size)
    }

    @Test
    fun `los temas fuera de álbumes con dos o más van a Sencillos`() {
        val tracks = listOf(
            track("a1", "A"),
            track("a2", "A"),
            track("b1", "B"),
            track("c1")
        )
        val single = singles(tracks)
        assertEquals(listOf("b1", "c1"), single.map { it.id })
    }

    @Test
    fun `buildHomeRows solo muestra álbumes con dos o más temas y agrega Sencillos`() = runBlocking {
        val tracks = listOf(
            track("a1", "A"),
            track("a2", "A"),
            track("b1", "B"),
            track("c1")
        )
        val rows = buildHomeRows(tracks, lists = emptyList())
        val albumRow = rows.first { it.kind == HomeRowKind.ALBUMS }
        // Solo el álbum "A" (2 temas); el resto va a la tarjeta "Sencillos".
        assertEquals(2, albumRow.cards.size)
        assertEquals("A", albumRow.cards[0].title)
        assertEquals(SINGLES_TITLE, albumRow.cards[1].title)
        assertEquals(listOf("b1", "c1"), albumRow.cards[1].tracks.map { it.id })
        // Ningún álbum con un solo tema aparece como tarjeta de álbum.
        assertTrue(albumRow.cards.none { it.title == "B" })
    }
}
