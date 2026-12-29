package com.kempis.app

/** Memilih mesin yang tepat untuk satu pekerjaan ubah format. */
object Ubah {
    fun jalankan(k: Kerja): List<Hasil> {
        val e = k.berkas.ext
        if (k.berkas.ukuran == 0L) throw Galat("File ini kosong.")
        if (e == Kenali.TERKUNCI) throw Galat("Dokumen ini dikunci dengan sandi. Buka kuncinya dulu, lalu coba lagi.")
        if (k.berkas.ke !in Format.tujuan(e)) throw Galat("Pilih dulu format tujuannya.")
        return when (e) {
            "pdf" -> UbahPdf.jalankan(k, k.salinan(akhir = 0.03f), k.berkas.ke)
            in Format.GAMBAR -> UbahGambar.jalankan(k)
            in Format.VIDEO, in Format.AUDIO, in Format.SUBTITEL -> UbahMedia.jalankan(k)
            in Format.ARSIP -> UbahArsip.jalankan(k)
            else -> UbahDokumen.jalankan(k)
        }
    }
}
