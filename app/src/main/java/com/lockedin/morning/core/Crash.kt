package com.lockedin.morning.core

import android.content.Context
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File

/**
 * When the app crashes, the error is saved on the phone. The next time the app opens, you see it and choose
 * whether to send it. Nothing is sent without your tap. A report has no name and no id.
 */
object Crash {
    private const val MAX = 6000

    private fun file(ctx: Context) = File(ctx.noBackupFilesDir, "crash.txt")

    fun install(ctx: Context) {
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try { file(ctx).writeText(text(e)) } catch (_: Throwable) {}
            old?.uncaughtException(t, e)
        }
    }

    /** The error types and code places. Messages can hold your own text, so only the first 120 characters stay. */
    fun text(e: Throwable): String = buildString {
        var c: Throwable? = e
        var depth = 0
        while (c != null && depth < 4) {
            if (depth > 0) append("Caused by: ")
            append(c.javaClass.name)
            c.message?.let { append(": ").append(it.replace('\n', ' ').take(120)) }
            append('\n')
            c.stackTrace.take(30).forEach { append("  at ").append(it).append('\n') }
            c = c.cause.takeIf { it !== c }
            depth++
        }
    }.take(MAX)

    fun pending(ctx: Context): String? = try { file(ctx).takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() } } catch (_: Exception) { null }

    fun clear(ctx: Context) { file(ctx).delete() }

    suspend fun send(ctx: Context, trace: String) = withContext(Dispatchers.IO) {
        Social.call("li_crash", buildJsonObject {
            put("p_build", Updater.currentBuild(ctx)); put("p_android", Build.VERSION.SDK_INT)
            put("p_device", "${Build.MANUFACTURER} ${Build.MODEL}"); put("p_trace", trace)
        })
        clear(ctx)
    }
}
