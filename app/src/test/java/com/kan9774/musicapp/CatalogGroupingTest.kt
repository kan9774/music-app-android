package com.kan9774.musicapp

import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.catalog.CatalogGrouping
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogGroupingTest {
    private fun track(id: String, album: String? = null, genre: String? = null) = Track(
        id = id,
        title = "Tema $id",
        artist = "Artista $id",
        album = album,
        genre = genre
    )

    @Test
    fun albumsGroupByDisplayAlbumAndDefaultSinAlbum() {
        val tracks = listOf(track("a"), track("b", album = "B"), track("c", album = "A"), track("d", album = "  "))
        val groups = CatalogGrouping.albums(tracks)
        assertEquals(listOf("A", "B", "Sin álbum"), groups.map { it.title })
        val sin = groups.first { it.title == "Sin álbum" }
        assertEquals(listOf("a", "d"), sin.tracks.map { it.id })
    }

    @Test
    fun genresIgnoreBlankAndKeepSeparateBuckets() {
        val tracks = listOf(track("a", genre = "Rock"), track("b", genre = null), track("c", genre = "  "), track("d", genre = "rock"))
        val groups = CatalogGrouping.genres(tracks)
        assertEquals(listOf("Rock", "rock"), groups.map { it.title })
        assertEquals(listOf("a"), groups[0].tracks.map { it.id })
        assertEquals(listOf("d"), groups[1].tracks.map { it.id })
    }

    @Test
    fun trackOrderIsPreservedInsideEachGroup() {
        val tracks = listOf(track("1", album = "X", genre = "G1"), track("2", album = "X", genre = "G2"), track("3", album = "X"))
        val albums = CatalogGrouping.albums(tracks)
        val x = albums.first { it.title == "X" }
        assertEquals(listOf("1", "2", "3"), x.tracks.map { it.id })
    }

    @Test
    fun naturalCompareOrdersNumbersByValue() {
        assertTrue(CatalogGrouping.compareNatural("tema2", "tema10") < 0)
        assertTrue(CatalogGrouping.compareNatural("tema10", "tema2") > 0)
        assertTrue(CatalogGrouping.compareNatural("Rock", "rock") < 0)
    }
}
