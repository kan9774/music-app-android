package com.kan9774.musicapp

import com.kan9774.musicapp.api.ApiParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistPermissionsTest {
    @Test
    fun parseListsReadsCanEditAndSharedReadonly() {
        val body = """
            {
              "items": [
                {"id": 1, "name": "Mía", "track_count": 2, "etag": "\"lst-1-3\"",
                 "shared_readonly": true, "can_edit": true},
                {"id": 2, "name": "De Ana", "track_count": 5, "etag": "\"lst-2-1\"",
                 "shared_readonly": true, "can_edit": false}
              ],
              "total": 2
            }
        """.trimIndent()
        val lists = ApiParser.parseLists(body)
        assertEquals(2, lists.items.size)
        val own = lists.items[0]
        assertTrue(own.canEdit)
        assertTrue(own.sharedReadonly)
        val foreign = lists.items[1]
        assertFalse(foreign.canEdit)
        assertTrue(foreign.sharedReadonly)
    }

    @Test
    fun parseListsKeepsEditableDefaultForLegacyServers() {
        val body = """
            {"items":[{"id":1,"name":"Vieja","track_count":0}],"total":1}
        """.trimIndent()
        val list = ApiParser.parseLists(body).items.single()
        assertTrue(list.canEdit)
        assertFalse(list.sharedReadonly)
    }

    @Test
    fun parseSharedPatchResponseUpdatesState() {
        val updated = ApiParser.parseUserList(
            """{"id":4,"name":"Mix","track_count":3,"revision":2,
                "etag":"\"lst-4-2\"","shared_readonly":false,"can_edit":true}"""
        )
        assertEquals(4, updated.id)
        assertEquals(2, updated.revision)
        assertFalse(updated.sharedReadonly)
        assertTrue(updated.canEdit)
    }
}
