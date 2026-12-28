package com.kan9774.musicapp

import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.ui.HomeCardModel
import com.kan9774.musicapp.ui.HomeMoveTarget
import com.kan9774.musicapp.ui.HomeRowKind
import com.kan9774.musicapp.ui.HomeRowModel
import com.kan9774.musicapp.ui.HomeVerticalDirection
import com.kan9774.musicapp.ui.homeRowsWithLikes
import com.kan9774.musicapp.ui.homeVerticalTarget
import com.kan9774.musicapp.ui.mobile.MobileLibrarySection
import com.kan9774.musicapp.ui.mobile.visibleMobileLibrarySections
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LikesVisibilityTest {

    private fun likedTrack(id: String): Track = Track(id = id, title = id, artist = null)

    private val baseRows = listOf(
        HomeRowModel(
            HomeRowKind.LISTS,
            "Listas",
            listOf(
                HomeCardModel("list:1", "Mix", emptyList(), HomeRowKind.LISTS),
                HomeCardModel("plus:LISTS", "+", emptyList(), HomeRowKind.LISTS)
            )
        ),
        HomeRowModel(
            HomeRowKind.ALBUMS,
            "Álbumes",
            listOf(HomeCardModel("album:A", "A", emptyList(), HomeRowKind.ALBUMS))
        )
    )

    @Test
    fun `sin capacidad no se agrega la fila Tus me gusta en Inicio`() {
        val rows = homeRowsWithLikes(baseRows, likesSupported = false, likedTracks = listOf(likedTrack("a")))
        assertEquals(baseRows, rows)
    }

    @Test
    fun `con capacidad la fila Tus me gusta va primero y trae los temas`() {
        val liked = listOf(likedTrack("a"), likedTrack("b"))
        val rows = homeRowsWithLikes(baseRows, likesSupported = true, likedTracks = liked)
        assertEquals(HomeRowKind.LIKES, rows.first().kind)
        assertEquals("Tus me gusta", rows.first().title)
        assertEquals(1, rows.first().cards.size)
        assertEquals("likes", rows.first().cards[0].key)
        assertEquals(listOf("a", "b"), rows.first().cards[0].tracks.map { it.id })
        assertEquals(baseRows, rows.drop(1))
    }

    @Test
    fun `la navegacion vertical incluye la fila Tus me gusta sin romper el resto`() {
        val rows = homeRowsWithLikes(baseRows, likesSupported = true, likedTracks = listOf(likedTrack("a")))
        assertEquals(
            HomeMoveTarget.Card("list:1"),
            homeVerticalTarget(
                rows,
                HomeRowKind.LIKES,
                "likes",
                HomeVerticalDirection.DOWN,
                emptyMap()
            )
        )
        assertEquals(
            HomeMoveTarget.Card("likes"),
            homeVerticalTarget(
                rows,
                HomeRowKind.LISTS,
                "list:1",
                HomeVerticalDirection.UP,
                emptyMap()
            )
        )
    }

    @Test
    fun `la pestana Tus me gusta se oculta sin capacidad y aparece con capacidad`() {
        val hidden = visibleMobileLibrarySections(likesSupported = false)
        assertFalse(MobileLibrarySection.LIKES in hidden)
        assertTrue(MobileLibrarySection.MUSIC in hidden)

        val visible = visibleMobileLibrarySections(likesSupported = true)
        assertTrue(MobileLibrarySection.LIKES in visible)
    }
}
