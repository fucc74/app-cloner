package top.niunaijun.blackboxa.backup

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Lettura e scrittura delle cartelle dentro lo zip del backup. */
object BackupFiles {

    /** Si ricreano da sole o puntano fuori dalla cartella dell'app. */
    private val SKIPPED = setOf("cache", "code_cache", "lib")

    fun add(zip: ZipOutputStream, directory: File, prefix: String, top: Boolean = true) {
        directory.listFiles()?.forEach { file ->
            if ((top && file.name in SKIPPED) || Files.isSymbolicLink(file.toPath())) return@forEach
            val name = "$prefix/${file.name}"
            if (file.isDirectory) {
                zip.putNextEntry(ZipEntry("$name/"))
                zip.closeEntry()
                add(zip, file, name, false)
            } else if (file.isFile) {
                addFile(zip, file, name)
            }
        }
    }

    fun addFile(zip: ZipOutputStream, file: File, name: String) {
        zip.putNextEntry(ZipEntry(name))
        file.inputStream().use { it.copyTo(zip) }
        zip.closeEntry()
    }

    /** Destinazione di [relative] dentro [root]; rifiuta i percorsi che ne escono. */
    fun resolve(root: File, relative: String): File {
        val target = File(root, relative)
        if (!target.canonicalPath.startsWith(root.canonicalPath + File.separator)) {
            throw IOException("unsafe path in backup: $relative")
        }
        return target
    }

    fun extract(input: InputStream, target: File, directory: Boolean) {
        if (directory) {
            target.mkdirs()
        } else {
            target.parentFile?.mkdirs()
            target.outputStream().use { input.copyTo(it) }
        }
    }
}
