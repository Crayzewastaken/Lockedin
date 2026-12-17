package com.lockedin.morning.learn

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Reads the text of a book page from a picture, on the phone (ML Kit, its model is in the app). The picture is not kept. */
object Photo {
    private const val MAX_SIDE = 4000

    private fun dir(ctx: Context) = File(ctx.cacheDir, "photos").apply { mkdirs() }
    /** An empty file for the camera app. Old pictures go first. */
    fun target(ctx: Context): Uri {
        clear(ctx)
        val f = File(dir(ctx), "page-${System.currentTimeMillis()}.jpg")
        return androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
    }
    fun clear(ctx: Context) { dir(ctx).listFiles()?.forEach { it.delete() } }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
        addOnSuccessListener { c.resume(it) }
        addOnFailureListener { c.resumeWithException(it) }
        addOnCanceledListener { c.cancel() }
    }

    suspend fun text(ctx: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        val (bmp, turn) = load(ctx, uri)
        val reader = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val out = try { reader.process(InputImage.fromBitmap(bmp, turn)).await() } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (_: Exception) { throw Exception("The phone could not read this picture.") }
            val t = join(out.textBlocks.map { b -> b.lines.map { it.text } })
            if (t.count { it.isLetter() } < 20) throw Exception("I found no text in this picture. Hold the phone straight above the page, with good light.")
            t
        } finally { reader.close(); bmp.recycle() }
    }

    /** One paragraph for each block. Words that are cut at the end of a line become whole again. */
    fun join(blocks: List<List<String>>): String = blocks.map { lines ->
        lines.joinToString("\n") { it.trim() }.replace(Regex("(\\p{L})[-‐]\\n(\\p{Ll})"), "$1$2").replace("\n", " ").trim()
    }.filter { b -> b.isNotEmpty() && !b.all { it.isDigit() || it.isWhitespace() } }.joinToString("\n")

    private fun load(ctx: Context, uri: Uri): Pair<Bitmap, Int> {
        try {
            val r = ctx.contentResolver
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            r.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, size) }
            val o = BitmapFactory.Options().apply { inSampleSize = 1; while (maxOf(size.outWidth, size.outHeight) / inSampleSize > MAX_SIDE) inSampleSize *= 2 }
            val bmp = r.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) } ?: throw Exception("The picture did not open.")
            val turn = try {
                when (r.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90; ExifInterface.ORIENTATION_ROTATE_180 -> 180; ExifInterface.ORIENTATION_ROTATE_270 -> 270; else -> 0
                }
            } catch (_: Exception) { 0 }
            return bmp to turn
        } catch (_: OutOfMemoryError) { throw Exception("This picture is too big for the phone.") }
        catch (_: java.io.IOException) { throw Exception("The picture did not open.") }
        catch (_: SecurityException) { throw Exception("The picture did not open.") }
    }
}
