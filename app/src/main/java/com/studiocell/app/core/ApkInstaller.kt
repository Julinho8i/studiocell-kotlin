package com.studiocell.app.core

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.util.zip.ZipFile

/**
 * Instalação/compartilhamento do APK gerado pelo build.
 *
 * [installFromZip] extrai o primeiro `.apk` do ZIP de artefato, salva em
 * `Downloads/StudioCell/app-debug.apk` (via MediaStore em API >= 29; pasta
 * pública de Downloads nas APIs legadas) e abre o instalador do Android.
 * Nunca lança exceção: qualquer falha vira a mensagem devolvida (PT-BR).
 */
object ApkInstaller {

    private const val APK_NAME = "app-debug.apk"
    private const val APK_MIME = "application/vnd.android.package-archive"
    private const val AUTHORITY = "com.studiocell.app.fileprovider"

    /**
     * Extrai o APK de [zipFile], salva em Downloads/StudioCell e dispara o
     * instalador. Devolve uma mensagem humana (PT-BR) de sucesso ou de falha.
     */
    fun installFromZip(context: Context, zipFile: File): String {
        return try {
            val apkBytes = readFirstApk(zipFile)
                ?: return "Nenhum APK encontrado no arquivo baixado."
            val (uri, where) = saveApk(context, apkBytes)
                ?: return "Não consegui salvar o APK em Downloads/StudioCell."
            openInstaller(context, uri)
            "APK salvo em $where. Confirme a instalação na tela do Android."
        } catch (e: Exception) {
            "Falha ao instalar o APK: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    /** Share sheet do Android com [file] via FileProvider. */
    fun shareFile(context: Context, file: File, mime: String) {
        val uri = FileProvider.getUriForFile(context, AUTHORITY, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Compartilhar arquivo")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    /** Lê os bytes da primeira entrada `.apk` do ZIP (case-insensitive), ou null. */
    private fun readFirstApk(zipFile: File): ByteArray? {
        if (!zipFile.exists()) return null
        ZipFile(zipFile).use { zip ->
            val entry = zip.entries().asSequence()
                .firstOrNull { !it.isDirectory && it.name.endsWith(".apk", ignoreCase = true) }
                ?: return null
            return zip.getInputStream(entry).use { it.readBytes() }
        }
    }

    /**
     * Salva os bytes como `Downloads/StudioCell/app-debug.apk`.
     * Devolve `uri to descrição do local`, ou null em falha de escrita.
     */
    private fun saveApk(context: Context, bytes: ByteArray): Pair<Uri, String>? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveViaMediaStore(context, bytes)
        } else {
            saveLegacy(context, bytes)
        }
    }

    private fun saveViaMediaStore(context: Context, bytes: ByteArray): Pair<Uri, String>? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, APK_NAME)
            put(MediaStore.Downloads.MIME_TYPE, APK_MIME)
            put(
                MediaStore.Downloads.RELATIVE_PATH,
                Environment.DIRECTORY_DOWNLOADS + "/StudioCell"
            )
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: return null
        val written = try {
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
            true
        } catch (e: Exception) {
            false
        }
        if (!written) {
            try { resolver.delete(uri, null, null) } catch (e: Exception) { /* nada a fazer */ }
            return null
        }
        val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
        resolver.update(uri, done, null, null)
        return uri to "Downloads/StudioCell/$APK_NAME"
    }

    @Suppress("DEPRECATION")
    private fun saveLegacy(context: Context, bytes: ByteArray): Pair<Uri, String>? {
        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "StudioCell"
        )
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, APK_NAME)
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(context, AUTHORITY, file)
        return uri to "Downloads/StudioCell/$APK_NAME"
    }

    private fun openInstaller(context: Context, uri: Uri) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
