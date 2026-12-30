package com.kan9774.musicapp.api

/** Acumula tiempos y tamaños de una carga de biblioteca sin alterar el comportamiento HTTP. */
class ApiTimingRecorder {

    private var responseNanos = 0L
    private var downloadNanos = 0L
    private var downloadedBytes = 0L
    private var parseNanos = 0L
    private var requestCount = 0
    private var notModifiedCount = 0
    private var fullDownloadCount = 0

    @Synchronized
    fun recordNetwork(
        responseNanos: Long,
        downloadNanos: Long,
        bodyBytes: Long,
        statusCode: Int
    ) {
        this.responseNanos += responseNanos.coerceAtLeast(0L)
        this.downloadNanos += downloadNanos.coerceAtLeast(0L)
        downloadedBytes += bodyBytes.coerceAtLeast(0L)
        requestCount += 1
        if (statusCode == 304) {
            notModifiedCount += 1
        } else if (statusCode in 200..299) {
            fullDownloadCount += 1
        }
    }

    @Synchronized
    fun recordParse(nanos: Long) {
        parseNanos += nanos.coerceAtLeast(0L)
    }

    @Synchronized
    fun snapshot(): ApiTimingSnapshot = ApiTimingSnapshot(
        serverResponseMs = responseNanos / NANOS_PER_MILLI,
        downloadMs = downloadNanos / NANOS_PER_MILLI,
        downloadedBytes = downloadedBytes,
        parseMs = parseNanos / NANOS_PER_MILLI,
        requestCount = requestCount,
        notModifiedCount = notModifiedCount,
        fullDownloadCount = fullDownloadCount
    )

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
    }
}

data class ApiTimingSnapshot(
    val serverResponseMs: Long,
    val downloadMs: Long,
    val downloadedBytes: Long,
    val parseMs: Long,
    val requestCount: Int,
    val notModifiedCount: Int,
    val fullDownloadCount: Int
)
