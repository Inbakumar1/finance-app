package com.inbakumar.finance.app.importer

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper

/**
 * 1.4.0 (C2): the text of a card statement PDF, opened on the phone. Banks lock statements with a
 * password; the passwords Don typed before are tried first, so he types each card's once.
 */
object CardStatementPdf {
    sealed interface Opened {
        data class Text(val lines: List<String>, val password: String?) : Opened
        data object NeedsPassword : Opened
        data object NoText : Opened
    }

    fun open(context: Context, uri: Uri, passwords: List<String>): Opened {
        PDFBoxResourceLoader.init(context.applicationContext)
        val tries = listOf<String?>(null) + passwords.distinct()
        for (pw in tries) {
            val doc = try {
                context.contentResolver.openInputStream(uri)?.use { PDDocument.load(it, pw ?: "") } ?: return Opened.NoText
            } catch (_: InvalidPasswordException) {
                continue
            }
            doc.use {
                val text = PDFTextStripper().apply { sortByPosition = true }.getText(it)
                val lines = text.lines().map { l -> l.trim() }.filter { l -> l.isNotEmpty() }
                return if (lines.size < 5) Opened.NoText else Opened.Text(lines, pw)
            }
        }
        return Opened.NeedsPassword
    }
}
