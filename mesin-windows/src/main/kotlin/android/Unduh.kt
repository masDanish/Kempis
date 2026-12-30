package com.yausername.youtubedl_android

import com.kempis.app.Program
import com.kempis.app.Ytdlp
import java.util.concurrent.ConcurrentHashMap

class YoutubeDLException(p: String) : Exception(p)

class YoutubeDLRequest(val url: String) {
    val arg = ArrayList<String>()
    fun addOption(n: String) { arg += n }
    fun addOption(n: String, v: String) { arg += n; arg += v }
    fun addOption(n: String, v: Number) { arg += n; arg += v.toString() }
}

/** Menjalankan yt-dlp sebagai program terpisah. */
class YoutubeDL private constructor() {
    class CanceledException : Exception()

    private val jalan = ConcurrentHashMap<String, Process>()
    private val henti = ConcurrentHashMap.newKeySet<String>()

    fun destroyProcessById(id: String): Boolean {
        henti += id
        return jalan[id]?.let { Program.hentikan(it); true } ?: false
    }

    fun execute(r: YoutubeDLRequest, id: String, @Suppress("UNUSED_PARAMETER") gabung: Boolean, kabar: (Float, Long, String) -> Unit) {
        henti -= id
        val p = Ytdlp.mulai(r.arg + "--" + r.url)
        jalan[id] = p
        try {
            p.outputStream.close()
            p.inputStream.bufferedReader().forEachLine { kabar(0f, 0, it) }
            val k = p.waitFor()
            if (id in henti) throw CanceledException()
            if (k != 0) throw YoutubeDLException("yt-dlp berhenti dengan kode $k")
        } catch (e: java.io.IOException) {
            if (id in henti) throw CanceledException()
            throw YoutubeDLException(e.message ?: "yt-dlp")
        } finally {
            jalan -= id
            Program.hentikan(p)
        }
    }

    companion object {
        private val satu = YoutubeDL()
        fun getInstance() = satu
    }
}
