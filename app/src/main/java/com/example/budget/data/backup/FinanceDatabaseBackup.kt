package com.example.budget.data.backup

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import com.example.budget.BudgetApplication
import com.example.budget.R
import com.example.budget.data.db.FinanceDatabase
import androidx.sqlite.db.SimpleSQLiteQuery
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object FinanceDatabaseBackup {

    /**
     * Читает весь контент по URI. Вызывать с [ContentResolver] активности,
     * желательно сразу в колбэке [ActivityResult] (на главном потоке).
     */
    fun readAllBytesFromUri(resolver: ContentResolver, uri: Uri): ByteArray? {
        try {
            resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).use { return it.readBytes() }
            }
        } catch (_: Exception) {
        }
        try {
            resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                afd.createInputStream().use { return it.readBytes() }
            }
        } catch (_: Exception) {
        }
        return try {
            resolver.openInputStream(uri)?.use { it.readBytes() }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun exportToUri(context: Context, database: FinanceDatabase, uri: Uri) = withContext(Dispatchers.IO) {
        val sqlDb = database.openHelper.writableDatabase
        sqlDb.query(SimpleSQLiteQuery("PRAGMA wal_checkpoint(TRUNCATE)")).use { it.moveToFirst() }

        val dbFile = context.applicationContext.getDatabasePath(FinanceDatabase.FILE_NAME)
        if (!dbFile.exists()) error("База ещё не создана")
        val srcSize = dbFile.length()
        if (srcSize < 16L) {
            error(context.getString(R.string.backup_export_source_too_small, srcSize.toString()))
        }

        val cr = context.contentResolver
        if (!writeDbFileToExportUri(cr, uri, dbFile)) {
            error(context.getString(R.string.backup_export_open_target_failed))
        }

        val written = cr.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L
        if (written >= 0L && written < 16L) {
            error(context.getString(R.string.backup_export_verify_failed, written.toString()))
        }
    }

    /**
     * [ContentResolver.openOutputStream] для SAF часто даёт пустой файл; надёжнее писать через [ParcelFileDescriptor].
     */
    private fun writeDbFileToExportUri(cr: ContentResolver, uri: Uri, dbFile: File): Boolean {
        for (mode in listOf("wt", "w")) {
            val pfd = cr.openFileDescriptor(uri, mode) ?: continue
            pfd.use { parcel ->
                FileOutputStream(parcel.fileDescriptor).use { out ->
                    FileInputStream(dbFile).use { input -> input.copyTo(out) }
                    try {
                        out.fd.sync()
                    } catch (_: Exception) {
                    }
                }
            }
            return true
        }
        return try {
            val outW = cr.openOutputStream(uri, "w")
            if (outW != null) {
                outW.use { out ->
                    FileInputStream(dbFile).use { input -> input.copyTo(out) }
                    out.flush()
                }
                true
            } else {
                cr.openOutputStream(uri)?.use { out ->
                    FileInputStream(dbFile).use { input -> input.copyTo(out) }
                    out.flush()
                } != null
            }
        } catch (_: Exception) {
            false
        }
    }

    /** Запись уже прочитанных байт во временный файл и проверка заголовка SQLite. */
    suspend fun stageImportFromBytes(context: Context, bytes: ByteArray): File = withContext(Dispatchers.IO) {
        if (bytes.size < 16) {
            error(context.getString(R.string.backup_import_too_small, bytes.size.toString()))
        }
        val magic = String(bytes.copyOfRange(0, 16), Charsets.US_ASCII)
        if (!magic.startsWith("SQLite format 3")) {
            error(context.getString(R.string.backup_import_not_sqlite))
        }
        val tmp = File(context.cacheDir, "finance_import_pick_${System.currentTimeMillis()}.db")
        tmp.writeBytes(bytes)
        tmp
    }

    /** Сразу после выбора файла в проводнике: копия в кэш + проверка заголовка (пока доступ к URI ещё действует). */
    suspend fun stageImportFromUri(context: Context, uri: Uri): File = withContext(Dispatchers.IO) {
        val tmp = File(context.cacheDir, "finance_import_pick_${System.currentTimeMillis()}.db")
        copyUriToFile(context, uri, tmp)
        validateSqliteHeader(context, tmp)
        tmp
    }

    /** Подмена рабочей БД уже подготовленным файлом из кэша; [staged] в конце удаляется. */
    suspend fun commitStagedImport(context: Context, app: BudgetApplication, staged: File) = withContext(Dispatchers.IO) {
        try {
            validateSqliteHeader(context, staged)
            app.resetDataLayerForImport()
            val dbFile = context.getDatabasePath(FinanceDatabase.FILE_NAME)
            dbFile.parentFile?.mkdirs()
            File(dbFile.path + "-wal").delete()
            File(dbFile.path + "-shm").delete()
            dbFile.delete()
            FileInputStream(staged).use { input ->
                FileOutputStream(dbFile).use { output -> input.copyTo(output) }
            }
        } finally {
            staged.delete()
        }
    }

    suspend fun importReplaceFromUri(context: Context, app: BudgetApplication, uri: Uri) = withContext(Dispatchers.IO) {
        val tmp = File(context.cacheDir, "finance_import_tmp.db")
        try {
            copyUriToFile(context, uri, tmp)
            commitStagedImport(context, app, tmp)
        } catch (e: Exception) {
            if (tmp.exists()) tmp.delete()
            throw e
        }
    }

    /**
     * Некоторые провайдеры (облако, «Файлы») отдают пустой [ContentResolver.openInputStream];
     * чтение через file descriptor обычно надёжнее.
     */
    private fun copyUriToFile(context: Context, uri: Uri, dest: File) {
        dest.parentFile?.mkdirs()
        if (dest.exists()) dest.delete()
        val cr = context.contentResolver
        var ok = false

        runCatching {
            cr.openFileDescriptor(uri, "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output) }
                }
            }
            if (dest.exists() && dest.length() >= 16L) ok = true
        }

        if (!ok) {
            if (dest.exists()) dest.delete()
            runCatching {
                cr.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    afd.createInputStream().use { input ->
                        FileOutputStream(dest).use { output -> input.copyTo(output) }
                    }
                }
                if (dest.exists() && dest.length() >= 16L) ok = true
            }
        }

        if (!ok) {
            if (dest.exists()) dest.delete()
            cr.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            }
            if (dest.exists() && dest.length() >= 16L) ok = true
        }

        val nBytes = if (dest.exists()) dest.length() else 0L
        if (!ok || nBytes < 16L) {
            if (dest.exists()) dest.delete()
            error(context.getString(R.string.backup_import_copy_failed, nBytes.toString()))
        }
    }

    private fun validateSqliteHeader(context: Context, file: File) {
        if (!file.exists() || file.length() < 16L) {
            error(context.getString(R.string.backup_import_too_small, file.length().toString()))
        }
        DataInputStream(FileInputStream(file)).use { dis ->
            val hdr = ByteArray(16)
            dis.readFully(hdr)
            val s = String(hdr, Charsets.US_ASCII)
            if (!s.startsWith("SQLite format 3")) error(context.getString(R.string.backup_import_not_sqlite))
        }
    }
}
