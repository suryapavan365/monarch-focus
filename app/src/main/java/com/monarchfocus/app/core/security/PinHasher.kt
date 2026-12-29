package com.monarchfocus.app.core.security

import com.monarchfocus.app.core.model.PinCredential
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Pure JVM helper for salted SHA-256 hashing and constant-time verification
 * of the emergency exit PIN.
 */
object PinHasher {
    const val MIN_PIN_LENGTH = 4
    const val MAX_PIN_LENGTH = 24
    const val SALT_LENGTH_BYTES = 16

    private const val HASH_ALGORITHM = "SHA-256"
    private val secureRandom = SecureRandom()

    /**
     * Returns true if the trimmed PIN input falls within the allowed length range.
     */
    fun isValidPinInput(pin: String): Boolean {
        return pin.trim().length in MIN_PIN_LENGTH..MAX_PIN_LENGTH
    }

    /**
     * Hashes [pin] with a 16-byte random salt (or caller-provided [saltBytes] for deterministic tests).
     *
     * @throws IllegalArgumentException if trimmed [pin] length is outside 4..24 or [saltBytes] is empty.
     */
    fun hash(pin: String, saltBytes: ByteArray? = null): PinCredential {
        val normalized = pin.trim()
        require(normalized.length in MIN_PIN_LENGTH..MAX_PIN_LENGTH) {
            "PIN length must be between $MIN_PIN_LENGTH and $MAX_PIN_LENGTH characters."
        }

        val salt = if (saltBytes != null) {
            require(saltBytes.isNotEmpty()) { "Salt bytes must not be empty." }
            saltBytes.copyOf()
        } else {
            ByteArray(SALT_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
        }

        val digestBytes = computeDigest(normalized, salt)
        val encoder = Base64.getEncoder()
        return PinCredential(
            saltBase64 = encoder.encodeToString(salt),
            sha256HashBase64 = encoder.encodeToString(digestBytes)
        )
    }

    /**
     * Verifies [pin] against [credential] using constant-time byte array comparison.
     */
    fun verify(pin: String, credential: PinCredential): Boolean {
        val normalized = pin.trim()
        if (normalized.length !in MIN_PIN_LENGTH..MAX_PIN_LENGTH) {
            return false
        }

        val decoder = Base64.getDecoder()
        val salt: ByteArray
        val expectedHash: ByteArray
        try {
            salt = decoder.decode(credential.saltBase64)
            expectedHash = decoder.decode(credential.sha256HashBase64)
        } catch (_: IllegalArgumentException) {
            return false
        }

        if (salt.isEmpty() || expectedHash.isEmpty()) {
            return false
        }

        val actualHash = computeDigest(normalized, salt)
        return MessageDigest.isEqual(expectedHash, actualHash)
    }

    private fun computeDigest(normalizedPin: String, salt: ByteArray): ByteArray {
        val digest = MessageDigest.getInstance(HASH_ALGORITHM)
        digest.update(salt)
        digest.update(normalizedPin.toByteArray(Charsets.UTF_8))
        return digest.digest()
    }
}
