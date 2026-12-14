package com.lockedin.morning.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.lockedin.morning.App
import com.lockedin.morning.ui.main.MainActivity
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Backup and restore everything in one .zip: the database (videos, cards, stats, history),
 * your settings (including AI keys) and the saved lesson material.
 */
object Backup {
    private const val DB = "lockedin.db"
    private const val MARK = "lockedin-backup.txt"

    fun fileName(): String = "LockedIn-backup-${Time.today()}.zip"

    /** Writes the backup to [uri]. Returns the size in KB. */
    fun export(ctx: Context, uri: Uri): Int =
        ctx.contentResolver.openOutputStream(uri)?.use { export(ctx, it) } ?: throw Exception("Couldn't open the file")

    fun export(ctx: Context, out: java.io.OutputStream): Int {
        // Move everything from the write-ahead log into the main database file first.
        App.db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
        App.settings.sp.edit().commit(); App.lock.sp.edit().commit()
        var bytes = 0L
        run {
            ZipOutputStream(out.buffered()).use { zip ->
                fun add(name: String, f: File) {
                    if (!f.isFile) return
                    zip.putNextEntry(ZipEntry(name)); f.inputStream().use { it.copyTo(zip) }; zip.closeEntry()
                    bytes += f.length()
                }
                zip.putNextEntry(ZipEntry(MARK)); zip.write("Locked In backup ${Time.today()} v1\n".toByteArray()); zip.closeEntry()
                add("db/$DB", ctx.getDatabasePath(DB))
                File(ctx.dataDir, "shared_prefs").listFiles()?.forEach { add("prefs/${it.name}", it) }
                ctx.filesDir.walkTopDown().filter { it.isFile }.forEach { add("files/" + it.relativeTo(ctx.filesDir).path, it) }
            }
        }
        return (bytes / 1024).toInt()
    }

    /** Replaces all data with the backup at [uri], then restarts the app. */
    fun restore(ctx: Context, uri: Uri) =
        ctx.contentResolver.openInputStream(uri)?.use { restore(ctx, it) } ?: throw Exception("Couldn't open the file")

    fun restore(ctx: Context, input: java.io.InputStream) {
        val tmp = File(ctx.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        var marked = false
        run {
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    if (e.isDirectory) continue
                    if (e.name == MARK) { marked = true; continue }
                    val out = File(tmp, e.name)
                    // Never write outside the folder (a bad zip could try "../").
                    if (!out.canonicalPath.startsWith(tmp.canonicalPath + File.separator)) continue
                    out.parentFile?.mkdirs()
                    out.outputStream().use { zip.copyTo(it) }
                }
            }
        }
        val db = File(tmp, "db/$DB")
        if (!marked || !db.isFile) { tmp.deleteRecursively(); throw Exception("This is not a Locked In backup") }

        App.db.close()
        val dbPath = ctx.getDatabasePath(DB)
        listOf("", "-wal", "-shm", "-journal").forEach { File(dbPath.path + it).delete() }
        db.copyTo(dbPath, overwrite = true)
        File(tmp, "prefs").listFiles()?.forEach { it.copyTo(File(ctx.dataDir, "shared_prefs/${it.name}"), overwrite = true) }
        File(tmp, "files").takeIf { it.isDirectory }?.let { src ->
            src.walkTopDown().filter { it.isFile }.forEach { it.copyTo(File(ctx.filesDir, it.relativeTo(src).path), overwrite = true) }
        }
        tmp.deleteRecursively()
        restart(ctx)
    }

    /** Restarts the app from a helper in its own process, so nothing old stays in memory. */
    private fun restart(ctx: Context) {
        ctx.startActivity(Intent(ctx, RestartActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("pid", android.os.Process.myPid()))
    }
}

/** Runs in the ":restart" process: ends the main process, then opens the app again. */
class RestartActivity : android.app.Activity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        val pid = intent.getIntExtra("pid", -1)
        if (pid > 0) android.os.Process.killProcess(pid)
        android.os.Handler(mainLooper).postDelayed({
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            finish()
            android.os.Process.killProcess(android.os.Process.myPid())
        }, 400)
    }
}
