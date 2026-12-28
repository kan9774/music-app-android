package com.kan9774.musicapp

import com.kan9774.musicapp.api.ApiUrls
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ApiLikesUrlsTest {
    private val host = "192.0.2.10"

    @Test
    fun likesUrlUsesApiPrefixAndPagination() {
        assertEquals(
            "http://192.0.2.10:8787/api/v1/likes?limit=200&offset=100",
            ApiUrls.likesUrl(host, 8787, 200, 100)
        )
    }

    @Test
    fun likesUrlRejectsInvalidPagination() {
        assertThrows(IllegalArgumentException::class.java) {
            ApiUrls.likesUrl(host, 8787, 0, 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            ApiUrls.likesUrl(host, 8787, 50, -1)
        }
    }

    @Test
    fun likeUrlEncodesTrackId() {
        assertEquals(
            "http://192.0.2.10:8787/api/v1/likes/a%20b%2Fc",
            ApiUrls.likeUrl(host, 8787, "a b/c")
        )
    }
}
