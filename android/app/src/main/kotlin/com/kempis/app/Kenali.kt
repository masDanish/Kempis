package com.kempis.app

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.zip.ZipInputStream

/** Mengenali format dari isi file. Banyak file yang ekstensinya keliru, misalnya ".xls" yang isinya HTML. */
object Kenali {
    private const val KEPALA = 64 * 1024

    /** Ekstensi yang wadahnya sama, jadi nama aslinya dipercaya. */
    private val SEKELUARGA = mapOf(
        "docx" to setOf("docm", "dotx", "dotm"), "xlsx" to setOf("xlsm", "xltx", "xltm", "xlam"), "pptx" to setOf("pptm", "ppsx", "ppsm", "potx", "potm"),
        "doc" to setOf("dot", "wps", "wpt"), "xls" to setOf("xlt", "et"), "ppt" to setOf("pps", "pot", "dps"),
        "odt" to setOf("ott"), "ods" to setOf("ots"), "odp" to setOf("otp"), "odg" to setOf("otg"),
        "zip" to setOf("cbz", "jar", "apk", "xpi", "kmz", "aar", "apks", "xapk", "ipa", "zipx"), "rar" to setOf("cbr"), "7z" to setOf("cb7"),
        "tar" to setOf("cbt"), "gz" to setOf("tgz", "svgz"), "bz2" to setOf("tbz", "tbz2"), "xz" to setOf("txz"), "zst" to setOf("tzst"),
        "tiff" to setOf("tif", "dng", "cr2", "nef", "arw", "orf", "rw2", "raf", "pef", "srw", "nrw"),
        "jpg" to setOf("jpeg", "jfif", "jpe"), "heic" to setOf("heif", "hif"),
        "mp4" to setOf("m4v", "f4v"), "m4a" to setOf("m4b", "m4r", "m4p"), "mov" to setOf("qt"), "3gp" to setOf("3g2", "3gpp"), "mkv" to setOf("mka", "mks", "mk3d"),
        "ogg" to setOf("oga"), "wmv" to setOf("wma", "asf"), "mpg" to setOf("mpeg", "vob", "m2v", "mpe"), "ts" to setOf("mts", "m2ts", "m2t"),
        "aiff" to setOf("aif", "aifc"), "html" to setOf("htm", "xhtml", "xht"),
        "wav" to setOf("wave"), "mp3" to setOf("mp2", "mpga"),
    )
    private val TULISAN = setOf(
        "txt", "log", "md", "markdown", "csv", "tsv", "tab", "json", "xml", "html", "htm", "xhtml", "srt", "vtt", "ass", "ssa", "sbv", "lrc", "smi", "sub", "ttml", "dfxp",
        "ini", "cfg", "conf", "yaml", "yml", "toml", "properties", "sql", "java", "kt", "py", "js", "css", "c", "cpp", "h", "cs", "php", "rb", "go", "rs", "sh", "bat", "ps1", "tex", "ics", "vcf", "svg",
        "fodt", "fods", "fodp", "fodg", "eps", "ps",
    )

    fun format(nama: String, mime: String, saluran: FileChannel?, buka: () -> InputStream): String {
        val ext = nama.substringAfterLast('.', "").lowercase().takeIf { it.length in 1..8 && it.all { c -> c.isLetterOrDigit() } } ?: ""
        val kepala = buka().use { i -> baca(i, KEPALA) }
        val asli = dariIsi(kepala, ext, saluran, buka)
        if (asli != null) return if (ext == asli || ext in SEKELUARGA[asli].orEmpty()) ext else asli
        if (tulisan(kepala)) {
            // Banyak sistem mengekspor tabel teks biasa dengan ekstensi .xls.
            if (ext in setOf("xls", "xlsx")) return "csv"
            if (ext in TULISAN) return ext
            return if (ext.isEmpty() || ext in setOf("doc", "docx", "rtf", "pdf")) "txt" else ext
        }
        return ext.ifEmpty { dariMime(mime) }
    }

    fun baca(i: InputStream, maks: Int): ByteArray {
        val b = ByteArray(maks)
        var n = 0
        while (n < maks) {
            val r = i.read(b, n, maks - n)
            if (r < 0) break
            n += r
        }
        return b.copyOf(n)
    }

    private fun dariIsi(d: ByteArray, ext: String, saluran: FileChannel?, buka: () -> InputStream): String? {
        if (d.size < 4) return null
        val a = String(d, 0, minOf(d.size, 1024), Charsets.ISO_8859_1)
        fun di(i: Int, s: String) = a.startsWith(s, i)
        val merek = if (di(4, "ftyp") && a.length >= 12) a.substring(8, 12) else ""
        return when {
            a.contains("%PDF-") -> "pdf"
            di(0, "\u0089PNG") -> "png"
            di(0, "\u00FF\u00D8\u00FF") -> "jpg"
            di(0, "GIF8") -> "gif"
            di(0, "RIFF") && di(8, "WEBP") -> "webp"
            (di(0, "RIFF") || di(0, "RF64")) && di(8, "WAVE") -> "wav"
            di(0, "RIFF") && di(8, "AVI ") -> "avi"
            di(0, "BM") && d.size > 26 && d[14].toInt() in setOf(12, 40, 52, 56, 64, 108, 124) -> "bmp"
            di(0, "II*\u0000") || di(0, "MM\u0000*") -> "tiff"
            di(0, "FUJIFILMCCD-RAW") -> "raf"
            di(0, "IIRO") || di(0, "IIU\u0000") -> if (ext.isEmpty()) "tiff" else ext
            di(0, "8BPS") -> "psd"
            di(0, "qoif") -> "qoi"
            di(0, "DDS ") -> "dds"
            di(0, "\u0000\u0000\u0001\u0000") && d.size > 6 && d[4] > 0 && d[5].toInt() == 0 -> "ico"
            di(0, "\u0000\u0000\u0000\u000CjP  ") -> "jp2"
            merek in setOf("avif", "avis") -> "avif"
            merek in setOf("heic", "heix", "hevc", "heim", "heis", "hevm", "mif1", "msf1") -> if (a.take(64).contains("avif")) "avif" else "heic"
            merek.startsWith("M4A") || merek.startsWith("M4B") -> "m4a"
            merek.startsWith("qt") -> "mov"
            merek.startsWith("3g") -> "3gp"
            merek.isNotEmpty() -> if (ext in setOf("m4a", "m4b", "m4r")) "m4a" else "mp4"
            di(4, "moov") || di(4, "mdat") || di(4, "wide") -> "mov"
            di(0, "\u001A\u0045\u00DF\u00A3") -> if (a.contains("webm")) "webm" else "mkv"
            di(0, "fLaC") -> "flac"
            di(0, "OggS") -> if (a.contains("OpusHead")) "opus" else if (a.contains("theora")) "ogv" else "ogg"
            di(0, "ID3") -> if (ext in setOf("aac", "flac", "wav", "aiff")) ext else "mp3"
            di(0, "#!AMR") -> "amr"
            di(0, "FORM") && (di(8, "AIFF") || di(8, "AIFC")) -> "aiff"
            di(0, "\u0030\u0026\u00B2\u0075\u008E\u0066\u00CF\u0011") -> if (ext == "wma") "wma" else "wmv"
            di(0, "FLV\u0001") -> "flv"
            di(0, "\u0000\u0000\u0001\u00BA") || di(0, "\u0000\u0000\u0001\u00B3") -> "mpg"
            d.size > 600 && d[0].toInt() == 0x47 && d[188].toInt() == 0x47 && d[376].toInt() == 0x47 -> "ts"
            d.size > 600 && d[4].toInt() == 0x47 && d[196].toInt() == 0x47 && d[388].toInt() == 0x47 -> "m2ts"
            di(0, "MThd") -> "mid"
            di(0, "caff") -> "caf"
            di(0, ".RMF") -> "rmvb"
            di(0, "{\\rtf") -> "rtf"
            di(0, "PK\u0003\u0004") || di(0, "PK\u0005\u0006") -> paket(buka)
            di(0, "\u00D0\u00CF\u0011\u00E0\u00A1\u00B1\u001A\u00E1") -> ole(saluran, ext)
            di(0, "Rar!\u001A\u0007") -> "rar"
            di(0, "7z\u00BC\u00AF\u0027\u001C") -> "7z"
            di(0, "\u001F\u008B") -> "gz"
            di(0, "BZh") -> "bz2"
            di(0, "\u00FD7zXZ\u0000") -> "xz"
            di(0, "\u0028\u00B5\u002F\u00FD") -> "zst"
            di(0, "MSCF") -> "cab"
            di(257, "ustar") -> "tar"
            d[0] == 0xFF.toByte() && d[1].toInt() and 0xF6 == 0xF0 -> "aac"
            d[0] == 0xFF.toByte() && d[1].toInt() and 0xE0 == 0xE0 && d[1].toInt() and 0x06 != 0 && ext in setOf("mp3", "mp2", "mpga", "") -> "mp3"
            di(0, "WEBVTT") || di(3, "WEBVTT") -> "vtt"
            else -> markah(d)
        }
    }

    private fun markah(d: ByteArray): String? {
        val t = String(d, 0, minOf(d.size, 8192), if (d.size > 1 && d[0] == 0xFF.toByte() && d[1] == 0xFE.toByte()) Charsets.UTF_16LE else Charsets.UTF_8)
            .trimStart('\uFEFF', ' ', '\n', '\r', '\t')
        if (!t.startsWith("<")) return null
        val k = t.lowercase()
        return when {
            k.contains("office:mimetype=\"application/vnd.oasis.opendocument.") -> when (k.substringAfter("opendocument.").substringBefore('"')) {
                "text" -> "fodt"
                "spreadsheet" -> "fods"
                "presentation" -> "fodp"
                "graphics" -> "fodg"
                else -> null
            }
            k.contains("progid=\"word.document\"") || k.contains("schemas.microsoft.com/office/word/2003") && !k.contains("<html") -> "doc"
            k.contains("progid=\"excel.sheet\"") -> "xls"
            k.contains("<fictionbook") -> "fb2"
            k.contains("<html") || k.contains("<!doctype html") || k.startsWith("<table") || k.startsWith("<body") || k.startsWith("<meta") -> "html"
            k.contains("<svg") -> "svg"
            else -> null
        }
    }

    private fun paket(buka: () -> InputStream): String {
        try {
            ZipInputStream(buka().buffered(1 shl 16)).use { z ->
                var n = 0
                while (n++ < 60) {
                    val e = z.nextEntry ?: break
                    when {
                        n == 1 && e.name == "mimetype" -> {
                            val m = String(baca(z, 200)).trim()
                            return when {
                                m == "application/epub+zip" -> "epub"
                                m.contains("opendocument.text") -> "odt"
                                m.contains("opendocument.spreadsheet") -> "ods"
                                m.contains("opendocument.presentation") -> "odp"
                                m.contains("opendocument.graphics") -> "odg"
                                else -> "zip"
                            }
                        }
                        e.name == "_rels/.rels" -> {
                            val t = String(baca(z, 1 shl 16))
                            if (t.contains("word/")) return "docx"
                            if (t.contains("xl/workbook.bin")) return "xlsb"
                            if (t.contains("xl/")) return "xlsx"
                            if (t.contains("ppt/")) return "pptx"
                        }
                        e.name.startsWith("word/") -> return "docx"
                        e.name == "xl/workbook.bin" -> return "xlsb"
                        e.name.startsWith("xl/") -> return "xlsx"
                        e.name.startsWith("ppt/") -> return "pptx"
                        e.name == "META-INF/container.xml" -> return "epub"
                    }
                }
            }
        } catch (_: Exception) {
            // Arsip rusak atau terkunci: tetap diperlakukan sebagai ZIP.
        }
        return "zip"
    }

    /** Berkas Office lama: jenisnya terbaca dari nama aliran di dalam direktorinya. */
    private fun ole(c: FileChannel?, ext: String): String {
        val nama = try {
            if (c == null) emptySet() else direktori(c)
        } catch (_: Exception) {
            emptySet()
        }
        return when {
            "EncryptedPackage" in nama -> TERKUNCI
            "WordDocument" in nama -> "doc"
            "Workbook" in nama || "Book" in nama -> "xls"
            "PowerPoint Document" in nama -> "ppt"
            "VisioDocument" in nama -> "vsd"
            "Quill" in nama -> "pub"
            ext.isNotEmpty() -> ext
            else -> "doc"
        }
    }

    private fun direktori(c: FileChannel): Set<String> {
        fun ambil(pos: Long, n: Int): ByteBuffer {
            val b = ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN)
            while (b.hasRemaining()) if (c.read(b, pos + b.position()) <= 0) break
            b.flip()
            return b
        }
        val h = ambil(0, 512)
        val s = 1 shl h.getShort(30).toInt()
        val fat = (0 until 109).map { h.getInt(76 + 4 * it) }.filter { it >= 0 }
        fun berikut(x: Int): Int {
            val f = fat.getOrNull(x / (s / 4)) ?: return -1
            return ambil((f + 1L) * s + 4L * (x % (s / 4)), 4).let { if (it.remaining() < 4) -1 else it.getInt(0) }
        }
        val hasil = HashSet<String>()
        var x = h.getInt(48)
        var n = 0
        while (x >= 0 && n++ < 64) {
            val d = ambil((x + 1L) * s, s)
            for (i in 0 until d.remaining() / 128) {
                val p = d.getShort(128 * i + 64).toInt()
                if (p in 4..64) hasil += String(d.array(), 128 * i, p - 2, Charsets.UTF_16LE).trim { it < ' ' }
            }
            x = berikut(x)
        }
        return hasil
    }

    private fun tulisan(d: ByteArray): Boolean {
        if (d.isEmpty()) return false
        if (d.size > 1 && (d[0] == 0xFF.toByte() && d[1] == 0xFE.toByte() || d[0] == 0xFE.toByte() && d[1] == 0xFF.toByte())) return true
        var aneh = 0
        for (b in d) {
            if (b.toInt() == 0) return false
            if (b in 1..8 || b in 14..26 || b in 28..31) aneh++
        }
        return aneh < d.size / 200 + 1
    }

    private fun dariMime(m: String) = when {
        m == "application/pdf" -> "pdf"
        m == "image/jpeg" -> "jpg"
        m.startsWith("image/") -> m.substringAfter('/').substringBefore('+').removePrefix("x-")
        m == "text/html" -> "html"
        m.startsWith("text/") -> "txt"
        m == "audio/mpeg" -> "mp3"
        m == "video/mp4" -> "mp4"
        else -> ""
    }

    /** Dokumen Office baru yang dikunci dengan sandi. */
    const val TERKUNCI = "terkunci"
}
