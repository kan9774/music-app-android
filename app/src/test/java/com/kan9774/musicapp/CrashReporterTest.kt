package com.kan9774.musicapp

import com.kan9774.musicapp.api.ConnectionConfig
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashReporterTest {

    @Test
    fun sanitizeQuitaTokenHostUrlYBearer() {
        val raw = buildString {
            append("Error al conectar a http://192.168.0.10:8080/api con token=secreto1234567890\n")
            append("host 192.168.0.10 puerto 8080\n")
            append("Authorization: Bearer abc.def.ghi\n")
            append("token: super-token-12345678901234567890")
        }
        val clean = CrashReporter.sanitize(
            raw,
            ConnectionConfig(host = "192.168.0.10", port = 8080, token = "super-token-12345678901234567890")
        )
        assertFalse(clean.contains("192.168.0.10"))
        assertFalse(clean.contains("super-token-12345678901234567890"))
        assertFalse(clean.contains("abc.def.ghi"))
        assertFalse(clean.contains("http://"))
        assertTrue(clean.contains("[dirección]"))
        assertTrue(clean.contains("[token]"))
        assertTrue(clean.contains("[url]"))
    }

    @Test
    fun sanitizeQuitaTokensYPermisosSinConexion() {
        val raw = "IllegalArgumentException: fallo\nat Foo.bar(Foo.kt:1)\nBearer xyz123"
        val clean = CrashReporter.sanitize(raw, null)
        assertTrue(clean.contains("IllegalArgumentException: fallo"))
        assertFalse(clean.contains("xyz123"))
        assertTrue(clean.contains("Bearer [token]"))
    }
}
