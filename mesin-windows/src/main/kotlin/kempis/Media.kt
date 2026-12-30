package com.kempis.app

import java.io.File
import java.io.IOException
import kotlin.math.min
import kotlin.math.pow

/** Kompres video dan audio dengan FFmpeg. H.264 dan AAC dipilih karena bisa diputar di semua perangkat. */
object Media {
    private fun info(k: Kerja) = Ffmpeg.periksa(k.ctx, File(k.berkas.uri.path)).also { if (it.durasi <= 0) throw IOException("Durasi tidak terbaca") }

    private fun utuh(k: Kerja, f: File, asal: Ffmpeg.Info) {
        val h = Ffmpeg.periksa(k.ctx, f)
        if (kotlin.math.abs(h.durasi - asal.durasi) > 2 + asal.durasi / 50) throw IOException("Durasi hasil tidak cocok")
        if (asal.video != null && k.berkas.jenis == Jenis.VIDEO && h.video == null || asal.audio != null && h.audio == null) throw IOException("Hasil tidak lengkap")
    }

    fun video(k: Kerja): Hasil {
        val i = info(k)
        val v = i.video ?: throw IOException("Tidak ada gambar video")
        if (v.lebar <= 0 || v.tinggi <= 0) throw IOException("Ukuran video tidak terbaca")
        val sisi = k.tingkat.sisiPendekVideo
        val pendek = min(v.lebar, v.tinggi)
        val skala = min(1.0, sisi.toDouble() / pendek)
        // Di atas 30 fps antarbingkai makin mirip, jadi bitrate tidak perlu naik sebanding.
        val fps = if (v.fps > 30) 30 * (v.fps / 30).pow(0.6) else v.fps.coerceAtLeast(12.0)
        val batas = (v.lebar * skala * v.tinggi * skala * fps * k.tingkat.bpp * 1.5).toLong().coerceAtLeast(250_000)
        val asli = k.berkas.ukuran * 8 / i.durasi
        if (batas + 128_000 > asli * 0.85 && asli < batas * 0.8) throw SudahOptimal(kata("Video ini sudah hemat. Dikompres lagi hanya akan menurunkan gambarnya.", "This video is already compact. Compressing it again would only hurt the picture."))
        val maks = min(batas.toDouble(), asli * 0.75).toLong()
        k.butuhRuang((maks * i.durasi / 8 * 2).toLong())
        val saring = if (skala < 1) "scale='if(gt(iw,ih),-2,$sisi)':'if(gt(iw,ih),$sisi,-2)':flags=lanczos" else "scale=trunc(iw/2)*2:trunc(ih/2)*2"
        val mutu = when (k.tingkat) { Tingkat.TINGGI -> 20; Tingkat.SEIMBANG -> 23; Tingkat.KECIL -> 27 }
        // Video HDR tetap HDR; H.264 hanya menyimpan warna biasa.
        val kodek = if (v.hdr) listOf("-c:v", "libx265", "-preset", "fast", "-crf", "${mutu + 1}", "-pix_fmt", "yuv420p10le", "-tag:v", "hvc1", "-x265-params", "log-level=error")
        else listOf("-c:v", "libx264", "-preset", "medium", "-crf", "$mutu", "-pix_fmt", "yuv420p")
        val a = i.audio
        val suara = if (a == null) listOf("-an") else listOf("-c:a", "aac", "-b:a", "128k") + (if (a.saluran > 2) listOf("-ac", "2") else emptyList()) + if (a.laju > 48000) listOf("-ar", "48000") else emptyList()
        val f = k.sementara(".mp4")
        try {
            Ffmpeg.jalankan(
                k,
                listOf("-i", k.berkas.uri.path, "-map", "0:V:0", "-map", "0:a:0?", "-vf", saring) + kodek + listOf("-maxrate", "$maks", "-bufsize", "${maks * 2}") + suara +
                    listOf("-map_metadata", "0", "-movflags", "+faststart", f.path),
                i.durasi, 0f, 0.96f,
            )
            utuh(k, f, i)
            return k.terbitkan(f, "${k.dasar}${kata("_kecil", "_small")}.mp4", "video/mp4", if (skala < 1) kata("Resolusi menjadi ${sisi}p", "Resolution reduced to ${sisi}p") else kata("Resolusi tetap", "Same resolution"))
        } finally {
            f.delete()
        }
    }

    /**
     * TikTok sering hanya punya HEVC pada resolusi tertingginya, sedangkan pemutar bawaan Windows baru bisa membukanya
     * setelah kodek tambahan dipasang. Video pendek diubah menjadi H.264 pada mutu yang tidak terlihat bedanya.
     */
    fun bisaDiputar(k: Kerja, isi: List<File>) = isi.onEach { f ->
        val i = Ffmpeg.periksa(k.ctx, f)
        val v = i.video
        if (v?.kodek != "hevc" || v.hdr || i.durasi !in 0.1..900.0) return@onEach
        val laju = (f.length() * 8 / i.durasi * 2.5).toLong().coerceAtLeast(500_000)
        val h = k.sementara(".mp4")
        try {
            k.tahap(kata("Menyesuaikan video", "Adjusting the video"), -1f)
            Ffmpeg.jalankan(
                k,
                listOf("-i", f.path, "-map", "0:V:0", "-map", "0:a?", "-c:v", "libx264", "-preset", "fast", "-crf", "19",
                    "-maxrate", "$laju", "-bufsize", "${laju * 2}", "-pix_fmt", "yuv420p", "-c:a", "copy",
                    "-map_metadata", "0", "-movflags", "+faststart", h.path),
                i.durasi, 0f, 0.96f,
            )
            val b = Ffmpeg.periksa(k.ctx, h)
            if (b.video != null && (b.audio != null) == (i.audio != null) && kotlin.math.abs(b.durasi - i.durasi) < 1) h.copyTo(f, true)
        } catch (e: IOException) {
            android.util.Log.w("Kempis", "Video dibiarkan HEVC", e)
        } finally {
            h.delete()
        }
    }

    fun audio(k: Kerja): Hasil {
        val i = info(k)
        val a = i.audio ?: throw IOException("Tidak ada audio")
        val laju = min(k.tingkat.audio, if (a.saluran == 1) 96_000 else Int.MAX_VALUE)
        if (laju > k.berkas.ukuran * 8 / i.durasi * 0.85) throw SudahOptimal(kata("Audio ini sudah hemat. Dikompres lagi hanya akan menurunkan suaranya.", "This audio is already compact. Compressing it again would only hurt the sound."))
        val f = k.sementara(".m4a")
        try {
            val sampul = if (i.sampul?.kodek in setOf("mjpeg", "png")) listOf("-map", "0:v:0", "-c:v", "copy", "-disposition:v:0", "attached_pic") else listOf("-vn")
            Ffmpeg.jalankan(
                k,
                listOf("-i", k.berkas.uri.path, "-map", "0:a:0") + sampul + listOf("-c:a", "aac", "-b:a", "$laju") + (if (a.laju > 48000) listOf("-ar", "48000") else emptyList()) +
                    listOf("-map_metadata", "0", "-movflags", "+faststart", "-f", "ipod", f.path),
                i.durasi, 0f, 0.96f,
            )
            utuh(k, f, i)
            return k.terbitkan(f, "${k.dasar}${kata("_kecil", "_small")}.m4a", "audio/mp4", "AAC ${laju / 1000} kbps")
        } finally {
            f.delete()
        }
    }
}
