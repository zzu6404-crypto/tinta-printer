package com.tinta.printer

import com.tinta.printer.engine.PdfBuilder

/** Maps the app paper names to PDF pages and IPP media keywords. */
object Paper {

    const val A4 = "A4"
    const val LETTER = "LETTER"
    const val A5 = "A5"

    fun names(): List<String> = listOf(A4, LETTER, A5)

    fun page(name: String): PdfBuilder.PageSize = when (name) {
        LETTER -> PdfBuilder.PageSize.LETTER
        A5 -> PdfBuilder.PageSize.A5
        else -> PdfBuilder.PageSize.A4
    }

    fun keyword(name: String): String = when (name) {
        LETTER -> "na_letter_8.5x11in"
        A5 -> "iso_a5_148x210mm"
        else -> "iso_a4_210x297mm"
    }
}
