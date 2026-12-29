package com.kempis.app.pdf

import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.pdfparser.PDFStreamParser
import com.tom_roush.pdfbox.pdfwriter.ContentStreamWriter
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import java.io.File

/** Simpan satu halaman tanpa tulisannya, untuk mengambil hiasan di belakang teks. */
fun simpanTanpaTeks(asal: PDDocument, nomor: Int, tujuan: File) {
    val hal = asal.getPage(nomor)
    PDDocument().use { d ->
        val h = d.importPage(hal)
        h.resources = PDResources(sumber(d, hal.resources?.cosObject, 0))
        h.mediaBox = hal.mediaBox
        h.cropBox = hal.cropBox
        h.rotation = hal.rotation
        val s = PDStream(d)
        s.createOutputStream(COSName.FLATE_DECODE).use { o ->
            ContentStreamWriter(o).writeTokens(saring(PDFStreamParser(hal).apply { parse() }.tokens))
        }
        h.setContents(s)
        h.annotations = emptyList()
        d.save(tujuan)
    }
}

private fun saring(token: List<Any>): List<Any> {
    val hasil = ArrayList<Any>(token.size)
    for (t in token) {
        if (t is Operator && t.name in setOf("Tj", "TJ", "'", "\"")) {
            while (hasil.isNotEmpty() && hasil.last() !is Operator) hasil.removeAt(hasil.lastIndex)
        } else hasil += t
    }
    return hasil
}

/** Salin daftar sumber daya; formulir di dalamnya ikut dibersihkan tanpa mengubah dokumen asal. */
private fun sumber(d: PDDocument, asal: COSDictionary?, dalam: Int): COSDictionary {
    val r = COSDictionary()
    if (asal == null) return r
    r.addAll(asal)
    val x = asal.getDictionaryObject(COSName.XOBJECT) as? COSDictionary ?: return r
    val baru = COSDictionary()
    for (n in x.keySet()) {
        val s = x.getDictionaryObject(n)
        if (dalam < 6 && s is COSStream && s.getCOSName(COSName.SUBTYPE) == COSName.FORM) {
            val c = d.document.createCOSStream()
            for ((k, v) in s.entrySet()) if (k != COSName.FILTER && k != COSName.DECODE_PARMS && k != COSName.LENGTH) c.setItem(k, v as COSBase)
            c.setItem(COSName.RESOURCES, sumber(d, s.getDictionaryObject(COSName.RESOURCES) as? COSDictionary, dalam + 1))
            c.createOutputStream(COSName.FLATE_DECODE).use { o ->
                ContentStreamWriter(o).writeTokens(saring(PDFStreamParser(s).apply { parse() }.tokens))
            }
            baru.setItem(n, c)
        } else baru.setItem(n, x.getItem(n))
    }
    r.setItem(COSName.XOBJECT, baru)
    return r
}
