package com.kempis.app.pdf

import com.kempis.app.kata
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Log
import com.kempis.app.Galat
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.rendering.PDFRenderer
import java.io.Closeable
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Satu PDF yang dibuka dua kali: lewat PDFBox untuk membaca isinya, dan lewat penggambar bawaan Android
 * untuk mengambil gambarnya. Penggambar Android jauh lebih cepat, tetapi menolak berkas yang agak rusak,
 * jadi berkas seperti itu dirapikan dulu oleh PDFBox.
 */
class PembacaPdf(ctx: Context, asal: File, private val folder: File, private val batal: () -> Unit) : Perupa, Closeable {
    val dok: PDDocument
    private var berkas = asal
    private var gambar: PdfRenderer? = null
    private var cadangan: PDFRenderer? = null
    private var polos: Pair<Int, PdfRenderer?>? = null
    private var urut = 0
    private val pewarna = Pewarna()

    init {
        PDFBoxResourceLoader.init(ctx)
        folder.mkdirs()
        dok = try {
            PDDocument.load(asal, "", MemoryUsageSetting.setupMixed(48L shl 20).setTempDir(folder))
        } catch (e: InvalidPasswordException) {
            throw Galat(kata("PDF ini dikunci dengan sandi. Buka kuncinya dulu, lalu coba lagi.", "This PDF is password-protected. Unlock it first, then try again."), e)
        } catch (e: IOException) {
            throw Galat(kata("PDF ini rusak dan tidak bisa dibuka.", "This PDF is damaged and can't be opened."), e)
        }
        if (dok.numberOfPages == 0) {
            dok.close()
            throw Galat(kata("PDF ini tidak punya halaman.", "This PDF has no pages."))
        }
        gambar = buka(asal) ?: try {
            val rapi = File(folder, "rapi.pdf")
            dok.isAllSecurityToBeRemoved = true
            dok.save(rapi)
            buka(rapi)?.also { berkas = rapi }
        } catch (e: Exception) {
            Log.w("Kempis", "PDF tidak bisa dirapikan", e)
            null
        }
        if (gambar?.pageCount != dok.numberOfPages) {
            gambar?.close()
            gambar = null
        }
    }

    private fun buka(f: File): PdfRenderer? = try {
        val fd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
        try {
            PdfRenderer(fd)
        } catch (e: Exception) {
            fd.close()
            throw e
        }
    } catch (_: Exception) {
        null
    }

    override fun close() {
        polos?.second?.close()
        gambar?.close()
        dok.close()
    }

    /** Gambar satu halaman penuh dengan latar putih. [skala] 1 berarti 72 titik per inci. */
    fun halaman(i: Int, skala: Float, sisiMaks: Int = 6000): Bitmap {
        val r = gambar
        if (r != null) {
            try {
                r.openPage(i).use { p ->
                    val s = min(skala, sisiMaks / max(p.width, p.height).toFloat().coerceAtLeast(1f))
                    val b = Bitmap.createBitmap(max(1, (p.width * s).roundToInt()), max(1, (p.height * s).roundToInt()), Bitmap.Config.ARGB_8888)
                    b.eraseColor(Color.WHITE)
                    p.render(b, null, Matrix().apply { setScale(s, s) }, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                    return b
                }
            } catch (e: RuntimeException) {
                Log.w("Kempis", "Halaman ${i + 1} memakai penggambar cadangan", e)
            }
        }
        val c = cadangan ?: PDFRenderer(dok).also { cadangan = it }
        val k = dok.getPage(i).cropBox
        return c.renderImage(i, min(skala, sisiMaks / max(k.width, k.height).coerceAtLeast(1f)))
    }

    override fun wilayah(halaman: Int, k: Kotak, tanpaTeks: Boolean, putar: Int): String? {
        batal()
        return try {
            var s = min(2.8f, 3600f / max(k.lebar, k.tinggi).coerceAtLeast(1f))
            // Hiasan kecil digambar lebih rapat supaya tetap tajam saat dibesarkan.
            if (max(k.lebar, k.tinggi) < 220) s = 4f
            var b = potong(halaman, k, tanpaTeks, s) ?: return null
            if (putar != 0) {
                val m = Matrix().apply { postRotate(putar.toFloat()) }
                val p = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
                if (p !== b) b.recycle()
                b = p
            }
            simpan(b)
        } catch (e: Exception) {
            Log.w("Kempis", "Wilayah halaman ${halaman + 1}", e)
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    private fun potong(i: Int, k: Kotak, tanpaTeks: Boolean, s: Float): Bitmap? {
        val w = max(1, (k.lebar * s).roundToInt())
        val h = max(1, (k.tinggi * s).roundToInt())
        val r = if (tanpaTeks) polos(i) else gambar
        if (r == null) {
            if (tanpaTeks) return null
            val penuh = halaman(i, s)
            val f = penuh.width / lebarHalaman(i)
            val x = (k.x0 * f).roundToInt().coerceIn(0, penuh.width - 1)
            val y = (k.y0 * f).roundToInt().coerceIn(0, penuh.height - 1)
            return Bitmap.createBitmap(penuh, x, y, (k.lebar * f).roundToInt().coerceIn(1, penuh.width - x), (k.tinggi * f).roundToInt().coerceIn(1, penuh.height - y))
        }
        r.openPage(if (tanpaTeks) 0 else i).use { p ->
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            b.eraseColor(Color.WHITE)
            p.render(b, Rect(0, 0, w, h), Matrix().apply { setTranslate(-k.x0, -k.y0); postScale(s, s) }, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
            return b
        }
    }

    private fun lebarHalaman(i: Int): Float = dok.getPage(i).let { if (it.rotation % 180 == 0) it.cropBox.width else it.cropBox.height }

    private fun polos(i: Int): PdfRenderer? {
        polos?.let { if (it.first == i) return it.second else it.second?.close() }
        polos = null
        val f = File(folder, "polos.pdf")
        val r = try {
            simpanTanpaTeks(dok, i, f)
            buka(f)
        } catch (e: Exception) {
            Log.w("Kempis", "Latar halaman ${i + 1}", e)
            null
        }
        polos = i to r
        return r
    }

    /** Foto disimpan sebagai JPEG, gambar garis dan yang tembus pandang sebagai PNG. */
    private fun simpan(b: Bitmap): String {
        val png = b.width.toLong() * b.height < 700_000 || jarang(b)
        val nama = "w${++urut}." + if (png) "png" else "jpg"
        File(folder, nama).outputStream().buffered(1 shl 16).use {
            b.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 90, it)
        }
        b.recycle()
        return nama
    }

    /** Gambar dengan sedikit warna, seperti grafik, lebih tajam dan lebih kecil sebagai PNG. */
    private fun jarang(b: Bitmap): Boolean {
        val warna = HashSet<Int>()
        var sama = 0
        var n = 0
        val baris = IntArray(b.width)
        for (y in 0 until b.height step max(1, b.height / 60)) {
            b.getPixels(baris, 0, b.width, 0, y, b.width, 1)
            for (x in 1 until b.width) {
                n++
                if (baris[x] == baris[x - 1]) sama++
                if (x % 7 == 0 && warna.size < 4000) warna += baris[x]
            }
        }
        return n > 0 && sama > 0.8f * n && warna.size < 3000
    }

    override fun gambar(c: Citra, halaman: Int): String? {
        batal()
        val o = c.sumber as? PDImageXObject ?: return if (c.tegak) wilayah(halaman, c.kotak, false) else null
        if (!c.tegak) return null
        return try {
            jpegAsli(o)?.let { return tulis(it, "jpg") }
            if (o.width.toLong() * o.height > 16_000_000L) return null
            val b = CitraPdf.urai(o, pewarna) ?: return null
            if (b.hasAlpha() && !tembus(b)) b.setHasAlpha(false)
            if (b.hasAlpha()) {
                val nama = "g${++urut}.png"
                File(folder, nama).outputStream().buffered(1 shl 16).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
                b.recycle()
                nama
            } else simpan(b)
        } catch (e: Exception) {
            Log.w("Kempis", "Gambar halaman ${halaman + 1}: $e")
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    private fun tembus(b: Bitmap): Boolean {
        val baris = IntArray(b.width)
        for (y in 0 until b.height) {
            b.getPixels(baris, 0, b.width, 0, y, b.width, 1)
            if (baris.any { it ushr 24 < 250 }) return true
        }
        return false
    }

    /** Data JPEG apa adanya, tanpa dikompres ulang, bila warnanya memang RGB atau abu-abu biasa. */
    private fun jpegAsli(o: PDImageXObject): ByteArray? {
        val s = o.cosObject
        if (CitraPdf.saringanAkhir(s) != COSName.DCT_DECODE && CitraPdf.saringanAkhir(s) != COSName.DCT_DECODE_ABBREVIATION) return null
        if (s.containsKey(COSName.SMASK) || s.containsKey(COSName.MASK) || s.containsKey(COSName.DECODE)) return null
        if (pewarna.ruang(s.getDictionaryObject(COSName.COLORSPACE, COSName.CS), null)?.jenis !in setOf('a', 'r')) return null
        val d = o.stream.createInputStream(listOf("DCTDecode", "DCT")).use { it.readBytes() }
        return d.takeIf { it.size > 200 && it[0] == 0xFF.toByte() && it[1] == 0xD8.toByte() && com.kempis.app.Gambar.komponenJpeg(it) in setOf(1, 3) }
    }

    override fun tulis(data: ByteArray, ekor: String): String {
        val nama = "t${++urut}.$ekor"
        File(folder, nama).writeBytes(data)
        return nama
    }
}
