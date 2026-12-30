package com.kempis.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.util.Log
import android.util.Size
import java.io.IOException
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

/** Notifikasi kemajuan yang tenang, dan satu notifikasi untuk setiap file yang selesai. */
object Pemberitahuan {
    const val ID_PROSES = 1
    private const val PROSES = "proses"
    private const val HASIL = "hasil"
    private const val GRUP = "kempis.hasil"
    private const val ID_RINGKASAN = 2
    /** Android membuang notifikasi ke-51, jadi yang lama disingkirkan lebih dulu. */
    private const val MAKS = 20

    /**
     * Mengirim notifikasi bisa tertahan saat HP sibuk, jadi tidak pernah dilakukan di thread utama.
     * Satu antrean membuat urutannya tetap terjaga.
     */
    private val antrean = Executors.newSingleThreadExecutor()
    private val terbaru = AtomicReference<Notification>()
    private val tampil = ArrayDeque<Int>()
    private var jumlah = 0
    private const val WARNA = 0xFF_C2_41_0C.toInt()

    private fun nm(c: Context) = c.getSystemService(NotificationManager::class.java)

    /** Notifikasi yang ditolak sistem tidak boleh ikut menghentikan pekerjaan. */
    private fun kirimkan(isi: () -> Unit) = antrean.execute {
        try {
            isi()
        } catch (e: RuntimeException) {
            Log.w("Kempis", "Notifikasi tidak terkirim", e)
        }
    }

    fun siapkan(c: Context) {
        nm(c).run {
            // Saluran dari versi 1.0 diganti supaya notifikasi hasil selalu muncul di atas layar.
            deleteNotificationChannel("kompres")
            deleteNotificationChannel("selesai")
            createNotificationChannel(NotificationChannel(PROSES, kata("Kemajuan pekerjaan", "Progress"), NotificationManager.IMPORTANCE_LOW))
            createNotificationChannel(
                NotificationChannel(HASIL, kata("File selesai", "Finished files"), NotificationManager.IMPORTANCE_HIGH).apply { description = kata("Muncul setiap kali satu file sudah terdownload", "Shown each time a file has been saved") },
            )
        }
    }

    /** Bila yang sebelumnya belum sempat terkirim, cukup yang terbaru yang dikirim. */
    fun kemajuan(c: Context, n: Notification) {
        if (terbaru.getAndSet(n) == null) kirimkan { terbaru.getAndSet(null)?.let { nm(c).notify(ID_PROSES, it) } }
    }

    /** Dipanggil setelah layanan berhenti, supaya notifikasi kemajuan yang terlambat tidak tertinggal. */
    fun tutupKemajuan(c: Context) {
        terbaru.set(null)
        kirimkan { nm(c).cancel(ID_PROSES) }
    }

    fun bukaAplikasi(c: Context): PendingIntent = PendingIntent.getActivity(
        c, 0, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE,
    )

    fun proses(c: Context, aktif: List<Berkas>, antre: Int): Notification {
        val b = aktif.firstOrNull()
        val judul = when {
            b == null -> kata("Menyiapkan", "Preparing")
            aktif.size > 1 -> kata("${aktif.size} pekerjaan berjalan", "${aktif.size} jobs running")
            else -> b.tahap.ifEmpty { kata("Memproses", "Processing") }
        }
        val isi = listOf(
            aktif.joinToString(", ") { it.nama },
            if (antre > 0) jumlahFile(antre) + kata(" menunggu", " waiting") else "",
        ).filter { it.isNotEmpty() }.joinToString("\n")
        val v = if (aktif.isEmpty() || aktif.any { it.kemajuan < 0 }) -1f else aktif.map { it.kemajuan }.average().toFloat()
        return Notification.Builder(c, PROSES).setSmallIcon(R.drawable.ikon_notif).setColor(WARNA)
            .setContentTitle(if (v > 0) "$judul ${persen(v)}%" else judul).setContentText(isi)
            .setProgress(100, persen(v.coerceAtLeast(0f)), v < 0).setOngoing(true).setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_PROGRESS).setContentIntent(bukaAplikasi(c))
            .addAction(
                Notification.Action.Builder(
                    null, kata("Batalkan", "Cancel"),
                    PendingIntent.getService(c, 1, Intent(c, LayananKerja::class.java).setAction(LayananKerja.BATAL), PendingIntent.FLAG_IMMUTABLE),
                ).build(),
            ).build()
    }

    /** Ditulis sama seperti di tampilan aplikasi. */
    fun ukuran(b: Long): String {
        val satuan = listOf("B", "KB", "MB", "GB")
        var v = b.toDouble()
        var i = 0
        while (v >= 1024 && i < 3) { v /= 1024; i++ }
        val koma = if (i == 0 || v >= 100) 0 else if (i == 3) 2 else 1
        return String.format(Locale.forLanguageTag(kata("id", "en")), "%.${koma}f %s", v, satuan[i])
    }

    fun selesai(c: Context, b: Berkas) = kirimkan { kabarSelesai(c, b) }

    fun gagal(c: Context, b: Berkas) = kirimkan { kabarGagal(c, b) }

    private fun kabarSelesai(c: Context, b: Berkas) {
        val h = b.hasil.firstOrNull() ?: return
        val banyak = b.hasil.size > 1
        val tempat = "Download/$FOLDER" + if (h.folder.isEmpty()) "" else "/${h.folder}"
        val ukuran = ukuran(b.hasil.sumOf { it.ukuran })
        val nama = if (banyak) jumlahFile(b.hasil.size) else h.nama
        val proses = when (b.tugas) {
            Tugas.KOMPRES -> kata("Dikompres dari ${ukuran(b.ukuran)}", "Compressed from ${ukuran(b.ukuran)}")
            Tugas.UBAH -> kata("Diubah ke ${b.ke.uppercase()}", "Converted to ${b.ke.uppercase()}")
            Tugas.UNDUH -> kata("Diunduh dari ${Unduh.situs(b.uri.toString())}", "Downloaded from ${Unduh.situs(b.uri.toString())}")
        }
        val buka = PendingIntent.getActivity(
            c, 10_000 + b.id,
            Intent(c, MainActivity::class.java).setAction(MainActivity.BUKA_HASIL).setDataAndType(h.uri, h.mime).putExtra("banyak", banyak)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val bagikan = PendingIntent.getActivity(c, 20_000 + b.id, bagikan(b.hasil), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = Notification.Builder(c, HASIL).setSmallIcon(R.drawable.ikon_notif).setColor(WARNA)
            .setContentTitle(kata("Sudah terdownload", "Saved")).setContentText("$nama, $ukuran")
            .setStyle(Notification.BigTextStyle().bigText("$nama, $ukuran\n$proses\n${kata("Tersimpan di", "Saved in")} $tempat"))
            .setContentIntent(buka).setAutoCancel(true).setGroup(GRUP).setCategory(Notification.CATEGORY_STATUS)
            .addAction(Notification.Action.Builder(null as Icon?, kata("Buka", "Open"), buka).build())
            .addAction(Notification.Action.Builder(null as Icon?, kata("Bagikan", "Share"), bagikan).build())
        gambarMini(c, h, 256)?.let { n.setLargeIcon(it) }
        kirim(c, b.id, n.build())
    }

    private fun kabarGagal(c: Context, b: Berkas) {
        val judul = when (b.tugas) {
            Tugas.KOMPRES -> kata("Gagal dikompres", "Couldn't compress")
            Tugas.UBAH -> kata("Gagal diubah ke ${b.ke.uppercase()}", "Couldn't convert to ${b.ke.uppercase()}")
            Tugas.UNDUH -> kata("Gagal diunduh", "Couldn't download")
        }
        kirim(
            c, b.id,
            Notification.Builder(c, HASIL).setSmallIcon(R.drawable.ikon_notif).setColor(WARNA).setContentTitle(judul).setContentText(b.nama)
                .setStyle(Notification.BigTextStyle().bigText("${b.nama}\n${b.catatan}")).setContentIntent(bukaAplikasi(c))
                .setAutoCancel(true).setGroup(GRUP).build(),
        )
    }

    /** Beberapa hasil sekaligus dikelompokkan supaya tidak memenuhi panel. */
    private fun kirim(c: Context, id: Int, n: Notification) {
        val ada = nm(c).activeNotifications.filter { it.tag == "hasil" }.map { it.id }.toSet()
        // Pengguna sudah membersihkan panelnya, jadi hitungannya mulai dari awal.
        if (ada.isEmpty()) jumlah = 0
        tampil.retainAll(ada)
        while (tampil.size >= MAKS) nm(c).cancel("hasil", tampil.removeFirst())
        nm(c).notify("hasil", id, n)
        tampil += id
        if (++jumlah < 2) return
        nm(c).notify(
            ID_RINGKASAN,
            Notification.Builder(c, HASIL).setSmallIcon(R.drawable.ikon_notif).setColor(WARNA).setContentTitle(kata("$jumlah file selesai", "$jumlah files finished"))
                .setContentText(kata("Tersimpan di Download/$FOLDER", "Saved in Download/$FOLDER")).setContentIntent(bukaAplikasi(c)).setAutoCancel(true)
                .setGroup(GRUP).setGroupSummary(true).setGroupAlertBehavior(Notification.GROUP_ALERT_CHILDREN).build(),
        )
    }

    fun gambarMini(c: Context, h: Hasil, sisi: Int): Bitmap? {
        if (!h.mime.startsWith("image/") && !h.mime.startsWith("video/")) return null
        return try {
            c.contentResolver.loadThumbnail(h.uri, Size(sisi, sisi), null)
        } catch (_: IOException) {
            null
        } catch (_: RuntimeException) {
            null
        }
    }

    fun bagikan(h: List<Hasil>): Intent {
        val i = if (h.size == 1) Intent(Intent.ACTION_SEND).setType(h[0].mime).putExtra(Intent.EXTRA_STREAM, h[0].uri)
        else Intent(Intent.ACTION_SEND_MULTIPLE).setType(if (h.all { it.mime == h[0].mime }) h[0].mime else "*/*")
            .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(h.map { it.uri }))
        i.clipData = ClipData.newRawUri(null, h[0].uri).apply { h.drop(1).forEach { addItem(ClipData.Item(it.uri)) } }
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(i, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
