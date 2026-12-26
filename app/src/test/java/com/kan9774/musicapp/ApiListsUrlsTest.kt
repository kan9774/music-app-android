package com.kan9774.musicapp

import com.kan9774.musicapp.api.ApiUrls
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ApiListsUrlsTest {
    private val host = "192.0.2.10"

    @Test
    fun listsUrlUsesApiPrefix() {
        assertEquals(
            "http://192.0.2.10:8787/api/v1/lists",
            ApiUrls.listsUrl(host, 8787)
        )
    }

    @Test
    fun listItemsUrlUsesListIdAndPagination() {
        assertEquals(
            "http://192.0.2.10:8787/api/v1/lists/7/items?limit=500&offset=0",
            ApiUrls.listItemsUrl(host, 8787, 7, 500, 0)
        )
    }

    @Test
    fun listItemsUrlRejectsInvalidPagination() {
        assertThrows(IllegalArgumentException::class.java) {
            ApiUrls.listItemsUrl(host, 8787, 7, 0, 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            ApiUrls.listItemsUrl(host, 8787, 7, 500, -1)
        }
    }
}
