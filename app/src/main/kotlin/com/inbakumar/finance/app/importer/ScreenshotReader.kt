package com.inbakumar.finance.app.importer

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.inbakumar.finance.core.importer.Found
import com.inbakumar.finance.core.importer.ScreenshotText
import kotlinx.coroutines.suspendCancellableCoroutine
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * 1.3.0 (I3): reads the text of a payment screenshot on the phone, with the text model that ships
 * inside the app (no internet, no download), and turns it into payments with [ScreenshotText].
 */
object ScreenshotReader {
    data class Read(val found: List<Found>, val takenAt: LocalDateTime, val seen: ScreenshotText.Seen)

    suspend fun read(context: Context, uri: Uri, zone: ZoneId): Read {
        val takenAt = takenAt(context, uri, zone)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val image = InputImage.fromFilePath(context, uri)
        val width = if (bounds.outWidth > 0) bounds.outWidth else image.width
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val text = suspendCancellableCoroutine { cont ->
                recognizer.process(image)
                    .addOnSuccessListener { cont.resume(it) }
                    .addOnFailureListener { cont.resumeWithException(it) }
            }
            val lines = text.textBlocks.flatMap { b -> b.lines }.mapNotNull { l ->
                val r = l.boundingBox ?: return@mapNotNull null
                ScreenshotText.Line(l.text, r.left, r.top, r.right, r.bottom)
            }
            return Read(ScreenshotText.read(lines, width, takenAt), takenAt, ScreenshotText.seen(lines, width))
        } finally {
            recognizer.close()
        }
    }

    private val nameTime = Regex("""(20\d{2})(\d{2})(\d{2})[-_ ]?(\d{2})(\d{2})(\d{2})""")

    /** When the screenshot was taken: from the gallery, else from its name, else now. */
    private fun takenAt(context: Context, uri: Uri, zone: ZoneId): LocalDateTime {
        val cols = arrayOf(MediaStore.MediaColumns.DATE_TAKEN, MediaStore.MediaColumns.DATE_MODIFIED, MediaStore.MediaColumns.DISPLAY_NAME)
        runCatching {
            context.contentResolver.query(uri, cols, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val taken = c.getColumnIndex(cols[0]).takeIf { it >= 0 && !c.isNull(it) }?.let { c.getLong(it) }
                    if (taken != null && taken > 0) return Instant.ofEpochMilli(taken).atZone(zone).toLocalDateTime()
                    val name = c.getColumnIndex(cols[2]).takeIf { it >= 0 }?.let { c.getString(it) }
                    name?.let { nameTime.find(it) }?.let { m ->
                        val (y, mo, d, h, mi, s) = m.destructured
                        return LocalDateTime.of(y.toInt(), mo.toInt(), d.toInt(), h.toInt(), mi.toInt(), s.toInt())
                    }
                    val modified = c.getColumnIndex(cols[1]).takeIf { it >= 0 && !c.isNull(it) }?.let { c.getLong(it) }
                    if (modified != null && modified > 0) return Instant.ofEpochSecond(modified).atZone(zone).toLocalDateTime()
                }
            }
        }
        return LocalDateTime.now(zone)
    }
}
