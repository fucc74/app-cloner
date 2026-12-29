package top.niunaijun.blackboxa.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import kotlin.random.Random

class BackupTest {

    private val password = "correct horse".toCharArray()

    private fun encrypt(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        BackupCrypto.encrypt(out, password).use { it.write(data) }
        return out.toByteArray()
    }

    private fun decrypt(data: ByteArray, with: CharArray = password) =
        BackupCrypto.decrypt(ByteArrayInputStream(data), with).readBytes()

    @Test
    fun roundTripAcrossChunkBoundaries() {
        for (size in listOf(0, 1, (1 shl 20) - 1, 1 shl 20, (1 shl 20) + 1, 3_500_000)) {
            val data = Random(size).nextBytes(size)
            assertArrayEquals(data, decrypt(encrypt(data)))
        }
    }

    @Test
    fun wrongPasswordFails() {
        assertThrows(GeneralSecurityException::class.java) { decrypt(encrypt(ByteArray(10)), "wrong".toCharArray()) }
    }

    @Test
    fun tamperedOrTruncatedFileFails() {
        val good = encrypt(Random(1).nextBytes(2_500_000))
        val tampered = good.copyOf().also { it[100] = (it[100] + 1).toByte() }
        assertThrows(GeneralSecurityException::class.java) { decrypt(tampered) }
        // Taglio esattamente dopo il primo blocco: ogni blocco è valido, ma manca quello finale.
        val firstChunkEnd = 4 + 16 + 1 + 4 + (1 shl 20) + 16
        assertThrows(IOException::class.java) { decrypt(good.copyOf(firstChunkEnd)) }
    }

    @Test
    fun pathsCannotEscapeTheRoot() {
        val root = File("/tmp/root")
        assertThrows(IOException::class.java) { BackupFiles.resolve(root, "../outside") }
        assertThrows(IOException::class.java) { BackupFiles.resolve(root, "a/../../outside") }
        BackupFiles.resolve(root, "files/session")
    }

    @Test
    fun directoriesSurviveZipRoundTrip() {
        val source = createTempDir()
        File(source, "shared_prefs").mkdirs()
        File(source, "shared_prefs/login.xml").writeText("token")
        File(source, "cache").mkdirs()
        File(source, "cache/junk").writeText("junk")

        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { BackupFiles.add(it, source, "ce") }

        val target = createTempDir()
        ZipInputStream(ByteArrayInputStream(bytes.toByteArray())).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                BackupFiles.extract(zip, BackupFiles.resolve(target, entry.name.removePrefix("ce/")), entry.isDirectory)
            }
        }
        assertEquals("token", File(target, "shared_prefs/login.xml").readText())
        assertEquals(false, File(target, "cache").exists())
        source.deleteRecursively()
        target.deleteRecursively()
    }
}
