package com.kempis.app

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import com.sun.jna.Native
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.PrintStream
import java.util.concurrent.Executors

/**
 * Mesin Kempis untuk desktop. Tampilannya mengirim perintah lewat stdin dan menerima jawaban lewat stdout,
 * satu baris JSON setiap kalinya. Begitu tampilannya ditutup, mesin ini ikut berhenti.
 */
private val keluar = PrintStream(java.io.FileOutputStream(java.io.FileDescriptor.out).buffered(1 shl 16), false, "UTF-8")
private val ctx = Context()
private val pekerja = Executors.newFixedThreadPool(3) { r -> Thread(r, "bantu").apply { isDaemon = true } }

private fun kirim(j: JSONObject) = synchronized(keluar) {
    keluar.print(j.toString() + "\n")
    keluar.flush()
}

fun main() {
    Bahasa.inggris = System.getProperty("kempis.bahasa") == "en"
    System.setOut(System.err)
    System.setProperty("java.awt.headless", "true")
    System.setProperty("org.apache.commons.logging.Log", "org.apache.commons.logging.impl.NoOpLog")
    System.setProperty("java.io.tmpdir", Program.sementara.path)
    Program.sementara.deleteRecursively()
    Program.sementara.mkdirs()
    Program.cepat()
    javax.imageio.ImageIO.setUseCache(false)
    Daftar.pendengar = { p -> kirim(JSONObject().put("daftar", JSONObject().put("isi", JSONArray((p["isi"] as List<*>).map { JSONObject(lengkap(it as Map<*, *>)) })))) }
    kirim(JSONObject().put("siap", true))
    System.`in`.bufferedReader().forEachLine { b ->
        if (b.isBlank()) return@forEachLine
        val j = JSONObject(b)
        val n = j.getInt("n")
        val isi = j.optJSONObject("isi") ?: JSONObject()
        val balas = { h: Any? -> kirim(JSONObject().put("n", n).put("hasil", JSONObject.wrap(h) ?: JSONObject.NULL)) }
        Daftar.utama.post {
            try {
                perintah(j.getString("perintah"), isi, balas)
            } catch (e: Throwable) {
                Log.w("Kempis", "Perintah ${j.optString("perintah")}", e)
                balas(null)
            }
        }
    }
    // Program luar yang masih bekerja ikut dihentikan, dan sisa filenya dihapus.
    for (b in Daftar.isi.values.toList()) { b.batal = true; try { b.hentikan?.invoke() } catch (_: Exception) {} }
    ProcessHandle.current().descendants().forEach { it.destroyForcibly() }
    Thread.sleep(200)
    Program.sementara.deleteRecursively()
    Runtime.getRuntime().halt(0)
}

private fun lengkap(p: Map<*, *>): Map<*, *> {
    val b = Daftar.isi[p["id"]] ?: return p
    return p + mapOf("asal" to if (b.tugas == Tugas.UNDUH) null else b.uri.path, "hasilJalur" to b.hasil.firstOrNull()?.uri?.path)
}

private fun tugas(s: String?) = Tugas.entries.firstOrNull { it.name.equals(s, true) } ?: Tugas.KOMPRES
private fun ids(j: JSONObject, k: String = "ids") = j.optJSONArray(k)?.map { (it as Number).toInt() }.orEmpty()

private fun perintah(p: String, isi: JSONObject, balas: (Any?) -> Unit) {
    val pilih = if (isi.has("ids")) ids(isi).toSet() else if (isi.has("id")) setOf(isi.getInt("id")) else null
    val t = isi.optString("tugas").takeIf { it.isNotEmpty() }?.let(::tugas)
    fun kena(b: Berkas) = (pilih == null || b.id in pilih) && (t == null || b.tugas == t)
    when (p) {
        "format" -> balas(Format.semua())
        "bahasa" -> { Bahasa.inggris = isi.optString("bahasa") == "en"; balas(null) }
        "setelan" -> balas(mapOf("folder" to Setelan.hasil().path, "bawaan" to Setelan.bawaan.path))
        "folder" -> { Setelan.ubahFolder(isi.optString("jalur").ifEmpty { null }); balas(mapOf("folder" to Setelan.hasil().path, "bawaan" to Setelan.bawaan.path)) }
        "tautan" -> balas(Unduh.tautan(isi.optString("teks")))
        "tambah" -> tambah(isi.getJSONArray("jalur").map { it.toString() }, t ?: Tugas.KOMPRES, balas)
        "unduh" -> balas(unduh(isi.optString("tautan"), isi.optString("ke")))
        "ke" -> {
            val ke = isi.optString("ke")
            for (b in Daftar.isi.values) if (kena(b) && b.status == Status.MENUNGGU && ke in Format.tujuan(b.ext)) b.ke = ke
            Daftar.kabari()
            balas(null)
        }
        "mulai" -> {
            isi.optString("tingkat").takeIf { it.isNotEmpty() }?.let { Daftar.tingkat = Tingkat.dari(it) }
            for (b in Daftar.isi.values) if (kena(b) && b.status == Status.MENUNGGU && (b.tugas != Tugas.UBAH || b.ke.isNotEmpty())) b.status = Status.ANTRE
            Antrean.lanjut()
            balas(null)
        }
        "batal" -> { for (b in Daftar.isi.values.toList()) if (kena(b)) Daftar.batalkan(b); Daftar.kabari(); balas(null) }
        "ulang" -> {
            for (b in Daftar.isi.values) if (kena(b) && !b.aktif) {
                b.catatan = ""
                b.hasil = emptyList()
                b.status = if (b.tugas == Tugas.UNDUH) Status.ANTRE else Status.MENUNGGU
            }
            Antrean.lanjut()
            balas(null)
        }
        // Hanya mengeluarkan dari daftar; tidak ada file yang dihapus.
        "hapus" -> { Daftar.isi.values.removeIf { kena(it) && !it.aktif }; Daftar.kabari(); balas(null) }
        "gambar" -> Daftar.isi[isi.getInt("id")]?.hasil?.firstOrNull().let { h -> pekerja.execute { balas(h?.let(::gambarMini)) } }
        else -> balas(null)
    }
}

/** Gambar mini hasil, sebagai JPEG dalam base64. */
private fun gambarMini(h: Hasil): String? {
    val e = h.nama.substringAfterLast('.').lowercase()
    val video = e in Format.VIDEO
    if (!video && (e !in Format.GAMBAR || e == "svg")) return null
    val o = File.createTempFile("mini", ".jpg")
    return try {
        Program.ffmpeg((if (video) listOf("-ss", "0.5") else emptyList()) + listOf("-i", h.uri.path, "-frames:v", "1", "-vf", "scale=144:144:force_original_aspect_ratio=increase:flags=area,crop=144:144", "-update", "1", "-q:v", "4", o.path))
        if (o.length() == 0L) null else java.util.Base64.getEncoder().encodeToString(o.readBytes())
    } catch (_: Exception) {
        null
    } finally {
        o.delete()
    }
}

private fun unduh(teks: String, ke: String): String? {
    val t = Unduh.tautan(teks) ?: return kata("Tautan ini tidak lengkap. Salin lagi dari peramban atau aplikasinya.", "This link is incomplete. Copy it again from the browser or app.")
    if (Daftar.isi.values.any { it.tugas == Tugas.UNDUH && it.aktif && it.uri.toString() == t && it.ke == ke }) return kata("Tautan ini sedang diunduh.", "This link is already being downloaded.")
    val id = Daftar.idBaru()
    Daftar.isi[id] = Berkas(id, Tugas.UNDUH, Uri.parse(t), Unduh.situs(t).ifEmpty { t }, 0, "", Jenis.TAUTAN, "").apply { this.ke = ke; status = Status.ANTRE }
    Antrean.lanjut()
    return null
}

private const val MAKS_SEKALIGUS = 2000

private fun tambah(jalur: List<String>, t: Tugas, balas: (Any?) -> Unit) = pekerja.execute {
    val besar = ArrayList<String>()
    val rusak = ArrayList<String>()
    val asing = ArrayList<String>()
    // Folder yang dijatuhkan dibuka isinya. File tersembunyi dan file sistem dilewati.
    val semua = jalur.asSequence().map(::File).flatMap { f -> if (f.isDirectory) f.walk().onEnter { !it.isHidden || it == f }.filter { it.isFile && !it.isHidden && it.name != "desktop.ini" }.take(MAKS_SEKALIGUS + 1) else sequenceOf(f) }.take(MAKS_SEKALIGUS + 1).toList()
    val baru = semua.take(MAKS_SEKALIGUS).mapNotNull { f -> try { periksa(f, t, besar, rusak, asing) } catch (e: Exception) { rusak += f.name; null } }
    Daftar.utama.post {
        for (b in baru) if (Daftar.isi.values.none { it.uri == b.uri && it.tugas == t && it.status == Status.MENUNGGU }) Daftar.isi[b.id] = b
        Daftar.kabari()
        balas(mapOf("terlaluBesar" to besar, "tidakTerbaca" to rusak, "belumDidukung" to asing, "dipotong" to (semua.size > MAKS_SEKALIGUS), "masuk" to baru.size))
    }
}

private fun periksa(f: File, t: Tugas, besar: MutableList<String>, rusak: MutableList<String>, asing: MutableList<String>): Berkas? {
    if (!f.isFile || !f.canRead()) { rusak += f.name; return null }
    val ukuran = f.length()
    if (ukuran > BATAS_UKURAN) { besar += f.name; return null }
    val ext = java.io.RandomAccessFile(f, "r").use { r -> Kenali.format(f.name, "", r.channel) { f.inputStream() } }
    val terkunci = ext == Kenali.TERKUNCI
    if (t == Tugas.UBAH && !terkunci && Format.tujuan(ext).isEmpty()) { asing += f.name; return null }
    val jenis = Format.jenis(if (terkunci) f.extension.lowercase() else ext)
    return Berkas(Daftar.idBaru(), t, Uri.fromFile(f.absoluteFile), f.name, ukuran, mimeDari(f.name), jenis, ext).apply {
        if (t == Tugas.UBAH) {
            ke = Format.bawaan(ext)
            if (terkunci) { status = Status.GAGAL; catatan = kata("Dikunci dengan sandi. Buka kuncinya dulu di aplikasi asalnya.", "Password-protected. Unlock it first in the app it came from.") }
        }
    }
}

/** Unduhan dan pengolahan file punya jalur sendiri, jadi video yang lama diunduh tidak menahan file lain. */
object Antrean {
    private enum class Jalur(val muat: Int) { UNDUH(3), OLAH(2) }

    private interface Kernel : com.sun.jna.Library { fun SetThreadExecutionState(t: Int): Int }
    private val kernel by lazy { try { Native.load("kernel32", Kernel::class.java) } catch (_: Throwable) { null } }

    private fun aktif() = Daftar.isi.values.filter { it.status == Status.PROSES }
    private fun jalur(b: Berkas) = if (b.tugas == Tugas.UNDUH) Jalur.UNDUH else Jalur.OLAH

    fun lanjut() {
        for (j in Jalur.entries) {
            while (aktif().count { jalur(it) == j } < j.muat) mulai(Daftar.isi.values.firstOrNull { it.status == Status.ANTRE && jalur(it) == j } ?: break)
        }
        Daftar.kabari()
        // Komputer tidak tidur selama masih ada pekerjaan; layarnya tetap boleh mati.
        kernel?.SetThreadExecutionState(if (aktif().isEmpty()) 0x80000000.toInt() else 0x80000001.toInt())
    }

    private fun mulai(b: Berkas) {
        b.status = Status.PROSES
        b.kemajuan = 0f
        b.tahap = ""
        b.catatan = ""
        b.batal = false
        b.terunduh = 0
        val tingkat = Daftar.tingkat
        Thread(null, { kerjakan(b, tingkat) }, "kerja${b.id}", 16L shl 20).apply { isDaemon = true }.start()
    }

    private fun kerjakan(b: Berkas, tingkat: Tingkat) {
        var terakhir = 0L
        var tahap = ""
        val k = Kerja(ctx, b, tingkat) { v, t ->
            val kini = SystemClock.elapsedRealtime()
            if (t != null && t != tahap || kini - terakhir > 200) {
                terakhir = kini
                if (t != null) tahap = t
                Daftar.utama.post {
                    if (b.status == Status.PROSES && !b.batal) {
                        if (v != null) b.kemajuan = v
                        if (t != null) b.tahap = t
                        Daftar.kabari()
                    }
                }
            }
        }
        var status = Status.SELESAI
        var hasil = emptyList<Hasil>()
        var catatan = ""
        try {
            hasil = when (b.tugas) {
                Tugas.KOMPRES -> listOf(Kompres.jalankan(k))
                Tugas.UNDUH -> Unduh.jalankan(k)
                Tugas.UBAH -> Ubah.jalankan(k)
            }
            catatan = hasil.first().catatan
        } catch (e: Throwable) {
            when {
                b.batal || e is Dibatalkan -> status = if (b.tugas == Tugas.UNDUH) Status.BATAL else Status.MENUNGGU
                e is SudahOptimal -> { status = Status.OPTIMAL; catatan = e.message!! }
                else -> {
                    Log.w("Kempis", "Gagal: ${b.tugas} ${b.ext} ke ${b.ke}", e)
                    status = Status.GAGAL
                    catatan = pesan(b, e)
                }
            }
        }
        k.folder.deleteRecursively()
        Daftar.utama.post {
            b.status = status
            b.hasil = hasil
            b.catatan = catatan
            b.kemajuan = 0f
            b.tahap = ""
            b.batal = false
            lanjut()
        }
    }

    private fun pesan(b: Berkas, e: Throwable): String = when {
        ruangHabis(e) -> kata("Ruang di drive ini tidak cukup. Kosongkan dulu, lalu coba lagi.", "There isn't enough space on this drive. Free some up, then try again.")
        e is Galat -> e.message!!
        e is OutOfMemoryError -> kata("File ini terlalu besar untuk memori komputer.", "This file is too large for this computer's memory.")
        e is java.io.FileNotFoundException || !File(b.uri.path).exists() && b.tugas != Tugas.UNDUH -> kata("File tidak bisa dibuka lagi. Mungkin sudah dipindahkan atau dihapus.", "The file can't be opened anymore. It may have been moved or deleted.")
        b.tugas == Tugas.UNDUH -> kata("Unduhannya gagal disimpan. Coba lagi.", "The download couldn't be saved. Try again.")
        else -> kata("File ini tidak bisa diproses. Mungkin rusak. File asli tidak berubah.", "This file can't be processed. It may be damaged. The original was not changed.")
    }
}
