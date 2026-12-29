package com.kempis.app.pdf

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import kotlin.math.max
import kotlin.math.min

/** Kotak dalam satuan titik (1/72 inci), y dihitung dari atas halaman. */
open class Kotak(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val warna: Int = 0) {
    val lebar get() = x1 - x0
    val tinggi get() = y1 - y0
    val tengahX get() = (x0 + x1) / 2
    val tengahY get() = (y0 + y1) / 2
    val luas get() = max(0f, lebar) * max(0f, tinggi)

    /** Tepi khayal dari kotak berwarna, dipakai mengenali tabel tetapi tidak digambar. */
    val semu get() = warna == SEMU

    fun gabung(o: Kotak) = Kotak(min(x0, o.x0), min(y0, o.y0), max(x1, o.x1), max(y1, o.y1), warna)
    fun lebarkan(d: Float) = Kotak(x0 - d, y0 - d, x1 + d, y1 + d, warna)
    fun jepit(o: Kotak) = Kotak(x0.coerceIn(o.x0, o.x1), y0.coerceIn(o.y0, o.y1), x1.coerceIn(o.x0, o.x1), y1.coerceIn(o.y0, o.y1), warna)
    fun beririsan(o: Kotak, sela: Float = 0f) =
        x0 <= o.x1 + sela && o.x0 <= x1 + sela && y0 <= o.y1 + sela && o.y0 <= y1 + sela
    fun memuat(x: Float, y: Float, sela: Float = 0f) = x >= x0 - sela && x <= x1 + sela && y >= y0 - sela && y <= y1 + sela
    fun memuat(o: Kotak, sela: Float = 0f) = o.x0 >= x0 - sela && o.x1 <= x1 + sela && o.y0 >= y0 - sela && o.y1 <= y1 + sela
    fun luasIrisan(o: Kotak) = max(0f, min(x1, o.x1) - max(x0, o.x0)) * max(0f, min(y1, o.y1) - max(y0, o.y0))

    companion object {
        const val SEMU = -1
    }
}

fun Iterable<Kotak>.gabungan(): Kotak = reduce { a, b -> a.gabung(b) }

/** Jenis huruf: s = berkait, m = lebar tetap, n = tanpa kait. */
data class Rupa(val keluarga: String, val tebal: Boolean, val miring: Boolean, val jenis: Char)

class Huruf(
    val teks: String, val x: Float, val dasar: Float, val lebar: Float, val ukuran: Float,
    val rupa: Rupa, val warna: Int, val sudut: Int, val tampak: Boolean,
) {
    var garisBawah = false
    var coret = false
    /** 1 = naik (pangkat), -1 = turun. */
    var geser = 0
    var tautan: String? = null
    /** Warna stabilo di belakang huruf. */
    var sorot: Int? = null
    /** Berasal dari huruf khusus matematika. */
    var rumus = false
    val kosong get() = teks.isBlank()
}

/** [tegak] berarti gambar tidak diputar, dicerminkan, atau dipotong, jadi datanya bisa dipakai apa adanya. */
class Citra(val kotak: Kotak, val sumber: Any, val tegak: Boolean)

/** Isi satu halaman PDF sebagaimana digambar, belum disusun. */
class Lembar(val nomor: Int, val lebar: Float, val tinggi: Float) {
    val huruf = ArrayList<Huruf>()
    val garis = ArrayList<Kotak>()
    val isi = ArrayList<Kotak>()
    val bentuk = ArrayList<Kotak>()
    val citra = ArrayList<Citra>()
    val tautan = ArrayList<Pair<Kotak, String>>()
    /** Huruf yang kodenya tidak bisa diterjemahkan menjadi teks. */
    var takTerbaca = 0
    var rusak = false
    /** Sudut putar terhadap halaman asli, untuk halaman yang seluruh teksnya rebah. */
    var putaran = 0

    /** Halaman yang teksnya ditulis rebah diputar supaya tegak dan bisa dibaca sebagai baris biasa. */
    fun tegakkan(): Lembar {
        val hitung = huruf.filter { !it.kosong && it.tampak }.groupingBy { it.sudut }.eachCount()
        val s = hitung.maxByOrNull { it.value }?.key ?: 0
        if (s != 90 && s != 270 || hitung.getValue(s) < 40 || hitung.getValue(s) < 0.6f * hitung.values.sum()) return this
        val h = Lembar(nomor, tinggi, lebar)
        fun k(o: Kotak) = if (s == 90) Kotak(tinggi - o.y1, o.x0, tinggi - o.y0, o.x1, o.warna) else Kotak(o.y0, lebar - o.x1, o.y1, lebar - o.x0, o.warna)
        for (a in huruf) {
            h.huruf += Huruf(
                a.teks, if (s == 90) tinggi - a.dasar else a.dasar, if (s == 90) a.x else lebar - a.x,
                a.lebar, a.ukuran, a.rupa, a.warna, (a.sudut - s + 360) % 360, a.tampak,
            ).apply { rumus = a.rumus }
        }
        garis.mapTo(h.garis, ::k)
        isi.mapTo(h.isi, ::k)
        bentuk.mapTo(h.bentuk, ::k)
        citra.mapTo(h.citra) { Citra(k(it.kotak), it.sumber, false) }
        tautan.mapTo(h.tautan) { (a, b) -> k(a) to b }
        h.takTerbaca = takTerbaca
        h.rusak = rusak
        h.putaran = s
        return h
    }

    /** Kembalikan kotak ke koordinat halaman asli. */
    fun asli(k: Kotak): Kotak = when (putaran) {
        90 -> Kotak(k.y0, lebar - k.x1, k.y1, lebar - k.x0)
        270 -> Kotak(tinggi - k.y1, k.x0, tinggi - k.y0, k.x1)
        else -> k
    }
}

/** Bagian yang bergantung pada Android: menggambar ulang wilayah halaman dan menyalin gambar. */
interface Perupa {
    /**
     * Simpan wilayah halaman sebagai gambar, bila perlu tanpa teksnya, lalu putar searah jarum jam sebesar [putar].
     * Hasilnya nama berkas, atau null bila gagal.
     */
    fun wilayah(halaman: Int, k: Kotak, tanpaTeks: Boolean, putar: Int = 0): String?

    /** Simpan gambar asli dari PDF, tanpa kompres ulang bila memungkinkan. */
    fun gambar(c: Citra, halaman: Int): String?

    fun tulis(data: ByteArray, ekor: String): String
}

/** PNG kecil satu warna, untuk latar yang direntangkan. */
fun pngPolos(warna: Int): ByteArray {
    val o = ByteArrayOutputStream()
    o.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
    fun bagian(nama: String, isi: ByteArray) {
        val d = nama.toByteArray() + isi
        DataOutputStream(o).run {
            writeInt(isi.size)
            write(d)
            writeInt(CRC32().apply { update(d) }.value.toInt())
        }
    }
    bagian("IHDR", byteArrayOf(0, 0, 0, 8, 0, 0, 0, 8, 8, 2, 0, 0, 0))
    val baris = ByteArray(25) { if (it == 0) 0 else (warna shr (16 - (it - 1) % 3 * 8)).toByte() }
    val mentah = ByteArray(25 * 8) { baris[it % 25] }
    val z = Deflater().apply { setInput(mentah); finish() }
    val b = ByteArray(512)
    bagian("IDAT", b.copyOf(z.deflate(b)))
    z.end()
    bagian("IEND", ByteArray(0))
    return o.toByteArray()
}
