package com.kempis.app.pdf

data class Gaya(
    val rupa: Rupa, val ukuran: Float, val warna: Int,
    val garisBawah: Boolean, val coret: Boolean, val geser: Int, val tautan: String?, val sorot: Int?,
)

/** Teks bergaya sama. '\t' berarti pindah ke tab berikutnya. */
class Lari(val teks: String, val gaya: Gaya)

sealed class Blok(val kotak: Kotak)

/** [rata]: l kiri, c tengah, r kanan, j rata kiri kanan. [tingkat] di atas nol berarti judul. */
class Paragraf(
    k: Kotak, val lari: List<Lari>, val rata: Char, val kiri: Float, val kanan: Float, val awal: Float,
    val tinggiBaris: Float, val baris: Int, val tab: List<Tab>, val tingkat: Int, val arab: Boolean,
    /** Jarak antarhuruf, sedikit dirapatkan bila paragraf akan bertambah satu baris. */
    val rapat: Float,
) : Blok(k) {
    val teks get() = lari.joinToString("") { it.teks }
    /** Garis tegak di sebelah kiri, misalnya pada kutipan. */
    var palang: Kotak? = null
}

class Tab(val x: Float, val kanan: Boolean, val titik: Boolean)

class Tabel(k: Kotak, val kolom: List<Float>, val baris: List<Float>, val sel: List<Sel>, val bantalan: Float) : Blok(k)

/** [tepi] berurutan atas, kanan, bawah, kiri; null berarti tanpa garis. */
class Sel(
    val r: Int, val c: Int, val rs: Int, val cs: Int, val kotak: Kotak, val blok: List<Blok>,
    val tepi: List<Kotak?>, val latar: Int?, val tegak: Char,
)

class Foto(k: Kotak, val berkas: String, val mengambang: Boolean) : Blok(k)

class Garisan(k: Kotak) : Blok(k)

/** Teks berkolom seperti koran, lebar kolomnya sama. */
class Berkolom(k: Kotak, val kolom: List<Pair<Kotak, List<Blok>>>) : Blok(k)

/** Hasil satu halaman. [latar] adalah gambar yang posisinya tetap, di belakang atau di samping teks. */
class Halaman(val nomor: Int, val lebar: Float, val tinggi: Float, val blok: List<Blok>, val latar: List<Foto>, val pindaian: Boolean)

/** Ciri seluruh dokumen yang menentukan cara membaca tiap halaman. */
class Patokan(
    val ukuranIsi: Float,
    /** Kata dipenggal di ujung baris, seperti pada buku dan makalah. */
    val dipenggal: Boolean,
    val kosakata: Set<String>,
)
