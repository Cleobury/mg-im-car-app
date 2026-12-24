package dev.mgwidget

import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Crypto helpers for the SAIC (MG iSmart) gateway.
 * Ported from saic-python-client-ng (MIT, see licenses/).
 */
object SaicCrypto {

    fun md5Hex(s: String): String = digestHex("MD5", s)
    fun sha1Hex(s: String): String = digestHex("SHA-1", s)
    fun sha256Hex(s: String): String = digestHex("SHA-256", s)

    private fun digestHex(alg: String, s: String): String =
        hex(MessageDigest.getInstance(alg).digest(s.toByteArray(Charsets.UTF_8)))

    fun hex(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) sb.append(String.format("%02x", b.toInt() and 0xff))
        return sb.toString()
    }

    fun unhex(s: String): ByteArray {
        require(s.length % 2 == 0) { "Odd-length hex string" }
        return ByteArray(s.length / 2) { i -> s.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
    }

    /** AES-128-CBC, PKCS#5/7 padding. Key and IV are hex strings (unhexed to 16 bytes). Output is lowercase hex. */
    fun aesEncryptHex(plain: String, keyHex: String, ivHex: String): String {
        val c = Cipher.getInstance("AES/CBC/PKCS5Padding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(unhex(keyHex), "AES"), IvParameterSpec(unhex(ivHex)))
        return hex(c.doFinal(plain.toByteArray(Charsets.UTF_8)))
    }

    fun aesDecryptHex(cipherHex: String, keyHex: String, ivHex: String): String {
        val c = Cipher.getInstance("AES/CBC/PKCS5Padding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(unhex(keyHex), "AES"), IvParameterSpec(unhex(ivHex)))
        return String(c.doFinal(unhex(cipherHex)), Charsets.UTF_8)
    }

    /** HMAC-SHA256 where the key is the ASCII bytes of [key] (NOT unhexed). */
    fun hmacSha256Hex(key: String, msg: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return hex(mac.doFinal(msg.toByteArray(Charsets.UTF_8)))
    }

    fun normalizeContentType(ct: String?): String = when {
        ct == null -> "application/json"
        ct.contains("multipart") -> "multipart/form-data"
        ct.contains("x-www-form-urlencoded") -> "application/x-www-form-urlencoded"
        else -> "application/json"
    }
}
