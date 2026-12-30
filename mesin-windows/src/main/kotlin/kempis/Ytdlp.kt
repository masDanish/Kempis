package com.kempis.app

import android.content.Context
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/** Mengurus program yt-dlp: memakai versi bawaan atau versi lebih baru yang pernah diunduh. */
object Ytdlp {
    private const val RILIS = "https://github.com/yt-dlp/yt-dlp/releases/latest/download/"
    private val bawaan get() = File(Program.alat, "yt-dlp")
    private val baru get() = File(Program.data, "yt-dlp")

    /** Nama folder berisi tanggal versinya, jadi bisa dibandingkan sebagai teks. */
    private fun versi(d: File) = try { File(d, "versi.txt").readText().trim() } catch (_: IOException) { "" }

    private fun folder() = if (File(baru, "yt-dlp.exe").exists() && versi(baru) > versi(bawaan)) baru else bawaan

    fun siapkan(@Suppress("UNUSED_PARAMETER") ctx: Context) {
        if (!File(folder(), "yt-dlp.exe").exists()) throw Galat(kata("Pengunduhnya tidak ditemukan. Pasang ulang Kempis.", "The downloader is missing. Reinstall Kempis."))
    }

    fun mulai(arg: List<String>): Process {
        val b = ProcessBuilder(
            listOf(File(folder(), "yt-dlp.exe").path, "--encoding", "utf-8", "--ffmpeg-location", File(Program.alat, "ffmpeg").path, "--js-runtimes", "deno:" + File(Program.alat, "deno.exe").path) + arg,
        ).redirectErrorStream(true)
        b.environment().run {
            put("PYTHONIOENCODING", "utf-8")
            put("PYTHONUTF8", "1")
            put("TEMP", Program.sementara.path)
            put("TMP", Program.sementara.path)
        }
        return b.start()
    }

    private fun ambil(u: String): ByteArray {
        val c = URI(u).toURL().openConnection() as HttpURLConnection
        c.connectTimeout = 20_000
        c.readTimeout = 60_000
        if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
        return c.inputStream.use { it.readBytes() }
    }

    /** true bila ada versi baru yang terpasang, jadi unduhannya layak dicoba lagi. */
    @Synchronized
    fun perbarui(k: Kerja): Boolean {
        val tanda = File(Program.data, "yt-dlp-diperiksa")
        if (System.currentTimeMillis() - tanda.lastModified() < 6 * 3600_000L) return false
        k.tahap(kata("Memperbarui pengunduh", "Updating the downloader"), -1f)
        val dir = File(Program.data, "yt-dlp-baru")
        return try {
            tanda.writeText("")
            val rilis = JSONObject(String(ambil("https://api.github.com/repos/yt-dlp/yt-dlp/releases/latest"))).getString("tag_name")
            if (rilis <= versi(folder())) return false
            val d = ambil(RILIS + "yt-dlp_win.zip")
            val sidik = MessageDigest.getInstance("SHA-256").digest(d).joinToString("") { "%02x".format(it) }
            if (String(ambil(RILIS + "SHA2-256SUMS")).lines().none { it.startsWith(sidik) && it.endsWith("yt-dlp_win.zip") }) throw IOException("Sidik jarinya tidak cocok")
            k.cekBatal()
            dir.deleteRecursively()
            ZipInputStream(d.inputStream()).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    val f = File(dir, e.name).canonicalFile
                    if (!f.path.startsWith(dir.canonicalPath + File.separator)) throw IOException("Isi arsip mencurigakan")
                    if (e.isDirectory) f.mkdirs() else { f.parentFile.mkdirs(); f.outputStream().use { z.copyTo(it) } }
                }
            }
            File(dir, "versi.txt").writeText(rilis)
            baru.deleteRecursively()
            if (!dir.renameTo(baru)) throw IOException("yt-dlp lama masih dipakai")
            Log.i("Kempis", "yt-dlp diperbarui ke $rilis")
            true
        } catch (e: IOException) {
            Log.w("Kempis", "Pembaruan yt-dlp gagal", e)
            false
        } catch (e: org.json.JSONException) {
            false
        } finally {
            dir.deleteRecursively()
        }
    }
}
