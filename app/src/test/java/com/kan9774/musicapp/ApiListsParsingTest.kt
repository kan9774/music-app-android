package com.kan9774.musicapp

import com.kan9774.musicapp.api.ApiParser
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ApiListsParsingTest {
    @Test
    fun parseListsReadsItemsAndTotals() {
        val body = """
            {
              "items": [
                {"id": 7, "name": "Mix", "track_count": 2, "revision": 3},
                {"id": 8, "name": "Vacía", "track_count": 0, "revision": 1}
              ],
              "total": 2,
              "library_revision": 187
            }
        """.trimIndent()
        val lists = ApiParser.parseLists(body)
        assertEquals(2, lists.items.size)
        assertEquals(7, lists.items[0].id)
        assertEquals("Mix", lists.items[0].displayName)
        assertEquals(2, lists.items[0].trackCount)
        assertEquals(3, lists.items[0].revision!!)
        assertEquals(2, lists.total!!)
        assertEquals(187, lists.libraryRevision!!)
    }

    @Test
    fun parseListItemsPageReadsItemsAndTracks() {
        val body = """
            {
              "list_id": 7,
              "revision": 3,
              "items": [
                {"position": 0, "available": true, "track": {"id": "a", "title": "A", "artist": "X", "genre": "Rock", "track_number": 2}},
                {"position": 1, "available": false, "track": {"id": "b", "title": "B", "artist": null}}
              ],
              "page": {"limit": 500, "offset": 0, "total": 2, "next_offset": null, "has_more": false}
            }
        """.trimIndent()
        val page = ApiParser.parseListItemsPage(body)
        assertEquals(2, page.items.size)
        assertEquals(true, page.items[0].available)
        assertEquals(0, page.items[0].position)
        assertEquals("Rock", page.items[0].track.genre)
        assertEquals(2, page.items[0].track.trackNumber!!)
        assertEquals(false, page.items[1].available)
        assertFalse(page.hasMore)
        assertNull(page.nextOffset)
    }

    @Test
    fun parseTrackReadsGenreAndTrackNumber() {
        val track = ApiParser.parseTrack(
            JSONObject("""{"id": "a1", "title": "Canción", "artist": "Artista", "album": "Álbum", "genre": "Rock", "track_number": 3, "disc_number": 1}""")
        )
        assertEquals("a1", track.id)
        assertEquals("Rock", track.genre)
        assertEquals(3, track.trackNumber!!)
    }
}
