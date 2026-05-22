package com.bdavidgm.extractorapk

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

object ApkExporter {

    data class ExportSummary(val successCount: Int, val failureCount: Int)

    suspend fun exportPackages(
        context: Context,
        treeUri: Uri,
        packageNames: Collection<String>,
    ): ExportSummary = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        persistAccess(context, treeUri)

        val root = DocumentFile.fromTreeUri(context, treeUri)
            ?: return@withContext ExportSummary(0, packageNames.size)

        var ok = 0
        var fail = 0
        val pm = context.packageManager

        for (pkg in packageNames) {
            try {
                val appInfo = pm.getApplicationInfo(pkg, PackageManager.GET_META_DATA)
                if (exportOneApplication(resolver, root, pm, appInfo)) {
                    ok++
                } else {
                    fail++
                }
            } catch (_: Exception) {
                fail++
            }
        }
        ExportSummary(ok, fail)
    }

    private fun persistAccess(context: Context, treeUri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        } catch (_: SecurityException) {
            // Algunos proveedores no permiten permiso persistente; la copia puede seguir funcionando.
        }
    }

    private fun exportOneApplication(
        resolver: ContentResolver,
        root: DocumentFile,
        pm: PackageManager,
        appInfo: ApplicationInfo,
    ): Boolean {
        val label = pm.getApplicationLabel(appInfo).toString()
        val base = File(appInfo.sourceDir)
        val baseName = fileNameFor(label, appInfo.packageName, "base")
        if (!copyIntoTree(resolver, root, baseName, base)) return false

        appInfo.splitSourceDirs?.forEachIndexed { index, splitPath ->
            val file = File(splitPath)
            val suffix = "${index}_${file.nameWithoutExtension}"
            val name = fileNameFor(label, appInfo.packageName, suffix)
            if (!copyIntoTree(resolver, root, name, file)) return false
        }
        return true
    }

    private fun fileNameFor(label: String, packageName: String, part: String): String {
        val safeLabel = sanitize(label)
        val safePkg = sanitize(packageName)
        val safePart = sanitize(part)
        return "${safeLabel}_${safePkg}_$safePart.apk".take(200)
    }

    private fun sanitize(name: String): String {
        return name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifBlank { "app" }
    }

    private fun copyIntoTree(
        resolver: ContentResolver,
        parent: DocumentFile,
        displayName: String,
        source: File,
    ): Boolean {
        if (!source.exists() || !source.canRead()) return false

        parent.findFile(displayName)?.delete()

        val dest = parent.createFile("application/vnd.android.package-archive", displayName)
            ?: parent.createFile("application/octet-stream", displayName)
            ?: return false

        return try {
            resolver.openOutputStream(dest.uri)?.use { out ->
                FileInputStream(source).use { input ->
                    input.copyTo(out)
                }
            } != null
        } catch (_: Exception) {
            false
        }
    }
}
