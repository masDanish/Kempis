package com.kempis.app

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Konteks satu pekerjaan: file sumber, setelan, kemajuan, dan pembatalan. */
class Kerja(val ctx: Context, val berkas: Berkas, val tingkat: Tingkat, private val lapor: (Float?, String?) -> Unit) {
    /** Tempat semua file sementara pekerjaan ini. Seluruhnya dihapus begitu pekerjaan berakhir. */
    val folder: File by lazy { File(Program.sementara, "kerja${berkas.id}").apply { deleteRecursively(); mkdirs() } }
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

    fun buka(): InputStream = File(berkas.uri.path).inputStream()

    /** Nama sementara hanya memakai huruf biasa supaya aman untuk semua mesin konversi. */
    fun sementara(ext: String): File = File(folder, "k${++urut}" + ext)

    val dasar get() = namaAman(berkas.nama.substringBeforeLast('.', berkas.nama))
    val ext get() = berkas.nama.substringAfterLast('.', "").lowercase()

    fun butuhRuang(bita: Long) {
        for (d in listOf(folder, Setelan.hasil())) if (bita + 100L * 1024 * 1024 > d.usableSpace) throw RuangKurang()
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

    /** File sumber dengan nama yang aman. Yang besar cukup ditautkan, jadi tidak perlu disalin berkali-kali. */
    fun salinan(ext: String = berkas.ext, awal: Float = 0f, akhir: Float = 0.05f): File {
        val f = sementara(if (ext.isEmpty()) "" else ".$ext")
        if (berkas.ukuran > 32L shl 20) try {
            Files.createLink(f.toPath(), File(berkas.uri.path).toPath())
            return f
        } catch (_: IOException) {
            // Drive lain atau file awan: disalin seperti biasa.
        } catch (_: UnsupportedOperationException) {
        }
        if (berkas.ukuran > 0) butuhRuang(berkas.ukuran)
        buka().use { i -> f.outputStream().use { o -> salin(i, o, berkas.ukuran, awal, akhir) } }
        return f
    }

    /** Simpan hasil kompres, hanya bila benar-benar lebih kecil. */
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

    /** Ditulis dengan nama sementara dulu, jadi file yang setengah jadi tidak pernah terlihat sebagai hasil. */
    fun tulis(nama: String, mime: String, catatan: String, batas: Long = Long.MAX_VALUE, folder: String = "", isi: (OutputStream) -> Unit): Hasil {
        val dir = Setelan.hasil().let { if (folder.isEmpty()) it else File(it, folder) }
        if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) throw Galat(kata("Folder hasil tidak bisa dibuat. Pilih folder lain.", "The output folder can't be created. Choose another folder."))
        val sementara = try {
            File.createTempFile(".kempis", ".tmp", dir)
        } catch (e: IOException) {
            throw Galat(kata("Tidak bisa menulis ke folder hasil. Pilih folder lain.", "Can't write to the output folder. Choose another folder."), e)
        }
        try {
            sementara.outputStream().use(isi)
            val besar = sementara.length()
            if (besar >= batas) throw SudahOptimal(kata("File ini sudah terkompres. File asli dibiarkan apa adanya.", "This file is already compressed. The original was left as it is."))
            val f = synchronized(Setelan) {
                (0..9999).firstNotNullOf { n -> File(dir, bernomor(nama, n)).takeIf { !it.exists() } }.also { Files.move(sementara.toPath(), it.toPath(), StandardCopyOption.ATOMIC_MOVE) }
            }
            return Hasil(Uri.fromFile(f), f.name, besar, mime, catatan, folder)
        } finally {
            sementara.delete()
        }
    }
}

/** Setelan pengguna yang bertahan setelah aplikasi ditutup. */
object Setelan {
    private val berkas get() = File(Program.data, "setelan.json")
    private val isi = try { org.json.JSONObject(berkas.readText()) } catch (_: Exception) { org.json.JSONObject() }

    val bawaan get() = File(unduhan(), "Kempis")

    @Synchronized
    fun hasil(): File = isi.optString("folder").takeIf { it.isNotEmpty() }?.let(::File) ?: bawaan.apply { mkdirs() }

    /** null berarti kembali ke folder bawaan. */
    @Synchronized
    fun ubahFolder(f: String?) {
        if (f == null) isi.remove("folder") else isi.put("folder", f)
        berkas.writeText(isi.toString())
    }

    /** Folder Unduhan bisa dipindahkan pengguna, jadi letaknya ditanyakan ke Windows. */
    private fun unduhan(): File = System.getProperty("kempis.unduhan")?.let(::File) ?: try {
        com.sun.jna.platform.win32.Shell32Util.getKnownFolderPath(com.sun.jna.platform.win32.KnownFolders.FOLDERID_Downloads).let(::File)
    } catch (_: Throwable) {
        File(System.getProperty("user.home"), "Downloads")
    }
}

private val MIME = mapOf("md" to "text/markdown", "srt" to "application/x-subrip", "ass" to "text/x-ssa")

fun mimeDari(nama: String): String {
    val e = nama.substringAfterLast('.', "").lowercase()
    return android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(e) ?: MIME[e] ?: "application/octet-stream"
}

private val DIPAKAI_WINDOWS = Regex("(con|prn|aux|nul|com\\d|lpt\\d)(\\..*)?", RegexOption.IGNORE_CASE)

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
            c in 0..31 || c == 127 || c < 128 && "\\/:*?\"<>|".indexOf(c.toChar()) >= 0 -> " "
            jenis == Character.SURROGATE.toInt() || jenis == Character.FORMAT.toInt() || jenis == Character.PRIVATE_USE.toInt() -> ""
            else -> String(Character.toChars(c))
        }
        bita += t.toByteArray().size
        if (bita > maks) break
        b.append(t)
    }
    val h = b.toString().replace(Regex("\\s+"), " ").trim(' ', '.').ifEmpty { "file" }
    return if (DIPAKAI_WINDOWS.matches(h)) "_$h" else h
}

fun ruangHabis(e: Throwable?): Boolean {
    var x = e
    var n = 0
    while (x != null && n++ < 12) {
        if (x is RuangKurang) return true
        val p = x.message.orEmpty()
        if ("No space left" in p || "not enough space" in p || "There is not enough space" in p) return true
        x = x.cause
    }
    return false
}
