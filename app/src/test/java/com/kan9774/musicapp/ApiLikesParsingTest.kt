package com.kan9774.musicapp

import com.kan9774.musicapp.api.ApiParseException
import com.kan9774.musicapp.api.ApiParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiLikesParsingTest {

    @Test
    fun parseInfoReadsLikesCapability() {
        val body = """
            {
              "api": {"version": "v1"},
              "capabilities": {"library": true, "likes": true}
            }
        """.trimIndent()
        val info = ApiParser.parseInfo(body)
        assertEquals(true, info.likesCapability)
    }

    @Test
    fun parseInfoReadsLikesFalseAndMissingAsNull() {
        val falseInfo = ApiParser.parseInfo(
            """{"api":{"version":"v1"},"capabilities":{"library":true,"likes":false}}"""
        )
        assertEquals(false, falseInfo.likesCapability)
        val missing = ApiParser.parseInfo("""{"api":{"version":"v1"},"capabilities":{"library":true}}""")
        assertNull(missing.likesCapability)
    }

    @Test
    fun parseLikesPageReadsItemsTrackAndPagination() {
        val body = """
            {
              "items": [
                {
                  "liked_at": "2026-12-28T15:04:05Z",
                  "track": {
                    "id": "tema1",
                    "title": "Canción",
                    "artist": "Artista",
                    "album": "Álbum",
                    "has_cover": true
                  }
                },
                {
                  "liked_at": "2026-12-27T10:00:00Z",
                  "track": {"id": "tema2", "title": "Otro"}
                }
              ],
              "page": {
                "limit": 50,
                "offset": 0,
                "total": 60,
                "next_offset": 2,
                "has_more": true
              },
              "library_revision": 187
            }
        """.trimIndent()
        val page = ApiParser.parseLikesPage(body)
        assertEquals(2, page.items.size)
        assertEquals("2026-12-28T15:04:05Z", page.items[0].likedAt)
        assertEquals("tema1", page.items[0].track.id)
        assertEquals("Canción", page.items[0].track.title)
        assertEquals("tema2", page.items[1].track.id)
        assertEquals(50, page.limit)
        assertEquals(0, page.offset)
        assertEquals(60, page.total)
        assertEquals(2, page.nextOffset)
        assertTrue(page.hasMore)
        assertEquals(187, page.libraryRevision)
    }

    @Test
    fun parseLikesPageHandlesLastPageWithNullNextOffset() {
        val body = """
            {
              "items": [],
              "page": {"limit": 200, "offset": 200, "total": 200, "next_offset": null, "has_more": false}
            }
        """.trimIndent()
        val page = ApiParser.parseLikesPage(body)
        assertTrue(page.items.isEmpty())
        assertNull(page.nextOffset)
        assertFalse(page.hasMore)
    }

    @Test(expected = ApiParseException::class)
    fun parseLikesPageRejectsMissingItems() {
        ApiParser.parseLikesPage("""{"page":{"limit":50,"offset":0,"total":0,"has_more":false}}""")
    }

    @Test(expected = ApiParseException::class)
    fun parseLikesPageRejectsMissingPage() {
        ApiParser.parseLikesPage("""{"items":[]}""")
    }

    @Test(expected = ApiParseException::class)
    fun parseLikesPageRejectsItemWithoutTrack() {
        ApiParser.parseLikesPage(
            """{"items":[{"liked_at":"2026-12-28T15:04:05Z"}],"page":{"limit":50,"offset":0,"total":1,"has_more":false}}"""
        )
    }

    @Test
    fun parseLikeResultReadsPutResponse() {
        val result = ApiParser.parseLikeResult(
            """{"id":"tema1","liked":true,"liked_at":"2026-12-28T15:04:05Z"}"""
        )
        assertEquals("tema1", result.id)
        assertTrue(result.liked)
        assertEquals("2026-12-28T15:04:05Z", result.likedAt)
    }

    @Test
    fun parseLikeResultReadsDeleteResponseWithoutLikedAt() {
        val result = ApiParser.parseLikeResult("""{"id":"tema1","liked":false}""")
        assertEquals("tema1", result.id)
        assertFalse(result.liked)
        assertNull(result.likedAt)
    }

    @Test(expected = ApiParseException::class)
    fun parseLikeResultRejectsMissingId() {
        ApiParser.parseLikeResult("""{"liked":true}""")
    }

    @Test(expected = ApiParseException::class)
    fun parseLikeResultRejectsMissingLiked() {
        ApiParser.parseLikeResult("""{"id":"tema1"}""")
    }
}
