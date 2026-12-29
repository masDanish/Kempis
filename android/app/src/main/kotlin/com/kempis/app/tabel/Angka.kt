package com.kempis.app.tabel

/**
 * Menebak cara menulis angka di satu kolom. "1.250.000,50" dan "1,250,000.50" adalah angka yang sama,
 * sedangkan "1.240" bisa berarti dua hal. Kolom yang meragukan, nomor telepon, dan kode berawalan nol
 * dibiarkan sebagai teks supaya tidak ada isi yang berubah.
 */
class Angka {
    private var titik = 0
    private var koma = 0
    private var ragu = 0
    private var angka = 0
    private var isi = 0
    private var kode = false

    fun catat(s: String) {
        val t = s.trim()
        if (t.isEmpty()) return
        isi++
        val a = bersih(t)
        if (KODE.matches(a) || a.count(Char::isDigit) > 15) kode = true
        when {
            BULAT.matches(a) -> angka++
            RIBUAN_TITIK.matches(a) || DESIMAL_KOMA.matches(a) && !RAGU_KOMA.matches(a) -> { angka++; koma++ }
            RIBUAN_KOMA.matches(a) || DESIMAL_TITIK.matches(a) && !RAGU_TITIK.matches(a) -> { angka++; titik++ }
            RAGU_TITIK.matches(a) || RAGU_KOMA.matches(a) -> { angka++; ragu++ }
        }
    }

    /** Digabung dengan kolom lain: dokumen yang sama biasanya memakai satu cara menulis angka. */
    fun gaya(lain: Collection<Angka> = emptyList()): Char {
        val k = koma + lain.sumOf { it.koma }
        val t = titik + lain.sumOf { it.titik }
        return when {
            koma > 0 && titik > 0 || kode -> '-'
            koma > 0 -> ','
            titik > 0 -> '.'
            ragu == 0 -> '.'
            k > 0 && t == 0 -> ','
            t > 0 && k == 0 -> '.'
            else -> '-'
        }
    }

    companion object {
        private val KODE = Regex("[+]?0\\d+")
        private val BULAT = Regex("-?\\d{1,15}")
        private val RIBUAN_TITIK = Regex("-?\\d{1,3}(\\.\\d{3}){2,}(,\\d+)?|-?\\d{1,3}(\\.\\d{3})+,\\d+")
        private val RIBUAN_KOMA = Regex("-?\\d{1,3}(,\\d{3}){2,}(\\.\\d+)?|-?\\d{1,3}(,\\d{3})+\\.\\d+")
        private val DESIMAL_KOMA = Regex("-?\\d+,\\d+")
        private val DESIMAL_TITIK = Regex("-?\\d+\\.\\d+")
        private val RAGU_TITIK = Regex("-?[1-9]\\d{0,2}\\.\\d{3}")
        private val RAGU_KOMA = Regex("-?[1-9]\\d{0,2},\\d{3}")

        private fun bersih(s: String) = s.replace("\u2212", "-").replace("\u00A0", "")

        /** Nilai angka untuk ditulis ke sel, atau null bila harus tetap teks. */
        fun nilai(s: String, gaya: Char): String? {
            val a = bersih(s.trim())
            if (a.isEmpty() || KODE.matches(a) || a.count(Char::isDigit) > 15) return null
            if (BULAT.matches(a)) return a
            val r = when (gaya) {
                '.' -> if (DESIMAL_TITIK.matches(a) || RIBUAN_KOMA.matches(a) || RAGU_KOMA.matches(a)) a.replace(",", "") else null
                ',' -> if (DESIMAL_KOMA.matches(a) || RIBUAN_TITIK.matches(a) || RAGU_TITIK.matches(a)) a.replace(".", "").replace(',', '.') else null
                else -> null
            }
            return r?.takeIf { it.toDoubleOrNull() != null }
        }
    }
}
