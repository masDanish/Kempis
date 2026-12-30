package com.kempis.app

import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.util.concurrent.atomic.AtomicInteger

const val BATAS_UKURAN = 5L * 1024 * 1024 * 1024

/** Setelan mutu kompres. bpp = bit per piksel untuk HEVC; H.264 diberi 1,5 kalinya. */
enum class Tingkat(
    val kunci: String,
    val jpeg: Int,
    /** null berarti WebP tanpa kehilangan mutu. */
    val webp: Int?,
    val sisiGambar: Int,
    val sisiDokumen: Int,
    val jpegDokumen: Int,
    val bpp: Double,
    val sisiPendekVideo: Int,
    val audio: Int,
) {
    TINGGI("tinggi", 88, null, Int.MAX_VALUE, 3000, 85, 0.075, Int.MAX_VALUE, 192_000),
    SEIMBANG("seimbang", 80, 82, Int.MAX_VALUE, 2400, 76, 0.05, 1080, 128_000),
    KECIL("kecil", 68, 70, 2560, 1600, 65, 0.035, 720, 96_000);

    companion object {
        fun dari(k: String?) = entries.firstOrNull { it.kunci == k } ?: SEIMBANG
    }
}

enum class Tugas { KOMPRES, UNDUH, UBAH }

enum class Jenis { GAMBAR, VIDEO, AUDIO, PDF, DOKUMEN, TABEL, SALINDIA, TEKS, ARSIP, TAUTAN, LAIN }

/** MENUNGGU = dipilih tetapi belum dimulai, ANTRE = sudah dimulai dan menunggu giliran. */
enum class Status { MENUNGGU, ANTRE, PROSES, SELESAI, OPTIMAL, GAGAL, BATAL }

class Berkas(
    val id: Int, val tugas: Tugas, val uri: Uri, var nama: String, val ukuran: Long, val mime: String,
    var jenis: Jenis,
    /** Format sebenarnya, dibaca dari isi file dan bukan hanya dari namanya. */
    val ext: String,
) {
    var status = Status.MENUNGGU
    /** Negatif berarti kemajuannya tidak bisa dihitung. */
    var kemajuan = 0f
    var tahap = ""
    var catatan = ""
    /** Format tujuan untuk ubah format, pilihan mutu untuk unduhan. */
    var ke = ""
    var hasil: List<Hasil> = emptyList()
    @Volatile var batal = false
    /** Jumlah bita yang sudah aman tersimpan, supaya unduhan yang putus bisa dilanjutkan. */
    @Volatile var terunduh = 0L
    /** Menghentikan program luar yang sedang bekerja untuk pekerjaan ini. */
    @Volatile var hentikan: (() -> Unit)? = null

    val aktif get() = status == Status.PROSES || status == Status.ANTRE

    fun peta(): Map<String, Any?> = mapOf(
        "id" to id, "tugas" to tugas.name.lowercase(), "nama" to nama, "ukuran" to ukuran,
        "jenis" to jenis.name.lowercase(), "ext" to ext, "status" to status.name.lowercase(),
        "kemajuan" to kemajuan.toDouble(), "tahap" to tahap, "catatan" to catatan, "ke" to ke,
        "tautan" to if (tugas == Tugas.UNDUH) uri.toString() else null,
        "hasilNama" to hasil.firstOrNull()?.nama, "hasilUkuran" to hasil.sumOf { it.ukuran },
        "hasilJumlah" to hasil.size, "hasilFolder" to hasil.firstOrNull()?.folder,
    )
}

/** [folder] berisi nama subfolder di Download/Kempis bila hasilnya lebih dari satu file. */
class Hasil(val uri: Uri, val nama: String, val ukuran: Long, val mime: String, val catatan: String = "", val folder: String = "")

class Dibatalkan : Exception()

/** Hasilnya tidak akan cukup lebih kecil, jadi file asli lebih baik dibiarkan. */
class SudahOptimal(pesan: String) : Exception(pesan)

class RuangKurang : Exception(kata("Ruang penyimpanan HP tidak cukup.", "There isn't enough storage space."))

/** Kegagalan yang penyebabnya sudah diketahui; pesannya ditampilkan apa adanya. */
class Galat(pesan: String, sebab: Throwable? = null) : Exception(pesan, sebab)

/** Daftar pekerjaan. Hanya disentuh dari thread utama, dan menjadi sumber data untuk tampilan. */
object Daftar {
    val utama = Handler(Looper.getMainLooper())
    val isi = LinkedHashMap<Int, Berkas>()
    var tingkat = Tingkat.SEIMBANG
    var pendengar: ((Map<String, Any?>) -> Unit)? = null
    /** Tampilan sedang terlihat oleh pengguna. */
    var terlihat = false
    private val nomor = AtomicInteger()
    private var kabarTerakhir = 0L
    private val kirim = Runnable {
        kabarTerakhir = SystemClock.uptimeMillis()
        pendengar?.invoke(peta())
    }

    fun idBaru() = nomor.incrementAndGet()

    fun peta(): Map<String, Any?> = mapOf("isi" to isi.values.map { it.peta() })

    /** Kabar yang berdekatan digabung, supaya tampilan tidak kewalahan saat banyak file kecil selesai beruntun. */
    fun kabari() {
        utama.removeCallbacks(kirim)
        utama.postAtTime(kirim, kabarTerakhir + 80)
    }

    /** Yang sedang berjalan dihentikan, yang masih antre dikeluarkan dari antrean. */
    fun batalkan(b: Berkas) {
        when (b.status) {
            Status.PROSES -> {
                b.batal = true
                b.tahap = kata("Membatalkan", "Canceling")
                b.hentikan?.invoke()
            }
            Status.ANTRE -> b.status = if (b.tugas == Tugas.UNDUH) Status.BATAL else Status.MENUNGGU
            else -> {}
        }
    }
}
