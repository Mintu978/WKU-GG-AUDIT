package com.example.utils

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Cryptographic password hashing and verification utility for staff portal credentials.
 * Uses salted PBKDF2-HMAC-SHA256 with constant-time comparison. Never logs or stores plaintext passwords.
 */
object PasswordSecurityUtils {
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val PREFIX = "pbkdf2_v1"
    private const val ITERATIONS = 65_536
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val TEMP_PASSWORD_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"
    const val MIN_PASSWORD_LENGTH = 6

    private val secureRandom = SecureRandom()

    fun isValidNewPassword(password: String): Boolean = password.trim().length >= MIN_PASSWORD_LENGTH

    fun hashPassword(plainPassword: String): String {
        val salt = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(salt)
        val derived = deriveKey(plainPassword.toCharArray(), salt)
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hashB64 = Base64.encodeToString(derived, Base64.NO_WRAP)
        return "$PREFIX$$saltB64$$hashB64"
    }

    fun verifyPassword(plainPassword: String, storedHash: String?): Boolean {
        if (plainPassword.isEmpty() || storedHash.isNullOrBlank()) return false
        val parts = storedHash.split('$')
        if (parts.size != 3 || parts[0] != PREFIX) return false
        return try {
            val salt = Base64.decode(parts[1], Base64.NO_WRAP)
            val expectedHash = Base64.decode(parts[2], Base64.NO_WRAP)
            val actualHash = deriveKey(plainPassword.toCharArray(), salt)
            MessageDigest.isEqual(actualHash, expectedHash)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Generates a readable, high-entropy temporary password for Owner-assisted password resets
     * (e.g. "Wku-7kPm-9xQa").
     */
    fun generateTemporaryPassword(): String {
        fun chunk(len: Int): String = buildString(len) {
            repeat(len) {
                append(TEMP_PASSWORD_ALPHABET[secureRandom.nextInt(TEMP_PASSWORD_ALPHABET.length)])
            }
        }
        return "Wku-${chunk(4)}-${chunk(4)}"
    }

    private fun deriveKey(password: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password, salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(ALGORITHM)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
