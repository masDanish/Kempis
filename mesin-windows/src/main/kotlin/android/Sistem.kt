// Pengganti kecil untuk bagian Android yang dipakai kode bersama.
package android.os

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

object Build {
    object VERSION { @JvmField val SDK_INT = 36 }
}

object SystemClock {
    fun uptimeMillis() = System.nanoTime() / 1_000_000
    fun elapsedRealtime() = uptimeMillis()
}

class Looper private constructor() {
    companion object {
        private val utama = Looper()
        fun getMainLooper() = utama
    }
}

/** Satu thread yang mengurus daftar pekerjaan, seperti thread utama di Android. */
class Handler(@Suppress("UNUSED_PARAMETER") l: Looper) {
    private val e = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "utama").apply { isDaemon = true } }
    private val tunda = HashMap<Runnable, ScheduledFuture<*>>()

    fun post(r: Runnable) { e.execute(aman(r)) }

    @Synchronized
    fun postAtTime(r: Runnable, kapan: Long) {
        tunda[r] = e.schedule(aman(r), maxOf(0, kapan - SystemClock.uptimeMillis()), TimeUnit.MILLISECONDS)
    }

    @Synchronized
    fun removeCallbacks(r: Runnable) { tunda.remove(r)?.cancel(false) }

    private fun aman(r: Runnable) = Runnable { try { r.run() } catch (x: Throwable) { android.util.Log.w("Kempis", "Thread utama", x) } }
}

class ParcelFileDescriptor private constructor(private val f: RandomAccessFile, val berkas: File) : Closeable {
    val fileDescriptor: java.io.FileDescriptor get() = f.fd
    val statSize get() = f.length()
    override fun close() = f.close()

    companion object {
        const val MODE_READ_ONLY = 0
        fun open(f: File, @Suppress("UNUSED_PARAMETER") mode: Int) = ParcelFileDescriptor(RandomAccessFile(f, "r"), f)
    }
}
