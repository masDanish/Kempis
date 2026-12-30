package com.kempis.app

import java.io.FileInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Semua jenis lain: ZIP tanpa kehilangan data. Ditulis mengalir, jadi file 5 GB tidak memenuhi memori. */
object Arsip {
    private const val CUPLIKAN = 512 * 1024
    private const val JUMLAH = 24

    fun kompres(k: Kerja, catatan: String): Hasil {
        val rasio = perkiraan(k)
        if (rasio > 0.98) {
            throw SudahOptimal(kata("Isi file ini sudah terkompres, jadi tidak bisa diperkecil tanpa merusaknya.", "This file's contents are already compressed, so it can't be made smaller without damaging it."))
        }
        k.butuhRuang((k.berkas.ukuran * rasio).toLong())
        return k.tulis("${k.berkas.nama}.zip", "application/zip", catatan, k.berkas.ukuran) { out ->
            ZipOutputStream(out.buffered(1 shl 18)).use { zo ->
                zo.setLevel(6)
                zo.putNextEntry(ZipEntry(k.berkas.nama))
                k.buka().use { k.salin(it, zo, k.berkas.ukuran, 0f, 1f) }
                zo.closeEntry()
            }
        }
    }

    /** Kompres cuplikan yang tersebar supaya file yang sudah padat tidak diproses bermenit-menit sia-sia. */
    private fun perkiraan(k: Kerja): Double {
        try {
            k.ctx.contentResolver.openFileDescriptor(k.berkas.uri, "r")!!.use { pfd ->
                FileInputStream(pfd.fileDescriptor).channel.use { ch ->
                    val besar = ch.size()
                    val buf = ByteBuffer.allocate(CUPLIKAN)
                    val keluar = ByteArray(CUPLIKAN * 2)
                    var asli = 0L
                    var jadi = 0L
                    val n = if (besar <= CUPLIKAN.toLong() * JUMLAH) ((besar + CUPLIKAN - 1) / CUPLIKAN).toInt() else JUMLAH
                    for (i in 0 until n) {
                        k.cekBatal()
                        val posisi = if (n < JUMLAH) i.toLong() * CUPLIKAN else (besar - CUPLIKAN) * i / (n - 1)
                        buf.clear()
                        while (buf.hasRemaining()) if (ch.read(buf, posisi + buf.position()) <= 0) break
                        if (buf.position() == 0) break
                        val d = Deflater(6, true)
                        d.setInput(buf.array(), 0, buf.position())
                        d.finish()
                        jadi += d.deflate(keluar)
                        asli += buf.position()
                        d.end()
                    }
                    return if (asli == 0L) 1.0 else jadi.toDouble() / asli
                }
            }
        } catch (_: IOException) {
            return 0.9 // Sumber tidak bisa dibaca acak (misalnya awan): langsung dicoba.
        }
    }
}
