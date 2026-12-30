package com.kempis.app.tabel

import com.kempis.app.kata
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.max
import kotlin.math.min

/** Buku kerja sederhana di memori, untuk tabel yang diambil dari dokumen lain. */
class Buku {
    class Lembar(val nama: String) {
        val baris = ArrayList<List<String>>()
        val tebal = HashSet<Int>()
        /** Sel gabungan: baris awal, kolom awal, baris akhir, kolom akhir. */
        val gabung = ArrayList<IntArray>()

        fun tambah(b: List<String>, kepala: Boolean = false) {
            if (kepala) tebal += baris.size
            baris += b
        }
    }

    val lembar = ArrayList<Lembar>()
    var kosong = false

    fun lembar(nama: String) = Lembar(nama).also { lembar += it }

    fun keXlsx(o: OutputStream) {
        val x = TulisXlsx(o)
        for (l in lembar) {
            // Tiap tabel di lembar yang sama bisa berbeda isinya, jadi cara menulis angka ditebak per kolom.
            val angka = HashMap<Int, Angka>()
            for (b in l.baris) for ((c, s) in b.withIndex()) angka.getOrPut(c) { Angka() }.catat(s)
            val gaya = angka.mapValues { (c, a) -> a.gaya(angka.filterKeys { it != c }.values) }
            val lebar = HashMap<Int, Int>()
            for (b in l.baris) if (b.size > 1) for ((c, s) in b.withIndex()) lebar[c] = max(lebar[c] ?: 0, s.lineSequence().maxOf { it.length })
            x.mulai(l.nama, (0..(lebar.keys.maxOrNull() ?: 0)).map { lebar[it] ?: 8 })
            for ((r, b) in l.baris.withIndex()) x.baris(b, { gaya[it] ?: '-' }, r in l.tebal)
            x.selesaiLembar(l.gabung)
        }
        x.selesai()
    }

    fun keCsv(o: OutputStream) {
        val w = o.bufferedWriter()
        w.write("\uFEFF")
        for ((i, l) in lembar.withIndex()) {
            if (i > 0) w.write("\r\n")
            for (b in l.baris) Csv.tulis(w, b)
        }
        w.flush()
    }
}

/** Menulis XLSX baris demi baris, jadi tabel ratusan ribu baris tidak memenuhi memori. */
class TulisXlsx(o: OutputStream) {
    private val z = ZipOutputStream(o.buffered(1 shl 16)).apply { setLevel(6) }
    private val nama = ArrayList<String>()
    private var w: java.io.Writer = z.bufferedWriter()
    private var r = 0

    fun mulai(judul: String, lebar: List<Int>) {
        nama += unik(judul)
        z.putNextEntry(ZipEntry("xl/worksheets/sheet${nama.size}.xml"))
        w = java.io.BufferedWriter(java.io.OutputStreamWriter(z, Charsets.UTF_8), 1 shl 16)
        w.write(XML + "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
        if (lebar.isNotEmpty()) {
            w.write("<cols>")
            for ((i, n) in lebar.withIndex().take(16000)) w.write("<col min=\"${i + 1}\" max=\"${i + 1}\" width=\"${min(60, max(9, n + 2))}\" customWidth=\"1\"/>")
            w.write("</cols>")
        }
        w.write("<sheetData>")
        r = 0
    }

    fun baris(isi: List<String>, gaya: (Int) -> Char, tebal: Boolean = false) {
        r++
        w.write("<row r=\"$r\">")
        for ((c, s) in isi.withIndex()) {
            if (s.isEmpty() || c >= 16384) continue
            val a = kolom(c) + r
            val n = Angka.nilai(s, gaya(c))
            val g = if (tebal) (if ('\n' in s) 3 else 1) else if ('\n' in s) 2 else 0
            if (n != null) w.write("<c r=\"$a\" s=\"$g\"><v>$n</v></c>")
            else {
                w.write("<c r=\"$a\" s=\"$g\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                w.write(aman(if (s.length > 32767) s.substring(0, 32767) else s))
                w.write("</t></is></c>")
            }
        }
        w.write("</row>")
    }

    fun selesaiLembar(gabung: List<IntArray> = emptyList()) {
        w.write("</sheetData>")
        if (gabung.isNotEmpty()) {
            w.write("<mergeCells count=\"${gabung.size}\">")
            for (g in gabung) w.write("<mergeCell ref=\"${kolom(g[1])}${g[0] + 1}:${kolom(g[3])}${g[2] + 1}\"/>")
            w.write("</mergeCells>")
        }
        w.write("</worksheet>")
        w.flush()
        z.closeEntry()
    }

    fun selesai() {
        fun berkas(n: String, t: String) {
            z.putNextEntry(ZipEntry(n))
            z.write((XML + t).toByteArray())
            z.closeEntry()
        }
        val ct = "application/vnd.openxmlformats-officedocument.spreadsheetml"
        val rel = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
        berkas(
            "[Content_Types].xml",
            "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
                "<Override PartName=\"/xl/workbook.xml\" ContentType=\"$ct.sheet.main+xml\"/><Override PartName=\"/xl/styles.xml\" ContentType=\"$ct.styles+xml\"/>" +
                nama.indices.joinToString("") { "<Override PartName=\"/xl/worksheets/sheet${it + 1}.xml\" ContentType=\"$ct.worksheet+xml\"/>" } + "</Types>",
        )
        berkas("_rels/.rels", "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"$rel/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>")
        berkas(
            "xl/workbook.xml",
            "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"$rel\"><sheets>" +
                nama.withIndex().joinToString("") { (i, n) -> "<sheet name=\"${aman(n)}\" sheetId=\"${i + 1}\" r:id=\"rId${i + 1}\"/>" } + "</sheets></workbook>",
        )
        berkas(
            "xl/_rels/workbook.xml.rels",
            "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                nama.indices.joinToString("") { "<Relationship Id=\"rId${it + 1}\" Type=\"$rel/worksheet\" Target=\"worksheets/sheet${it + 1}.xml\"/>" } +
                "<Relationship Id=\"rId${nama.size + 1}\" Type=\"$rel/styles\" Target=\"styles.xml\"/></Relationships>",
        )
        berkas(
            "xl/styles.xml",
            "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts>" +
                "<fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill></fills><borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>" +
                "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs><cellXfs count=\"4\">" +
                "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/><xf numFmtId=\"0\" fontId=\"1\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/>" +
                "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyAlignment=\"1\"><alignment vertical=\"top\" wrapText=\"1\"/></xf>" +
                "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\" applyAlignment=\"1\"><alignment vertical=\"top\" wrapText=\"1\"/></xf></cellXfs></styleSheet>",
        )
        z.close()
    }

    /** Excel menolak nama lembar yang kembar, lebih dari 31 huruf, atau memuat tanda tertentu. */
    private fun unik(s: String): String {
        val a = s.replace(Regex("[\\\\/?*\\[\\]:]"), " ").trim('\'', ' ').ifEmpty { kata("Lembar", "Sheet") }.take(31)
        var h = a
        var i = 2
        while (nama.any { it.equals(h, true) }) h = a.take(27) + " " + i++
        return h
    }

    companion object {
        const val BARIS_MAKS = 1_048_576
        private const val XML = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"

        fun kolom(c: Int): String {
            var n = c + 1
            val b = StringBuilder()
            while (n > 0) {
                b.insert(0, 'A' + (n - 1) % 26)
                n = (n - 1) / 26
            }
            return b.toString()
        }

        fun aman(s: String) = buildString(s.length + 8) {
            for ((i, c) in s.withIndex()) when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\n', '\t' -> append(c)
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
