package com.kempis.app


import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log

/**
 * Menjalankan antrean, juga saat layar mati atau aplikasi ditutup. Unduhan dan pengolahan file
 * punya jalur sendiri, jadi video yang lama diunduh tidak menahan file lain.
 */
class LayananKerja : Service() {
    private enum class Jalur(val muat: Int) { UNDUH(2), OLAH(1) }

    private var bangun: PowerManager.WakeLock? = null
    private var berhenti = false
    private var kabarTerakhir = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onConfigurationChanged(baru: Configuration) {
        super.onConfigurationChanged(baru)
        Pilihan.muat(this)
    }

    override fun onCreate() {
        super.onCreate()
        Pilihan.muat(this)
        bersihkanSisa()
    }

    /** Sisa pekerjaan yang terputus karena HP mati atau aplikasi dihentikan paksa. */
    private fun bersihkanSisa() {
        val dir = folderSementara(this)
        // Diganti nama dulu supaya folder pekerjaan baru tidak ikut terhapus.
        dir.renameTo(java.io.File(dir.path + "-" + System.nanoTime()))
        val sisa = dir.parentFile?.listFiles { f -> f.name.startsWith(dir.name + "-") }.orEmpty()
        // yt-dlp meninggalkan skrip sementara bila dihentikan di tengah jalan.
        val skrip = cacheDir.listFiles { f -> f.isFile && f.name.startsWith("tmp") }.orEmpty()
        if (sisa.isNotEmpty() || skrip.isNotEmpty()) Thread { sisa.forEach { it.deleteRecursively() }; skrip.forEach { it.delete() } }.start()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(Pemberitahuan.ID_PROSES, Pemberitahuan.proses(this, aktif(), antre()), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        berhenti = false
        if (intent?.action == BATAL) for (b in Daftar.isi.values.toList()) Daftar.batalkan(b)
        if (bangun == null) {
            bangun = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kempis:kerja").apply { setReferenceCounted(false); acquire(6 * 3600_000L) }
        }
        lanjut()
        return START_NOT_STICKY
    }

    /** Android 15 ke atas membatasi pekerjaan latar belakang 6 jam per hari. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        for (b in Daftar.isi.values.toList()) Daftar.batalkan(b)
        berhenti = true
        stopForeground(STOP_FOREGROUND_REMOVE)
        Pemberitahuan.tutupKemajuan(applicationContext)
        stopSelf()
    }

    override fun onDestroy() {
        bangun?.let { if (it.isHeld) it.release() }
        bangun = null
        super.onDestroy()
    }

    private fun aktif() = Daftar.isi.values.filter { it.status == Status.PROSES }
    private fun antre() = Daftar.isi.values.count { it.status == Status.ANTRE }
    private fun jalur(b: Berkas) = if (b.tugas == Tugas.UNDUH) Jalur.UNDUH else Jalur.OLAH

    /** Isi setiap jalur yang kosong, dan berhenti bila tidak ada lagi yang menunggu. */
    private fun lanjut() {
        for (j in Jalur.entries) {
            while (aktif().count { jalur(it) == j } < j.muat) {
                val b = Daftar.isi.values.firstOrNull { it.status == Status.ANTRE && jalur(it) == j } ?: break
                mulai(b)
            }
        }
        Daftar.kabari()
        if (aktif().isEmpty()) {
            if (berhenti) return
            berhenti = true
            Thread { Kantor.tutup(applicationContext) }.start()
            stopForeground(STOP_FOREGROUND_REMOVE)
            Pemberitahuan.tutupKemajuan(applicationContext)
            stopSelf()
        } else notif()
    }

    private fun notif() {
        if (!berhenti) Pemberitahuan.kemajuan(applicationContext, Pemberitahuan.proses(this, aktif(), antre()))
    }

    private fun mulai(b: Berkas) {
        b.status = Status.PROSES
        b.kemajuan = 0f
        b.tahap = ""
        b.catatan = ""
        b.batal = false
        b.terunduh = 0
        val tingkat = Daftar.tingkat
        Thread(null, { kerjakan(b, tingkat) }, "kerja${b.id}", 16L shl 20).start()
    }

    private fun kerjakan(b: Berkas, tingkat: Tingkat) {
        var terakhir = 0L
        var tahap = ""
        val k = Kerja(applicationContext, b, tingkat) { v, t ->
            val kini = SystemClock.elapsedRealtime()
            val ganti = t != null && t != tahap
            if (ganti || kini - terakhir > 250) {
                terakhir = kini
                if (t != null) tahap = t
                Daftar.utama.post {
                    if (b.status == Status.PROSES && !b.batal) {
                        if (v != null) b.kemajuan = v
                        if (t != null) b.tahap = t
                        Daftar.kabari()
                        if (ganti || kini - kabarTerakhir > 700) {
                            kabarTerakhir = kini
                            notif()
                        }
                    }
                }
            }
        }
        var status = Status.SELESAI
        var hasil = emptyList<Hasil>()
        var catatan = ""
        try {
            hasil = when (b.tugas) {
                Tugas.KOMPRES -> listOf(Kompres.jalankan(k))
                Tugas.UNDUH -> Unduh.jalankan(k)
                Tugas.UBAH -> Ubah.jalankan(k)
            }
            catatan = hasil.first().catatan
        } catch (e: Throwable) {
            when {
                b.batal || e is Dibatalkan -> status = if (b.tugas == Tugas.UNDUH) Status.BATAL else Status.MENUNGGU
                e is SudahOptimal -> { status = Status.OPTIMAL; catatan = e.message!! }
                else -> {
                    Log.w("Kempis", "Gagal: ${b.tugas} ${b.ext} ke ${b.ke}", e)
                    status = Status.GAGAL
                    catatan = pesan(b, e)
                }
            }
        }
        k.folder.deleteRecursively()
        Daftar.utama.post {
            b.status = status
            b.hasil = hasil
            b.catatan = catatan
            b.kemajuan = 0f
            b.tahap = ""
            b.batal = false
            if (status == Status.SELESAI) Pemberitahuan.selesai(applicationContext, b)
            else if (status == Status.GAGAL && !Daftar.terlihat) Pemberitahuan.gagal(applicationContext, b)
            lanjut()
        }
    }

    private fun pesan(b: Berkas, e: Throwable): String = when {
        ruangHabis(e) -> kata("Ruang penyimpanan HP tidak cukup. Kosongkan dulu, lalu coba lagi.", "There isn't enough storage space. Free some up, then try again.")
        e is Galat -> e.message!!
        e is OutOfMemoryError -> kata("File ini terlalu besar untuk memori HP.", "This file is too large for this phone's memory.")
        e is SecurityException || e is java.io.FileNotFoundException -> kata("File tidak bisa dibuka lagi. Pilih ulang filenya.", "The file can't be opened anymore. Choose it again.")
        b.tugas == Tugas.UNDUH -> kata("Unduhannya gagal disimpan. Coba lagi.", "The download couldn't be saved. Try again.")
        else -> kata("File ini tidak bisa diproses. Mungkin rusak. File asli tidak berubah.", "This file can't be processed. It may be damaged. The original was not changed.")
    }

    companion object {
        const val BATAL = "batal"
    }
}
