package com.noctuasilens.autenticador.domain

import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * Pure JVM bounded stream reader preventing OOM/DoS when reading untrusted files via SAF.
 */
object BoundedStreamReader {

    const val MAX_IMPORT_BYTES = 2 * 1024 * 1024 // 2 MiB

    /**
     * Reads all bytes from [inputStream] up to [maxBytes].
     *
     * @throws IllegalArgumentException if [maxBytes] is negative or stream exceeds [maxBytes].
     */
    fun readBytesWithLimit(
        inputStream: InputStream,
        maxBytes: Int = MAX_IMPORT_BYTES,
    ): ByteArray {
        require(maxBytes >= 0) { "maxBytes must be non-negative, got $maxBytes" }
        val output = ByteArrayOutputStream(minOf(maxBytes, 8192))
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = inputStream.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException(
                    "Input stream exceeds maximum allowed size ($maxBytes bytes)"
                )
            }
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }
}
