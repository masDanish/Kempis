package com.kempis.app

import android.graphics.Bitmap
import androidx.exifinterface.media.ExifInterface
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.io.ByteArrayInputStream
import java.io.IOException
import java.util.Collections
import java.util.IdentityHashMap
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.max

/** PDF: hanya gambar di dalamnya yang dikompres. Teks dan garis tetap tajam. */
object Pdf {
    private const val GAMBAR_KECIL = 20_000L
    private const val PIKSEL_MAKS = 60_000_000L

    fun kompres(k: Kerja): Hasil {
        PDFBoxResourceLoader.init(k.ctx)
        k.butuhRuang(k.berkas.ukuran * 2)
        val asal = k.sementara(".pdf")
        val baru = k.sementara(".pdf")
        try {
            k.buka().use { i -> asal.outputStream().use { o -> k.salin(i, o, k.berkas.ukuran, 0f, 0.1f) } }
            val memori = MemoryUsageSetting.setupTempFileOnly().setTempDir(k.folder)
            val terkunci = kata("PDF ini terkunci, jadi tidak diubah.", "This PDF is locked, so it was not changed.")
            val terbuka = try {
                PDDocument.load(asal, memori)
            } catch (_: InvalidPasswordException) {
                throw SudahOptimal(terkunci)
            }
            terbuka.use { doc ->
                if (doc.isEncrypted) throw SudahOptimal(terkunci)
                if (doc.signatureDictionaries.isNotEmpty()) {
                    throw SudahOptimal(kata("PDF ini bertanda tangan digital. Mengubahnya akan membatalkan tanda tangan itu.", "This PDF is digitally signed. Changing it would invalidate the signature."))
                }
                val semua = doc.document.objects.mapNotNull { it.`object` as? COSStream }
                    .filter { it.getCOSName(COSName.SUBTYPE) == COSName.IMAGE }
                val topeng = Collections.newSetFromMap(IdentityHashMap<COSBase, Boolean>())
                for (s in semua) {
                    s.getDictionaryObject(COSName.SMASK)?.let(topeng::add)
                    s.getDictionaryObject(COSName.MASK)?.let(topeng::add)
                }
                semua.forEachIndexed { n, s ->
                    k.cekBatal()
                    k.kemajuan(0.1f + 0.75f * n / semua.size)
                    if (s !in topeng) {
                        try {
                            kecilkan(doc, s, k.tingkat)
                        } catch (_: IOException) {
                            // Gambar tidak dikenali: biarkan seperti aslinya.
                        } catch (_: RuntimeException) {
                        } catch (_: OutOfMemoryError) {
                        }
                    }
                }
                k.kemajuan(0.87f)
                doc.save(baru)
            }
            k.cekBatal()
            return k.terbitkan(baru, "${k.dasar}${kata("_kecil", "_small")}.pdf", "application/pdf", kata("Teks tetap tajam", "Text stays sharp"))
        } finally {
            asal.delete()
            baru.delete()
        }
    }

    private fun kecilkan(doc: PDDocument, s: COSStream, t: Tingkat) {
        val panjang = s.length
        if (panjang < GAMBAR_KECIL || panjang > 200_000_000L) return
        if (s.getBoolean(COSName.IMAGE_MASK, false) || s.getDictionaryObject(COSName.DECODE) != null) return
        if (s.getDictionaryObject(COSName.MASK) is COSArray) return
        if ((s.getDictionaryObject(COSName.SMASK) as? COSStream)?.containsKey(COSName.getPDFName("Matte")) == true) return
        if (s.getInt(COSName.BITS_PER_COMPONENT, 8) != 8) return
        if (s.getInt(COSName.WIDTH).toLong() * s.getInt(COSName.HEIGHT) > PIKSEL_MAKS) return
        val komponen = komponen(s.getDictionaryObject(COSName.COLORSPACE))
        if (komponen != 1 && komponen != 3) return
        val f = s.getDictionaryObject(COSName.FILTER)
        // Filter bisa berlapis, misalnya ASCII85 lalu Flate; yang terakhir menentukan format gambarnya.
        val filter = if (f is COSArray) f.getObject(f.size() - 1) else f

        val bmp: Bitmap = when (filter) {
            COSName.DCT_DECODE, COSName.DCT_DECODE_ABBREVIATION -> {
                val data = PDStream(s).createInputStream(listOf("DCTDecode", "DCT")).use { it.readBytes() }
                if (Gambar.komponenJpeg(data) != komponen) return
                Gambar.urai(data, t.sisiDokumen) ?: return
            }
            COSName.FLATE_DECODE, COSName.FLATE_DECODE_ABBREVIATION, COSName.LZW_DECODE, null ->
                Gambar.kecilkan(PDImageXObject(PDStream(s), null).opaqueImage ?: return, t.sisiDokumen)
            else -> return
        }
        val hasil = Gambar.keJpeg(bmp, t.jpegDokumen)
        val w = bmp.width
        val h = bmp.height
        bmp.recycle()
        if (hasil.size > panjang * 0.9) return
        s.createRawOutputStream().use { it.write(hasil) }
        s.setItem(COSName.FILTER, COSName.DCT_DECODE)
        s.removeItem(COSName.DECODE_PARMS)
        s.setInt(COSName.WIDTH, w)
        s.setInt(COSName.HEIGHT, h)
        s.setInt(COSName.BITS_PER_COMPONENT, 8)
        // JPEG hasil selalu RGB. Ruang warna RGB asli dipertahankan agar warnanya sama.
        if (komponen == 1) s.setItem(COSName.COLORSPACE, COSName.DEVICERGB)
    }

    /** 1 atau 3 untuk ruang warna yang aman diolah, selain itu 0. */
    private fun komponen(c: COSBase?): Int = when (c) {
        COSName.DEVICERGB -> 3
        COSName.DEVICEGRAY -> 1
        is COSArray -> when (c.getObject(0)) {
            COSName.CALRGB -> 3
            COSName.CALGRAY -> 1
            COSName.ICCBASED -> (c.getObject(1) as? COSStream)?.getInt(COSName.N) ?: 0
            else -> 0
        }
        else -> 0
    }
}

/** Word, Excel, PowerPoint, ODF, EPUB: paket ZIP. Foto di dalamnya dikompres, format file tetap sama. */
object Paket {
    fun kompres(k: Kerja): Hasil {
        k.butuhRuang(k.berkas.ukuran * 2)
        val f = k.sementara("." + k.ext)
        try {
            var isi = 0
            var terbaca = 0L
            val masuk = object : java.io.FilterInputStream(k.buka().buffered(1 shl 16)) {
                override fun read(b: ByteArray, off: Int, len: Int): Int =
                    super.read(b, off, len).also { if (it > 0) terbaca += it }
            }
            ZipInputStream(masuk).use { zi ->
                ZipOutputStream(f.outputStream().buffered(1 shl 16)).use { zo ->
                    zo.setLevel(Deflater.BEST_COMPRESSION)
                    while (true) {
                        k.cekBatal()
                        val e = zi.nextEntry ?: break
                        if (e.name.startsWith("_xmlsignatures/") || e.name == "META-INF/documentsignatures.xml") {
                            throw SudahOptimal(kata("Dokumen ini bertanda tangan digital, jadi tidak diubah.", "This document is digitally signed, so it was not changed."))
                        }
                        isi++
                        val ext = e.name.substringAfterLast('.', "").lowercase()
                        if (e.name == "mimetype") {
                            // ODF dan EPUB mewajibkan entri ini tersimpan apa adanya.
                            val d = zi.readBytes()
                            zo.putNextEntry(ZipEntry(e.name).apply {
                                method = ZipEntry.STORED
                                size = d.size.toLong()
                                compressedSize = size
                                crc = CRC32().apply { update(d) }.value
                            })
                            zo.write(d)
                        } else if (ext in setOf("jpg", "jpeg", "png") && e.size < 100_000_000L) {
                            val d = zi.readBytes()
                            zo.putNextEntry(ZipEntry(e.name))
                            zo.write(foto(d, ext == "png", k.tingkat))
                        } else {
                            zo.putNextEntry(ZipEntry(e.name))
                            val buf = ByteArray(1 shl 16)
                            while (true) {
                                k.cekBatal()
                                val r = zi.read(buf)
                                if (r < 0) break
                                zo.write(buf, 0, r)
                                k.kemajuan(0.95f * terbaca / k.berkas.ukuran)
                            }
                        }
                        zo.closeEntry()
                        k.kemajuan(0.95f * terbaca / k.berkas.ukuran)
                    }
                }
            }
            if (isi == 0) throw IOException("Bukan paket dokumen")
            val mime = k.berkas.mime.ifEmpty { "application/octet-stream" }
            return k.terbitkan(f, "${k.dasar}${kata("_kecil", "_small")}.${k.ext}", mime, kata("Tetap bisa diedit", "Still editable"))
        } finally {
            f.delete()
        }
    }

    private fun foto(d: ByteArray, png: Boolean, t: Tingkat): ByteArray {
        if (d.size < 20_000) return d
        try {
            val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeByteArray(d, 0, d.size, o)
            // PNG tidak kehilangan mutu, jadi hanya berguna bila dimensinya berlebihan.
            if (png && max(o.outWidth, o.outHeight) <= t.sisiDokumen) return d
            if (!png) {
                if (Gambar.komponenJpeg(d) == 4) return d
                val putar = ExifInterface(ByteArrayInputStream(d)).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0)
                if (putar > 1) return d
            }
            val b = Gambar.urai(d, t.sisiDokumen) ?: return d
            val hasil = if (png) {
                java.io.ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
            } else Gambar.keJpeg(b, t.jpegDokumen)
            b.recycle()
            return if (hasil.size < d.size * 0.9) hasil else d
        } catch (_: IOException) {
            return d
        } catch (_: OutOfMemoryError) {
            return d
        }
    }
}
