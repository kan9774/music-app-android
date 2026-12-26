package com.kan9774.musicapp

import com.kan9774.musicapp.api.ApiFailure
import com.kan9774.musicapp.api.ApiFailureKind
import com.kan9774.musicapp.api.ApiParseException
import com.kan9774.musicapp.api.ApiParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ApiParsingTest {

    @Test
    fun parsePingReadsExpectedFields() {
        val body = """
            {
              "ok": true,
              "api": "v1",
              "app_name": "App-de-prueba",
              "app_version": "9.9.9",
              "server_name": "PC-inventada",
              "time": "2026-01-02T03:04:05Z"
            }
        """.trimIndent()
        val ping = ApiParser.parsePing(body)
        assertTrue(ping.ok)
        assertEquals("v1", ping.api)
        assertEquals("App-de-prueba", ping.appName)
        assertEquals("9.9.9", ping.appVersion)
        assertEquals("PC-inventada", ping.serverName)
    }

    @Test(expected = ApiParseException::class)
    fun parsePingRejectsNonJson() {
        ApiParser.parsePing("<html>no es json</html>")
    }

    @Test(expected = ApiParseException::class)
    fun parsePingRejectsFalseOk() {
        ApiParser.parsePing("""{"ok":false,"api":"v1"}""")
    }

    @Test(expected = ApiParseException::class)
    fun parsePingRejectsWrongApiVersion() {
        ApiParser.parsePing("""{"ok":true,"api":"v2"}""")
    }

    @Test(expected = ApiParseException::class)
    fun parsePingRejectsMissingApi() {
        ApiParser.parsePing("""{"ok":true}""")
    }

    @Test
    fun parseInfoReadsApiCapabilitiesAndLimits() {
        val body = """
            {
              "server_name": "PC-inventada",
              "app_name": "App-de-prueba",
              "app_version": "9.9.9",
              "api": {"version": "v1"},
              "capabilities": {"library": true, "covers": false},
              "limits": {"page_default": 50, "page_max": 200}
            }
        """.trimIndent()
        val info = ApiParser.parseInfo(body)
        assertEquals("PC-inventada", info.serverName)
        assertEquals("v1", info.apiVersion)
        assertEquals(true, info.libraryCapability)
        assertEquals(200, info.pageMax)
    }

    @Test
    fun parseInfoAllowsMissingCapabilities() {
        val info = ApiParser.parseInfo("""{"api":{"version":"v1"},"server_name":null}""")
        assertEquals("v1", info.apiVersion)
        assertNull(info.libraryCapability)
        assertNull(info.serverName)
    }

    @Test(expected = ApiParseException::class)
    fun parseInfoRejectsWrongVersion() {
        ApiParser.parseInfo("""{"api":{"version":"v2"}}""")
    }

    @Test(expected = ApiParseException::class)
    fun parseInfoRejectsMissingApiObject() {
        ApiParser.parseInfo("""{"server_name":"PC-inventada"}""")
    }

    @Test
    fun parseTracksPageReadsItemsAndPagination() {
        val body = """
            {
              "items": [
                {
                  "id": "idFalso1234",
                  "title": "Tema de mentira",
                  "artist": "Artista inventado",
                  "album": "Álbum falso",
                  "duration_seconds": 123.5
                },
                {
                  "id": "otroIdFalso",
                  "title": "Segundo tema falso",
                  "artist": null
                }
              ],
              "page": {
                "limit": 50,
                "offset": 50,
                "total": 120,
                "next_offset": 100,
                "has_more": true
              }
            }
        """.trimIndent()
        val page = ApiParser.parseTracksPage(body)
        assertEquals(2, page.items.size)
        assertEquals("idFalso1234", page.items[0].id)
        assertEquals("Tema de mentira", page.items[0].title)
        assertEquals("Artista inventado", page.items[0].artist)
        assertEquals(123.5, page.items[0].durationSeconds!!, 0.001)
        assertEquals("Artista desconocido", page.items[1].displayArtist)
        assertEquals("Segundo tema falso", page.items[1].displayTitle)
        assertEquals(50, page.limit)
        assertEquals(50, page.offset)
        assertEquals(120, page.total)
        assertEquals(100, page.nextOffset)
        assertTrue(page.hasMore)
    }

    @Test
    fun parseTracksPageHandlesLastPageWithNullNextOffset() {
        val body = """
            {
              "items": [],
              "page": {"limit": 50, "offset": 200, "total": 200, "next_offset": null, "has_more": false}
            }
        """.trimIndent()
        val page = ApiParser.parseTracksPage(body)
        assertTrue(page.items.isEmpty())
        assertNull(page.nextOffset)
        assertFalse(page.hasMore)
        assertEquals(200, page.total)
    }

    @Test(expected = ApiParseException::class)
    fun parseTracksPageRejectsMissingItems() {
        ApiParser.parseTracksPage("""{"page":{"limit":50,"offset":0,"total":0,"has_more":false}}""")
    }

    @Test(expected = ApiParseException::class)
    fun parseTracksPageRejectsMissingPage() {
        ApiParser.parseTracksPage("""{"items":[]}""")
    }

    @Test(expected = ApiParseException::class)
    fun parseTracksPageRejectsItemWithoutId() {
        ApiParser.parseTracksPage(
            """{"items":[{"title":"Sin id"}],"page":{"limit":50,"offset":0,"total":1,"has_more":false}}"""
        )
    }

    @Test
    fun parseTracksPageDefaultsBlankTitle() {
        val page = ApiParser.parseTracksPage(
            """{"items":[{"id":"id1","title":"   ","artist":"  "}],"page":{"limit":50,"offset":0,"total":1,"has_more":false}}"""
        )
        assertEquals("Sin título", page.items[0].displayTitle)
        assertEquals("Artista desconocido", page.items[0].displayArtist)
    }

    @Test
    fun parseTracksPageReadsHasCoverFlag() {
        val page = ApiParser.parseTracksPage(
            """
            {
              "items": [
                {"id": "id1", "title": "Con portada", "has_cover": true},
                {"id": "id2", "title": "Sin portada", "has_cover": false},
                {"id": "id3", "title": "Sin dato"}
              ],
              "page": {"limit": 50, "offset": 0, "total": 3, "has_more": false}
            }
            """.trimIndent()
        )
        assertEquals(true, page.items[0].hasCover)
        assertEquals(false, page.items[1].hasCover)
        assertNull(page.items[2].hasCover)
    }

    @Test
    fun parseApiErrorReadsCodeAndMessage() {
        val error = ApiParser.parseApiError(
            """{"error":{"code":"unauthorized","message":"Token inválido","request_id":"req-1"}}"""
        )
        assertNotNull(error)
        assertEquals("unauthorized", error!!.code)
        assertEquals("Token inválido", error.message)
    }

    @Test
    fun parseApiErrorReturnsNullForEmptyOrInvalidBody() {
        assertNull(ApiParser.parseApiError(null))
        assertNull(ApiParser.parseApiError(""))
        assertNull(ApiParser.parseApiError("no es json"))
        assertNull(ApiParser.parseApiError("""{"otra":"cosa"}"""))
    }

    @Test
    fun unauthorizedStatusMapsToInvalidToken() {
        val failure = ApiFailure.fromHttpStatus(401, """{"error":{"code":"unauthorized","message":"x"}}""")
        assertEquals(ApiFailureKind.INVALID_TOKEN, failure.kind)
        assertEquals(401, failure.httpCode)
        assertTrue(failure.message!!.contains("401"))
    }

    @Test
    fun otherStatusMapsToUnexpectedWithHttpCode() {
        val failure = ApiFailure.fromHttpStatus(
            500,
            """{"error":{"code":"internal_error","message":"falló algo en la PC"}}"""
        )
        assertEquals(ApiFailureKind.UNEXPECTED_RESPONSE, failure.kind)
        assertEquals(500, failure.httpCode)
        assertEquals("internal_error", failure.serverCode)
        assertTrue(failure.message!!.contains("HTTP 500"))
    }

    @Test
    fun forbiddenStatusIncludesCodeAndIsNotReportedAsBadToken() {
        val failure = ApiFailure.fromHttpStatus(403, "")
        assertEquals(ApiFailureKind.UNEXPECTED_RESPONSE, failure.kind)
        assertEquals(403, failure.httpCode)
        assertTrue(failure.message!!.contains("HTTP 403"))
    }

    @Test
    fun parseFailureIncludesHttpCode() {
        val failure = ApiFailure.fromParseError(200, ApiParseException("La respuesta no es JSON válido."))
        assertEquals(ApiFailureKind.UNEXPECTED_RESPONSE, failure.kind)
        assertEquals(200, failure.httpCode)
        assertTrue(failure.message!!.contains("HTTP 200"))
    }

    @Test
    fun unreachableFailureHasNoHttpCode() {
        val failure = ApiFailure.unreachable()
        assertEquals(ApiFailureKind.UNREACHABLE, failure.kind)
        assertNull(failure.httpCode)
        assertTrue(failure.message!!.contains("PC"))
    }

    @Test
    fun failureMessagesNeverContainToken() {
        val fakeToken = "token-falso-no-mostrar"
        val failure = try {
            ApiFailure.fromHttpStatus(
                401,
                """{"error":{"code":"unauthorized","message":"token $fakeToken rechazado"}}"""
            )
        } catch (e: Throwable) {
            fail("No debía lanzar: ${e.message}")
            return
        }
        assertFalse(failure.message!!.contains(fakeToken))
    }
}
