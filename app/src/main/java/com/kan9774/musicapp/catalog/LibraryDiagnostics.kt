package com.kan9774.musicapp.catalog

import java.util.Locale

/** Medición de la última carga completa de la biblioteca. */
data class LibraryDiagnostics(
    val serverResponseMs: Long,
    val downloadMs: Long,
    val downloadedBytes: Long,
    val jsonParseMs: Long,
    val buildListMs: Long?,
    val trackCount: Int,
    val requestCount: Int,
    val notModifiedCount: Int,
    val fullDownloadCount: Int,
    val timestampMillis: Long,
    /** Tiempo que tardó la biblioteca guardada en disco en mostrarse al abrir la app. */
    val fromDiskMs: Long? = null,
    /** Tiempo desde que se toca Biblioteca hasta el primer cuadro con filas. */
    val libraryVisibleMs: Long? = null
) {
    val downloadedKb: Double
        get() = downloadedBytes / 1024.0

    val used304: Boolean
        get() = notModifiedCount > 0

    companion object {
        fun fromDiskCache(trackCount: Int, fromDiskMs: Long, timestampMillis: Long): LibraryDiagnostics =
            LibraryDiagnostics(
                serverResponseMs = 0L,
                downloadMs = 0L,
                downloadedBytes = 0L,
                jsonParseMs = 0L,
                buildListMs = null,
                trackCount = trackCount,
                requestCount = 0,
                notModifiedCount = 0,
                fullDownloadCount = 0,
                timestampMillis = timestampMillis,
                fromDiskMs = fromDiskMs
            )
    }
}

object LibraryDiagnosticsFormat {

    fun detailLines(diagnostics: LibraryDiagnostics?): List<String> {
        if (diagnostics == null) {
            return listOf("Todavía no hay datos de una carga en esta sesión.")
        }
        val kb = String.format(Locale.US, "%.1f", diagnostics.downloadedKb)
        val build = diagnostics.buildListMs?.let { "$it ms" } ?: "pendiente de verse"
        val fromDisk = diagnostics.fromDiskMs?.let { "$it ms" } ?: "—"
        val libraryVisible = diagnostics.libraryVisibleMs?.let { "$it ms" } ?: "—"
        val cacheLine = when {
            diagnostics.notModifiedCount > 0 && diagnostics.fullDownloadCount > 0 ->
                "304 (ETag): sí (${diagnostics.notModifiedCount} de ${diagnostics.requestCount} pedidos) · también bajó todo en ${diagnostics.fullDownloadCount}"
            diagnostics.notModifiedCount > 0 ->
                "304 (ETag): sí (${diagnostics.notModifiedCount} de ${diagnostics.requestCount} pedidos)"
            else ->
                "304 (ETag): no · bajó todo (${diagnostics.fullDownloadCount} pedidos)"
        }
        return listOf(
            "Respuesta del servidor (primer byte): ${diagnostics.serverResponseMs} ms",
            "Descarga: ${diagnostics.downloadMs} ms · $kb KB",
            "Procesado del JSON: ${diagnostics.jsonParseMs} ms",
            "Armado de la lista hasta verse: $build",
            "Biblioteca desde el toque hasta filas: $libraryVisible",
            "Mostrado desde disco (ms): $fromDisk",
            "Temas: ${diagnostics.trackCount}",
            "Pedidos: ${diagnostics.requestCount}",
            cacheLine
        )
    }

    fun fullText(diagnostics: LibraryDiagnostics?): String =
        (listOf("Diagnóstico de Biblioteca") + detailLines(diagnostics)).joinToString("\n")
}
