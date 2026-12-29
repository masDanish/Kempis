package com.kempis.app.pdf

import android.graphics.Bitmap
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSNumber
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.io.InputStream

/** Mengurai gambar PDF yang disimpan sebagai titik mentah, dalam ruang warna apa pun. */
object CitraPdf {
    private val TERKODE = setOf(COSName.DCT_DECODE, COSName.DCT_DECODE_ABBREVIATION, COSName.JPX_DECODE, COSName.JBIG2_DECODE)

    fun saringanAkhir(s: COSStream): COSName? = when (val f = s.getDictionaryObject(COSName.FILTER, COSName.F)) {
        is COSArray -> if (f.size() == 0) null else f.getObject(f.size() - 1) as? COSName
        else -> f as? COSName
    }

    /** null bila gambarnya memakai kompresi foto, yang lebih baik ditangani cara lain. */
    fun urai(o: PDImageXObject, p: Pewarna): Bitmap? {
        val s = o.cosObject
        if (saringanAkhir(s) in TERKODE || o.isStencil) return null
        val w = o.width
        val h = o.height
        val ruang = p.ruang(s.getDictionaryObject(COSName.COLORSPACE, COSName.CS), null) ?: return null
        val piksel = baca(o, ruang, w, h) ?: return null
        val alfa = topeng(s, w, h)
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val baris = IntArray(w)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val i = y * w + x
                baris[x] = piksel[i] or ((if (alfa == null) 255 else alfa[i].toInt() and 255) shl 24)
            }
            b.setPixels(baris, 0, w, 0, y, w, 1)
        }
        b.setHasAlpha(alfa != null)
        return b
    }

    private fun baca(o: PDImageXObject, r: Pewarna.Ruang, w: Int, h: Int): IntArray? {
        if (r.n == 0) return null
        val bit = o.bitsPerComponent.takeIf { it in setOf(1, 2, 4, 8, 16) } ?: return null
        val maks = ((1L shl bit) - 1).toFloat()
        val d = (o.cosObject.getDictionaryObject(COSName.DECODE, COSName.D) as? COSArray)?.toFloatArray()?.takeIf { it.size >= 2 * r.n }
        val awal = FloatArray(r.n) { d?.get(2 * it) ?: r.batas[it].start }
        val lebar = FloatArray(r.n) { (d?.get(2 * it + 1) ?: if (r.jenis == 'i') maks else r.batas[it].endInclusive) - awal[it] }
        val hasil = IntArray(w * h)
        val k = FloatArray(r.n)
        val bitaBaris = (w.toLong() * r.n * bit + 7).toInt() / 8
        val buf = ByteArray(bitaBaris)
        // Gambar berindeks dan abu-abu hanya punya sedikit nilai, jadi cukup dihitung sekali.
        val tabel = if (r.n == 1 && bit <= 8) IntArray(maks.toInt() + 1) { v -> k[0] = awal[0] + v / maks * lebar[0]; r.rgb(k) ?: 0 } else null
        var kunci = 0L
        var terakhir = 0
        var ada = false
        o.stream.createInputStream().use { i ->
            for (y in 0 until h) {
                if (!penuh(i, buf)) return if (y > h / 2) hasil else null
                var pos = 0
                for (x in 0 until w) {
                    var c = 0L
                    for (n in 0 until r.n) {
                        val v = when (bit) {
                            8 -> buf[pos++].toInt() and 255
                            16 -> { pos += 2; (buf[pos - 2].toInt() and 255 shl 8) or (buf[pos - 1].toInt() and 255) }
                            else -> (buf[pos shr 3].toInt() shr (8 - bit - (pos and 7)) and maks.toInt()).also { pos += bit }
                        }
                        if (tabel != null) { hasil[y * w + x] = tabel[v] } else {
                            c = c * 65537 + v
                            k[n] = awal[n] + v / maks * lebar[n]
                        }
                    }
                    if (tabel == null) {
                        if (!ada || c != kunci) { kunci = c; terakhir = r.rgb(k) ?: 0; ada = true }
                        hasil[y * w + x] = terakhir
                    }
                }
            }
        }
        return hasil
    }

    private fun penuh(i: InputStream, b: ByteArray): Boolean {
        var n = 0
        while (n < b.size) {
            val r = i.read(b, n, b.size - n)
            if (r < 0) return false
            n += r
        }
        return true
    }

    /** Keburaman tiap titik, diperbesar atau diperkecil ke ukuran gambarnya. */
    private fun topeng(s: COSStream, w: Int, h: Int): ByteArray? {
        val halus = s.getDictionaryObject(COSName.SMASK) as? COSStream
        val m = halus ?: s.getDictionaryObject(COSName.MASK) as? COSStream ?: return null
        if (saringanAkhir(m) in TERKODE) return null
        val mw = m.getInt(COSName.WIDTH, COSName.W)
        val mh = m.getInt(COSName.HEIGHT, COSName.H)
        val bit = if (halus == null) 1 else m.getInt(COSName.BITS_PER_COMPONENT, COSName.BPC, 8)
        if (mw <= 0 || mh <= 0 || bit !in setOf(1, 2, 4, 8)) return null
        val d = m.getDictionaryObject(COSName.DECODE, COSName.D) as? COSArray
        val balik = (d?.getObject(0) as? COSNumber)?.floatValue() == 1f
        val isi = m.createInputStream().use { it.readBytes() }
        val bitaBaris = (mw * bit + 7) / 8
        if (isi.size < bitaBaris.toLong() * mh) return null
        val maks = (1 shl bit) - 1
        return ByteArray(w * h) { i ->
            val x = (i % w).toLong() * mw / w
            val y = (i / w).toLong() * mh / h
            val pos = x.toInt() * bit
            var v = (isi[y.toInt() * bitaBaris + (pos shr 3)].toInt() shr (8 - bit - (pos and 7)) and maks) * 255 / maks
            if (balik) v = 255 - v
            // Pada topeng biasa, angka 1 berarti bagian yang disembunyikan.
            (if (halus == null) 255 - v else v).toByte()
        }
    }
}
