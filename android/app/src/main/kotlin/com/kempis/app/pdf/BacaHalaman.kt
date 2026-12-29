package com.kempis.app.pdf

import com.tom_roush.pdfbox.contentstream.PDFGraphicsStreamEngine
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDSimpleFont
import com.tom_roush.pdfbox.pdmodel.font.PDType3Font
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImage
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionURI
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.util.Matrix
import com.tom_roush.pdfbox.util.Vector
import java.io.IOException
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Menangkap huruf, garis, kotak, dan gambar satu halaman tanpa menggambarnya. */
class BacaHalaman(private val hal: PDPage, nomor: Int) : PDFGraphicsStreamEngine(hal) {
    private val batas = hal.cropBox
    private val putar = ((hal.rotation % 360) + 360) % 360
    private val miringHalaman = putar == 90 || putar == 270
    val lembar = Lembar(
        nomor, if (miringHalaman) batas.height else batas.width, if (miringHalaman) batas.width else batas.height,
    )

    private class Alur {
        val titik = ArrayList<FloatArray>()
        var kurva = false
        var tutup = false
    }

    private val alur = ArrayList<Alur>()
    private var kini = titik(0f, 0f)

    /** Wilayah yang boleh tergambar. [lengkung] berarti bentuknya bukan persegi, misalnya foto bulat. */
    private class Jepit(val k: Kotak, val lengkung: Boolean)

    private val layar = Kotak(0f, 0f, lembar.lebar, lembar.tinggi)
    private var jepit = Jepit(layar, false)
    private val tumpukan = ArrayList<Jepit>()
    private var akanJepit = false
    private val warna = Pewarna()

    /** PDFBox memberi null di sini untuk perintah "baris baru lalu tulis". */
    override fun processOperator(operator: Operator, operands: List<COSBase>?) {
        if (operands != null) warna.perintah(operator.name, operands, resources)
        super.processOperator(operator, operands)
    }

    override fun saveGraphicsState() {
        super.saveGraphicsState()
        tumpukan += jepit
        warna.simpan()
    }

    override fun restoreGraphicsState() {
        super.restoreGraphicsState()
        if (tumpukan.isNotEmpty()) jepit = tumpukan.removeAt(tumpukan.lastIndex)
        warna.kembalikan()
    }

    override fun showForm(form: PDFormXObject) {
        val simpan = jepit
        warna.sementara { super.showForm(form) }
        jepit = simpan
    }

    override fun showType3Glyph(m: Matrix, font: PDType3Font, code: Int, unicode: String?, displacement: Vector) {
        warna.sementara { super.showType3Glyph(m, font, code, unicode, displacement) }
    }

    fun baca(): Lembar {
        processPage(hal)
        for (a in hal.annotations) {
            try {
                if (a is PDAnnotationLink) {
                    val u = (a.action as? PDActionURI)?.uri ?: continue
                    val r = a.rectangle ?: continue
                    val p = peta(r.lowerLeftX, r.lowerLeftY)
                    val q = peta(r.upperRightX, r.upperRightY)
                    lembar.tautan += Kotak(min(p[0], q[0]), min(p[1], q[1]), max(p[0], q[0]), max(p[1], q[1])) to u
                } else if (!a.isHidden && !a.isNoView && a.subtype != "Popup" && a.normalAppearanceStream != null) {
                    showAnnotation(a)
                }
            } catch (_: IOException) {
            } catch (_: RuntimeException) {
            }
        }
        return lembar
    }

    /** Koordinat PDF ke koordinat tampilan: kiri-atas, sudah memperhitungkan putaran halaman. */
    private fun peta(x: Float, y: Float): FloatArray {
        val a = x - batas.lowerLeftX
        val b = y - batas.lowerLeftY
        return when (putar) {
            90 -> floatArrayOf(b, a)
            180 -> floatArrayOf(batas.width - a, b)
            270 -> floatArrayOf(batas.height - b, batas.width - a)
            else -> floatArrayOf(a, batas.height - b)
        }
    }

    // ---- Huruf

    private val rupa = HashMap<PDFont, Rupa>()
    private val matematika = HashMap<PDFont, String>()

    override fun showGlyph(m: Matrix, font: PDFont, code: Int, unicode: String?, displacement: Vector) {
        val teks = bersihkan(unicode ?: font.toUnicode(code) ?: if (font is PDSimpleFont && code in 32..255) code.toChar().toString() else null)
        if (teks == null) {
            lembar.takTerbaca++
            return
        }
        val a = m.getValue(0, 0)
        val b = m.getValue(0, 1)
        val ukuran = hypot(m.getValue(1, 0), m.getValue(1, 1))
        if (ukuran < 1f || ukuran > 1200f) return
        val p = peta(m.translateX, m.translateY)
        if (p[0] < -5 || p[1] < -5 || p[0] > lembar.lebar + 5 || p[1] > lembar.tinggi + ukuran) return
        val sudut = ((Math.toDegrees(atan2(b, a).toDouble()) - putar).roundToInt() % 360 + 360) % 360
        val gs = graphicsState
        val mode = gs.textState.renderingMode
        val garisTepi = mode == RenderingMode.FILL_STROKE || mode == RenderingMode.FILL_STROKE_CLIP
        val w = (if (mode == RenderingMode.STROKE) warna.garis else warna.isi) ?: 0
        val r = rupa.getOrPut(font) { rupaDari(font) }
        val mat = matematika.getOrPut(font) { MATEMATIKA.find((font.name ?: "").substringAfter('+').lowercase())?.value ?: "" }
        // Tanda akar dan operator besar dari TeX digambar menggantung di bawah titik asalnya.
        val gantung = if (mat == "cmex" && teks[0] !in "().," || mat == "cmsy" && teks == "√") 0.9f * ukuran else 0f
        lembar.huruf += Huruf(
            teks, p[0], p[1] + gantung, displacement.x * hypot(a, b), ukuran,
            if (garisTepi && !r.tebal) r.copy(tebal = true) else r, w,
            if (sudut <= 2 || sudut >= 358) 0 else sudut,
            mode != RenderingMode.NEITHER && mode != RenderingMode.NEITHER_CLIP,
        ).apply { rumus = mat.isNotEmpty() }
    }

    private fun bersihkan(s: String?): String? {
        if (s.isNullOrEmpty()) return null
        val b = StringBuilder()
        for (c in s) when {
            c == '\u00A0' || c == '\t' || c == '\u2002' || c == '\u2003' || c == '\u2009' -> b.append(' ')
            c == '\u00AD' -> b.append('-')
            c.code < 32 || c == '\uFFFD' || c == '\uFEFF' || c == '\u200B' -> {}
            // Butir daftar dari huruf Symbol dan Wingdings.
            c.code in 0xF000..0xF0FF -> b.append(SIMBOL[c.code - 0xF000] ?: if (c.code - 0xF000 in 32..126) (c.code - 0xF000).toChar() else '•')
            c in '\uFB00'..'\uFB06' || c in '\uFB50'..'\uFDFF' || c in '\uFE70'..'\uFEFE' ->
                b.append(Normalizer.normalize(c.toString(), Normalizer.Form.NFKC))
            else -> b.append(c)
        }
        return b.toString().ifEmpty { null }
    }

    private fun rupaDari(f: PDFont): Rupa {
        val d = f.fontDescriptor
        var nama = (f.name ?: d?.fontName ?: "").substringAfter('+')
        val kecil = nama.lowercase()
        val tebal = Regex("bold|black|heavy|demi|medi(?!um)|cmb|cmssbx|cmcsc|sfbx|lmromandemi|-bd").containsMatchIn(kecil) || d?.isForceBold == true || (d?.fontWeight ?: 0f) >= 600
        val miring = Regex("italic|oblique|slanted|medita|reguita|cmti|cmmi|cmbxti|sfti|kursiv").containsMatchIn(kecil) || d?.isItalic == true || abs(d?.italicAngle ?: 0f) > 3
        val lebarTetap = d?.isFixedPitch == true || Regex("courier|mono|consol|cmtt|sftt|menlo|nimbusmon|typewriter").containsMatchIn(kecil)
        val berkait = d?.isSerif == true || Regex("times|serif|roman|georgia|garamond|cambria|^cm(?!ss)|^sf[rbt]|^lm|^ms[ab]m|palatino|book|minion|nimbusrom|charter|utopia|mathjax|stix").containsMatchIn(kecil)
        val tanpaKait = Regex("sans|arial|helvet|calibri|carlito|verdana|tahoma|roboto|segoe|nimbussan|cmss|century ?gothic").containsMatchIn(kecil)
        val jenis = if (lebarTetap) 'm' else if (berkait && !tanpaKait) 's' else 'n'
        nama = nama.replace(Regex("(PSMT|PS|MT)(?=-|,|$)"), "")
            .substringBefore(',').replace(Regex("[-_ ]?(Bold|Italic|Oblique|Regular|Roman|Medium|Light|Black|SemiBold|Semibold|Heavy|Book|Condensed|Narrow|It|Bd|BoldItalic|Normal|Regu|Medi|Ital)+$"), "")
            .trim('-', '_', ' ')
        return Rupa(KELUARGA[nama.lowercase().replace(Regex("[^a-z]"), "")] ?: umum(nama, jenis), tebal, miring, jenis)
    }

    /** Huruf yang hanya hidup di dalam PDF diganti dengan yang ada di hampir semua komputer. */
    private fun umum(nama: String, jenis: Char): String {
        val wajar = nama.length in 3..28 && nama.matches(Regex("[A-Z][A-Za-z ]+")) && !nama.matches(Regex("(CM|SF|LM|MS|TT|CID|Font|Type|F)[A-Z0-9].*"))
        return if (wajar) nama.replace(Regex("(?<=[a-z])(?=[A-Z])"), " ") else when (jenis) {
            'm' -> "Courier New"
            's' -> "Times New Roman"
            else -> "Arial"
        }
    }

    // ---- Garis dan kotak

    override fun appendRectangle(p0: Titik, p1: Titik, p2: Titik, p3: Titik) {
        moveTo(p0.x.toFloat(), p0.y.toFloat())
        lineTo(p1.x.toFloat(), p1.y.toFloat())
        lineTo(p2.x.toFloat(), p2.y.toFloat())
        lineTo(p3.x.toFloat(), p3.y.toFloat())
        closePath()
    }

    override fun moveTo(x: Float, y: Float) {
        alur += Alur().apply { titik += peta(x, y) }
        kini = titik(x, y)
    }

    override fun lineTo(x: Float, y: Float) {
        if (alur.isEmpty() || alur.last().tutup) moveTo(kini.x.toFloat(), kini.y.toFloat())
        alur.last().titik += peta(x, y)
        kini = titik(x, y)
    }

    override fun curveTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
        if (alur.isEmpty() || alur.last().tutup) moveTo(kini.x.toFloat(), kini.y.toFloat())
        alur.last().apply {
            kurva = true
            titik += peta(x1, y1)
            titik += peta(x2, y2)
            titik += peta(x3, y3)
        }
        kini = titik(x3, y3)
    }

    override fun getCurrentPoint(): Titik = kini

    override fun closePath() {
        alur.lastOrNull()?.tutup = true
    }

    override fun endPath() {
        if (akanJepit) {
            akanJepit = false
            val t = alur.flatMap { it.titik }
            if (t.isNotEmpty()) {
                val k = kotakDari(t, 0)
                val persegi = alur.all { !it.kurva && siku(it.titik) }
                jepit = Jepit(k.jepit(jepit.k), if (persegi) jepit.lengkung && !jepit.k.lebarkan(-2f).memuat(k) else true)
            }
        }
        alur.clear()
    }

    override fun clip(windingRule: AturanIsi) {
        akanJepit = true
    }

    /** Gradasi memenuhi seluruh wilayah jepitan. */
    override fun shadingFill(shadingName: COSName) = tambah(lembar.bentuk, jepit.k)

    private fun siku(t: List<FloatArray>) =
        t.size <= 5 && (t + listOf(t[0])).zipWithNext().all { (a, b) -> abs(a[0] - b[0]) < 0.8f || abs(a[1] - b[1]) < 0.8f }

    override fun strokePath() {
        val w = warna.garis
        for (s in alur) goreskan(s, w)
        endPath()
    }

    override fun fillPath(windingRule: AturanIsi) {
        val w = warna.isi
        if (graphicsState.nonStrokeAlphaConstant > 0.02) for (s in alur) isikan(s, w)
        endPath()
    }

    override fun fillAndStrokePath(windingRule: AturanIsi) {
        val isi = warna.isi
        for (s in alur) isikan(s, isi)
        strokePath()
    }

    private fun kotakDari(t: List<FloatArray>, w: Int) =
        Kotak(t.minOf { it[0] }, t.minOf { it[1] }, t.maxOf { it[0] }, t.maxOf { it[1] }, w)

    private fun goreskan(s: Alur, w: Int?) {
        if (s.titik.size < 2 || w == null || putih(w)) return
        val tebal = max(0.25f, transformWidth(graphicsState.lineWidth))
        val t = if (s.tutup) s.titik + listOf(s.titik[0]) else s.titik
        val lurus = !s.kurva && t.zipWithNext().all { (a, b) -> abs(a[0] - b[0]) < 0.8f || abs(a[1] - b[1]) < 0.8f }
        if (!lurus || tebal > 6) {
            tambah(lembar.bentuk, kotakDari(s.titik, w))
            return
        }
        for ((a, b) in t.zipWithNext()) {
            val p = min(a[0], b[0])
            val q = min(a[1], b[1])
            val l = abs(a[0] - b[0])
            val h = abs(a[1] - b[1])
            if (max(l, h) < 0.8f) continue
            tambah(lembar.garis, if (l >= h) Kotak(p, q - tebal / 2, p + l, q + tebal / 2, w) else Kotak(p - tebal / 2, q, p + tebal / 2, q + h, w))
        }
    }

    private fun isikan(s: Alur, w: Int?) {
        if (s.titik.size < 3) return
        val k = kotakDari(s.titik, w ?: 0x808080)
        val tipis = min(k.lebar, k.tinggi)
        val panjang = max(k.lebar, k.tinggi)
        when {
            w != null && putih(w) -> {}
            s.kurva || !siku(s.titik) || w == null -> tambah(lembar.bentuk, k)
            tipis <= 2.2f || tipis <= 6.5f && panjang > 9 * tipis -> if (panjang > 1) tambah(lembar.garis, k)
            else -> tambah(lembar.isi, k)
        }
    }

    private fun putih(w: Int) = (w shr 16 and 255) > 250 && (w shr 8 and 255) > 250 && (w and 255) > 250

    /** Peta dan gambar teknik bisa berisi ratusan ribu goresan; selebihnya cukup diwakili wilayahnya. */
    private fun tambah(d: ArrayList<Kotak>, asal: Kotak) {
        if (!asal.beririsan(jepit.k)) return
        val k = asal.jepit(jepit.k)
        if (d.size < 8000) d += k else d[d.lastIndex] = d.last().gabung(k)
    }

    // ---- Gambar

    override fun drawImage(img: PDImage) {
        val m = graphicsState.currentTransformationMatrix
        val t = listOf(0f to 0f, 1f to 0f, 1f to 1f, 0f to 1f).map { (x, y) ->
            val p = m.transformPoint(x, y)
            peta(p.x.toFloat(), p.y.toFloat())
        }
        val k = kotakDari(t, warna.isi ?: 0)
        val tampak = k.jepit(jepit.k)
        if (!k.beririsan(jepit.k) || tampak.luas < 1 && min(k.lebar, k.tinggi) > 2.2f) return
        val terpotong = tampak.luas < 0.97f * k.luas || jepit.lengkung && jepit.k.luas < 1.6f * k.luas
        // Titik (0,0) gambar ada di kiri bawah bila gambar tegak.
        val tegak = abs(t[0][0] - k.x0) < 0.5f && abs(t[0][1] - k.y1) < 0.5f && abs(t[1][0] - k.x1) < 0.5f && abs(t[1][1] - k.y1) < 0.5f
        when {
            min(k.lebar, k.tinggi) <= 2.2f -> if (max(k.lebar, k.tinggi) > 4) tambah(lembar.garis, k)
            img.isStencil -> tambah(lembar.bentuk, k)
            else -> lembar.citra += Citra(tampak, img, tegak && !terpotong)
        }
    }

    companion object {
        private val MATEMATIKA = Regex(
            "^(?:cmmib|cmmi|cmsy|cmex|cmbsy|ms[ab]m|eufm|eur[mb]|eusm|rsfs|stmary|wasy|lasy|esint|[tp]xsy|[tp]xmi|[tp]xex|lmmath|mtsy|mtmi|mtex|mt-?extra|mathjax_(?:math|size|ams)|" +
                "cambria ?math|latinmodernmath|stix.*math|xits.*math|asana-?math|texgyre.*math|euclid(?:symbol|extra|math))",
        )
        private val SIMBOL = mapOf(
            0xB7 to '•', 0xA7 to '▪', 0xD8 to '➢', 0xFC to '✓', 0x76 to '❖', 0x71 to '❑', 0xA8 to '□', 0xE0 to '→',
            0x6C to '●', 0x6E to '■', 0x6F to '□', 0xFE to '☑', 0xFB to '✗', 0xF0 to '⇨', 0xA0 to ' ', 0x2D to '−',
        )
        private val KELUARGA = mapOf(
            "arial" to "Arial", "helvetica" to "Arial", "helveticaneue" to "Arial", "liberationsans" to "Arial",
            "nimbussanl" to "Arial", "nimbussans" to "Arial", "arimo" to "Arial",
            "timesnewroman" to "Times New Roman", "times" to "Times New Roman", "liberationserif" to "Times New Roman",
            "nimbusromnol" to "Times New Roman", "nimbusroman" to "Times New Roman", "tinos" to "Times New Roman",
            "couriernew" to "Courier New", "courier" to "Courier New", "liberationmono" to "Courier New", "cousine" to "Courier New",
            "nimbusmonl" to "Courier New", "calibri" to "Calibri", "carlito" to "Calibri", "cambria" to "Cambria", "caladea" to "Cambria",
            "segoeui" to "Segoe UI", "bookmanoldstyle" to "Bookman Old Style", "trebuchet" to "Trebuchet MS",
        )
    }
}
