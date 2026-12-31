package top.niunaijun.blackboxa.util

import top.niunaijun.blackbox.core.env.BEnvironment
import java.io.File
import java.nio.file.Files

/** Spazio occupato dai dati di un clone. L'app (APK) è condivisa tra i cloni e non è contata. */
object CloneSize {

    fun of(userId: Int, pkg: String): Long = listOf(
        BEnvironment.getDataDir(pkg, userId),
        BEnvironment.getDeDataDir(pkg, userId),
        BEnvironment.getExternalDataDir(pkg, userId)
    ).sumOf { size(it) }

    private fun size(file: File): Long = when {
        // I collegamenti puntano fuori dalla cartella del clone.
        android.os.Build.VERSION.SDK_INT >= 26 && Files.isSymbolicLink(file.toPath()) -> 0
        file.isDirectory -> file.listFiles()?.sumOf { size(it) } ?: 0
        else -> file.length()
    }
}
