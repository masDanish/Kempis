package com.kempis.app.pdf

import java.io.File
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Ukuran kertas, batas tepi, serta isi kepala dan kaki yang dipakai bersama beberapa halaman. */
class Induk(
    val lebar: Float, val tinggi: Float, val kiri: Float, val kanan: Float, val atas: Float, val bawah: Float,
    val kepala: List<Blok>, val kaki: List<Blok>,
)

/** Menulis hasil susunan sebagai ODT sedikit demi sedikit, supaya PDF ratusan halaman tetap ringan di memori. */
class TulisOdt(private val folder: File, private val ukuranIsi: Float, private val fonIsi: String) {
    private val naskah = File(folder, "naskah.xml")
    private var o: Appendable = naskah.bufferedWriter()
    private val gaya = LinkedHashMap<String, String>()
    private val fon = LinkedHashMap<String, Char>()
    private val induk = LinkedHashMap<Induk, String>()
    private val gambar = LinkedHashSet<String>()
    private var nomorTabel = 0
    private var terakhir: Induk? = null
    /** Di halaman yang penuh, jarak antarparagraf dirapatkan sedikit supaya selisih kecil tidak menambah halaman. */
    private var susut = 1f

    fun halaman(h: Halaman, i: Induk, nomorAwal: Int?) {
        val baru = i !== terakhir || nomorAwal != null
        val nama = induk.getOrPut(i) { "Hal${induk.size + 1}" }
        val awal = Awal(
            if (baru) nama else null,
            if (baru) nomorAwal?.let { " style:page-number=\"$it\"" } ?: "" else " fo:break-before=\"page\"",
        )
        terakhir = i
        val dasar = h.blok.maxOfOrNull { it.kotak.y1 } ?: 0f
        susut = if (i.bawah - dasar < 3.5f * ukuranIsi) 0.9f else 1f
        val jangkar = h.latar.joinToString("") { mengambang(it, if (h.pindaian) "Pindaian" else "Latar") }
        val pertama = h.blok.firstOrNull()
        if (pertama is Paragraf) {
            aliran(h.blok, i.kiri, i.kanan, i.atas, awal, jangkar)
        } else {
            sela(1f, awal, jangkar)
            aliran(h.blok, i.kiri, i.kanan, i.atas + 1, null, "")
        }
        // Tabel di ujung halaman butuh paragraf penutup; tanpa ini program pengolah kata menambah sendiri yang besar.
        if (h.blok.lastOrNull().let { it is Tabel || it is Berkolom }) sela(1f, null, "")
    }

    /** Hal yang menempel pada paragraf pertama: ganti halaman, ganti kolom, atau halaman induk. */
    private class Awal(val induk: String?, val sifat: String)

    private fun gaya(jenis: String, awalan: String, isi: String, atribut: String = ""): String {
        val kunci = "$jenis|$atribut|$isi"
        return gaya.getOrPut(kunci) { awalan + (gaya.size + 1) }
    }

    // ---- Aliran blok

    private fun aliran(blok: List<Blok>, kiri: Float, kanan: Float, mulai: Float, awal: Awal?, jangkar: String, maksBaris: Float = 1e6f): Float {
        var y = mulai
        var tempel = awal
        var gantung = jangkar
        var i = 0
        var habisTabel = false
        while (i < blok.size) {
            val b = blok[i]
            val jarak = max(0f, b.kotak.y0 - y) * susut
            when (b) {
                is Paragraf -> {
                    paragraf(b, kiri, kanan, jarak, tempel, gantung, maksBaris)
                    tempel = null
                    gantung = ""
                    habisTabel = false
                }
                is Garisan -> {
                    val tebal = min(b.kotak.tinggi, 6f).coerceAtLeast(0.25f)
                    val p = gaya(
                        "paragraph", "P",
                        "<style:paragraph-properties fo:margin-left=\"${pt(b.kotak.x0 - kiri)}\" fo:margin-right=\"${pt(kanan - b.kotak.x1)}\" " +
                            "fo:margin-top=\"${pt(jarak)}\" fo:margin-bottom=\"0pt\" fo:line-height=\"2pt\" fo:padding=\"0pt\" " +
                            "fo:border-top=\"${pt(tebal)} solid ${warna(b.kotak.warna)}\" fo:border-left=\"none\" fo:border-right=\"none\" fo:border-bottom=\"none\"" +
                            "${tempel?.sifat ?: ""}/><style:text-properties fo:font-size=\"1pt\"/>",
                        indukGaya(null, tempel),
                    )
                    o.append("<text:p text:style-name=\"$p\">$gantung</text:p>")
                    tempel = null
                    gantung = ""
                    habisTabel = false
                }
                is Foto -> {
                    // Gambar yang berjajar ditaruh dalam satu baris.
                    val deret = arrayListOf(b)
                    while (i + 1 < blok.size) {
                        val c = blok[i + 1] as? Foto ?: break
                        if (min(c.kotak.y1, b.kotak.y1) - max(c.kotak.y0, b.kotak.y0) < 0.4f * min(c.kotak.tinggi, b.kotak.tinggi)) break
                        deret += c
                        i++
                    }
                    deret(deret.sortedBy { it.kotak.x0 }, kiri, kanan, jarak, tempel, gantung)
                    tempel = null
                    gantung = ""
                    habisTabel = false
                    y = max(y, deret.maxOf { it.kotak.y1 })
                    i++
                    continue
                }
                is Tabel -> {
                    // Dua tabel tanpa paragraf di antaranya akan disatukan oleh Word.
                    var j = jarak
                    if (habisTabel || tempel != null || gantung.isNotEmpty()) {
                        val s = max(1f, jarak)
                        sela(s, tempel, gantung)
                        j = 0f
                    }
                    tabel(b, kiri, j)
                    tempel = null
                    gantung = ""
                    habisTabel = true
                }
                is Berkolom -> {
                    if (jarak > 2 || tempel != null || gantung.isNotEmpty() || habisTabel) sela(max(1f, jarak), tempel, gantung)
                    berkolom(b, kiri, kanan)
                    tempel = null
                    gantung = ""
                    habisTabel = false
                }
            }
            y = max(y, b.kotak.y1)
            i++
        }
        if (tempel != null || gantung.isNotEmpty()) sela(1f, tempel, gantung)
        return y
    }

    private fun indukGaya(tingkat: Int?, a: Awal?): String =
        " style:parent-style-name=\"${if (tingkat == null || tingkat == 0) "Standard" else "Heading_20_$tingkat"}\"" +
            (a?.induk?.let { " style:master-page-name=\"$it\"" } ?: "")

    private fun sela(tinggi: Float, a: Awal?, isi: String) {
        val p = gaya(
            "paragraph", "P",
            "<style:paragraph-properties fo:margin-top=\"0pt\" fo:margin-bottom=\"0pt\" fo:line-height=\"${pt(tinggi)}\"${a?.sifat ?: ""}/>" +
                "<style:text-properties fo:font-size=\"1pt\" style:font-size-complex=\"1pt\"/>",
            indukGaya(null, a),
        )
        o.append("<text:p text:style-name=\"$p\">$isi</text:p>")
    }

    // ---- Paragraf

    private fun paragraf(p: Paragraf, kiri: Float, kanan: Float, jarak: Float, a: Awal?, isi: String, maksBaris: Float) {
        val bobot = HashMap<Gaya, Int>()
        for (l in p.lari) if (l.gaya.geser == 0) bobot.merge(l.gaya.copy(garisBawah = false, coret = false, tautan = null, sorot = null), l.teks.length, Int::plus)
        val utama = bobot.maxByOrNull { it.value }?.key ?: p.lari[0].gaya.copy(geser = 0)
        val rata = when (p.rata) { 'c' -> "center"; 'r' -> "end"; 'j' -> "justify"; else -> "start" }
        val tab = if (p.tab.isEmpty()) "" else p.tab.distinctBy { (it.x * 2).roundToInt() }.sortedBy { it.x }
            .joinToString("", "<style:tab-stops>", "</style:tab-stops>") {
                "<style:tab-stop style:position=\"${pt(it.x - p.kiri)}\"" + (if (it.kanan) " style:type=\"right\"" else "") +
                    (if (it.titik) " style:leader-style=\"dotted\" style:leader-text=\".\"" else "") + "/>"
            }
        val tinggi = min(p.tinggiBaris, maksBaris)
        val palang = p.palang
        val mulai = palang?.x0 ?: p.kiri
        val sisi = if (palang == null) "" else " fo:border-left=\"${pt(min(palang.lebar, 6f).coerceAtLeast(0.25f))} solid ${warna(palang.warna)}\" fo:border-right=\"none\" " +
            "fo:border-top=\"none\" fo:border-bottom=\"none\" fo:padding-left=\"${pt(max(0f, p.kiri - palang.x1))}\" fo:padding-right=\"0pt\" fo:padding-top=\"0pt\" fo:padding-bottom=\"0pt\""
        val s = gaya(
            "paragraph", "P",
            "<style:paragraph-properties fo:text-align=\"$rata\" style:justify-single-word=\"false\" fo:margin-left=\"${pt(mulai - kiri)}\" fo:margin-right=\"${pt(kanan - p.kanan)}\"$sisi " +
                "fo:text-indent=\"${pt(p.awal)}\" style:auto-text-indent=\"false\" fo:margin-top=\"${pt(jarak)}\" fo:margin-bottom=\"0pt\" " +
                "fo:line-height=\"${pt(tinggi)}\"${if (p.arab) " style:writing-mode=\"rl-tb\"" else ""}${a?.sifat ?: ""}>$tab</style:paragraph-properties>" + sifat(utama, utama, p.rapat),
            indukGaya(p.tingkat, a),
        )
        val elemen = if (p.tingkat > 0) "text:h" else "text:p"
        o.append("<$elemen text:style-name=\"$s\"${if (p.tingkat > 0) " text:outline-level=\"${p.tingkat}\"" else ""}>$isi")
        var tautan: String? = null
        for (l in p.lari) {
            if (l.gaya.tautan != tautan) {
                if (tautan != null) o.append("</text:a>")
                tautan = l.gaya.tautan
                if (tautan != null) o.append("<text:a xlink:type=\"simple\" xlink:href=\"${aman(tautan)}\">")
            }
            val g = l.gaya.copy(tautan = null)
            if (g == utama) teks(l.teks) else {
                val n = gaya("text", "T", sifat(g, utama))
                o.append("<text:span text:style-name=\"$n\">")
                teks(l.teks)
                o.append("</text:span>")
            }
        }
        if (tautan != null) o.append("</text:a>")
        o.append("</$elemen>")
    }

    private fun sifat(g: Gaya, utama: Gaya, rapat: Float = 0f): String {
        fon.putIfAbsent(g.rupa.keluarga, g.rupa.jenis)
        val f = aman(g.rupa.keluarga)
        val u = if (g.geser != 0) utama.ukuran else g.ukuran
        val b = if (g.rupa.tebal) "bold" else "normal"
        val m = if (g.rupa.miring) "italic" else "normal"
        return "<style:text-properties fo:color=\"${warna(g.warna)}\" style:font-name=\"$f\" style:font-name-asian=\"$f\" style:font-name-complex=\"$f\" " +
            "fo:font-size=\"${pt(u)}\" style:font-size-asian=\"${pt(u)}\" style:font-size-complex=\"${pt(u)}\" " +
            "fo:font-weight=\"$b\" style:font-weight-asian=\"$b\" style:font-weight-complex=\"$b\" " +
            "fo:font-style=\"$m\" style:font-style-asian=\"$m\" style:font-style-complex=\"$m\" " +
            (if (g.garisBawah) "style:text-underline-style=\"solid\" style:text-underline-width=\"auto\" style:text-underline-color=\"font-color\" " else "style:text-underline-style=\"none\" ") +
            (if (g.coret) "style:text-line-through-style=\"solid\" style:text-line-through-type=\"single\" " else "") +
            (if (g.geser > 0) "style:text-position=\"super 58%\" " else if (g.geser < 0) "style:text-position=\"sub 58%\" " else "") +
            (if (rapat != 0f) "fo:letter-spacing=\"${pt(rapat)}\" " else "") +
            (if (g.sorot != null) "fo:background-color=\"${warna(g.sorot)}\" " else "") + "/>"
    }

    private fun teks(s: String) {
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c == '\t' -> o.append("<text:tab/>")
                c == NOMOR -> o.append("<text:page-number text:select-page=\"current\">1</text:page-number>")
                c == ' ' && (i == 0 || i == s.lastIndex || s[i + 1] == ' ') -> {
                    var n = 1
                    while (i + n < s.length && s[i + n] == ' ') n++
                    o.append(if (n == 1) "<text:s/>" else "<text:s text:c=\"$n\"/>")
                    i += n - 1
                }
                c == '&' -> o.append("&amp;")
                c == '<' -> o.append("&lt;")
                c == '>' -> o.append("&gt;")
                c.isHighSurrogate() -> if (i + 1 < s.length && s[i + 1].isLowSurrogate()) o.append(c).append(s[++i])
                c.isLowSurrogate() || c < ' ' || c == '\uFFFE' || c == '\uFFFF' -> {}
                else -> o.append(c)
            }
            i++
        }
    }

    // ---- Tabel dan kolom

    private fun tabel(t: Tabel, kiri: Float, jarak: Float) {
        val k = t.kotak
        val nama = "Tabel${++nomorTabel}"
        val st = gaya(
            "table", "Ta",
            "<style:table-properties style:width=\"${pt(t.kolom.sum())}\" table:align=\"left\" fo:margin-left=\"${pt(k.x0 - kiri)}\" fo:margin-top=\"${pt(jarak)}\" " +
                "fo:margin-bottom=\"0pt\" table:border-model=\"collapsing\" style:may-break-between-rows=\"true\"/>",
        )
        o.append("<table:table table:name=\"$nama\" table:style-name=\"$st\">")
        for (w in t.kolom) {
            val sk = gaya("table-column", "Ko", "<style:table-column-properties style:column-width=\"${pt(w)}\"/>")
            o.append("<table:table-column table:style-name=\"$sk\"/>")
        }
        val di = HashMap<Int, Sel>()
        for (s in t.sel) for (r in s.r until s.r + s.rs) for (c in s.c until s.c + s.cs) di[r * 1000 + c] = s
        for (r in t.baris.indices) {
            val sb = gaya("table-row", "Ba", "<style:table-row-properties style:min-row-height=\"${pt(t.baris[r])}\" fo:keep-together=\"auto\"/>")
            o.append("<table:table-row table:style-name=\"$sb\">")
            for (c in t.kolom.indices) {
                val s = di[r * 1000 + c]
                if (s == null) {
                    o.append("<table:table-cell office:value-type=\"string\"><text:p/></table:table-cell>")
                    continue
                }
                if (s.r != r || s.c != c) {
                    o.append("<table:covered-table-cell/>")
                    continue
                }
                val sisi = listOf("top", "right", "bottom", "left").zip(s.tepi).joinToString(" ") { (n, g) ->
                    "fo:border-$n=\"" + (if (g == null) "none" else "${pt(min(g.lebar, g.tinggi).coerceIn(0.25f, 6f))} solid ${warna(g.warna)}") + "\""
                }
                val bt = t.bantalan
                val ss = gaya(
                    "table-cell", "Se",
                    "<style:table-cell-properties fo:padding-left=\"${pt(bt)}\" fo:padding-right=\"${pt(bt)}\" fo:padding-top=\"0pt\" fo:padding-bottom=\"0pt\" $sisi" +
                        (if (s.latar != null) " fo:background-color=\"${warna(s.latar)}\"" else "") +
                        " style:vertical-align=\"${when (s.tegak) { 'm' -> "middle"; 'b' -> "bottom"; else -> "top" }}\"/>",
                )
                o.append("<table:table-cell table:style-name=\"$ss\" office:value-type=\"string\"")
                if (s.cs > 1) o.append(" table:number-columns-spanned=\"${s.cs}\"")
                if (s.rs > 1) o.append(" table:number-rows-spanned=\"${s.rs}\"")
                o.append(">")
                if (s.blok.isEmpty()) sela(min(6f, s.kotak.tinggi), null, "") else {
                    val y = if (s.tegak == 't') s.kotak.y0 else s.blok.minOf { it.kotak.y0 }
                    val baris = s.blok.sumOf { (it as? Paragraf)?.baris ?: 2 }
                    aliran(s.blok, s.kotak.x0 + bt, s.kotak.x1 - bt, y, null, "", max(4f, s.kotak.tinggi / baris))
                    if (s.blok.last() is Tabel) sela(1f, null, "")
                }
                o.append("</table:table-cell>")
            }
            o.append("</table:table-row>")
        }
        o.append("</table:table>")
    }

    private fun berkolom(b: Berkolom, kiri: Float, kanan: Float) {
        val lajur = b.kolom.map { it.first }
        val jeda = lajur.zipWithNext { p, q -> max(0f, q.x0 - p.x1) }
        val kolom = lajur.indices.joinToString("") { n ->
            val s = if (n > 0) jeda[n - 1] / 2 else 0f
            val e = if (n < jeda.size) jeda[n] / 2 else 0f
            "<style:column style:rel-width=\"${((lajur[n].lebar + s + e) * 20).roundToInt()}*\" fo:start-indent=\"${pt(s)}\" fo:end-indent=\"${pt(e)}\"/>"
        }
        val s = gaya(
            "section", "Kl",
            "<style:section-properties fo:margin-left=\"${pt(b.kotak.x0 - kiri)}\" fo:margin-right=\"${pt(kanan - b.kotak.x1)}\" text:dont-balance-text-columns=\"true\" style:editable=\"false\">" +
                "<style:columns fo:column-count=\"${lajur.size}\">$kolom</style:columns></style:section-properties>",
        )
        o.append("<text:section text:style-name=\"$s\" text:name=\"Kolom${++nomorTabel}\">")
        for ((n, k) in b.kolom.withIndex()) {
            val awal = if (n > 0) Awal(null, " fo:break-before=\"column\"") else null
            if (awal != null && k.second.firstOrNull() !is Paragraf) {
                sela(1f, awal, "")
                aliran(k.second, k.first.x0, k.first.x1, b.kotak.y0 + 1, null, "")
            } else aliran(k.second, k.first.x0, k.first.x1, b.kotak.y0, awal, "")
        }
        o.append("</text:section>")
    }

    // ---- Gambar

    private fun deret(f: List<Foto>, kiri: Float, kanan: Float, jarak: Float, a: Awal?, isi: String) {
        val x0 = f[0].kotak.x0
        val tab = f.zipWithNext().filter { (a, b) -> b.kotak.x0 - a.kotak.x1 > 1.5f }.joinToString("") { (_, b) -> "<style:tab-stop style:position=\"${pt(b.kotak.x0 - x0)}\"/>" }
        val p = gaya(
            "paragraph", "P",
            "<style:paragraph-properties fo:margin-left=\"${pt(x0 - kiri)}\" fo:margin-right=\"${pt(min(0f, kanan - f.last().kotak.x1 - 4))}\" fo:margin-top=\"${pt(jarak)}\" fo:margin-bottom=\"0pt\"${a?.sifat ?: ""}>" +
                (if (tab.isEmpty()) "" else "<style:tab-stops>$tab</style:tab-stops>") + "</style:paragraph-properties><style:text-properties fo:font-size=\"1pt\"/>",
            indukGaya(null, a),
        )
        o.append("<text:p text:style-name=\"$p\">$isi")
        val dasar = f.maxOf { it.kotak.y1 }
        for ((i, g) in f.withIndex()) {
            // Tab hanya dipakai bila jedanya nyata, supaya posisi tab berikutnya tidak terlewati.
            if (i > 0 && g.kotak.x0 - f[i - 1].kotak.x1 > 1.5f) o.append("<text:tab/>")
            val s = gaya(
                "graphic", "Ga",
                "<style:graphic-properties fo:margin=\"0pt\" fo:padding=\"0pt\" fo:border=\"none\" style:vertical-pos=\"${if (dasar - g.kotak.y1 > 2) "from-top" else "top"}\" style:vertical-rel=\"baseline\"/>",
                " style:parent-style-name=\"Graphics\"",
            )
            bingkai(g, s, "as-char", if (dasar - g.kotak.y1 > 2) " svg:y=\"${pt(g.kotak.y0 - dasar)}\"" else "")
        }
        o.append("</text:p>")
    }

    private fun mengambang(g: Foto, nama: String): String {
        val lama = o
        val b = StringBuilder()
        o = b
        val s = gaya(
            "graphic", "Ga",
            "<style:graphic-properties fo:margin=\"0pt\" fo:padding=\"0pt\" fo:border=\"none\" style:wrap=\"run-through\" style:number-wrapped-paragraphs=\"no-limit\" " +
                "style:run-through=\"background\" style:vertical-pos=\"from-top\" style:vertical-rel=\"page\" style:horizontal-pos=\"from-left\" style:horizontal-rel=\"page\" style:flow-with-text=\"false\"/>",
            " style:parent-style-name=\"Graphics\"",
        )
        bingkai(g, s, "char", " svg:x=\"${pt(g.kotak.x0)}\" svg:y=\"${pt(g.kotak.y0)}\"", nama)
        o = lama
        return b.toString()
    }

    private fun bingkai(g: Foto, gaya: String, jangkar: String, letak: String, nama: String = "Gambar") {
        gambar += g.berkas
        o.append(
            "<draw:frame draw:style-name=\"$gaya\" draw:name=\"$nama${++nomorTabel}\" text:anchor-type=\"$jangkar\"$letak svg:width=\"${pt(g.kotak.lebar)}\" svg:height=\"${pt(g.kotak.tinggi)}\" draw:z-index=\"0\">" +
                "<draw:image xlink:href=\"Pictures/${g.berkas}\" xlink:type=\"simple\" xlink:show=\"embed\" xlink:actuate=\"onLoad\"/></draw:frame>",
        )
    }

    // ---- Paket

    fun selesai(tujuan: OutputStream) {
        (o as java.io.Writer).close()
        val kepalaKaki = LinkedHashMap<String, String>()
        for ((i, n) in induk) {
            fun tulis(b: List<Blok>, y: Float): String {
                val s = StringBuilder()
                val lama = o
                o = s
                aliran(b, i.kiri, i.kanan, y, null, "")
                o = lama
                return s.toString()
            }
            kepalaKaki["$n-kepala"] = if (i.kepala.isEmpty()) "" else tulis(i.kepala, i.kepala.minOf { it.kotak.y0 })
            kepalaKaki["$n-kaki"] = if (i.kaki.isEmpty()) "" else tulis(i.kaki, i.kaki.minOf { it.kotak.y0 })
        }
        ZipOutputStream(tujuan.buffered()).use { z ->
            val mime = "application/vnd.oasis.opendocument.text".toByteArray()
            z.putNextEntry(ZipEntry("mimetype").apply {
                method = ZipEntry.STORED
                size = mime.size.toLong()
                compressedSize = size
                crc = CRC32().apply { update(mime) }.value
            })
            z.write(mime)
            z.closeEntry()
            fun berkas(nama: String, isi: String) {
                z.putNextEntry(ZipEntry(nama))
                z.write(isi.toByteArray())
                z.closeEntry()
            }
            berkas("settings.xml", "$XML<office:document-settings $NS office:version=\"1.3\"><office:settings><config:config-item-set config:name=\"ooo:configuration-settings\">" +
                "<config:config-item config:name=\"TabsRelativeToIndent\" config:type=\"boolean\">true</config:config-item>" +
                "<config:config-item config:name=\"AddParaTableSpacing\" config:type=\"boolean\">true</config:config-item>" +
                "<config:config-item config:name=\"AddParaTableSpacingAtStart\" config:type=\"boolean\">true</config:config-item>" +
                "<config:config-item config:name=\"AddExternalLeading\" config:type=\"boolean\">false</config:config-item>" +
                "</config:config-item-set></office:settings></office:document-settings>")
            berkas("styles.xml", gayaDokumen(kepalaKaki))
            z.putNextEntry(ZipEntry("content.xml"))
            z.write("$XML<office:document-content $NS office:version=\"1.3\">${fonDokumen()}<office:automatic-styles>".toByteArray())
            z.write(gayaOtomatis().toByteArray())
            z.write("</office:automatic-styles><office:body><office:text>".toByteArray())
            naskah.inputStream().use { it.copyTo(z, 1 shl 16) }
            z.write("</office:text></office:body></office:document-content>".toByteArray())
            z.closeEntry()
            for (g in gambar) {
                z.putNextEntry(ZipEntry("Pictures/$g"))
                File(folder, g).inputStream().use { it.copyTo(z, 1 shl 16) }
                z.closeEntry()
            }
            berkas("META-INF/manifest.xml", "$XML<manifest:manifest xmlns:manifest=\"urn:oasis:names:tc:opendocument:xmlns:manifest:1.0\" manifest:version=\"1.3\">" +
                "<manifest:file-entry manifest:full-path=\"/\" manifest:media-type=\"application/vnd.oasis.opendocument.text\"/>" +
                listOf("content.xml", "styles.xml", "settings.xml").joinToString("") { "<manifest:file-entry manifest:full-path=\"$it\" manifest:media-type=\"text/xml\"/>" } +
                gambar.joinToString("") { "<manifest:file-entry manifest:full-path=\"Pictures/$it\" manifest:media-type=\"image/${if (it.endsWith("jpg")) "jpeg" else "png"}\"/>" } +
                "</manifest:manifest>")
        }
        naskah.delete()
    }

    private fun gayaOtomatis() = gaya.entries.joinToString("") { (k, n) ->
        val (jenis, atribut, isi) = k.split("|", limit = 3)
        "<style:style style:name=\"$n\" style:family=\"$jenis\"$atribut>$isi</style:style>"
    }

    private fun fonDokumen(): String {
        fon.putIfAbsent(fonIsi, 'n')
        return fon.entries.joinToString("", "<office:font-face-decls>", "</office:font-face-decls>") { (n, j) ->
            val f = aman(n)
            val umum = when (j) { 'm' -> "modern"; 's' -> "roman"; else -> "swiss" }
            "<style:font-face style:name=\"$f\" svg:font-family=\"&apos;$f&apos;\" style:font-family-generic=\"$umum\" style:font-pitch=\"${if (j == 'm') "fixed" else "variable"}\"/>"
        }
    }

    private fun gayaDokumen(kepalaKaki: Map<String, String>): String {
        val u = pt(ukuranIsi)
        val f = aman(fonIsi)
        val b = StringBuilder(XML)
        b.append("<office:document-styles $NS office:version=\"1.3\">${fonDokumen()}<office:styles>")
        b.append("<style:default-style style:family=\"paragraph\"><style:paragraph-properties style:tab-stop-distance=\"36pt\" fo:orphans=\"0\" fo:widows=\"0\"/>")
        b.append("<style:text-properties style:font-name=\"$f\" fo:font-size=\"$u\" style:font-size-asian=\"$u\" style:font-size-complex=\"$u\" style:letter-kerning=\"true\" fo:language=\"id\" fo:country=\"ID\" fo:hyphenate=\"false\"/></style:default-style>")
        b.append("<style:style style:name=\"Standard\" style:family=\"paragraph\" style:class=\"text\"/>")
        for (n in 1..3) {
            b.append("<style:style style:name=\"Heading_20_$n\" style:display-name=\"Heading $n\" style:family=\"paragraph\" style:parent-style-name=\"Standard\" style:next-style-name=\"Standard\" style:default-outline-level=\"$n\" style:class=\"text\">")
            b.append("<style:text-properties fo:font-size=\"${pt(ukuranIsi * (1.9f - 0.3f * n))}\" fo:font-weight=\"bold\"/></style:style>")
        }
        b.append("<style:style style:name=\"Graphics\" style:family=\"graphic\"/>")
        b.append("</office:styles><office:automatic-styles>")
        for ((i, n) in induk) {
            fun tinggi(x: List<Blok>) = if (x.isEmpty()) 0f else x.maxOf { it.kotak.y1 } - x.minOf { it.kotak.y0 }
            val ya = if (i.kepala.isEmpty()) i.atas else i.kepala.minOf { it.kotak.y0 }
            val yb = if (i.kaki.isEmpty()) i.bawah else i.kaki.maxOf { it.kotak.y1 }
            b.append("<style:page-layout style:name=\"$n-l\"><style:page-layout-properties fo:page-width=\"${pt(i.lebar)}\" fo:page-height=\"${pt(i.tinggi)}\" ")
            b.append("style:print-orientation=\"${if (i.lebar > i.tinggi) "landscape" else "portrait"}\" fo:margin-top=\"${pt(max(0f, ya))}\" fo:margin-bottom=\"${pt(max(0f, i.tinggi - yb))}\" ")
            b.append("fo:margin-left=\"${pt(i.kiri)}\" fo:margin-right=\"${pt(i.lebar - i.kanan)}\"/>")
            b.append("<style:header-style>")
            if (i.kepala.isNotEmpty()) {
                val t = tinggi(i.kepala)
                b.append("<style:header-footer-properties fo:min-height=\"${pt(max(t, i.atas - ya))}\" fo:margin-bottom=\"${pt(max(0f, i.atas - ya - t))}\" style:dynamic-spacing=\"false\"/>")
            }
            b.append("</style:header-style><style:footer-style>")
            if (i.kaki.isNotEmpty()) {
                val t = tinggi(i.kaki)
                b.append("<style:header-footer-properties fo:min-height=\"${pt(max(t, yb - i.bawah))}\" fo:margin-top=\"${pt(max(0f, yb - i.bawah - t))}\" style:dynamic-spacing=\"false\"/>")
            }
            b.append("</style:footer-style></style:page-layout>")
        }
        b.append(gayaOtomatis())
        b.append("</office:automatic-styles><office:master-styles>")
        for ((_, n) in induk) {
            b.append("<style:master-page style:name=\"$n\" style:page-layout-name=\"$n-l\">")
            kepalaKaki["$n-kepala"]?.takeIf { it.isNotEmpty() }?.let { b.append("<style:header>$it</style:header>") }
            kepalaKaki["$n-kaki"]?.takeIf { it.isNotEmpty() }?.let { b.append("<style:footer>$it</style:footer>") }
            b.append("</style:master-page>")
        }
        return b.append("</office:master-styles></office:document-styles>").toString()
    }

    companion object {
        /** Penanda nomor halaman di dalam teks kepala atau kaki. */
        const val NOMOR = '\u0001'
        private const val XML = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
        private val NS = listOf(
            "office" to "office:1.0", "style" to "style:1.0", "text" to "text:1.0", "table" to "table:1.0", "draw" to "drawing:1.0",
            "fo" to "xsl-fo-compatible:1.0", "svg" to "svg-compatible:1.0", "config" to "config:1.0",
        ).joinToString(" ") { (a, b) -> "xmlns:$a=\"urn:oasis:names:tc:opendocument:xmlns:$b\"" } + " xmlns:xlink=\"http://www.w3.org/1999/xlink\""

        internal const val KEPALA_XML = XML
        internal val RUANG = NS

        fun pt(v: Float): String = "${(v * 100).roundToInt() / 100f}pt"
        fun warna(w: Int): String = "#" + (w and 0xFFFFFF).toString(16).padStart(6, '0')
        fun aman(s: String): String = buildString {
            for ((i, c) in s.withIndex()) when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                '\uFFFE', '\uFFFF' -> {}
                else -> when {
                    c.isHighSurrogate() -> if (s.getOrNull(i + 1)?.isLowSurrogate() == true) append(c)
                    c.isLowSurrogate() -> if (s.getOrNull(i - 1)?.isHighSurrogate() == true) append(c)
                    c >= ' ' -> append(c)
                }
            }
        }
    }
}
