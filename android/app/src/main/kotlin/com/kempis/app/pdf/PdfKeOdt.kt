package com.kempis.app.pdf

import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Mengubah PDF menjadi ODT yang bisa disunting: ukuran kertas, kepala dan kaki halaman, lalu isi tiap halaman. */
class PdfKeOdt(
    private val dok: PDDocument, private val perupa: Perupa, private val folder: File, private val lapor: (Float) -> Unit,
) {
    /** Dipanggil bila satu halaman gagal disusun dan disimpan sebagai gambar saja. */
    var catat: (Int, Throwable) -> Unit = { _, _ -> }

    /** Dipanggil per halaman dengan jumlah huruf yang terbaca, untuk mengenali PDF hasil pindaian. */
    var terbaca: (Int) -> Unit = {}

    private class Baris(val p: List<Potongan>) {
        val dasar = p.maxBy { it.huruf.size }.dasar
        val kotak = p.map { it.kotak }.gabungan()
        val ukuran = p.maxOf { it.ukuran }
        val teks = p.joinToString("|") { it.teks }
        val pola = teks.replace(ANGKA, "#")
        val angka = ANGKA.findAll(teks).map { it.value.toIntOrNull() ?: -1 }.toList()
    }

    private class Contoh(val l: Lembar, val baris: List<Baris>)

    /** Baris-baris yang berulang di tepi halaman. [nomor] adalah urutan angka yang mengikuti nomor halaman. */
    private class Ulang(val baris: List<Baris>, val garis: List<Kotak>, val nomor: List<Int?>, val sumber: Lembar, val atas: Boolean) {
        val kotak = (baris.map { it.kotak } + garis).gabungan()
        var blok: List<Blok> = emptyList()
    }

    private class Tepi(val kiri: Float, val kanan: Float)
    private data class Kunci(val lebar: Int, val tinggi: Int, val tepi: Any?, val kepala: Any?, val kaki: Any?, val penuh: Boolean, val atas: Int)

    private var patokan = Patokan(11f, false, emptySet())
    private var fonIsi = "Arial"
    private var kepala = listOf<Ulang>()
    private var kaki = listOf<Ulang>()
    private var tepi = listOf<Triple<Int, Tepi, Int>>()
    private var bawahIsi = 0f
    private var atasIsi = 72f
    private val induk = HashMap<Kunci, Induk>()

    fun tulis(tujuan: OutputStream) {
        lateinit var odt: TulisOdt
        susun({ odt = TulisOdt(folder, patokan.ukuranIsi, fonIsi) }) { h, i, nomor -> odt.halaman(h, i, nomor) }
        odt.selesai(tujuan)
    }

    /** Susun halaman demi halaman. [siap] dipanggil sekali setelah ciri dokumennya diketahui. */
    fun susun(siap: () -> Unit, terima: (Halaman, Induk, Int?) -> Unit) {
        val n = dok.numberOfPages
        val contoh = pilihContoh(n).associateWith { baca(it) }
        siapkan(contoh.filterValues { it.huruf.isNotEmpty() }.map { (_, l) -> Contoh(l, baris(l)) })
        siap()
        var harapan = 1
        for (i in 0 until n) {
            val l = contoh[i] ?: baca(i)
            terbaca(l.huruf.count { !it.kosong })
            val b = baris(l)
            val a = kepala.firstOrNull { cocok(it, b, i) }
            val z = kaki.firstOrNull { cocok(it, b, i) }
            val nomor = listOfNotNull(a, z).firstNotNullOfOrNull { u -> nomorDi(u, b) }
            val sisa = b.filter { x -> listOfNotNull(a, z).none { u -> u.baris.any { sama(it, x) } } }
            val t = tepiHalaman(l, sisa)
            val dasar = dasarIsi(l, sisa)
            val batas = (z?.kotak?.y0?.minus(5f)) ?: (l.tinggi - 14f)
            val penuh = dasar > bawahIsi - 10 || abs(l.tinggi - (contoh.values.firstOrNull()?.tinggi ?: l.tinggi)) > 2
            // Halaman yang isinya mulai lebih tinggi daripada biasanya mendapat tepi atas sendiri.
            val puncak = atasLembar(l, sisa)
            val atas = max(a?.let { it.kotak.y1 + 4 } ?: 10f, (if (puncak < atasIsi - 1) puncak else atasIsi) - 2)
            val ind = induk.getOrPut(Kunci(l.lebar.roundToInt(), l.tinggi.roundToInt(), t, a, z, penuh, atas.roundToInt())) {
                Induk(l.lebar, l.tinggi, t.kiri, t.kanan, atas, if (penuh) batas else min(batas, bawahIsi), a?.blok ?: emptyList(), z?.blok ?: emptyList())
            }
            val buang = listOfNotNull(a, z).flatMap { u -> b.filter { x -> u.baris.any { sama(it, x) } }.flatMap { it.p.map { q -> q.kotak } } + u.garis }
            val h = try {
                Susun(l, perupa, patokan).jalankan(t.kiri, t.kanan, buang)
            } catch (e: RuntimeException) {
                catat(i, e)
                // Satu halaman yang aneh tidak boleh menggagalkan seluruh dokumen.
                val k = Kotak(0f, 0f, l.lebar, l.tinggi)
                Halaman(i, l.lebar, l.tinggi, emptyList(), listOfNotNull(perupa.wilayah(i, l.asli(k), false, l.putaran)?.let { Foto(k, it, true) }), true)
            }
            terima(h, ind, nomor?.takeIf { it != harapan })
            harapan = (nomor ?: harapan) + 1
            lapor((i + 1f) / n)
        }
    }

    private fun baca(i: Int): Lembar {
        var b: BacaHalaman? = null
        return try {
            b = BacaHalaman(dok.getPage(i), i)
            b.baca().tegakkan()
        } catch (e: IOException) {
            rusak(b, i, e)
        } catch (e: RuntimeException) {
            rusak(b, i, e)
        } catch (e: StackOverflowError) {
            rusak(b, i, e)
        }
    }

    /** Pakai apa yang sempat terbaca; halaman yang tidak bisa dibuka sama sekali menjadi halaman kosong. */
    private fun rusak(b: BacaHalaman?, i: Int, e: Throwable): Lembar {
        catat(i, e)
        return (b?.lembar ?: Lembar(i, 595f, 842f)).apply { rusak = true }
    }

    private fun pilihContoh(n: Int): List<Int> =
        if (n <= 14) (0 until n).toList()
        else (listOf(0, 1, 2, 3, n - 2, n - 1) + (1..4).flatMap { listOf(n * it / 5, n * it / 5 + 1) }).distinct().filter { it < n }

    private fun baris(l: Lembar): List<Baris> {
        val p = sambung(potong(l.huruf.filter { it.sudut == 0 && it.tampak })).sortedBy { it.dasar }
        val hasil = ArrayList<Baris>()
        var kumpul = ArrayList<Potongan>()
        for (q in p) {
            if (kumpul.isNotEmpty() && q.dasar - kumpul[0].dasar > 2.5f) {
                hasil += Baris(kumpul.sortedBy { it.x0 })
                kumpul = ArrayList()
            }
            kumpul += q
        }
        if (kumpul.isNotEmpty()) hasil += Baris(kumpul.sortedBy { it.x0 })
        return hasil
    }

    // ---- Patokan seluruh dokumen

    private fun siapkan(c: List<Contoh>) {
        if (c.isEmpty()) return
        val bobot = HashMap<Pair<Float, String>, Int>()
        for (h in c.flatMap { it.l.huruf }) if (!h.kosong && h.sudut == 0) bobot.merge((h.ukuran * 2).roundToInt() / 2f to h.rupa.keluarga, 1, Int::plus)
        val ukuran = bobot.entries.groupBy { it.key.first }.maxByOrNull { e -> e.value.sumOf { it.value } }?.key ?: 11f
        fonIsi = bobot.entries.groupBy { it.key.second }.maxByOrNull { e -> e.value.sumOf { it.value } }?.key ?: "Arial"
        val teks = c.flatMap { x -> x.baris.flatMap { b -> b.p.map { it.teks } } }
        val putus = teks.zipWithNext().count { (a, b) -> a.length > 12 && a.endsWith("-") && a[a.length - 2].isLowerCase() && b.first().isLowerCase() }
        val kosakata = HashSet<String>()
        for (t in teks) for (m in KATA.findAll(t)) if (m.range.last < t.length - 1 || !t.endsWith("-")) kosakata += m.value.lowercase()
        patokan = Patokan(ukuran, putus >= 3 && putus > 0.012f * teks.size, kosakata)
        if (c.size >= 2) {
            kepala = cariUlang(c, true)
            kaki = cariUlang(c, false)
            for (u in kepala + kaki) u.blok = susunUlang(u)
        }
        val isi = c.map { x ->
            val b = x.baris.filter { r -> (kepala + kaki).none { u -> u.baris.any { sama(it, r) } } }
            Triple(x.l, b, ukur(x.l, b))
        }
        atasIsi = isi.map { (l, b, _) -> atasLembar(l, b) }.sorted().let { v -> min(72f, v.getOrElse(v.size / 5) { 72f }) }
        bawahIsi = (isi.maxOfOrNull { (l, b, _) -> dasarIsi(l, b) } ?: 0f) + 24
        // Buku sering memakai tepi berbeda untuk halaman ganjil dan genap.
        val k = ArrayList<Triple<Int, Tepi, Int>>()
        for ((l, _, t) in isi) {
            if (t == null) continue
            val i = k.indexOfFirst { it.first == l.lebar.roundToInt() && abs(it.second.kiri - t.kiri) < 7 }
            if (i < 0) k += Triple(l.lebar.roundToInt(), t, 1)
            else k[i] = Triple(k[i].first, Tepi(min(k[i].second.kiri, t.kiri), max(k[i].second.kanan, t.kanan)), k[i].third + 1)
        }
        val gabung = k.groupBy { it.first }.map { (w, v) -> Triple(w, Tepi(v.minOf { it.second.kiri }, v.maxOf { it.second.kanan }), v.sumOf { it.third }) }
        tepi = (k.filter { it.third >= max(3, c.size / 4) } + gabung).map { (w, t, j) ->
            // Banyak baris yang berhenti tepat di x yang sama berarti batas kanan yang sebenarnya sudah diketahui.
            val ujung = isi.filter { it.first.lebar.roundToInt() == w }.flatMap { x -> x.second.map { it.kotak.x1 } }
            val pasti = ujung.count { abs(it - t.kanan) < 1.5f } >= max(6f, 0.08f * ujung.size)
            Triple(w, Tepi(t.kiri, if (pasti) t.kanan else max(t.kanan, min(w - t.kiri, w - 12f))), j)
        }
    }

    private fun atasLembar(l: Lembar, b: List<Baris>): Float {
        val benda = l.citra.map { it.kotak } + l.garis + l.isi + l.bentuk
        return min(b.minOfOrNull { it.kotak.y0 } ?: l.tinggi, benda.filter { it.y0 > 14 && it.tinggi < 0.8f * l.tinggi && it.lebar < 0.95f * l.lebar }.minOfOrNull { it.y0 } ?: l.tinggi)
    }

    /** Batas terbawah isi halaman, termasuk gambar dan garis. */
    private fun dasarIsi(l: Lembar, b: List<Baris>): Float {
        val kaki = l.tinggi - 20
        val benda = l.citra.map { it.kotak } + l.garis + l.isi + l.bentuk
        return max(b.maxOfOrNull { it.kotak.y1 } ?: 0f, benda.filter { it.y1 < kaki && it.tinggi < 0.8f * l.tinggi }.maxOfOrNull { it.y1 } ?: 0f)
    }

    private fun ukur(l: Lembar, b: List<Baris>): Tepi? {
        val k = b.flatMap { it.p }.map { it.kotak } +
            l.citra.map { it.kotak }.filter { it.lebar < 0.9f * l.lebar } +
            l.garis.filter { it.lebar > 30 && it.lebar < 0.9f * l.lebar && it.y0 > 20 && it.y1 < l.tinggi - 20 }
        val x0 = k.minOfOrNull { it.x0 } ?: return null
        return Tepi(max(min(8f, l.lebar * 0.1f), min(x0, l.lebar * 0.4f)), max(l.lebar * 0.5f, min(k.maxOf { it.x1 }, l.lebar - min(8f, l.lebar * 0.1f))))
    }

    private fun tepiHalaman(l: Lembar, b: List<Baris>): Tepi {
        val e = ukur(l, b)
        val calon = tepi.filter { it.first == l.lebar.roundToInt() }.map { it.second }
        if (e == null) return calon.firstOrNull() ?: Tepi(min(72f, l.lebar * 0.12f), l.lebar - min(72f, l.lebar * 0.12f))
        val pas = calon.filter { it.kiri <= e.kiri + 3 && it.kanan >= e.kanan - 3 }.maxByOrNull { it.kiri }
        return pas ?: Tepi(min(e.kiri, calon.minOfOrNull { it.kiri } ?: e.kiri), max(e.kanan, calon.maxOfOrNull { it.kanan } ?: (l.lebar - e.kiri)))
    }

    // ---- Kepala dan kaki halaman

    private fun sama(a: Baris, b: Baris) = abs(a.dasar - b.dasar) < 3 && a.pola == b.pola

    private fun cariUlang(c: List<Contoh>, atas: Boolean): List<Ulang> {
        val ambang = max(2, (c.size + 3) / 4)
        val hasil = ArrayList<Ulang>()
        for (x in c) {
            val r = if (atas) x.baris else x.baris.reversed()
            val zona = 0.16f * x.l.tinggi
            var ambil = 0
            for ((i, b) in r.take(5).withIndex()) {
                if (if (atas) b.kotak.y1 > zona else b.kotak.y0 < x.l.tinggi - zona) break
                val mirip = c.filter { y -> y.baris.any { sama(it, b) } }
                if (mirip.size < ambang || pilahAngka(b, mirip) == null) break
                val berikut = r.getOrNull(i + 1)
                val jarak = if (berikut == null) 99f else if (atas) berikut.kotak.y0 - b.kotak.y1 else b.kotak.y0 - berikut.kotak.y1
                // Baris isi yang kebetulan berulang, misalnya judul kolom tabel, menempel pada baris berikutnya.
                if (jarak > max(8f, 0.75f * b.ukuran)) ambil = i + 1
            }
            if (ambil == 0) continue
            val pilih = r.take(ambil)
            if (hasil.any { u -> u.baris.size == pilih.size && u.baris.zip(pilih).all { (p, q) -> sama(p, q) } }) continue
            val batas = pilih.map { it.kotak }.gabungan()
            val sisa = r.getOrNull(ambil)
            val garis = x.l.garis.filter { g ->
                g.lebar > 0.3f * x.l.lebar && (if (atas) g.y0 > batas.y0 - 12 && g.y1 < min(batas.y1 + 14, sisa?.kotak?.y0 ?: 1e6f) else g.y1 < batas.y1 + 12 && g.y0 > max(batas.y0 - 14, sisa?.kotak?.y1 ?: 0f)) &&
                    c.count { y -> y.l.garis.any { abs(it.y0 - g.y0) < 1.5f && abs(it.x0 - g.x0) < 2 && abs(it.x1 - g.x1) < 2 } } >= ambang
            }
            val nomor = pilih.map { b -> pilahAngka(b, c.filter { y -> y.baris.any { sama(it, b) } })!!.first }
            hasil += Ulang(pilih, garis, nomor, x.l, atas)
        }
        return hasil.sortedByDescending { it.baris.size }
    }

    /** Angka mana yang naik bersama nomor halaman. null bila ada angka yang berubah dengan cara lain. */
    private fun pilahAngka(b: Baris, mirip: List<Contoh>): Pair<Int?, Unit>? {
        var nomor: Int? = null
        for (j in b.angka.indices) {
            val v = mirip.map { y -> y.l.nomor to (y.baris.first { sama(it, b) }.angka.getOrNull(j) ?: return null) }
            val beda = v.map { it.second - it.first }.distinct()
            when {
                v.map { it.second }.distinct().size == 1 && v.size > 1 -> {}
                // Penomoran bisa dimulai lagi di tengah dokumen, jadi cukup sebagian besar yang seragam.
                beda.size == 1 || v.groupBy { it.second - it.first }.maxOf { it.value.size } >= 0.6f * v.size -> if (nomor == null) nomor = j
                else -> return null
            }
        }
        return nomor to Unit
    }

    private fun nomorDi(u: Ulang, b: List<Baris>): Int? {
        for ((i, r) in u.baris.withIndex()) {
            val j = u.nomor[i] ?: continue
            return b.first { sama(it, r) }.angka.getOrNull(j)
        }
        return null
    }

    private fun cocok(u: Ulang, b: List<Baris>, halaman: Int): Boolean =
        u.baris.withIndex().all { (i, r) ->
            val x = b.firstOrNull { sama(it, r) } ?: return@all false
            // Angka selain nomor halaman harus sama persis, supaya tidak ada isi yang hilang.
            r.angka.indices.all { j -> j == u.nomor[i] || x.angka.getOrNull(j) == r.angka[j] }
        } && halaman >= 0

    /** Susun baris berulang menjadi paragraf, dengan angka halaman diganti penanda. */
    private fun susunUlang(u: Ulang): List<Blok> {
        val l = Lembar(u.sumber.nomor, u.sumber.lebar, u.sumber.tinggi)
        for ((i, b) in u.baris.withIndex()) {
            var urutan = -1
            var dalam = false
            for (p in b.p) {
                dalam = false
                for (h in p.huruf) {
                    val angka = h.teks.length == 1 && h.teks[0].isDigit()
                    if (angka && !dalam) urutan++
                    val ganti = angka && urutan == u.nomor[i]
                    if (!ganti) l.huruf += h
                    else if (!dalam) l.huruf += Huruf(TulisOdt.NOMOR.toString(), h.x, h.dasar, h.lebar, h.ukuran, h.rupa, h.warna, 0, true)
                    else l.huruf[l.huruf.lastIndex] = l.huruf.last().let { a -> Huruf(a.teks, a.x, a.dasar, h.x + h.lebar - a.x, a.ukuran, a.rupa, a.warna, 0, true) }
                    dalam = angka
                }
            }
        }
        l.garis += u.garis
        val t = tepiHalaman(u.sumber, baris(u.sumber))
        return Susun(l, perupa, patokan).jalankan(t.kiri, t.kanan, emptyList()).blok
    }

    companion object {
        private val ANGKA = Regex("\\d+")
        private val KATA = Regex("\\p{L}+(?:-\\p{L}+)*")
    }
}
