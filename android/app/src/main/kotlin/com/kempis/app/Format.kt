package com.kempis.app

/** Daftar format yang bisa dibaca dan tujuan ubah format untuk masing-masing. */
object Format {
    val TULISAN = setOf("doc", "docx", "docm", "dot", "dotx", "dotm", "odt", "ott", "fodt", "rtf", "html", "htm", "xhtml", "xht", "md", "markdown", "epub", "fb2")
    val POLOS = setOf(
        "txt", "log", "ini", "cfg", "conf", "yaml", "yml", "toml", "properties", "sql", "java", "kt", "py", "js", "css", "c", "cpp", "h", "cs", "php", "rb", "go", "rs", "sh", "bat", "ps1", "tex", "xml", "ics", "vcf",
    )
    val TABEL = setOf("xls", "xlsx", "xlsm", "xlsb", "xlt", "xltx", "xltm", "ods", "ots", "fods")
    val DATA = setOf("csv", "tsv", "tab", "json")
    val SALINDIA = setOf("ppt", "pptx", "pptm", "pps", "ppsx", "ppsm", "pot", "potx", "potm", "odp", "otp", "fodp")
    val LUKISAN = setOf("odg", "otg", "fodg", "vsd", "vsdx", "wmf", "emf", "pub")
    val GAMBAR = setOf(
        "jpg", "jpeg", "jfif", "jpe", "png", "webp", "heic", "heif", "hif", "avif", "bmp", "gif", "ico", "svg", "tif", "tiff", "dng", "cr2", "nef", "arw", "orf", "rw2", "raf", "pef", "srw", "nrw",
        "psd", "tga", "jp2", "qoi", "dds", "pcx", "ppm", "pgm", "pbm", "pnm", "exr", "hdr",
    )
    val VIDEO = setOf(
        "mp4", "m4v", "mov", "qt", "mkv", "mk3d", "webm", "3gp", "3g2", "3gpp", "avi", "ts", "mts", "m2ts", "m2t", "flv", "f4v", "wmv", "asf", "mpg", "mpeg", "mpe", "m2v", "vob", "ogv", "rm", "rmvb", "divx", "mxf",
    )
    val AUDIO = setOf(
        "mp3", "wav", "wave", "flac", "m4a", "m4b", "m4p", "m4r", "aac", "ogg", "oga", "opus", "amr", "wma", "aiff", "aif", "aifc", "ac3", "eac3", "dts", "mp2", "mpga", "mka", "caf", "ape", "wv", "au", "spx", "tta", "awb",
    )
    val SUBTITEL = setOf("srt", "vtt", "ass", "ssa", "sbv", "lrc", "smi", "sub", "ttml", "dfxp")
    val ARSIP = setOf("zip", "zipx", "7z", "rar", "tar", "tgz", "gz", "tbz", "tbz2", "bz2", "txz", "xz", "tzst", "zst", "cab", "iso", "cbz", "cbr", "cb7", "cbt", "jar", "lzh", "lha", "xar", "cpio", "deb", "rpm")
    /** Dokumen modern: paket ZIP yang foto di dalamnya bisa dikompres. */
    val PAKET = setOf("docx", "docm", "dotx", "dotm", "pptx", "pptm", "ppsx", "ppsm", "potx", "xlsx", "xlsm", "xltx", "odt", "ods", "odp", "odg", "epub")

    private val T_TULISAN = listOf("pdf", "docx", "doc", "odt", "rtf", "txt", "html", "epub", "md", "jpg", "png")
    private val T_TABEL = listOf("pdf", "xlsx", "xls", "ods", "csv", "docx", "html", "json", "jpg", "png")
    private val T_SALINDIA = listOf("pdf", "pptx", "ppt", "odp", "docx", "jpg", "png", "txt")
    private val T_PDF = listOf("docx", "doc", "odt", "rtf", "txt", "html", "epub", "md", "xlsx", "csv", "pptx", "jpg", "png")
    private val T_GAMBAR = listOf("jpg", "png", "pdf", "webp", "avif", "gif", "bmp", "tiff", "ico", "docx")
    private val T_AUDIO = listOf("mp3", "m4a", "wav", "flac", "ogg", "opus", "aac", "wma", "aiff", "amr", "m4r")
    private val T_VIDEO = listOf("mp4", "mkv", "mov", "webm", "avi", "3gp", "wmv", "flv", "mpg", "gif", "mp3", "m4a", "wav", "flac", "ogg", "opus")
    private val T_SUBTITEL = listOf("srt", "vtt", "ass", "txt")
    private val T_ARSIP = listOf("zip", "7z", "tgz")

    /** Nama lain untuk format yang sama, supaya tidak ditawari mengubah JPEG ke JPG. */
    private val SAMA = mapOf(
        "jpeg" to "jpg", "jfif" to "jpg", "jpe" to "jpg", "tif" to "tiff", "htm" to "html", "xhtml" to "html", "xht" to "html", "markdown" to "md",
        "aif" to "aiff", "aifc" to "aiff", "oga" to "ogg", "wave" to "wav", "3gpp" to "3gp", "mpeg" to "mpg", "mpe" to "mpg", "ssa" to "ass", "tab" to "tsv", "qt" to "mov", "zipx" to "zip", "mpga" to "mp3",
    )

    fun tujuan(ext: String): List<String> {
        val e = SAMA[ext] ?: ext
        val semua = when (ext) {
            "pdf" -> T_PDF
            "json" -> listOf("xlsx", "csv", "txt", "pdf")
            "cbz", "cbr", "cb7", "cbt" -> listOf("pdf") + T_ARSIP
            in TULISAN, in POLOS -> T_TULISAN
            in TABEL, in DATA -> T_TABEL
            in SALINDIA -> T_SALINDIA
            in LUKISAN -> listOf("pdf", "png", "jpg", "svg", "odg")
            "gif", "webp" -> T_GAMBAR.take(3) + "mp4" + T_GAMBAR.drop(3)
            in GAMBAR -> T_GAMBAR
            in VIDEO -> T_VIDEO
            in AUDIO -> T_AUDIO
            in SUBTITEL -> T_SUBTITEL
            in ARSIP -> T_ARSIP
            else -> emptyList()
        }
        return semua.filter { it != e }
    }

    /** Tujuan yang paling sering dicari orang, dipakai sebagai pilihan awal. */
    fun bawaan(ext: String): String {
        val t = tujuan(ext)
        val duga = when (ext) {
            "pdf" -> "docx"
            "csv", "tsv", "tab", "json" -> "xlsx"
            "mp4" -> "mp3"
            "gif" -> "mp4"
            in GAMBAR -> if (SAMA[ext] == "jpg" || ext == "jpg") "png" else "jpg"
            "mp3" -> "m4a"
            else -> t.firstOrNull()
        }
        return duga?.takeIf { it in t } ?: t.firstOrNull() ?: ""
    }

    fun jenis(ext: String): Jenis = when (ext) {
        "pdf" -> Jenis.PDF
        in GAMBAR -> Jenis.GAMBAR
        in VIDEO -> Jenis.VIDEO
        in AUDIO -> Jenis.AUDIO
        in TABEL, in DATA -> Jenis.TABEL
        in SALINDIA -> Jenis.SALINDIA
        in TULISAN, in LUKISAN, Kenali.TERKUNCI -> Jenis.DOKUMEN
        in POLOS, in SUBTITEL -> Jenis.TEKS
        in ARSIP -> Jenis.ARSIP
        else -> Jenis.LAIN
    }

    /** Peta lengkap untuk tampilan: format asal ke daftar tujuannya. */
    fun semua(): Map<String, List<String>> =
        (setOf("pdf") + TULISAN + POLOS + TABEL + DATA + SALINDIA + LUKISAN + GAMBAR + VIDEO + AUDIO + SUBTITEL + ARSIP)
            .associateWith(::tujuan)
}
