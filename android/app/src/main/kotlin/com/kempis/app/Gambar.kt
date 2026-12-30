package com.kempis.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

object Gambar {
    private val TAG = listOf(
        ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_OFFSET_TIME, ExifInterface.TAG_OFFSET_TIME_ORIGINAL, ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
        ExifInterface.TAG_SUBSEC_TIME, ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
        ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_LENS_MODEL, ExifInterface.TAG_SOFTWARE,
        ExifInterface.TAG_F_NUMBER, ExifInterface.TAG_EXPOSURE_TIME, ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
        ExifInterface.TAG_FOCAL_LENGTH, ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, ExifInterface.TAG_FLASH,
        ExifInterface.TAG_WHITE_BALANCE, ExifInterface.TAG_EXPOSURE_BIAS_VALUE, ExifInterface.TAG_METERING_MODE,
        ExifInterface.TAG_ARTIST, ExifInterface.TAG_COPYRIGHT, ExifInterface.TAG_IMAGE_DESCRIPTION, ExifInterface.TAG_USER_COMMENT,
        ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF, ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF, ExifInterface.TAG_GPS_ALTITUDE, ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP, ExifInterface.TAG_GPS_DATESTAMP,
    )

    fun kompres(k: Kerja): Hasil {
        k.kemajuan(0.05f)
        val sumber = ImageDecoder.createSource(k.ctx.contentResolver, k.berkas.uri)
        var mime = ""
        val bmp = ImageDecoder.decodeBitmap(sumber) { d, info, _ ->
            // Gambar bergerak akan kehilangan animasinya, jadi ditangani sebagai file biasa.
            if (info.isAnimated) throw IOException("Gambar bergerak")
            mime = info.mimeType
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val sisi = max(info.size.width, info.size.height)
            if (sisi > k.tingkat.sisiGambar) {
                val s = k.tingkat.sisiGambar.toFloat() / sisi
                d.setTargetSize(max(1, (info.size.width * s).roundToInt()), max(1, (info.size.height * s).roundToInt()))
            }
        }
        k.cekBatal()
        k.kemajuan(0.5f)
        val jpeg = mime == "image/jpeg"
        if (!jpeg && max(bmp.width, bmp.height) > 16383) throw IOException("Terlalu besar untuk WebP")
        val f = k.sementara(if (jpeg) ".jpg" else ".webp")
        try {
            f.outputStream().buffered().use { out ->
                val ok = when {
                    jpeg -> bmp.compress(Bitmap.CompressFormat.JPEG, k.tingkat.jpeg, out)
                    Build.VERSION.SDK_INT >= 30 -> {
                        val rugi = k.tingkat.webp ?: if (mime == "image/png" || mime.contains("bmp")) null else 88
                        if (rugi == null) bmp.compress(Bitmap.CompressFormat.WEBP_LOSSLESS, 60, out)
                        else bmp.compress(Bitmap.CompressFormat.WEBP_LOSSY, rugi, out)
                    }
                    // Android 10: mutu 100 berarti tanpa kehilangan mutu.
                    else -> @Suppress("DEPRECATION")
                    bmp.compress(Bitmap.CompressFormat.WEBP, k.tingkat.webp ?: 100, out)
                }
                if (!ok) throw IOException("Gambar gagal disimpan")
            }
            bmp.recycle()
            k.cekBatal()
            k.kemajuan(0.9f)
            try {
                salinExif(k.buka(), f.path)
            } catch (_: IOException) {
                // Data foto tidak terbaca; gambarnya sendiri tetap utuh.
            }
            val ext = if (!jpeg) "webp" else if (k.ext in setOf("jpg", "jpeg")) k.ext else "jpg"
            return k.terbitkan(
                f, "${k.dasar}${kata("_kecil", "_small")}.$ext", if (jpeg) "image/jpeg" else "image/webp",
                if (jpeg || k.ext == "webp") "" else kata("Diubah ke format WebP", "Changed to WebP"),
            )
        } finally {
            f.delete()
        }
    }

    /** Pindahkan tanggal, lokasi, dan data kamera ke gambar hasil. */
    fun salinExif(dari: java.io.InputStream, tujuan: String) {
        val asal = dari.use { ExifInterface(it) }
        val baru = ExifInterface(tujuan)
        var ada = false
        for (t in TAG) asal.getAttribute(t)?.let { baru.setAttribute(t, it); ada = true }
        if (ada) {
            // Putaran sudah diterapkan ke piksel oleh ImageDecoder.
            baru.setAttribute(ExifInterface.TAG_ORIENTATION, "1")
            baru.saveAttributes()
        }
    }

    /** Urai gambar di dalam dokumen, diperkecil bila sisi panjangnya melebihi [sisiMaks]. */
    fun urai(data: ByteArray, sisiMaks: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, o)
        val sisi = max(o.outWidth, o.outHeight)
        if (sisi <= 0) return null
        var s = 1
        while (sisi / (s * 2) >= sisiMaks) s *= 2
        val b = BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply { inSampleSize = s })
            ?: return null
        return kecilkan(b, sisiMaks)
    }

    fun kecilkan(b: Bitmap, sisiMaks: Int): Bitmap {
        val sisi = max(b.width, b.height)
        if (sisi <= sisiMaks) return b
        val r = sisiMaks.toFloat() / sisi
        val kecil = Bitmap.createScaledBitmap(b, max(1, (b.width * r).roundToInt()), max(1, (b.height * r).roundToInt()), true)
        if (kecil !== b) b.recycle()
        return kecil
    }

    fun keJpeg(b: Bitmap, mutu: Int): ByteArray =
        ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, mutu, it) }.toByteArray()

    /** Jumlah komponen warna dari penanda SOF; 0 bila tidak terbaca. */
    fun komponenJpeg(d: ByteArray): Int {
        var i = 2
        while (i + 9 < d.size) {
            if (d[i].toInt() and 0xFF != 0xFF) return 0
            val m = d[i + 1].toInt() and 0xFF
            if (m == 0xFF) { i++; continue }
            if (m in 0xC0..0xCF && m != 0xC4 && m != 0xC8 && m != 0xCC) return d[i + 9].toInt() and 0xFF
            i += 2 + ((d[i + 2].toInt() and 0xFF) shl 8 or (d[i + 3].toInt() and 0xFF))
        }
        return 0
    }
}
