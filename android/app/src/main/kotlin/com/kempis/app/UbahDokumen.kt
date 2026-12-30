package com.kempis.app

import com.kempis.app.tabel.BacaOds
import com.kempis.app.tabel.Csv
import com.kempis.app.tabel.TulisXlsx
import com.kempis.app.tabel.Angka
import java.io.File
import java.io.IOException
import kotlin.math.max

/** Ubah format dokumen, tabel, dan salindia lewat mesin LibreOffice. */
object UbahDokumen {
    private const val HTML = "EmbedImages"


    fun jalankan(k: Kerja): List<Hasil> {
        val e = k.berkas.ext
        val ke = k.berkas.ke
        if (e == Kenali.TERKUNCI) throw Galat(kata("Dokumen ini dikunci dengan sandi. Buka kuncinya dulu, lalu coba lagi.", "This document is password-protected. Unlock it first, then try again."))
        k.tahap(kata("Membuka dokumen", "Opening the document"), -1f)
        return when (e) {
            in Format.DATA -> data(k, ke)
            in Format.TABEL -> tabel(k, k.salinan(akhir = 0.02f), ke)
            in Format.SALINDIA -> salindia(k, k.salinan(akhir = 0.02f), ke)
            in Format.LUKISAN -> lukisan(k, k.salinan(akhir = 0.02f), ke)
            in Format.POLOS -> tulisan(k, teksPolos(k), ke)
            "epub" -> tulisan(k, Epub.satukan(k), ke, html = true)
            "html", "htm", "xhtml", "xht" -> tulisan(k, k.salinan("html", akhir = 0.02f), ke, html = true)
            "md", "markdown" -> tulisan(k, k.salinan("md", akhir = 0.02f), ke)
            else -> tulisan(k, k.salinan(akhir = 0.02f), ke)
        }
    }

    private fun mesin(k: Kerja, asal: File, format: String, opsi: String = ""): File {
        val o = k.sementara(".$format")
        k.tahap(kata("Mengubah ke ${format.uppercase()}", "Converting to ${format.uppercase()}"), -1f)
        try {
            Kantor.ubah(k, asal, listOf(Kantor.Keluaran(o, format, opsi)))
        } catch (e: IOException) {
            if (ruangHabis(e)) throw e
            throw Galat(kata("Dokumen ini tidak bisa dibuka. Mungkin rusak atau dikunci dengan sandi.", "This document can't be opened. It may be damaged or password-protected."), e)
        }
        k.cekBatal()
        return o
    }

    private fun simpan(k: Kerja, f: File, ke: String, catatan: String = "") = listOf(k.simpan(f, "${k.dasar}.$ke", catatan))

    private fun tulisan(k: Kerja, asal: File, ke: String, html: Boolean = false): List<Hasil> = when (ke) {
        "jpg", "png" -> UbahPdf.gambar(k, mesin(k, asal, "pdf"), ke)
        "html" -> simpan(k, mesin(k, asal, "html", HTML), ke)
        "md" -> k.sementara(".md").let { o ->
            if (k.berkas.ext in Format.POLOS) Markdown.dariTeks(asal, o) else Markdown.tulis(if (asal.extension == "odt") asal else mesin(k, asal, "odt"), o, k::cekBatal)
            simpan(k, o, ke)
        }
        // Halaman web dibuka sebagai dokumen web; lewat ODT dulu supaya gambarnya ikut tersimpan.
        "docx", "doc", "rtf" -> simpan(k, mesin(k, if (html) mesin(k, asal, "odt") else asal, ke), ke)
        else -> simpan(k, mesin(k, asal, ke), ke)
    }

    private fun tabel(k: Kerja, asal: File, ke: String): List<Hasil> = when (ke) {
        "jpg", "png" -> UbahPdf.gambar(k, mesin(k, asal, "pdf"), ke)
        "docx" -> UbahPdf.jalankan(k, mesin(k, asal, "pdf"), ke)
        "html" -> simpan(k, mesin(k, asal, "html", HTML), ke)
        "csv" -> csv(k, asal).let { f ->
            if (f.size == 1) simpan(k, bertanda(k, f[0].second), ke)
            else f.map { (n, b) -> k.simpan(bertanda(k, b), namaAman(n, 80) + ".csv", "${f.size} lembar", k.dasar) }
        }
        "json" -> csv(k, asal).let { f ->
            val o = k.sementara(".json")
            o.bufferedWriter().use { w ->
                if (f.size == 1) Json.dariCsv(f[0].second, w)
                else {
                    w.write("{")
                    for ((i, x) in f.withIndex()) {
                        w.write((if (i > 0) ",\n" else "\n") + org.json.JSONObject.quote(x.first) + ": ")
                        Json.dariCsv(x.second, w)
                    }
                    w.write("}")
                }
            }
            simpan(k, o, ke)
        }
        else -> simpan(k, mesin(k, asal, ke), ke)
    }

    /** Tanda UTF-8 di awal file, supaya Excel membaca huruf khusus dengan benar. */
    private fun bertanda(k: Kerja, f: File) = k.sementara(".csv").also { o ->
        o.outputStream().use { w -> w.write("\uFEFF".toByteArray()); f.inputStream().use { it.copyTo(w) } }
    }

    /** Tiap lembar menjadi satu CSV. Mengembalikan nama lembar dan filenya. */
    private fun csv(k: Kerja, asal: File): List<Pair<String, File>> {
        val ods = mesin(k, asal, "ods")
        k.tahap(kata("Membaca lembar kerja", "Reading the sheets"), -1f)
        val f = ArrayList<Pair<String, File>>()
        var w: java.io.Writer? = null
        try {
            BacaOds.baca(ods, k::cekBatal) { nama ->
                w?.close()
                f += nama to k.sementara(".csv")
                val kini = f.last().second.bufferedWriter()
                w = kini
                fun(b: List<String>) = Csv.tulis(kini, b)
            }
        } finally {
            w?.close()
        }
        ods.delete()
        return f.filter { it.second.length() > 0 }.ifEmpty { throw Galat(kata("Tabel ini kosong.", "This table is empty.")) }
    }

    private fun salindia(k: Kerja, asal: File, ke: String): List<Hasil> = when (ke) {
        "jpg", "png" -> UbahPdf.gambar(k, mesin(k, asal, "pdf"), ke)
        "docx", "txt" -> UbahPdf.jalankan(k, mesin(k, asal, "pdf"), ke)
        else -> simpan(k, mesin(k, asal, ke), ke)
    }

    private fun lukisan(k: Kerja, asal: File, ke: String): List<Hasil> = when (ke) {
        "jpg", "png" -> UbahPdf.gambar(k, mesin(k, asal, "pdf"), ke)
        else -> simpan(k, mesin(k, asal, ke), ke)
    }

    // ---- CSV, TSV, JSON

    private fun data(k: Kerja, ke: String): List<Hasil> {
        val asal = k.salinan(akhir = 0.1f)
        val csv = if (k.berkas.ext == "json") k.sementara(".csv").also { o -> o.outputStream().use { Json.keCsv(asal, it) } } else asal
        when (ke) {
            "csv" -> if (k.berkas.ext == "json") return simpan(k, csv, ke) else {
                val o = k.sementara(".csv")
                val p = pemisah(csv)
                o.bufferedWriter().use { w ->
                    w.write("\uFEFF")
                    csv.inputStream().use { i -> Csv.teks(i).use { r -> Csv.baca(r, p) { b -> k.cekBatal(); Csv.tulis(w, b); true } } }
                }
                return simpan(k, o, ke)
            }
            "json" -> {
                val o = k.sementara(".json")
                o.bufferedWriter().use { Json.dariCsv(csv, it) }
                return simpan(k, o, ke)
            }
            "txt" -> return simpan(k, asal, ke)
        }
        val x = k.sementara(".xlsx")
        val penuh = keXlsx(k, csv, x)
        val catatan = if (penuh) kata("Dipotong di ${TulisXlsx.BARIS_MAKS} baris, batas Excel", "Cut off at ${TulisXlsx.BARIS_MAKS} rows, Excel's limit") else ""
        return if (ke == "xlsx") simpan(k, x, ke, catatan) else tabel(k, x, ke)
    }

    private fun pemisah(f: File): Char {
        if (f.extension == "tsv" || f.extension == "tab") return '\t'
        return f.inputStream().use { i ->
            val c = CharArray(60_000)
            val n = Csv.teks(i).read(c)
            Csv.pemisah(String(c, 0, max(0, n)))
        }
    }

    /** Dibaca dua kali: pertama untuk mengenali kolom angka dan lebarnya, kedua untuk menulis. */
    private fun keXlsx(k: Kerja, csv: File, tujuan: File): Boolean {
        val p = pemisah(csv)
        val angka = ArrayList<Angka>()
        val lebar = ArrayList<Int>()
        var n = 0
        csv.inputStream().use { i ->
            Csv.teks(i).use { r ->
                Csv.baca(r, p) { b ->
                    if (n++ % 2000 == 0) k.cekBatal()
                    for ((c, s) in b.withIndex()) {
                        if (c >= angka.size) { angka += Angka(); lebar += 0 }
                        angka[c].catat(s)
                        if (s.length > lebar[c]) lebar[c] = s.length
                    }
                    n < TulisXlsx.BARIS_MAKS
                }
            }
        }
        if (n == 0) throw Galat(kata("File ini kosong.", "This file is empty."))
        val gaya = angka.mapIndexed { i, a -> a.gaya(angka.filterIndexed { j, _ -> j != i }) }
        var lebih = false
        tujuan.outputStream().use { o ->
            val x = TulisXlsx(o)
            x.mulai(kata("Lembar1", "Sheet1"), lebar)
            var m = 0
            csv.inputStream().use { i ->
                Csv.teks(i).use { r ->
                    Csv.baca(r, p) { b ->
                        if (m >= TulisXlsx.BARIS_MAKS) { lebih = true; return@baca false }
                        // Baris pertama yang seluruhnya kata adalah judul kolom.
                        val kepala = m == 0 && n > 1 && b.all { it.isNotBlank() && Angka.nilai(it, '.') == null }
                        x.baris(b, { gaya.getOrElse(it) { '-' } }, kepala)
                        if (m++ % 2000 == 0) k.kemajuan(0.1f + 0.7f * m / n)
                        true
                    }
                }
            }
            x.selesaiLembar()
            x.selesai()
        }
        return lebih
    }

    /** Disimpan ulang sebagai UTF-8 bertanda, supaya huruf khusus tidak salah baca. */
    private fun teksPolos(k: Kerja): File {
        val asal = k.salinan("txt", akhir = 0.02f)
        val o = k.sementara(".txt")
        o.bufferedWriter().use { w ->
            w.write("\uFEFF")
            asal.inputStream().use { i ->
                Csv.teks(i).use { r ->
                    val b = CharArray(1 shl 16)
                    while (true) {
                        val n = r.read(b)
                        if (n < 0) break
                        for (j in 0 until n) if (b[j] < ' ' && b[j] != '\n' && b[j] != '\r' && b[j] != '\t') b[j] = ' '
                        w.write(b, 0, n)
                    }
                }
            }
        }
        return o
    }
}
