package com.kempis.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.system.ErrnoException
import android.system.OsConstants
import android.webkit.MimeTypeMap
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

const val FOLDER = "Kempis"

/** Konteks satu pekerjaan: file sumber, setelan, kemajuan, dan pembatalan. */
class Kerja(
    val ctx: Context,
    val berkas: Berkas,
    val tingkat: Tingkat,
    private val lapor: (Float?, String?) -> Unit,
) {
    /** Tempat semua file sementara pekerjaan ini. Seluruhnya dihapus begitu pekerjaan berakhir. */
    val folder: File by lazy { File(folderSementara(ctx), "kerja${berkas.id}").apply { deleteRecursively(); mkdirs() } }
    private var urut = 0

    fun kemajuan(v: Float) = lapor(v.coerceIn(0f, 1f), null)

    fun tahap(teks: String, v: Float? = null) = lapor(v, teks)

    /** Nama dan jenis unduhan baru diketahui setelah tautannya dibuka. */
    fun kenali(nama: String, jenis: Jenis) {
        Daftar.utama.post {
            berkas.nama = nama
            berkas.jenis = jenis
            Daftar.kabari()
        }
    }

    fun cekBatal() {
        if (berkas.batal) throw Dibatalkan()
    }

    fun buka(): InputStream =
        ctx.contentResolver.openInputStream(berkas.uri) ?: throw IOException("File tidak bisa dibuka")

    /** Nama sementara hanya memakai huruf biasa supaya aman untuk semua mesin konversi. */
    fun sementara(ext: String): File = File(folder, "k${++urut}" + ext)

    val dasar get() = namaAman(berkas.nama.substringBeforeLast('.', berkas.nama))
    val ext get() = berkas.nama.substringAfterLast('.', "").lowercase()

    fun butuhRuang(bita: Long) {
        val sisa = StatFs(Environment.getExternalStorageDirectory().path).availableBytes
        if (bita + 100L * 1024 * 1024 > sisa) throw RuangKurang()
    }

    fun salin(dari: InputStream, ke: OutputStream, total: Long, awal: Float, akhir: Float) {
        val buf = ByteArray(1 shl 20)
        var n = 0L
        while (true) {
            cekBatal()
            val r = dari.read(buf)
            if (r < 0) break
            ke.write(buf, 0, r)
            n += r
            if (n > BATAS_UKURAN) throw Galat(kata("Ukurannya melebihi 5 GB.", "It is larger than 5 GB."))
            if (total > 0) kemajuan(awal + (akhir - awal) * (n.toFloat() / total))
        }
    }

    /** Salin file sumber ke penyimpanan sementara, untuk mesin yang hanya bisa membaca file biasa. */
    fun salinan(ext: String = berkas.ext, awal: Float = 0f, akhir: Float = 0.05f): File {
        if (berkas.ukuran > 0) butuhRuang(berkas.ukuran)
        val f = sementara(if (ext.isEmpty()) "" else ".$ext")
        buka().use { i -> f.outputStream().use { o -> salin(i, o, berkas.ukuran, awal, akhir) } }
        return f
    }

    /** Simpan hasil kompres ke Download/Kempis, hanya bila benar-benar lebih kecil. */
    fun terbitkan(f: File, nama: String, mime: String, catatan: String = ""): Hasil {
        val besar = f.length()
        if (besar <= 0L) throw IOException("Hasil kosong")
        if (besar > berkas.ukuran * 0.95) throw SudahOptimal(kata("File ini sudah kecil. File asli dibiarkan apa adanya.", "This file is already small. The original was left as it is."))
        butuhRuang(besar)
        return tulis(nama, mime, catatan, berkas.ukuran) { out -> f.inputStream().use { salin(it, out, besar, 0.97f, 1f) } }
    }

    /** Simpan hasil unduhan atau ubah format; ukurannya boleh berapa saja. */
    fun simpan(f: File, nama: String, catatan: String = "", folder: String = "", awal: Float = 0.97f, akhir: Float = 1f): Hasil {
        val besar = f.length()
        if (besar <= 0L) throw IOException("Hasil kosong")
        butuhRuang(besar)
        return tulis(nama, mimeDari(nama), catatan, Long.MAX_VALUE, folder) { out -> f.inputStream().use { salin(it, out, besar, awal, akhir) } }
    }

    private fun bernomor(nama: String, n: Int): String {
        if (n == 0) return nama
        val ekor = if (nama.endsWith(".tar.gz")) ".tar.gz" else nama.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        return nama.removeSuffix(ekor) + " ($n)" + ekor
    }

    /** null berarti Android menolak namanya. */
    private fun daftarkan(nama: String, mime: String, folder: String, tunda: Boolean): Uri? = try {
        ctx.contentResolver.insert(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, nama)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER + if (folder.isEmpty()) "" else "/$folder")
                put(MediaStore.MediaColumns.IS_PENDING, if (tunda) 1 else 0)
            },
        )
    } catch (_: SQLiteConstraintException) {
        null
    }

    /**
     * File yang sudah dihapus kadang masih tercatat di Android, dan namanya baru ditolak saat hasil diterbitkan,
     * setelah filenya terlanjur dipindahkan. Karena itu namanya dicoba dulu dengan catatan kosong yang langsung dihapus.
     */
    private fun terbitkan(uri: Uri, nama: String, mime: String, folder: String) {
        val r = ctx.contentResolver
        val nomor = Regex("\\(\\d+\\)")
        val n = (0..99).firstOrNull { n ->
            val minta = bernomor(nama, n)
            val coba = daftarkan(minta, mime, folder, false) ?: return@firstOrNull false
            // Nama yang sudah dipakai diberi nomor oleh Android, kadang setelah ekstensinya: "teks.ass (1)".
            val dapat = namaTercatat(coba) ?: minta
            r.delete(coba, null, null)
            nomor.findAll(dapat).count() <= nomor.findAll(minta).count()
        } ?: 0
        r.update(uri, ContentValues().apply {
            if (n > 0) put(MediaStore.MediaColumns.DISPLAY_NAME, bernomor(nama, n))
            put(MediaStore.MediaColumns.IS_PENDING, 0)
        }, null, null)
    }

    private fun namaTercatat(uri: Uri): String? =
        ctx.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }

    /** Tulis ke Download/Kempis. File baru terlihat oleh aplikasi lain setelah seluruh isinya selesai ditulis. */
    fun tulis(
        nama: String, mime: String, catatan: String, batas: Long = Long.MAX_VALUE, folder: String = "", isi: (OutputStream) -> Unit,
    ): Hasil {
        val r = ctx.contentResolver
        val uri = (0..99).firstNotNullOfOrNull { daftarkan(bernomor(nama, it), mime, folder, true) } ?: throw IOException("Tidak bisa menulis ke folder Download")
        try {
            (r.openOutputStream(uri, "w") ?: throw IOException("Tidak bisa menulis hasil")).use(isi)
            val besar = r.openFileDescriptor(uri, "r")!!.use { it.statSize }
            if (besar >= batas) throw SudahOptimal(kata("File ini sudah terkompres. File asli dibiarkan apa adanya.", "This file is already compressed. The original was left as it is."))
            terbitkan(uri, nama, mime, folder)
            return Hasil(uri, namaTercatat(uri) ?: nama, besar, mime, catatan, folder)
        } catch (e: Throwable) {
            r.delete(uri, null, null)
            throw e
        }
    }
}

fun folderSementara(ctx: Context) = File(ctx.externalCacheDir ?: ctx.cacheDir, "kerja")

private val MIME = mapOf(
    "md" to "text/markdown", "epub" to "application/epub+zip", "m4r" to "audio/mp4", "m4a" to "audio/mp4",
    "opus" to "audio/ogg", "json" to "application/json", "srt" to "application/x-subrip", "vtt" to "text/vtt",
    "avif" to "image/avif", "webp" to "image/webp", "7z" to "application/x-7z-compressed", "ass" to "text/x-ssa",
    "aiff" to "audio/x-aiff", "flac" to "audio/flac", "webm" to "video/webm", "mkv" to "video/x-matroska",
)

/**
 * MediaStore menambah ekstensi sendiri bila tipe dan namanya tidak cocok menurut Android,
 * jadi tipe bawaan Android didahulukan.
 */
fun mimeDari(nama: String): String {
    val e = nama.substringAfterLast('.', "").lowercase()
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(e) ?: MIME[e] ?: "application/octet-stream"
}

/** Buang tanda yang tidak boleh ada di nama file, dan batasi panjangnya. */
fun namaAman(s: String, maks: Int = 120): String {
    val b = StringBuilder()
    var bita = 0
    var i = 0
    while (i < s.length) {
        val c = s.codePointAt(i)
        i += Character.charCount(c)
        val jenis = Character.getType(c)
        val t = when {
            c in 0..31 || c == 127 || "\\/:*?\"<>|".indexOf(c.toChar()) >= 0 && c < 128 -> " "
            jenis == Character.SURROGATE.toInt() || jenis == Character.FORMAT.toInt() || jenis == Character.PRIVATE_USE.toInt() -> ""
            else -> String(Character.toChars(c))
        }
        bita += t.toByteArray().size
        if (bita > maks) break
        b.append(t)
    }
    return b.toString().replace(Regex("\\s+"), " ").trim(' ', '.').ifEmpty { "file" }
}

fun ruangHabis(e: Throwable?): Boolean {
    var x = e
    var n = 0
    while (x != null && n++ < 12) {
        if (x is RuangKurang) return true
        if (x is ErrnoException && x.errno == OsConstants.ENOSPC) return true
        if (x.message?.contains("ENOSPC") == true || x.message?.contains("No space left") == true) return true
        x = x.cause
    }
    return false
}
