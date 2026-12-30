package com.kempis.app

import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Letak program luar yang dibawa aplikasi, dan cara menjalankannya. */
object Program {
    val alat = File(System.getProperty("kempis.alat") ?: "alat").absoluteFile
    val kantor get() = File(alat, "kantor")
    /** Data milik pengguna: setelan, yt-dlp yang sudah diperbarui, dan profil LibreOffice. */
    val data = File(System.getProperty("kempis.data") ?: (System.getenv("LOCALAPPDATA") + "\\Kempis")).absoluteFile.apply { mkdirs() }
    val sementara = File(data, "sementara")

    fun mulai(program: String, arg: List<String>, gabung: Boolean): Process {
        val b = ProcessBuilder(listOf(File(alat, "ffmpeg/$program.exe").path) + arg)
        if (gabung) b.redirectErrorStream(true) else b.redirectError(ProcessBuilder.Redirect.DISCARD)
        return cepat(b.start())!!
    }

    /** Pekerjaan kecil tanpa laporan kemajuan, seperti mengurai atau menyimpan satu gambar. */
    fun ffmpeg(arg: List<String>) {
        val p = mulai("ffmpeg", listOf("-hide_banner", "-nostdin", "-y", "-loglevel", "error") + arg, true)
        try {
            p.outputStream.close()
            val t = p.inputStream.bufferedReader().readText()
            if (p.waitFor() != 0) throw IOException("ffmpeg: ${t.takeLast(600)}")
        } finally {
            hentikan(p)
        }
    }

    private interface Kernel : com.sun.jna.Library {
        fun GetCurrentProcess(): com.sun.jna.Pointer
        fun OpenProcess(hak: Int, waris: Boolean, id: Int): com.sun.jna.Pointer?
        fun CloseHandle(h: com.sun.jna.Pointer): Boolean
        fun SetProcessInformation(h: com.sun.jna.Pointer, kelas: Int, isi: IntArray, n: Int): Boolean
    }

    private val kernel by lazy { com.sun.jna.Native.load("kernel32", Kernel::class.java) }

    /** Windows memperlambat program tanpa jendela demi hemat daya, padahal hasilnya sedang ditunggu pengguna. */
    fun cepat(p: Process? = null): Process? {
        try {
            val h = if (p == null) kernel.GetCurrentProcess() else kernel.OpenProcess(0x0200, false, p.pid().toInt()) ?: return p
            kernel.SetProcessInformation(h, 4, intArrayOf(1, 1, 0), 12)
            if (p != null) kernel.CloseHandle(h)
        } catch (e: Throwable) {
            android.util.Log.w("Kempis", "Mode hemat daya tidak bisa dimatikan", e)
        }
        return p
    }

    /** Beserta program lain yang dijalankannya. */
    fun hentikan(p: Process) {
        p.descendants().forEach { it.destroyForcibly() }
        p.destroyForcibly()
        p.waitFor(3, TimeUnit.SECONDS)
    }
}
