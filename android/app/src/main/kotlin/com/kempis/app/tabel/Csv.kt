package com.kempis.app.tabel

import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.PushbackInputStream
import java.io.Writer
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** Pembaca CSV yang mengenali sendiri pengodean huruf dan tanda pemisahnya. */
object Csv {
    /** Teks yang bukan UTF-8 hampir selalu berasal dari Windows. */
    fun pengodean(kepala: ByteArray, terpotong: Boolean): Charset {
        fun b(i: Int) = kepala.getOrElse(i) { 0 }.toInt() and 0xFF
        if (b(0) == 0xFF && b(1) == 0xFE) return Charsets.UTF_16LE
        if (b(0) == 0xFE && b(1) == 0xFF) return Charsets.UTF_16BE
        val nolGanjil = (1 until kepala.size step 2).count { kepala[it].toInt() == 0 }
        if (kepala.size > 20 && nolGanjil > kepala.size / 5) return Charsets.UTF_16LE
        val d = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
        // Potongan pertama bisa berhenti di tengah satu huruf, jadi ujungnya tidak ikut diperiksa.
        var n = kepala.size
        if (terpotong) while (n > 0 && kepala.size - n < 4 && kepala[n - 1].toInt() < 0) n--
        return try {
            d.decode(ByteBuffer.wrap(kepala, 0, n))
            Charsets.UTF_8
        } catch (_: java.nio.charset.CharacterCodingException) {
            Charset.forName("windows-1252")
        }
    }

    fun teks(asal: InputStream): BufferedReader {
        val p = PushbackInputStream(asal, 1 shl 16)
        val kepala = ByteArray(1 shl 16)
        var n = 0
        while (n < kepala.size) {
            val r = p.read(kepala, n, kepala.size - n)
            if (r < 0) break
            n += r
        }
        val c = pengodean(kepala.copyOf(n), n == kepala.size)
        p.unread(kepala, 0, n)
        val b = BufferedReader(InputStreamReader(p, c), 1 shl 16)
        b.mark(1)
        if (b.read() != 0xFEFF) b.reset()
        return b
    }

    /** Pemisah yang menghasilkan jumlah kolom paling seragam di baris-baris awal. */
    fun pemisah(contoh: String): Char {
        val calon = listOf('\t', ';', ',', '|')
        return calon.maxByOrNull { p ->
            val n = ArrayList<Int>()
            baca(contoh.reader().buffered(), p) { n += it.size; n.size < 60 }
            // Baris terakhir contoh bisa terpotong.
            if (n.size > 2) n.removeAt(n.lastIndex)
            val lazim = n.groupingBy { it }.eachCount().filterKeys { it > 1 }.maxByOrNull { it.value }
            if (lazim == null) 0.0 else lazim.value.toDouble() / n.size * (1 + 0.02 * minOf(lazim.key, 20))
        } ?: ','
    }

    /** Baca baris demi baris. Berhenti bila [terima] mengembalikan false. */
    fun baca(r: BufferedReader, pemisah: Char, terima: (List<String>) -> Boolean) {
        var baris = ArrayList<String>()
        val sel = StringBuilder()
        var kutip = false
        var pernahKutip = false
        var ada = false
        while (true) {
            val x = r.read()
            if (x < 0) break
            val c = x.toChar()
            ada = true
            when {
                kutip -> if (c == '"') {
                    r.mark(1)
                    if (r.read() == '"'.code) sel.append('"') else { r.reset(); kutip = false }
                } else if (c != '\r') sel.append(c)
                c == '"' && sel.isBlank() && !pernahKutip -> { sel.clear(); kutip = true; pernahKutip = true }
                c == pemisah -> { baris.add(sel.toString()); sel.clear(); pernahKutip = false }
                c == '\r' -> {}
                c == '\n' -> {
                    baris.add(sel.toString())
                    sel.clear()
                    pernahKutip = false
                    if (!terima(baris)) return
                    baris = ArrayList()
                    ada = false
                }
                else -> sel.append(c)
            }
        }
        if (ada) {
            baris.add(sel.toString())
            terima(baris)
        }
    }

    fun tulis(w: Writer, b: List<String>, pemisah: Char = ',') {
        for ((i, s) in b.withIndex()) {
            if (i > 0) w.write(pemisah.code)
            if (s.any { it == pemisah || it == '"' || it == '\n' || it == '\r' } || s.startsWith(' ') || s.endsWith(' ')) {
                w.write("\"" + s.replace("\"", "\"\"") + "\"")
            } else w.write(s)
        }
        w.write("\r\n")
    }
}
