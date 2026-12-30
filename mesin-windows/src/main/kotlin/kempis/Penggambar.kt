package com.kempis.app

import android.graphics.Bitmap
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject

class PDFRenderer(d: PDDocument) {
    private val r = org.apache.pdfbox.rendering.PDFRenderer(d)
    fun renderImage(i: Int, skala: Float) = Bitmap.dari(r.renderImage(i, skala), false)
}

val PDImageXObject.gambarPenuh: Bitmap? get() = opaqueImage?.let { Bitmap.dari(it, false) }
