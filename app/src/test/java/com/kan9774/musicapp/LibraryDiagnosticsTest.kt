package com.kan9774.musicapp

import com.kan9774.musicapp.api.ApiTimingRecorder
import com.kan9774.musicapp.catalog.LibraryDiagnostics
import com.kan9774.musicapp.catalog.LibraryDiagnosticsFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryDiagnosticsTest {

    private fun sample(
        buildListMs: Long? = 42L,
        notModified: Int = 0,
        full: Int = 9
    ) = LibraryDiagnostics(
        serverResponseMs = 1713L,
        downloadMs = 12L,
        downloadedBytes = 372_393L,
        jsonParseMs = 31L,
        buildListMs = buildListMs,
        trackCount = 702,
        requestCount = 9,
        notModifiedCount = notModified,
        fullDownloadCount = full,
        timestampMillis = 1L
    )

    @Test
    fun detalleIncluyeTodasLasFasesYElTamanoEnKb() {
        val lines = LibraryDiagnosticsFormat.detailLines(sample())
        assertTrue(lines.any { it.contains("1713 ms") })
        assertTrue(lines.any { it.contains("12 ms") && it.contains("363.7 KB") })
        assertTrue(lines.any { it.contains("31 ms") })
        assertTrue(lines.any { it.contains("42 ms") })
        assertTrue(lines.any { it.contains("Temas: 702") })
        assertTrue(lines.any { it.contains("Pedidos: 9") })
        assertTrue(lines.any { it.contains("304 (ETag): no") && it.contains("bajó todo") })
    }

    @Test
    fun indica304CuandoElServidorRespondioNotModified() {
        val lines = LibraryDiagnosticsFormat.detailLines(sample(notModified = 4, full = 5))
        assertTrue(lines.any { it.contains("304 (ETag): sí (4 de 9 pedidos)") })
    }

    @Test
    fun incluyeElTiempoMostradoDesdeDisco() {
        val lines = LibraryDiagnosticsFormat.detailLines(sample().copy(fromDiskMs = 18L))
        assertTrue(lines.any { it.contains("Mostrado desde disco (ms): 18 ms") })
        val pending = LibraryDiagnosticsFormat.detailLines(sample().copy(fromDiskMs = null))
        assertTrue(pending.any { it.contains("Mostrado desde disco (ms): —") })
    }

    @Test
    fun incluyeElTiempoDesdeElToqueDeBibliotecaHastaFilas() {
        val lines = LibraryDiagnosticsFormat.detailLines(sample().copy(libraryVisibleMs = 87L))
        assertTrue(lines.any { it.contains("Biblioteca desde el toque hasta filas: 87 ms") })
        val pending = LibraryDiagnosticsFormat.detailLines(sample().copy(libraryVisibleMs = null))
        assertTrue(pending.any { it.contains("Biblioteca desde el toque hasta filas: —") })
    }

    @Test
    fun sinDiagnosticoMuestraMensajeYNoRompeLaCopia() {
        val lines = LibraryDiagnosticsFormat.detailLines(null)
        assertTrue(lines.single().contains("Todavía no hay datos"))
        assertTrue(LibraryDiagnosticsFormat.fullText(null).startsWith("Diagnóstico de Biblioteca"))
    }

    @Test
    fun recorderAcumulaPedidosRedondosY304() {
        val recorder = ApiTimingRecorder()
        recorder.recordNetwork(2_000_000L, 3_000_000L, 1_024L, 200)
        recorder.recordNetwork(4_000_000L, 1_000_000L, 0L, 304)
        recorder.recordParse(5_000_000L)
        val snapshot = recorder.snapshot()
        assertEquals(6L, snapshot.serverResponseMs)
        assertEquals(4L, snapshot.downloadMs)
        assertEquals(1_024L, snapshot.downloadedBytes)
        assertEquals(5L, snapshot.parseMs)
        assertEquals(2, snapshot.requestCount)
        assertEquals(1, snapshot.notModifiedCount)
        assertEquals(1, snapshot.fullDownloadCount)
    }
}
