package com.kempis.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.os.Build
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.util.Matrix
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object UbahGambar {
    private const val PIKSEL_MAKS = 100_000_000L
    private val JPEG = setOf("jpg", "jpeg", "jfif", "jpe")
    private val GERAK = setOf("gif", "webp", "mp4")

    fun jalankan(k: Kerja): List<Hasil> {
        val ke = k.berkas.ke
        k.tahap(kata("Membuka gambar", "Opening the image"), 0.05f)
        val asal = k.salinan(akhir = 0.1f)
        if (ke in GERAK && k.berkas.ext in GERAK) bergerak(k, asal, ke)?.let { return listOf(it) }
        if (ke == "pdf") return listOf(simpan(k, pdf(k, asal), ke))
        if (ke == "docx") return listOf(simpan(k, docx(k, asal), ke))
        val b = urai(k, asal)
        k.cekBatal()
        k.tahap(kata("Menyimpan ${ke.uppercase()}", "Saving ${ke.uppercase()}"), 0.6f)
        val f = tulis(k, b, ke, k.berkas.ext in JPEG + setOf("heic", "heif", "avif"))
        if (ke == "jpg") salinExif(k, asal, f)
        val catatan = if (ke == "mp4") kata("Gambar diam, jadi video 3 detik", "Still image, made into a 3-second video") else if (ke == "ico" && max(b.width, b.height) > 256) kata("Diperkecil menjadi 256 piksel, batas ikon", "Reduced to 256 pixels, the limit for icons") else ""
        return listOf(simpan(k, f, ke, catatan))
    }

    private fun simpan(k: Kerja, f: File, ke: String, catatan: String = "") = k.simpan(f, "${k.dasar}.$ke", catatan)

    /** Buka gambar apa pun: penguraian bawaan Android dulu, lalu FFmpeg, atau LibreOffice untuk gambar vektor. */
    fun urai(k: Kerja, asal: File): Bitmap {
        if (k.berkas.ext == "svg" || k.berkas.ext in setOf("wmf", "emf")) return vektor(k, asal)
        try {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(asal)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                d.isMutableRequired = false
                val piksel = info.size.width.toLong() * info.size.height
                if (piksel > PIKSEL_MAKS) {
                    val s = kotlin.math.sqrt(PIKSEL_MAKS.toDouble() / piksel)
                    d.setTargetSize(max(1, (info.size.width * s).toInt()), max(1, (info.size.height * s).toInt()))
                }
            }
        } catch (e: IOException) {
            Log.i("Kempis", "Gambar ${k.berkas.ext} diurai FFmpeg: ${e.message}")
        }
        val o = k.sementara(".png")
        try {
            Ffmpeg.jalankan(k, listOf("-i", asal.path, "-frames:v", "1", "-update", "1", o.path), 0.0)
            BitmapFactory.decodeFile(o.path)?.let { return it }
        } catch (e: IOException) {
            if (ruangHabis(e)) throw e
        }
        // Foto RAW hampir selalu membawa pratinjau JPEG berukuran penuh.
        try {
            ExifInterface(asal.path).thumbnailBitmap?.takeIf { it.width >= 640 }?.let { return it }
        } catch (_: IOException) {
        }
        throw Galat(kata("Gambar ini tidak bisa dibuka. Mungkin rusak atau formatnya belum didukung.", "This image can't be opened. It may be damaged, or its format isn't supported yet."))
    }

    private fun vektor(k: Kerja, asal: File): Bitmap {
        val pdf = k.sementara(".pdf")
        k.tahap(kata("Menggambar vektor", "Drawing the vector image"), -1f)
        try {
            Kantor.ubah(k, asal, listOf(Kantor.Keluaran(pdf, "pdf")))
        } catch (e: IOException) {
            throw Galat(kata("Gambar vektor ini tidak bisa dibuka.", "This vector image can't be opened."), e)
        }
        val f = File(k.folder, "vektor").apply { mkdirs() }
        return com.kempis.app.pdf.PembacaPdf(k.ctx, pdf, f, k::cekBatal).use { p ->
            val m = p.dok.getPage(0).cropBox
            p.halaman(0, (2000f / max(m.width, m.height)).coerceIn(1f, 8f))
        }
    }

    fun tulis(k: Kerja, b: Bitmap, ke: String, foto: Boolean): File {
        val f = k.sementara(".$ke")
        fun simpan(b: Bitmap, c: Bitmap.CompressFormat, mutu: Int, f: File) =
            f.outputStream().buffered(1 shl 16).use { if (!b.compress(c, mutu, it)) throw IOException("Gambar gagal disimpan") }
        when (ke) {
            "jpg" -> simpan(putih(b), Bitmap.CompressFormat.JPEG, 94, f)
            "png" -> simpan(b, Bitmap.CompressFormat.PNG, 100, f)
            "webp" -> {
                if (max(b.width, b.height) > 16383) throw Galat(kata("Gambar ini terlalu besar untuk WebP. Pilih JPG atau PNG.", "This image is too large for WebP. Choose JPG or PNG."))
                if (Build.VERSION.SDK_INT >= 30) simpan(b, if (foto) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP_LOSSLESS, if (foto) 92 else 70, f)
                else @Suppress("DEPRECATION") simpan(b, Bitmap.CompressFormat.WEBP, if (foto) 92 else 100, f)
            }
            "ico" -> ikon(b, f)
            "bmp" -> bmp(b, f)
            else -> {
                val p = k.sementara(".png")
                simpan(if (ke == "gif") padat(b) else b, Bitmap.CompressFormat.PNG, 100, p)
                val genap = "scale=trunc(iw/2)*2:trunc(ih/2)*2"
                val arg = when (ke) {
                    // Di AVIF, bagian tembus pandang disimpan sebagai gambar kedua.
                    "avif" -> (if (b.hasAlpha()) listOf("-filter_complex", "[0:v]$genap,format=rgba,split[a][b];[a]format=yuv420p[w];[b]alphaextract,format=gray,setparams=colorspace=smpte170m:range=pc[t]", "-map", "[w]", "-map", "[t]")
                    else listOf("-vf", "$genap,format=yuv420p")) + listOf("-frames:v", "1", "-c:v", "libaom-av1", "-still-picture", "1", "-cpu-used", "6", "-crf", "20", "-row-mt", "1")
                    "tiff" -> listOf("-frames:v", "1", "-update", "1", "-compression_algo", "deflate")
                    "mp4" -> VIDEO
                    "gif" -> listOf("-filter_complex", "[0:v]split[a][b];[a]palettegen=stats_mode=single[p];[b][p]paletteuse=dither=sierra2_4a", "-frames:v", "1", "-update", "1")
                    else -> throw Galat(kata("Format ${ke.uppercase()} belum didukung.", "${ke.uppercase()} isn't supported yet."))
                }
                Ffmpeg.jalankan(k, (if (ke == "mp4") listOf("-loop", "1", "-t", "3") else emptyList()) + listOf("-i", p.path) + arg + f.path, 0.0)
                p.delete()
            }
        }
        return f
    }

    /** Bagian tembus pandang menjadi putih, bukan hitam, di format tanpa transparansi. */
    private fun putih(b: Bitmap): Bitmap {
        if (!b.hasAlpha()) return b
        return Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888).also { h ->
            Canvas(h).run { drawColor(Color.WHITE); drawBitmap(b, 0f, 0f, null) }
        }
    }

    /** GIF hanya mengenal tembus pandang penuh, jadi bagian yang setengah tembus dicampur dengan putih. */
    fun padat(b: Bitmap): Bitmap {
        if (!b.hasAlpha()) return b
        val h = b.copy(Bitmap.Config.ARGB_8888, true)
        val p = IntArray(b.width)
        for (y in 0 until b.height) {
            h.getPixels(p, 0, b.width, 0, y, b.width, 1)
            for (x in p.indices) {
                val c = p[x]
                val a = c ushr 24
                if (a == 0 || a == 255) continue
                fun campur(geser: Int) = ((c shr geser and 255) * a + 255 * (255 - a)) / 255
                p[x] = if (a < 24) 0 else Color.rgb(campur(16), campur(8), campur(0))
            }
            h.setPixels(p, 0, b.width, 0, y, b.width, 1)
        }
        return h
    }

    /** Bagian tembus pandang menjadi putih, dan sisinya genap karena H.264 memintanya. */
    private val VIDEO = listOf(
        "-filter_complex", "[0:v]format=rgba,split[a][b];[a]drawbox=c=white:replace=1:t=fill[c];[c][b]overlay=format=auto,fps=30,scale=trunc(iw/2)*2:trunc(ih/2)*2,setsar=1",
        "-c:v", "libx264", "-preset", "veryfast", "-crf", "18", "-pix_fmt", "yuv420p", "-movflags", "+faststart",
    )

    /** Gambar bergerak tetap bergerak. null berarti gambarnya diam. */
    private fun bergerak(k: Kerja, asal: File, ke: String): Hasil? {
        var akhir = emptyList<String>()
        val (masuk, lama) = if (k.berkas.ext == "webp") {
            val g = WebpGerak.urai(k, asal) ?: return null
            // Bingkai terakhir ditulis dua kali di daftarnya, karena FFmpeg baru tahu lamanya dari bingkai berikutnya.
            akhir = listOf("-t", "${g.lama}") + if (ke == "gif") listOf("-final_delay", "${(g.jedaAkhir * 100).roundToInt()}") else emptyList()
            listOf("-f", "concat", "-safe", "0", "-i", g.daftar.path) to g.lama
        } else {
            var banyak = false
            try {
                ImageDecoder.decodeDrawable(ImageDecoder.createSource(asal)) { _, info, _ -> banyak = info.isAnimated }
            } catch (_: IOException) {
            }
            if (!banyak) return null
            listOf("-i", asal.path) to Ffmpeg.periksa(k.ctx, asal).durasi
        }
        val f = k.sementara(".$ke")
        k.tahap(kata("Menyimpan ${ke.uppercase()}", "Saving ${ke.uppercase()}"), 0.4f)
        val arg = when (ke) {
            "webp" -> listOf("-c:v", "libwebp_anim", "-lossless", "0", "-q:v", "80", "-loop", "0")
            "gif" -> listOf("-filter_complex", "[0:v]split[a][b];[a]palettegen=stats_mode=full[p];[b][p]paletteuse=dither=sierra2_4a", "-fps_mode", "vfr", "-loop", "0")
            else -> VIDEO
        }
        Ffmpeg.jalankan(k, masuk + arg + akhir + f.path, lama, 0.4f)
        return simpan(k, f, ke)
    }

    private fun ikon(b: Bitmap, f: File) {
        val sisi = max(b.width, b.height)
        val ukuran = listOf(16, 32, 48, 64, 128, 256).filter { it <= max(16, sisi) || it == 16 }
        val gambar = ukuran.map { u ->
            val s = min(1f, u.toFloat() / sisi)
            val kotak = Bitmap.createBitmap(u, u, Bitmap.Config.ARGB_8888)
            val w = max(1, (b.width * s).roundToInt())
            val h = max(1, (b.height * s).roundToInt())
            val kecil = halus(b, w, h)
            Canvas(kotak).drawBitmap(kecil, (u - w) / 2f, (u - h) / 2f, null)
            ByteArrayOutputStream().also { kotak.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        }
        f.outputStream().buffered().use { o ->
            fun dua(v: Int) { o.write(v and 255); o.write(v shr 8 and 255) }
            fun empat(v: Int) { dua(v and 0xFFFF); dua(v ushr 16) }
            dua(0); dua(1); dua(ukuran.size)
            var pos = 6 + 16 * ukuran.size
            for ((i, u) in ukuran.withIndex()) {
                o.write(u and 255); o.write(u and 255); o.write(0); o.write(0)
                dua(1); dua(32); empat(gambar[i].size); empat(pos)
                pos += gambar[i].size
            }
            gambar.forEach(o::write)
        }
    }

    /** Diperkecil bertahap supaya hasilnya halus. */
    private fun halus(b: Bitmap, w: Int, h: Int): Bitmap {
        var x = b
        while (x.width / 2 >= w && x.height / 2 >= h && x.width > 1 && x.height > 1) x = Bitmap.createScaledBitmap(x, x.width / 2, x.height / 2, true)
        return Bitmap.createScaledBitmap(x, w, h, true)
    }

    private fun bmp(asal: Bitmap, f: File) {
        val b = putih(asal)
        val baris = (b.width * 3 + 3) / 4 * 4
        f.outputStream().buffered(1 shl 16).use { o ->
            fun dua(v: Int) { o.write(v and 255); o.write(v shr 8 and 255) }
            fun empat(v: Int) { dua(v and 0xFFFF); dua(v ushr 16) }
            val isi = baris * b.height
            o.write('B'.code); o.write('M'.code); empat(54 + isi); empat(0); empat(54)
            empat(40); empat(b.width); empat(b.height); dua(1); dua(24); empat(0); empat(isi); empat(3780); empat(3780); empat(0); empat(0)
            val p = IntArray(b.width)
            val d = ByteArray(baris)
            for (y in b.height - 1 downTo 0) {
                b.getPixels(p, 0, b.width, 0, y, b.width, 1)
                for ((x, w) in p.withIndex()) {
                    d[3 * x] = w.toByte()
                    d[3 * x + 1] = (w shr 8).toByte()
                    d[3 * x + 2] = (w shr 16).toByte()
                }
                o.write(d)
            }
        }
    }

    private fun salinExif(k: Kerja, asal: File, tujuan: File) {
        try {
            Gambar.salinExif(asal.inputStream(), tujuan.path)
        } catch (e: Exception) {
            Log.i("Kempis", "Data foto tidak disalin: ${e.message}")
        }
        k.kemajuan(0.95f)
    }

    // ---- Gambar di dalam dokumen

    /** JPEG biasa dipakai apa adanya supaya mutunya tidak turun; selain itu disimpan ulang. */
    private class Siap(val data: File, val ext: String, val lebar: Int, val tinggi: Int, val putar: Int)

    private fun siap(k: Kerja, asal: File): Siap {
        if (k.berkas.ext in JPEG) {
            val d = asal.readBytes()
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(d, 0, d.size, o)
            if (o.outWidth > 0 && Gambar.komponenJpeg(d) in setOf(1, 3)) {
                val putar = try {
                    ExifInterface(asal.path).rotationDegrees
                } catch (_: IOException) {
                    0
                }
                val cermin = try {
                    ExifInterface(asal.path).isFlipped
                } catch (_: IOException) {
                    false
                }
                if (!cermin) return Siap(asal, "jpg", o.outWidth, o.outHeight, putar)
            }
        }
        val b = urai(k, asal)
        val foto = !b.hasAlpha() && b.width.toLong() * b.height > 1_000_000 && k.berkas.ext !in setOf("png", "bmp", "gif", "svg")
        val f = tulis(k, b, if (foto) "jpg" else "png", true)
        return Siap(f, if (foto) "jpg" else "png", b.width, b.height, 0)
    }

    private fun pdf(k: Kerja, asal: File): File {
        PDFBoxResourceLoader.init(k.ctx)
        val g = siap(k, asal)
        k.tahap(kata("Menyimpan PDF", "Saving PDF"), 0.6f)
        val o = k.sementara(".pdf")
        PDDocument().use { d ->
            val tegak = g.putar % 180 == 0
            val w = if (tegak) g.lebar else g.tinggi
            val h = if (tegak) g.tinggi else g.lebar
            // Halaman A4 searah gambarnya, dengan tepi 24 titik.
            val kertas = if (w > h) PDRectangle(PDRectangle.A4.height, PDRectangle.A4.width) else PDRectangle.A4
            val s = min(1.5f, min((kertas.width - 48) / w, (kertas.height - 48) / h))
            val hal = PDPage(kertas)
            d.addPage(hal)
            val x = if (g.ext == "jpg") g.data.inputStream().use { JPEGFactory.createFromStream(d, it) }
            else LosslessFactory.createFromImage(d, BitmapFactory.decodeFile(g.data.path) ?: throw IOException("Gambar kosong"))
            PDPageContentStream(d, hal).use { c ->
                val cx = kertas.width / 2
                val cy = kertas.height / 2
                c.transform(Matrix.getTranslateInstance(cx, cy))
                c.transform(Matrix.getRotateInstance(-Math.toRadians(g.putar.toDouble()), 0f, 0f))
                c.drawImage(x, -g.lebar * s / 2, -g.tinggi * s / 2, g.lebar * s, g.tinggi * s)
            }
            d.save(o)
        }
        return o
    }

    private fun docx(k: Kerja, asal: File): File {
        val g = siap(k, asal)
        k.tahap(kata("Menyimpan DOCX", "Saving DOCX"), 0.6f)
        val tegak = g.putar % 180 == 0
        val rebah = (if (tegak) g.lebar else g.tinggi) > (if (tegak) g.tinggi else g.lebar)
        val (pw, ph) = if (rebah) 16838 to 11906 else 11906 to 16838
        // Ukuran dalam EMU: 635 per twip, 9525 per piksel.
        val maksW = (pw - 1440L) * 635
        val maksH = (ph - 1600L) * 635
        val lw = if (tegak) g.lebar else g.tinggi
        val lh = if (tegak) g.tinggi else g.lebar
        val s = min(9525.0, min(maksW.toDouble() / lw, maksH.toDouble() / lh))
        val cx = (g.lebar * s).toLong()
        val cy = (g.tinggi * s).toLong()
        val o = k.sementara(".docx")
        val a = "http://schemas.openxmlformats.org"
        val x = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
        ZipOutputStream(o.outputStream().buffered(1 shl 16)).use { z ->
            fun tulis(n: String, t: String) {
                z.putNextEntry(ZipEntry(n))
                z.write((x + t).toByteArray())
                z.closeEntry()
            }
            tulis("[Content_Types].xml", "<Types xmlns=\"$a/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Default Extension=\"jpg\" ContentType=\"image/jpeg\"/><Default Extension=\"png\" ContentType=\"image/png\"/><Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>")
            tulis("_rels/.rels", "<Relationships xmlns=\"$a/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"$a/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>")
            tulis("word/_rels/document.xml.rels", "<Relationships xmlns=\"$a/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"$a/officeDocument/2006/relationships/image\" Target=\"media/gambar.${g.ext}\"/></Relationships>")
            tulis(
                "word/document.xml",
                "<w:document xmlns:w=\"$a/wordprocessingml/2006/main\" xmlns:r=\"$a/officeDocument/2006/relationships\" xmlns:wp=\"$a/drawingml/2006/wordprocessingDrawing\" xmlns:a=\"$a/drawingml/2006/main\" xmlns:pic=\"$a/drawingml/2006/picture\"><w:body>" +
                    "<w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"0\"/><w:jc w:val=\"center\"/></w:pPr><w:r><w:drawing><wp:inline distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\"><wp:extent cx=\"$cx\" cy=\"$cy\"/><wp:docPr id=\"1\" name=\"Gambar 1\"/>" +
                    "<a:graphic><a:graphicData uri=\"$a/drawingml/2006/picture\"><pic:pic><pic:nvPicPr><pic:cNvPr id=\"1\" name=\"Gambar 1\"/><pic:cNvPicPr/></pic:nvPicPr><pic:blipFill><a:blip r:embed=\"rId1\"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>" +
                    "<pic:spPr><a:xfrm rot=\"${g.putar * 60000}\"><a:off x=\"0\" y=\"0\"/><a:ext cx=\"$cx\" cy=\"$cy\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></pic:spPr></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>" +
                    "<w:sectPr><w:pgSz w:w=\"$pw\" w:h=\"$ph\"${if (rebah) " w:orient=\"landscape\"" else ""}/><w:pgMar w:top=\"720\" w:right=\"720\" w:bottom=\"720\" w:left=\"720\" w:header=\"0\" w:footer=\"0\" w:gutter=\"0\"/></w:sectPr></w:body></w:document>",
            )
            // Gambar sudah terkompres, jadi cukup disimpan.
            val crc = CRC32()
            g.data.inputStream().use { i -> val b = ByteArray(1 shl 16); while (true) { val n = i.read(b); if (n < 0) break; crc.update(b, 0, n) } }
            z.putNextEntry(ZipEntry("word/media/gambar.${g.ext}").apply { method = ZipEntry.STORED; size = g.data.length(); compressedSize = size; this.crc = crc.value })
            g.data.inputStream().use { it.copyTo(z, 1 shl 16) }
            z.closeEntry()
        }
        return o
    }
}
