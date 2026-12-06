package com.plus.mualiy.larp.one.core.crypto

import org.bouncycastle.crypto.agreement.X25519Agreement
import org.bouncycastle.crypto.generators.X25519KeyPairGenerator
import org.bouncycastle.crypto.macs.HMac
import org.bouncycastle.crypto.digests.Blake2sDigest
import org.bouncycastle.crypto.modes.ChaCha20Poly1305
import org.bouncycastle.crypto.params.AEADParameters
import org.bouncycastle.crypto.params.KeyParameter
import org.bouncycastle.crypto.params.X25519KeyGenerationParameters
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters
import org.bouncycastle.crypto.params.X25519PublicKeyParameters
import java.security.SecureRandom

/**
 * WireGuard-compatible primitives (Noise_IKpsk2_25519_ChaChaPoly_BLAKE2s).
 *
 * Cross-checked against the Python reference (decastone) via golden vectors:
 * tests/fixtures/wg_vectors.json == android/app/src/test/resources/wg_vectors.json
 */
object Crypto {
    const val KEY_LEN = 32
    const val TAG_LEN = 16

    val ZERO_NONCE_12 = ByteArray(12)

    // -- raw X25519 ---------------------------------------------------------

    data class KeyPair(val privateKey: ByteArray, val publicKey: ByteArray) {
        override fun equals(other: Any?): Boolean = other is KeyPair &&
            privateKey.contentEquals(other.privateKey) && publicKey.contentEquals(other.publicKey)
        override fun hashCode(): Int = privateKey.contentHashCode() * 31 + publicKey.contentHashCode()
    }

    fun generateKeyPair(random: SecureRandom = SecureRandom()): KeyPair {
        val gen = X25519KeyPairGenerator()
        gen.init(X25519KeyGenerationParameters(random))
        val pair = gen.generateKeyPair()
        val priv = pair.private as X25519PrivateKeyParameters
        val pub = pair.public as X25519PublicKeyParameters
        return KeyPair(priv.encoded, pub.encoded)
    }

    fun keyPairFromPrivate(privateKey: ByteArray): KeyPair {
        require(privateKey.size == KEY_LEN) { "X25519 private key must be 32 bytes" }
        val priv = X25519PrivateKeyParameters(privateKey, 0)
        return KeyPair(privateKey.copyOf(), priv.generatePublicKey().encoded)
    }

    /** Raw X25519 DH shared secret. */
    fun dh(privateKey: ByteArray, peerPublicKey: ByteArray): ByteArray {
        require(privateKey.size == KEY_LEN && peerPublicKey.size == KEY_LEN)
        val agree = X25519Agreement()
        agree.init(X25519PrivateKeyParameters(privateKey, 0))
        val out = ByteArray(agree.agreementSize)
        agree.calculateAgreement(X25519PublicKeyParameters(peerPublicKey, 0), out, 0)
        return out
    }

    // -- hashing / KDF ------------------------------------------------------

    fun blake2s(data: ByteArray): ByteArray {
        val d = Blake2sDigest(256)
        d.update(data, 0, data.size)
        val out = ByteArray(32)
        d.doFinal(out, 0)
        return out
    }

    fun hmacBlake2s(key: ByteArray, data: ByteArray): ByteArray {
        val mac = HMac(Blake2sDigest(256))
        mac.init(KeyParameter(key))
        mac.update(data, 0, data.size)
        val out = ByteArray(mac.macSize)
        mac.doFinal(out, 0)
        return out
    }

    /** WireGuard HKDF (whitepaper §5.2): outputs of HMAC chain, BLAKE2s-keyed. */
    fun hkdf(chainKey: ByteArray, input: ByteArray, count: Int): List<ByteArray> {
        val tau = hmacBlake2s(chainKey, input)
        val out = ArrayList<ByteArray>(count)
        var prev = byteArrayOf(0x01)
        out.add(hmacBlake2s(tau, prev))
        for (i in 2..count) {
            prev = out.last() + byteArrayOf(i.toByte())
            out.add(hmacBlake2s(tau, prev))
        }
        return out
    }

    fun kdf1(chainKey: ByteArray, input: ByteArray): ByteArray = hkdf(chainKey, input, 1)[0]

    fun kdf2(chainKey: ByteArray, input: ByteArray): Pair<ByteArray, ByteArray> {
        val o = hkdf(chainKey, input, 2)
        return o[0] to o[1]
    }

    fun kdf3(chainKey: ByteArray, input: ByteArray): Triple<ByteArray, ByteArray, ByteArray> {
        val o = hkdf(chainKey, input, 3)
        return Triple(o[0], o[1], o[2])
    }

    // -- AEAD ---------------------------------------------------------------

    /**
     * ChaCha20-Poly1305 as WireGuard uses it. Handshake messages use the zero
     * nonce. Transport messages use counter nonces; WireGuard's original
     * 64-bit-nonce variant equals the IETF construction for counters < 2^32
     * when the 96-bit nonce is `00000000 || LE64(counter)` — which is exactly
     * how this engine marshals nonces.
     */
    fun aeadSeal(key: ByteArray, nonce12: ByteArray, plaintext: ByteArray, ad: ByteArray): ByteArray {
        val aead = ChaCha20Poly1305()
        aead.init(true, AEADParameters(KeyParameter(key), 128, nonce12, ad))
        val out = ByteArray(plaintext.size + TAG_LEN)
        val len = aead.processBytes(plaintext, 0, plaintext.size, out, 0)
        aead.doFinal(out, len)
        return out
    }

    fun aeadOpen(key: ByteArray, nonce12: ByteArray, ciphertext: ByteArray, ad: ByteArray): ByteArray {
        require(ciphertext.size >= TAG_LEN) { "ciphertext too short" }
        val aead = ChaCha20Poly1305()
        aead.init(false, AEADParameters(KeyParameter(key), 128, nonce12, ad))
        val out = ByteArray(ciphertext.size - TAG_LEN)
        var len = aead.processBytes(ciphertext, 0, ciphertext.size, out, 0)
        len += aead.doFinal(out, len)
        return out.copyOf(len)
    }

    /** Transport nonce: 4 zero bytes ‖ little-endian 64-bit counter. */
    fun transportNonce(counter: Long): ByteArray {
        val n = ByteArray(12)
        for (i in 0 until 8) n[4 + i] = ((counter ushr (8 * i)) and 0xFF).toByte()
        return n
    }

    // -- TAI64N -------------------------------------------------------------

    /** TAI64N timestamp (12 bytes): TAI64 seconds ‖ big-endian nanos. */
    fun tai64n(epochMillis: Long = System.currentTimeMillis(), nanos: Int = 0): ByteArray {
        val secs = epochMillis / 1000
        val ns = if (nanos != 0) nanos else ((epochMillis % 1000).toInt() * 1_000_000)
        val tai = secs + (1L shl 62)
        val out = ByteArray(12)
        for (i in 0 until 8) out[7 - i] = ((tai ushr (8 * i)) and 0xFF).toByte()
        for (i in 0 until 4) out[11 - i] = ((ns ushr (8 * i)) and 0xFF).toByte()
        return out
    }
}
