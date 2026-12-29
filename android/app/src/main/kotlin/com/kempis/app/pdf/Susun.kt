package com.kempis.app.pdf

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Menyusun ulang isi satu halaman menjadi paragraf, tabel, kolom, dan gambar yang bisa disunting. */
class Susun(private val l: Lembar, private val perupa: Perupa, private val patokan: Patokan) {
    private val ukuranIsi = patokan.ukuranIsi
    private val layar = Kotak(0f, 0f, l.lebar, l.tinggi)
    private val huruf = ArrayList<Huruf>()
    private val datar = ArrayList<Kotak>()
    private val tegak = ArrayList<Kotak>()
    private val isi = ArrayList(l.isi)
    private val bentuk = ArrayList(l.bentuk)
    private val citra = ArrayList(l.citra)
    private val jadi = ArrayList<Blok>()
    private val latar = ArrayList<Foto>()
    /** Pita berwarna setinggi satu baris berisi beberapa kolom, biasanya judul tabel tanpa garis. */
    private val pita = ArrayList<Kotak>()

    fun jalankan(kiri: Float, kanan: Float, buang: List<Kotak>): Halaman {
        pilihHuruf()
        val adaHuruf = huruf.count { !it.kosong }
        val pindaian = adaHuruf < 5 && citra.any { it.kotak.luasIrisan(layar) > 0.5f * layar.luas }
        if (l.rusak || pindaian || l.takTerbaca > 20 && l.takTerbaca > adaHuruf / 2 || l.garis.size + l.bentuk.size > 6000) {
            val f = wilayah(layar, false)
            return Halaman(l.nomor, l.lebar, l.tinggi, emptyList(), listOfNotNull(f?.let { Foto(layar, it, true) }), true)
        }
        siapkanLatar()
        siapkanGaris()
        huruf.removeAll { h -> buang.any { it.memuat(h.x + h.lebar / 2, h.dasar - 1, 1f) } }
        datar.removeAll { g -> buang.any { it.memuat(g.tengahX, g.tengahY, 0.5f) } }
        garisJadiHuruf()
        tandaiGarisBawah(potong(huruf))
        pasangTautan()
        stabilo()
        val miring = kelompokMiring()
        val kisi = cariKisi()
        gambarVektor(kisi, miring)
        tulisanMiring(miring, kiri, kanan)
        for (k in kisi.filter { it.nyata || it.satu }.sortedBy { it.k.luas }) tabelKisi(k)
        tabelGarisDatar()
        kotakBerisiTeks()
        tempatkanGambar()
        for (g in datar) if (g.lebar > 40 && g.y0 > 4 && g.y1 < l.tinggi - 4) jadi += Garisan(g)
        val blok = aliran(sambung(potong(huruf)), jadi, kiri, kanan, 0, false)
        return Halaman(l.nomor, l.lebar, l.tinggi, blok, latar, false)
    }

    private fun wilayah(k: Kotak, tanpaTeks: Boolean): String? = perupa.wilayah(l.nomor, l.asli(k.jepit(layar)), tanpaTeks, l.putaran)

    // ---- Persiapan

    private fun pilihHuruf() {
        val lurus = l.huruf.filter { it.sudut == 0 }
        val tampak = lurus.filter { it.tampak }
        val gaib = lurus.filter { !it.tampak }
        val dipakai = if (tampak.count { !it.kosong } < 20 && gaib.count { !it.kosong } > 30) {
            // Hasil pindai yang sudah punya lapisan teks: teksnya yang dipakai, gambarnya dilepas.
            citra.removeAll { it.kotak.luas > 0.5f * layar.luas }
            lurus
        } else tampak
        // Sebagian PDF menebalkan huruf dengan menggambarnya dua kali.
        val jejak = HashMap<String, ArrayList<Huruf>>()
        for (h in dipakai) {
            val sama = jejak.getOrPut(h.teks) { ArrayList() }
            if (!h.kosong && sama.any { abs(it.x - h.x) < 0.22f * h.lebar && abs(it.dasar - h.dasar) < 0.15f * h.ukuran }) continue
            sama += h
            huruf += h
        }
    }

    /** Warna atau hiasan yang memenuhi halaman menjadi gambar di belakang teks. */
    private fun siapkanLatar() {
        if (bentuk.any { it.luas > 0.85f * layar.luas }) {
            wilayah(layar, true)?.let {
                latar += Foto(layar, it, true)
                listOf(bentuk, isi, datar, tegak).forEach { d -> d.clear() }
                l.garis.clear()
                citra.clear()
            }
            return
        }
        for (k in ArrayList(isi)) {
            val menepi = k.x0 < 5 || k.x1 > l.lebar - 5 || k.y0 < 5 || k.y1 > l.tinggi - 5
            if (k.luas > 0.85f * layar.luas) {
                if (terangnya(k.warna) < 246) latar += Foto(layar, polos(k.warna), true)
            } else if (menepi && k.luas > 0.012f * layar.luas || k.tinggi > 0.6f * l.tinggi && k.lebar < 0.55f * l.lebar) {
                latar += Foto(k, polos(k.warna), true)
            } else continue
            isi.remove(k)
        }
    }

    private fun polos(w: Int) = perupa.tulis(pngPolos(w), "png")

    private fun siapkanGaris() {
        val (d, t) = l.garis.partition { it.lebar >= it.tinggi }
        datar += satukan(d, true)
        tegak += satukan(t, false)
        // Bingkai yang mengelilingi seluruh halaman bukan bagian isi.
        datar.removeAll { it.lebar > 0.85f * l.lebar && (it.y0 < 0.06f * l.tinggi || it.y1 > 0.94f * l.tinggi) }
        tegak.removeAll { it.tinggi > 0.85f * l.tinggi && (it.x0 < 0.08f * l.lebar || it.x1 > 0.92f * l.lebar) }
    }

    private fun satukan(g: List<Kotak>, mendatar: Boolean): List<Kotak> {
        fun posisi(k: Kotak) = if (mendatar) k.tengahY else k.tengahX
        fun awal(k: Kotak) = if (mendatar) k.x0 else k.y0
        fun akhir(k: Kotak) = if (mendatar) k.x1 else k.y1
        val hasil = ArrayList<Kotak>()
        for (k in g.sortedWith(compareBy({ posisi(it) }, { awal(it) }))) {
            var i = hasil.lastIndex
            var cocok = -1
            while (i >= 0 && posisi(k) - posisi(hasil[i]) < 1.3f) {
                if (awal(k) <= akhir(hasil[i]) + 2.5f && akhir(k) >= awal(hasil[i]) - 2.5f) { cocok = i; break }
                i--
            }
            if (cocok >= 0) hasil[cocok] = hasil[cocok].gabung(k) else hasil += k
        }
        return hasil
    }

    /** TeX menggambar tanda "_" sebagai garis pendek di sela dua huruf. */
    private fun garisJadiHuruf() {
        datar.removeAll { g ->
            if (g.lebar !in 1.5f..8f || g.tinggi > 1.2f) return@removeAll false
            val i = huruf.indexOfLast { h ->
                !h.kosong && g.lebar < 0.7f * h.ukuran && g.x0 - h.x - h.lebar in -1f..0.35f * h.ukuran && g.tengahY - h.dasar in -0.1f * h.ukuran..0.3f * h.ukuran
            }
            if (i < 0) return@removeAll false
            val h = huruf[i]
            if (huruf.any { it !== h && !it.kosong && abs(it.dasar - h.dasar) < 0.4f * h.ukuran && it.x + it.lebar / 2 in g.x0..g.x1 }) return@removeAll false
            huruf.add(i + 1, Huruf("_", g.x0, h.dasar, g.lebar, h.ukuran, h.rupa, h.warna, 0, true))
            true
        }
    }

    private fun tandaiGarisBawah(potongan: List<Potongan>) {
        datar.removeAll { g ->
            if (g.tinggi > 3) return@removeAll false
            var kena = false
            for (p in potongan) {
                val bawah = g.tengahY - p.dasar
                val garisBawah = bawah > -0.02f * p.ukuran && bawah < 0.32f * p.ukuran
                val coret = bawah < -0.18f * p.ukuran && bawah > -0.42f * p.ukuran
                if (!garisBawah && !coret || g.x1 < p.x0 || g.x0 > p.x1 || g.lebar > p.lebar + 5) continue
                for (h in p.huruf) if (h.x + h.lebar / 2 in g.x0 - 1..g.x1 + 1) {
                    if (garisBawah) h.garisBawah = true else h.coret = true
                    kena = true
                }
            }
            kena
        }
    }

    private fun pasangTautan() {
        for ((k, u) in l.tautan) for (h in huruf) {
            if (h.tautan == null && k.memuat(h.x + h.lebar / 2, h.dasar - h.ukuran * 0.25f)) h.tautan = u
        }
    }

    private fun hurufDi(k: Kotak, sela: Float = 0f) = huruf.filter { k.memuat(it.x + it.lebar / 2, it.dasar - it.ukuran * 0.3f, sela) }
    private fun adaTeks(k: Kotak) = huruf.any { !it.kosong && k.memuat(it.x + it.lebar / 2, it.dasar - it.ukuran * 0.3f) }

    /** Warna di belakang sebagian kalimat, setinggi satu baris, bukan sel atau kotak tersendiri. */
    private fun stabilo() {
        for (k in ArrayList(isi)) {
            if (k.tinggi > 40) continue
            val di = hurufDi(k).filter { !it.kosong }
            if (di.isEmpty()) continue
            val u = di.maxOf { it.ukuran }
            if (k.tinggi > 1.5f * u || di.maxOf { it.dasar } - di.minOf { it.dasar } > 0.5f * u) continue
            val pas = k.x0 > di.minOf { it.x } - 2.5f && k.x1 < di.maxOf { it.x + it.lebar } + 3.5f
            val bersambung = huruf.any { h ->
                !h.kosong && abs(h.dasar - di[0].dasar) < 1 && (h.x + h.lebar in k.x0 - 5..k.x0 + 1 || h.x in k.x1 - 1..k.x1 + 5)
            }
            if (!pas && !bersambung) continue
            hurufDi(k).forEach { it.sorot = k.warna }
            isi.remove(k)
        }
    }

    private fun kelompokMiring(): MutableList<Kotak> {
        val k = l.huruf.filter { it.sudut != 0 && it.tampak && !it.kosong }.map { h ->
            when (h.sudut) {
                90 -> Kotak(h.x - 0.85f * h.ukuran, h.dasar - h.lebar, h.x + 0.25f * h.ukuran, h.dasar)
                270 -> Kotak(h.x - 0.25f * h.ukuran, h.dasar, h.x + 0.85f * h.ukuran, h.dasar + h.lebar)
                else -> Kotak(h.x - 0.5f * h.ukuran, h.dasar - h.ukuran, h.x + h.ukuran, h.dasar + 0.5f * h.ukuran)
            }
        }
        return kelompokkan(k, 0.6f * ukuranIsi).mapTo(ArrayList()) { it.gabungan().jepit(layar) }
    }

    /** Teks tegak atau miring tidak punya padanan sederhana di dokumen, jadi disimpan sebagai gambar kecil. */
    private fun tulisanMiring(miring: List<Kotak>, kiri: Float, kanan: Float) {
        for (w in miring) {
            // Cap air menimpa isi halaman; gambarnya akan memuat teks yang sama dua kali.
            if (w.luas < 9 || adaTeks(w)) continue
            val f = wilayah(w, false) ?: continue
            if (w.x1 < kiri + 2 || w.x0 > kanan - 2) latar += Foto(w, f, true) else jadi += Foto(w, f, false)
        }
    }

    // ---- Kisi garis

    /** Garis yang saling bersilang. [nyata] = tabel, [satu] = satu kotak, [grafik] = bagian dari gambar. */
    private class Kisi(val d: List<Kotak>, val t: List<Kotak>) {
        val k = (d + t).gabungan()
        var xs = emptyList<Float>()
        var ys = emptyList<Float>()
        var nyata = false
        var satu = false
        var grafik = false
    }

    private fun gugus(n: Int, sambung: (Int, Int) -> Boolean, pasangan: (Int) -> IntRange): Collection<List<Int>> {
        val induk = IntArray(n) { it }
        fun akar(i: Int): Int {
            var x = i
            while (induk[x] != x) { induk[x] = induk[induk[x]]; x = induk[x] }
            return x
        }
        for (i in 0 until n) for (j in pasangan(i)) if (sambung(i, j)) induk[akar(i)] = akar(j)
        return (0 until n).groupBy(::akar).values
    }

    private fun cariKisi(): List<Kisi> {
        val (sd, st) = tepiIsi()
        val d = datar + sd
        val semua = d + tegak + st
        val nd = d.size
        val kelompok = gugus(semua.size, { i, j ->
            val a = semua[i]
            val b = semua[j]
            b.tengahX in a.x0 - 3..a.x1 + 3 && a.tengahY in b.y0 - 3..b.y1 + 3
        }) { i -> if (i < nd) nd until semua.size else IntRange.EMPTY }
        return kelompok.map { g -> Kisi(g.filter { it < nd }.map { semua[it] }, g.filter { it >= nd }.map { semua[it] }) }.onEach(::nilai)
    }

    private fun nilai(g: Kisi) {
        if (g.d.size < 2 && g.t.size < 2 || g.d.isEmpty() || g.t.isEmpty()) return
        g.xs = rapatkan(g.t.map { it.tengahX } + listOf(g.d.minOf { it.x0 }, g.d.maxOf { it.x1 }))
        g.ys = rapatkan(g.d.map { it.tengahY } + listOf(g.t.minOf { it.y0 }, g.t.maxOf { it.y1 }))
        val nc = g.xs.size - 1
        val nr = g.ys.size - 1
        if (nc < 1 || nr < 1) return
        val lengkung = bentuk.filter { g.k.memuat(it.tengahX, it.tengahY) }
        fun sekotak(b: Kotak) = g.xs.none { it > b.x0 + 2 && it < b.x1 - 2 } && g.ys.none { it > b.y0 + 2 && it < b.y1 - 2 }
        val teks = hurufDi(g.k)
        val panjang = teks.count { !it.kosong }
        val lurus = isi.filter { b -> g.k.memuat(b.tengahX, b.tengahY) && b.luas > 20 && !adaTeks(b) }
        fun sejajar(b: Kotak) = g.xs.any { abs(it - b.x0) < 4 } && g.xs.any { abs(it - b.x1) < 4 } || g.ys.any { abs(it - b.y0) < 4 } && g.ys.any { abs(it - b.y1) < 4 }
        val satu = nc * nr == 1
        g.grafik = when {
            satu -> panjang < 400 && (lengkung.sumOf { it.luas.toDouble() } > 0.12 * g.k.luas || lengkung.size > 8)
            else -> lengkung.any { !sekotak(it) && (it.luas > 0.08f * g.k.luas || it.lebar > 0.4f * g.k.lebar || it.tinggi > 0.4f * g.k.tinggi) } || lengkung.count { !sekotak(it) } > 12 || lurus.count { !sejajar(it) } > max(1, nr)
        }
        if (g.grafik) return
        if (satu) {
            g.satu = panjang > 0 && g.k.tinggi < 0.6f * l.tinggi
            return
        }
        // Bagan organisasi juga berupa garis bersilang, tetapi kebanyakan tepi selnya kosong.
        var ada = 0
        var total = 0
        for (r in 0..nr) for (c in 0 until nc) { total++; if (garisDi(g.d, true, g.ys[r], g.xs[c], g.xs[c + 1]) != null) ada++ }
        for (c in 0..nc) for (r in 0 until nr) { total++; if (garisDi(g.t, false, g.xs[c], g.ys[r], g.ys[r + 1]) != null) ada++ }
        if (ada < 0.42f * total) g.grafik = panjang < 600 else g.nyata = panjang > 1
    }

    private fun garisDi(g: List<Kotak>, mendatar: Boolean, posisi: Float, a: Float, b: Float): Kotak? {
        var semu: Kotak? = null
        for (k in g) {
            if (abs((if (mendatar) k.tengahY else k.tengahX) - posisi) >= 3.2f) continue
            if (min(if (mendatar) k.x1 else k.y1, b) - max(if (mendatar) k.x0 else k.y0, a) <= 0.6f * (b - a)) continue
            if (!k.semu) return k
            semu = k
        }
        return semu
    }

    private fun rapatkan(v: List<Float>): List<Float> {
        val hasil = ArrayList<Float>()
        for (x in v.sorted()) if (hasil.isEmpty() || x - hasil.last() > 4f) hasil += x
        return hasil
    }

    /** Kotak berwarna yang berjajar atau bertumpuk adalah sel, jadi tepinya diperlakukan sebagai garis. */
    private fun tepiIsi(): Pair<List<Kotak>, List<Kotak>> {
        val calon = isi.filter { it.tinggi > 7 && it.lebar > 9 && it.luas < 0.6f * layar.luas }
        val sel = calon.filter { a ->
            calon.any { b ->
                b !== a && (abs(a.y0 - b.y0) < 2 && abs(a.y1 - b.y1) < 2 && max(a.x0, b.x0) - min(a.x1, b.x1) in -1.5f..4f ||
                    abs(a.x0 - b.x0) < 2.5f && abs(a.x1 - b.x1) < 2.5f && jedaIsi(a, b))
            } || a.lebar > 80 && datar.any { g -> abs(g.x0 - a.x0) < 4 && abs(g.x1 - a.x1) < 4 && jedaIsi(a, g) }
        }.filter { a -> adaTeks(a) || calon.any { b -> b !== a && a.beririsan(b, 3f) && adaTeks(b) } }
        fun g(x0: Float, y0: Float, x1: Float, y1: Float) = Kotak(x0, y0, x1, y1, Kotak.SEMU)
        val d = satukan(sel.flatMap { listOf(g(it.x0, it.y0, it.x1, it.y0), g(it.x0, it.y1, it.x1, it.y1)) }, true)
        val t = satukan(sel.flatMap { listOf(g(it.x0, it.y0, it.x0, it.y1), g(it.x1, it.y0, it.x1, it.y1)) }, false)
        // Tepi yang berimpit dengan garis sungguhan tidak perlu diulang.
        return d.filter { a -> datar.none { abs(it.tengahY - a.y0) < 2 && it.x0 <= a.x0 + 3 && it.x1 >= a.x1 - 3 } } to
            t.filter { a -> tegak.none { abs(it.tengahX - a.x0) < 2 && it.y0 <= a.y0 + 3 && it.y1 >= a.y1 - 3 } }
    }

    private fun jedaIsi(a: Kotak, b: Kotak): Boolean {
        val y0 = min(a.y1, b.y1)
        val y1 = max(a.y0, b.y0)
        return y1 - y0 < 3 || y1 - y0 < 45 && adaTeks(Kotak(a.x0, y0, a.x1, y1))
    }

    // ---- Gambar vektor

    private fun kelompokkan(k: List<Kotak>, sela: Float): List<List<Kotak>> {
        val s = k.sortedBy { it.x0 }
        val maks = FloatArray(s.size)
        for (i in s.indices) maks[i] = max(s[i].x1, if (i > 0) maks[i - 1] else 0f)
        val awal = IntArray(s.size)
        for (i in s.indices) {
            var j = i
            while (j > 0 && maks[j - 1] >= s[i].x0 - sela) j--
            awal[i] = j
        }
        return gugus(s.size, { i, j -> s[i].beririsan(s[j], sela) }) { i -> awal[i] until i }.map { g -> g.map { s[it] } }
    }

    private fun gambarVektor(kisi: List<Kisi>, miring: MutableList<Kotak>) {
        val tabel = kisi.filter { it.nyata }.map { it.k }
        fun dalamTabel(b: Kotak) = tabel.any { it.lebarkan(2f).memuat(b) }
        // Halaman web mencetak butir daftar sebagai lingkaran kecil.
        val butir = bentuk.filter { max(it.lebar, it.tinggi) in 1.5f..9f && min(it.lebar, it.tinggi) > 0.6f * max(it.lebar, it.tinggi) }.filter { b ->
            val p = huruf.filter { it.x > b.x1 && it.x - b.x1 < 26 && b.tengahY in it.dasar - it.ukuran * 0.75f..it.dasar && !it.kosong }.minByOrNull { it.x }
            if (p == null || huruf.any { it.x + it.lebar in b.x0 - 12..b.x0 && abs(it.dasar - p.dasar) < 2 && !it.kosong }) false else {
                huruf.add(huruf.indexOf(p), Huruf("•", b.x0, p.dasar, b.lebar, p.ukuran, p.rupa.copy(tebal = false), b.warna, 0, true))
                true
            }
        }
        bentuk.removeAll(butir.toSet())
        val kosong = isi.filter { k -> k.luas > 16 && !dalamTabel(k) && !adaTeks(k) }
        val benih = bentuk.filter { !dalamTabel(it) } + kosong
        var daerah = (kelompokkan(benih, 7f).map { it.gabungan() } + kisi.filter { it.grafik }.map { it.k })
        val sisa = kisi.filterTo(ArrayList()) { !it.nyata && !it.grafik }
        repeat(12) {
            val awal = daerah
            daerah = daerah.map { r ->
                var k = r
                sisa.removeAll { g ->
                    val lepas = g.xs.isEmpty()
                    val ikut = if (lepas) g.k.beririsan(k, 3f) && max(g.k.lebar, g.k.tinggi) < max(70f, 2.5f * max(k.lebar, k.tinggi)) && !g.d.all { it.semu }
                    else g.k.beririsan(k, 12f) && hurufDi(g.k).count { !it.kosong } < 60
                    if (ikut) k = k.gabung(g.k)
                    ikut
                }
                k
            }
            daerah = kelompokkan(daerah, 5f).map { it.gabungan() }
            if (daerah.size == awal.size && daerah.zip(awal).all { (a, b) -> a.luas == b.luas }) return@repeat
        }
        val tumbuh = ArrayList<Kotak>()
        for (r in daerah) {
            val k = r.jepit(layar)
            if (min(k.lebar, k.tinggi) < 6 || max(k.lebar, k.tinggi) < 8) {
                isi.removeAll { it in kosong && k.memuat(it, 1f) }
            } else if (k.luas < 0.02f * layar.luas && kosong.any { it.luas > 0.95f * k.luas }) {
                // Kotak warna polos kecil, misalnya contoh warna atau pita hiasan.
                isi.removeAll { k.memuat(it, 1f) }
                latar += Foto(k, polos(kosong.maxBy { it.luasIrisan(k) }.warna), true)
            } else tumbuh += k
        }
        // Judul sumbu yang ditulis tegak milik grafik terdekat, biasanya yang di sebelah kanannya.
        for (w in ArrayList(miring)) {
            val i = tumbuh.indices.filter { n ->
                val k = tumbuh[n]
                w.beririsan(k, 28f) && w.luas < 0.5f * k.luas && min(w.y1, k.y1) - max(w.y0, k.y0) > 0.5f * min(w.tinggi, k.tinggi)
            }.minByOrNull { n -> tumbuh[n].let { k -> if (w.tengahX < k.tengahX) k.x0 - w.x1 else 8 + w.x0 - k.x1 } } ?: continue
            tumbuh[i] = tumbuh[i].gabung(w)
            miring.remove(w)
        }
        val ringkas = potong(huruf)
        for (i in tumbuh.indices) if (min(tumbuh[i].lebar, tumbuh[i].tinggi) > 24) repeat(2) {
            var k = tumbuh[i]
            for (p in ringkas) if (p.kotak.beririsan(k, 9f) && p.teks.length < 40 && p.ukuran < 1.25f * ukuranIsi && !KETERANGAN.containsMatchIn(p.teks)) k = k.gabung(p.kotak)
            for (c in citra) if (c.kotak.beririsan(k, 2f) && c.kotak.luas < 0.7f * layar.luas) k = k.gabung(c.kotak)
            tumbuh[i] = k
        }
        for (k in kelompokkan(tumbuh, -1f).map { it.gabungan() }) {
            val dalam = ringkas.filter { k.memuat(it.kotak.tengahX, it.kotak.tengahY) }
            val jumlah = dalam.sumOf { it.teks.length }
            // Label grafik pendek-pendek ikut menjadi gambar. Teks bacaan tetap teks, bentuknya menjadi latar.
            val label = dalam.isEmpty() || jumlah <= 700 && jumlah / dalam.size <= 18 && dalam.maxOf { it.ukuran } <= 1.35f * ukuranIsi
            val aman = (if (label) k.lebarkan(1.5f) else k).jepit(layar)
            val f = wilayah(aman, !label) ?: continue
            val ikon = max(aman.lebar, aman.tinggi) < 24
            if (label) huruf.removeAll { aman.memuat(it.x + it.lebar / 2, it.dasar - it.ukuran * 0.3f) }
            if (label && !ikon) jadi += Foto(aman, f, false) else latar += Foto(aman, f, true)
            fun dalamnya(o: Kotak) = aman.memuat(o.tengahX, o.tengahY) && o.luas < aman.luas * 1.05f
            listOf(datar, tegak, isi, bentuk).forEach { d -> d.removeAll(::dalamnya) }
            citra.removeAll { dalamnya(it.kotak) }
            kisi.filter { dalamnya(it.k) }.forEach { it.nyata = false; it.satu = false }
        }
    }

    // ---- Tabel

    private fun tabelKisi(g: Kisi) {
        if (g.satu && g.d.all { it.semu }) return
        // Judul dari sel berwarna di atas baris yang hanya bergaris datar: satu tabel, disusun oleh tabelGarisDatar.
        if (g.ys.size == 2 && g.t.all { it.semu } && datar.any { it.y0 > g.k.y1 && abs(it.x0 - g.k.x0) < 4 && abs(it.x1 - g.k.x1) < 4 && jedaIsi(g.k, it) }) return
        if (hurufDi(g.k).none { !it.kosong } && jadi.none { g.k.memuat(it.kotak, 2f) }) return
        jadi += buatTabel(g.xs, g.ys, g.d, g.t)
        val k = g.k.lebarkan(2f)
        datar.removeAll { k.memuat(it) }
        tegak.removeAll { k.memuat(it) }
    }

    private fun buatTabel(xs0: List<Float>, ys0: List<Float>, d: List<Kotak>, t: List<Kotak>): Tabel {
        val wilayah = Kotak(xs0.first(), ys0.first(), xs0.last(), ys0.last())
        val utuh = sambung(potong(hurufDi(wilayah)))
        val lorong = lorongAngka(utuh)
        val potongan = utuh.belah(lorong)
        // Kolom tanpa garis tegak dicari dari jeda kosong yang berjajar.
        val xs = ArrayList<Float>()
        for ((a, b) in xs0.zipWithNext()) {
            xs += a
            val sempit = lorong.map { it.x }.filter { it > a + 5 && it < b - 5 }
            val di = potongan.filter { it.kotak.tengahX in a..b }
            val baris = di.groupBy { q -> di.first { abs(it.dasar - q.dasar) < 2.5f }.dasar }.values
            val cukup = baris.size >= 2 && baris.count { it.size >= 2 } >= 0.6f * baris.size
            if (!cukup || baris.filter { it.size >= 2 }.all { r -> r.minBy { it.x0 }.teks.trim() in UANG }) {
                xs += sempit
                continue
            }
            val lebar = celah(di, 5f).filter { it.tengah > a + 5 && it.tengah < b - 5 }.map { it.tengah }
            xs += sahkan(lebar + sempit.filter { x -> lebar.none { abs(it - x) < 6 } }, a, b, di)
        }
        xs += xs0.last()
        val ys = pecahBaris(xs, ys0, potongan)
        val nr = ys.size - 1
        val nc = xs.size - 1
        val asliX = xs0.toSet()
        val asliY = ys0.toSet()

        val adaT = Array(nr) { r -> Array(nc + 1) { c -> garisDi(t, false, xs[c], ys[r], ys[r + 1]) } }
        val adaD = Array(nr + 1) { r -> Array(nc) { c -> garisDi(d, true, ys[r], xs[c], xs[c + 1]) } }
        val lintas = Array(nr) { BooleanArray(nc + 1) }
        val berisi = Array(nr) { BooleanArray(nc) }
        for (p in potongan) {
            val r = (0 until nr).firstOrNull { p.dasar - p.ukuran * 0.3f in ys[it]..ys[it + 1] } ?: continue
            for (c in 0 until nc) if (min(p.x1, xs[c + 1]) - max(p.x0, xs[c]) > 1.5f) berisi[r][c] = true
            for (c in 1 until nc) if (p.x0 < xs[c] - 2 && p.x1 > xs[c] + 2) lintas[r][c] = true
        }
        val porsi = FloatArray(nc + 1) { c -> adaT.count { it[c] != null }.toFloat() / nr }
        fun lebur(r: Int, c: Int) = when {
            adaT[r][c] != null -> false
            lintas[r][c] -> true
            xs[c] in asliX && porsi[c] >= 0.5f -> true
            else -> false
        }
        val bergaris = (1 until nc).count { porsi[it] >= 0.5f } >= 0.5f * (nc - 1)

        val terisi = Array(nr) { BooleanArray(nc) }
        val sel = ArrayList<Sel>()
        val petunjuk = (0 until nc).map { c -> rataKolom(potongan.filter { !it.tebal && it.kotak.tengahX in xs[c]..xs[c + 1] }) }
        val tepiKiri = potongan.mapNotNull { p ->
            val c = (0 until nc).lastOrNull { xs[it] <= p.x0 + 1 } ?: return@mapNotNull null
            (p.x0 - xs[c]).takeIf { it in 0f..9f }
        }.sorted()
        val bantalan = (tepiKiri.getOrNull(tepiKiri.size / 4) ?: 4f).coerceIn(1f, 5.5f)
        for (r in 0 until nr) for (c in 0 until nc) {
            if (terisi[r][c]) continue
            var cs = 1
            while (c + cs < nc && !terisi[r][c + cs] && lebur(r, c + cs)) cs++
            var rs = 1
            while (r + rs < nr && ys[r + rs] in asliY && (c until c + cs).all { !terisi[r + rs][it] && adaD[r + rs][it] == null } &&
                (c + 1 until c + cs).all { adaT[r + rs][it] == null } &&
                (bergaris || (c until c + cs).none { berisi[r][it] } || (c until c + cs).none { berisi[r + rs][it] })
            ) rs++
            for (i in r until r + rs) for (j in c until c + cs) terisi[i][j] = true
            val k = Kotak(xs[c], ys[r], xs[c + cs], ys[r + rs])
            val warna = isi.lastOrNull { it.luasIrisan(k) > 0.55f * k.luas }?.warna
            val dalam = hurufDi(k)
            huruf.removeAll(dalam.toSet())
            val blokDalam = jadi.filter { k.memuat(it.kotak.tengahX, it.kotak.tengahY) }
            jadi.removeAll(blokDalam.toSet())
            val gambar = citra.filter { k.memuat(it.kotak.tengahX, it.kotak.tengahY) && it.kotak.lebar < k.lebar + 6 }
            citra.removeAll(gambar.toSet())
            val foto = gambar.mapNotNull { g -> (perupa.gambar(g, l.nomor) ?: wilayah(g.kotak, true))?.let { Foto(g.kotak, it, false) } }
            val blok = paragraf(
                sambung(potong(dalam)), blokDalam + foto, k.x0 + bantalan, k.x1 - bantalan, warna != null && gelap(warna),
                if (cs == 1) petunjuk[c] else null, true,
            )
            fun nyata(g: Kotak?) = g?.takeIf { !it.semu }
            sel += Sel(
                r, c, rs, cs, k, blok,
                listOf(nyata(adaD[r][c]), nyata(adaT[r][c + cs]), nyata(adaD[r + rs][c]), nyata(adaT[r][c])),
                warna, posisiTegak(k, blok),
            )
        }
        isi.removeAll { wilayah.lebarkan(3f).memuat(it.tengahX, it.tengahY) && it.luas <= wilayah.luas * 1.1f }
        return Tabel(wilayah, xs.zipWithNext { a, b -> b - a }, ys.zipWithNext { a, b -> b - a }, sel, bantalan)
    }

    private fun posisiTegak(k: Kotak, blok: List<Blok>): Char {
        if (blok.isEmpty()) return 't'
        val atas = blok.minOf { it.kotak.y0 } - k.y0
        val bawah = k.y1 - blok.maxOf { it.kotak.y1 }
        return when {
            atas + bawah < 6 || abs(atas - bawah) < 0.3f * (atas + bawah) -> 'm'
            bawah < 0.35f * atas -> 'b'
            else -> 't'
        }
    }

    /** Tabel yang barisnya tidak bergaris: baris ditebak dari garis dasar yang sejajar di beberapa kolom. */
    private fun pecahBaris(xs: List<Float>, ys: List<Float>, potongan: List<Potongan>): List<Float> {
        if (xs.size <= 2) return ys
        val hasil = arrayListOf(ys[0])
        for ((a, b) in ys.zipWithNext()) {
            val di = potongan.filter { it.dasar - it.ukuran * 0.3f in a..b }
            fun kolom(p: Potongan) = xs.indexOfLast { it <= p.kotak.tengahX }.coerceIn(0, xs.size - 2)
            val dasar = di.groupBy { p -> di.first { abs(it.dasar - p.dasar) < 2f }.dasar }
            val jangkar = dasar.filter { (_, p) -> p.map(::kolom).distinct().size >= 2 }.keys.sorted()
            val pendek = di.count { p -> p.lebar < 0.8f * (xs[kolom(p) + 1] - xs[kolom(p)]) }
            val lebarSejajar = dasar.values.count { p -> p.map(::kolom).distinct().size >= 3 }
            val lengkap = xs.size >= 4 && dasar.size >= 2 && dasar.values.all { p -> p.map(::kolom).distinct().size == xs.size - 1 }
            val baris = lengkap || jangkar.size >= 4 && pendek > 0.6f * di.size && ys.size <= 5 ||
                jangkar.size >= 2 && lebarSejajar >= 0.75f * dasar.size && pendek > 0.7f * di.size
            if (baris) for (y in jangkar.drop(1)) {
                val bawah = di.filter { it.dasar < y - 2 }.maxOf { it.bawah }
                val atas = di.filter { abs(it.dasar - y) < 2 }.minOf { it.atas }
                val t = (bawah + atas) / 2
                if (t > hasil.last() + 4 && t < b - 4) hasil += t
            }
            hasil += b
        }
        return hasil
    }

    private class Celah(val a: Float, val b: Float) {
        val tengah get() = (a + b) / 2
    }

    /** Jeda tegak yang kosong di hampir semua baris. */
    private fun celah(p: List<Potongan>, minimal: Float): List<Celah> {
        if (p.size < 3) return emptyList()
        val x0 = p.minOf { it.x0 }.toInt()
        val tutup = IntArray(max(1, p.maxOf { it.x1 }.toInt() + 2 - x0))
        for (q in p) for (x in (q.x0.toInt() - x0)..(q.x1.toInt() - x0).coerceAtMost(tutup.lastIndex)) tutup[x]++
        val baris = p.map { (it.dasar / 3).toInt() }.distinct().size
        val batas = (baris * 0.12f).toInt()
        val hasil = ArrayList<Celah>()
        var mulai = -1
        for (x in tutup.indices) {
            if (tutup[x] <= batas) { if (mulai < 0) mulai = x } else {
                if (mulai > 0) {
                    val c = Celah(x0 + mulai.toFloat(), x0 + x.toFloat())
                    if (x - mulai >= minimal || x - mulai >= 2 && seragam(p, c.tengah)) hasil += c
                }
                mulai = -1
            }
        }
        return hasil
    }

    /**
     * Judul rata kiri di atas angka rata kanan bukan dua kolom, walau tidak bersinggungan.
     * Sebuah batas hanya berlaku bila ada baris yang terisi di kedua sisinya.
     */
    private fun sahkan(batas: List<Float>, kiri: Float, kanan: Float, p: List<Potongan>): List<Float> {
        val x = batas.sorted().toMutableList()
        val baris = p.groupBy { (it.dasar / 3).roundToInt() }.values
        var i = 0
        while (i < x.size) {
            val a = if (i == 0) kiri else x[i - 1]
            val b = if (i == x.lastIndex) kanan else x[i + 1]
            val perlu = baris.any { r -> r.any { it.kotak.tengahX in a..x[i] } && r.any { it.kotak.tengahX in x[i]..b } }
            if (perlu) i++ else x.removeAt(i)
        }
        return x
    }

    /** Celah sempit tetap dihitung batas kolom bila hampir semua baris memang terputus di sana. */
    private fun seragam(p: List<Potongan>, x: Float): Boolean {
        val baris = p.groupBy { (it.dasar / 3).roundToInt() }.values
        val putus = baris.count { b ->
            val a = b.filter { it.x1 <= x + 1 }.maxOfOrNull { it.x1 } ?: return@count false
            val z = b.filter { it.x0 >= x - 1 }.minOfOrNull { it.x0 } ?: return@count false
            z - a in 5f..60f
        }
        return putus >= 3 && putus >= 0.6f * baris.size && p.none { it.x0 < x - 1 && it.x1 > x + 1 }
    }

    class Petunjuk(val rata: Char, val tepi: Float)

    /** Perataan satu kolom tabel, dinilai dari semua isinya sekaligus. */
    private fun rataKolom(p: List<Potongan>): Petunjuk? {
        if (p.size < 2) return null
        fun sebar(v: List<Float>): Float { val s = v.sorted(); return s[(s.size * 9) / 10] - s[s.size / 10] }
        val k = p.map { it.x0 }
        val r = p.map { it.x1 }
        val t = p.map { it.kotak.tengahX }
        val a = sebar(k)
        val b = sebar(r)
        val c = sebar(t)
        return when {
            a <= 1.6f && a <= b + 0.3f && !(b <= 1.6f && p.count { q -> q.teks.count { it.isDigit() } * 2 > q.teks.length } * 2 > p.size) -> Petunjuk('l', k.sorted()[k.size / 2])
            b <= 1.6f -> Petunjuk('r', r.sorted()[r.size / 2])
            c <= 2f -> Petunjuk('c', t.sorted()[t.size / 2])
            else -> null
        }
    }

    /** Tabel yang hanya punya garis datar atau baris berwarna; kolomnya terlihat dari jeda teks. */
    private fun tabelGarisDatar() {
        val (sd, st) = tepiIsi()
        val sisa = ArrayList((datar + sd).sortedBy { it.y0 })
        while (sisa.size >= 2) {
            val a = sisa.removeAt(0)
            val grup = arrayListOf(a)
            for (b in sisa) if (abs(b.x0 - a.x0) < 5 && abs(b.x1 - a.x1) < 5 && b.y0 - grup.last().y0 < 0.6f * l.tinggi) grup += b
            if (grup.size < 2 || a.lebar < 60) continue
            val k = grup.gabungan()
            val p = sambung(potong(hurufDi(k)))
            if (p.size < 4 || p.any { it.x0 < k.x0 - 12 || it.x1 > k.x1 + 12 }) continue
            val baris = p.groupBy { q -> p.first { abs(it.dasar - q.dasar) < 2.5f }.dasar }
            val sela = celah(p, 5f).filter { it.tengah > k.x0 + 8 && it.tengah < k.x1 - 8 }
            if (sela.isEmpty() || baris.size < 2 || baris.values.count { it.size >= 2 } < baris.size * 0.6f) continue
            // Tepi sel berwarna di judul lebih tepat daripada tengah jeda.
            val tepi = st.filter { it.tengahY in k.y0..k.y1 }.map { it.tengahX }
            val xs = listOf(k.x0) + sahkan(sela.map { c -> tepi.firstOrNull { it > c.a - 3 && it < c.b + 3 } ?: c.tengah }, k.x0, k.x1, p) + k.x1
            if (xs.size < 3) continue
            val ys = rapatkan(grup.map { it.tengahY })
            if (ys.size < 2) continue
            jadi += buatTabel(xs, barisDalam(ys, p, xs), grup, emptyList())
            datar.removeAll(grup.toSet())
            sisa.removeAll(grup.toSet())
        }
    }

    /** Sisipkan batas baris di antara garis datar bila satu ruang memuat beberapa baris tabel. */
    private fun barisDalam(ys: List<Float>, p: List<Potongan>, xs: List<Float>): List<Float> {
        val hasil = arrayListOf(ys[0])
        for ((a, b) in ys.zipWithNext()) {
            val di = p.filter { it.dasar - it.ukuran * 0.3f in a..b }
            val mulai = di.map { it.dasar }.sorted().fold(ArrayList<Float>()) { h, y -> if (h.isEmpty() || y - h.last() > 2.5f) h += y; h }
                .filter { y -> di.filter { abs(it.dasar - y) < 2.5f }.let { s -> s.any { it.x0 < xs[1] } || s.size * 2 >= xs.size - 1 } }
            for (y in mulai.drop(1)) {
                val bawah = di.filter { it.dasar < y - 2.5f }.maxOf { it.bawah }
                val atas = di.filter { abs(it.dasar - y) < 2.5f }.minOf { it.atas }
                val t = (bawah + atas) / 2
                if (t > hasil.last() + 4 && t < b - 4) hasil += t
            }
            hasil += b
        }
        return hasil
    }

    // ---- Kotak berwarna dan gambar

    private fun kotakBerisiTeks() {
        for (k in isi.sortedBy { it.luas }) {
            if (k !in isi || k.lebar < 24 || k.tinggi < 6) continue
            val di = hurufDi(k)
            if (di.none { !it.kosong }) continue
            if (k.luas > 0.5f * layar.luas) {
                latar += Foto(k, polos(k.warna), true)
                isi.remove(k)
                continue
            }
            val dasar = di.filter { !it.kosong }.map { it.dasar }
            if (k.lebar > 90 && dasar.max() - dasar.min() < 3 && sambung(potong(di)).size >= 2) {
                pita += k
                isi.remove(k)
                continue
            }
            huruf.removeAll(di.toSet())
            val blokDalam = jadi.filter { k.memuat(it.kotak.tengahX, it.kotak.tengahY) }
            jadi.removeAll(blokDalam.toSet())
            val tepi = tegak.firstOrNull { it.x1 > k.x0 - 3 && it.x0 < k.x0 + 5 && it.y0 < k.y0 + 4 && it.y1 > k.y1 - 4 }
            if (tepi != null) tegak.remove(tepi)
            val b = aliran(sambung(potong(di)), blokDalam, k.x0 + 4, k.x1 - 4, 2, gelap(k.warna))
            jadi += Tabel(k, listOf(k.lebar), listOf(k.tinggi), listOf(Sel(0, 0, 1, 1, k, b, listOf(null, null, null, tepi), k.warna, posisiTegak(k, b))), 4f)
            isi.remove(k)
        }
    }

    private fun tempatkanGambar() {
        // Sebagian program memotong satu foto menjadi banyak lajur.
        for (g in kelompokkan(citra.map { it.kotak }, 0.8f).filter { it.size >= 3 }) {
            val k = g.gabungan()
            val f = wilayah(k, true) ?: continue
            citra.removeAll { it.kotak in g }
            pasang(k, f)
        }
        for (c in citra) {
            if (c.kotak.lebar < 5 || c.kotak.tinggi < 5) continue
            val f = (if (l.putaran == 0) perupa.gambar(c, l.nomor) else null) ?: wilayah(c.kotak, true) ?: continue
            pasang(c.kotak, f)
        }
    }

    private fun pasang(k: Kotak, f: String) {
        val tertimpa = hurufDi(k).count { !it.kosong } + jadi.count { it !is Foto && it.kotak.luasIrisan(k) > 100 } * 20
        val ikon = max(k.lebar, k.tinggi) < 24
        if (tertimpa > 3 || ikon || k.luas > 0.7f * layar.luas) latar += Foto(k, f, true) else jadi += Foto(k, f, false)
    }

    // ---- Aliran: kolom dan urutan baca

    private class Sela(val x0: Float, val x1: Float, val y0: Float, val y1: Float, val koran: Boolean)

    private fun aliran(p: List<Potongan>, b: List<Blok>, kiri: Float, kanan: Float, dalam: Int, gelap: Boolean): List<Blok> {
        if (p.isEmpty() && b.isEmpty()) return emptyList()
        val s = (if (dalam < 4 && kanan - kiri > 150) cariSela(p, b) else null)
            ?: return paragraf(p, b, kiri, kanan, gelap, null, dalam >= 2)
        val x = (s.x0 + s.x1) / 2
        fun atas(k: Kotak) = k.tengahY < s.y0
        fun bawah(k: Kotak) = k.tengahY > s.y1
        val tp = p.filter { !atas(it.kotak) && !bawah(it.kotak) }
        val tb = b.filter { !atas(it.kotak) && !bawah(it.kotak) }
        val (kp, np) = tp.partition { it.kotak.tengahX < x }
        val (kb, nb) = tb.partition { it.kotak.tengahX < x }
        val kotakKiri = (kp.map { it.kotak } + kb.map { it.kotak }).gabungan()
        val kotakKanan = (np.map { it.kotak } + nb.map { it.kotak }).gabungan()
        val batasKiri = min(kiri, kotakKiri.x0)
        val batasKanan = max(kanan, kotakKanan.x1)
        val k = Kotak(batasKiri, min(kotakKiri.y0, kotakKanan.y0), batasKanan, max(kotakKiri.y1, kotakKanan.y1))
        val isiKiri = aliran(kp, kb, batasKiri, s.x0, dalam + 1, gelap)
        val isiKanan = aliran(np, nb, s.x1, batasKanan, dalam + 1, gelap)
        val lanjutan = (isiKanan.singleOrNull() as? Berkolom)?.kolom
        val kolom = listOf(Kotak(batasKiri, k.y0, s.x0, k.y1) to isiKiri) + (lanjutan ?: listOf(Kotak(s.x1, k.y0, batasKanan, k.y1) to isiKanan))
        val lebar = kolom.map { it.first.lebar }
        val tengah = if (s.koran && dalam <= 1 && lebar.max() < 1.15f * lebar.min()) Berkolom(k, kolom)
        else jajar(k, listOf(Kotak(batasKiri, k.y0, x, k.y1) to isiKiri, Kotak(x, k.y0, batasKanan, k.y1) to isiKanan))
        return aliran(p.filter { atas(it.kotak) }, b.filter { atas(it.kotak) }, kiri, kanan, dalam, gelap) + tengah +
            aliran(p.filter { bawah(it.kotak) }, b.filter { bawah(it.kotak) }, kiri, kanan, dalam, gelap)
    }

    /** Susunan berdampingan sebagai tabel satu baris tanpa garis. */
    private fun jajar(k: Kotak, bagian: List<Pair<Kotak, List<Blok>>>) = Tabel(
        k, bagian.map { it.first.lebar }, listOf(k.tinggi),
        bagian.mapIndexed { c, (q, isi) -> Sel(0, c, 1, 1, Kotak(q.x0, k.y0, q.x1, k.y1), isi, listOf(null, null, null, null), null, 't') }, 0f,
    )

    /** Cari jeda tegak yang memisahkan dua kolom teks, bukan kolom tabel. */
    private fun cariSela(p: List<Potongan>, b: List<Blok>): Sela? {
        if (p.size < 6 || p.size > 1500) return null
        val calon = HashMap<Int, Int>()
        val urut = p.sortedBy { it.dasar }
        for (a in urut) {
            val tetangga = urut.filter { it.x0 > a.x1 && it.atas < a.bawah - 2 && it.bawah > a.atas + 2 }.minByOrNull { it.x0 } ?: continue
            if (tetangga.x0 - a.x1 >= 9f) calon.merge(((tetangga.x0 + a.x1) / 8).toInt(), 1, Int::plus)
        }
        for (f in b) if (f is Foto && f.kotak.tinggi > 90) {
            calon.merge(((f.kotak.x1 + 6) / 4).toInt(), 3, Int::plus)
            calon.merge(((f.kotak.x0 - 6) / 4).toInt(), 3, Int::plus)
        }
        // Kolom yang tingginya berbeda jarang sebaris, jadi tepi kiri yang sering muncul ikut dicoba.
        p.groupBy { (it.x0 / 4).toInt() }.filter { it.value.size >= 4 }.forEach { (x, v) -> calon.merge(x - 1, v.size / 2, Int::plus) }
        val y0 = min(p.minOf { it.atas }, b.minOfOrNull { it.kotak.y0 } ?: Float.MAX_VALUE)
        val y1 = max(p.maxOf { it.bawah }, b.maxOfOrNull { it.kotak.y1 } ?: 0f)
        val kotak = p.map { it.kotak } + b.map { it.kotak }
        var terbaik: Sela? = null
        var nilai = 0f
        for ((c, _) in calon.entries.sortedByDescending { it.value }.take(14)) {
            val x = c * 4f + 2
            var atas = y0 - 1
            for (g in kotak.filter { it.x0 < x - 1 && it.x1 > x + 1 }.sortedBy { it.y0 } + Kotak(0f, y1 + 1, 0f, y1 + 1)) {
                if (g.y0 > atas + 30) {
                    val s = nilaiSela(p, b, x, atas, g.y0)
                    if (s != null && s.second > nilai) { terbaik = s.first; nilai = s.second }
                }
                atas = max(atas, g.y1)
            }
        }
        return terbaik
    }

    private fun nilaiSela(p: List<Potongan>, b: List<Blok>, x: Float, y0: Float, y1: Float): Pair<Sela, Float>? {
        val di = p.filter { it.kotak.tengahY in y0..y1 }
        val (kiri, kanan) = di.partition { it.x1 <= x + 1 }
        val (fKiri, fKanan) = b.filter { it.kotak.tengahY in y0..y1 }.partition { it.kotak.x1 <= x + 1 }
        fun baris(q: List<Potongan>) = q.map { it.dasar }.sorted().fold(ArrayList<Float>()) { h, y -> if (h.isEmpty() || y - h.last() > 2f) h += y; h }
        val bk = baris(kiri)
        val bn = baris(kanan)
        val x0 = max(kiri.maxOfOrNull { it.x1 } ?: 0f, fKiri.maxOfOrNull { it.kotak.x1 } ?: 0f)
        val x1 = min(kanan.minOfOrNull { it.x0 } ?: l.lebar, fKanan.minOfOrNull { it.kotak.x0 } ?: l.lebar)
        if (x1 - x0 < 7f) return null
        val tinggi = y1 - y0
        fun sela(koran: Boolean) = Sela(x0, x1, y0, y1, koran) to tinggi * min(max(bk.size, 1), max(bn.size, 1)) * if (koran) 1.5f else 1f
        // Foto besar di satu sisi, bacaan di sisi lain.
        val besarKiri = fKiri.any { it is Foto && it.kotak.tinggi > 110 }
        val besarKanan = fKanan.any { it is Foto && it.kotak.tinggi > 110 }
        if (kiri.isEmpty() && besarKiri && bn.size >= 7 || kanan.isEmpty() && besarKanan && bk.size >= 7) return sela(false)
        if (bk.size < 4 || bn.size < 4) return null
        val rk = kerapatan(kiri)
        val rn = kerapatan(kanan)
        val sebaris = bk.count { y -> bn.any { abs(it - y) < 1.2f } }.toFloat() / min(bk.size, bn.size)
        return when {
            rk >= 0.62f && rn >= 0.62f -> sela(true)
            sebaris < 0.45f && rk > 0.2f && rn > 0.2f -> sela(false)
            else -> null
        }
    }

    /** Seberapa penuh baris mengisi kolomnya. Teks koran di atas 0,7; isi tabel jauh di bawahnya. */
    private fun kerapatan(p: List<Potongan>): Float {
        val batas = listOf(p.minOf { it.x0 } - 1) + celah(p, 8f).map { it.tengah } + (p.maxOf { it.x1 } + 1)
        val nilai = batas.zipWithNext().mapNotNull { (a, b) ->
            val q = p.filter { it.kotak.tengahX in a..b }
            if (q.isEmpty()) null else {
                val lebar = q.maxOf { it.x1 } - q.minOf { it.x0 }
                if (lebar < 80) 0f else (q.sumOf { it.lebar.toDouble() } / q.size / lebar).toFloat()
            }
        }
        return nilai.minOrNull() ?: 0f
    }

    // ---- Paragraf

    private class Baris(p: List<Potongan>) {
        val p = p.sortedBy { it.x0 }
        val utama = p.maxBy { it.huruf.size }
        val x0 = p.minOf { it.x0 }
        val x1 = p.maxOf { it.x1 }
        val lebar get() = x1 - x0
        val tengah get() = (x0 + x1) / 2
        val dasar = utama.dasar
        val ukuran = utama.ukuran
        val teks = this.p.joinToString(" ") { it.teks }
        val tebal = p.all { it.tebal }
        val penanda = PENANDA.find(teks)?.value?.trimEnd()
        /** Ujung butir atau nomor. */
        var xPenanda = x0
            private set
        /** Awal teks sesudah butir atau nomor. */
        val xIsi: Float = if (penanda == null) x0 else {
            var n = 0
            var x = x0
            luar@ for (q in this.p) for (h in q.huruf) {
                if (n >= penanda.length && !h.kosong) { x = h.x; break@luar }
                if (!h.kosong) { n += h.teks.length; xPenanda = h.x + h.lebar }
            }
            x
        }
        val kataAwal: Float = this.p[0].huruf.let { h ->
            val n = h.indexOfFirst { it.kosong }.let { if (it < 0) h.size else it }
            if (n == 0) 0f else h[n - 1].x + h[n - 1].lebar - h[0].x
        }
    }

    /** Sifat sekelompok baris berurutan: seberapa jauh ke kanan, dan rata ke mana. */
    private class Ruas(val tepi: Float, val lebar: Float, val rata: Char)

    private fun ruas(r: List<Baris>, kiri: Float, kanan: Float): Ruas {
        val maks = r.maxOf { it.x1 }
        val awal = r.minOf { it.x0 }
        fun porsi(v: List<Float>, e: Float) = v.maxOf { a -> v.count { abs(it - a) < e } }.toFloat() / v.size
        val pk = porsi(r.map { it.x0 }, 2f)
        val pc = porsi(r.map { it.tengah }, 2.5f)
        val pr = porsi(r.map { it.x1 }, 1.8f)
        val rata = when {
            r.size < 2 -> 'l'
            r.size == 2 -> if (pk == 1f) 'l' else if (pc == 1f) 'c' else if (pr == 1f && abs(r[0].x0 - r[1].x0) > r[0].ukuran) 'r' else 'l'
            pk >= 0.5f -> 'l'
            pc >= 0.7f && pc > pr -> 'c'
            pr >= 0.7f -> 'r'
            else -> 'l'
        }
        // Baris yang ujungnya compang-camping sengaja dipotong penulisnya, misalnya alamat.
        val rapi = r.size >= 2 && (maks > kanan - 0.12f * (kanan - kiri) || r.size >= 4 && maks - awal > 13 * r[0].ukuran &&
            r.count { it.x1 >= maks - 0.15f * (maks - awal) } >= 0.6f * (r.size - 1))
        return Ruas(if (rapi) maks else kanan, r.maxOf { it.lebar }, rata)
    }

    private fun paragraf(
        p: List<Potongan>, b: List<Blok>, kiri: Float, kanan: Float, gelap: Boolean, petunjuk: Petunjuk?, sel: Boolean,
    ): List<Blok> {
        val hasil = ArrayList<Blok>(b)
        val baris = ArrayList<Baris>()
        var kumpul = ArrayList<Potongan>()
        for (q in (if (sel) p else pisahRumus(p, hasil, kiri)).sortedBy { it.dasar }) {
            if (kumpul.isNotEmpty() && q.dasar - kumpul.maxBy { it.huruf.size }.dasar > 0.35f * max(q.ukuran, kumpul[0].ukuran)) {
                baris += Baris(kumpul)
                kumpul = ArrayList()
            }
            kumpul += q
        }
        if (kumpul.isNotEmpty()) baris += Baris(kumpul)

        val sisa = if (sel) baris else tabelTanpaGaris(baris, hasil, kanan)
        val sifat = arrayOfNulls<Ruas>(sisa.size)
        var i = 0
        while (i < sisa.size) {
            var j = i
            while (j + 1 < sisa.size && abs(sisa[j + 1].ukuran - sisa[i].ukuran) < 0.6f && sisa[j + 1].dasar - sisa[j].dasar < 1.9f * sisa[i].ukuran &&
                sisa[j + 1].tebal == sisa[j].tebal
            ) j++
            val r = ruas(sisa.subList(i, j + 1), kiri, kanan)
            for (n in i..j) sifat[n] = r
            i = j + 1
        }
        val jarakUmum = sisa.zipWithNext().filter { (a, c) -> abs(a.ukuran - c.ukuran) < 0.4f }
            .map { (a, c) -> ((c.dasar - a.dasar) / a.ukuran * 20).toInt() }.filter { it in 16..44 }
            .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key?.div(20f) ?: 1.3f

        var n = 0
        while (n < sisa.size) {
            val grup = arrayListOf(sisa[n])
            while (n + grup.size < sisa.size) {
                val c = sisa[n + grup.size]
                val a = grup.last()
                if (hasil.any { it.kotak.tengahY in a.dasar..c.dasar && it.kotak.x0 < c.x1 && it.kotak.x1 > c.x0 }) break
                if (!lanjut(grup, a, c, sisa.getOrNull(n + grup.size + 1), sifat[n + grup.size - 1]!!, jarakUmum, kiri, kanan)) break
                grup += c
            }
            val dekat = min(
                sisa.getOrNull(n + grup.size)?.let { it.dasar - grup.last().dasar } ?: 1e6f,
                if (n > 0) grup[0].dasar - sisa[n - 1].dasar else 1e6f,
            )
            hasil += buatParagraf(grup, kiri, kanan, sifat[n]!!, gelap, petunjuk, sel, dekat)
            n += grup.size
        }
        pasangPalang(hasil)
        return if (sel) hasil.sortedBy { it.kotak.y0 } else rapikanGambar(sejajarkan(hasil, kiri, kanan))
    }

    /** Rumus yang berdiri sendiri disimpan sebagai gambar: pecahan dan tanda akar tidak bisa ditulis sebagai teks biasa. */
    private fun pisahRumus(p: List<Potongan>, hasil: MutableList<Blok>, kiri: Float): List<Potongan> {
        if (p.none { q -> q.huruf.any { it.rumus } }) return p
        class Pita(val p: ArrayList<Potongan>, var bawah: Float, var rumus: Boolean = false)
        val pita = ArrayList<Pita>()
        for (q in p.sortedBy { it.atas }) {
            val a = pita.lastOrNull()
            if (a != null && q.atas < a.bawah - 0.15f * q.ukuran) {
                a.p += q
                a.bawah = max(a.bawah, q.bawah)
            } else pita += Pita(arrayListOf(q), q.bawah)
        }
        for (a in pita) {
            val h = a.p.flatMap { it.huruf }.filter { !it.kosong }
            val k = a.p.map { it.kotak }.gabungan()
            if (k.x0 < kiri + 1.5f * ukuranIsi || h.none { it.rumus }) continue
            val pecahan = a.p.size >= 2 && datar.any { g -> k.memuat(g, 2f) && g.lebar > 4 && a.p.any { it.dasar < g.y0 && it.x0 < g.x1 && it.x1 > g.x0 } && a.p.any { it.dasar > g.y1 && it.x0 < g.x1 && it.x1 > g.x0 } }
            a.rumus = h.count { it.rumus } > 0.26f * h.size || pecahan
        }
        val sisa = ArrayList<Potongan>()
        var i = 0
        while (i < pita.size) {
            val a = pita[i++]
            if (!a.rumus) { sisa += a.p; continue }
            while (i < pita.size && pita[i].rumus && pita[i].p.minOf { it.atas } - a.bawah < 1.2f * ukuranIsi) {
                a.p += pita[i].p
                a.bawah = max(a.bawah, pita[i++].bawah)
            }
            val k = a.p.map { it.kotak }.gabungan().let { k -> datar.filter { k.lebarkan(3f).memuat(it) }.fold(k) { x, g -> x.gabung(g) } }.lebarkan(1.5f).jepit(layar)
            val f = wilayah(k, false)
            if (f == null) { sisa += a.p; continue }
            datar.removeAll { k.memuat(it) }
            hasil += Foto(k, f, false)
        }
        return sisa
    }

    /** Garis tegak di sebelah kiri paragraf, seperti pada kutipan. */
    private fun pasangPalang(blok: List<Blok>) {
        for (g in ArrayList(tegak)) {
            if (g.tinggi < 9) continue
            val di = blok.filter { it is Paragraf && it.kotak.tengahY in g.y0 - 2..g.y1 + 2 && it.kotak.x0 - g.x1 in 0f..40f }
            if (di.isEmpty()) continue
            di.forEach { (it as Paragraf).palang = g }
            tegak.remove(g)
        }
    }

    /** Kotak atau tabel yang berdampingan disatukan dalam satu baris, supaya tidak menumpuk ke bawah. */
    private fun sejajarkan(blok: List<Blok>, kiri: Float, kanan: Float): List<Blok> {
        val s = blok.sortedBy { it.kotak.y0 }
        if (s.none { it is Tabel }) return s
        val g = gugus(s.size, { i, j ->
            val a = s[i]
            val c = s[j]
            (a is Tabel || c is Tabel) && min(a.kotak.y1, c.kotak.y1) - max(a.kotak.y0, c.kotak.y0) > 0.4f * min(a.kotak.tinggi, c.kotak.tinggi) &&
                (a.kotak.x1 <= c.kotak.x0 + 3 || c.kotak.x1 <= a.kotak.x0 + 3)
        }) { i -> 0 until i }
        return g.flatMap { n ->
            val di = n.map { s[it] }
            if (di.size < 2) return@flatMap di
            // Bagi menjadi lajur: blok yang x-nya bertumpuk masuk lajur yang sama.
            val lajur = kelompokkan(di.map { Kotak(it.kotak.x0, 0f, it.kotak.x1, 1f) }, -1f).map { q -> q.gabungan() }.sortedBy { it.x0 }
            if (lajur.size < 2) return@flatMap di
            val k = di.map { it.kotak }.gabungan()
            val batas = listOf(min(kiri, k.x0)) + lajur.zipWithNext { a, c -> (a.x1 + c.x0) / 2 } + max(kanan, k.x1)
            listOf(jajar(Kotak(batas.first(), k.y0, batas.last(), k.y1), batas.zipWithNext { a, c ->
                Kotak(a, k.y0, c, k.y1) to di.filter { it.kotak.tengahX in a..c }
            }))
        }.sortedBy { it.kotak.y0 }
    }

    /** Gambar yang berdampingan dengan teks dibiarkan di tempatnya, teks mengalir di sebelahnya. */
    private fun rapikanGambar(blok: List<Blok>): List<Blok> {
        val hasil = ArrayList(blok)
        for (f in blok.filterIsInstance<Foto>()) {
            val samping = hasil.any { it !is Foto && min(it.kotak.y1, f.kotak.y1) - max(it.kotak.y0, f.kotak.y0) > 0.45f * min(it.kotak.tinggi, f.kotak.tinggi) }
            if (samping) {
                hasil.remove(f)
                latar += Foto(f.kotak, f.berkas, true)
            }
        }
        return hasil
    }

    /** Apakah baris [c] sambungan alami dari [a], bukan baris baru yang disengaja. */
    private fun lanjut(grup: List<Baris>, a: Baris, c: Baris, d: Baris?, r: Ruas, jarakUmum: Float, kiri: Float, kanan: Float): Boolean {
        val u = a.ukuran
        if (abs(c.ukuran - u) > 0.06f * u + 0.3f || c.p.size > 1 || c.penanda != null) return false
        if (a.p.size > 1 && !(grup.size == 1 && a.penanda != null && a.p.size == 2)) return false
        val jarak = c.dasar - a.dasar
        if (grup.size >= 2) {
            if (abs(jarak - (a.dasar - grup[grup.size - 2].dasar)) > 0.12f * u + 0.4f) return false
        } else if (jarak > max(jarakUmum * 1.1f, 1.22f) * u + 0.4f || jarak > 2.2f * u) return false
        if (a.tebal && !c.tebal && grup.all { it.tebal }) return false
        val e = 0.35f * u + 1
        // Kalimat panjang hampir tidak pernah rata kanan, jadi tiap barisnya memang berdiri sendiri.
        if (r.rata == 'r' && r.lebar < 20 * u) return false
        if (r.rata != 'l') {
            // Rata tengah atau kanan: baris hanya disebut penuh bila selebar baris terpanjang.
            val sejajar = if (r.rata == 'c') abs(a.tengah - c.tengah) < e else abs(a.x1 - c.x1) < 2
            return sejajar && r.lebar > 0.55f * (kanan - kiri) && a.lebar + c.kataAwal + 0.25f * u > 0.97f * r.lebar
        }
        if (a.x1 + c.kataAwal + 0.22f * u < r.tepi - 0.02f * (r.tepi - a.x0)) return false
        // Baris yang jauh lebih pendek dari ruangnya sengaja diputus, walau kata berikutnya panjang (misalnya alamat email).
        if (r.tepi - a.x0 > 14 * u && a.lebar < 0.55f * (r.tepi - a.x0)) return false
        val patokan = if (grup.size >= 2) grup[1].x0 else if (a.penanda != null) a.xIsi else a.x0
        if (abs(c.x0 - patokan) < e) return true
        if (grup.size > 1) return false
        // Baris pertama menjorok ke dalam, atau nomor tanpa gantungan.
        if (a.x0 - c.x0 in 0f..7 * u && c.lebar > 0.3f * (r.tepi - c.x0)) return true
        if (a.penanda != null && c.x0 in a.x0 - e..a.xIsi + e) return true
        // Baris kedua dan seterusnya menggantung, seperti pada daftar pustaka.
        if (c.x0 - a.x0 in 0.8f * u..6 * u && a.x1 > r.tepi - 2 * u &&
            (d == null || d.dasar - c.dasar > 2.2f * u || abs(d.x0 - c.x0) < e || abs(d.x0 - a.x0) < e)
        ) return true
        return abs(a.tengah - c.tengah) < e && a.x0 > kiri + e
    }

    private fun buatParagraf(
        g: List<Baris>, kiri: Float, kanan: Float, r: Ruas, gelap: Boolean, petunjuk: Petunjuk?, sel: Boolean, dekat: Float,
    ): Paragraf {
        val a = g[0]
        val u = a.ukuran
        val lebar = kanan - kiri
        val x0 = g.minOf { it.x0 }
        val x1 = g.maxOf { it.x1 }
        val lain = g.drop(1)
        val patokan = when {
            lain.isEmpty() -> if (a.penanda != null && a.xIsi - a.x0 < 6 * u) a.xIsi else a.x0
            else -> lain.map { it.x0 }.sorted().let { v -> v.maxBy { q -> v.count { abs(it - q) < 2 } } }
        }
        val selaKiri = a.x0 - kiri
        val selaKanan = kanan - a.x1
        val bertab = a.p.size > 1
        val rata: Char = when {
            bertab || a.penanda != null && lain.isEmpty() -> 'l'
            petunjuk != null && petunjuk.rata == 'r' && g.all { abs(it.x1 - petunjuk.tepi) < 2.5f } -> 'r'
            petunjuk != null && petunjuk.rata == 'c' && g.all { abs(it.tengah - petunjuk.tepi) < 3f } -> 'c'
            petunjuk != null && petunjuk.rata == 'l' && g.all { abs(it.x0 - petunjuk.tepi) < 2.5f } -> 'l'
            lain.isEmpty() -> when {
                r.rata == 'r' && abs(a.x1 - r.tepi) < 3 -> 'r'
                abs(selaKiri - selaKanan) < 3 + 0.02f * lebar && selaKiri > (if (sel) 0.03f else 0.06f) * lebar -> 'c'
                selaKanan < 3 && selaKiri > (if (sel) 0.12f else 0.3f) * lebar -> 'r'
                else -> 'l'
            }
            lain.count { abs(it.x0 - patokan) < 2.2f } >= 0.7f * lain.size -> {
                val badan = g.dropLast(1)
                val rapat = badan.count { abs(it.x1 - x1) < 1.8f } >= 0.8f * badan.size && (badan.size >= 2 || x1 > kanan - 2.5f)
                if (rapat) 'j' else 'l'
            }
            g.count { abs(it.tengah - a.tengah) < 3f } >= 0.8f * g.size -> 'c'
            g.count { abs(it.x1 - x1) < 2f } >= 0.8f * g.size -> 'r'
            else -> 'l'
        }
        var pk = if (rata == 'l' || rata == 'j') patokan else kiri
        var pn = kanan
        when (rata) {
            'c' -> {
                val t = g.map { it.tengah }.average().toFloat()
                if (t > (kiri + kanan) / 2 + 3) pk = 2 * t - kanan else if (t < (kiri + kanan) / 2 - 3) pn = 2 * t - kiri
            }
            'r' -> pn = x1
            else -> if (lain.isNotEmpty() && r.tepi < kanan - 0.05f * lebar) pn = if (rata == 'j') x1 else min(kanan, r.tepi + 0.02f * lebar)
        }
        // Baris tunggal yang pas-pasan diberi sedikit ruang supaya tidak terlipat karena beda lebar huruf.
        if ((lain.isEmpty() || rata == 'c' || rata == 'r') && !bertab) {
            val butuh = g.maxOf { it.lebar } * 1.03f + 2
            if (rata == 'c' && pn - pk < butuh) { val t = (butuh - (pn - pk)) / 2; pk -= t; pn += t }
            if (rata == 'r' && pn - pk < butuh) pk = pn - butuh
            if (rata == 'l' && pn - a.x0 < butuh) pn = a.x0 + butuh
        }
        val awal = if (rata == 'l' || rata == 'j') a.x0 - pk else 0f
        val tinggi = if (lain.isEmpty()) dekat.coerceIn(0.95f * u, 1.2f * u) else (g.last().dasar - a.dasar) / lain.size
        val tab = ArrayList<Tab>()
        val lari = ArrayList<Lari>()
        val diLatar = latar.any { it.kotak.memuat(a.tengah, a.dasar) }
        fun tulis(h: Huruf, teks: String = h.teks) {
            val warna = if (terangnya(h.warna) > 225 && !gelap && !diLatar && h.sorot == null) 0 else h.warna
            val gy = Gaya(h.rupa, Math.round(h.ukuran * 2) / 2f, warna, h.garisBawah, h.coret, h.geser, h.tautan, h.sorot)
            val s = lari.lastOrNull()
            if (s != null && (s.gaya == gy || teks.isBlank() && !teks.contains('\t') && !h.garisBawah && h.sorot == s.gaya.sorot)) {
                lari[lari.lastIndex] = Lari(s.teks + teks, s.gaya)
            } else lari += Lari(teks, gy)
        }
        val kata = Kata()
        for ((i, br) in g.withIndex()) {
            for ((j, q) in br.p.withIndex()) {
                if (j > 0) {
                    val keKanan = j == br.p.lastIndex && abs(q.x1 - kanan) < 2.5f && q.x0 > (kiri + kanan) / 2 && a.penanda == null
                    tab += Tab(if (keKanan) kanan else q.x0, keKanan, false)
                    tulis(q.huruf[0], "\t")
                }
                val titik = if (j == br.p.lastIndex) TITIK.find(q.teks) else null
                if (titik != null && q.x1 > kanan - 12 && q.teks.length > titik.range.last + 1) {
                    // Daftar isi: deretan titik menjadi tab bertitik supaya nomor halaman tetap rata kanan.
                    var n = 0
                    for (h in q.huruf) {
                        if (n < titik.range.first || n > titik.range.last) tulis(h)
                        if (n == titik.range.first) { tab += Tab(kanan, true, true); tulis(h, "\t") }
                        n += h.teks.length
                    }
                } else {
                    // Butir atau nomor diikuti tab, jadi baris berikutnya menggantung rapi.
                    val batas = if (i == 0 && j == 0 && a.penanda != null && a.p.size == 1 && a.xIsi - a.xPenanda > 0.45f * u) a.xIsi else null
                    for (h in q.huruf) {
                        if (batas == null || h.x < a.xPenanda - 0.5f) tulis(h)
                        else if (!h.kosong) {
                            if (h.x < batas + 0.1f) { tulis(q.huruf[0], "\t"); tab += Tab(batas, false, false) }
                            tulis(h)
                        } else if (h.x > batas) tulis(h)
                    }
                }
            }
            kata.baris(br.p.last())
            if (i < g.lastIndex) {
                val s = lari.last()
                val t = s.teks
                val depan = g[i + 1].teks
                if (t.endsWith("-") && t.length > 1 && t[t.length - 2].isLetter() && depan.first().isLetter()) {
                    if (pemenggalan(t, depan)) {
                        lari[lari.lastIndex] = Lari(t.dropLast(1), s.gaya)
                        kata.sambung(buang = true)
                    } else kata.sambung(buang = false)
                } else if (!t.endsWith(" ")) lari[lari.lastIndex] = Lari("$t ", s.gaya)
            }
        }
        val rapat = if (lain.isEmpty() || rata == 'c' || rata == 'r' || bertab) 0f else kata.rapat(pn - a.x0, pn - pk, g.size, spasi(a.utama.huruf[0].rupa) * u, u, Math.round(u * 2) / 2f / u)
        val teks = lari.joinToString("") { it.teks }
        val tingkat = when {
            sel || g.size > 3 || teks.length > 160 || teks.none { it.isLetter() } -> 0
            u >= 1.65f * ukuranIsi -> 1
            u >= 1.28f * ukuranIsi -> 2
            u >= 1.1f * ukuranIsi && a.tebal -> 3
            else -> 0
        }
        val arab = teks.count { it in '\u0590'..'\u08FF' } > teks.count { it.isLetter() } / 2 && teks.any { it.isLetter() }
        return Paragraf(
            Kotak(x0, a.dasar - 0.8f * tinggi, x1, g.last().dasar + 0.2f * tinggi),
            // Huruf Arab digambar dari kiri di sebagian PDF, padahal urutan bacanya dari kanan.
            if (arab) lari.map { Lari(it.teks.reversed(), it.gaya) }.reversed() else lari,
            if (arab && rata == 'l') 'r' else rata, pk, pn, awal, tinggi, g.size,
            tab.filter { it.x > pk + 1 || it.kanan }, tingkat, arab, rapat,
        )
    }

    /** Tanda hubung di ujung baris: pemenggalan suku kata, atau bagian dari kata seperti "anak-anak". */
    private fun pemenggalan(t: String, depan: String): Boolean {
        val kiri = t.dropLast(1).takeLastWhile { it.isLetter() }.lowercase()
        val kanan = depan.takeWhile { it.isLetter() }.lowercase()
        if (kiri + kanan in patokan.kosakata) return true
        if ("$kiri-$kanan" in patokan.kosakata || kiri.length > 3 && kanan.length > 3 && kiri in patokan.kosakata && kanan in patokan.kosakata) return false
        if (!t[t.length - 2].isLowerCase() || !depan.first().isLowerCase() || depan.drop(kanan.length).startsWith("-")) return false
        val ulang = kanan.startsWith(kiri) || kiri.endsWith(kanan) || kiri.length >= 3 && kanan.startsWith(kiri.take(3))
        return !ulang && patokan.dipenggal
    }

    /** Lebar tiap kata, untuk memperkirakan jumlah baris setelah teks disusun ulang. */
    private class Kata {
        private val lebar = ArrayList<Float>()
        private val jumlah = ArrayList<Int>()
        private var gandeng = false
        private var hurufAkhir = 0f

        fun baris(p: Potongan) {
            var x = Float.NaN
            var akhir = 0f
            var n = 0
            fun tutup() {
                if (x.isNaN()) return
                if (gandeng && lebar.isNotEmpty()) {
                    lebar[lebar.lastIndex] += akhir - x
                    jumlah[jumlah.lastIndex] += n
                } else {
                    lebar += akhir - x
                    jumlah += n
                }
                gandeng = false
                x = Float.NaN
                n = 0
            }
            for (h in p.huruf) {
                if (h.kosong) tutup() else {
                    if (x.isNaN()) x = h.x
                    akhir = h.x + h.lebar
                    hurufAkhir = h.lebar
                    n += h.teks.length
                }
            }
            tutup()
        }

        fun sambung(buang: Boolean) {
            gandeng = true
            if (buang && lebar.isNotEmpty() && jumlah.last() > 1) {
                lebar[lebar.lastIndex] -= hurufAkhir
                jumlah[jumlah.lastIndex]--
            }
        }

        private fun hitung(pertama: Float, ruang: Float, spasi: Float, s: Float): Int {
            var n = 1
            var x = 0f
            for (i in lebar.indices) {
                val w = lebar[i] + s * jumlah[i]
                val batas = (if (n == 1) pertama else ruang) * 0.992f
                if (x == 0f || x + spasi + s + w <= batas) x += (if (x == 0f) 0f else spasi + s) + w else { n++; x = w }
            }
            return n
        }

        /** Perapatan terkecil yang membuat jumlah baris tidak melebihi aslinya. */
        fun rapat(pertama: Float, ruang: Float, baris: Int, spasi: Float, ukuran: Float, skala: Float): Float {
            if (ruang < 20) return 0f
            for (i in lebar.indices) lebar[i] *= skala
            var s = 0f
            while (hitung(pertama, ruang, spasi, s) > baris) {
                s -= 0.05f
                if (s < -0.045f * ukuran) return s
            }
            return s
        }
    }

    /** Baris-baris bertab yang kolomnya sejajar dijadikan tabel tanpa garis. */
    private fun tabelTanpaGaris(asal: List<Baris>, hasil: MutableList<Blok>, kanan: Float): List<Baris> {
        val sisa = ArrayList<Baris>()
        val lorong = lorongAngka(asal.flatMap { it.p })
        val baris = if (lorong.isEmpty()) asal else asal.map { b -> b.p.belah(lorong).let { if (it.size == b.p.size) b else Baris(it) } }
        fun pitaDi(b: Baris) = pita.firstOrNull { it.memuat(b.tengah, b.dasar - b.ukuran * 0.3f) }
        /** Pita yang ternyata bukan bagian tabel menjadi kotak berwarna sendiri. */
        fun lewat(b: Baris) {
            val k = pitaDi(b)
            if (k == null) { sisa += b; return }
            val isi = paragraf(b.p, emptyList(), k.x0 + 4, k.x1 - 4, gelap(k.warna), null, true)
            hasil += Tabel(k, listOf(k.lebar), listOf(k.tinggi), listOf(Sel(0, 0, 1, 1, k, isi, listOf(null, null, null, null), k.warna, 'm')), 4f)
        }
        var i = 0
        while (i < baris.size) {
            if (baris[i].p.size < 2) { lewat(baris[i++]); continue }
            var j = i
            fun tepi(a: Int, z: Int) = (a..z).minOf { baris[it].x0 }
            while (j + 1 < baris.size) {
                val c = baris[j + 1]
                val jeda = c.dasar - baris[j].dasar
                if (jeda > 3.2f * c.ukuran || hasil.any { it.kotak.tengahY in baris[j].dasar..c.dasar }) break
                if (c.p.size < 2) {
                    // Sambungan isi sel: satu potongan yang tidak keluar dari kolomnya.
                    val bagian = celah((i..j).flatMap { baris[it].p }, 6f).map { it.tengah }
                    val sekolom = bagian.count { it < c.x0 } == bagian.count { it < c.x1 }
                    if (!sekolom || jeda > 1.6f * c.ukuran || c.x0 <= tepi(i, j) + 2 && c.lebar > 0.6f * (bagian.firstOrNull() ?: c.x1).minus(c.x0)) break
                }
                j++
            }
            while (j > i && baris[j].p.size < 2 && baris[j].x0 <= tepi(i, j) + 2) j--
            val run = baris.subList(i, j + 1)
            val ganda = run.count { it.p.size >= 2 }
            val semua = run.flatMap { it.p }
            val lebar = celah(semua, 6f).map { it.tengah }
            val sempit = lorong.filter { g -> run.any { it.dasar in g.y0..g.y1 } }.map { it.x }
            val sela = sahkan(lebar + sempit.filter { x -> lebar.none { abs(it - x) < 6 } }, 0f, 1e6f, semua)
            val daftar = run.filter { it.p.size >= 2 }.all { it.penanda != null && it.p.size == 2 }
            val lipat = run.any { it.p.size < 2 }
            val titikDua = run.count { b -> b.p.drop(1).any { it.teks.startsWith(":") } } > ganda / 2
            val layak = !daftar && (sela.size >= 2 && ganda >= 3 && !titikDua || sela.size == 1 && ganda >= 3 && lipat || sela.isNotEmpty() && lipat && titikDua && ganda >= 2)
            if (!layak) { lewat(baris[i++]); continue }
            val warna = run.mapNotNull(::pitaDi)
            val ujungKanan = semua.maxOf { it.x1 } + 2
            val xs = listOf(min(semua.minOf { it.x0 } - 2, warna.minOfOrNull { it.x0 } ?: 1e6f)) + sela +
                max(ujungKanan, warna.maxOfOrNull { it.x1 } ?: if (lipat && ujungKanan > kanan - 90) kanan else 0f)
            val kelompok = ArrayList<ArrayList<Baris>>()
            for (b in run) {
                val terisi = b.p.map { q -> xs.indexOfLast { it <= q.kotak.tengahX } }.distinct()
                val baru = kelompok.isEmpty() || 0 in terisi || terisi.size * 2 > xs.size - 1 || b.dasar - kelompok.last().last().dasar > 1.5f * b.ukuran
                if (baru) kelompok += arrayListOf(b) else kelompok.last() += b
            }
            val ys = ArrayList<Float>()
            val lajur = kelompok.map { pitaDi(it[0]) }
            ys += lajur[0]?.y0 ?: (kelompok[0].minOf { b -> b.p.minOf { it.atas } } - 1)
            for (n in 1 until kelompok.size) {
                val bawah = kelompok[n - 1].maxOf { r -> r.p.maxOf { it.bawah } }
                val atas = kelompok[n].minOf { r -> r.p.minOf { it.atas } }
                ys += lajur[n - 1]?.y1?.takeIf { it <= atas + 2 } ?: lajur[n]?.y0?.takeIf { it >= bawah - 2 } ?: ((bawah + atas) / 2)
            }
            ys += lajur.last()?.y1 ?: (kelompok.last().maxOf { b -> b.p.maxOf { it.bawah } } + 1)
            val petunjuk = (0 until xs.size - 1).map { c -> rataKolom(semua.filter { it.kotak.tengahX in xs[c]..xs[c + 1] }) }
            val sel = ArrayList<Sel>()
            for ((r, g) in kelompok.withIndex()) {
                val potongan = g.flatMap { it.p }
                var c = 0
                while (c < xs.size - 1) {
                    val isi = potongan.filter { it.kotak.tengahX in xs[c]..xs[c + 1] || it.x0 in xs[c]..xs[c + 1] && it.x1 > xs[c + 1] + 2 }
                    // Judul yang melintasi beberapa kolom menjadi sel gabungan.
                    val ujung = isi.maxOfOrNull { it.x1 } ?: 0f
                    var cs = 1
                    while (c + cs < xs.size - 1 && ujung > xs[c + cs] + 2) cs++
                    val k = Kotak(xs[c], ys[r], xs[c + cs], ys[r + 1])
                    val kolom = semua.filter { it.kotak.tengahX in k.x0..k.x1 && it.lebar < k.lebar }
                    val pt = if (cs == 1) petunjuk[c] else null
                    val tk = min(kolom.minOfOrNull { it.x0 } ?: k.x0, k.x1 - 4)
                    val tn = if (pt == null || pt.rata == 'l') k.x1 - 1 else max(kolom.maxOfOrNull { it.x1 } ?: k.x1, k.x0 + 4)
                    val latarSel = lajur[r]?.warna
                    val blok = paragraf(isi, emptyList(), tk, tn, latarSel != null && gelap(latarSel), pt, true)
                    sel += Sel(r, c, 1, cs, k, blok, listOf(null, null, null, null), latarSel, if (latarSel != null) 'm' else 't')
                    c += cs
                }
            }
            hasil += Tabel(Kotak(xs.first(), ys.first(), xs.last(), ys.last()), xs.zipWithNext { a, b -> b - a }, ys.zipWithNext { a, b -> b - a }, sel, 1f)
            i = j + 1
        }
        return sisa
    }

    companion object {
        private val PENANDA = Regex("^(?:\\[[\\p{L}\\d+]{1,7}]|[•●▪■□◦○‣➢✓✔❖❑☑·–—\\-*]|\\(?\\d{1,3}[.)]|\\(?[a-zA-Z][.)]|\\(?(?:[ivx]{2,5}|[IVX]{2,5})[.)])(?=\\s)")
        private val TITIK = Regex("(?:\\.\\s?|…\\s?|·\\s?){5,}")
        private val KETERANGAN = Regex("^\\s*(?:Figure|Fig\\.|Table|Gambar|Tabel|Grafik|Bagan|Diagram|Sumber|Source)\\b")
        private val UANG = setOf("Rp", "Rp.", "IDR", "$", "US$", "USD", "€", "£", "¥", "RM", "S$")
        private val SPASI = mapOf(
            "Times New Roman" to 0.25f, "Arial" to 0.278f, "Calibri" to 0.226f, "Cambria" to 0.22f, "Georgia" to 0.241f, "Verdana" to 0.352f,
            "Segoe UI" to 0.274f, "Bookman Old Style" to 0.32f, "Tahoma" to 0.313f, "Trebuchet MS" to 0.301f, "Aptos" to 0.24f,
        )

        fun spasi(r: Rupa) = SPASI[r.keluarga] ?: when (r.jenis) { 'm' -> 0.6f; 's' -> 0.25f; else -> 0.27f }
        fun terangnya(w: Int) = (w shr 16 and 255) * 0.3f + (w shr 8 and 255) * 0.59f + (w and 255) * 0.11f
        fun gelap(w: Int) = terangnya(w) < 190
    }
}
