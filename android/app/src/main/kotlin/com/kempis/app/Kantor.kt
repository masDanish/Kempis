package com.kempis.app

import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.os.RemoteException
import android.os.SystemClock
import android.util.Log
import org.libreoffice.kit.LibreOfficeKit
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

private const val KERJAKAN = 1
private const val MULAI = 2
private const val JAWABAN = 3

/**
 * Mesin dokumen LibreOffice. Berjalan di proses sendiri supaya dokumen yang rusak
 * tidak ikut menjatuhkan aplikasi, dan supaya bisa dihentikan kapan saja.
 */
class LayananKantor : Service() {
    private lateinit var kurir: Messenger
    private var kit: ByteBuffer? = null

    override fun onCreate() {
        super.onCreate()
        val siap = CountDownLatch(1)
        lateinit var pekerja: Handler
        // Dokumen berlapis-lapis memerlukan tumpukan yang jauh lebih besar daripada bawaan Android.
        Thread(null, {
            Looper.prepare()
            pekerja = Handler(Looper.myLooper()!!)
            siap.countDown()
            Looper.loop()
        }, "kantor", 64L shl 20).start()
        siap.await()
        kurir = Messenger(object : Handler(Looper.getMainLooper()) {
            override fun handleMessage(m: Message) {
                if (m.what != KERJAKAN) return
                val tujuan = m.replyTo
                val tugas = m.data
                kirim(tujuan, Message.obtain(null, MULAI, Process.myPid(), 0))
                pekerja.post { kirim(tujuan, Message.obtain(null, JAWABAN).apply { data = kerjakan(tugas) }) }
            }
        })
    }

    override fun onBind(intent: Intent?): IBinder = kurir.binder

    override fun onUnbind(intent: Intent?): Boolean {
        // LibreOffice makin lambat bila dibiarkan hidup lama, jadi prosesnya selalu dimulai baru.
        Process.killProcess(Process.myPid())
        return false
    }

    private fun kirim(ke: Messenger, m: Message) = try {
        ke.send(m)
    } catch (_: RemoteException) {
    }

    private fun kerjakan(b: Bundle): Bundle {
        val jawab = Bundle()
        try {
            val k = kit ?: siapkan().also { kit = it }
            val d = MesinKantor.muat(k, "file://" + b.getString("asal"), b.getString("opsi")!!)
            if (d == 0L) {
                jawab.putString("galat", MesinKantor.galat(k).ifEmpty { "tidak bisa dibuka" })
                return jawab
            }
            try {
                jawab.putInt("jenis", MesinKantor.jenis(d))
                val opsi = b.getStringArray("opsiSimpan")!!
                val format = b.getStringArray("format")!!
                for ((i, p) in b.getStringArray("keluar")!!.withIndex()) {
                    if (!MesinKantor.simpan(d, "file://$p", format[i], opsi[i])) {
                        jawab.putString("galat", "menyimpan ${format[i]}: ${MesinKantor.galat(k)}")
                        break
                    }
                }
            } finally {
                MesinKantor.tutup(d)
            }
        } catch (e: Throwable) {
            Log.w("Kempis", "Mesin dokumen", e)
            jawab.putString("galat", e.toString())
        }
        return jawab
    }

    private fun siapkan(): ByteBuffer {
        val dir = File(filesDir, "kantor")
        val tanda = File(dir, "versi")
        val versi = packageManager.getPackageInfo(packageName, 0).lastUpdateTime.toString()
        if (!tanda.exists() || tanda.readText() != versi) {
            dir.deleteRecursively()
            bongkar("unpack", dir)
            val f = File(dir, "etc/fonts/fonts.conf")
            f.writeText(f.readText().replace("org.documentfoundation.libreoffice", packageName))
            tanda.writeText(versi)
        }
        val sementara = File(cacheDir, "kantor").apply { deleteRecursively(); mkdirs() }
        LibreOfficeKit.putenv("SAL_LOG=-WARN-INFO")
        LibreOfficeKit.putenv("SAL_LOK_OPTIONS=compact_fonts")
        LibreOfficeKit.putenv("FONTCONFIG_FILE=$dir/etc/fonts/fonts.conf")
        if (!LibreOfficeKit.init(this, dir.path, sementara.path)) throw IOException("Mesin dokumen tidak bisa dimulai")
        return LibreOfficeKit.getLibreOfficeKitHandle() ?: throw IOException("Mesin dokumen tidak tersedia")
    }

    private fun bongkar(asal: String, tujuan: File) {
        val isi = assets.list(asal).orEmpty()
        if (isi.isEmpty()) {
            tujuan.parentFile!!.mkdirs()
            assets.open(asal).use { a -> tujuan.outputStream().use { a.copyTo(it) } }
        } else for (n in isi) bongkar("$asal/$n", File(tujuan, n))
    }
}

/** Sisi pemanggil: mengirim dokumen ke [LayananKantor] dan menunggu hasilnya. */
object Kantor {
    class Keluaran(val berkas: File, val format: String, val opsi: String = "")

    const val TULISAN = 0
    const val TABEL = 1
    const val SALINDIA = 2

    private class Sambungan : ServiceConnection {
        val siap = CountDownLatch(1)
        @Volatile var kurir: Messenger? = null
        @Volatile var putus = false
        @Volatile var pid = 0
        var dipakai = 0

        override fun onServiceConnected(name: ComponentName?, service: IBinder) {
            kurir = Messenger(service)
            siap.countDown()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            putus = true
        }

        override fun onBindingDied(name: ComponentName?) {
            putus = true
        }
    }

    private var sambungan: Sambungan? = null

    /** Buka [asal] lalu simpan ke semua [keluar]. Mengembalikan jenis dokumennya. */
    fun ubah(k: Kerja, asal: File, keluar: List<Keluaran>, opsi: String = ""): Int {
        val o = listOf("Batch=true", "MacroSecurityLevel=3", opsi).filter { it.isNotEmpty() }.joinToString(",")
        var ulang = false
        while (true) {
            k.cekBatal()
            try {
                return sekali(k, asal, keluar, o)
            } catch (e: Mati) {
                Log.w("Kempis", "Mesin dokumen berhenti, ulang=$ulang")
                if (ulang) throw Galat(kata("Dokumen ini tidak bisa dibaca mesin konversi. Mungkin filenya rusak.", "The converter can't read this document. The file may be damaged."), e)
                ulang = true
            }
        }
    }

    private class Mati : Exception()

    private fun sekali(k: Kerja, asal: File, keluar: List<Keluaran>, opsi: String): Int {
        val s = sambung(k.ctx)
        val selesai = CountDownLatch(1)
        var jawab: Bundle? = null
        val balasan = Messenger(object : Handler(Looper.getMainLooper()) {
            override fun handleMessage(m: Message) {
                if (m.what == MULAI) s.pid = m.arg1
                if (m.what == JAWABAN) {
                    jawab = m.data
                    selesai.countDown()
                }
            }
        })
        keluar.forEach { it.berkas.delete() }
        try {
            s.kurir!!.send(
                Message.obtain(null, KERJAKAN).apply {
                    replyTo = balasan
                    data = Bundle().apply {
                        putString("asal", asal.path)
                        putString("opsi", opsi)
                        putStringArray("keluar", keluar.map { it.berkas.path }.toTypedArray())
                        putStringArray("format", keluar.map { it.format }.toTypedArray())
                        putStringArray("opsiSimpan", keluar.map { it.opsi }.toTypedArray())
                    }
                },
            )
        } catch (_: RemoteException) {
            tutup(k.ctx)
            throw Mati()
        }
        val batas = SystemClock.elapsedRealtime() + minOf(240_000L + asal.length() / 1_000_000 * 15_000, 1_800_000L)
        k.berkas.hentikan = { matikan(s) }
        try {
            while (!selesai.await(200, TimeUnit.MILLISECONDS)) {
                if (k.berkas.batal) {
                    tutup(k.ctx)
                    throw Dibatalkan()
                }
                if (s.putus) {
                    tutup(k.ctx)
                    throw Mati()
                }
                if (SystemClock.elapsedRealtime() > batas) {
                    tutup(k.ctx)
                    throw Galat(kata("Dokumen ini terlalu rumit untuk diproses di HP.", "This document is too complex to process on this phone."))
                }
            }
        } finally {
            k.berkas.hentikan = null
        }
        if (++s.dipakai >= 10) tutup(k.ctx)
        val j = jawab!!
        val galat = j.getString("galat")
        if (galat != null) {
            Log.w("Kempis", "Mesin dokumen: $galat")
            throw IOException(galat)
        }
        if (keluar.any { it.berkas.length() == 0L && it.format != "csv" }) throw IOException("Hasil kosong")
        return j.getInt("jenis")
    }

    @Synchronized
    private fun sambung(ctx: Context): Sambungan {
        sambungan?.let { if (!it.putus) return it else tutup(ctx) }
        val s = Sambungan()
        if (!ctx.applicationContext.bindService(Intent(ctx, LayananKantor::class.java), s, Context.BIND_AUTO_CREATE)) {
            throw IOException("Mesin dokumen tidak bisa dimulai")
        }
        sambungan = s
        if (!s.siap.await(30, TimeUnit.SECONDS)) {
            tutup(ctx)
            throw IOException("Mesin dokumen tidak menjawab")
        }
        return s
    }

    private fun matikan(s: Sambungan) {
        if (s.pid != 0) Process.killProcess(s.pid)
    }

    /** Lepaskan mesin dokumen begitu tidak ada pekerjaan, supaya memorinya kembali ke HP. */
    @Synchronized
    fun tutup(ctx: Context) {
        val s = sambungan ?: return
        sambungan = null
        try {
            ctx.applicationContext.unbindService(s)
        } catch (_: IllegalArgumentException) {
        }
        matikan(s)
    }
}
