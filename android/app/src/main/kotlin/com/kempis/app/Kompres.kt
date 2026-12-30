package com.kempis.app

import android.util.Log

/** Memilih cara kompres menurut jenis file. */
object Kompres {
    fun jalankan(k: Kerja): Hasil {
        val b = k.berkas
        if (b.ukuran == 0L) throw SudahOptimal(kata("File ini kosong.", "This file is empty."))
        k.tahap(kata("Mengompres", "Compressing"), 0f)
        try {
            return when {
                b.ext in Format.PAKET -> Paket.kompres(k)
                b.jenis == Jenis.GAMBAR && b.ext !in setOf("svg", "ico", "gif", "psd") -> Gambar.kompres(k)
                b.jenis == Jenis.VIDEO -> Media.video(k)
                b.jenis == Jenis.AUDIO -> Media.audio(k)
                b.jenis == Jenis.PDF -> Pdf.kompres(k)
                else -> Arsip.kompres(k, kata("ZIP, isi 100% sama", "ZIP, contents 100% identical"))
            }
        } catch (e: Throwable) {
            val biasa = b.jenis !in setOf(Jenis.GAMBAR, Jenis.VIDEO, Jenis.AUDIO, Jenis.PDF) && b.ext !in Format.PAKET
            if (e is Dibatalkan || b.batal || e is SudahOptimal || e is RuangKurang || biasa || ruangHabis(e)) throw e
            Log.w("Kempis", "Cara lain untuk ${b.ext}", e)
            if (b.jenis == Jenis.VIDEO || b.jenis == Jenis.AUDIO) {
                try {
                    return KompresMedia.jalankan(k)
                } catch (x: Throwable) {
                    if (x is Dibatalkan || b.batal || x is SudahOptimal || ruangHabis(x)) throw x
                    Log.w("Kempis", "FFmpeg juga gagal", x)
                }
            }
            return Arsip.kompres(k, kata("Isinya tidak dikenali, jadi dibuat ZIP", "Contents not recognized, so it was zipped"))
        }
    }
}

/** Kompres video dan audio yang tidak bisa dibaca chip HP, misalnya AVI, WMV, dan FLV. */
object KompresMedia {
    fun jalankan(k: Kerja): Hasil {
        k.tahap(kata("Menyiapkan file", "Preparing the file"), 0f)
        val asal = k.salinan(akhir = 0.05f)
        val i = Ffmpeg.periksa(k.ctx, asal)
        val v = i.video
        k.tahap(kata("Mengompres", "Compressing"))
        if (v == null) {
            if (i.audio == null) throw java.io.IOException("Tidak ada audio")
            val f = k.sementara(".m4a")
            Ffmpeg.jalankan(k, listOf("-i", asal.path, "-vn", "-c:a", "aac", "-b:a", "${k.tingkat.audio}", "-movflags", "+faststart", f.path), i.durasi)
            return k.terbitkan(f, "${k.dasar}${kata("_kecil", "_small")}.m4a", "audio/mp4", "AAC ${k.tingkat.audio / 1000} kbps")
        }
        val sisi = k.tingkat.sisiPendekVideo
        val mutu = when (k.tingkat) { Tingkat.TINGGI -> 21; Tingkat.SEIMBANG -> 24; Tingkat.KECIL -> 27 }
        val kecilkan = minOf(v.lebar, v.tinggi) > sisi
        val skala = if (kecilkan) "scale='if(gt(iw,ih),-2,$sisi)':'if(gt(iw,ih),$sisi,-2)'" else "scale=trunc(iw/2)*2:trunc(ih/2)*2"
        val f = k.sementara(".mp4")
        Ffmpeg.jalankan(
            k,
            listOf("-i", asal.path, "-map", "0:v:0", "-map", "0:a:0?", "-vf", skala, "-c:v", "libx264", "-preset", "veryfast", "-crf", "$mutu", "-pix_fmt", "yuv420p", "-c:a", "aac", "-b:a", "128k", "-ac", "2", "-movflags", "+faststart", f.path),
            i.durasi,
        )
        return k.terbitkan(f, "${k.dasar}${kata("_kecil", "_small")}.mp4", "video/mp4", if (kecilkan) kata("Resolusi menjadi ${sisi}p", "Resolution reduced to ${sisi}p") else kata("Resolusi tetap", "Same resolution"))
    }
}
