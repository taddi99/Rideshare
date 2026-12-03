package com.example.data.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object SecurityUtils {
  private val secureRandom = SecureRandom()
  private const val ITERATIONS = 10000
  private const val KEY_LENGTH_BITS = 256

  fun hashSecret(secret: String): String {
    val salt = ByteArray(16)
    secureRandom.nextBytes(salt)
    val hash = pbkdf2(secret.toCharArray(), salt)
    return "${salt.toHex()}:${hash.toHex()}"
  }

  fun verifySecret(secret: String, stored: String): Boolean {
    val parts = stored.split(":")
    if (parts.size != 2) return false
    return try {
      val salt = parts[0].fromHex()
      val expectedHash = parts[1].fromHex()
      val candidateHash = pbkdf2(secret.toCharArray(), salt)
      MessageDigest.isEqual(candidateHash, expectedHash)
    } catch (_: IllegalArgumentException) {
      false
    }
  }

  private fun pbkdf2(chars: CharArray, salt: ByteArray): ByteArray {
    val spec = PBEKeySpec(chars, salt, ITERATIONS, KEY_LENGTH_BITS)
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    return factory.generateSecret(spec).encoded
  }

  private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

  private fun String.fromHex(): ByteArray {
    require(length % 2 == 0) { "Invalid hex string" }
    return chunked(2).map { it.toInt(16).toByte() }.toByteArray()
  }

  fun generateSixDigitOtp(): String = (100000 + secureRandom.nextInt(900000)).toString()

  fun generateFourDigitPin(): String = (1000 + secureRandom.nextInt(9000)).toString()

  fun isValidEmail(email: String): Boolean {
    val trimmed = email.trim()
    return trimmed.contains("@") && trimmed.contains(".") && trimmed.length >= 5
  }
}
