package com.kempis.app

import android.util.Base64
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.IOException
import java.net.URLDecoder
import java.util.zip.ZipFile

/** Bab-bab EPUB disatukan menjadi satu halaman web, lengkap dengan gambarnya, sesuai urutan bacanya. */
object Epub {
    fun satukan(k: Kerja): File {
        val asal = k.salinan("epub", akhir = 0.02f)
        val o = k.sementara(".html")
        try {
            ZipFile(asal).use { z ->
                val isi = z.entries().asSequence().associateBy { it.name }
                if ("META-INF/encryption.xml" in isi && baca(z, "META-INF/encryption.xml").contains("adept", true)) throw Galat(kata("Buku ini dilindungi DRM, jadi tidak bisa diubah.", "This book is protected by DRM, so it can't be converted."))
                val opf = Regex("full-path\\s*=\\s*[\"']([^\"']+)").find(baca(z, "META-INF/container.xml"))?.groupValues?.get(1)
                    ?: isi.keys.firstOrNull { it.endsWith(".opf") } ?: throw IOException("Tidak ada OPF")
                val dasar = opf.substringBeforeLast('/', "")
                val berkas = HashMap<String, Pair<String, String>>()
                val urutan = ArrayList<String>()
                var judul = ""
                z.getInputStream(z.getEntry(opf)).use { i ->
                    val p = Xml.newPullParser().apply { setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true); setInput(i, null) }
                    while (p.next() != XmlPullParser.END_DOCUMENT) {
                        if (p.eventType != XmlPullParser.START_TAG) continue
                        when (p.name) {
                            "item" -> berkas[p.getAttributeValue(null, "id") ?: ""] =
                                jalur(dasar, p.getAttributeValue(null, "href") ?: "") to (p.getAttributeValue(null, "media-type") ?: "")
                            "itemref" -> p.getAttributeValue(null, "idref")?.let { urutan += it }
                            "title" -> if (judul.isEmpty()) judul = p.nextText()
                        }
                    }
                }
                val bab = urutan.mapNotNull { berkas[it]?.first }.filter { it in isi }.ifEmpty { isi.keys.filter { it.endsWith("html") }.sorted() }
                if (bab.isEmpty()) throw IOException("Tidak ada bab")
                o.bufferedWriter().use { w ->
                    w.write("<!DOCTYPE html>\n<html><head><meta charset=\"utf-8\"><title>${html(judul)}</title></head><body>\n")
                    for ((n, b) in bab.withIndex()) {
                        k.cekBatal()
                        val t = badan(z, isi.keys, b)
                        if (t.isBlank()) continue
                        if (n > 0) w.write("<p style=\"page-break-before:always;margin:0;font-size:1pt\"></p>\n")
                        w.write(t)
                        w.write("\n")
                    }
                    w.write("</body></html>")
                }
            }
        } catch (e: IOException) {
            if (ruangHabis(e)) throw e
            throw Galat(kata("Buku ini rusak dan tidak bisa dibuka.", "This book is damaged and can't be opened."), e)
        }
        return o
    }

    private fun html(s: String) = s.replace("&", "&amp;").replace("<", "&lt;")

    private fun baca(z: ZipFile, n: String): String = z.getEntry(n)?.let { e -> z.getInputStream(e).use { it.readBytes().toString(Charsets.UTF_8) } }.orEmpty()

    /** Rapikan "../gambar/a.png" terhadap folder tempat rujukan itu ditulis. */
    private fun jalur(dasar: String, rujukan: String): String {
        val r = try {
            URLDecoder.decode(rujukan.substringBefore('#').replace("+", "%2B"), "UTF-8")
        } catch (_: IllegalArgumentException) {
            rujukan
        }
        val b = ArrayList<String>()
        for (x in (if (r.startsWith("/") || dasar.isEmpty()) r else "$dasar/$r").split('/')) when (x) {
            "", "." -> {}
            ".." -> b.removeLastOrNull()
            else -> b += x
        }
        return b.joinToString("/")
    }

    private val BADAN = Regex("<body[^>]*>(.*)</body\\s*>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val BUANG = Regex("<(script|style|head)\\b.*?</\\1\\s*>|<\\?xml.*?\\?>|<!DOCTYPE[^>]*>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val GAMBAR = Regex("(<(?:img|image)\\b[^>]*?(?:src|xlink:href|href)\\s*=\\s*)([\"'])(.*?)\\2", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val SVG = Regex("<svg\\b.*?(<img\\b[^>]*>).*?</svg\\s*>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val TAUTAN = Regex("(<a\\b[^>]*?)\\shref\\s*=\\s*([\"'])(?!https?:|mailto:)(.*?)\\2", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

    private fun badan(z: ZipFile, ada: Set<String>, bab: String): String {
        val mentah = baca(z, bab)
        var t = BADAN.find(mentah)?.groupValues?.get(1) ?: mentah
        t = BUANG.replace(t, "")
        val dasar = bab.substringBeforeLast('/', "")
        t = GAMBAR.replace(t) { m ->
            val p = jalur(dasar, m.groupValues[3])
            if (p !in ada) return@replace "<img src=\"\""
            val tipe = when (p.substringAfterLast('.').lowercase()) { "jpg", "jpeg" -> "jpeg"; "svg" -> "svg+xml"; else -> p.substringAfterLast('.').lowercase() }
            val d = z.getInputStream(z.getEntry(p)).use { it.readBytes() }
            m.groupValues[1].replace(Regex("<image\\b", RegexOption.IGNORE_CASE), "<img").replace(Regex("(xlink:)?href", RegexOption.IGNORE_CASE), "src") +
                "\"data:image/$tipe;base64," + Base64.encodeToString(d, Base64.NO_WRAP) + "\""
        }
        // Sampul sering dibungkus SVG; yang diperlukan hanya gambarnya.
        t = SVG.replace(t) { it.groupValues[1] }
        // Tautan antarbab tidak berlaku lagi setelah semuanya menjadi satu dokumen.
        return TAUTAN.replace(t) { it.groupValues[1] }
    }
}
