package android.content

import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.InputStream

class ContentResolver {
    fun openInputStream(u: Uri): InputStream? = File(u.path).inputStream()
    fun openFileDescriptor(u: Uri, @Suppress("UNUSED_PARAMETER") mode: String): ParcelFileDescriptor? = ParcelFileDescriptor.open(File(u.path), 0)
}

class Context {
    val contentResolver = ContentResolver()
    val cacheDir: File get() = File(System.getProperty("java.io.tmpdir"))
}
