package com.kan9774.musicapp

import com.kan9774.musicapp.ui.CoverDiskCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class CoverDiskCacheTest {

    @Test
    fun `el limite de portadas en disco es de 50 MB`() {
        assertEquals(50L * 1024L * 1024L, CoverDiskCache.MAX_BYTES)
    }

    @Test
    fun `poda los archivos mas viejos hasta respetar el limite`() {
        val dir = Files.createTempDirectory("covers-test").toFile()
        try {
            val oldest = File(dir, "a").apply { writeBytes(ByteArray(4)); setLastModified(1_000L) }
            val middle = File(dir, "b").apply { writeBytes(ByteArray(4)); setLastModified(2_000L) }
            val newest = File(dir, "c").apply { writeBytes(ByteArray(4)); setLastModified(3_000L) }

            CoverDiskCache.prune(dir, maxBytes = 8L)

            assertFalse(oldest.exists())
            assertTrue(middle.exists())
            assertTrue(newest.exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}
