package com.recall.android.data.importers

import android.content.Context
import com.recall.android.domain.repository.PdfTextExtractor
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicBoolean

class AndroidPdfTextExtractor(
    context: Context,
    private val maxChars: Int = DEFAULT_MAX_CHARS,
) : PdfTextExtractor {
    private val appContext = context.applicationContext

    override suspend fun extractText(pdfBytes: ByteArray, maxPages: Int): String = withContext(Dispatchers.IO) {
        if (pdfBytes.isEmpty()) return@withContext ""
        if (initialized.compareAndSet(false, true)) {
            PDFBoxResourceLoader.init(appContext)
        }

        val pageLimit = maxPages.coerceAtLeast(1)
        val buffer = StringBuilder()

        PDDocument.load(ByteArrayInputStream(pdfBytes)).use { document ->
            val totalPages = document.numberOfPages.coerceAtMost(pageLimit)
            val stripper = PDFTextStripper().apply {
                sortByPosition = true
            }
            for (page in 1..totalPages) {
                if (buffer.length >= maxChars) break
                stripper.startPage = page
                stripper.endPage = page
                val pageText = stripper.getText(document)
                    .replace("\r\n", "\n")
                    .replace('\r', '\n')
                    .lineSequence()
                    .map { it.trimEnd() }
                    .joinToString("\n")
                    .trim()

                if (pageText.isNotEmpty()) {
                    if (buffer.isNotEmpty()) buffer.append("\n\n")
                    val remaining = maxChars - buffer.length
                    if (pageText.length <= remaining) {
                        buffer.append(pageText)
                    } else {
                        buffer.append(pageText, 0, remaining)
                        break
                    }
                }
            }
        }

        buffer.toString().replace(excessBlankLinesRegex, "\n\n").trim()
    }

    companion object {
        const val DEFAULT_MAX_CHARS = 120_000
        private val initialized = AtomicBoolean(false)
        private val excessBlankLinesRegex = Regex("""\n{3,}""")
    }
}
