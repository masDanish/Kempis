package com.kempis.app

import java.io.File
import java.io.IOException
import kotlin.math.min
import kotlin.math.roundToInt

/** Ubah format video, audio, dan subtitel dengan FFmpeg. Bila kodeknya cocok, isinya dipindahkan tanpa dikompres ulang. */
object UbahMedia {
    private val AUDIO = setOf("mp3", "m4a", "wav", "flac", "ogg", "opus", "aac", "wma", "aiff", "amr", "m4r")

    fun jalankan(k: Kerja): List<Hasil> {
        val ke = k.berkas.ke
        if (k.berkas.ext in Format.SUBTITEL) return listOf(subtitel(k, ke))
        k.tahap(kata("Menyiapkan file", "Preparing the file"), 0f)
        val asal = k.salinan(akhir = 0.05f)
        val i = try {
            Ffmpeg.periksa(k.ctx, asal)
        } catch (e: IOException) {
            throw Galat(kata("File ini rusak atau tidak berisi audio dan video yang dikenali.", "This file is damaged or has no audio or video that Kempis recognizes."), e)
        }
        k.cekBatal()
        return listOf(if (ke in AUDIO) audio(k, asal, i, ke) else if (ke == "gif") gif(k, asal, i) else video(k, asal, i, ke))
    }

    private fun simpan(k: Kerja, f: File, ke: String, catatan: String = ""): Hasil {
        if (f.length() < 100) throw IOException("Hasil kosong")
        return k.simpan(f, "${k.dasar}.$ke", catatan)
    }

    // ---- Audio

    private fun audio(k: Kerja, asal: File, i: Ffmpeg.Info, ke: String): Hasil {
        val a = i.audio ?: throw Galat(kata("Video ini tidak punya suara.", "This video has no sound."))
        k.tahap(kata("Mengubah ke ${ke.uppercase()}", "Converting to ${ke.uppercase()}"))
        val f = k.sementara(".$ke")
        val sampul = i.sampul != null && ke in setOf("mp3", "m4a", "flac")
        val salin = when (ke) {
            "mp3" -> a.kodek == "mp3"
            "m4a", "aac" -> a.kodek == "aac" && a.profil == "LC"
            "flac" -> a.kodek == "flac"
            "opus" -> a.kodek == "opus"
            "ogg" -> a.kodek == "vorbis"
            "wma" -> a.kodek == "wmav2"
            else -> false
        }
        val kodek = if (salin) listOf("-c:a", "copy") else when (ke) {
            "mp3" -> listOf("-c:a", "libmp3lame", "-q:a", "0") + maksLaju(a, 48000)
            "m4a", "aac" -> listOf("-c:a", "aac", "-b:a", "256k") + maksLaju(a, 48000)
            "m4r" -> listOf("-t", "40", "-c:a", "aac", "-b:a", "256k") + maksLaju(a, 48000)
            "wav" -> listOf("-c:a", if (a.kodek.startsWith("pcm_s24") || a.kodek == "flac" && a.profil.isEmpty() && a.laju > 48000) "pcm_s24le" else "pcm_s16le")
            "aiff" -> listOf("-c:a", "pcm_s16be")
            "flac" -> listOf("-c:a", "flac", "-compression_level", "8")
            "ogg" -> listOf("-c:a", "libvorbis", "-q:a", "7") + saluran(a, 2)
            "opus" -> listOf("-c:a", "libopus", "-b:a", "160k") + saluran(a, 2)
            "wma" -> listOf("-c:a", "wmav2", "-b:a", "192k") + saluran(a, 2) + maksLaju(a, 48000)
            "amr" -> listOf("-c:a", "libopencore_amrnb", "-ar", "8000", "-ac", "1", "-b:a", "12.2k")
            else -> throw Galat(kata("Format ${ke.uppercase()} belum didukung.", "${ke.uppercase()} isn't supported yet."))
        }
        val gambar = if (sampul) listOf("-map", "0:v:0", "-c:v", "copy", "-disposition:v:0", "attached_pic") else listOf("-vn")
        val wadah = when (ke) {
            "m4a", "m4r" -> listOf("-movflags", "+faststart", "-f", "ipod")
            "aac" -> listOf("-f", "adts")
            "mp3" -> listOf("-id3v2_version", "3")
            else -> emptyList()
        }
        val dasar = listOf("-i", asal.path, "-map", "0:a:0")
        try {
            Ffmpeg.jalankan(k, dasar + gambar + kodek + listOf("-map_metadata", "0") + wadah + f.path, i.durasi)
        } catch (e: IOException) {
            if (ruangHabis(e)) throw e
            // Sampul album yang aneh atau aliran yang rusak tidak boleh menggagalkan suaranya.
            val ulang = if (salin) listOf("-c:a", mapOf("mp3" to "libmp3lame", "flac" to "flac", "opus" to "libopus", "ogg" to "libvorbis", "wma" to "wmav2")[ke] ?: "aac") else kodek
            Ffmpeg.jalankan(k, dasar + "-vn" + ulang + wadah + f.path, i.durasi)
        }
        return simpan(k, f, ke, if (ke == "m4r" && i.durasi > 41) kata("Dipotong 40 detik, batas nada dering", "Cut to 40 seconds, the ringtone limit") else "")
    }

    private fun maksLaju(a: Ffmpeg.Aliran, maks: Int) = if (a.laju > maks) listOf("-ar", "$maks") else emptyList()

    private fun saluran(a: Ffmpeg.Aliran, maks: Int) = if (a.saluran > maks) listOf("-ac", "$maks") else emptyList()

    // ---- Video

    private val H264 = listOf("-c:v", "libx264", "-preset", "veryfast", "-crf", "20", "-pix_fmt", "yuv420p")
    private const val GENAP = "scale=trunc(iw/2)*2:trunc(ih/2)*2"

    private fun video(k: Kerja, asal: File, i: Ffmpeg.Info, ke: String): Hasil {
        val v = i.video ?: throw Galat(kata("File ini tidak berisi gambar video, hanya suara. Pilih format audio.", "This file has sound but no picture. Choose an audio format."))
        val a = i.audio
        val f = k.sementara(".$ke")
        val biasa = v.piksel == "yuv420p" || v.piksel == "yuvj420p"
        // Wadah lain tidak menyimpan arah putar, jadi video tegak akan tampil miring bila hanya dipindahkan.
        val arahAman = v.putar == 0 || ke in setOf("mp4", "mov", "3gp", "mkv", "webm")
        val salinV = arahAman && when (ke) {
            "mp4", "mov" -> v.kodek == "h264" && biasa || v.kodek == "hevc" || v.kodek == "av1" && ke == "mp4" || v.kodek == "prores" && ke == "mov"
            "mkv" -> v.kodek !in setOf("wmv1", "wmv2", "rv30", "rv40", "svq3")
            "webm" -> v.kodek in setOf("vp8", "vp9", "av1")
            "flv" -> v.kodek == "h264" && biasa
            "avi" -> v.kodek in setOf("mpeg4", "mjpeg")
            "wmv" -> v.kodek in setOf("wmv2", "wmv1")
            "mpg" -> v.kodek in setOf("mpeg2video", "mpeg1video")
            "3gp" -> v.kodek == "h264" && biasa && v.profil.contains("Baseline")
            else -> false
        }
        val salinA = a != null && when (ke) {
            "mp4" -> a.kodek in setOf("aac", "mp3", "ac3", "eac3")
            "mov" -> a.kodek in setOf("aac", "mp3", "ac3", "pcm_s16le", "pcm_s24le", "alac")
            "mkv" -> a.kodek !in setOf("cook", "sipr", "wmav1")
            "webm" -> a.kodek in setOf("opus", "vorbis")
            "flv" -> a.kodek in setOf("aac", "mp3") && a.laju in setOf(44100, 22050, 11025, 48000)
            "avi" -> a.kodek in setOf("mp3", "ac3")
            "wmv" -> a.kodek in setOf("wmav2", "wmav1")
            "mpg" -> a.kodek in setOf("mp2", "ac3")
            "3gp" -> a.kodek == "aac" && a.saluran <= 2
            else -> false
        }
        val filter = saringan(v, ke)
        val argV = if (salinV) listOf("-c:v", "copy") + (if (v.kodek == "hevc" && ke in setOf("mp4", "mov")) listOf("-tag:v", "hvc1") else emptyList()) else listOf("-vf", filter) + when (ke) {
            "webm" -> listOf("-c:v", "libvpx-vp9", "-deadline", "realtime", "-cpu-used", "6", "-row-mt", "1", "-tile-columns", "2", "-crf", "30", "-b:v", "0", "-pix_fmt", "yuv420p")
            "avi" -> listOf("-c:v", "mpeg4", "-vtag", "xvid", "-q:v", "3", "-pix_fmt", "yuv420p")
            "wmv" -> listOf("-c:v", "wmv2", "-q:v", "3", "-pix_fmt", "yuv420p")
            "mpg" -> listOf("-c:v", "mpeg2video", "-q:v", "3", "-maxrate", "20M", "-bufsize", "10M", "-pix_fmt", "yuv420p") + lajuMpeg(v)
            "3gp" -> listOf("-c:v", "libx264", "-preset", "veryfast", "-profile:v", "baseline", "-level", "3.1", "-crf", "22", "-pix_fmt", "yuv420p")
            else -> H264
        } + lajuTetap(v)
        val argA = when {
            a == null -> listOf("-an")
            salinA -> listOf("-c:a", "copy")
            else -> when (ke) {
                "webm" -> listOf("-c:a", "libopus", "-b:a", "160k") + saluran(a, 2)
                "avi" -> listOf("-c:a", "libmp3lame", "-b:a", "192k") + saluran(a, 2) + maksLaju(a, 48000)
                "wmv" -> listOf("-c:a", "wmav2", "-b:a", "192k") + saluran(a, 2) + maksLaju(a, 48000)
                "mpg" -> listOf("-c:a", "mp2", "-b:a", "224k", "-ar", "48000") + saluran(a, 2)
                "flv" -> listOf("-c:a", "aac", "-b:a", "192k", "-ar", "44100") + saluran(a, 2)
                "3gp" -> listOf("-c:a", "aac", "-b:a", "96k", "-ar", "44100") + saluran(a, 2)
                else -> listOf("-c:a", "aac", "-b:a", "192k") + maksLaju(a, 48000) + saluran(a, 6)
            }
        }
        val teks = i.aliran.filter { it.jenis == "subtitle" }
        val argS = when {
            ke == "mkv" && teks.isNotEmpty() -> listOf("-map", "0:s?", "-c:s", if (teks.any { it.kodek == "mov_text" }) "srt" else "copy")
            ke == "mp4" && teks.isNotEmpty() && teks.all { it.kodek in setOf("subrip", "ass", "ssa", "mov_text", "webvtt") } -> listOf("-map", "0:s?", "-c:s", "mov_text")
            else -> listOf("-sn")
        }
        val wadah = when (ke) {
            "mp4", "mov", "3gp" -> listOf("-movflags", "+faststart")
            "wmv" -> listOf("-f", "asf")
            "mpg" -> listOf("-f", "vob")
            else -> emptyList()
        }
        val cepat = salinV && (a == null || salinA)
        k.tahap(if (cepat) kata("Memindahkan ke ${ke.uppercase()}", "Moving to ${ke.uppercase()}") else kata("Mengubah ke ${ke.uppercase()}", "Converting to ${ke.uppercase()}"))
        val peta = listOf("-map", "0:v:${i.aliran.filter { it.jenis == "video" }.indexOf(v)}") + if (a != null) listOf("-map", "0:a:0") else emptyList()
        val umum = listOf("-map_metadata", "0", "-dn", "-max_muxing_queue_size", "4096")
        try {
            Ffmpeg.jalankan(k, listOf("-i", asal.path) + peta + argS + argV + argA + umum + wadah + f.path, i.durasi)
        } catch (e: IOException) {
            if (ruangHabis(e)) throw e
            if (!salinV && argS[0] == "-sn") throw Galat(kata("Video ini tidak bisa diubah ke ${ke.uppercase()}. Coba pilih MP4.", "This video can't be converted to ${ke.uppercase()}. Try MP4 instead."), e)
            // Percobaan kedua: semuanya dikompres ulang, tanpa subtitel.
            k.tahap(kata("Mencoba cara lain", "Trying another way"), 0.05f)
            val ulangV = listOf("-vf", filter) + if (ke == "webm") listOf("-c:v", "libvpx-vp9", "-deadline", "realtime", "-cpu-used", "6", "-row-mt", "1", "-crf", "30", "-b:v", "0") else if (ke == "avi") listOf("-c:v", "mpeg4", "-vtag", "xvid", "-q:v", "3") else if (ke == "wmv") listOf("-c:v", "wmv2", "-q:v", "3") else if (ke == "mpg") listOf("-c:v", "mpeg2video", "-q:v", "3") + lajuMpeg(v) else H264
            val ulangA = if (a == null) listOf("-an") else if (ke == "webm") listOf("-c:a", "libopus") else if (ke == "avi") listOf("-c:a", "libmp3lame") else if (ke == "wmv") listOf("-c:a", "wmav2") else if (ke == "mpg") listOf("-c:a", "mp2") else listOf("-c:a", "aac", "-ar", "44100")
            Ffmpeg.jalankan(k, listOf("-fflags", "+genpts+discardcorrupt", "-i", asal.path) + peta + listOf("-sn") + ulangV + ulangA + saluran2(a) + umum + wadah + f.path, i.durasi)
        }
        utuh(k, f, i)
        return simpan(k, f, ke, if (cepat) kata("Mutu sama persis", "Exactly the same quality") else "")
    }

    private fun saluran2(a: Ffmpeg.Aliran?) = if (a != null) listOf("-ac", "2") else emptyList()

    /**
     * HDR ke warna biasa, karena format dan pemutar yang lama menampilkannya pucat. Putih kertas HDR (203 nit)
     * menjadi putih biasa; hanya cahaya yang lebih terang darinya yang dimampatkan.
     */
    private fun warnaBiasa(v: Ffmpeg.Aliran): List<String> = if (!v.hdr) emptyList() else listOf(
        "zscale=tin=${v.lengkungWarna}:pin=bt2020:min=bt2020nc:t=linear:npl=203", "format=gbrpf32le", "zscale=p=bt709",
        "tonemap=mobius:param=0.5:peak=5:desat=0", "zscale=t=bt709:m=bt709:r=tv", "format=yuv420p",
    )

    private fun saringan(v: Ffmpeg.Aliran, ke: String): String {
        val b = ArrayList(warnaBiasa(v))
        if (ke == "3gp") b += "scale='min(720,iw)':'min(720,ih)':force_original_aspect_ratio=decrease"
        b += GENAP
        b += "setsar=1"
        return b.joinToString(",")
    }

    private fun lajuTetap(v: Ffmpeg.Aliran) = if (v.fps > 60.5) listOf("-r", "60") else emptyList()

    /** MPEG-2 hanya mengenal laju bingkai tertentu. */
    private fun lajuMpeg(v: Ffmpeg.Aliran): List<String> {
        val sah = listOf(23.976 to "24000/1001", 24.0 to "24", 25.0 to "25", 29.97 to "30000/1001", 30.0 to "30", 50.0 to "50", 59.94 to "60000/1001", 60.0 to "60")
        val f = if (v.fps <= 0) 25.0 else v.fps
        return listOf("-r", sah.minBy { kotlin.math.abs(it.first - f) }.second)
    }

    private fun utuh(k: Kerja, f: File, i: Ffmpeg.Info) {
        val h = Ffmpeg.periksa(k.ctx, f)
        if (h.video == null || i.audio != null && h.audio == null) throw IOException("Hasil tidak lengkap")
        if (i.durasi > 3 && h.durasi > 0 && h.durasi < i.durasi * 0.95 - 1) throw IOException("Durasi hasil tidak cocok")
    }

    private fun gif(k: Kerja, asal: File, i: Ffmpeg.Info): Hasil {
        val v = i.video ?: throw Galat(kata("File ini tidak berisi gambar video.", "This file has no picture."))
        val batas = 60.0
        val lama = min(batas, if (i.durasi > 0) i.durasi else batas)
        val fps = min(if (lama > 20) 10.0 else 15.0, if (v.fps > 0) v.fps else 15.0)
        val lebar = if (lama > 20) 360 else 480
        k.tahap(kata("Mengubah ke GIF", "Converting to GIF"))
        val f = k.sementara(".gif")
        val skala = "fps=${(fps * 100).roundToInt() / 100.0},scale='if(gt(iw,ih),min($lebar,iw),-2)':'if(gt(iw,ih),-2,min($lebar,ih))':flags=lanczos"
        val saring = "[0:v:0]${(warnaBiasa(v) + skala).joinToString(",")},split[a][b];[a]palettegen=max_colors=200:stats_mode=diff[p];[b][p]paletteuse=dither=bayer:bayer_scale=4:diff_mode=rectangle"
        Ffmpeg.jalankan(k, listOf("-t", "$lama", "-i", asal.path, "-filter_complex", saring, "-loop", "0", f.path), lama)
        return simpan(k, f, "gif", if (i.durasi > batas + 1) kata("Berisi 60 detik pertama", "Contains the first 60 seconds") else "")
    }

    // ---- Subtitel

    private fun subtitel(k: Kerja, ke: String): Hasil {
        val mentah = k.salinan(akhir = 0.1f)
        // FFmpeg menganggap subtitel selalu UTF-8.
        val asal = k.sementara("." + k.berkas.ext)
        mentah.inputStream().use { i -> asal.bufferedWriter().use { w -> com.kempis.app.tabel.Csv.teks(i).use { it.copyTo(w) } } }
        val f = k.sementara(if (ke == "txt") ".srt" else ".$ke")
        try {
            Ffmpeg.jalankan(k, listOf("-i", asal.path, "-map", "0:s:0", f.path), 0.0)
        } catch (e: IOException) {
            if (ruangHabis(e)) throw e
            throw Galat(kata("Isi subtitel ini tidak terbaca.", "These subtitles can't be read."), e)
        }
        if (ke != "txt") return k.simpan(f, "${k.dasar}.$ke")
        val o = k.sementara(".txt")
        val waktu = Regex("^\\d+$|^\\d{2}:\\d{2}:\\d{2}.*-->.*$")
        o.writeText(f.readLines().filter { it.isNotBlank() && !waktu.matches(it.trim()) }.joinToString("\n") { it.replace(Regex("<[^>]+>|\\{\\\\[^}]*\\}"), "") })
        return k.simpan(o, "${k.dasar}.txt")
    }
}
