package com.kempis.app

import java.nio.ByteBuffer

/** Jembatan ke LibreOfficeKit, lihat cpp/kantor.cpp. Hanya dipakai di proses :kantor. */
object MesinKantor {
    init {
        System.loadLibrary("kantor")
    }

    @JvmStatic external fun muat(kit: ByteBuffer, url: String, opsi: String): Long
    @JvmStatic external fun simpan(d: Long, url: String, format: String, opsi: String): Boolean
    @JvmStatic external fun jenis(d: Long): Int
    @JvmStatic external fun tutup(d: Long)
    @JvmStatic external fun galat(kit: ByteBuffer): String
}
