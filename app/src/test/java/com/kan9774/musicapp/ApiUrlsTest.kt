package com.kan9774.musicapp

import com.kan9774.musicapp.api.ApiUrls
import com.kan9774.musicapp.api.ConnectionConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiUrlsTest {
    private val host = "192.0.2.10"

    @Test
    fun pingUrlUsesHttpAndPort() {
        assertEquals(
            "http://192.0.2.10:8787/api/v1/ping",
            ApiUrls.pingUrl(host, 8787)
        )
    }

    @Test
    fun infoUrlUsesCustomPort() {
        assertEquals(
            "http://192.0.2.10:9123/api/v1/info",
            ApiUrls.infoUrl(host, 9123)
        )
    }

    @Test
    fun tracksUrlIncludesPaginationQuery() {
        assertEquals(
            "http://192.0.2.10:8787/api/v1/tracks?limit=50&offset=100",
            ApiUrls.tracksUrl(host, 8787, limit = 50, offset = 100)
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun tracksUrlRejectsNonPositiveLimit() {
        ApiUrls.tracksUrl(host, 8787, limit = 0, offset = 0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun tracksUrlRejectsNegativeOffset() {
        ApiUrls.tracksUrl(host, 8787, limit = 50, offset = -1)
    }

    @Test
    fun audioUrlUsesTrackIdAndEncodesIt() {
        val config = ConnectionConfig(host = host, port = 8787, token = "token-inventado")
        assertEquals(
            "http://192.0.2.10:8787/api/v1/tracks/idFalso1234/audio",
            ApiUrls.trackAudioUrl(config, "idFalso1234")
        )
        assertEquals(
            "http://192.0.2.10:8787/api/v1/tracks/id%20con%20espacio/audio",
            ApiUrls.trackAudioUrl(config, "id con espacio")
        )
    }

    @Test
    fun audioUrlDoesNotContainToken() {
        val config = ConnectionConfig(host = host, port = 8787, token = "token-secreto-de-prueba")
        val url = ApiUrls.trackAudioUrl(config, "idFalso1234")
        assertFalse(url.contains(config.token))
        assertFalse(url.contains("token="))
    }

    @Test
    fun normalizeHostStripsSchemeAndTrailingSlash() {
        assertEquals(host, ApiUrls.normalizeHost("  http://192.0.2.10/ "))
        assertEquals(host, ApiUrls.normalizeHost("192.0.2.10"))
        assertEquals("pc-de-prueba.local", ApiUrls.normalizeHost("pc-de-prueba.local"))
    }

    @Test
    fun normalizeHostRejectsEmptyOrInvalidValues() {
        assertNull(ApiUrls.normalizeHost(""))
        assertNull(ApiUrls.normalizeHost("   "))
        assertNull(ApiUrls.normalizeHost("ftp://host"))
        assertNull(ApiUrls.normalizeHost("192.0.2.10:8787"))
        assertNull(ApiUrls.normalizeHost("host/con/ruta"))
        assertNull(ApiUrls.normalizeHost("host con espacio"))
    }

    @Test
    fun coverUrlUsesTrackIdSizeAndNoToken() {
        val config = ConnectionConfig(host = host, port = 8787, token = "token-secreto-de-prueba")
        assertEquals(
            "http://192.0.2.10:8787/api/v1/tracks/idFalso1234/cover?size=300",
            ApiUrls.trackCoverUrl(config, "idFalso1234")
        )
        assertEquals(
            "http://192.0.2.10:8787/api/v1/tracks/idFalso1234/cover?size=96",
            ApiUrls.trackCoverUrl(config, "idFalso1234", ApiUrls.LIST_COVER_SIZE)
        )
        assertEquals(
            "http://192.0.2.10:8787/api/v1/tracks/id%20con%20espacio/cover?size=600",
            ApiUrls.trackCoverUrl(config, "id con espacio", ApiUrls.PLAYER_COVER_SIZE)
        )
        val url = ApiUrls.trackCoverUrl(config, "idFalso1234", 300)
        assertFalse(url.contains(config.token))
        assertFalse(url.contains("token="))
    }

    @Test(expected = IllegalArgumentException::class)
    fun coverUrlRejectsSizeZero() {
        val config = ConnectionConfig(host = host, port = 8787, token = "token-inventado")
        ApiUrls.trackCoverUrl(config, "idFalso1234", 0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun coverUrlRejectsSizeAboveMaximum() {
        val config = ConnectionConfig(host = host, port = 8787, token = "token-inventado")
        ApiUrls.trackCoverUrl(config, "idFalso1234", 1201)
    }

    @Test
    fun defaultPortIs8787() {
        assertEquals(8787, ApiUrls.DEFAULT_PORT)
        val config = ConnectionConfig(host = host, token = "token-inventado")
        assertEquals(8787, config.port)
    }

    @Test
    fun portValidationAcceptsOnlyValidRange() {
        assertTrue(ApiUrls.isValidPort(1))
        assertTrue(ApiUrls.isValidPort(8787))
        assertTrue(ApiUrls.isValidPort(65535))
        assertFalse(ApiUrls.isValidPort(0))
        assertFalse(ApiUrls.isValidPort(65536))
        assertFalse(ApiUrls.isValidPort(-1))
    }
}
