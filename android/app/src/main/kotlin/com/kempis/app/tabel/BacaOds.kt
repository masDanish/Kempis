package com.kempis.app.tabel

import com.kempis.app.kata
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.math.BigDecimal
import java.util.zip.ZipFile

/** Membaca ODS lembar demi lembar. Yang diambil nilai aslinya: 14880000 dan 2026-12-14, bukan tampilannya. */
object BacaOds {
    private val LEWATI = setOf(
        "office:annotation", "office:forms", "table:shapes", "table:tracked-changes", "table:dde-links", "table:data-pilot-tables",
        "table:content-validations", "table:named-expressions", "table:database-ranges", "office:event-listeners", "office:automatic-styles",
    )

    /** [buka] dipanggil di awal tiap lembar dan mengembalikan penerima barisnya. */
    fun baca(ods: File, cek: () -> Unit, buka: (String) -> (List<String>) -> Unit) = ZipFile(ods).use { z ->
        z.getInputStream(z.getEntry("content.xml")).buffered(1 shl 16).use { i ->
            val p = XmlPullParserFactory.newInstance().newPullParser().apply { setInput(i, "UTF-8") }
            var terima: (List<String>) -> Unit = {}
            val baris = ArrayList<String>()
            // Baris dan sel kosong di ujung tidak ditulis, jadi ditunda sampai ada isi sesudahnya.
            var barisKosong = 0
            var selKosong = 0
            var ulang = 1
            while (true) when (p.next()) {
                XmlPullParser.END_DOCUMENT -> break
                XmlPullParser.START_TAG -> when (p.name) {
                    "table:table" -> { terima = buka(p.getAttributeValue(null, "table:name") ?: kata("Lembar", "Sheet")); barisKosong = 0 }
                    "table:table-row" -> { cek(); baris.clear(); selKosong = 0; ulang = kali(p, "table:number-rows-repeated") }
                    "table:table-cell", "table:covered-table-cell" -> {
                        val n = kali(p, "table:number-columns-repeated")
                        val s = isi(p)
                        if (s.isEmpty()) selKosong += n else {
                            repeat(selKosong) { baris += "" }
                            selKosong = 0
                            repeat(n) { baris += s }
                        }
                    }
                    in LEWATI -> teks(p, StringBuilder())
                }
                XmlPullParser.END_TAG -> if (p.name == "table:table-row") {
                    if (baris.isEmpty()) barisKosong += ulang else {
                        repeat(barisKosong) { terima(emptyList()) }
                        barisKosong = 0
                        repeat(ulang) { terima(baris) }
                    }
                }
            }
        }
    }

    private fun kali(p: XmlPullParser, n: String) = p.getAttributeValue(null, n)?.toIntOrNull()?.coerceAtLeast(1) ?: 1

    private fun isi(p: XmlPullParser): String {
        val nilai = when (p.getAttributeValue(null, "office:value-type")) {
            "float", "currency", "percentage" -> p.getAttributeValue(null, "office:value")?.let { v -> v.toBigDecimalOrNull()?.let(::polos) ?: v }
            "date" -> p.getAttributeValue(null, "office:date-value")?.replace('T', ' ')?.removeSuffix(" 00:00:00")
            "boolean" -> p.getAttributeValue(null, "office:boolean-value")
            else -> null
        }
        val b = StringBuilder()
        teks(p, b)
        return nilai ?: b.toString()
    }

    private fun polos(v: BigDecimal) = if (v.signum() == 0) "0" else v.stripTrailingZeros().toPlainString()

    /** Baca sampai elemen ini tertutup. Tiap paragraf menjadi satu baris. */
    private fun teks(p: XmlPullParser, b: StringBuilder) {
        val d = p.depth
        var paragraf = 0
        var dalam = 0
        while (true) when (p.next()) {
            XmlPullParser.END_DOCUMENT -> return
            XmlPullParser.END_TAG -> { if (p.depth == d) return; if (p.name == "text:p") dalam-- }
            XmlPullParser.TEXT -> if (dalam > 0) b.append(p.text)
            XmlPullParser.START_TAG -> when (p.name) {
                "text:p" -> { if (paragraf++ > 0) b.append('\n'); dalam++ }
                "text:s" -> repeat(kali(p, "text:c")) { b.append(' ') }
                "text:tab" -> b.append('\t')
                "text:line-break" -> b.append('\n')
                in LEWATI -> teks(p, StringBuilder())
                else -> if (p.name.startsWith("draw:")) teks(p, StringBuilder())
            }
        }
    }
}
