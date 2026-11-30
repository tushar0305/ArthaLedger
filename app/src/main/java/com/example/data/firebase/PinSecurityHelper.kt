package com.example.data.firebase

import java.security.MessageDigest
import java.security.SecureRandom

object PinSecurityHelper {

    fun generateSalt(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hashPin(pin: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = "$salt:$pin:artha_ledger_v1".toByteArray(Charsets.UTF_8)
        return digest.digest(input).joinToString("") { "%02x".format(it) }
    }

    fun verifyPin(enteredPin: String, storedHash: String?, storedSalt: String?): Boolean {
        if (storedHash.isNullOrBlank() || storedSalt.isNullOrBlank()) return false
        val candidate = hashPin(enteredPin, storedSalt)
        return MessageDigest.isEqual(candidate.toByteArray(), storedHash.toByteArray())
    }

    /**
     * Masks raw bank account numbers so only the last 4 digits are ever stored or displayed.
     */
    fun maskAccountNumber(raw: String?): String? {
        val digits = raw?.filter { it.isDigit() }.orEmpty()
        if (digits.isEmpty()) return null
        val tail = if (digits.length > 4) digits.takeLast(4) else digits
        return "XXXX-$tail"
    }
}
