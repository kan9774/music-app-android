package com.kan9774.musicapp

import com.kan9774.musicapp.ui.HomeCardModel
import com.kan9774.musicapp.ui.HomeMoveTarget
import com.kan9774.musicapp.ui.HomeRowKind
import com.kan9774.musicapp.ui.HomeRowModel
import com.kan9774.musicapp.ui.HomeVerticalDirection
import com.kan9774.musicapp.ui.MainSection
import com.kan9774.musicapp.ui.NowPlayingItem
import com.kan9774.musicapp.ui.gridInitialFocusKey
import com.kan9774.musicapp.ui.homeVerticalTarget
import com.kan9774.musicapp.ui.nowPlayingAdjacent
import com.kan9774.musicapp.ui.plusCardKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NavigationFocusTest {

    private fun card(kind: HomeRowKind, id: String): HomeCardModel = HomeCardModel(
        key = "$kind:$id",
        title = id,
        tracks = emptyList(),
        kind = kind
    )

    private fun rows(
        lists: Int = 3,
        albums: Int = 3,
        genres: Int = 3
    ): List<HomeRowModel> = listOf(
        HomeRowModel(
            HomeRowKind.LISTS,
            "Listas",
            (0 until lists).map { card(HomeRowKind.LISTS, "l$it") } + card(HomeRowKind.LISTS, "plus")
        ),
        HomeRowModel(
            HomeRowKind.ALBUMS,
            "Álbumes",
            (0 until albums).map { card(HomeRowKind.ALBUMS, "a$it") } + card(HomeRowKind.ALBUMS, "plus")
        ),
        HomeRowModel(
            HomeRowKind.GENRES,
            "Géneros",
            (0 until genres).map { card(HomeRowKind.GENRES, "g$it") } + card(HomeRowKind.GENRES, "plus")
        )
    )

    // Punto 1: un toque baja exactamente una fila y nunca salta ni deriva a la derecha.
    @Test
    fun `bajar recorre Listas - Albumes - Generos - Sonando ahora de a una fila`() {
        val all = rows()
        assertEquals(
            HomeMoveTarget.Card("ALBUMS:a0"),
            homeVerticalTarget(
                all,
                HomeRowKind.LISTS,
                "LISTS:l0",
                HomeVerticalDirection.DOWN,
                emptyMap()
            )
        )
        assertEquals(
            HomeMoveTarget.Card("GENRES:g0"),
            homeVerticalTarget(
                all,
                HomeRowKind.ALBUMS,
                "ALBUMS:a0",
                HomeVerticalDirection.DOWN,
                emptyMap()
            )
        )
        assertEquals(
            HomeMoveTarget.NowPlaying,
            homeVerticalTarget(
                all,
                HomeRowKind.GENRES,
                "GENRES:g0",
                HomeVerticalDirection.DOWN,
                emptyMap()
            )
        )
    }

    @Test
    fun `subir recorre la inversa y se detiene arriba de Listas`() {
        val all = rows()
        assertEquals(
            HomeMoveTarget.Card("LISTS:l0"),
            homeVerticalTarget(
                all,
                HomeRowKind.ALBUMS,
                "ALBUMS:a0",
                HomeVerticalDirection.UP,
                emptyMap()
            )
        )
        assertEquals(
            HomeMoveTarget.Card("ALBUMS:a0"),
            homeVerticalTarget(
                all,
                HomeRowKind.GENRES,
                "GENRES:g0",
                HomeVerticalDirection.UP,
                emptyMap()
            )
        )
        assertEquals(
            HomeMoveTarget.None,
            homeVerticalTarget(
                all,
                HomeRowKind.LISTS,
                "LISTS:l0",
                HomeVerticalDirection.UP,
                emptyMap()
            )
        )
    }

    @Test
    fun `sin memoria vertical conserva la columna y se acota a la fila destino`() {
        val all = rows(lists = 5, albums = 2)
        // índice 3 en Listas -> se acota al último índice (la tarjeta "+") de Álbumes,
        // nunca se mueve más a la derecha.
        assertEquals(
            HomeMoveTarget.Card("ALBUMS:plus"),
            homeVerticalTarget(
                all,
                HomeRowKind.LISTS,
                "LISTS:l3",
                HomeVerticalDirection.DOWN,
                emptyMap()
            )
        )
        // índice 1 en Álbumes -> misma columna 1 en Géneros.
        assertEquals(
            HomeMoveTarget.Card("GENRES:g1"),
            homeVerticalTarget(
                all,
                HomeRowKind.ALBUMS,
                "ALBUMS:a1",
                HomeVerticalDirection.DOWN,
                emptyMap()
            )
        )
    }

    @Test
    fun `cada fila recuerda su ultima tarjeta enfocada al volver`() {
        val all = rows()
        val memory = mapOf(HomeRowKind.ALBUMS to "ALBUMS:a2")
        assertEquals(
            HomeMoveTarget.Card("ALBUMS:a2"),
            homeVerticalTarget(
                all,
                HomeRowKind.LISTS,
                "LISTS:l0",
                HomeVerticalDirection.DOWN,
                memory
            )
        )
        assertEquals(
            HomeMoveTarget.Card("ALBUMS:a2"),
            homeVerticalTarget(
                all,
                HomeRowKind.GENRES,
                "GENRES:g0",
                HomeVerticalDirection.UP,
                memory
            )
        )
        // Una clave vieja que ya no existe se ignora y se usa la columna actual.
        assertEquals(
            HomeMoveTarget.Card("ALBUMS:a0"),
            homeVerticalTarget(
                all,
                HomeRowKind.LISTS,
                "LISTS:l0",
                HomeVerticalDirection.DOWN,
                mapOf(HomeRowKind.ALBUMS to "ALBUMS:desaparecida")
            )
        )
    }

    // Punto 2: "ver todos" enfoca la primera tarjeta al entrar y vuelve a "+".
    @Test
    fun `ver todos enfoca la primera tarjeta o la clave pedida si existe`() {
        val items = listOf(card(HomeRowKind.ALBUMS, "a0"), card(HomeRowKind.ALBUMS, "a1"))
        assertEquals("ALBUMS:a0", gridInitialFocusKey(items, null))
        assertEquals("ALBUMS:a1", gridInitialFocusKey(items, "ALBUMS:a1"))
        assertEquals("ALBUMS:a0", gridInitialFocusKey(items, "ALBUMS:inexistente"))
        assertNull(gridInitialFocusKey(emptyList(), null))
    }

    @Test
    fun `atras desde ver todos apunta a la tarjeta mas de la fila`() {
        assertEquals("plus:ALBUMS", plusCardKey(HomeRowKind.ALBUMS))
        assertEquals("plus:LISTS", plusCardKey(HomeRowKind.LISTS))
        assertEquals("plus:GENRES", plusCardKey(HomeRowKind.GENRES))
    }

    // Punto 3: el menú expone Inicio, Biblioteca y Ajustes.
    @Test
    fun `el menu lateral tiene las tres secciones en orden`() {
        assertEquals(
            listOf("Inicio", "Biblioteca", "Ajustes"),
            MainSection.entries.map { it.label }
        )
    }

    // Punto 4: izquierda/derecha recorren portada+título, anterior, play y siguiente.
    @Test
    fun `la barra Sonando ahora navega horizontalmente entre sus controles`() {
        assertEquals(
            NowPlayingItem.PREV,
            nowPlayingAdjacent(NowPlayingItem.INFO, moveLeft = false, hasTrack = true)
        )
        assertEquals(
            NowPlayingItem.INFO,
            nowPlayingAdjacent(NowPlayingItem.PREV, moveLeft = true, hasTrack = true)
        )
        assertEquals(
            NowPlayingItem.PLAY,
            nowPlayingAdjacent(NowPlayingItem.PREV, moveLeft = false, hasTrack = true)
        )
        assertEquals(
            NowPlayingItem.PREV,
            nowPlayingAdjacent(NowPlayingItem.PLAY, moveLeft = true, hasTrack = true)
        )
        assertEquals(
            NowPlayingItem.NEXT,
            nowPlayingAdjacent(NowPlayingItem.PLAY, moveLeft = false, hasTrack = true)
        )
        assertEquals(
            NowPlayingItem.PLAY,
            nowPlayingAdjacent(NowPlayingItem.NEXT, moveLeft = true, hasTrack = true)
        )
        assertNull(nowPlayingAdjacent(NowPlayingItem.INFO, moveLeft = true, hasTrack = true))
        assertNull(nowPlayingAdjacent(NowPlayingItem.NEXT, moveLeft = false, hasTrack = true))
    }

    @Test
    fun `sin tema solo la portada y titulo son enfocables en la barra`() {
        assertNull(nowPlayingAdjacent(NowPlayingItem.INFO, moveLeft = false, hasTrack = false))
        assertNull(nowPlayingAdjacent(NowPlayingItem.INFO, moveLeft = true, hasTrack = false))
    }
}
