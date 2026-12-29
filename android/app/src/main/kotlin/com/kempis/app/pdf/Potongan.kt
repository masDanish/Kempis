package com.kempis.app.pdf

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Rangkaian huruf pada satu garis dasar, tanpa jeda lebar di tengahnya. */
class Potongan(awal: Huruf) {
    val huruf = arrayListOf(awal)
    var x0 = awal.x
        private set
    var x1 = awal.x + awal.lebar
        private set
    var dasar = awal.dasar
        private set
    var ukuran = awal.ukuran
        private set

    val atas get() = dasar - ukuran * 0.78f
    val bawah get() = dasar + ukuran * 0.22f
    val lebar get() = x1 - x0
    val kotak get() = Kotak(x0, atas, x1, bawah)
    val teks get() = buildString { huruf.forEach { append(it.teks) } }
    val tebal get() = huruf.all { it.rupa.tebal || it.kosong }

    /** Lebar spasi yang lazim di potongan ini. Pada baris rata kiri kanan spasinya melar. */
    val jarakKata: Float
        get() {
            val j = ArrayList<Float>()
            for (i in 1 until huruf.size) {
                val a = huruf[i - 1]
                val b = huruf[i]
                if (b.kosong) continue
                val awal = if (a.kosong && i > 1) huruf[i - 2].let { it.x + it.lebar } else a.x + a.lebar
                if (b.x - awal > 0.14f * ukuran) j += b.x - awal
            }
            return if (j.size < 3) 0f else j.sorted()[j.size / 2]
        }

    fun tambah(h: Huruf) {
        huruf += h
        x1 = max(x1, h.x + h.lebar)
    }

    fun serap(p: Potongan) {
        huruf += p.huruf
        huruf.sortBy { it.x }
        hitung()
    }

    fun hitung() {
        x0 = huruf.minOf { it.x }
        x1 = huruf.maxOf { it.x + it.lebar }
        val bobot = HashMap<Float, Int>()
        for (h in huruf) if (!h.kosong && h.geser == 0) bobot.merge(h.ukuran, h.teks.length, Int::plus)
        val u = bobot.maxWithOrNull(compareBy({ it.value }, { it.key }))?.key ?: huruf[0].ukuran
        ukuran = u
        dasar = huruf.firstOrNull { it.ukuran == u && !it.kosong && it.geser == 0 }?.dasar ?: huruf[0].dasar
    }

    /** Buang spasi di ujung; false bila tidak ada huruf tersisa. */
    fun rapikan(): Boolean {
        while (huruf.isNotEmpty() && huruf.last().kosong) huruf.removeAt(huruf.lastIndex)
        while (huruf.isNotEmpty() && huruf.first().kosong) huruf.removeAt(0)
        if (huruf.isEmpty()) return false
        hitung()
        return true
    }

    /** Banyak PDF tidak menyimpan spasi, hanya menggeser posisi. Jeda yang cukup lebar dijadikan spasi. */
    fun beriSpasi() {
        if (huruf.size < 2) return
        val jeda = (1 until huruf.size).map { huruf[it].x - huruf[it - 1].x - huruf[it - 1].lebar }
        val tengah = jeda.map { max(0f, it) }.sorted()[jeda.size / 2]
        val ambang = max(0.16f * ukuran, if (jeda.size >= 5) tengah + 0.14f * ukuran else 0f)
        val baru = ArrayList<Huruf>(huruf.size + 8)
        for ((i, h) in huruf.withIndex()) {
            val s = baru.lastOrNull()
            if (i > 0 && s != null && !h.kosong && !s.kosong && jeda[i - 1] > ambang) {
                baru += Huruf(" ", s.x + s.lebar, s.dasar, jeda[i - 1], s.ukuran, s.rupa, s.warna, 0, true).apply {
                    garisBawah = s.garisBawah && h.garisBawah
                    tautan = if (s.tautan == h.tautan) s.tautan else null
                }
            }
            if (!(h.kosong && s?.kosong == true)) baru += h
        }
        huruf.clear()
        huruf += baru
    }
}

/** Satukan huruf menjadi potongan mengikuti urutan penulisan di PDF. */
fun potong(huruf: List<Huruf>): List<Potongan> {
    val hasil = ArrayList<Potongan>()
    var p: Potongan? = null
    for (h in huruf) {
        val q = p
        if (q != null) {
            val akhir = q.huruf.last()
            val u = max(h.ukuran, akhir.ukuran)
            val celah = h.x - (akhir.x + akhir.lebar)
            if (abs(h.dasar - akhir.dasar) < 0.12f * u && celah > -0.5f * u &&
                celah < (if (akhir.kosong || h.kosong) 0.7f else 0.45f) * u
            ) {
                q.tambah(h)
                continue
            }
        }
        p = Potongan(h).also { hasil += it }
    }
    return hasil.filter { it.rapikan() }
}

/** Satukan potongan sebaris yang berdekatan, lalu tempelkan pangkat dan indeks pada induknya. */
fun sambung(asal: List<Potongan>): List<Potongan> {
    var hasil = rapatkan(asal)
    val kecil = HashSet<Potongan>()
    for (k in hasil) {
        if (k.teks.length > 14) continue
        val induk = hasil.filter { b ->
            b !== k && b !in kecil && k.ukuran < 0.85f * b.ukuran &&
                k.dasar > b.dasar - 0.75f * b.ukuran && k.dasar < b.dasar + 0.4f * b.ukuran && abs(k.dasar - b.dasar) > 0.05f * b.ukuran &&
                (k.x0 > b.x0 - 0.3f * b.ukuran && k.x0 < b.x1 + 0.35f * b.ukuran || k.x1 > b.x0 - 0.4f * b.ukuran && k.x1 < b.x0 + 0.3f * b.ukuran)
        }.minByOrNull { b -> abs(k.dasar - b.dasar + 0.1f * b.ukuran) + 2 * max(0f, max(k.x0 - b.x1, b.x0 - k.x1)) } ?: continue
        val g = if (k.dasar < induk.dasar) 1 else -1
        k.huruf.forEach { it.geser = g }
        induk.serap(k)
        kecil += k
    }
    // Kalimat yang tadinya terputus oleh indeks kini bersambung lagi.
    if (kecil.isNotEmpty()) hasil = rapatkan(hasil.filter { it !in kecil })
    hasil = rentang(hasil)
    hasil.forEach { it.beriSpasi() }
    return hasil
}

/**
 * Baris rata kiri kanan yang sangat renggang terlihat seperti beberapa kolom. Jedanya bukan batas kolom
 * bila baris di atas dan di bawahnya berisi teks di tempat yang sama.
 */
private fun rentang(asal: List<Potongan>): List<Potongan> {
    val hasil = ArrayList(asal)
    val urut = asal.sortedWith(compareBy({ it.dasar }, { it.x0 }))
    var i = 0
    while (i < urut.size) {
        // Kumpulkan potongan sebaris yang jedanya masih masuk akal sebagai spasi melar.
        val sebaris = ArrayList<Potongan>()
        var j = i
        while (j < urut.size && urut[j].dasar - urut[i].dasar < 1f) sebaris += urut[j++]
        i = j
        if (sebaris.size < 2) continue
        sebaris.sortBy { it.x0 }
        var rantai = arrayListOf(sebaris[0])
        fun tutup() {
            if (rantai.size < 2) return
            val u = rantai.maxOf { it.ukuran }
            val y = rantai[0].dasar
            val x0 = rantai.first().x0
            val x1 = rantai.last().x1
            fun tetangga(atas: Boolean): List<Potongan> {
                val di = urut.filter { (if (atas) y - it.dasar else it.dasar - y) in 0.7f * u..1.9f * u && it.x0 < x1 && it.x1 > x0 && abs(it.ukuran - u) < 0.15f * u }
                val dekat = (if (atas) di.maxOfOrNull { it.dasar } else di.minOfOrNull { it.dasar }) ?: return emptyList()
                return di.filter { abs(it.dasar - dekat) < 1f }
            }
            val lain = listOf(tetangga(true), tetangga(false)).filter { it.isNotEmpty() }
            if (lain.isEmpty()) return
            var tertutup = 0
            for ((a, b) in rantai.zipWithNext()) {
                val c = (a.x1 + b.x0) / 2
                tertutup += lain.count { n -> n.any { it.x0 < c - 1 && it.x1 > c + 1 } }
            }
            if (tertutup < 0.6f * lain.size * (rantai.size - 1)) return
            for (q in rantai.drop(1)) {
                rantai[0].serap(q)
                hasil.remove(q)
            }
        }
        for (q in sebaris.drop(1)) {
            val a = rantai.last()
            val u = max(a.ukuran, q.ukuran)
            if (q.x0 - a.x1 < 1.5f * u && abs(a.ukuran - q.ukuran) < 0.15f * u) rantai += q else {
                tutup()
                rantai = arrayListOf(q)
            }
        }
        tutup()
    }
    return hasil
}

private fun rapatkan(asal: List<Potongan>): List<Potongan> {
    val hasil = ArrayList<Potongan>()
    for (p in asal.sortedWith(compareBy({ it.dasar }, { it.x0 }))) {
        var kini = p
        // Satu potongan bisa menjembatani dua potongan lain, jadi dicoba sampai tidak ada lagi yang cocok.
        while (true) {
            var cocok = -1
            for (i in hasil.indices.reversed()) {
                val q = hasil[i]
                val u = max(kini.ukuran, q.ukuran)
                if (abs(kini.dasar - q.dasar) > 0.8f * u && q.dasar < kini.dasar) break
                val celah = if (kini.x0 >= q.x0) kini.x0 - q.x1 else q.x0 - kini.x1
                if (abs(kini.dasar - q.dasar) < 0.15f * u && celah > -0.3f * u && celah < max(0.55f * u, min(2.6f * max(q.jarakKata, kini.jarakKata), 1.7f * u))) {
                    cocok = i
                    break
                }
            }
            if (cocok < 0) break
            val q = hasil.removeAt(cocok)
            q.serap(kini)
            kini = q
        }
        // Urutan menurut garis dasar dijaga supaya pencarian mundur tetap benar.
        var i = hasil.size
        while (i > 0 && hasil[i - 1].dasar > kini.dasar) i--
        hasil.add(i, kini)
    }
    return hasil
}

/** Batas tegak antara dua kolom angka yang nyaris bersentuhan, berlaku dari [y0] sampai [y1]. */
class Lorong(val x: Float, val y0: Float, val y1: Float)

/**
 * Pada isi seperti "1240 Rp12.000" jaraknya terlalu sempit untuk disebut kolom, tetapi celahnya
 * berjajar di banyak baris dan lebih lebar daripada spasi. Tulisan biasa tidak pernah begitu.
 */
fun lorongAngka(p: List<Potongan>): List<Lorong> {
    class Sela(val p: Potongan, val a: Float, val b: Float)
    val calon = ArrayList<Sela>()
    for (q in p) for ((k, h) in q.huruf.filter { !it.kosong }.zipWithNext()) {
        val a = k.x + k.lebar
        if (h.x - a < 1.25f * Susun.spasi(h.rupa) * h.ukuran) continue
        val kiri = k.teks.lastOrNull() ?: continue
        val kanan = h.teks.firstOrNull() ?: continue
        if ((kiri.isDigit() || kiri in "%)") && (kanan.isDigit() || kanan in "R$€£¥(+-")) calon += Sela(q, a, h.x)
    }
    val hasil = ArrayList<Lorong>()
    val sisa = calon.sortedBy { it.b }.toMutableList()
    while (sisa.size >= 3) {
        val awal = sisa.removeAt(0)
        var a = awal.a
        var b = awal.b
        val grup = arrayListOf(awal)
        for (s in sisa) if (min(b, s.b) - max(a, s.a) > 1.2f) {
            a = max(a, s.a)
            b = min(b, s.b)
            grup += s
        }
        sisa.removeAll(grup.toSet())
        if (grup.map { it.p }.distinct().size < 3) continue
        val u = awal.p.ukuran
        hasil += Lorong((a + b) / 2, grup.minOf { it.p.dasar } - 3.2f * u, grup.maxOf { it.p.dasar } + 1.6f * u)
    }
    return hasil
}

/** Belah potongan tepat di [lorong], kecuali ada huruf yang melintasinya. */
fun List<Potongan>.belah(lorong: List<Lorong>): List<Potongan> {
    if (lorong.isEmpty()) return this
    return flatMap { q ->
        var hasil = listOf(q)
        for (g in lorong) {
            if (q.dasar !in g.y0..g.y1 || g.x <= q.x0 || g.x >= q.x1) continue
            hasil = hasil.flatMap { r ->
                val lewat = r.huruf.any { !it.kosong && it.x < g.x - 0.6f && it.x + it.lebar > g.x + 0.6f }
                val (kiri, kanan) = r.huruf.partition { it.x + it.lebar / 2 < g.x }
                if (lewat || kiri.all { it.kosong } || kanan.all { it.kosong }) listOf(r)
                else listOf(kiri, kanan).map { h -> Potongan(h[0]).also { n -> h.drop(1).forEach(n::tambah); n.rapikan() } }
            }
        }
        hasil
    }
}
