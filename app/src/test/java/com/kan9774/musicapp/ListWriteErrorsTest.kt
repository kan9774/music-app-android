package com.kan9774.musicapp

import com.kan9774.musicapp.api.ApiParser
import com.kan9774.musicapp.api.ListWriteErrorKind
import com.kan9774.musicapp.api.ListWriteErrors
import com.kan9774.musicapp.api.ListWriteException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class ListWriteErrorsTest {

    @Test
    fun nombreDuplicadoTieneMensajeClaro() {
        val error = ListWriteErrors.map(409, "duplicate_name", "duplicate_name")
        assertEquals(ListWriteErrorKind.DUPLICATE_NAME, error.kind)
        assertEquals("Ya existe una playlist con ese nombre.", error.message)
    }

    @Test
    fun conflictoDeVersionExplicaQueSeRecargoElEstado() {
        val error = ListWriteErrors.map(412, "precondition_failed", "etag mismatch")
        assertEquals(ListWriteErrorKind.PRECONDITION_FAILED, error.kind)
        assertEquals("La playlist cambió en la PC. Se recargó el estado actual.", error.message)
    }

    @Test
    fun faltaIfMatchSeInformaComoErrorDeVersion() {
        val error = ListWriteErrors.map(428, "precondition_required", "If-Match required")
        assertEquals(ListWriteErrorKind.PRECONDITION_REQUIRED, error.kind)
        assertTrue((error.message ?: "").isNotBlank())
    }

    @Test
    fun temaQuitadoYOrdenIncompatibleTienenMensajesEspecificos() {
        val item = ListWriteErrors.map(404, "item_not_found", "missing")
        assertEquals(ListWriteErrorKind.ITEM_NOT_FOUND, item.kind)
        assertEquals("Ese tema ya no está en la playlist.", item.message)

        val order = ListWriteErrors.map(422, "order_mismatch", "bad order")
        assertEquals(ListWriteErrorKind.ORDER_MISMATCH, order.kind)
        assertEquals(
            "La playlist cambió y no se pudo guardar el nuevo orden. Se recargó el estado actual.",
            order.message
        )

        val invalid = ListWriteErrors.map(422, "invalid_track_ids", "invalid ids")
        assertEquals(ListWriteErrorKind.INVALID_TRACK_IDS, invalid.kind)
        assertTrue((invalid.message ?: "").isNotBlank())
    }

    @Test
    fun otrosErroresSeMapeanCorrectamente() {
        assertEquals(ListWriteErrorKind.VALIDATION, ListWriteErrors.map(400, "validation_error", "bad").kind)
        assertEquals(ListWriteErrorKind.UNAUTHORIZED, ListWriteErrors.map(401, "unauthorized", null).kind)
        assertEquals(ListWriteErrorKind.FORBIDDEN, ListWriteErrors.map(403, "forbidden", null).kind)
        assertEquals(ListWriteErrorKind.NOT_FOUND, ListWriteErrors.map(404, "not_found", null).kind)
        assertEquals(ListWriteErrorKind.CONFLICT, ListWriteErrors.map(409, "conflict", null).kind)
        assertEquals(ListWriteErrorKind.PAYLOAD_TOO_LARGE, ListWriteErrors.map(413, "payload_too_large", null).kind)
        assertEquals(ListWriteErrorKind.SERVER, ListWriteErrors.map(500, "internal", "boom").kind)
    }

    @Test
    fun pcInalcanzableYTimeoutTienenMensajesClaros() {
        val unreachable = ListWriteErrors.network(ConnectException("refused"))
        assertEquals(ListWriteErrorKind.UNREACHABLE, unreachable.kind)
        assertTrue((unreachable.message ?: "").contains("PC"))
        assertTrue((unreachable.message ?: "").contains("Tailscale"))

        val dns = ListWriteErrors.network(UnknownHostException("host"))
        assertEquals(ListWriteErrorKind.UNREACHABLE, dns.kind)

        val timeout = ListWriteErrors.network(SocketTimeoutException())
        assertEquals(ListWriteErrorKind.TIMEOUT, timeout.kind)
        assertTrue((timeout.message ?: "").contains("tardó demasiado"))
    }

    @Test
    fun excepcionUsaElMensajeMapeado() {
        val error = ListWriteException(ListWriteErrorKind.DUPLICATE_NAME)
        assertEquals("Ya existe una playlist con ese nombre.", error.message)
    }

    @Test
    fun parserLeeEtagYRespuestasDeEscritura() {
        val created = ApiParser.parseUserList(
            """{"id":7,"name":"Auto","track_count":0,"revision":1,"etag":"\"lst-7-1\""}"""
        )
        assertEquals(7, created.id)
        assertEquals(1, created.revision)
        assertEquals("\"lst-7-1\"", created.etag)

        val added = ApiParser.parseAddTracksResult(
            """{"list_id":7,"revision":5,"etag":"\"lst-7-5\"","added":["a"],"skipped":[{"id":"b","reason":"already_in_list"}],"track_count":13,"library_revision":9}"""
        )
        assertEquals(5, added.revision)
        assertEquals("\"lst-7-5\"", added.etag)
        assertEquals(listOf("a"), added.added)
        assertEquals(listOf("b"), added.skipped)
        assertEquals(13, added.trackCount)

        val removed = ApiParser.parseRemoveTrackResult(
            """{"list_id":7,"revision":6,"etag":"\"lst-7-6\"","removed":true,"track_count":12}"""
        )
        assertEquals(6, removed.revision)
        assertEquals(true, removed.removed)

        val reordered = ApiParser.parseReorderResult(
            """{"list_id":7,"revision":7,"etag":"\"lst-7-7\"","track_ids":["b","a"],"track_count":2}"""
        )
        assertEquals(listOf("b", "a"), reordered.trackIds)
        assertEquals(2, reordered.trackCount)
    }
}
