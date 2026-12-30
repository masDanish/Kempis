package com.kempis.app

/** Bahasa tampilan, notifikasi, dan nama hasil. Diatur sekali saat mulai, lalu setiap kali pengguna menggantinya. */
object Bahasa {
    @Volatile var inggris = false
}

fun kata(indonesia: String, inggris: String) = if (Bahasa.inggris) inggris else indonesia

/** "3 file" atau "3 files". */
fun jumlahFile(n: Int) = if (Bahasa.inggris && n != 1) "$n files" else "$n file"
