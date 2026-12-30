package com.kempis.app

import android.Manifest
import android.app.Activity
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodChannel
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors

class MainActivity : FlutterActivity() {
    private var menunggu: MethodChannel.Result? = null
    private var tugasPilih = Tugas.KOMPRES
    private var perintah: MethodChannel? = null
    /** Tautan dari tombol Bagikan yang belum sempat diambil tampilan. */
    private var tautanMasuk: String? = null
    private val pekerja = Executors.newFixedThreadPool(2)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Pilihan.muat(applicationContext)
        if (savedInstanceState == null) terima(intent) else tugasPilih = tugas(savedInstanceState.getString("tugas"))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("tugas", tugasPilih.name)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        terima(intent)
    }

    override fun onStart() {
        super.onStart()
        Daftar.terlihat = true
    }

    override fun onStop() {
        Daftar.terlihat = false
        super.onStop()
    }

    override fun onDestroy() {
        pekerja.shutdown()
        super.onDestroy()
    }

    private fun terima(i: Intent?) {
        when (i?.action) {
            BUKA_HASIL -> {
                val u = i.data
                if (i.getBooleanExtra("banyak", false) || u == null) bukaFolder()
                else if (!lihat(u, i.type ?: "*/*")) perintah?.invokeMethod("tidakAdaAplikasi", null)
            }
            Intent.ACTION_SEND -> {
                val t = i.getStringExtra(Intent.EXTRA_TEXT) ?: return
                tautanMasuk = Unduh.tautan(t) ?: return
                perintah?.invokeMethod("tautan", tautanMasuk)
            }
            else -> return
        }
        // Supaya tidak dijalankan lagi saat layar diputar.
        setIntent(Intent(this, MainActivity::class.java))
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        val m = flutterEngine.dartExecutor.binaryMessenger
        EventChannel(m, "kempis/daftar").setStreamHandler(object : EventChannel.StreamHandler {
            override fun onListen(arguments: Any?, events: EventChannel.EventSink) {
                Daftar.pendengar = { events.success(it) }
                Daftar.kabari()
            }

            override fun onCancel(arguments: Any?) {
                Daftar.pendengar = null
            }
        })
        perintah = MethodChannel(m, "kempis/perintah").apply {
            setMethodCallHandler { c, r ->
                val id = c.argument<Int>("id")
                val b = id?.let { Daftar.isi[it] }
                when (c.method) {
                    "format" -> r.success(Format.semua())
                    "bahasa" -> {
                        if (c.hasArgument("pilihan")) Pilihan.simpan(applicationContext, c.argument<String>("pilihan").orEmpty())
                        r.success(Pilihan.muat(applicationContext))
                    }
                    "tautanMasuk" -> { r.success(tautanMasuk); tautanMasuk = null }
                    "tempel" -> r.success(tempel())
                    "pilih" -> { tugasPilih = tugas(c.argument("tugas")); pilih(r) }
                    "unduh" -> r.success(unduh(c.argument<String>("tautan").orEmpty(), c.argument<String>("ke").orEmpty()))
                    "ke" -> {
                        // Satu file, atau semua file sejenis sekaligus.
                        val ke = c.argument<String>("ke").orEmpty()
                        for (x in c.argument<List<Int>>("ids").orEmpty().mapNotNull { Daftar.isi[it] }) {
                            if (x.status == Status.MENUNGGU && ke in Format.tujuan(x.ext)) x.ke = ke
                        }
                        Daftar.kabari()
                        r.success(null)
                    }
                    "mulai" -> {
                        val t = tugas(c.argument("tugas"))
                        c.argument<String>("tingkat")?.let { Daftar.tingkat = Tingkat.dari(it) }
                        for (x in Daftar.isi.values) if (x.tugas == t && x.status == Status.MENUNGGU && (t != Tugas.UBAH || x.ke.isNotEmpty())) x.status = Status.ANTRE
                        jalan()
                        r.success(null)
                    }
                    "batal" -> {
                        val t = c.argument<String>("tugas")?.let(::tugas)
                        for (x in Daftar.isi.values.toList()) if (if (id != null) x.id == id else t == null || x.tugas == t) Daftar.batalkan(x)
                        Daftar.kabari()
                        r.success(null)
                    }
                    "ulang" -> {
                        if (b != null && !b.aktif) {
                            b.catatan = ""
                            b.hasil = emptyList()
                            b.status = if (b.tugas == Tugas.UNDUH) Status.ANTRE else Status.MENUNGGU
                            if (b.tugas == Tugas.UNDUH) jalan() else Daftar.kabari()
                        }
                        r.success(null)
                    }
                    "hapus" -> {
                        // Hanya mengeluarkan dari daftar; tidak ada file yang dihapus.
                        val t = c.argument<String>("tugas")?.let(::tugas)
                        for (x in Daftar.isi.values.toList()) {
                            if (x.aktif || (if (id != null) x.id != id else t != null && x.tugas != t)) continue
                            Daftar.isi.remove(x.id)
                            if (Daftar.isi.values.none { it.uri == x.uri }) try {
                                contentResolver.releasePersistableUriPermission(x.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            } catch (_: SecurityException) {
                            }
                        }
                        Daftar.kabari()
                        r.success(null)
                    }
                    "buka" -> r.success(b?.hasil?.let { if (it.size > 1) bukaFolder(it[0].folder) else it.firstOrNull()?.let { h -> lihat(h.uri, h.mime) } } ?: false)
                    "bagikan" -> {
                        val h = c.argument<List<Int>>("ids").orEmpty().mapNotNull { Daftar.isi[it] }.flatMap { it.hasil }
                        if (h.isNotEmpty()) startActivity(Pemberitahuan.bagikan(h))
                        r.success(null)
                    }
                    "folder" -> r.success(bukaFolder())
                    "gambar" -> gambar(b, r)
                    else -> r.notImplemented()
                }
            }
        }
    }

    override fun cleanUpFlutterEngine(flutterEngine: FlutterEngine) {
        Daftar.pendengar = null
        perintah = null
        super.cleanUpFlutterEngine(flutterEngine)
    }

    private fun tugas(s: String?) = Tugas.entries.firstOrNull { it.name.equals(s, true) } ?: Tugas.KOMPRES

    private fun jalan() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 9)
        }
        Daftar.kabari()
        startForegroundService(Intent(this, LayananKerja::class.java))
    }

    // ---- Membuka hasil

    private fun coba(i: Intent) = try {
        startActivity(i)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    private fun lihat(u: Uri, mime: String) = coba(Intent(Intent.ACTION_VIEW).setDataAndType(u, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))

    private fun bukaFolder(sub: String = ""): Boolean {
        val u = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download/$FOLDER" + if (sub.isEmpty()) "" else "/$sub")
        return coba(Intent(Intent.ACTION_VIEW).setDataAndType(u, DocumentsContract.Document.MIME_TYPE_DIR)) || coba(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
    }

    /** Gambar mini hasil untuk ditampilkan di daftar. */
    private fun gambar(b: Berkas?, r: MethodChannel.Result) {
        val h = b?.hasil?.firstOrNull() ?: return r.success(null)
        pekerja.execute {
            val d = Pemberitahuan.gambarMini(applicationContext, h, 192)?.let { g ->
                ByteArrayOutputStream().also { g.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
            }
            runOnUiThread { r.success(d) }
        }
    }

    // ---- Unduh

    private fun tempel(): String? {
        val c = getSystemService(ClipboardManager::class.java).primaryClip ?: return null
        return (0 until c.itemCount).firstNotNullOfOrNull { Unduh.tautan(c.getItemAt(it).coerceToText(this).toString()) }
    }

    /** null bila berhasil masuk antrean, selain itu pesan kesalahannya. */
    private fun unduh(teks: String, ke: String): String? {
        val t = Unduh.tautan(teks) ?: return kata("Tautan ini tidak lengkap. Salin lagi dari aplikasinya.", "This link is incomplete. Copy it again from the app.")
        if (Daftar.isi.values.any { it.tugas == Tugas.UNDUH && it.aktif && it.uri.toString() == t && it.ke == ke }) return kata("Tautan ini sedang diunduh.", "This link is already being downloaded.")
        val id = Daftar.idBaru()
        Daftar.isi[id] = Berkas(id, Tugas.UNDUH, Uri.parse(t), Unduh.situs(t).ifEmpty { t }, 0, "", Jenis.TAUTAN, "").apply { this.ke = ke; status = Status.ANTRE }
        jalan()
        return null
    }

    // ---- Memilih file

    private fun pilih(r: MethodChannel.Result) {
        if (menunggu != null) return r.success(null)
        menunggu = r
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        @Suppress("DEPRECATION")
        try {
            startActivityForResult(i, 7)
        } catch (_: ActivityNotFoundException) {
            menunggu = null
            r.success(mapOf("tidakTerbaca" to listOf(kata("Pemilih file", "File picker"))))
        }
    }

    @Deprecated("Dipakai karena FlutterActivity bukan ComponentActivity")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 7) return
        // Kosong bila aplikasinya sempat ditutup sistem selama pemilih file terbuka; filenya tetap diterima.
        val r = menunggu
        menunggu = null
        if (resultCode != Activity.RESULT_OK || data == null) { r?.success(null); return }
        val uris = data.clipData?.let { c -> (0 until c.itemCount).map { c.getItemAt(it).uri } } ?: listOfNotNull(data.data)
        val t = tugasPilih
        // Mengenali isi file bisa lambat bila filenya ada di penyimpanan awan.
        pekerja.execute {
            val besar = ArrayList<String>()
            val rusak = ArrayList<String>()
            val asing = ArrayList<String>()
            val baru = uris.mapNotNull {
                try {
                    periksa(it, t, besar, rusak, asing)
                } catch (e: RuntimeException) {
                    // Penyedia file lain bisa membalas dengan kesalahan apa pun.
                    Log.w("Kempis", "Tidak bisa diperiksa: $it", e)
                    rusak += it.lastPathSegment ?: "file"
                    null
                }
            }
            runOnUiThread {
                for (b in baru) if (Daftar.isi.values.none { it.uri == b.uri && it.tugas == t && it.status == Status.MENUNGGU }) Daftar.isi[b.id] = b
                Daftar.kabari()
                r?.success(mapOf("terlaluBesar" to besar, "tidakTerbaca" to rusak, "belumDidukung" to asing))
            }
        }
    }

    private fun periksa(u: Uri, t: Tugas, besar: MutableList<String>, rusak: MutableList<String>, asing: MutableList<String>): Berkas? {
        var nama = u.lastPathSegment ?: "file"
        var ukuran = -1L
        try {
            contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use {
                if (it.moveToFirst()) {
                    it.getString(0)?.let { n -> nama = n }
                    if (!it.isNull(1)) ukuran = it.getLong(1)
                }
            }
            if (ukuran <= 0) ukuran = contentResolver.openFileDescriptor(u, "r")?.use { it.statSize } ?: -1
        } catch (_: Exception) {
        }
        if (ukuran < 0) { rusak += nama; return null }
        if (ukuran > BATAS_UKURAN) { besar += nama; return null }
        try {
            contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: SecurityException) {
            // Sebagian penyedia file tidak mendukung izin menetap; izin sementara tetap berlaku.
        }
        val mime = contentResolver.getType(u).orEmpty()
        val ext = try {
            contentResolver.openFileDescriptor(u, "r")?.use { p ->
                ParcelFileDescriptor.AutoCloseInputStream(p.dup()).channel.use { c ->
                    Kenali.format(nama, mime, c.takeIf { p.statSize > 0 }) { contentResolver.openInputStream(u)!! }
                }
            } ?: nama.substringAfterLast('.', "").lowercase()
        } catch (_: Exception) {
            nama.substringAfterLast('.', "").lowercase()
        }
        val terkunci = ext == Kenali.TERKUNCI
        if (t == Tugas.UBAH && !terkunci && Format.tujuan(ext).isEmpty()) { asing += nama; return null }
        val jenis = if (terkunci) Format.jenis(nama.substringAfterLast('.', "").lowercase()) else Format.jenis(ext)
        return Berkas(Daftar.idBaru(), t, u, nama, ukuran, mime, jenis, ext).apply {
            if (t == Tugas.UBAH) {
                ke = Format.bawaan(ext)
                if (terkunci) { status = Status.GAGAL; catatan = kata("Dikunci dengan sandi. Buka kuncinya dulu di aplikasi asalnya.", "Password-protected. Unlock it first in the app it came from.") }
            }
        }
    }

    companion object {
        const val BUKA_HASIL = "com.kempis.app.BUKA_HASIL"
    }
}
