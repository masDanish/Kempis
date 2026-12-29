package com.kempis.app

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.OutputStream
import java.util.Base64
import java.util.zip.ZipFile

/** Naskah ODT menjadi Markdown yang rapi: judul, daftar, tabel, tautan, catatan kaki, dan gambar. */
object Markdown {
    fun tulis(odt: File, tujuan: File, cek: () -> Unit = {}) = ZipFile(odt).use { z ->
        // Kode hanya ditandai bila hurufnya memang berbeda dari kebanyakan isi dokumen.
        val mesinTik = PembacaOdt(z, false, cek).run { baca {}; hurufMono > hurufBiasa }
        tujuan.outputStream().buffered(1 shl 16).use { o ->
            val w = o.writer()
            val alir = Alir(w)
            val p = PembacaOdt(z, mesinTik, cek)
            p.baca(alir::tulis)
            alir.tutup()
            for ((i, c) in p.catatan.withIndex()) w.append("\n[^${i + 1}]: $c\n")
            for ((n, x) in p.gambar.entries.withIndex()) {
                w.append("\n[gambar${n + 1}]: <data:image/${x.value};base64,")
                w.flush()
                z.getInputStream(z.getEntry(x.key)).use { i -> Base64.getEncoder().wrap(Terbuka(o)).use { i.copyTo(it, 1 shl 16) } }
                w.append(">\n")
            }
            w.flush()
        }
    }

    /** Teks biasa sudah hampir Markdown; pergantian barisnya saja yang perlu dipertahankan. */
    fun dariTeks(asal: File, tujuan: File) = tujuan.bufferedWriter().use { w ->
        var lama: String? = null
        asal.bufferedReader().forEachLine { b ->
            val baru = b.trimEnd()
            lama?.let { w.append(it).append(if (it.isNotEmpty() && baru.isNotEmpty()) "  \n" else "\n") }
            lama = if (lama == null) baru.removePrefix("\uFEFF") else baru
        }
        lama?.let { w.append(it).append("\n") }
    }

    private class Terbuka(private val o: OutputStream) : OutputStream() {
        override fun write(b: Int) = o.write(b)
        override fun write(b: ByteArray, off: Int, len: Int) = o.write(b, off, len)
        override fun close() {}
    }

    private class Alir(private val w: Appendable) {
        private var sebelum = ' '
        private var butirTadi = false

        fun tulis(b: Blok) {
            if (sebelum == 'k' && b.jenis != 'k') w.append("\n```")
            // Butir dan nomor yang berurutan adalah dua daftar yang berbeda.
            val butir = b.jenis == 'd' && (b.teks.startsWith("- ") || b.teks.startsWith(" "))
            val rapat = b.jenis == sebelum && (b.jenis == 'k' || b.jenis == 'd' && (butir == butirTadi || b.teks.startsWith(" ")))
            if (sebelum != ' ') w.append(if (rapat) "\n" else "\n\n")
            if (!b.teks.startsWith(" ")) butirTadi = butir
            if (b.jenis == 'k' && sebelum != 'k') w.append("```\n")
            w.append(b.teks)
            sebelum = b.jenis
        }

        fun tutup() {
            if (sebelum == 'k') w.append("\n```")
            w.append("\n")
        }
    }
}

/** [jenis]: p paragraf, l lanjutan butir, h judul, d butir daftar, k baris kode, t tabel. */
private class Blok(val jenis: Char, val teks: String)

private data class Rupa(
    val tebal: Boolean = false, val miring: Boolean = false, val coret: Boolean = false, val mono: Boolean = false,
    val geser: Int = 0, val tautan: String? = null, val mentah: Boolean = false,
) {
    val tanda
        get() = if (mono || mentah) emptyList() else buildList {
            if (coret) add("~~")
            if (tebal) add("**")
            if (miring) add("*")
        }
}

private class Lari(var teks: String, var rupa: Rupa)

private class Sifat(val induk: String?, val rata: String?, val tebal: Boolean?, val miring: Boolean?, val coret: Boolean?, val mono: Boolean?, val geser: Int?)

private class PembacaOdt(private val z: ZipFile, private val mesinTik: Boolean, private val cek: () -> Unit) {
    val catatan = ArrayList<String>()
    val gambar = LinkedHashMap<String, String>()
    var hurufMono = 0L
    var hurufBiasa = 0L

    private val gaya = HashMap<String, Sifat>()
    private val fonMono = HashSet<String>()
    /** Nama gaya daftar dan tingkatnya, ke angka awalnya. Yang tidak ada di sini memakai tanda butir. */
    private val bernomor = HashMap<String, Int>()
    private val hitung = HashMap<String, IntArray>()
    /** Lebar penanda dari butir yang masih terbuka, untuk menentukan jorokan. */
    private var jenjang = ArrayList<Int>()
    private var terakhir = ' '
    private var dalamSel = 0
    private var dalamIsi = false
    private var rata = ""

    private operator fun XmlPullParser.get(n: String): String? = getAttributeValue(null, n)

    private fun buka(n: String, isi: (XmlPullParser) -> Unit) {
        val e = z.getEntry(n) ?: return
        z.getInputStream(e).buffered(1 shl 16).use { i ->
            isi(XmlPullParserFactory.newInstance().newPullParser().apply { setInput(i, "UTF-8") })
        }
    }

    fun baca(keluar: (Blok) -> Unit) {
        buka("styles.xml", ::gaya)
        buka("content.xml") { p ->
            gaya(p)
            if (p.eventType == XmlPullParser.START_TAG) anak(p) { terakhir = it.jenis; keluar(it) }
        }
    }

    // ---- Gaya

    /** Berhenti di awal isi dokumen, atau di ujung file. */
    private fun gaya(p: XmlPullParser) {
        var kunci = ""
        var induk: String? = null
        var rata: String? = null
        var teks: Sifat? = null
        var daftar = ""
        while (true) {
            when (p.next()) {
                XmlPullParser.END_DOCUMENT -> return
                XmlPullParser.END_TAG -> if (p.name == "style:style" && kunci.isNotEmpty()) {
                    gaya[kunci] = Sifat(induk, rata, teks?.tebal, teks?.miring, teks?.coret, teks?.mono, teks?.geser)
                    kunci = ""
                }
                XmlPullParser.START_TAG -> when (p.name) {
                    "office:body", "office:master-styles" -> return
                    "style:font-face" -> if (p["style:font-pitch"] == "fixed" || MONO.containsMatchIn(p["svg:font-family"].orEmpty())) fonMono += p["style:name"].orEmpty()
                    "style:style" -> {
                        kunci = (p["style:family"] ?: "") + "|" + p["style:name"]
                        induk = p["style:parent-style-name"]
                        rata = null
                        teks = null
                    }
                    "style:default-style", "style:page-layout" -> kunci = ""
                    "style:paragraph-properties" -> rata = p["fo:text-align"]
                    "style:text-properties" -> if (kunci.isNotEmpty()) teks = Sifat(
                        null, null,
                        p["fo:font-weight"]?.let { it == "bold" || (it.toIntOrNull() ?: 0) >= 600 },
                        p["fo:font-style"]?.let { it != "normal" },
                        (p["style:text-line-through-style"] ?: p["style:text-line-through-type"])?.let { it != "none" },
                        p["style:font-name"]?.let { it in fonMono },
                        p["style:text-position"]?.let { if (it.startsWith("super")) 1 else if (it.startsWith("sub")) -1 else (it.substringBefore('%').trim().toFloatOrNull() ?: 0f).let { v -> if (v > 5) 1 else if (v < -5) -1 else 0 } },
                    )
                    "text:list-style" -> daftar = p["style:name"].orEmpty()
                    "text:list-level-style-number" -> if (!p["style:num-format"].isNullOrEmpty()) bernomor["$daftar|${p["text:level"]}"] = p["text:start-value"]?.toIntOrNull() ?: 1
                }
            }
        }
    }

    private fun <T> cari(keluarga: String, nama: String?, ambil: (Sifat) -> T?): T? {
        var n = nama
        repeat(12) {
            val g = gaya["$keluarga|$n"] ?: return null
            ambil(g)?.let { return it }
            n = g.induk
        }
        return null
    }

    private fun turunan(nama: String?, dari: String): Boolean {
        var n = nama
        repeat(12) {
            if (n?.startsWith(dari) == true) return true
            n = gaya["paragraph|$n"]?.induk ?: return false
        }
        return false
    }

    private fun rupa(keluarga: String, nama: String?, dasar: Rupa) = if (nama == null) dasar else dasar.copy(
        tebal = cari(keluarga, nama) { it.tebal } ?: dasar.tebal,
        miring = cari(keluarga, nama) { it.miring } ?: dasar.miring,
        coret = cari(keluarga, nama) { it.coret } ?: dasar.coret,
        mono = cari(keluarga, nama) { it.mono } ?: dasar.mono,
        geser = cari(keluarga, nama) { it.geser } ?: dasar.geser,
    )

    // ---- Blok

    private inline fun tiapAnak(p: XmlPullParser, isi: () -> Unit) {
        val d = p.depth
        while (true) {
            val t = p.next()
            if (t == XmlPullParser.END_DOCUMENT || t == XmlPullParser.END_TAG && p.depth == d) return
            if (t == XmlPullParser.START_TAG) isi()
        }
    }

    private fun lewati(p: XmlPullParser) = tiapAnak(p) {}

    private fun anak(p: XmlPullParser, keluar: (Blok) -> Unit): Unit = tiapAnak(p) { elemen(p, keluar) }

    private fun elemen(p: XmlPullParser, keluar: (Blok) -> Unit) {
        when (p.name) {
            "text:p" -> paragraf(p, 0, keluar)
            "text:h" -> paragraf(p, p["text:outline-level"]?.toIntOrNull()?.coerceIn(1, 6) ?: 1, keluar)
            "text:list" -> daftar(p, 1, null, keluar)
            "table:table" -> tabel(p, keluar)
            "text:table-of-content", "text:illustration-index", "text:table-index", "text:object-index", "text:user-index" -> {
                dalamIsi = true
                anak(p, keluar)
                dalamIsi = false
            }
            "draw:frame" -> paragraf(p, 0, keluar)
            in BUANG -> lewati(p)
            else -> if (p.name.endsWith("-source")) lewati(p) else anak(p, keluar)
        }
    }

    private fun paragraf(p: XmlPullParser, tingkat: Int, keluar: (Blok) -> Unit) {
        cek()
        val nama = p["text:style-name"]
        val lari = ArrayList<Lari>()
        val susulan = ArrayList<Blok>()
        val dasar = rupa("paragraph", nama, Rupa())
        if (p.name == "draw:frame") bingkai(p, lari, susulan) else baris(p, dasar, lari, susulan)
        cari("paragraph", nama) { it.rata }?.let { rata = it }
        val judul = if (tingkat > 0) tingkat else if (turunan(nama, "Title")) 1 else 0
        val isi = lari.filter { it.teks.isNotBlank() }
        if (isi.isNotEmpty()) {
            val n = isi.sumOf { it.teks.length }.toLong()
            val kode = isi.all { it.rupa.mono && it.rupa.tautan == null }
            if (kode) hurufMono += n else hurufBiasa += n
            when {
                judul > 0 -> rangkai(lari, true).replace(Regex("\\s*\n\\s*"), " ").let { if (it.isNotBlank()) keluar(Blok('h', "#".repeat(judul) + " " + it)) }
                kode && !mesinTik -> keluar(Blok('k', lari.joinToString("") { it.teks }.replace("\t", "    ").replace('\u00A0', ' ').trimEnd()))
                dalamIsi -> {
                    val t = rangkai(lari, false).replace(Regex("[\\t .]+\\d+$"), "")
                    val dalam = nama?.let { Regex("Contents_20_(\\d)").find(it) }?.groupValues?.get(1)?.toInt() ?: 1
                    if (t.isNotBlank()) keluar(Blok('d', "  ".repeat(dalam - 1) + "- " + t.replace("\t", " ")))
                }
                else -> {
                    val t = rangkai(lari, false)
                    val b = BUTIR.find(t)
                    val a = ANGKA.find(t)
                    when {
                        b != null -> keluar(Blok('d', "- " + t.substring(b.value.length).replace("\n", "\n  ")))
                        a != null -> keluar(Blok('d', a.groupValues[1] + " " + t.substring(a.value.length).replace("\n", "\n   ")))
                        else -> keluar(Blok('p', awalAman(t)))
                    }
                }
            }
        }
        susulan.forEach(keluar)
    }

    private fun daftar(p: XmlPullParser, tingkat: Int, gayaInduk: String?, keluar: (Blok) -> Unit) {
        val nama = p["text:style-name"] ?: gayaInduk
        if (tingkat == 1) {
            if (terakhir != 'd' && terakhir != 'l') jenjang.clear()
            if (p["text:continue-numbering"] != "true" && p["text:continue-list"] == null) hitung.remove(nama)
        }
        val n = hitung.getOrPut(nama.orEmpty()) { IntArray(16) }
        tiapAnak(p) {
            when (p.name) {
                "text:list-item", "text:list-header" -> butir(p, tingkat, nama, p.name == "text:list-item", n, keluar)
                else -> elemen(p, keluar)
            }
        }
    }

    private fun butir(p: XmlPullParser, tingkat: Int, nama: String?, bertanda: Boolean, n: IntArray, keluar: (Blok) -> Unit) {
        val t = tingkat.coerceIn(1, 15)
        p["text:start-value"]?.toIntOrNull()?.let { n[t] = it - 1 }
        var pertama = bertanda
        tiapAnak(p) {
            when (p.name) {
                "text:list" -> daftar(p, tingkat + 1, nama, keluar)
                "text:p" -> {
                    var tanda = ""
                    if (pertama) {
                        val awal = bernomor["$nama|$t"]
                        if (awal != null && n[t] == 0) n[t] = awal - 1
                        n[t]++
                        n.fill(0, t + 1)
                        while (jenjang.size >= t) jenjang.removeAt(jenjang.lastIndex)
                        tanda = if (awal != null) "${n[t]}. " else "- "
                    }
                    val jorok = " ".repeat(jenjang.sum())
                    val isi = ArrayList<Blok>()
                    paragraf(p, 0) { isi += it }
                    for (b in isi) {
                        val s = jorok + " ".repeat(tanda.length)
                        when {
                            b.jenis == 'h' || b.jenis == 't' -> keluar(b)
                            tanda.isNotEmpty() -> {
                                // Tanda yang diketik sendiri tidak perlu ditulis dua kali.
                                val x = (if (b.jenis == 'k') "`${b.teks.trim()}`" else b.teks).let { if (b.jenis == 'd') it.removePrefix("- ") else it }
                                keluar(Blok('d', jorok + tanda + x.replace("\n", "\n$s")))
                                jenjang += tanda.length
                                tanda = ""
                            }
                            else -> keluar(Blok('l', s + b.teks.replace("\n", "\n$s")))
                        }
                    }
                    if (isi.isNotEmpty()) pertama = false
                }
                else -> elemen(p, keluar)
            }
        }
    }

    // ---- Tabel

    private class Sel(val blok: List<Blok>, val rata: String)

    private fun tabel(p: XmlPullParser, keluar: (Blok) -> Unit) {
        val baris = ArrayList<List<Sel>>()
        val lama = jenjang
        dalamSel++
        fun isi() {
            tiapAnak(p) {
                when (p.name) {
                    "table:table-row" -> {
                        val b = ArrayList<Sel>()
                        tiapAnak(p) {
                            val ulang = p["table:number-columns-repeated"]?.toIntOrNull()?.coerceIn(1, 60) ?: 1
                            val x = ArrayList<Blok>()
                            jenjang = ArrayList()
                            val t = terakhir
                            terakhir = ' '
                            rata = ""
                            if (p.name == "table:table-cell") anak(p) { terakhir = it.jenis; x += it } else lewati(p)
                            terakhir = t
                            val s = Sel(x, rata)
                            repeat(ulang) { b += s }
                        }
                        baris += b
                    }
                    "table:table-header-rows", "table:table-rows", "table:table-row-group" -> isi()
                    else -> lewati(p)
                }
            }
        }
        isi()
        dalamSel--
        jenjang = lama
        val isiBaris = baris.filter { b -> b.any { it.blok.isNotEmpty() } }
        if (isiBaris.isEmpty()) return
        val lebar = isiBaris.maxOf { it.size }
        val kolom = (0 until lebar).filter { c -> isiBaris.any { it.getOrNull(c)?.blok?.isNotEmpty() == true } }
        val semua = isiBaris.flatten()
        // Tabel yang hanya dipakai mengatur letak ditulis sebagai isi biasa.
        val letak = kolom.size == 1 || semua.any { s -> s.blok.any { it.jenis == 'h' || it.jenis == 't' } } ||
            isiBaris.size == 1 && semua.any { it.blok.size > 1 || it.blok.any { b -> b.teks.length > 120 } }
        if (letak) {
            semua.forEach { s -> s.blok.forEach(keluar) }
            return
        }
        val t = StringBuilder()
        fun tulis(b: List<Sel>) {
            t.append('|')
            for (c in kolom) t.append(' ').append(b.getOrNull(c)?.blok.orEmpty().joinToString("<br>", transform = ::isiSel)).append(" |")
        }
        tulis(isiBaris[0])
        t.append("\n|")
        for (c in kolom) {
            val r = isiBaris.drop(1).mapNotNull { it.getOrNull(c) }.filter { it.blok.isNotEmpty() }.map { it.rata }
            t.append(if (r.count { it == "end" || it == "right" } * 2 > r.size) " ---: |" else if (r.count { it == "center" } * 2 > r.size) " :---: |" else " --- |")
        }
        for (b in isiBaris.drop(1)) {
            t.append('\n')
            tulis(b)
        }
        keluar(Blok('t', t.toString()))
    }

    private fun isiSel(b: Blok): String {
        val x = b.teks.trim()
        val s = if (b.jenis == 'k') "`${x.replace("|", "\\|")}`" else if (x.startsWith("- ")) "• " + x.drop(2) else x
        return s.replace(Regex(" *\n *"), "<br>")
    }

    // ---- Isi baris

    private fun baris(p: XmlPullParser, r: Rupa, lari: ArrayList<Lari>, susulan: ArrayList<Blok>) {
        val d = p.depth
        fun tambah(s: String, x: Rupa = r) {
            val l = lari.lastOrNull()
            if (l != null && l.rupa == x) l.teks += s else lari += Lari(s, x)
        }
        while (true) {
            when (p.next()) {
                XmlPullParser.END_DOCUMENT -> return
                XmlPullParser.END_TAG -> if (p.depth == d) return
                XmlPullParser.TEXT -> tambah(SPASI.replace(p.text, " "))
                XmlPullParser.START_TAG -> when (p.name) {
                    "text:span" -> baris(p, rupa("text", p["text:style-name"], r), lari, susulan)
                    "text:a" -> baris(p, r.copy(tautan = p["xlink:href"]?.takeIf { it.isNotBlank() && !it.startsWith("#") && !it.startsWith("file:") }), lari, susulan)
                    "text:s" -> { tambah(" ".repeat(p["text:c"]?.toIntOrNull()?.coerceIn(1, 200) ?: 1)); lewati(p) }
                    "text:tab" -> { tambah("\t"); lewati(p) }
                    "text:line-break" -> { tambah("\n"); lewati(p) }
                    "text:note" -> catatan(p, lari)
                    "draw:frame" -> bingkai(p, lari, susulan)
                    "text:ruby-text", in BUANG -> lewati(p)
                    else -> if (p.name.startsWith("draw:")) anak(p) { susulan += it } else baris(p, r, lari, susulan)
                }
            }
        }
    }

    private fun catatan(p: XmlPullParser, lari: ArrayList<Lari>) {
        val x = ArrayList<Blok>()
        val i = catatan.size
        catatan += ""
        tiapAnak(p) { if (p.name == "text:note-body") anak(p) { x += it } else lewati(p) }
        catatan[i] = x.joinToString("\n\n    ") { it.teks.replace("\n", "\n    ") }
        lari += Lari("[^${i + 1}]", Rupa(mentah = true))
    }

    private fun bingkai(p: XmlPullParser, lari: ArrayList<Lari>, susulan: ArrayList<Blok>) {
        // Hiasan di belakang teks halaman PDF, dan garis tipis, tidak ada gunanya di Markdown.
        val hiasan = p["draw:name"]?.startsWith("Latar") == true || listOf(p["svg:width"], p["svg:height"]).any { u -> u != null && titik(u) < 4 }
        var href: String? = null
        var alt = ""
        tiapAnak(p) {
            when (p.name) {
                "draw:image" -> {
                    if (href == null) href = p["xlink:href"]
                    lewati(p)
                }
                "svg:title", "svg:desc" -> {
                    val s = StringBuilder()
                    val d = p.depth
                    while (true) {
                        val t = p.next()
                        if (t == XmlPullParser.TEXT) s.append(p.text)
                        if (t == XmlPullParser.END_DOCUMENT || t == XmlPullParser.END_TAG && p.depth == d) break
                    }
                    if (alt.isEmpty()) alt = SPASI.replace(s, " ").trim()
                }
                "draw:text-box" -> anak(p) { susulan += it }
                else -> lewati(p)
            }
        }
        val n = href?.removePrefix("./") ?: return
        if (hiasan) return
        if (n !in gambar) gambar[n] = jenisGambar(n) ?: return
        val urut = gambar.keys.indexOf(n) + 1
        lari += Lari("![${lolos(alt.ifEmpty { "Gambar $urut" }).take(200)}][gambar$urut]", Rupa(mentah = true))
    }

    private fun titik(u: String): Float {
        val v = u.trimEnd { it.isLetter() || it == '%' }.toFloatOrNull() ?: return 999f
        return when { u.endsWith("cm") -> v * 28.35f; u.endsWith("mm") -> v * 2.835f; u.endsWith("in") -> v * 72; u.endsWith("pt") -> v; else -> 999f }
    }

    /** Hanya jenis yang bisa ditampilkan pembaca Markdown, dikenali dari isinya. */
    private fun jenisGambar(n: String): String? {
        val e = z.getEntry(n) ?: return null
        val b = ByteArray(300)
        val m = z.getInputStream(e).use { i -> var k = 0; while (k < b.size) { val r = i.read(b, k, b.size - k); if (r < 0) break; k += r }; k }
        val s = String(b, 0, m, Charsets.ISO_8859_1)
        return when {
            s.startsWith("\u0089PNG") -> "png"
            s.startsWith("\u00FF\u00D8\u00FF") -> "jpeg"
            s.startsWith("GIF8") -> "gif"
            s.startsWith("RIFF") && s.startsWith("WEBP", 8) -> "webp"
            s.contains("<svg") -> "svg+xml"
            else -> null
        }
    }

    // ---- Menulis baris

    private fun rangkai(asal: List<Lari>, judul: Boolean): String {
        val o = StringBuilder()
        var buka = emptyList<String>()
        val tunda = StringBuilder()
        var tautan: String? = null
        var awalTautan = 0

        fun tutup(sisa: Int, lanjut: Char) {
            if (sisa >= buka.size) return
            val t = buka.drop(sisa).reversed().joinToString("")
            var i = o.length
            // Tanda penutup sesudah tanda baca tidak dikenali bila langsung disusul huruf.
            if (tunda.isEmpty() && lanjut.isLetterOrDigit()) while (i > 1 && o[i - 1] in ":.,;!?)" && o[i - 2].let { it.isLetterOrDigit() || it in ":.,;!?)" }) i--
            o.insert(i, t)
            buka = buka.take(sisa)
        }

        fun tutupTautan() {
            val u = tautan ?: return
            val s = o.substring(awalTautan)
            o.setLength(awalTautan)
            val alamat = u.trim().replace(" ", "%20").replace("<", "%3C").replace(">", "%3E")
            val sama = s.replace("\\", "").trimEnd('/').let { it == u.trimEnd('/') || "mailto:$it" == u }
            o.append(if (sama && dalamSel == 0) "<${alamat.removePrefix("mailto:")}>" else "[$s](" + (if (alamat.any { it == '(' || it == ')' }) "<$alamat>" else alamat) + ")")
            tautan = null
        }

        for (l in asal) {
            val r = if (judul) l.rupa.copy(tebal = false, mono = l.rupa.mono && !mesinTik) else if (mesinTik) l.rupa.copy(mono = false) else l.rupa
            val t = l.teks.replace('\u00A0', ' ')
            val inti = t.trim(' ', '\t', '\n')
            if (inti.isEmpty()) {
                tunda.append(t)
                continue
            }
            val i0 = t.indexOf(inti)
            tunda.append(t, 0, i0)
            val ingin = r.tanda
            var sama = 0
            while (sama < buka.size && sama < ingin.size && buka[sama] == ingin[sama]) sama++
            if (r.tautan != tautan) sama = 0
            tutup(sama, inti[0])
            if (r.tautan != tautan) tutupTautan()
            jeda(o, tunda)
            if (r.tautan != tautan) {
                tautan = r.tautan
                awalTautan = o.length
            }
            for (x in ingin.drop(buka.size)) o.append(x)
            buka = ingin
            val isi = if (r.mentah) inti else if (r.mono) kode(inti) else StringBuilder().also { jeda(it, StringBuilder(lolos(inti))) }.toString()
            o.append(when (r.geser) { 1 -> "<sup>$isi</sup>"; -1 -> "<sub>$isi</sub>"; else -> isi })
            tunda.setLength(0)
            tunda.append(t, i0 + inti.length, t.length)
        }
        tunda.setLength(0)
        tutup(0, ' ')
        tutupTautan()
        return o.toString()
    }

    /** Ganti baris ditulis sebagai dua spasi di ujung baris, dan tab sebagai jarak biasa. */
    private fun jeda(o: StringBuilder, s: StringBuilder) {
        val mulai = o.isEmpty()
        for (c in s) when (c) {
            '\n' -> { while (o.isNotEmpty() && o.last() == ' ') o.setLength(o.length - 1); if (o.isNotEmpty()) o.append("  \n") }
            '\t' -> if (o.isNotEmpty() && o.last() != '\n') o.append("  ")
            ' ' -> if (!(mulai && o.isEmpty()) && (o.isEmpty() || o.last() != '\n')) o.append(' ')
            else -> o.append(c)
        }
        s.setLength(0)
    }

    private fun kode(s: String) = if ('`' in s) "`` $s ``" else "`" + s.replace(Regex("\\s+"), " ") + "`"

    private fun lolos(s: String): String {
        val b = StringBuilder(s.length + 8)
        val rujukan = "](" in s || "][" in s || "]:" in s
        for ((i, c) in s.withIndex()) {
            val a = s.getOrElse(i - 1) { ' ' }
            val z = s.getOrElse(i + 1) { ' ' }
            when (c) {
                '\\' -> b.append(if (z in TANDA) "\\\\" else "\\")
                '*', '`' -> b.append('\\').append(c)
                '_' -> b.append(if (a.isLetterOrDigit() && z.isLetterOrDigit()) "_" else "\\_")
                '<' -> b.append(if (z.isLetter() || z in "/!?") "\\<" else "<")
                '[' -> b.append(if (rujukan || z == '^') "\\[" else "[")
                '~' -> b.append(if (z == '~') "\\~" else "~")
                '|' -> b.append(if (dalamSel > 0) "\\|" else "|")
                '&' -> b.append(if (ENTITAS.find(s, i)?.range?.first == i) "&amp;" else "&")
                '\u00AD' -> {}
                else -> b.append(c)
            }
        }
        return b.toString()
    }

    /** Awal baris yang akan dibaca sebagai judul, kutipan, atau garis diberi tanda lolos. */
    private fun awalAman(s: String) = s.split("\n").joinToString("\n") { if (AWAL.containsMatchIn(it)) "\\$it" else it }

    private companion object {
        val MONO = Regex("mono|courier|consol|menlo|typewriter|fixedsys|terminal", RegexOption.IGNORE_CASE)
        val SPASI = Regex("[ \\t\\r\\n]+")
        val BUTIR = Regex("^[•◦▪▫●○■□‣⁃∙·\u2013\uF0B7\uF0A7\uF06F-]\\s+(?=\\S)")
        val ANGKA = Regex("^(\\d{1,3}[.)])\\s+(?=\\S)")
        val AWAL = Regex("^(#{1,6}(\\s|$)|>|[-=_]{3,}\\s*$|\\+\\s)")
        val ENTITAS = Regex("&(#\\d+|#x[0-9a-fA-F]+|\\w+);")
        const val TANDA = "\\`*_{}[]()#+-.!|~<>&"
        val BUANG = setOf(
            "text:tracked-changes", "office:forms", "text:sequence-decls", "text:variable-decls", "text:user-field-decls", "text:dde-connection-decls",
            "office:annotation", "office:event-listeners", "svg:title", "svg:desc", "draw:enhanced-geometry", "draw:glue-point", "draw:object", "draw:object-ole",
            "text:hidden-text", "text:index-title-template", "office:binary-data",
        )
    }
}
