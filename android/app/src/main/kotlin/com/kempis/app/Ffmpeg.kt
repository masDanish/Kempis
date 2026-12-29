package com.kempis.app

import android.content.Context
import android.util.Log
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** FFmpeg dijalankan sebagai program terpisah, jadi bisa dihentikan kapan saja. */
object Ffmpeg {
    class Aliran(val jenis: String, val kodek: String, private val j: JSONObject) {
        val lebar get() = j.optInt("width")
        val tinggi get() = j.optInt("height")
        val piksel: String get() = j.optString("pix_fmt")
        val saluran get() = j.optInt("channels")
        val laju get() = j.optString("sample_rate").toIntOrNull() ?: 0
        val profil: String get() = j.optString("profile")
        val lengkungWarna: String get() = j.optString("color_transfer")
        val hdr get() = lengkungWarna in setOf("smpte2084", "arib-std-b67")
        /** Sampul album tersimpan sebagai aliran video berisi satu gambar. */
        val sampul get() = j.optJSONObject("disposition")?.optInt("attached_pic") == 1
        val fps: Double
            get() {
                val p = j.optString("avg_frame_rate").split('/')
                val a = p.getOrNull(0)?.toDoubleOrNull() ?: return 0.0
                val b = p.getOrNull(1)?.toDoubleOrNull() ?: 1.0
                return if (b > 0) a / b else 0.0
            }
        val putar: Int
            get() {
                val s = j.optJSONArray("side_data_list") ?: return 0
                return (0 until s.length()).firstNotNullOfOrNull { i -> s.optJSONObject(i)?.takeIf { it.has("rotation") }?.optInt("rotation") } ?: 0
            }
    }

    class Info(val durasi: Double, val format: String, val aliran: List<Aliran>) {
        val video get() = aliran.firstOrNull { it.jenis == "video" && !it.sampul }
        val audio get() = aliran.firstOrNull { it.jenis == "audio" }
        val sampul get() = aliran.firstOrNull { it.sampul }
    }

    private var siap = false

    @Synchronized
    fun siapkan(ctx: Context) {
        if (siap) return
        YoutubeDL.getInstance().init(ctx.applicationContext)
        FFmpeg.getInstance().init(ctx.applicationContext)
        siap = true
    }

    private fun proses(ctx: Context, program: String, arg: List<String>, gabung: Boolean): Process {
        siapkan(ctx)
        val paket = File(ctx.noBackupFilesDir, YoutubeDL.baseName + "/packages")
        val b = ProcessBuilder(listOf(ctx.applicationInfo.nativeLibraryDir + "/lib$program.so") + arg)
        b.environment()["LD_LIBRARY_PATH"] = listOf("ffmpeg", "python").joinToString(":") { File(paket, "$it/usr/lib").path }
        b.environment()["TMPDIR"] = ctx.cacheDir.path
        if (gabung) b.redirectErrorStream(true) else b.redirectError(File("/dev/null"))
        return b.start()
    }

    fun periksa(ctx: Context, f: File): Info {
        val p = proses(ctx, "ffprobe", listOf("-v", "error", "-print_format", "json", "-show_format", "-show_streams", f.path), false)
        try {
            p.outputStream.close()
            val j = JSONObject(p.inputStream.bufferedReader().readText().ifBlank { "{}" })
            val s = j.optJSONArray("streams") ?: JSONArray()
            val fmt = j.optJSONObject("format") ?: throw IOException("Isi file tidak dikenali")
            return Info(
                fmt.optString("duration").toDoubleOrNull() ?: 0.0, fmt.optString("format_name"),
                (0 until s.length()).map { i -> s.getJSONObject(i).let { Aliran(it.optString("codec_type"), it.optString("codec_name"), it) } },
            )
        } finally {
            p.destroy()
        }
    }

    /** Jalankan ffmpeg. [durasi] dalam detik dipakai menghitung kemajuan antara [awal] dan [akhir]. */
    fun jalankan(k: Kerja, arg: List<String>, durasi: Double, awal: Float = 0.05f, akhir: Float = 0.97f) {
        k.cekBatal()
        val p = proses(k.ctx, "ffmpeg", listOf("-hide_banner", "-nostdin", "-y", "-loglevel", "warning", "-nostats", "-progress", "pipe:1") + arg, true)
        k.berkas.hentikan = { p.destroyForcibly() }
        val catatan = ArrayDeque<String>()
        try {
            p.outputStream.close()
            p.inputStream.bufferedReader().forEachLine { b ->
                if (b.startsWith("out_time_us=")) {
                    val t = b.substringAfter('=').toLongOrNull()
                    if (t != null && durasi > 0) k.kemajuan(awal + (akhir - awal) * (t / 1e6 / durasi).toFloat().coerceIn(0f, 1f))
                } else if (!KUNCI.matches(b)) {
                    catatan += b
                    if (catatan.size > 25) catatan.removeFirst()
                }
            }
            val kode = p.waitFor()
            k.cekBatal()
            if (kode != 0) {
                val pesan = catatan.joinToString("\n")
                Log.w("Kempis", "ffmpeg $kode: ${arg.joinToString(" ")}\n$pesan")
                if (pesan.contains("No space left on device")) throw RuangKurang()
                throw IOException("ffmpeg berhenti dengan kode $kode")
            }
        } catch (e: IOException) {
            k.cekBatal()
            throw e
        } finally {
            k.berkas.hentikan = null
            p.destroy()
            p.waitFor(2, TimeUnit.SECONDS)
        }
    }

    private val KUNCI = Regex("(frame|fps|stream_\\d+_\\d+_q|bitrate|total_size|out_time|out_time_ms|dup_frames|drop_frames|speed|progress)=.*")
}
