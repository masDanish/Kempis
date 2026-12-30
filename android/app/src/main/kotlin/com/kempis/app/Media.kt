package com.kempis.app

import android.media.MediaCodecList
import android.media.MediaMetadataRetriever
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.AudioEncoderSettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.InAppMp4Muxer
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** Video dan audio lewat Media3 Transformer, memakai chip video HP bila ada. */
@OptIn(UnstableApi::class)
object Media {
    private class Info(val durasiMs: Long, val bitrate: Long, val lebar: Int, val tinggi: Int, val fps: Double)

    private fun info(k: Kerja): Info {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(k.ctx, k.berkas.uri)
            fun angka(key: Int) = r.extractMetadata(key)?.toLongOrNull() ?: 0L
            val durasi = angka(MediaMetadataRetriever.METADATA_KEY_DURATION)
            if (durasi <= 0) throw IOException("Durasi tidak terbaca")
            val bingkai = angka(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)
            return Info(
                durasi, k.berkas.ukuran * 8000 / durasi,
                angka(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt(),
                angka(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt(),
                if (bingkai > 0) bingkai * 1000.0 / durasi else 30.0,
            )
        } finally {
            r.release()
        }
    }

    private fun adaHevc() = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { c ->
        c.isEncoder && c.isHardwareAccelerated && c.supportedTypes.any { it.equals("video/hevc", true) }
    }

    fun video(k: Kerja): Hasil {
        val i = info(k)
        if (i.lebar <= 0 || i.tinggi <= 0) throw IOException("Tidak ada gambar video")
        val pendek = min(i.lebar, i.tinggi)
        val skala = min(1.0, k.tingkat.sisiPendekVideo.toDouble() / pendek)
        val hevc = adaHevc()
        // Di atas 30 fps antarbingkai makin mirip, jadi bitrate tidak perlu naik sebanding.
        val fps = if (i.fps > 30) 30 * (i.fps / 30).pow(0.6) else i.fps.coerceAtLeast(12.0)
        val target = (i.lebar * skala * i.tinggi * skala * fps * k.tingkat.bpp * (if (hevc) 1.0 else 1.5))
            .roundToInt().coerceAtLeast(250_000)
        val total = target + 128_000L
        if (total > i.bitrate * 0.85) {
            throw SudahOptimal(kata("Video ini sudah hemat. Dikompres lagi hanya akan menurunkan gambarnya.", "This video is already compact. Compressing it again would only hurt the picture."))
        }
        k.butuhRuang(total * i.durasiMs / 8000 * 2)

        val efek = if (skala < 1) Effects(emptyList(), listOf(Presentation.createForShortSide(k.tingkat.sisiPendekVideo)))
        else Effects.EMPTY
        val item = EditedMediaItem.Builder(MediaItem.fromUri(k.berkas.uri)).setEffects(efek).build()
        val f = k.sementara(".mp4")
        try {
            jalankan(k, item, f, i.durasiMs) {
                setVideoMimeType(if (hevc) MimeTypes.VIDEO_H265 else MimeTypes.VIDEO_H264)
                setAudioMimeType(MimeTypes.AUDIO_AAC)
                setEncoderFactory(
                    DefaultEncoderFactory.Builder(k.ctx)
                        .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(target).build())
                        .build(),
                )
            }
            val catatan = if (skala < 1) kata("Resolusi menjadi ${k.tingkat.sisiPendekVideo}p", "Resolution reduced to ${k.tingkat.sisiPendekVideo}p") else kata("Resolusi tetap", "Same resolution")
            return k.terbitkan(f, "${k.dasar}${kata("_kecil", "_small")}.mp4", "video/mp4", catatan)
        } finally {
            f.delete()
        }
    }

    fun audio(k: Kerja): Hasil {
        val i = info(k)
        if (k.tingkat.audio > i.bitrate * 0.85) {
            throw SudahOptimal(kata("Audio ini sudah hemat. Dikompres lagi hanya akan menurunkan suaranya.", "This audio is already compact. Compressing it again would only hurt the sound."))
        }
        k.butuhRuang(k.tingkat.audio * i.durasiMs / 8000 * 2)
        val item = EditedMediaItem.Builder(MediaItem.fromUri(k.berkas.uri)).setRemoveVideo(true).build()
        val f = k.sementara(".m4a")
        try {
            jalankan(k, item, f, i.durasiMs) {
                setAudioMimeType(MimeTypes.AUDIO_AAC)
                // Bawaannya menyisipkan 400 KB ruang kosong, terlalu besar untuk rekaman pendek.
                setMuxerFactory(InAppMp4Muxer.Factory().setAttemptStreamableOutputEnabled(false))
                setEncoderFactory(
                    DefaultEncoderFactory.Builder(k.ctx)
                        .setRequestedAudioEncoderSettings(AudioEncoderSettings.Builder().setBitrate(k.tingkat.audio).build())
                        .build(),
                )
            }
            return k.terbitkan(f, "${k.dasar}${kata("_kecil", "_small")}.m4a", "audio/mp4", "AAC ${k.tingkat.audio / 1000} kbps")
        } finally {
            f.delete()
        }
    }

    private fun jalankan(k: Kerja, item: EditedMediaItem, f: File, durasiMs: Long, atur: Transformer.Builder.() -> Unit) {
        val selesai = CountDownLatch(1)
        var galat: Throwable? = null
        var durasiHasil = 0L
        var t: Transformer? = null
        val p = ProgressHolder()
        Daftar.utama.post {
            try {
                t = Transformer.Builder(k.ctx).apply(atur).addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        durasiHasil = exportResult.approximateDurationMs
                        selesai.countDown()
                    }

                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        galat = exportException
                        selesai.countDown()
                    }
                }).build().also { it.start(item, f.path) }
            } catch (e: Throwable) {
                galat = e
                selesai.countDown()
            }
        }
        while (!selesai.await(400, TimeUnit.MILLISECONDS)) {
            if (k.berkas.batal) {
                val henti = CountDownLatch(1)
                Daftar.utama.post { t?.cancel(); henti.countDown() }
                henti.await(10, TimeUnit.SECONDS)
                throw Dibatalkan()
            }
            Daftar.utama.post {
                if (selesai.count > 0 && t?.getProgress(p) == Transformer.PROGRESS_STATE_AVAILABLE) {
                    k.kemajuan(p.progress / 100f * 0.97f)
                }
            }
        }
        galat?.let { throw it }
        // Jangan pernah menyerahkan hasil yang terpotong.
        if (abs(durasiHasil - durasiMs) > 2000 + durasiMs / 50) throw IOException("Durasi hasil tidak cocok")
    }
}
