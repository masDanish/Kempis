package com.kempis.app.pdf

import com.kempis.app.kata
import com.kempis.app.pdf.TulisOdt.Companion.aman
import com.kempis.app.pdf.TulisOdt.Companion.pt
import com.kempis.app.pdf.TulisOdt.Companion.warna
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** PDF menjadi salindia: hiasan halaman menjadi gambar latar, tulisannya menjadi kotak teks yang bisa disunting. */
class PdfKeOdp(
    private val dok: PDDocument, private val perupa: Perupa, private val folder: File, private val lapor: (Float) -> Unit,
) {
    private val gaya = LinkedHashMap<String, String>()
    private val gambar = LinkedHashSet<String>()
    private val fon = LinkedHashMap<String, Char>()

    /** Baris-baris yang tampak sebagai satu kelompok: ukuran hurufnya sama dan jaraknya rapat. */
    private class Kelompok(val baris: ArrayList<Potongan>, val rata: Char)

    fun tulis(tujuan: OutputStream) {
        val n = dok.numberOfPages
        val isi = StringBuilder()
        var lebar = 0f
        var tinggi = 0f
        for (i in 0 until n) {
            val l = baca(i)
            if (i == 0) {
                lebar = l.lebar
                tinggi = l.tinggi
            }
            // Semua salindia berukuran sama, jadi halaman yang berbeda ukuran diperkecil lalu ditengahkan.
            val s = min(lebar / l.lebar, tinggi / l.tinggi)
            halaman(isi, l, s, (lebar - l.lebar * s) / 2, (tinggi - l.tinggi * s) / 2, i)
            lapor((i + 1f) / n)
        }
        simpan(tujuan, isi, lebar, tinggi)
    }

    private fun baca(i: Int): Lembar {
        var b: BacaHalaman? = null
        return try {
            b = BacaHalaman(dok.getPage(i), i)
            b.baca()
        } catch (_: IOException) {
            (b?.lembar ?: Lembar(i, 595f, 842f)).apply { rusak = true }
        } catch (_: RuntimeException) {
            (b?.lembar ?: Lembar(i, 595f, 842f)).apply { rusak = true }
        }
    }

    private fun halaman(o: StringBuilder, l: Lembar, s: Float, dx: Float, dy: Float, i: Int) {
        val terang = l.huruf.filter { it.tampak && !it.kosong }
        val miring = terang.count { it.sudut % 90 != 0 }
        // Tulisan yang tidak bisa diterjemahkan atau dipasang miring lebih baik tampil sebagai gambar daripada salah.
        val gambarSaja = l.rusak || l.takTerbaca > max(20, terang.size / 3) || miring > max(12, terang.size / 6)
        val berhias = l.garis.isNotEmpty() || l.isi.isNotEmpty() || l.bentuk.isNotEmpty() || l.citra.isNotEmpty()
        val penuh = Kotak(0f, 0f, l.lebar, l.tinggi)
        val latar = if (gambarSaja || berhias) perupa.wilayah(i, penuh, !gambarSaja) ?: perupa.wilayah(i, penuh, false).takeIf { terang.isEmpty() } else null
        o.append("<draw:page draw:name=\"${kata("Halaman", "Page")} ${i + 1}\" draw:style-name=\"dp\" draw:master-page-name=\"Polos\">")
        if (latar != null) {
            gambar += latar
            o.append("<draw:frame draw:style-name=\"gb\" draw:layer=\"layout\" svg:x=\"${pt(dx)}\" svg:y=\"${pt(dy)}\" svg:width=\"${pt(l.lebar * s)}\" svg:height=\"${pt(l.tinggi * s)}\">")
            o.append("<draw:image xlink:href=\"Pictures/$latar\" xlink:type=\"simple\" xlink:show=\"embed\" xlink:actuate=\"onLoad\"/></draw:frame>")
        }
        if (!gambarSaja || latar == null) {
            for (sudut in listOf(0, 90, 270)) {
                val h = terang.filter { it.sudut == sudut } + l.huruf.filter { it.tampak && it.kosong && it.sudut == sudut }
                if (h.isEmpty()) continue
                val lurus = if (sudut == 0) h else h.map { a ->
                    // Teks tegak dibaca dalam koordinat yang sudah diputar, lalu kotaknya diputar kembali.
                    Huruf(a.teks, if (sudut == 90) a.x else -a.x, if (sudut == 90) -a.dasar else a.dasar, a.lebar, a.ukuran, a.rupa, a.warna, 0, true)
                }
                for (k in kelompok(lurus)) kotakTeks(o, k, s, dx, dy, sudut)
            }
        }
        o.append("</draw:page>")
    }

    private fun kelompok(h: List<Huruf>): List<Kelompok> {
        val p = sambung(potong(h)).filter { it.teks.isNotBlank() }.sortedWith(compareBy({ it.dasar }, { it.x0 }))
        val hasil = ArrayList<Kelompok>()
        val sisa = ArrayList(p)
        while (sisa.isNotEmpty()) {
            val b = arrayListOf(sisa.removeAt(0))
            var rata = ' '
            while (true) {
                val a = b.last()
                val u = a.ukuran
                val calon = sisa.filter { q ->
                    abs(q.ukuran - u) < 0.08f * u && q.dasar - a.dasar in 0.8f * u..1.75f * u && min(q.x1, a.x1) - max(q.x0, a.x0) > 0 &&
                        (b.size < 2 || abs((q.dasar - a.dasar) - (a.dasar - b[b.size - 2].dasar)) < 0.18f * u)
                }.minByOrNull { it.dasar } ?: break
                val sejajar = when {
                    abs(calon.x0 - b[0].x0) < 0.35f * u && rata != 'c' && rata != 'r' -> 'l'
                    abs(calon.kotak.tengahX - b[0].kotak.tengahX) < 0.6f * u && rata != 'l' && rata != 'r' -> 'c'
                    abs(calon.x1 - b[0].x1) < 0.35f * u && rata != 'l' && rata != 'c' -> 'r'
                    else -> ' '
                }
                if (sejajar == ' ' || sisa.any { it !== calon && abs(it.dasar - calon.dasar) < 0.3f * u && it.x0 < calon.x1 && it.x1 > calon.x0 }) break
                rata = sejajar
                sisa.remove(calon)
                b += calon
            }
            hasil += Kelompok(b, if (rata == ' ') 'l' else rata)
        }
        return hasil
    }

    private fun kotakTeks(o: StringBuilder, k: Kelompok, s: Float, dx: Float, dy: Float, sudut: Int) {
        val u = k.baris.maxOf { it.ukuran }
        val langkah = if (k.baris.size > 1) (k.baris.last().dasar - k.baris[0].dasar) / (k.baris.size - 1) else 1.2f * u
        // Baris pertama diletakkan supaya garis dasarnya jatuh tepat di tempat aslinya.
        val y0 = k.baris[0].dasar - 0.8f * u - 0.5f * (langkah - 1.0f * u)
        val asli = k.baris.map { it.kotak }.gabungan()
        val longgar = 0.12f * asli.lebar + 4f
        val x0 = when (k.rata) { 'c' -> asli.x0 - longgar / 2; 'r' -> asli.x0 - longgar; else -> asli.x0 }
        val w = (asli.lebar + longgar) * s
        val h = langkah * k.baris.size * s
        val posisi = when (sudut) {
            0 -> "svg:x=\"${pt(dx + x0 * s)}\" svg:y=\"${pt(dy + y0 * s)}\""
            90 -> "draw:transform=\"rotate(-1.5707963) translate(${pt(dx - y0 * s)} ${pt(dy + x0 * s)})\""
            else -> "draw:transform=\"rotate(1.5707963) translate(${pt(dx + y0 * s)} ${pt(dy - x0 * s)})\""
        }
        o.append("<draw:frame draw:style-name=\"kt\" draw:layer=\"layout\" svg:width=\"${pt(w)}\" svg:height=\"${pt(h)}\" $posisi><draw:text-box>")
        val rata = when (k.rata) { 'c' -> "center"; 'r' -> "end"; else -> "start" }
        val p = nama("paragraph", "P", "<style:paragraph-properties fo:text-align=\"$rata\" fo:line-height=\"${pt(langkah * s)}\" fo:margin-top=\"0pt\" fo:margin-bottom=\"0pt\"/>")
        for (b in k.baris) {
            o.append("<text:p text:style-name=\"$p\">")
            var i = 0
            while (i < b.huruf.size) {
                val a = b.huruf[i]
                var j = i
                val t = StringBuilder()
                while (j < b.huruf.size && serupa(b.huruf[j], a)) {
                    if (j > i || i > 0) {
                        val sebelum = b.huruf[j - 1]
                        val sela = b.huruf[j].x - sebelum.x - sebelum.lebar
                        if (sela > 0.2f * a.ukuran && !sebelum.kosong && !b.huruf[j].kosong) t.append(' ')
                    }
                    t.append(b.huruf[j].teks)
                    j++
                }
                o.append("<text:span text:style-name=\"${gayaTeks(a, s)}\">${spasi(t.toString())}</text:span>")
                i = j
            }
            o.append("</text:p>")
        }
        o.append("</draw:text-box></draw:frame>")
    }

    private fun serupa(a: Huruf, b: Huruf) = a.kosong || a.rupa == b.rupa && a.warna == b.warna && abs(a.ukuran - b.ukuran) < 0.3f

    private fun spasi(t: String) = aman(t).replace(Regex(" {2,}")) { " <text:s text:c=\"${it.value.length - 1}\"/>" }

    private fun gayaTeks(h: Huruf, s: Float): String {
        fon.putIfAbsent(h.rupa.keluarga, h.rupa.jenis)
        val f = aman(h.rupa.keluarga)
        val u = pt(h.ukuran * s)
        return nama(
            "text", "T",
            "<style:text-properties fo:color=\"${warna(h.warna)}\" style:font-name=\"$f\" fo:font-family=\"&apos;$f&apos;\" fo:font-size=\"$u\" style:font-size-asian=\"$u\" style:font-size-complex=\"$u\"" +
                (if (h.rupa.tebal) " fo:font-weight=\"bold\"" else "") + (if (h.rupa.miring) " fo:font-style=\"italic\"" else "") + "/>",
        )
    }

    private fun nama(jenis: String, awalan: String, isi: String) = gaya.getOrPut("$jenis|$isi") { awalan + (gaya.size + 1) }

    private fun simpan(tujuan: OutputStream, isi: StringBuilder, lebar: Float, tinggi: Float) {
        val x = TulisOdt.KEPALA_XML
        val ns = TulisOdt.RUANG + " xmlns:presentation=\"urn:oasis:names:tc:opendocument:xmlns:presentation:1.0\""
        val huruf = fon.entries.joinToString("", "<office:font-face-decls>", "</office:font-face-decls>") { (n, j) ->
            "<style:font-face style:name=\"${aman(n)}\" svg:font-family=\"&apos;${aman(n)}&apos;\" style:font-family-generic=\"${when (j) { 'm' -> "modern"; 's' -> "roman"; else -> "swiss" }}\"/>"
        }
        ZipOutputStream(tujuan.buffered(1 shl 16)).use { z ->
            val m = "application/vnd.oasis.opendocument.presentation"
            z.putNextEntry(ZipEntry("mimetype").apply {
                method = ZipEntry.STORED
                size = m.length.toLong()
                crc = CRC32().apply { update(m.toByteArray()) }.value
            })
            z.write(m.toByteArray())
            z.closeEntry()
            fun berkas(nama: String, t: String) {
                z.putNextEntry(ZipEntry(nama))
                z.write(t.toByteArray())
                z.closeEntry()
            }
            berkas(
                "styles.xml",
                "$x<office:document-styles $ns office:version=\"1.3\"><office:styles/><office:automatic-styles>" +
                    "<style:page-layout style:name=\"L\"><style:page-layout-properties fo:margin-top=\"0pt\" fo:margin-bottom=\"0pt\" fo:margin-left=\"0pt\" fo:margin-right=\"0pt\" " +
                    "fo:page-width=\"${pt(lebar)}\" fo:page-height=\"${pt(tinggi)}\" style:print-orientation=\"${if (lebar > tinggi) "landscape" else "portrait"}\"/></style:page-layout>" +
                    "<style:style style:name=\"dm\" style:family=\"drawing-page\"><style:drawing-page-properties draw:fill=\"none\"/></style:style></office:automatic-styles>" +
                    "<office:master-styles><style:master-page style:name=\"Polos\" style:page-layout-name=\"L\" draw:style-name=\"dm\"/></office:master-styles></office:document-styles>",
            )
            z.putNextEntry(ZipEntry("content.xml"))
            z.write("$x<office:document-content $ns office:version=\"1.3\">$huruf<office:automatic-styles>".toByteArray())
            z.write(
                ("<style:style style:name=\"dp\" style:family=\"drawing-page\"><style:drawing-page-properties presentation:background-visible=\"true\" presentation:background-objects-visible=\"true\"/></style:style>" +
                    "<style:style style:name=\"gb\" style:family=\"graphic\"><style:graphic-properties draw:stroke=\"none\" draw:fill=\"none\"/></style:style>" +
                    "<style:style style:name=\"kt\" style:family=\"graphic\"><style:graphic-properties draw:stroke=\"none\" draw:fill=\"none\" draw:auto-grow-height=\"false\" draw:auto-grow-width=\"false\" " +
                    "draw:textarea-vertical-align=\"top\" fo:padding-top=\"0pt\" fo:padding-bottom=\"0pt\" fo:padding-left=\"0pt\" fo:padding-right=\"0pt\" fo:wrap-option=\"no-wrap\"/></style:style>").toByteArray(),
            )
            for ((k, n) in gaya) {
                val (jenis, isiGaya) = k.split("|", limit = 2)
                z.write("<style:style style:name=\"$n\" style:family=\"$jenis\">$isiGaya</style:style>".toByteArray())
            }
            z.write("</office:automatic-styles><office:body><office:presentation>".toByteArray())
            z.write(isi.toString().toByteArray())
            z.write("</office:presentation></office:body></office:document-content>".toByteArray())
            z.closeEntry()
            for (g in gambar) {
                z.putNextEntry(ZipEntry("Pictures/$g"))
                File(folder, g).inputStream().use { it.copyTo(z, 1 shl 16) }
                z.closeEntry()
            }
            berkas(
                "META-INF/manifest.xml",
                "$x<manifest:manifest xmlns:manifest=\"urn:oasis:names:tc:opendocument:xmlns:manifest:1.0\" manifest:version=\"1.3\"><manifest:file-entry manifest:full-path=\"/\" manifest:media-type=\"$m\"/>" +
                    listOf("content.xml", "styles.xml").joinToString("") { "<manifest:file-entry manifest:full-path=\"$it\" manifest:media-type=\"text/xml\"/>" } +
                    gambar.joinToString("") { "<manifest:file-entry manifest:full-path=\"Pictures/$it\" manifest:media-type=\"image/${if (it.endsWith("jpg")) "jpeg" else "png"}\"/>" } + "</manifest:manifest>",
            )
        }
    }
}
