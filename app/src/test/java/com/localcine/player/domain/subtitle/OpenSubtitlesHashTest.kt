package com.localcine.player.domain.subtitle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpenSubtitlesHashTest {

    @Test
    fun `returns null for empty byte array`() {
        assertNull(OpenSubtitlesHash.computeFromBytes(ByteArray(0)))
    }

    @Test
    fun `computes deterministic 16-char hex 64-bit hash`() {
        val data = ByteArray(150_000) { idx -> (idx % 251).toByte() }
        val hash1 = OpenSubtitlesHash.computeFromBytes(data)
        val hash2 = OpenSubtitlesHash.computeFromBytes(data)
        assertEquals(16, hash1?.length)
        assertEquals(hash1, hash2)

        // Modifying tail bytes changes hash
        val modified = data.copyOf()
        modified[modified.lastIndex - 16] = (modified[modified.lastIndex - 16] + 1).toByte()
        val hash3 = OpenSubtitlesHash.computeFromBytes(modified)
        assertNotEquals(hash1, hash3)
    }
}
