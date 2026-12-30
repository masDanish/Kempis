// Gambar Android di atas Java2D, hanya bagian yang dipakai kode bersama.
package android.graphics

import android.content.ContentResolver
import android.net.Uri
import com.kempis.app.Program
import java.awt.AlphaComposite
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageTypeSpecifier
import javax.imageio.plugins.jpeg.JPEGImageWriteParam
import javax.imageio.ImageWriteParam
import kotlin.math.max
import kotlin.math.roundToInt

class Bitmap internal constructor(w: Int, h: Int, private var alfa: Boolean) : BufferedImage(w, h, if (alfa) TYPE_INT_ARGB else TYPE_INT_RGB) {
    enum class Config { ARGB_8888 }
    enum class CompressFormat { JPEG, PNG, WEBP, WEBP_LOSSY, WEBP_LOSSLESS }

    fun hasAlpha() = alfa && !padat
    private var padat = false
    fun setHasAlpha(v: Boolean) { padat = !v }
    fun recycle() {}

    fun getPixels(p: IntArray, geser: Int, langkah: Int, x: Int, y: Int, w: Int, h: Int) { getRGB(x, y, w, h, p, geser, langkah) }
    fun setPixels(p: IntArray, geser: Int, langkah: Int, x: Int, y: Int, w: Int, h: Int) = setRGB(x, y, w, h, p, geser, langkah)
    fun copy(@Suppress("UNUSED_PARAMETER") c: Config, @Suppress("UNUSED_PARAMETER") ubah: Boolean): Bitmap = salin(this, hasAlpha())

    fun eraseColor(c: Int) {
        val g = createGraphics()
        g.composite = AlphaComposite.Src
        g.color = java.awt.Color(c, true)
        g.fillRect(0, 0, width, height)
        g.dispose()
    }

    fun compress(f: CompressFormat, mutu: Int, o: OutputStream): Boolean = when (f) {
        CompressFormat.PNG -> ImageIO.write(if (hasAlpha() || !alfa) this else salin(this, false), "png", o)
        CompressFormat.JPEG -> { jpeg(if (alfa) salin(this, false) else this, mutu, o); true }
        else -> { webp(f, mutu, o); true }
    }

    private fun jpeg(b: BufferedImage, mutu: Int, o: OutputStream) {
        val w = ImageIO.getImageWritersByFormatName("jpeg").next()
        try {
            ImageIO.createImageOutputStream(o).use { s ->
                w.output = s
                val p = (w.defaultWriteParam as JPEGImageWriteParam).apply {
                    compressionMode = ImageWriteParam.MODE_EXPLICIT
                    compressionQuality = mutu / 100f
                    optimizeHuffmanTables = true
                }
                w.write(w.getDefaultImageMetadata(ImageTypeSpecifier(b), p), IIOImage(b, null, null), p)
            }
        } finally {
            w.dispose()
        }
    }

    private fun webp(f: CompressFormat, mutu: Int, o: OutputStream) {
        val rugi = f != CompressFormat.WEBP_LOSSLESS && !(f == CompressFormat.WEBP && mutu == 100)
        val masuk = File.createTempFile("webp", ".png")
        val keluar = File.createTempFile("webp", ".webp")
        try {
            masuk.outputStream().buffered(1 shl 16).use { compress(CompressFormat.PNG, 100, it) }
            Program.ffmpeg(
                listOf("-i", masuk.path, "-frames:v", "1", "-c:v", "libwebp") +
                    (if (rugi) listOf("-lossless", "0", "-pix_fmt", if (hasAlpha()) "yuva420p" else "yuv420p", "-q:v", "$mutu") else listOf("-lossless", "1", "-q:v", "$mutu")) +
                    listOf("-compression_level", "5", "-update", "1", keluar.path),
            )
            keluar.inputStream().use { it.copyTo(o) }
        } finally {
            masuk.delete()
            keluar.delete()
        }
    }

    companion object {
        @JvmStatic fun createBitmap(w: Int, h: Int, @Suppress("UNUSED_PARAMETER") c: Config) = Bitmap(w, h, true)

        @JvmStatic fun createBitmap(b: Bitmap, x: Int, y: Int, w: Int, h: Int) = Bitmap(w, h, b.hasAlpha()).also { t ->
            t.createGraphics().run { composite = AlphaComposite.Src; drawImage(b, -x, -y, null); dispose() }
        }

        /** Diputar atau dicermin menurut [m], lalu digeser supaya mulai dari titik nol. */
        @JvmStatic fun createBitmap(b: Bitmap, x: Int, y: Int, w: Int, h: Int, m: Matrix, @Suppress("UNUSED_PARAMETER") halus: Boolean): Bitmap {
            val s = if (x == 0 && y == 0 && w == b.width && h == b.height) b else createBitmap(b, x, y, w, h)
            val k = m.t.createTransformedShape(java.awt.Rectangle(0, 0, w, h)).bounds2D
            val t = Bitmap(max(1, k.width.roundToInt()), max(1, k.height.roundToInt()), true)
            t.createGraphics().run {
                rapi(this)
                transform(AffineTransform.getTranslateInstance(-k.x, -k.y))
                drawImage(s, m.t, null)
                dispose()
            }
            return if (s.hasAlpha()) t else salin(t, false)
        }

        /** Java2D hanya menghitung empat titik tetangga, jadi pengecilan yang jauh dilakukan bertahap. */
        @JvmStatic fun createScaledBitmap(b: Bitmap, w: Int, h: Int, @Suppress("UNUSED_PARAMETER") halus: Boolean): Bitmap {
            var x = b
            while (x.width / 2 >= w && x.height / 2 >= h) x = skala(x, max(w, (x.width + 1) / 2), max(h, (x.height + 1) / 2))
            return if (x.width == w && x.height == h) x else skala(x, w, h)
        }

        private fun skala(b: Bitmap, w: Int, h: Int) = Bitmap(w, h, b.hasAlpha()).also { t ->
            t.createGraphics().run { rapi(this); composite = AlphaComposite.Src; drawImage(b, 0, 0, w, h, null); dispose() }
        }

        private fun rapi(g: java.awt.Graphics2D) {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
        }

        private fun salin(b: BufferedImage, alfa: Boolean): Bitmap = dari(b, alfa)

        fun dari(b: BufferedImage, alfa: Boolean = b.colorModel.hasAlpha()): Bitmap = Bitmap(b.width, b.height, alfa).also { t ->
            t.createGraphics().run {
                if (!alfa) { color = if (b is Bitmap) java.awt.Color.BLACK else java.awt.Color.WHITE; fillRect(0, 0, b.width, b.height) } else composite = AlphaComposite.Src
                drawImage(b, 0, 0, null)
                dispose()
            }
        }
    }
}

object BitmapFactory {
    class Options {
        var inJustDecodeBounds = false
        var inSampleSize = 1
        var outWidth = -1
        var outHeight = -1
        var outMimeType: String? = null
    }

    fun decodeFile(p: String, o: Options? = null): Bitmap? = File(p).takeIf { it.length() > 0 }?.let { decodeByteArray(it.readBytes(), 0, it.length().toInt(), o) }

    /** null bila datanya bukan gambar yang dikenali. */
    fun decodeByteArray(d: ByteArray, awal: Int, n: Int, o: Options? = null): Bitmap? {
        val webp = n > 16 && String(d, awal + 8, 4, Charsets.ISO_8859_1) == "WEBP"
        try {
            if (!webp) ImageIO.createImageInputStream(ByteArrayInputStream(d, awal, n)).use { s ->
                val r = ImageIO.getImageReaders(s).asSequence().firstOrNull() ?: return@use
                try {
                    r.input = s
                    if (o != null) { o.outWidth = r.getWidth(0); o.outHeight = r.getHeight(0); o.outMimeType = r.originatingProvider.mimeTypes?.firstOrNull() }
                    if (o?.inJustDecodeBounds == true) return null
                    var b = Bitmap.dari(r.read(0))
                    val x = o?.inSampleSize ?: 1
                    if (x > 1) b = Bitmap.createScaledBitmap(b, max(1, b.width / x), max(1, b.height / x), true)
                    return b
                } finally {
                    r.dispose()
                }
            }
        } catch (_: IOException) {
        } catch (_: RuntimeException) {
        }
        // JPEG warna cetak, WebP, HEIC, dan AVIF tidak dikenal Java, jadi diurai FFmpeg.
        val b = lewatFfmpeg(d.copyOfRange(awal, awal + n)) ?: return null
        if (o != null) { o.outWidth = b.width; o.outHeight = b.height; if (webp) o.outMimeType = "image/webp" else if (n > 2 && d[awal] == 0xFF.toByte()) o.outMimeType = "image/jpeg" }
        return if (o?.inJustDecodeBounds == true) null else b
    }

    private fun lewatFfmpeg(d: ByteArray): Bitmap? {
        val masuk = File.createTempFile("gambar", ".bin")
        return try {
            masuk.writeBytes(d)
            ImageDecoder.lewatFfmpeg(masuk)
        } catch (_: IOException) {
            null
        } finally {
            masuk.delete()
        }
    }
}

object Color {
    const val WHITE = -1
    fun rgb(r: Int, g: Int, b: Int) = (255 shl 24) or (r shl 16) or (g shl 8) or b
}

data class Rect(val left: Int, val top: Int, val right: Int, val bottom: Int)

object PorterDuff { enum class Mode { CLEAR } }
class PorterDuffXfermode(val mode: PorterDuff.Mode)
class Paint { var xfermode: PorterDuffXfermode? = null }

class Canvas(private val b: Bitmap) {
    private inline fun gambar(isi: java.awt.Graphics2D.() -> Unit) { val g = b.createGraphics(); g.isi(); g.dispose() }

    fun drawColor(c: Int) = gambar { color = java.awt.Color(c, true); fillRect(0, 0, b.width, b.height) }
    fun drawBitmap(x: Bitmap, kiri: Float, atas: Float, @Suppress("UNUSED_PARAMETER") p: Paint?) =
        gambar { transform(AffineTransform.getTranslateInstance(kiri.toDouble(), atas.toDouble())); drawImage(x, 0, 0, null) }
    fun drawRect(r: Rect, p: Paint) = gambar { if (p.xfermode != null) composite = AlphaComposite.Clear; fillRect(r.left, r.top, r.right - r.left, r.bottom - r.top) }
}

class Matrix {
    val t = AffineTransform()
    fun setScale(x: Float, y: Float) = t.setToScale(x.toDouble(), y.toDouble())
    fun setTranslate(x: Float, y: Float) = t.setToTranslation(x.toDouble(), y.toDouble())
    fun postScale(x: Float, y: Float) = t.preConcatenate(AffineTransform.getScaleInstance(x.toDouble(), y.toDouble()))
    fun postRotate(sudut: Float) = t.preConcatenate(AffineTransform.getRotateInstance(Math.toRadians(sudut.toDouble())))
}

/** Membuka gambar apa pun dan menegakkannya menurut catatan arah dari kamera. */
class ImageDecoder private constructor(private val lebar: Int, private val tinggi: Int) {
    class Source(val f: File)
    class ImageInfo(val size: Ukuran, val isAnimated: Boolean, val mimeType: String)
    class Ukuran(val width: Int, val height: Int)
    class Drawable

    var allocator = 0
    var isMutableRequired = false
    internal var kecil: Ukuran? = null
    fun setTargetSize(w: Int, h: Int) { kecil = Ukuran(w, h) }

    companion object {
        const val ALLOCATOR_SOFTWARE = 1
        /** Yang tidak dikenal di sini diserahkan ke FFmpeg oleh kode bersama. */
        private val TIPE = mapOf("jpg" to "image/jpeg", "png" to "image/png", "gif" to "image/gif", "bmp" to "image/x-ms-bmp", "webp" to "image/webp", "heic" to "image/heif", "avif" to "image/avif", "tiff" to "image/tiff", "ico" to "image/x-ico")

        fun createSource(f: File) = Source(f)
        fun createSource(@Suppress("UNUSED_PARAMETER") r: ContentResolver, u: Uri) = Source(File(u.path))

        private fun tipe(f: File): String {
            val e = com.kempis.app.Kenali.format(f.name, "", null) { f.inputStream() }
            return TIPE[if (e == "jpeg") "jpg" else if (e == "tif") "tiff" else e] ?: throw IOException("Format $e")
        }

        private fun bergerak(f: File, tipe: String): Boolean = when (tipe) {
            "image/gif" -> ImageIO.createImageInputStream(f).use { s ->
                val r = ImageIO.getImageReadersByFormatName("gif").next()
                try { r.input = s; r.getNumImages(true) > 1 } catch (_: Exception) { false } finally { r.dispose() }
            }
            "image/webp" -> f.inputStream().use { i -> val d = i.readNBytes(32); d.size > 21 && String(d, 12, 4, Charsets.ISO_8859_1) == "VP8X" && d[20].toInt() and 2 != 0 }
            "image/avif" -> f.inputStream().use { i -> String(i.readNBytes(12), Charsets.ISO_8859_1).endsWith("avis") }
            else -> false
        }

        fun decodeDrawable(s: Source, atur: (ImageDecoder, ImageInfo, Source) -> Unit): Drawable {
            val t = tipe(s.f)
            atur(ImageDecoder(0, 0), ImageInfo(Ukuran(0, 0), bergerak(s.f, t), t), s)
            return Drawable()
        }

        fun decodeBitmap(s: Source, atur: (ImageDecoder, ImageInfo, Source) -> Unit): Bitmap {
            val t = tipe(s.f)
            // Gambar bergerak ditolak lewat [atur] sebelum bingkainya diurai.
            val gerak = bergerak(s.f, t)
            if (gerak) atur(ImageDecoder(1, 1), ImageInfo(Ukuran(1, 1), true, t), s)
            var b: Bitmap = when (t) {
                "image/jpeg", "image/png", "image/gif", "image/x-ms-bmp", "image/tiff" -> try { ImageIO.read(s.f)?.let { Bitmap.dari(it) } } catch (_: IOException) { null } catch (_: RuntimeException) { null } ?: lewatFfmpeg(s.f)
                else -> lewatFfmpeg(s.f)
            }
            if (t in setOf("image/jpeg", "image/png", "image/webp", "image/tiff")) b = tegakkan(b, s.f)
            val d = ImageDecoder(b.width, b.height)
            atur(d, ImageInfo(Ukuran(b.width, b.height), gerak, t), s)
            return d.kecil?.let { Bitmap.createScaledBitmap(b, it.width, it.height, true) } ?: b
        }

        /** Arah JPEG dan WebP diurus [tegakkan]; HEIC dan AVIF menyimpan arahnya sendiri, dan FFmpeg yang menerapkannya. */
        fun lewatFfmpeg(f: File): Bitmap {
            val o = File.createTempFile("urai", ".png")
            try {
                val sendiri = f.inputStream().use { String(it.readNBytes(12), Charsets.ISO_8859_1) }.let { it.length < 8 || it.substring(4, 8) != "ftyp" }
                Program.ffmpeg((if (sendiri) listOf("-noautorotate") else emptyList()) + listOf("-i", f.path, "-frames:v", "1", "-update", "1", o.path))
                return Bitmap.dari(ImageIO.read(o) ?: throw IOException("Gambar kosong"))
            } finally {
                o.delete()
            }
        }

        private fun tegakkan(b: Bitmap, f: File): Bitmap {
            val o = try { androidx.exifinterface.media.ExifInterface(f.path).getAttributeInt("Orientation", 1) } catch (_: Exception) { return b }
            if (o !in 2..8) return b
            val m = Matrix()
            if (o in setOf(2, 4, 5, 7)) m.setScale(-1f, 1f)
            m.postRotate(when (o) { 3, 4 -> 180f; 5, 8 -> 270f; 6, 7 -> 90f; else -> 0f })
            return Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
        }
    }
}
