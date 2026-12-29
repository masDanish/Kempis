package com.kempis.app.pdf

import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSNumber
import com.tom_roush.pdfbox.cos.COSObject
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.function.PDFunction
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Mengartikan ruang warna PDF. PDFBox versi Android hanya mengenal abu-abu dan RGB, sehingga warna cetak (CMYK),
 * warna berprofil, dan warna berindeks akan tertukar bila tidak diartikan sendiri.
 */
class Pewarna {
    /** [jenis]: a = abu-abu, r = RGB, c = CMYK, l = Lab, i = berindeks, s = tinta khusus, p = pola. */
    class Ruang(val jenis: Char, val n: Int, val awal: FloatArray, val batas: List<ClosedFloatingPointRange<Float>>, private val ubah: (FloatArray) -> Int?) {
        fun rgb(k: FloatArray): Int? = if (k.size < n) null else ubah(k)
    }

    private val ingatan = HashMap<COSBase, Ruang?>()

    fun ruang(cs: COSBase?, res: PDResources?, dalam: Int = 0): Ruang? {
        if (cs == null || dalam > 6) return null
        if (cs is COSObject) return ruang(cs.`object`, res, dalam + 1)
        if (cs is COSName) return when (cs.name) {
            "DeviceGray", "G", "CalGray" -> ABU
            "DeviceRGB", "RGB", "CalRGB" -> RGB
            "DeviceCMYK", "CMYK" -> CMYK
            "Pattern" -> POLA
            else -> {
                val d = res?.cosObject?.getDictionaryObject(COSName.COLORSPACE) as? COSDictionary
                ruang(d?.getDictionaryObject(cs), res, dalam + 1)
            }
        }
        if (cs !is COSArray || cs.size() == 0) return null
        return ingatan.getOrPut(cs) {
            try {
                larik(cs, res, dalam)
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun larik(a: COSArray, res: PDResources?, dalam: Int): Ruang? = when (val nama = (a.getObject(0) as? COSName)?.name) {
        "ICCBased" -> {
            val s = a.getObject(1) as? COSStream
            when (s?.getInt(COSName.N)) {
                1 -> ABU
                3 -> ruang(s.getDictionaryObject(COSName.ALTERNATE), res, dalam + 1)?.takeIf { it.jenis == 'l' } ?: RGB
                4 -> CMYK
                else -> ruang(s?.getDictionaryObject(COSName.ALTERNATE), res, dalam + 1)
            }
        }
        "Lab" -> lab(a.getObject(1) as? COSDictionary)
        "Indexed", "I" -> {
            val dasar = ruang(a.getObject(1), res, dalam + 1) ?: RGB
            val maks = (a.getObject(2) as COSNumber).intValue()
            val tabel = when (val t = a.getObject(3)) {
                is COSString -> t.bytes
                is COSStream -> t.createInputStream().use { it.readBytes() }
                else -> ByteArray(0)
            }
            val warna = IntArray(maks + 1) { i ->
                val k = FloatArray(dasar.n) { c ->
                    val v = (tabel.getOrElse(i * dasar.n + c) { 0 }.toInt() and 255) / 255f
                    dasar.batas[c].let { it.start + v * (it.endInclusive - it.start) }
                }
                dasar.rgb(k) ?: 0
            }
            Ruang('i', 1, floatArrayOf(0f), listOf(0f..maks.toFloat())) { warna[it[0].roundToInt().coerceIn(0, maks)] }
        }
        "Separation", "DeviceN" -> {
            val tinta = if (nama == "Separation") listOf((a.getObject(1) as? COSName)?.name)
            else (a.getObject(1) as COSArray).let { t -> (0 until t.size()).map { (t.getObject(it) as? COSName)?.name } }
            val lain = ruang(a.getObject(2), res, dalam + 1) ?: CMYK
            val f = PDFunction.create(a.getObject(3))
            val n = tinta.size
            Ruang('s', n, FloatArray(n) { 1f }, List(n) { 0f..1f }) { k ->
                if (tinta.all { it == "None" }) null
                else if (n == 1 && tinta[0] == "All") abu(1 - k[0])
                else lain.rgb(f.eval(k.copyOf(n)))
            }
        }
        "Pattern" -> POLA
        else -> ruang(a.getObject(0) as? COSName, null, dalam + 1)
    }

    private fun lab(d: COSDictionary?): Ruang {
        fun baca(k: String, bawaan: FloatArray) = (d?.getDictionaryObject(COSName.getPDFName(k)) as? COSArray)?.toFloatArray()?.takeIf { it.size >= bawaan.size } ?: bawaan
        val r = baca("Range", floatArrayOf(-100f, 100f, -100f, 100f))
        return Ruang('l', 3, floatArrayOf(0f, 0f, 0f), listOf(0f..100f, r[0]..r[1], r[2]..r[3])) { k ->
            val y = (k[0] + 16) / 116
            fun g(t: Float) = if (t > 6f / 29) t * t * t else 108f / 841 * (t - 4f / 29)
            // Titik putihnya disamakan dengan layar, jadi putih tetap putih.
            val cx = g(y + k[1] / 500) * 0.9505f
            val cy = g(y)
            val cz = g(y - k[2] / 200) * 1.089f
            fun s(v: Float): Int {
                val c = v.coerceIn(0f, 1f)
                return ((if (c <= 0.0031308f) 12.92f * c else 1.055f * c.pow(1 / 2.4f) - 0.055f) * 255).roundToInt()
            }
            s(3.2406f * cx - 1.5372f * cy - 0.4986f * cz) shl 16 or (s(-0.9689f * cx + 1.8758f * cy + 0.0415f * cz) shl 8) or s(0.0557f * cx - 0.2040f * cy + 1.0570f * cz)
        }
    }

    companion object {
        private fun abu(v: Float): Int = (v.coerceIn(0f, 1f) * 255).roundToInt() * 0x010101

        val ABU = Ruang('a', 1, floatArrayOf(0f), listOf(0f..1f)) { abu(it[0]) }
        val RGB = Ruang('r', 3, floatArrayOf(0f, 0f, 0f), List(3) { 0f..1f }) { k ->
            var w = 0
            for (i in 0..2) w = w shl 8 or (k[i].coerceIn(0f, 1f) * 255).roundToInt()
            w
        }
        private val POLA = Ruang('p', 0, FloatArray(0), emptyList()) { null }

        /** Warna layar untuk ke-16 campuran penuh tinta cetak: bit 0 sian, 1 magenta, 2 kuning, 3 hitam. */
        private val TINTA = intArrayOf(
            0xFFFFFF, 0x00AEEF, 0xEC008C, 0x2E3192, 0xFFF200, 0x00A651, 0xED1C24, 0x363639,
            0x000000, 0x001019, 0x1C0008, 0x05030F, 0x1C1700, 0x001005, 0x1A0000, 0x000000,
        )

        val CMYK = Ruang('c', 4, floatArrayOf(0f, 0f, 0f, 1f), List(4) { 0f..1f }) { k ->
            val c = FloatArray(4) { k[it].coerceIn(0f, 1f) }
            var r = 0f
            var g = 0f
            var b = 0f
            for (i in 0..15) {
                var w = 1f
                for (j in 0..3) w *= if (i shr j and 1 == 1) c[j] else 1 - c[j]
                r += w * (TINTA[i] shr 16 and 255)
                g += w * (TINTA[i] shr 8 and 255)
                b += w * (TINTA[i] and 255)
            }
            r.roundToInt() shl 16 or (g.roundToInt() shl 8) or b.roundToInt()
        }
    }

    // ---- Warna yang sedang dipakai selama halaman dibaca

    /** Ruang dan warna aktif untuk isian dan goresan. null berarti pola atau gradasi. */
    private class Kini(var ruangIsi: Ruang? = ABU, var isi: Int? = 0, var ruangGaris: Ruang? = ABU, var garis: Int? = 0) {
        fun salin() = Kini(ruangIsi, isi, ruangGaris, garis)
    }

    private var kini = Kini()
    private val tumpukan = ArrayList<Kini>()

    val isi get() = kini.isi
    val garis get() = kini.garis

    fun simpan() { tumpukan += kini.salin() }

    fun kembalikan() { if (tumpukan.isNotEmpty()) kini = tumpukan.removeAt(tumpukan.lastIndex) }

    /** Jalankan [kerja] lalu kembalikan warnanya seperti semula, misalnya untuk isi sebuah formulir. */
    fun sementara(kerja: () -> Unit) {
        val lama = kini.salin()
        val tinggi = tumpukan.size
        try {
            kerja()
        } finally {
            while (tumpukan.size > tinggi) tumpukan.removeAt(tumpukan.lastIndex)
            kini = lama
        }
    }

    fun perintah(nama: String, isi: List<COSBase>, res: PDResources?) {
        fun angka() = isi.filterIsInstance<COSNumber>().map { it.floatValue() }.toFloatArray()
        fun pasang(r: Ruang?, garis: Boolean, k: FloatArray?) {
            val w = if (r == null) null else r.rgb(k ?: r.awal)
            if (garis) { kini.ruangGaris = r; kini.garis = w } else { kini.ruangIsi = r; kini.isi = w }
        }
        when (nama) {
            "g" -> pasang(ABU, false, angka())
            "G" -> pasang(ABU, true, angka())
            "rg" -> pasang(RGB, false, angka())
            "RG" -> pasang(RGB, true, angka())
            "k" -> pasang(CMYK, false, angka())
            "K" -> pasang(CMYK, true, angka())
            "cs" -> pasang(ruang(isi.firstOrNull(), res), false, null)
            "CS" -> pasang(ruang(isi.firstOrNull(), res), true, null)
            "sc", "scn" -> pasang(kini.ruangIsi, false, angka())
            "SC", "SCN" -> pasang(kini.ruangGaris, true, angka())
        }
    }
}
