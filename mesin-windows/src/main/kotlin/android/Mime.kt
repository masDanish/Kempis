package android.webkit

class MimeTypeMap private constructor() {
    private val isi = mapOf(
        "application/pdf" to "pdf", "application/zip" to "zip", "application/x-7z-compressed" to "7z", "application/vnd.rar" to "rar", "application/x-rar-compressed" to "rar",
        "application/gzip" to "gz", "application/json" to "json", "application/xml" to "xml", "text/xml" to "xml", "text/plain" to "txt", "text/csv" to "csv", "text/calendar" to "ics",
        "application/msword" to "doc", "application/vnd.ms-excel" to "xls", "application/vnd.ms-powerpoint" to "ppt", "application/epub+zip" to "epub", "application/rtf" to "rtf",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to "docx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" to "xlsx",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation" to "pptx", "application/vnd.oasis.opendocument.text" to "odt",
        "application/vnd.oasis.opendocument.spreadsheet" to "ods", "application/vnd.oasis.opendocument.presentation" to "odp", "application/vnd.android.package-archive" to "apk",
        "application/x-msdownload" to "exe", "application/x-msi" to "msi", "application/x-iso9660-image" to "iso",
        "image/jpeg" to "jpg", "image/png" to "png", "image/gif" to "gif", "image/webp" to "webp", "image/avif" to "avif", "image/heic" to "heic", "image/svg+xml" to "svg", "image/bmp" to "bmp", "image/tiff" to "tiff",
        "video/mp4" to "mp4", "video/webm" to "webm", "video/quicktime" to "mov", "video/x-matroska" to "mkv", "video/x-msvideo" to "avi", "video/mpeg" to "mpg", "video/3gpp" to "3gp",
        "audio/mpeg" to "mp3", "audio/mp4" to "m4a", "audio/aac" to "aac", "audio/ogg" to "ogg", "audio/wav" to "wav", "audio/x-wav" to "wav", "audio/flac" to "flac", "audio/opus" to "opus",
    )

    fun getExtensionFromMimeType(m: String?): String? = isi[m]
    fun getMimeTypeFromExtension(e: String?): String? = isi.entries.firstOrNull { it.value == e }?.key

    companion object {
        private val satu = MimeTypeMap()
        fun getSingleton() = satu
    }
}
