package com.kempis.app

import android.content.Context
import android.util.Log
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.net.UnknownHostException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.cert.CertificateException
import javax.net.ssl.SSLPeerUnverifiedException
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Mengunduh dari tautan. Situs video ditangani yt-dlp, sedangkan tautan yang langsung
 * menunjuk ke sebuah file diunduh sendiri dan bisa dilanjutkan bila sambungan putus.
 */
object Unduh {
    private val AUDIO = setOf("mp3", "m4a")
    private val BLOKIR get() = kata("Jaringan ini tidak mengizinkan situsnya dibuka. Coba ganti ke jaringan lain.", "This network blocks that site. Try another network.")
    private val SITUS = setOf(
        "youtube.com", "youtu.be", "tiktok.com", "instagram.com", "facebook.com", "fb.watch", "fb.com", "x.com", "twitter.com", "t.co", "threads.net", "threads.com",
        "pinterest.com", "pin.it", "reddit.com", "redd.it", "vimeo.com", "dailymotion.com", "dai.ly", "soundcloud.com", "bsky.app", "bilibili.com", "bilibili.tv", "b23.tv", "twitch.tv",
        "tumblr.com", "vk.com", "linkedin.com", "snapchat.com", "likee.video", "kwai.com", "capcut.com", "9gag.com", "streamable.com", "ok.ru", "rutube.ru", "vidio.com", "bandcamp.com", "mixcloud.com", "imgur.com",
    )

    /** Ambil tautan pertama dari teks yang dibagikan atau ditempel, misalnya "Lihat video ini https://...". */
    fun tautan(teks: String): String? {
        val m = Regex("https?://[^\\s\"'<>]+", RegexOption.IGNORE_CASE).find(teks)?.value
            ?: Regex("(?:[a-z0-9-]+\\.)+[a-z]{2,10}/[^\\s\"'<>]+", RegexOption.IGNORE_CASE).find(teks)?.value?.let { "https://$it" } ?: return null
        val u = m.trimEnd('.', ',', ')', ']', '!', '?', ';', ':', '"', '\u2026')
        return try {
            u.takeIf { URI(it.replace(Regex("[^\\x21-\\x7E]|[{}|\\\\^`\\[\\]]"), "_")).host != null }
        } catch (_: java.net.URISyntaxException) {
            null
        }
    }

    fun situs(url: String): String = try {
        (URL(url).host ?: "").lowercase().removePrefix("www.").removePrefix("m.").removePrefix("vm.").removePrefix("vt.")
    } catch (_: java.net.MalformedURLException) {
        ""
    }

    private fun dikenal(host: String) = SITUS.any { host == it || host.endsWith(".$it") } || host.startsWith("pinterest.")

    fun jalankan(k: Kerja): List<Hasil> {
        val url = k.berkas.uri.toString()
        k.tahap(kata("Memeriksa tautan", "Checking the link"), -1f)
        if (!dikenal(situs(url))) langsung(k, langsungkan(url))?.let { return listOf(it) }
        return video(k, url)
    }

    // ---- Tautan langsung ke file

    private fun langsungkan(u: String): String {
        val h = situs(u)
        if (h == "drive.google.com") {
            val id = Regex("/file/d/([\\w-]+)|[?&]id=([\\w-]+)").find(u)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() } ?: return u
            return "https://drive.usercontent.google.com/download?id=$id&export=download&confirm=t"
        }
        if (h == "dropbox.com") return u.replace(Regex("([?&])dl=0"), "$1dl=1").let { if ("dl=1" in it) it else it + (if ('?' in it) "&" else "?") + "dl=1" }
        return u
    }

    private fun sambung(url: String, mulai: Long): HttpURLConnection {
        var u = URL(url)
        repeat(8) {
            if (u.protocol != "http" && u.protocol != "https") throw Galat(kata("Tautan ini tidak didukung.", "This link isn't supported."))
            val c = u.openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 20_000
            c.readTimeout = 30_000
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36")
            c.setRequestProperty("Accept", "*/*")
            c.setRequestProperty("Accept-Encoding", "identity")
            if (mulai > 0) c.setRequestProperty("Range", "bytes=$mulai-")
            if (c.responseCode !in setOf(301, 302, 303, 307, 308)) return c
            val ke = c.getHeaderField("Location") ?: return c
            c.disconnect()
            u = URL(u, ke)
        }
        throw IOException("Terlalu banyak pengalihan")
    }

    /** null berarti tautannya sebuah halaman web, bukan file. */
    private fun langsung(k: Kerja, url: String): Hasil? {
        var c = try {
            sambung(url, 0)
        } catch (e: IOException) {
            throw jaringan(e)
        }
        if (c.responseCode !in 200..299) {
            c.disconnect()
            return null
        }
        val tipe = (c.contentType ?: "").substringBefore(';').trim().lowercase()
        if (tipe in setOf("text/html", "application/xhtml+xml") || tipe.contains("mpegurl") || tipe == "application/dash+xml") {
            c.disconnect()
            if (situs(url).contains("google")) throw Galat(kata("File Google Drive ini belum dibagikan untuk umum, atau batas unduhnya habis.", "This Google Drive file isn't shared publicly, or its download limit has been reached."))
            return null
        }
        val nama = namaFile(c, tipe)
        val total = c.contentLengthLong
        if (total > BATAS_UKURAN) throw Galat(kata("Ukurannya melebihi 5 GB.", "It is larger than 5 GB."))
        if (total > 0) k.butuhRuang(total)
        val bisaLanjut = c.getHeaderField("Accept-Ranges") == "bytes"
        val e = nama.substringAfterLast('.', "").lowercase()
        k.kenali(nama, Format.jenis(e))
        k.tahap(kata("Mengunduh", "Downloading"), if (total > 0) 0f else -1f)
        if (k.berkas.ke in AUDIO && (e in Format.VIDEO || e in Format.AUDIO) && e != k.berkas.ke) return keAudio(k, c, nama)
        return k.tulis(nama, mimeDari(nama), "", BATAS_UKURAN + 1) { o ->
            var n = 0L
            var gagal = 0
            while (true) {
                try {
                    n += alir(k, c.inputStream, o, n, total)
                    if (total > 0 && n < total) throw IOException("Unduhan terputus")
                    break
                } catch (x: IOException) {
                    k.cekBatal()
                    if (ruangHabis(x) || !bisaLanjut || ++gagal > 6) throw jaringan(x)
                    k.tahap(kata("Menyambung lagi", "Reconnecting"))
                    Thread.sleep(1500L * gagal)
                    k.cekBatal()
                    n = k.berkas.terunduh
                    try {
                        c = sambung(url, n)
                    } catch (y: IOException) {
                        continue
                    }
                    if (c.responseCode != 206) throw Galat(kata("Unduhan terputus dan situs ini tidak bisa melanjutkannya. Coba lagi dari awal.", "The download was interrupted and this site can't resume it. Try again from the start."))
                    k.tahap(kata("Mengunduh", "Downloading"))
                }
            }
            if (n == 0L) throw Galat(kata("File di tautan ini kosong.", "The file at this link is empty."))
        }
    }

    private fun alir(k: Kerja, i: InputStream, o: OutputStream, mulai: Long, total: Long): Long {
        val b = ByteArray(1 shl 16)
        var n = 0L
        i.use {
            while (true) {
                k.cekBatal()
                val r = it.read(b)
                if (r < 0) break
                o.write(b, 0, r)
                n += r
                k.berkas.terunduh = mulai + n
                if (mulai + n > BATAS_UKURAN) throw Galat(kata("Ukurannya melebihi 5 GB.", "It is larger than 5 GB."))
                if (total > 0) k.kemajuan((mulai + n).toFloat() / total)
            }
        }
        return n
    }

    private fun keAudio(k: Kerja, c: HttpURLConnection, nama: String): Hasil {
        val f = k.sementara("." + nama.substringAfterLast('.'))
        f.outputStream().use { alir(k, c.inputStream, it, 0, c.contentLengthLong) }
        val o = k.sementara("." + k.berkas.ke)
        k.tahap(kata("Mengambil suaranya", "Extracting the sound"), -1f)
        val i = Ffmpeg.periksa(k.ctx, f)
        if (i.audio == null) throw Galat(kata("Video di tautan ini tidak punya suara.", "The video at this link has no sound."))
        Ffmpeg.jalankan(k, listOf("-i", f.path, "-vn") + (if (k.berkas.ke == "mp3") listOf("-c:a", "libmp3lame", "-q:a", "0") else listOf("-c:a", "aac", "-b:a", "256k")) + o.path, i.durasi)
        return k.simpan(o, nama.substringBeforeLast('.') + "." + k.berkas.ke)
    }

    private fun namaFile(c: HttpURLConnection, tipe: String): String {
        val d = c.getHeaderField("Content-Disposition").orEmpty()
        fun urai(s: String) = try {
            URLDecoder.decode(s.replace("+", "%2B"), "UTF-8")
        } catch (_: IllegalArgumentException) {
            s
        }
        val dari = Regex("filename\\*\\s*=\\s*(?:UTF-8|utf-8)''([^;]+)").find(d)?.groupValues?.get(1)?.let(::urai)
            // Java membaca kepala HTTP sebagai Latin-1, padahal banyak situs mengirim UTF-8.
            ?: Regex("filename\\s*=\\s*\"?([^\";]+)").find(d)?.groupValues?.get(1)?.let { String(it.toByteArray(Charsets.ISO_8859_1), Charsets.UTF_8) }
            ?: urai(c.url.path.substringAfterLast('/'))
        val n = namaAman(dari.ifBlank { "unduhan" })
        if (n.substringAfterLast('.', "").length in 1..5 && '.' in n) return n
        val e = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(tipe)
        return if (e == null) n else "$n.$e"
    }

    private fun jaringan(e: IOException): Exception = when {
        ruangHabis(e) -> e
        e is UnknownHostException -> Galat(kata("Tidak bisa tersambung. Periksa internetnya dan alamat tautannya.", "Can't connect. Check your internet connection and the link."), e)
        e is SSLPeerUnverifiedException || generateSequence<Throwable>(e) { it.cause }.any { it is CertificateException } -> Galat(BLOKIR, e)
        else -> Galat(kata("Sambungan internet terputus. Coba lagi.", "The internet connection was lost. Try again."), e)
    }

    // ---- Situs video

    private enum class Langkah { MENYERAH, ULANGI, PERBARUI }

    private fun video(k: Kerja, url: String, ulang: Int = 2, bolehPerbarui: Boolean = true): List<Hasil> {
        k.tahap(kata("Menyiapkan pengunduh", "Preparing the downloader"), -1f)
        Ytdlp.siapkan(k.ctx)
        k.cekBatal()
        // Sisa percobaan sebelumnya dibiarkan supaya unduhannya dilanjutkan, bukan diulang.
        val dir = File(k.folder, "unduh").apply { mkdirs() }
        val audio = k.berkas.ke in AUDIO
        val tiktok = situs(url).endsWith("tiktok.com")
        val r = YoutubeDLRequest(url)
        r.addOption("--ignore-config")
        r.addOption("--no-playlist")
        r.addOption("--playlist-end", 20)
        // Tanda tanya: situs yang tidak menyebut statusnya, seperti Instagram, tetap lolos.
        r.addOption("--match-filter", "!is_live & live_status!=?is_upcoming")
        r.addOption("--max-filesize", "5G")
        r.addOption("--no-mtime")
        r.addOption("--retries", 8)
        r.addOption("--fragment-retries", 8)
        r.addOption("--extractor-retries", 2)
        r.addOption("--socket-timeout", 25)
        r.addOption("--concurrent-fragments", 4)
        r.addOption("--write-info-json")
        r.addOption("--no-write-playlist-metafiles")
        r.addOption("--newline")
        r.addOption("--progress-template", "download:KEMAJUAN|%(info.vcodec)s|%(info.acodec)s|%(progress.downloaded_bytes)s|%(progress.total_bytes)s|%(progress.total_bytes_estimate)s")
        r.addOption("-o", dir.path + "/%(autonumber)03d.%(ext)s")
        if (audio) {
            r.addOption("-f", if (tiktok) "b[format_note!*=?watermark]/b,ba" else if (k.berkas.ke == "m4a") "ba[ext=m4a]/ba/b" else "ba/b")
            r.addOption("-x")
            r.addOption("--audio-format", k.berkas.ke)
            r.addOption("--audio-quality", 0)
            r.addOption("--embed-thumbnail")
            r.addOption("--convert-thumbnails", "jpg")
        } else {
            // TikTok menyediakan satu versi bertanda air; versi itu hanya dipakai bila tidak ada pilihan lain.
            r.addOption("-f", "bv*[format_note!*=?watermark]+ba/b[format_note!*=?watermark]/bv*+ba/b")
            val tinggi = k.berkas.ke.toIntOrNull()
            // H.264 didahulukan karena bisa diputar di semua perangkat.
            r.addOption("-S", (if (tinggi != null) "res:$tinggi" else "res") + ",hdr:SDR,vcodec:h264,fps,acodec:aac")
            r.addOption("--merge-output-format", "mp4")
            r.addOption("--remux-video", "mp4")
        }
        r.addOption("--embed-metadata")
        val id = "unduh${k.berkas.id}"
        k.berkas.hentikan = { YoutubeDL.getInstance().destroyProcessById(id) }
        var dilewati: String? = null
        val keluaran = ArrayDeque<String>()
        var berkasInfo: File? = null
        try {
            // Pesan kesalahannya datang lewat baris yang sama dengan kemajuan, bukan lewat pengecualian.
            YoutubeDL.getInstance().execute(r, id, true) { _, _, x ->
                // Baris ini datang sebelum berkasnya selesai ditulis, jadi judulnya dibaca pada baris-baris berikutnya.
                if (x.startsWith("[info]") && "metadata as JSON to: " in x) berkasInfo = File(x.substringAfter("JSON to: ").trim())
                else berkasInfo?.let(::judul)?.let { k.kenali(it, if (audio) Jenis.AUDIO else Jenis.VIDEO); berkasInfo = null }
                baris(k, x, audio)?.let { dilewati = it }
                if (x.isNotBlank() && !x.startsWith("KEMAJUAN|")) synchronized(keluaran) {
                    keluaran += x
                    if (keluaran.size > 60) keluaran.removeFirst()
                }
            }
        } catch (_: YoutubeDL.CanceledException) {
            throw Dibatalkan()
        } catch (_: InterruptedException) {
            throw Dibatalkan()
        } catch (e: YoutubeDLException) {
            k.cekBatal()
            val semua = synchronized(keluaran) { keluaran.toList() } + e.message.orEmpty()
            val pesan = semua.dropWhile { !it.startsWith("ERROR") }.ifEmpty { semua }.joinToString("\n")
            Log.w("Kempis", "yt-dlp: ${pesan.takeLast(1500)}")
            val sebagian = hasil(dir).isNotEmpty()
            if (!sebagian) {
                val (kata, langkah) = arti(pesan)
                if (langkah == Langkah.ULANGI && ulang > 0) {
                    k.tahap(kata("Menyambung lagi", "Reconnecting"), -1f)
                    Thread.sleep(2000)
                    k.cekBatal()
                    return video(k, url, ulang - 1, bolehPerbarui)
                }
                // Situs sering berubah. Pengunduh yang lebih baru biasanya sudah menyesuaikan diri.
                if (langkah == Langkah.PERBARUI && bolehPerbarui && Ytdlp.perbarui(k)) return video(k, url, ulang, false)
                throw Galat(kata, e)
            }
        } finally {
            k.berkas.hentikan = null
        }
        k.cekBatal()
        val f = hasil(dir).let { if (tiktok && audio) suaraTiktok(k, it) else it }
        if (f.isEmpty()) throw Galat(dilewati ?: kata("Tidak ada video di tautan ini.", "There is no video at this link."))
        return f.mapIndexed { n, x -> terbitkan(k, x, audio, n, f.size) }
    }

    /**
     * Jalur "audio" di TikTok berisi lagu yang ditempel. Mutunya lebih tinggi daripada suara videonya, tetapi isinya
     * bisa berbeda. Jadi keduanya diambil, dan lagunya hanya dipakai bila isinya terbukti sama.
     */
    private fun suaraTiktok(k: Kerja, f: List<File>): List<File> = f.groupBy { info(it)?.optString("id") }.values.map { g ->
        val lagu = g.firstOrNull { info(it)?.optString("format_id") == "audio" }
        val video = g.firstOrNull { it != lagu }
        when {
            lagu == null || video == null -> g.first()
            abs(Ffmpeg.periksa(k.ctx, lagu).durasi - Ffmpeg.periksa(k.ctx, video).durasi) < 0.4 && samaIsi(k, lagu, video) -> lagu
            else -> video
        }
    }

    /**
     * Cocokkan bentuk gelombang dua suara, sepotong demi sepotong setiap tiga detik. Satu potong saja yang berbeda,
     * misalnya karena ada orang bicara di atas lagunya, sudah berarti isinya tidak sama.
     */
    private fun samaIsi(k: Kerja, a: File, b: File): Boolean {
        val x = contoh(k, a)
        val y = contoh(k, b)
        // Setiap penyandi menambah jeda kecil di awal, jadi pergeserannya dicari dulu, paling jauh 0,3 detik.
        val jauh = 2400
        val panjang = minOf(x.size, y.size)
        val n = minOf(32_000, panjang - 2 * jauh)
        if (n < 4000) return false
        val m = (panjang - n) / 2
        val geser = (-jauh..jauh).maxBy { kemiripan(x, m, y, m + it, n) }
        val potong = 24_000
        return (maxOf(0, -geser)..minOf(x.size, y.size - geser) - potong step potong).all { kemiripan(x, it, y, it + geser, potong) > 0.97 }
    }

    /** Suara mono 8 kHz dari paling banyak sepuluh menit pertama. */
    private fun contoh(k: Kerja, f: File): ShortArray {
        val o = k.sementara(".pcm")
        Ffmpeg.jalankan(k, listOf("-i", f.path, "-vn", "-t", "600", "-ac", "1", "-ar", "8000", "-f", "s16le", o.path), 0.0)
        val s = ShortArray((o.length() / 2).toInt())
        ByteBuffer.wrap(o.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(s)
        o.delete()
        return s
    }

    /** 1 berarti bentuknya sama persis, 0 berarti tidak berhubungan. Bagian yang sama-sama hening dianggap sama. */
    private fun kemiripan(x: ShortArray, i: Int, y: ShortArray, j: Int, n: Int): Double {
        var xy = 0L
        var xx = 0L
        var yy = 0L
        for (t in 0 until n) {
            val p = x[i + t].toInt()
            val q = y[j + t].toInt()
            xy += p * q
            xx += p * p
            yy += q * q
        }
        if (xx < n * 100L && yy < n * 100L) return 1.0
        return if (xx == 0L || yy == 0L) 0.0 else xy / sqrt(xx.toDouble() * yy)
    }

    /** Keterangan yang ditulis yt-dlp di samping setiap hasilnya. */
    private fun info(f: File): JSONObject? = try {
        JSONObject(File(f.path.substringBeforeLast('.') + ".info.json").readText())
    } catch (_: IOException) {
        null
    } catch (_: org.json.JSONException) {
        null
    }

    private fun hasil(dir: File) = dir.listFiles().orEmpty()
        .filter { it.length() > 0 && it.extension !in setOf("json", "part", "ytdl", "jpg", "jpeg", "webp", "png", "temp") && !it.name.contains(".temp.") && !Regex("\\.f[\\w-]+\\.\\w+$").containsMatchIn(it.name) }
        .sortedBy { it.name }

    /** Terjemahkan satu baris keluaran yt-dlp. Mengembalikan alasannya bila videonya dilewati. */
    private fun baris(k: Kerja, b: String, audio: Boolean): String? {
        when {
            b.startsWith("KEMAJUAN|") -> {
                val p = b.trim().split('|')
                val n = p.getOrNull(3)?.toDoubleOrNull() ?: return null
                val t = p.getOrNull(4)?.toDoubleOrNull() ?: p.getOrNull(5)?.toDoubleOrNull() ?: return null
                val v = if (t > 0) (n / t).toFloat().coerceIn(0f, 1f) else 0f
                val adaV = p[1] != "none"
                val adaA = p[2] != "none"
                // Video dan suaranya diunduh bergantian; videonya jauh lebih besar.
                when {
                    audio -> k.tahap(kata("Mengunduh suara", "Downloading audio"), 0.9f * v)
                    adaV && adaA -> k.tahap(kata("Mengunduh video", "Downloading video"), 0.95f * v)
                    adaV -> k.tahap(kata("Mengunduh video", "Downloading video"), 0.85f * v)
                    else -> k.tahap(kata("Mengunduh suara", "Downloading audio"), 0.85f + 0.1f * v)
                }
            }

            b.startsWith("[Merger]") -> k.tahap(kata("Menyatukan video dan suara", "Combining video and audio"), 0.96f)
            b.startsWith("[ExtractAudio]") -> k.tahap(kata("Mengubah ke ${k.berkas.ke.uppercase()}", "Converting to ${k.berkas.ke.uppercase()}"), 0.92f)
            b.contains("does not pass filter") -> return kata("Siaran langsung baru bisa diunduh setelah selesai.", "Live streams can be downloaded only after they end.")
            b.contains("larger than max-filesize") -> return kata("Ukurannya melebihi 5 GB. Pilih mutu yang lebih rendah.", "It is larger than 5 GB. Choose a lower quality.")
        }
        return null
    }

    private fun judul(f: File): String? {
        val j = try {
            JSONObject(f.readText())
        } catch (_: Exception) {
            return null
        }
        val mesin = j.optString("extractor_key")
        var t = j.optString("title").ifEmpty { j.optString("description") }
        val ket = j.optString("description").lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
        // Judul dari Instagram dan sejenisnya hanya "Video by nama", keterangannya lebih berguna.
        if (Regex("^(Video|Post|Reel|Photo) by |^(Instagram|Facebook|Video)$|^[\\w.-]+ #\\d+$").containsMatchIn(t) && ket.isNotBlank()) t = ket
        t = t.replace(Regex("^[\\d.,]+[KMB]?\\s+(views|reactions|likes)\\b[^|]*\\|\\s*"), "").replace(Regex("https?://\\S+"), "")
        val pagar = Regex("\\s*#\\S+").find(t)
        if (pagar != null && pagar.range.first >= 6) t = t.substring(0, pagar.range.first)
        t = namaAman(t, 90)
        if (t.length < 3 || t == "file") t = listOf(j.optString("uploader"), mesin, j.optString("id")).filter { it.isNotEmpty() }.joinToString(" ").let { namaAman(it, 90) }
        return t
    }

    private fun terbitkan(k: Kerja, f: File, audio: Boolean, n: Int, dari: Int): Hasil {
        k.tahap(kata("Menyimpan", "Saving"), 0.97f)
        val i = Ffmpeg.periksa(k.ctx, f)
        if (audio && i.audio == null || !audio && i.video == null && i.audio == null) throw Galat(kata("Hasil unduhannya rusak. Coba lagi.", "The downloaded file is damaged. Try again."))
        val nama = (judul(File(f.path.substringBeforeLast('.') + ".info.json")) ?: k.berkas.nama) + if (dari > 1) " ${n + 1}" else ""
        val v = i.video
        if (!audio && v == null) return suaraSaja(k, f, i, nama)
        val catatan = when {
            audio || v == null -> ""
            i.audio == null -> kata("Video aslinya tanpa suara", "The original video has no sound")
            else -> minOf(v.lebar, v.tinggi).let { if (it > 0) "${it}p" else "" }
        }
        return k.simpan(f, "$nama.${f.extension}", catatan).also { f.delete() }
    }

    /** Situs musik tidak punya gambar video. Suaranya dikeluarkan dari MP4 supaya masuk ke pemutar musik. */
    private fun suaraSaja(k: Kerja, f: File, i: Ffmpeg.Info, nama: String): Hasil {
        val e = mapOf("aac" to "m4a", "mp3" to "mp3", "opus" to "opus", "vorbis" to "ogg", "flac" to "flac")[i.audio!!.kodek]
        val o = k.sementara("." + (e ?: "m4a"))
        Ffmpeg.jalankan(k, listOf("-i", f.path, "-map", "0:a:0", "-vn") + (if (e != null) listOf("-c:a", "copy") else listOf("-c:a", "aac", "-b:a", "256k")) + o.path, i.durasi, 0.97f, 0.98f)
        f.delete()
        return k.simpan(o, "$nama.${o.extension}", kata("Hanya ada suara di tautan ini", "This link has audio only"))
    }

    /** Pesan yang bisa dimengerti, dan apa yang mungkin menolong. */
    private fun arti(p: String): Pair<String, Langkah> {
        val t = p.lowercase()
        fun ada(vararg s: String) = s.any { it in t }
        return when {
            ada("no space left") -> kata("Ruang penyimpanan HP tidak cukup.", "There isn't enough storage space.") to Langkah.MENYERAH
            ada("getaddrinfo", "network is unreachable", "failed to resolve", "no address associated", "temporary failure in name") -> kata("Tidak bisa tersambung. Periksa internetnya, lalu coba lagi.", "Can't connect. Check your internet connection, then try again.") to Langkah.MENYERAH
            ada("not a bot", "http error 429", "too many requests") -> kata("Situsnya sedang membatasi jaringan ini. Coba lagi nanti atau ganti jaringan.", "The site is limiting this network. Try again later or switch networks.") to Langkah.PERBARUI
            // Penyedia internet membelokkan situs yang diblokir ke halamannya sendiri, dan sertifikatnya jadi tidak cocok.
            ada("certificate verify failed", "certificate_verify_failed") -> BLOKIR to Langkah.MENYERAH
            ada("ip address is blocked", "blocked it in your") -> kata("Situs ini menolak jaringan yang sedang dipakai. Coba ganti ke jaringan lain.", "This site rejects the network you are on. Try another network.") to Langkah.MENYERAH
            ada("private video", "is private", "account is private", "only available for followers") -> kata("Kontennya pribadi, jadi tidak bisa diunduh.", "This content is private, so it can't be downloaded.") to Langkah.MENYERAH
            ada("confirm your age", "age-restricted", "age restricted", "inappropriate for some") -> kata("Video ini dibatasi usia dan hanya bisa dibuka setelah masuk akun.", "This video is age-restricted and requires signing in.") to Langkah.MENYERAH
            ada("login", "log in", "sign in", "cookies", "registered users", "authentication", "members-only", "members only", "join this channel") -> kata("Konten ini hanya bisa dibuka setelah masuk akun, jadi tidak bisa diunduh.", "This content requires signing in, so it can't be downloaded.") to Langkah.PERBARUI
            ada("not available in your country", "geo restrict", "geo-restrict", "available from your location", "in your region") -> kata("Konten ini tidak tersedia di negara ini.", "This content isn't available in your country.") to Langkah.MENYERAH
            ada("drm") -> kata("Video ini dilindungi DRM, jadi tidak bisa diunduh.", "This video is protected by DRM, so it can't be downloaded.") to Langkah.MENYERAH
            ada("requested format is not available", "no video formats found") -> kata("Tidak ada video yang bisa diunduh di tautan ini.", "There is no downloadable video at this link.") to Langkah.PERBARUI
            ada("there is no video in this post", "no video could be found", "no media found", "no video in") -> kata("Tidak ada video di tautan ini.", "There is no video at this link.") to Langkah.MENYERAH
            // Tanpa kata ERROR di depannya, "not found" berasal dari pengunduhnya sendiri, bukan dari situsnya.
            p.startsWith("ERROR") && ada("video unavailable", "is unavailable", "isn't available", "is not available", "has been removed", "no longer available", "does not exist", "http error 404", "not found", "has been deleted", "account has been terminated") -> kata("Kontennya sudah dihapus atau tautannya salah.", "The content was removed, or the link is wrong.") to Langkah.MENYERAH
            ada("unsupported url", "is not a valid url") -> kata("Situs ini belum didukung, atau tidak ada video di tautannya.", "This site isn't supported yet, or there is no video at the link.") to Langkah.MENYERAH
            ada("timed out", "connection reset", "connection aborted", "connection refused", "incompleteread", "remote end closed", "[ssl", "ssl:", "http error 5") -> kata("Sambungan ke situsnya terputus. Coba lagi.", "The connection to the site was lost. Try again.") to Langkah.ULANGI
            else -> kata("Tautan ini gagal diunduh. Coba lagi nanti.", "This link couldn't be downloaded. Try again later.") to Langkah.PERBARUI
        }
    }
}

/** Mengurus program yt-dlp: memasang versi bawaan dan memperbaruinya bila situsnya berubah. */
object Ytdlp {
    private var siap = false

    @Synchronized
    fun siapkan(ctx: Context) {
        if (siap) return
        Ffmpeg.siapkan(ctx)
        val sp = ctx.getSharedPreferences("ytdlp", Context.MODE_PRIVATE)
        val bawaan = ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime
        // Aplikasi versi baru membawa yt-dlp yang lebih baru daripada yang tersisa dari pemasangan lama.
        if (sp.getLong("bawaan", 0) != bawaan) {
            pulihkan(ctx)
            sp.edit().putLong("bawaan", bawaan).putLong("diperbarui", 0).apply()
        }
        siap = true
    }

    private fun berkas(ctx: Context) = File(ctx.noBackupFilesDir, YoutubeDL.baseName + "/" + YoutubeDL.ytdlpDirName + "/" + YoutubeDL.ytdlpBin)

    private fun pulihkan(ctx: Context) {
        val f = berkas(ctx)
        f.parentFile!!.mkdirs()
        ctx.resources.openRawResource(R.raw.ytdlp).use { i -> f.outputStream().use { i.copyTo(it) } }
    }

    /** true bila ada versi baru yang terpasang, jadi unduhannya layak dicoba lagi. */
    fun perbarui(k: Kerja): Boolean {
        val sp = k.ctx.getSharedPreferences("ytdlp", Context.MODE_PRIVATE)
        val kini = System.currentTimeMillis()
        if (kini - sp.getLong("diperbarui", 0) < 6 * 3600_000L) return false
        k.tahap(kata("Memperbarui pengunduh", "Updating the downloader"), -1f)
        val f = berkas(k.ctx)
        val lama = File(k.folder, "ytdlp-lama")
        return try {
            f.copyTo(lama, true)
            val s = YoutubeDL.getInstance().updateYoutubeDL(k.ctx, YoutubeDL.UpdateChannel._STABLE)
            sp.edit().putLong("diperbarui", kini).apply()
            if (f.length() < 1_000_000) throw IOException("Unduhan pembaruan tidak lengkap")
            Log.i("Kempis", "yt-dlp: $s ${YoutubeDL.getInstance().versionName(k.ctx)}")
            s == YoutubeDL.UpdateStatus.DONE
        } catch (e: Exception) {
            Log.w("Kempis", "Pembaruan yt-dlp gagal", e)
            if (lama.length() > 1_000_000) lama.copyTo(f, true) else pulihkan(k.ctx)
            false
        }
    }
}

/** Kemajuan dalam persen bulat, untuk notifikasi. */
fun persen(v: Float) = (v * 100).roundToInt().coerceIn(0, 100)
