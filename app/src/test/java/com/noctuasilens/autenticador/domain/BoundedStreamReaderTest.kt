package com.noctuasilens.autenticador.domain

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream

class BoundedStreamReaderTest {

    @Test
    fun readsExactLimitSuccessfully() {
        val data = ByteArray(1024) { (it % 127).toByte() }
        val result = BoundedStreamReader.readBytesWithLimit(ByteArrayInputStream(data), maxBytes = 1024)
        assertArrayEquals(data, result)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsStreamExceedingLimitByOneByte() {
        val data = ByteArray(1025) { 0x42 }
        BoundedStreamReader.readBytesWithLimit(ByteArrayInputStream(data), maxBytes = 1024)
    }

    @Test
    fun readsEmptyStream() {
        val result = BoundedStreamReader.readBytesWithLimit(ByteArrayInputStream(ByteArray(0)), maxBytes = 16)
        assertEquals(0, result.size)
    }

    @Test
    fun readsMultiChunkStreamWithinLimit() {
        val data = ByteArray(25_000) { (it and 0xFF).toByte() }
        val result = BoundedStreamReader.readBytesWithLimit(ByteArrayInputStream(data), maxBytes = 32_768)
        assertArrayEquals(data, result)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNegativeLimit() {
        BoundedStreamReader.readBytesWithLimit(ByteArrayInputStream(ByteArray(0)), maxBytes = -1)
    }
}
