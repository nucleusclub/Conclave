package com.docmind.core.pdf

import java.io.InputStream
import java.security.MessageDigest

object PdfHasher {
    private const val BUFFER_SIZE = 8192

    fun sha256(inputStream: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(BUFFER_SIZE)
        var bytesRead = inputStream.read(buffer)
        while (bytesRead != -1) {
            digest.update(buffer, 0, bytesRead)
            bytesRead = inputStream.read(buffer)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
