package android.system

import java.io.FileDescriptor

class ErrnoException(@JvmField val errno: Int, pesan: String) : Exception(pesan)

object OsConstants {
    @JvmField val ENOSPC = 28
    @JvmField val SEEK_SET = 0
    @JvmField val SEEK_CUR = 1
}

/** Hanya dipakai ExifInterface untuk mencoba cara cepat; bila ditolak, ia memakai cara biasa. */
object Os {
    @JvmStatic fun lseek(fd: FileDescriptor, geser: Long, cara: Int): Long = throw ErrnoException(29, "lseek")
    @JvmStatic fun dup(fd: FileDescriptor): FileDescriptor = throw ErrnoException(9, "dup")
    @JvmStatic fun close(fd: FileDescriptor) {}
    @JvmStatic fun setenv(k: String, v: String, timpa: Boolean) {}
}
