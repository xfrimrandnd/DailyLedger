package com.dailyledger.core

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** File layout: "DLB1", 16-byte salt, 12-byte IV, AES-256-GCM ciphertext with its authentication tag. */
object BackupCrypto {
    private val MAGIC = "DLB1".toByteArray()

    fun encrypt(data: ByteArray, password: String): ByteArray {
        val salt = random(16)
        val iv = random(12)
        return MAGIC + salt + iv + cipher(Cipher.ENCRYPT_MODE, key(password, salt), iv).doFinal(data)
    }

    /** Throws if the password is wrong or the file was changed. */
    fun decrypt(file: ByteArray, password: String): ByteArray {
        require(file.size > 48 && file.copyOfRange(0, 4).contentEquals(MAGIC)) { "Not a Daily Ledger backup" }
        val salt = file.copyOfRange(4, 20)
        val iv = file.copyOfRange(20, 32)
        return cipher(Cipher.DECRYPT_MODE, key(password, salt), iv).doFinal(file, 32, file.size - 32)
    }

    private fun random(size: Int) = ByteArray(size).also { SecureRandom().nextBytes(it) }

    private fun key(password: String, salt: ByteArray): SecretKey = SecretKeySpec(
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(password.toCharArray(), salt, 120_000, 256)).encoded,
        "AES",
    )

    private fun cipher(mode: Int, key: SecretKey, iv: ByteArray) =
        Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, key, GCMParameterSpec(128, iv)) }
}
