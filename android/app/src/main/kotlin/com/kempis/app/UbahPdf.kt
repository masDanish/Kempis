package com.kempis.app

import android.graphics.Bitmap
import com.kempis.app.pdf.PdfKeOdp
import com.kempis.app.pdf.PdfKeOdt
import com.kempis.app.pdf.PdfKeTabel
import com.kempis.app.pdf.PembacaPdf
import com.kempis.app.tabel.Buku
import java.io.File
import java.io.IOException

object UbahPdf {
    fun jalankan(k: Kerja, pdf: File, ke: String): List<Hasil> = when (ke) {
        "jpg", "png" -> gambar(k, pdf, ke)
        "xlsx", "csv", "xls", "ods" -> tabel(k, pdf, ke)
        "pptx", "ppt", "odp" -> salindia(k, pdf, ke)
        else -> tulisan(k, pdf, ke)
    }

    private fun <T> buka(k: Kerja, pdf: File, isi: (PembacaPdf, File) -> T): T {
        val f = File(k.folder, "pdf").apply { deleteRecursively(); mkdirs() }
        try {
            return PembacaPdf(k.ctx, pdf, f, k::cekBatal).use { isi(it, f) }
        } finally {
            f.deleteRecursively()
        }
    }

    private fun mesin(k: Kerja, asal: File, format: String, opsi: String = ""): File {
        val o = k.sementara(".$format")
        k.tahap(kata("Menulis ${format.uppercase()}", "Writing ${format.uppercase()}"), -1f)
        Kantor.ubah(k, asal, listOf(Kantor.Keluaran(o, format, opsi)))
        k.cekBatal()
        return o
    }

    private fun tulisan(k: Kerja, pdf: File, ke: String): List<Hasil> {
        val odt = k.sementara(".odt")
        k.tahap(kata("Membaca halaman", "Reading the pages"), 0.03f)
        var gambarSaja = false
        buka(k, pdf) { p, f ->
            var huruf = 0
            PdfKeOdt(p.dok, p, f) { v -> k.cekBatal(); k.kemajuan(0.03f + 0.82f * v) }.apply {
                catat = { i, e -> android.util.Log.w("Kempis", "Halaman ${i + 1} disimpan sebagai gambar", e) }
                terbaca = { huruf += it }
            }.let { m -> odt.outputStream().use(m::tulis) }
            gambarSaja = huruf < 20
        }
        k.cekBatal()
        if (gambarSaja && ke == "txt") throw Galat(kata("PDF ini hasil pindaian, jadi tidak ada teks yang bisa diambil.", "This PDF is a scan, so it has no text to extract."))
        val catatan = if (gambarSaja) kata("PDF hasil pindaian, isinya tetap berupa gambar", "Scanned PDF, its pages stay as images") else ""
        val o = when (ke) {
            "odt" -> odt
            "md" -> k.sementara(".md").also { Markdown.tulis(odt, it, k::cekBatal) }
            else -> mesin(k, odt, ke, if (ke == "html") "EmbedImages" else "")
        }
        return listOf(k.simpan(o, "${k.dasar}.$ke", catatan))
    }

    private fun tabel(k: Kerja, pdf: File, ke: String): List<Hasil> {
        k.tahap(kata("Mencari tabel", "Looking for tables"), 0.03f)
        val buku: Buku = buka(k, pdf) { p, f -> PdfKeTabel(p.dok, p, f) { v -> k.cekBatal(); k.kemajuan(0.03f + 0.85f * v) }.baca() }
        if (buku.kosong) throw Galat(kata("PDF ini tidak berisi teks yang bisa dijadikan tabel.", "This PDF has no text that can be turned into a table."))
        val o = k.sementara(if (ke == "csv") ".csv" else ".xlsx")
        o.outputStream().use { if (ke == "csv") buku.keCsv(it) else buku.keXlsx(it) }
        return listOf(k.simpan(if (ke == "csv" || ke == "xlsx") o else mesin(k, o, ke), "${k.dasar}.$ke"))
    }

    private fun salindia(k: Kerja, pdf: File, ke: String): List<Hasil> {
        val odp = k.sementara(".odp")
        k.tahap(kata("Membaca halaman", "Reading the pages"), 0.03f)
        buka(k, pdf) { p, f -> odp.outputStream().use { o -> PdfKeOdp(p.dok, p, f) { v -> k.cekBatal(); k.kemajuan(0.03f + 0.85f * v) }.tulis(o) } }
        return listOf(k.simpan(if (ke == "odp") odp else mesin(k, odp, ke), "${k.dasar}.$ke"))
    }

    /** Tiap halaman menjadi satu gambar 200 titik per inci. */
    fun gambar(k: Kerja, pdf: File, ke: String): List<Hasil> {
        k.tahap(kata("Menggambar halaman", "Drawing the pages"), 0.05f)
        return buka(k, pdf) { p, _ ->
            val n = p.dok.numberOfPages
            val digit = n.toString().length
            (0 until n).map { i ->
                k.cekBatal()
                val b = p.halaman(i, 200f / 72f)
                val f = k.sementara(".$ke")
                f.outputStream().buffered(1 shl 16).use {
                    if (!b.compress(if (ke == "png") Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 93, it)) throw IOException("Gambar gagal disimpan")
                }
                b.recycle()
                k.kemajuan(0.05f + 0.92f * (i + 1) / n)
                val nama = if (n == 1) "${k.dasar}.$ke" else "${k.dasar} ${(i + 1).toString().padStart(digit, '0')}.$ke"
                k.simpan(f, nama, if (n == 1) "" else kata("$n halaman", "$n pages"), if (n == 1) "" else k.dasar, 0f, 0f).also { f.delete() }
            }
        }
    }
}
