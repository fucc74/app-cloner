package top.niunaijun.blackboxa.backup

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.core.GmsCore
import top.niunaijun.blackbox.core.env.BEnvironment
import top.niunaijun.blackboxa.app.AppManager
import top.niunaijun.blackboxa.util.CloneNames
import top.niunaijun.blackboxa.util.CloneStore
import top.niunaijun.blackboxa.util.Mask
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Contenuto di un backup, per mostrarlo prima del ripristino. */
data class BackupInfo(val spaces: List<Pair<String, List<String>>>)

data class RestoreResult(val restored: Int, val failed: List<String>)

/** Backup e ripristino dei cloni. Chiamare fuori dal thread principale. */
object BackupManager {

    private const val MANIFEST = "manifest.json"
    private const val VERSION = 1
    private val PACKAGE_NAME = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")

    private val prefs get() = AppManager.mRemarkSharedPreferences

    /** Spazi che contengono almeno un clone, con le relative app (servizi Google esclusi). */
    fun spaces(): Map<Int, List<String>> {
        val core = BlackBoxCore.get()
        return core.users.associate { user ->
            user.id to core.getInstalledApplications(0, user.id).orEmpty()
                .map { it.packageName }
                .filterNot { GmsCore.isGoogleAppOrService(it) }
        }.filterValues { it.isNotEmpty() }.toSortedMap()
    }

    private fun installedOnPhone(pkg: String) =
        runCatching { BlackBoxCore.getPackageManager().getPackageInfo(pkg, 0) }.isSuccess

    /** Le tre cartelle dati di un clone. */
    private fun dataDirs(userId: Int, pkg: String) = linkedMapOf(
        "ce" to BEnvironment.getDataDir(pkg, userId),
        "de" to BEnvironment.getDeDataDir(pkg, userId),
        "ext" to BEnvironment.getExternalDataDir(pkg, userId)
    )

    fun backup(target: OutputStream, password: CharArray, userIds: List<Int>) {
        val core = BlackBoxCore.get()
        val selected = spaces().filterKeys { it in userIds }
        val spaces = JSONArray()
        selected.forEach { (userId, packages) ->
            val clones = JSONArray()
            packages.forEach { pkg ->
                clones.put(
                    JSONObject()
                        .put("pkg", pkg)
                        .put("name", CloneNames.get(userId, pkg) ?: "")
                        .put("color", CloneStore.color(userId, pkg))
                        .put("mask", CloneStore.mask(userId, pkg).name)
                        .put("hidden", CloneStore.isHidden(userId, pkg))
                        .put("note", CloneStore.note(userId, pkg))
                        .put("disposable", CloneStore.isDisposable(userId, pkg))
                        .put("locked", CloneStore.isLocked(userId, pkg))
                )
            }
            spaces.put(
                JSONObject()
                    .put("id", userId)
                    .put("name", prefs.getString("Remark$userId", "") ?: "")
                    .put("gms", core.isInstallGms(userId))
                    .put("clones", clones)
            )
        }

        ZipOutputStream(BackupCrypto.encrypt(target, password)).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write(JSONObject().put("version", VERSION).put("spaces", spaces).toString().toByteArray())
            zip.closeEntry()

            // L'APK serve solo per le app che non si possono riprendere dal telefono.
            selected.values.flatten().distinct().filterNot { installedOnPhone(it) }.forEach { pkg ->
                val apk = BEnvironment.getBaseApkDir(pkg)
                if (apk.isFile) BackupFiles.addFile(zip, apk, "apk/$pkg.apk")
            }

            selected.forEach { (userId, packages) ->
                packages.forEach { pkg ->
                    val icon = CloneStore.iconFile(userId, pkg)
                    if (icon.isFile) BackupFiles.addFile(zip, icon, "icon/$userId/$pkg")
                }
            }

            selected.forEach { (userId, packages) ->
                packages.forEach { pkg ->
                    // Un clone usa e getta riparte comunque vuoto.
                    if (!CloneStore.isDisposable(userId, pkg)) {
                        core.stopPackage(pkg, userId)
                        dataDirs(userId, pkg).forEach { (kind, dir) ->
                            BackupFiles.add(zip, dir, "data/$userId/$pkg/$kind")
                        }
                    }
                }
            }
        }
    }

    private fun readManifest(zip: ZipInputStream): JSONObject {
        val entry = zip.nextEntry
        require(entry?.name == MANIFEST) { "missing manifest" }
        val manifest = JSONObject(zip.readBytes().decodeToString())
        require(manifest.getInt("version") == VERSION) { "unsupported version" }
        return manifest
    }

    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }

    /** Legge il backup fino in fondo: password errata o file rovinato falliscono qui, prima di toccare nulla. */
    fun inspect(source: InputStream, password: CharArray): BackupInfo {
        BackupCrypto.decrypt(source, password).use { plain ->
            val zip = ZipInputStream(plain)
            val manifest = readManifest(zip)
            while (zip.nextEntry != null) zip.readBytes(ByteArray(64 * 1024))
            plain.readBytes(ByteArray(64 * 1024))
            return BackupInfo(manifest.getJSONArray("spaces").objects().map { space ->
                val id = space.getInt("id")
                val name = space.getString("name").ifEmpty { "#${id + 1}" }
                name to space.getJSONArray("clones").objects().map { it.getString("name").ifEmpty { it.getString("pkg") } }
            })
        }
    }

    private fun InputStream.readBytes(buffer: ByteArray) {
        while (read(buffer) != -1) Unit
    }

    /**
     * @param newSpaces se vero non sovrascrive nulla e usa spazi nuovi.
     * Gli spazi restano numerati senza buchi, come si aspetta la schermata principale.
     */
    fun restore(context: Context, source: InputStream, password: CharArray, newSpaces: Boolean): RestoreResult {
        val core = BlackBoxCore.get()
        val apkDir = File(context.cacheDir, "restore").apply {
            deleteRecursively()
            mkdirs()
        }
        try {
            BackupCrypto.decrypt(source, password).use { plain ->
                val zip = ZipInputStream(plain)
                val spaces = readManifest(zip).getJSONArray("spaces").objects()
                val existing = core.users.map { it.id }.toMutableSet()
                val targets = mutableMapOf<Int, Int>()
                spaces.forEach { space ->
                    val old = space.getInt("id")
                    var free = 0
                    while (free in existing) free++
                    val id = if (!newSpaces && old in existing) old else free
                    if (id !in existing) core.createUser(id)
                    existing.add(id)
                    targets[old] = id
                }

                val ready = mutableSetOf<String>()
                val failed = mutableListOf<String>()
                var installed = false

                fun install() {
                    if (installed) return
                    installed = true
                    spaces.forEach { space ->
                        val old = space.getInt("id")
                        val userId = targets.getValue(old)
                        val name = space.getString("name")
                        if (name.isNotEmpty()) prefs.edit().putString("Remark$userId", name).apply()
                        if (space.getBoolean("gms") && core.isSupportGms && !core.isInstallGms(userId)) {
                            core.installGms(userId)
                        }
                        space.getJSONArray("clones").objects().forEach { clone ->
                            val pkg = clone.getString("pkg")
                            require(PACKAGE_NAME.matches(pkg)) { "invalid package name" }
                            val apk = File(apkDir, "$pkg.apk")
                            val success = when {
                                core.isInstalled(pkg, userId) -> true
                                installedOnPhone(pkg) -> core.installPackageAsUser(pkg, userId).success
                                apk.isFile -> core.installPackageAsUser(apk, userId).success
                                else -> false
                            }
                            if (!success) {
                                failed.add(pkg)
                                return@forEach
                            }
                            core.stopPackage(pkg, userId)
                            restoreSettings(userId, pkg, clone)
                            // I dati attuali si cancellano solo se il backup ne ha di sostitutivi.
                            if (!clone.getBoolean("disposable")) {
                                // Svuota e ricrea le cartelle vuote del clone.
                                core.clearPackage(pkg, userId)
                            }
                            ready.add("$old/$pkg")
                        }
                    }
                }

                while (true) {
                    val entry = zip.nextEntry ?: break
                    val parts = entry.name.split('/', limit = 5)
                    if (parts[0] == "apk" && parts.size == 2) {
                        BackupFiles.extract(zip, BackupFiles.resolve(apkDir, parts[1]), false)
                    } else if (parts[0] == "icon" && parts.size == 3) {
                        install()
                        val (_, old, pkg) = parts
                        if ("$old/$pkg" in ready) {
                            BackupFiles.extract(zip, CloneStore.iconFile(targets.getValue(old.toInt()), pkg), false)
                        }
                    } else if (parts[0] == "data" && parts.size == 5 && parts[4].isNotEmpty()) {
                        install()
                        val (_, old, pkg, kind, path) = parts
                        if ("$old/$pkg" !in ready) continue
                        val root = dataDirs(targets.getValue(old.toInt()), pkg)[kind] ?: continue
                        root.mkdirs()
                        BackupFiles.extract(zip, BackupFiles.resolve(root, path), entry.isDirectory)
                    }
                }
                install()
                return RestoreResult(ready.size, failed)
            }
        } finally {
            apkDir.deleteRecursively()
        }
    }

    private fun restoreSettings(userId: Int, pkg: String, clone: JSONObject) {
        val mask = Mask.values().firstOrNull { it.name == clone.getString("mask") } ?: Mask.NONE
        // Un ripristino non toglie un blocco già impostato.
        val locked = clone.optBoolean("locked") || CloneStore.isLocked(userId, pkg)
        CloneStore.remove(userId, pkg)
        CloneStore.setLocked(userId, pkg, locked)
        CloneStore.setNote(userId, pkg, clone.optString("note"))
        CloneStore.pending = top.niunaijun.blackboxa.util.CloneOptions(
            clone.getBoolean("disposable"), clone.getBoolean("hidden"), mask
        )
        CloneStore.applyPending(userId, pkg)
        CloneStore.setColor(userId, pkg, clone.getInt("color"))
        val name = clone.getString("name")
        if (name.isNotEmpty()) CloneNames.set(userId, pkg, name)
    }
}
