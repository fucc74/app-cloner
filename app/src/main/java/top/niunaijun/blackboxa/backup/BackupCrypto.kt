package top.niunaijun.blackboxa.backup

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * AES-256-GCM a blocchi, con chiave ricavata dalla password (PBKDF2).
 * A blocchi perché GCM su un unico flusso terrebbe in memoria l'intero backup.
 *
 * Formato: "ACB1", sale (16 byte), poi per ogni blocco: ultimo (1 byte), lunghezza, dati cifrati.
 * Numero del blocco e indicatore "ultimo" sono autenticati: blocchi spostati o file troncati non passano.
 */
object BackupCrypto {

    private val MAGIC = "ACB1".toByteArray()
    private const val SALT_SIZE = 16
    private const val CHUNK = 1 shl 20
    private const val TAG_BITS = 128
    private const val ITERATIONS = 210_000

    private fun key(password: CharArray, salt: ByteArray): SecretKey {
        val spec = PBEKeySpec(password, salt, ITERATIONS, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }

    private fun cipher(mode: Int, key: SecretKey, index: Long, last: Boolean): Cipher {
        // Il sale è nuovo a ogni backup, quindi il contatore come nonce non si ripete mai con la stessa chiave.
        val nonce = ByteArray(12)
        for (i in 0 until 8) nonce[11 - i] = (index ushr (8 * i)).toByte()
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, key, GCMParameterSpec(TAG_BITS, nonce))
            updateAAD(byteArrayOf(if (last) 1 else 0))
        }
    }

    fun encrypt(target: OutputStream, password: CharArray): OutputStream {
        val salt = ByteArray(SALT_SIZE).also { SecureRandom().nextBytes(it) }
        val out = DataOutputStream(target)
        out.write(MAGIC)
        out.write(salt)
        val key = key(password, salt)

        return object : OutputStream() {
            private val buffer = ByteArray(CHUNK)
            private var size = 0
            private var index = 0L
            private var closed = false

            override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

            override fun write(b: ByteArray, off: Int, len: Int) {
                var offset = off
                var left = len
                while (left > 0) {
                    if (size == CHUNK) flushChunk(false)
                    val n = minOf(left, CHUNK - size)
                    System.arraycopy(b, offset, buffer, size, n)
                    size += n
                    offset += n
                    left -= n
                }
            }

            private fun flushChunk(last: Boolean) {
                val data = cipher(Cipher.ENCRYPT_MODE, key, index++, last).doFinal(buffer, 0, size)
                out.writeBoolean(last)
                out.writeInt(data.size)
                out.write(data)
                size = 0
            }

            override fun close() {
                if (closed) return
                closed = true
                flushChunk(true)
                out.close()
            }
        }
    }

    /** Lancia [IOException] o GeneralSecurityException se password o file non sono validi. */
    fun decrypt(source: InputStream, password: CharArray): InputStream {
        val input = DataInputStream(source)
        val magic = ByteArray(MAGIC.size).also { input.readFully(it) }
        if (!magic.contentEquals(MAGIC)) throw IOException("not an App Cloner backup")
        val salt = ByteArray(SALT_SIZE).also { input.readFully(it) }
        val key = key(password, salt)

        return object : InputStream() {
            private var chunk = ByteArray(0)
            private var position = 0
            private var index = 0L
            private var finished = false

            private fun fill(): Boolean {
                while (position == chunk.size) {
                    if (finished) return false
                    val last = input.readBoolean()
                    val length = input.readInt()
                    if (length < TAG_BITS / 8 || length > CHUNK + TAG_BITS / 8) throw IOException("damaged backup")
                    val data = ByteArray(length).also { input.readFully(it) }
                    chunk = cipher(Cipher.DECRYPT_MODE, key, index++, last).doFinal(data)
                    position = 0
                    finished = last
                }
                return true
            }

            override fun read(): Int = if (fill()) chunk[position++].toInt() and 0xff else -1

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (len == 0) return 0
                if (!fill()) return -1
                val n = minOf(len, chunk.size - position)
                System.arraycopy(chunk, position, b, off, n)
                position += n
                return n
            }

            override fun close() = input.close()
        }
    }
}
