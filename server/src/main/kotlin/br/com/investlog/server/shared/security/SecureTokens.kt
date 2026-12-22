package br.com.investlog.server.shared.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

object SecureTokens {

    private const val TOKEN_SIZE_IN_BYTES = 32

    private val secureRandom = SecureRandom()

    fun generate(): String {
        val randomBytes = ByteArray(TOKEN_SIZE_IN_BYTES)
        secureRandom.nextBytes(randomBytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes)
    }

    fun hashOf(token: String): String {
        val digestBytes = MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8))
        return digestBytes.joinToString("") { byte -> "%02x".format(byte) }
    }
}
