package com.kempis.app

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import android.graphics.BitmapFactory
import android.system.Os
import me.zhanghai.android.libarchive.Archive
import me.zhanghai.android.libarchive.ArchiveEntry
import me.zhanghai.android.libarchive.ArchiveException
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException

/** Ubah format arsip dengan libarchive, isinya dipindahkan satu per satu tanpa dibongkar ke penyimpanan. */
object UbahArsip {
    private val GAMBAR = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "avif", "heic")
    /** Tanpa ini nama isi yang memakai huruf selain Latin ditolak, karena libarchive mengira sistemnya hanya mengenal ASCII. */
    private val UTF8 = "UTF-8".toByteArray()

    fun jalankan(k: Kerja): List<Hasil> {
        k.tahap(kata("Membuka arsip", "Opening the archive"), 0f)
        val asal = k.salinan(akhir = 0.05f)
        val ke = k.berkas.ke
        try {
            if (ke == "pdf") return listOf(k.simpan(komik(k, asal), "${k.dasar}.pdf"))
            val o = k.sementara(".$ke")
            pindah(k, asal, o, ke)
            val nama = k.dasar.removeSuffix(".tar")
            return listOf(k.simpan(o, if (ke == "tgz") "$nama.tar.gz" else "$nama.$ke"))
        } catch (e: ArchiveException) {
            val pesan = e.message.orEmpty()
            if (pesan.contains("ncrypt") || pesan.contains("assphrase") || pesan.contains("assword")) throw Galat(kata("Arsip ini dikunci dengan sandi.", "This archive is password-protected."), e)
            if (pesan.contains("No space")) throw RuangKurang()
            throw Galat(kata("Arsip ini rusak atau formatnya tidak didukung.", "This archive is damaged or its format isn't supported."), e)
        }
    }

    private fun bacaArsip(f: File, isi: (Long) -> Unit) {
        val a = Archive.readNew()
        try {
            Archive.setCharset(a, UTF8)
            Archive.readSupportFilterAll(a)
            Archive.readSupportFormatAll(a)
            // Berkas .gz atau .xz tunggal tidak punya daftar isi, jadi dibaca sebagai satu file mentah.
            Archive.readSupportFormatRaw(a)
            Archive.readOpenFileName(a, f.path.toByteArray(), 1L shl 16)
            isi(a)
        } finally {
            Archive.readFree(a)
        }
    }

    /**
     * Di Android pustakanya tidak memberi nama Unicode, jadi bitanya ditafsirkan sendiri: sebagai UTF-8 bila susunannya
     * sah, selain itu sebagai huruf Windows dari arsip lama.
     */
    private fun nama(e: Long): String {
        val b = ArchiveEntry.pathname(e) ?: return kata("tanpa nama", "unnamed")
        return try {
            Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(b)).toString()
        } catch (_: CharacterCodingException) {
            b.toString(charset("windows-1252"))
        }
    }

    /** Buang "./", garis miring di depan, dan "..", yang ditolak atau disalahartikan sebagian pembuka arsip. */
    private fun rapi(n: String) = n.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." && it != ".." }.joinToString("/")

    private fun pindah(k: Kerja, asal: File, tujuan: File, ke: String) {
        k.tahap(kata("Memindahkan isi", "Moving the contents"), 0.05f)
        // Pembuat 7z menulis lewat file sementara. Android lama tidak memberi tahu foldernya, dan tebakannya terlarang bagi aplikasi.
        Os.setenv("TMPDIR", k.ctx.cacheDir.path, true)
        val w = Archive.writeNew()
        var jumlah = 0
        try {
            Archive.setCharset(w, UTF8)
            when (ke) {
                "zip" -> Archive.writeSetFormatZip(w)
                "7z" -> Archive.writeSetFormat7zip(w)
                else -> {
                    Archive.writeSetFormatPaxRestricted(w)
                    Archive.writeAddFilterGzip(w)
                }
            }
            Archive.writeOpenFileName(w, tujuan.path.toByteArray())
            val buf = ByteBuffer.allocateDirect(1 shl 18)
            val besar = asal.length().toFloat().coerceAtLeast(1f)
            var total = 0L
            bacaArsip(asal) { a ->
                while (true) {
                    k.cekBatal()
                    val e = Archive.readNextHeader(a)
                    if (e == 0L) break
                    val mentah = Archive.format(a) == Archive.FORMAT_RAW
                    val n = if (mentah) k.dasar else rapi(nama(e))
                    if (n.isEmpty()) continue
                    val folder = ArchiveEntry.filetype(e) == ArchiveEntry.AE_IFDIR
                    val b = ArchiveEntry.new2(w)
                    var isi: File? = null
                    try {
                        ArchiveEntry.setPathname(b, n.toByteArray())
                        ArchiveEntry.setFiletype(b, if (folder) ArchiveEntry.AE_IFDIR else ArchiveEntry.AE_IFREG)
                        ArchiveEntry.setPerm(b, if (folder) 493 else 420)
                        if (ArchiveEntry.mtimeIsSet(e)) ArchiveEntry.setMtime(b, ArchiveEntry.mtime(e), 0)
                        if (!folder) {
                            if (ArchiveEntry.sizeIsSet(e) && !mentah) ArchiveEntry.setSize(b, ArchiveEntry.size(e))
                            else {
                                // Ukurannya baru diketahui setelah dibaca habis.
                                isi = k.sementara(".isi")
                                isi.outputStream().channel.use { c -> while (true) { k.cekBatal(); buf.clear(); Archive.readData(a, buf); buf.flip(); if (!buf.hasRemaining()) break; while (buf.hasRemaining()) c.write(buf) } }
                                ArchiveEntry.setSize(b, isi.length())
                            }
                        }
                        Archive.writeHeader(w, b)
                        jumlah++
                        if (!folder) {
                            val c = isi?.inputStream()?.channel
                            while (true) {
                                k.cekBatal()
                                buf.clear()
                                if (c != null) c.read(buf) else Archive.readData(a, buf)
                                buf.flip()
                                if (!buf.hasRemaining()) break
                                total += buf.remaining()
                                if (total > 4 * BATAS_UKURAN) throw Galat(kata("Isi arsip ini terlalu besar.", "The contents of this archive are too large."))
                                while (buf.hasRemaining()) Archive.writeData(w, buf)
                                k.kemajuan(0.05f + 0.9f * (Archive.filterBytes(a, -1) / besar).coerceIn(0f, 1f))
                            }
                            c?.close()
                        }
                    } finally {
                        ArchiveEntry.free(b)
                        isi?.delete()
                    }
                }
            }
            if (jumlah == 0) throw Galat(kata("Arsip ini kosong.", "This archive is empty."))
            Archive.writeClose(w)
        } finally {
            Archive.writeFree(w)
        }
    }

    /** Buku komik: tiap gambar menjadi satu halaman, diurutkan menurut namanya. */
    private fun komik(k: Kerja, asal: File): File {
        val dir = File(k.folder, "komik").apply { mkdirs() }
        val halaman = ArrayList<Pair<String, File>>()
        val buf = ByteBuffer.allocateDirect(1 shl 18)
        bacaArsip(asal) { a ->
            while (true) {
                k.cekBatal()
                val e = Archive.readNextHeader(a)
                if (e == 0L) break
                val n = nama(e)
                val x = n.substringAfterLast('.', "").lowercase()
                if (x !in GAMBAR || n.contains("__MACOSX")) continue
                val f = File(dir, "${halaman.size}.$x")
                f.outputStream().channel.use { c -> while (true) { buf.clear(); Archive.readData(a, buf); buf.flip(); if (!buf.hasRemaining()) break; while (buf.hasRemaining()) c.write(buf) } }
                halaman += n to f
            }
        }
        if (halaman.isEmpty()) throw Galat(kata("Tidak ada gambar di dalam file ini.", "There are no images in this file."))
        halaman.sortWith(compareBy { alami(it.first) })
        PDFBoxResourceLoader.init(k.ctx)
        k.tahap(kata("Menyusun halaman", "Putting the pages together"), 0.2f)
        val o = k.sementara(".pdf")
        PDDocument(MemoryUsageSetting.setupTempFileOnly().setTempDir(k.folder)).use { d ->
            for ((i, h) in halaman.withIndex()) {
                k.cekBatal()
                val opsi = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(h.second.path, opsi)
                if (opsi.outWidth <= 0) continue
                val data = h.second.readBytes()
                val x = if (opsi.outMimeType == "image/jpeg" && Gambar.komponenJpeg(data) in setOf(1, 3)) JPEGFactory.createFromByteArray(d, data)
                else JPEGFactory.createFromByteArray(d, Gambar.keJpeg(BitmapFactory.decodeFile(h.second.path) ?: continue, 92))
                val s = 842f / maxOf(x.width, x.height)
                val hal = PDPage(PDRectangle(x.width * s, x.height * s))
                d.addPage(hal)
                PDPageContentStream(d, hal).use { it.drawImage(x, 0f, 0f, x.width * s, x.height * s) }
                k.kemajuan(0.2f + 0.7f * (i + 1) / halaman.size)
            }
            if (d.numberOfPages == 0) throw IOException("Tidak ada halaman")
            d.save(o)
        }
        return o
    }

    /** "2.jpg" harus muncul sebelum "10.jpg". */
    private fun alami(s: String) = s.lowercase().replace(Regex("\\d+")) { it.value.trimStart('0').padStart(12, '0') }
}
