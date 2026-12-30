package com.kempis.app

import android.content.Context
import android.content.res.Resources

/** Pilihan bahasa yang bertahan setelah aplikasi ditutup. Kosong berarti mengikuti bahasa HP. */
object Pilihan {
    private fun simpanan(c: Context) = c.getSharedPreferences("setelan", Context.MODE_PRIVATE)

    /** Mengembalikan "id", "en", atau kosong. */
    fun muat(c: Context): String {
        val p = simpanan(c).getString("bahasa", "").orEmpty()
        // Android memakai kode lama "in" untuk bahasa Indonesia di sebagian versinya.
        Bahasa.inggris = p.ifEmpty { Resources.getSystem().configuration.locales[0].language } !in setOf("id", "in")
        Pemberitahuan.siapkan(c)
        return p
    }

    fun simpan(c: Context, pilihan: String) = simpanan(c).edit().putString("bahasa", pilihan).apply()
}
