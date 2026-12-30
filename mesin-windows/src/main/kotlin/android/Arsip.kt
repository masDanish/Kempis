package me.zhanghai.android.libarchive

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.WString
import java.nio.ByteBuffer

/** libarchive bawaan Windows, pustaka yang sama dengan yang dipakai aplikasi Android. */
private interface Pustaka : Library {
    fun archive_read_new(): Pointer
    fun archive_read_support_filter_all(a: Pointer): Int
    fun archive_read_support_format_all(a: Pointer): Int
    fun archive_read_support_format_raw(a: Pointer): Int
    fun archive_read_open_filename_w(a: Pointer, f: WString, n: Long): Int
    fun archive_read_free(a: Pointer): Int
    fun archive_read_next_header(a: Pointer, e: com.sun.jna.ptr.PointerByReference): Int
    fun archive_read_data(a: Pointer, b: ByteBuffer, n: Long): Long
    fun archive_format(a: Pointer): Int
    fun archive_filter_bytes(a: Pointer, n: Int): Long
    fun archive_error_string(a: Pointer): String?
    fun archive_write_new(): Pointer
    fun archive_write_set_format_zip(a: Pointer): Int
    fun archive_write_set_format_7zip(a: Pointer): Int
    fun archive_write_set_format_pax_restricted(a: Pointer): Int
    fun archive_write_set_options(a: Pointer, o: String): Int
    fun archive_write_add_filter_gzip(a: Pointer): Int
    fun archive_write_open_filename_w(a: Pointer, f: WString): Int
    fun archive_write_header(a: Pointer, e: Pointer): Int
    fun archive_write_data(a: Pointer, b: ByteBuffer, n: Long): Long
    fun archive_write_close(a: Pointer): Int
    fun archive_write_free(a: Pointer): Int
    fun archive_entry_new2(a: Pointer): Pointer
    fun archive_entry_free(e: Pointer)
    fun archive_entry_pathname(e: Pointer): Pointer?
    fun archive_entry_pathname_w(e: Pointer): WString?
    fun archive_entry_copy_pathname_w(e: Pointer, n: WString)
    fun archive_entry_filetype(e: Pointer): Short
    fun archive_entry_set_filetype(e: Pointer, t: Int)
    fun archive_entry_set_perm(e: Pointer, p: Short)
    fun archive_entry_mtime_is_set(e: Pointer): Int
    fun archive_entry_mtime(e: Pointer): Long
    fun archive_entry_set_mtime(e: Pointer, t: Long, n: com.sun.jna.NativeLong)
    fun archive_entry_size_is_set(e: Pointer): Int
    fun archive_entry_size(e: Pointer): Long
    fun archive_entry_set_size(e: Pointer, n: Long)
}

private val L: Pustaka by lazy { Native.load("archiveint", Pustaka::class.java) }
private fun p(a: Long) = Pointer(a)
private fun Pointer.l() = Pointer.nativeValue(this)

class ArchiveException(val code: Int, pesan: String?) : Exception(pesan)

object Archive {
    const val FORMAT_RAW = 0x90000

    /** -10 ke bawah gagal; -20 hanya peringatan. */
    private fun cek(a: Long, k: Int) { if (k < -20) throw ArchiveException(k, L.archive_error_string(p(a))) }

    fun readNew() = L.archive_read_new().l()
    fun writeNew() = L.archive_write_new().l()
    fun setCharset(a: Long, @Suppress("UNUSED_PARAMETER") c: ByteArray) {}
    fun readSupportFilterAll(a: Long) = cek(a, L.archive_read_support_filter_all(p(a)))
    fun readSupportFormatAll(a: Long) = cek(a, L.archive_read_support_format_all(p(a)))
    fun readSupportFormatRaw(a: Long) = cek(a, L.archive_read_support_format_raw(p(a)))
    fun readOpenFileName(a: Long, f: ByteArray, n: Long) = cek(a, L.archive_read_open_filename_w(p(a), WString(String(f)), n))
    fun readFree(a: Long) { L.archive_read_free(p(a)) }

    fun readNextHeader(a: Long): Long {
        val r = com.sun.jna.ptr.PointerByReference()
        val k = L.archive_read_next_header(p(a), r)
        if (k == 1) return 0
        cek(a, k)
        return r.value.l()
    }

    fun readData(a: Long, b: ByteBuffer) {
        val n = L.archive_read_data(p(a), b.slice(), b.remaining().toLong())
        if (n < 0) throw ArchiveException(n.toInt(), L.archive_error_string(p(a)))
        b.position(b.position() + n.toInt())
    }

    fun format(a: Long) = L.archive_format(p(a))
    fun filterBytes(a: Long, n: Int) = L.archive_filter_bytes(p(a), n)
    fun writeSetFormatZip(a: Long) {
        cek(a, L.archive_write_set_format_zip(p(a)))
        L.archive_write_set_options(p(a), "zip:hdrcharset=UTF-8")
    }
    fun writeSetFormat7zip(a: Long) = cek(a, L.archive_write_set_format_7zip(p(a)))
    fun writeSetFormatPaxRestricted(a: Long) = cek(a, L.archive_write_set_format_pax_restricted(p(a)))
    fun writeAddFilterGzip(a: Long) = cek(a, L.archive_write_add_filter_gzip(p(a)))
    fun writeOpenFileName(a: Long, f: ByteArray) = cek(a, L.archive_write_open_filename_w(p(a), WString(String(f))))
    fun writeHeader(a: Long, e: Long) = cek(a, L.archive_write_header(p(a), p(e)))

    fun writeData(a: Long, b: ByteBuffer) {
        val n = L.archive_write_data(p(a), b.slice(), b.remaining().toLong())
        if (n <= 0) throw ArchiveException(n.toInt(), L.archive_error_string(p(a)))
        b.position(b.position() + n.toInt())
    }

    fun writeClose(a: Long) = cek(a, L.archive_write_close(p(a)))
    fun writeFree(a: Long) { L.archive_write_free(p(a)) }
}

object ArchiveEntry {
    const val AE_IFDIR = 0x4000
    const val AE_IFREG = 0x8000

    fun new2(a: Long) = L.archive_entry_new2(p(a)).l()
    fun free(e: Long) = L.archive_entry_free(p(e))
    /** Selalu UTF-8, bila Windows bisa menerjemahkan namanya. */
    fun pathname(e: Long): ByteArray? = L.archive_entry_pathname_w(p(e))?.toString()?.toByteArray() ?: L.archive_entry_pathname(p(e))?.let { q -> q.getByteArray(0, q.indexOf(0, 0).toInt()) }
    fun setPathname(e: Long, n: ByteArray) = L.archive_entry_copy_pathname_w(p(e), WString(String(n)))
    fun filetype(e: Long) = L.archive_entry_filetype(p(e)).toInt() and 0xFFFF
    fun setFiletype(e: Long, t: Int) = L.archive_entry_set_filetype(p(e), t)
    fun setPerm(e: Long, t: Int) = L.archive_entry_set_perm(p(e), t.toShort())
    fun mtimeIsSet(e: Long) = L.archive_entry_mtime_is_set(p(e)) != 0
    fun mtime(e: Long) = L.archive_entry_mtime(p(e))
    fun setMtime(e: Long, t: Long, @Suppress("UNUSED_PARAMETER") n: Int) = L.archive_entry_set_mtime(p(e), t, com.sun.jna.NativeLong(0))
    fun sizeIsSet(e: Long) = L.archive_entry_size_is_set(p(e)) != 0
    fun size(e: Long) = L.archive_entry_size(p(e))
    fun setSize(e: Long, n: Long) = L.archive_entry_set_size(p(e), n)
}
