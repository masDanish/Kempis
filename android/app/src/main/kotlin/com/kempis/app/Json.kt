package com.kempis.app

import android.util.JsonReader
import android.util.JsonToken
import com.kempis.app.tabel.Csv
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.io.Writer

/** Pertukaran antara tabel dan JSON. */
object Json {
    /** Baris pertama CSV menjadi nama kunci. */
    fun dariCsv(f: File, w: Writer) {
        val p = f.inputStream().use { i ->
            val c = CharArray(60_000)
            val n = Csv.teks(i).read(c)
            Csv.pemisah(String(c, 0, maxOf(0, n)))
        }
        var kunci: List<String>? = null
        var pertama = true
        w.write("[")
        f.inputStream().use { i ->
            Csv.teks(i).use { r ->
                Csv.baca(r, p) { b ->
                    val k = kunci
                    if (k == null) {
                        val dipakai = HashSet<String>()
                        kunci = b.mapIndexed { n, s ->
                            var x = s.trim().ifEmpty { "kolom${n + 1}" }
                            while (!dipakai.add(x)) x += "_"
                            x
                        }
                    } else if (b.any { it.isNotEmpty() }) {
                        w.write(if (pertama) "\n  {" else ",\n  {")
                        pertama = false
                        for ((n, s) in b.withIndex()) {
                            if (n > 0) w.write(", ")
                            w.write(JSONObject.quote(k.getOrElse(n) { "kolom${n + 1}" }) + ": " + nilai(s))
                        }
                        w.write("}")
                    }
                    true
                }
            }
        }
        w.write("\n]")
    }

    private val ANGKA = Regex("-?(0|[1-9]\\d{0,14})(\\.\\d+)?")

    private fun nilai(s: String): String {
        val t = s.trim()
        return when {
            t.isEmpty() -> "null"
            ANGKA.matches(t) -> t
            t == "true" || t == "false" || t == "TRUE" || t == "FALSE" -> t.lowercase()
            else -> JSONObject.quote(s)
        }
    }

    /** Daftar objek menjadi tabel; objek di dalam objek diratakan menjadi "alamat.kota". */
    fun keCsv(f: File, o: OutputStream) {
        val kolom = LinkedHashMap<String, Int>()
        val baris = ArrayList<Map<String, String>>()
        try {
            f.inputStream().use { i ->
                val r = JsonReader(Csv.teks(i)).apply { isLenient = true }
                val akar = nilai(r)
                val daftar = when (akar) {
                    is List<*> -> akar
                    // Banyak layanan membungkus daftarnya di dalam satu objek.
                    is Map<*, *> -> akar.values.filterIsInstance<List<*>>().filter { l -> l.any { it is Map<*, *> } }.maxByOrNull { it.size } ?: listOf(akar)
                    else -> listOf(akar)
                }
                for (x in daftar) baris += LinkedHashMap<String, String>().also { rata(x, "", it) }
            }
        } catch (e: IOException) {
            throw Galat(kata("Isi JSON ini tidak lengkap atau salah tulis.", "This JSON is incomplete or has a syntax error."), e)
        } catch (e: IllegalStateException) {
            throw Galat(kata("Isi JSON ini tidak lengkap atau salah tulis.", "This JSON is incomplete or has a syntax error."), e)
        }
        if (baris.isEmpty()) throw Galat(kata("JSON ini tidak berisi data.", "This JSON has no data in it."))
        for (b in baris) for (k in b.keys) kolom.putIfAbsent(k, kolom.size)
        val w = o.bufferedWriter()
        w.write("\uFEFF")
        Csv.tulis(w, kolom.keys.map { it.ifEmpty { "nilai" } })
        for (b in baris) Csv.tulis(w, kolom.keys.map { b[it].orEmpty() })
        w.flush()
    }

    private fun nilai(r: JsonReader): Any? = when (r.peek()) {
        JsonToken.BEGIN_ARRAY -> {
            val l = ArrayList<Any?>()
            r.beginArray()
            while (r.hasNext()) l += nilai(r)
            r.endArray()
            l
        }
        JsonToken.BEGIN_OBJECT -> {
            val m = LinkedHashMap<String, Any?>()
            r.beginObject()
            while (r.hasNext()) { val k = r.nextName(); m[k] = nilai(r) }
            r.endObject()
            m
        }
        JsonToken.BOOLEAN -> r.nextBoolean().toString()
        JsonToken.NULL -> { r.nextNull(); null }
        else -> r.nextString()
    }

    private fun rata(x: Any?, awalan: String, ke: MutableMap<String, String>) {
        when (x) {
            is Map<*, *> -> for ((k, v) in x) rata(v, if (awalan.isEmpty()) "$k" else "$awalan.$k", ke)
            is List<*> -> if (x.none { it is Map<*, *> || it is List<*> }) ke[awalan] = x.joinToString("; ") { it?.toString().orEmpty() }
            else x.forEachIndexed { i, v -> rata(v, "$awalan.${i + 1}".trimStart('.'), ke) }
            null -> ke[awalan] = ""
            else -> ke[awalan] = x.toString()
        }
    }
}
