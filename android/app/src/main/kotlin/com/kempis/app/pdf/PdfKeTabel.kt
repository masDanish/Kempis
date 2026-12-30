package com.kempis.app.pdf

import com.kempis.app.kata
import com.kempis.app.tabel.Buku
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.File
import kotlin.math.abs

/**
 * PDF menjadi lembar kerja. Tabel yang bersambung ke halaman berikutnya disatukan lagi,
 * dan judul kolom yang berulang di tiap halaman hanya ditulis sekali.
 */
class PdfKeTabel(
    private val dok: PDDocument, private val perupa: Perupa, private val folder: File, private val lapor: (Float) -> Unit,
) {
    private var kolomAkhir: List<Float>? = null
    private var kepalaAkhir: List<String>? = null
    /** Batas kolom tabel terlebar di lembar ini, tempat baris jumlah di bawahnya ikut disejajarkan. */
    private var kisi: List<Float>? = null

    fun baca(): Buku {
        val buku = Buku()
        var lembar: Buku.Lembar? = null
        PdfKeOdt(dok, perupa, folder, lapor).susun({}) { h, _, _ ->
            val blok = ratakan(h.blok)
            val pertama = blok.indexOfFirst { it is Tabel }
            // Hanya disambung bila tabelnya langsung berlanjut di awal halaman.
            val sambungan = lembar != null && pertama in 0..1 && kolomAkhir?.let { sama(it, batas(blok[pertama] as Tabel)) } == true
            if (!sambungan) {
                lembar = buku.lembar("${kata("Halaman", "Page")} ${h.nomor + 1}")
                kepalaAkhir = null
                kisi = null
            }
            kolomAkhir = null
            for ((i, b) in blok.withIndex()) {
                if (sambungan && i < pertama) continue
                when (b) {
                    is Tabel -> tabel(lembar!!, b, sambungan && i == pertama)
                    is Paragraf -> {
                        val t = b.teks.trim()
                        if (t.isNotEmpty()) {
                            lembar!!.tambah(t.split('\t').map { it.trim() })
                            kolomAkhir = null
                        }
                    }
                    else -> {}
                }
            }
            if (lembar!!.baris.isEmpty() && buku.lembar.size > 1) {
                buku.lembar.removeAt(buku.lembar.lastIndex)
                lembar = buku.lembar.last()
            }
        }
        if (buku.lembar.all { it.baris.isEmpty() }) buku.kosong = true
        return buku
    }

    /** Kotak tunggal dan tabel yang hanya dipakai menata letak dibuka menjadi isinya. */
    private fun ratakan(b: List<Blok>): List<Blok> = b.flatMap {
        when {
            it is Berkolom -> it.kolom.flatMap { k -> ratakan(k.second) }
            it is Tabel && (it.sel.size == 1 || it.sel.any { s -> s.blok.any { x -> x is Tabel || x is Berkolom } } || it.baris.size == 1 && it.sel.any { s -> s.blok.size > 2 }) ->
                it.sel.sortedWith(compareBy({ s -> s.r }, { s -> s.c })).flatMap { s -> ratakan(s.blok) }
            else -> listOf(it)
        }
    }

    private fun batas(t: Tabel) = t.kolom.runningFold(t.kotak.x0) { a, w -> a + w }

    private fun sama(a: List<Float>, b: List<Float>) = a.size == b.size && a.zip(b).all { (x, y) -> abs(x - y) < 7 }

    private fun tabel(l: Buku.Lembar, t: Tabel, sambungan: Boolean) {
        val x = batas(t)
        val nBaris = t.baris.size
        val nKolom = t.kolom.size
        // Tabel yang terbelah karena garisnya putus tetap ditulis tanpa baris kosong di tengahnya.
        val lanjut = sambungan || kolomAkhir?.let { sama(it, x) } == true
        val tempat = if (lanjut) null else sejajarkan(t, x)
        if (!lanjut && tempat == null && l.baris.isNotEmpty()) l.tambah(emptyList())
        val awal = l.baris.size
        val isi = Array(nBaris) { arrayOfNulls<String>(nKolom) }
        for (s in t.sel) isi[s.r][s.c] = teks(s.blok)
        val kepala = isi[0].map { it.orEmpty() }
        val lewati = if (sambungan && kepala == kepalaAkhir) 1 else 0
        if (!lanjut && tempat == null) kepalaAkhir = kepala
        for (r in lewati until nBaris) {
            val b = isi[r].map { it.orEmpty() }
            if (tempat != null) l.tambah(List(tempat.max() + 1) { c -> tempat.indexOf(c).let { if (it < 0) "" else b[it] } })
            else l.tambah(b, r == 0 && !lanjut && nBaris > 1)
        }
        if (tempat == null) {
            for (s in t.sel) if (s.cs > 1 && s.r >= lewati) l.gabung += intArrayOf(awal + s.r - lewati, s.c, awal + s.r - lewati + s.rs - 1, s.c + s.cs - 1)
            if (nKolom >= (kisi?.size ?: 0) - 1) kisi = x
            kolomAkhir = x
        }
    }

    /** Tabel kecil di bawah tabel utama, misalnya "Subtotal", ditaruh di kolom yang sejajar dengannya. */
    private fun sejajarkan(t: Tabel, x: List<Float>): List<Int>? {
        val k = kisi ?: return null
        if (kolomAkhir == null || t.kolom.size >= k.size - 1 || t.sel.any { it.cs > 1 || it.rs > 1 }) return null
        val h = (0 until t.kolom.size).map { c ->
            val isi = t.sel.filter { it.c == c && it.blok.isNotEmpty() }.flatMap { s -> s.blok.map { it.kotak } }
            val tengah = if (isi.isEmpty()) (x[c] + x[c + 1]) / 2 else isi.map { it.tengahX }.average().toFloat()
            (0 until k.size - 1).firstOrNull { tengah in k[it]..k[it + 1] } ?: return null
        }
        return h.takeIf { it.zipWithNext().all { (a, b) -> b > a } }
    }

    private fun teks(b: List<Blok>): String = b.mapNotNull {
        when (it) {
            is Paragraf -> it.teks.replace('\t', ' ').trim()
            is Tabel -> it.sel.joinToString(" ") { s -> teks(s.blok) }.trim()
            else -> null
        }
    }.filter { it.isNotEmpty() }.joinToString("\n")
}
