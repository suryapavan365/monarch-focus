package com.monarchfocus.app.core.security

import com.monarchfocus.app.core.model.PinCredential
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {

    @Test
    fun hash_usesRandomSaltForUniqueness() {
        val first = PinHasher.hash("4829")
        val second = PinHasher.hash("4829")

        assertNotEquals(first.saltBase64, second.saltBase64)
        assertNotEquals(first.sha256HashBase64, second.sha256HashBase64)
        assertTrue(PinHasher.verify("4829", first))
        assertTrue(PinHasher.verify("4829", second))
    }

    @Test
    fun hash_withExplicitSaltIsDeterministic() {
        val salt = ByteArray(16) { it.toByte() }
        val first = PinHasher.hash("7391", salt)
        val second = PinHasher.hash("7391", salt)

        assertEquals(first, second)
    }

    @Test
    fun verify_acceptsValidAndRejectsInvalidOrMalformed() {
        val credential = PinHasher.hash("  123456  ")

        assertTrue(PinHasher.verify("123456", credential))
        assertTrue(PinHasher.verify(" 123456 ", credential))
        assertFalse(PinHasher.verify("123457", credential))
        assertFalse(PinHasher.verify("123", credential))

        assertFalse(PinHasher.verify("123456", PinCredential("not-base64!!!", "also-bad!!!")))
        assertFalse(PinHasher.verify("123456", PinCredential("", "")))
    }

    @Test
    fun lengthConstraints_enforcedConsistently() {
        assertFalse(PinHasher.isValidPinInput(""))
        assertFalse(PinHasher.isValidPinInput("123"))
        assertFalse(PinHasher.isValidPinInput("  123  "))
        assertTrue(PinHasher.isValidPinInput("1234"))
        assertTrue(PinHasher.isValidPinInput("a".repeat(24)))
        assertFalse(PinHasher.isValidPinInput("a".repeat(25)))

        val minCred = PinHasher.hash("1234")
        val maxCred = PinHasher.hash("x".repeat(24))
        assertTrue(PinHasher.verify("1234", minCred))
        assertTrue(PinHasher.verify("x".repeat(24), maxCred))
    }

    @Test(expected = IllegalArgumentException::class)
    fun hash_throwsWhenTooShort() {
        PinHasher.hash("12")
    }

    @Test(expected = IllegalArgumentException::class)
    fun hash_throwsWhenTooLong() {
        PinHasher.hash("9".repeat(25))
    }
}
