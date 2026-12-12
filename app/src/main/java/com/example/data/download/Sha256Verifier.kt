package com.example.data.download

import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

sealed interface ChecksumResult {
    data class Verified(val actualSha256: String) : ChecksumResult
    data class Mismatch(val expected: String, val actual: String) : ChecksumResult
    data class NotConfigured(val actualSha256: String) : ChecksumResult
}

object Sha256Verifier {
    private val HEX_64_REGEX = Regex("^[a-fA-F0-9]{64}$")

    fun isValidSha256Hex(value: String): Boolean = HEX_64_REGEX.matches(value.trim())

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        FileInputStream(file).use { input ->
            var read = input.read(buffer)
            while (read > 0) {
                digest.update(buffer, 0, read)
                read = input.read(buffer)
            }
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
    }

    fun verify(file: File, expectedSha256: String): ChecksumResult {
        val actual = computeSha256(file)
        val trimmedExpected = expectedSha256.trim().lowercase()
        if (!isValidSha256Hex(trimmedExpected)) {
            return ChecksumResult.NotConfigured(actualSha256 = actual)
        }
        return if (actual.equals(trimmedExpected, ignoreCase = true)) {
            ChecksumResult.Verified(actualSha256 = actual)
        } else {
            ChecksumResult.Mismatch(expected = trimmedExpected, actual = actual)
        }
    }
}
