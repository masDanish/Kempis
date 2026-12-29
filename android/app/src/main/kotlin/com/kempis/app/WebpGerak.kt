package com.kempis.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import java.io.ByteArrayOutputStream
import java.io.File

/** FFmpeg belum bisa membaca WebP bergerak, jadi bingkainya diurai sendiri menjadi deretan PNG. */
object WebpGerak {
    /** [daftar] berisi urutan bingkai untuk FFmpeg; [lama] dan [jedaAkhir] dalam detik. */
    class Gerak(val daftar: File, val lama: Double, val jedaAkhir: Double)

    private class Bagian(val nama: String, val awal: Int, val panjang: Int)

    private class Isi(val d: ByteArray) {
        fun angka(i: Int, bita: Int) = (0 until bita).fold(0) { s, j -> s or ((d[i + j].toInt() and 255) shl (8 * j)) }

        fun kata(i: Int) = String(d, i, 4, Charsets.ISO_8859_1)

        fun bagian(dari: Int, sampai: Int): List<Bagian> {
            val r = ArrayList<Bagian>()
            var i = dari
            while (i + 8 <= sampai) {
                val p = angka(i + 4, 4)
                if (p < 0) break
                r += Bagian(kata(i), i + 8, minOf(p, sampai - i - 8))
                if (p > sampai - i - 8) break
                i += 8 + p + (p and 1)
            }
            return r
        }
    }

    /** null berarti gambarnya diam. */
    fun urai(k: Kerja, asal: File): Gerak? {
        val w = Isi(asal.readBytes())
        if (w.d.size < 30 || w.kata(0) != "RIFF" || w.kata(8) != "WEBP") return null
        val semua = w.bagian(12, w.d.size)
        val x = semua.firstOrNull { it.nama == "VP8X" && it.panjang >= 10 } ?: return null
        val bingkai = semua.filter { it.nama == "ANMF" && it.panjang > 24 }
        if (bingkai.size < 2) return null
        val gambar = Bitmap.createBitmap(w.angka(x.awal + 4, 3) + 1, w.angka(x.awal + 7, 3) + 1, Bitmap.Config.ARGB_8888)
        val kanvas = Canvas(gambar)
        val hapus = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
        val folder = File(k.folder, "bingkai").apply { mkdirs() }
        val daftar = StringBuilder("ffconcat version 1.0\n")
        var lama = 0.0
        var jeda = 0.0
        for ((i, b) in bingkai.withIndex()) {
            k.cekBatal()
            val kiri = w.angka(b.awal, 3) * 2
            val atas = w.angka(b.awal + 3, 3) * 2
            val lebar = w.angka(b.awal + 6, 3) + 1
            val tinggi = w.angka(b.awal + 9, 3) + 1
            val tanda = w.d[b.awal + 15].toInt()
            val kotak = Rect(kiri, atas, kiri + lebar, atas + tinggi)
            if (tanda and 2 != 0) kanvas.drawRect(kotak, hapus)
            satu(w, w.bagian(b.awal + 16, b.awal + b.panjang), lebar, tinggi)?.let {
                kanvas.drawBitmap(it, kiri.toFloat(), atas.toFloat(), null)
                it.recycle()
            }
            val f = File(folder, "$i.png")
            f.outputStream().buffered(1 shl 16).use { (if (k.berkas.ke == "gif") UbahGambar.padat(gambar) else gambar).compress(Bitmap.CompressFormat.PNG, 100, it) }
            // Peramban menganggap jeda di bawah 11 milidetik sebagai salah tulis dan memakai 100.
            jeda = w.angka(b.awal + 12, 3).let { if (it <= 10) 100 else it } / 1000.0
            daftar.append("file '$i.png'\noption framerate 1000\nduration $jeda\n")
            lama += jeda
            if (tanda and 1 != 0) kanvas.drawRect(kotak, hapus)
            k.kemajuan(0.1f + 0.3f * (i + 1) / bingkai.size)
        }
        daftar.append("file '${bingkai.lastIndex}.png'\noption framerate 1000\n")
        gambar.recycle()
        return Gerak(File(folder, "daftar.txt").apply { writeText(daftar.toString()) }, lama, jeda)
    }

    /** Satu bingkai dibungkus menjadi file WebP sendiri supaya bisa dibuka Android. */
    private fun satu(w: Isi, isi: List<Bagian>, lebar: Int, tinggi: Int): Bitmap? {
        val dipakai = isi.filter { it.nama == "ALPH" || it.nama == "VP8 " || it.nama == "VP8L" }
        val o = ByteArrayOutputStream()
        fun angka(v: Int, bita: Int) = repeat(bita) { o.write(v ushr (8 * it) and 255) }
        fun kata(s: String) = o.write(s.toByteArray(Charsets.ISO_8859_1))
        val tembus = dipakai.any { it.nama == "ALPH" }
        kata("RIFF")
        angka(4 + (if (tembus) 18 else 0) + dipakai.sumOf { 8 + it.panjang + (it.panjang and 1) }, 4)
        kata("WEBP")
        if (tembus) {
            kata("VP8X")
            angka(10, 4)
            angka(0x10, 4)
            angka(lebar - 1, 3)
            angka(tinggi - 1, 3)
        }
        for (b in dipakai) {
            kata(b.nama)
            angka(b.panjang, 4)
            o.write(w.d, b.awal, b.panjang)
            if (b.panjang and 1 != 0) o.write(0)
        }
        val d = o.toByteArray()
        return BitmapFactory.decodeByteArray(d, 0, d.size)
    }
}
