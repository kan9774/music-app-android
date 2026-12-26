package com.kan9774.musicapp

import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.data.ConnectionCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConnectionCodecTest {
    @Test
    fun roundTripKeepsHostPortAndToken() {
        val original = ConnectionConfig(host = "192.0.2.10", port = 8787, token = "token-inventado")
        val decoded = ConnectionCodec.decode(ConnectionCodec.encode(original))
        assertEquals(original, decoded)
    }

    @Test
    fun decodeRejectsMissingOrInvalidData() {
        assertNull(ConnectionCodec.decode(null))
        assertNull(ConnectionCodec.decode(""))
        assertNull(ConnectionCodec.decode("no es json"))
        assertNull(ConnectionCodec.decode("""{"host":"192.0.2.10","port":8787,"token":""}"""))
        assertNull(ConnectionCodec.decode("""{"host":"","port":8787,"token":"x"}"""))
        assertNull(ConnectionCodec.decode("""{"host":"192.0.2.10","port":0,"token":"x"}"""))
        assertNull(ConnectionCodec.decode("""{"host":"192.0.2.10","port":70000,"token":"x"}"""))
    }

    @Test
    fun decodeNormalizesHost() {
        val decoded = ConnectionCodec.decode(
            """{"host":" http://192.0.2.10/ ","port":8787,"token":"token-inventado"}"""
        )
        assertEquals("192.0.2.10", decoded!!.host)
    }
}
