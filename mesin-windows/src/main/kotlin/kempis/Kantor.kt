package com.kempis.app

import android.util.Log
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock

/** Mesin dokumen LibreOffice, dijalankan tanpa jendela untuk satu dokumen lalu ditutup lagi. */
object Kantor {
    class Keluaran(val berkas: File, val format: String, val opsi: String = "")

    private val giliran = ReentrantLock()
    private val TABEL = Format.TABEL + "csv"

    /** Nama saringan LibreOffice. Yang tidak ada di sini dipilih LibreOffice dari ekstensinya. */
    private val SARINGAN = mapOf(
        "docx" to "MS Word 2007 XML", "doc" to "MS Word 97", "odt" to "writer8", "rtf" to "Rich Text Format", "epub" to "EPUB",
        "xlsx" to "Calc MS Excel 2007 XML", "xls" to "MS Excel 97", "ods" to "calc8",
        "pptx" to "Impress MS PowerPoint 2007 XML", "ppt" to "MS PowerPoint 97", "odp" to "impress8",
        // Tanpa ini huruf di luar Latin menjadi tanda tanya.
        "txt" to "Text (encoded):UTF8",
    )

    fun ubah(k: Kerja, asal: File, keluar: List<Keluaran>, @Suppress("UNUSED_PARAMETER") opsi: String = ""): Int {
        while (!giliran.tryLock(200, TimeUnit.MILLISECONDS)) k.cekBatal()
        try {
            for (o in keluar) {
                var coba = 0
                while (true) {
                    try {
                        sekali(k, asal, o)
                        break
                    } catch (e: Mati) {
                        // Dengan profil baru, LibreOffice menyiapkan diri lalu minta dibuka ulang. Bila tetap gagal, profilnya mungkin rusak.
                        Log.w("Kempis", "Mesin dokumen berhenti: ${e.message}")
                        when (++coba) {
                            1 -> {}
                            2 -> profil.deleteRecursively()
                            4 -> throw Galat(kata("Dokumen ini tidak bisa dibaca mesin konversi. Mungkin filenya rusak.", "The converter can't read this document. The file may be damaged."), e)
                        }
                    }
                }
            }
        } finally {
            giliran.unlock()
        }
        return 0
    }

    private class Mati(p: String) : Exception(p)

    private val profil get() = File(Program.data, "kantor")

    private fun siapkan() {
        val f = File(profil, "user/registrymodifications.xcu")
        if (f.exists()) return
        f.parentFile.mkdirs()
        fun satu(jalur: String, nama: String, nilai: String) = "<item oor:path=\"/org.openoffice.$jalur\"><prop oor:name=\"$nama\" oor:op=\"fuse\"><value>$nilai</value></prop></item>\n"
        f.writeText(
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<oor:items xmlns:oor=\"http://openoffice.org/2001/registry\" xmlns:xs=\"http://www.w3.org/2001/XMLSchema\" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\">\n" +
                satu("Office.Common/Security/Scripting", "MacroSecurityLevel", "3") +
                satu("Office.Common/Security/Scripting", "DisableMacrosExecution", "true") +
                satu("Office.Common/Misc", "FirstRun", "false") +
                satu("Office.Common/Misc", "CrashReport", "false") +
                satu("Office.Common/Misc", "CollectUsageInformation", "false") +
                satu("Office.Common/History", "PickListSize", "0") +
                satu("Setup/Office", "ooSetupInstCompleted", "true") +
                "</oor:items>",
        )
    }

    private fun sekali(k: Kerja, asal: File, o: Keluaran) {
        siapkan()
        o.berkas.delete()
        val dir = File(k.folder, "kantor").apply { deleteRecursively(); mkdirs() }
        val s = when {
            o.format == "html" -> "HTML (${if (asal.extension.lowercase() in TABEL) "StarCalc" else "StarWriter"})" + if (o.opsi.isEmpty()) "" else ":" + o.opsi
            else -> SARINGAN[o.format]
        }
        // Halaman web dibuka sebagai dokumen biasa, bukan sebagai dokumen web.
        val masuk = when (asal.extension.lowercase()) { "html" -> listOf("--infilter=HTML (StarWriter)"); "txt" -> listOf("--infilter=Text (encoded):UTF8"); else -> emptyList() }
        val log = File(dir, "log.txt")
        val p = ProcessBuilder(
            listOf(File(Program.kantor, "program/soffice.bin").path, "-env:UserInstallation=" + profil.toURI().toString().replace("file:/", "file:///"), "--headless", "--norestore", "--nolockcheck", "--nodefault", "--nofirststartwizard") +
                masuk + listOf("--convert-to", o.format + if (s == null) "" else ":$s", "--outdir", dir.path, asal.path),
        ).directory(File(Program.kantor, "program")).redirectErrorStream(true).redirectOutput(log).start()
        Program.cepat(p)
        k.berkas.hentikan = { Program.hentikan(p) }
        val batas = System.nanoTime() + minOf(240 + asal.length() / 1_000_000 * 15, 1800) * 1_000_000_000L
        try {
            p.outputStream.close()
            while (!p.waitFor(150, TimeUnit.MILLISECONDS)) {
                k.cekBatal()
                if (System.nanoTime() > batas) throw Galat(kata("Dokumen ini terlalu rumit untuk diproses.", "This document is too complex to process."))
            }
            k.cekBatal()
        } finally {
            k.berkas.hentikan = null
            Program.hentikan(p)
        }
        val h = File(dir, asal.nameWithoutExtension + "." + o.format)
        if (h.length() > 0) {
            if (!h.renameTo(o.berkas)) h.copyTo(o.berkas, true)
            return
        }
        val pesan = log.readText().trim()
        if (p.exitValue() != 0) throw Mati("kode ${p.exitValue()} $pesan")
        throw IOException(pesan.ifEmpty { "Hasil kosong" })
    }
}
