package android.media

import java.io.Closeable

/** Disebut oleh ExifInterface untuk membaca HEIC. Di sini data fotonya memang tidak dibaca. */
abstract class MediaDataSource : Closeable {
    abstract fun readAt(posisi: Long, b: ByteArray, geser: Int, n: Int): Int
    abstract fun getSize(): Long
}

class MediaMetadataRetriever {
    fun setDataSource(s: MediaDataSource) { throw IllegalArgumentException("tidak didukung") }
    fun extractMetadata(k: Int): String? = null
    fun release() {}
}
