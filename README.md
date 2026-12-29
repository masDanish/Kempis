<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="gambar/sampul-gelap.png">
    <img src="gambar/sampul-terang.png" alt="Kempis: kompres, unduh, dan ubah format file di HP Android" width="100%">
  </picture>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-10%20ke%20atas-C2410C?style=flat-square&logo=android&logoColor=white" alt="Android 10 ke atas">
  <img src="https://img.shields.io/badge/Flutter-3.50-45454A?style=flat-square&logo=flutter&logoColor=white" alt="Flutter 3.50">
  <img src="https://img.shields.io/badge/Kotlin-2.4-45454A?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin 2.4">
  <img src="https://img.shields.io/badge/versi-1.1.0-45454A?style=flat-square" alt="Versi 1.1.0">
  <a href="LICENSE"><img src="https://img.shields.io/badge/lisensi-MIT-45454A?style=flat-square" alt="Lisensi MIT"></a>
</p>

**Kempis** adalah aplikasi Android berbahasa Indonesia untuk mengecilkan file, mengunduh video dari tautan, dan mengubah format file. Tanpa akun dan tanpa iklan. Kompres dan ubah format berjalan sepenuhnya di HP, jadi filenya tidak dikirim ke mana pun.

<p align="center">
  <a href="#kompres">Kompres</a> ·
  <a href="#unduh">Unduh</a> ·
  <a href="#ubah-format">Ubah format</a> ·
  <a href="#cara-kerjanya">Cara kerjanya</a> ·
  <a href="#membangun">Membangun</a> ·
  <a href="#lisensi">Lisensi</a>
</p>

## Kompres

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="gambar/kompres-gelap.png">
  <img src="gambar/kompres-terang.png" alt="Tiga layar kompres: memilih file dan mutunya, sedang berjalan, lalu hasilnya 79% lebih kecil" width="100%">
</picture>

Pilih satu file atau banyak sekaligus, sampai 5 GB per file. File asli tidak pernah diubah, dan hasil yang tidak lebih kecil tidak disimpan.

| Jenis file | Yang dilakukan |
|---|---|
| Foto | JPG tetap JPG. PNG, HEIC, dan lainnya menjadi WebP. Data foto dan arah putarnya dijaga |
| Video | HEVC lewat chip HP, atau H.264 bila HEVC tidak ada |
| Audio | AAC (M4A) |
| PDF | Gambar di dalamnya dikecilkan, tulisannya tetap tulisan. PDF terkunci atau bertanda tangan digital dilewati |
| Word, Excel, PowerPoint, ODF, EPUB | Foto di dalamnya dikecilkan, formatnya tetap |
| File lainnya | Menjadi ZIP tanpa kehilangan data |

Hasil yang terukur pada file uji:

| File uji | Asli | Hasil | Lebih kecil |
|---|--:|--:|--:|
| Rekaman WAV satu menit | 10,1 MB | 969 KB | 90% |
| Ijazah hasil pindai, PDF A4 300 dpi | 2,8 MB | 367 KB | 87% |
| Tangkapan layar PNG | 3,9 MB | 515 KB | 87% |
| Word berisi tiga foto 12 MP | 15,8 MB | 2,6 MB | 83% |
| Tabel CSV | 7,5 MB | 1,6 MB | 78% |
| Foto JPG 12 MP | 5,2 MB | 2,3 MB | 55% |

<sub>Mutu Seimbang, diukur dengan versi 1.1.0 di emulator Android 16. Hasil di file lain bergantung pada isinya.</sub>

## Unduh

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="gambar/unduh-gelap.png">
  <img src="gambar/unduh-terang.png" alt="Tiga layar unduh: menempel tautan, sedang mengunduh, lalu tiga file yang sudah terdownload" width="100%">
</picture>

Tempel tautannya di Kempis, atau ketuk **Bagikan** di YouTube, TikTok, dan aplikasi lain lalu pilih Kempis. Simpan sebagai video MP4 (terbaik, 1080p, 720p, 480p) atau suaranya saja (MP3, M4A).

- **Sudah dicoba:** YouTube, TikTok, Instagram, Facebook, X, Pinterest, SoundCloud, Bilibili, dan Bluesky
- **File biasa:** tautan langsung, Google Drive, dan Dropbox yang terbuka untuk umum juga bisa
- **Bersih:** TikTok diambil dari versi tanpa tanda air
- **Tidak bisa:** konten pribadi, berbayar, atau dibatasi usia, siaran langsung, dan situs yang meminta masuk akun

Bila sebuah situs berubah, pengunduhnya memperbarui diri lalu mencoba sekali lagi.

> [!IMPORTANT]
> Unduh hanya konten milik sendiri atau yang memang boleh disimpan. Banyak situs membatasi pengunduhan dalam ketentuannya.

## Ubah format

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="gambar/ubah-format-gelap.png">
  <img src="gambar/ubah-format-terang.png" alt="Tiga layar ubah format: memilih file, menentukan format tujuan PDF, lalu hasilnya siap dibagikan" width="100%">
</picture>

| Dari | Ke |
|---|---|
| PDF | DOCX, DOC, ODT, RTF, TXT, HTML, EPUB, MD, XLSX, CSV, PPTX, JPG, PNG |
| Word, ODT, RTF, HTML, Markdown, EPUB, teks polos | PDF, DOCX, DOC, ODT, RTF, TXT, HTML, EPUB, MD, JPG, PNG |
| Excel, ODS, CSV, TSV, JSON | PDF, XLSX, XLS, ODS, CSV, DOCX, HTML, JSON, JPG, PNG |
| PowerPoint, ODP | PDF, PPTX, PPT, ODP, DOCX, JPG, PNG, TXT |
| Visio, WMF, EMF, ODG, Publisher | PDF, PNG, JPG, SVG, ODG |
| Gambar, termasuk HEIC, RAW, PSD, SVG | JPG, PNG, PDF, WebP, AVIF, GIF, BMP, TIFF, ICO, DOCX. GIF dan WebP juga ke MP4 |
| Video | MP4, MKV, MOV, WebM, AVI, 3GP, WMV, FLV, MPG, GIF, MP3, M4A, WAV, FLAC, OGG, Opus |
| Audio | MP3, M4A, WAV, FLAC, OGG, Opus, AAC, WMA, AIFF, AMR, M4R |
| Subtitel | SRT, VTT, ASS, TXT |
| Arsip, termasuk RAR dan ISO | ZIP, 7Z, TGZ. Komik CBZ dan CBR juga ke PDF |

Format file dikenali dari isinya, bukan dari namanya. Dari 832 konversi uji di emulator Android 16, 818 berhasil. Sisanya memang tidak mungkin: arsip bersandi, dan video tanpa suara yang diminta menjadi audio.

PDF hasil pindai tetap berupa gambar, karena Kempis tidak membaca tulisan di dalam foto.

## Notifikasi

<img src="gambar/notifikasi.png" alt="Notifikasi Sudah terdownload untuk Faktur.csv, dengan tombol Buka dan Bagikan" width="420">

Setiap file yang selesai memunculkan notifikasi **Sudah terdownload**, dengan tombol Buka dan Bagikan. Hasilnya tersimpan di `Download/Kempis`.

## Cara kerjanya

Semua pekerjaan dijalankan layanan latar belakang di sisi Kotlin. Flutter hanya menampilkan daftarnya.

```mermaid
flowchart LR
    A["Tampilan<br>Flutter"] <--> B["Layanan<br>latar belakang"]
    B --> C["Kompres<br>Media3, PDFBox"]
    B --> D["Unduh<br>yt-dlp, FFmpeg"]
    B --> E["Ubah format<br>LibreOffice, FFmpeg, libarchive"]
    C --> F["Download/Kempis<br>dan notifikasi"]
    D --> F
    E --> F
```

<details>
<summary>Isi kode</summary>

| Berkas | Isinya |
|---|---|
| `lib/` | Tampilan: `main.dart` halaman, `baris.dart` satu file di daftar, `bagian.dart` potongan bersama, `mesin.dart` gambar mesin, `tema.dart` warna dan huruf, `model.dart` data dan format angka |
| `android/app/src/main/kotlin/com/kempis/app/` | Seluruh pekerjaan, dirinci di bawah |
| `Model.kt`, `Alat.kt` | Setelan mutu, daftar file, baca-tulis file, nama hasil, dan pemeriksaan ruang |
| `LayananKerja.kt`, `Pemberitahuan.kt`, `MainActivity.kt` | Antrean dan pembatalan, notifikasi, lalu pemilih file, buka, dan bagikan |
| `Kompres.kt` | Kompres, bersama `Gambar.kt`, `Media.kt`, `Dokumen.kt`, dan `Arsip.kt` |
| `Unduh.kt` | Tautan langsung, yt-dlp, dan pesan kesalahannya |
| `Ubah.kt` | Ubah format, bersama `UbahDokumen.kt`, `UbahPdf.kt`, `UbahGambar.kt`, `UbahMedia.kt`, dan `UbahArsip.kt`. Daftar formatnya di `Format.kt`, pengenal isi file di `Kenali.kt` |
| `Kantor.kt`, `MesinKantor.kt`, `Ffmpeg.kt` | LibreOffice di proses terpisah, dan FFmpeg |
| `pdf/`, `tabel/` | Membaca PDF dan menyusunnya kembali menjadi paragraf, tabel, dan salindia, lalu CSV dan lembar kerja |
| `android/app/src/main/cpp/` | Jembatan C++ ke LibreOffice |
| `alat/siapkan-mesin.ps1` | Mengambil pustaka LibreOffice |

</details>

## Membangun

Butuh Windows dengan PowerShell, Flutter 3.50 atau lebih baru, dan Android SDK 36.

```powershell
git clone https://github.com/masDanish/Kempis.git
cd Kempis
powershell -ExecutionPolicy Bypass -File alat\siapkan-mesin.ps1
flutter build apk --release --target-platform android-arm64
```

- `siapkan-mesin.ps1` cukup dijalankan sekali. Skrip ini mengunduh LibreOffice dari F-Droid (sekitar 175 MB, menjadi 340 MB setelah dibuka) dan mencocokkan sidiknya.
- Untuk HP lama 32-bit, ganti `android-arm64` menjadi `android-arm`.
- APK-nya sekitar 157 MB, karena LibreOffice, FFmpeg, dan Python ikut di dalamnya.
- APK ditandatangani dengan kunci debug komputer yang membangunnya. Untuk disebarkan luas, buat kunci rilis sendiri.

> [!TIP]
> Simpan folder kodenya di luar OneDrive, supaya ribuan berkas bangunan tidak ikut disinkronkan.

## Lisensi

Kode Kempis bersumber terbuka dengan lisensi [MIT](LICENSE). Siapa pun boleh memakai, mengubah, dan menyebarkannya, asalkan pemberitahuan hak ciptanya disertakan.

Komponen pihak lain tetap memakai lisensinya masing-masing:

| Komponen | Dipakai untuk | Lisensi |
|---|---|---|
| [LibreOffice](https://www.libreoffice.org) 26.8.4.1 | Dokumen, tabel, salindia | MPL 2.0, termasuk berkasnya di `cpp/LibreOfficeKit` dan `java/org/libreoffice`. Dua setelan bawaannya diubah oleh skrip penyiap |
| [yt-dlp](https://github.com/yt-dlp/yt-dlp) 2026.12.12 | Unduhan | Unlicense |
| [youtubedl-android](https://github.com/JunkFood02/youtubedl-android) 0.18.1 beserta FFmpeg dan Python | Unduhan, video, audio | GPL 3.0, Python sendiri PSF |
| [PDFBox untuk Android](https://github.com/TomRoush/PdfBox-Android) 2.0.27.0 | Membaca dan menulis PDF | Apache 2.0 |
| [libarchive-android](https://github.com/zhanghai/libarchive-android) 1.1.6 | Arsip | Apache 2.0, libarchive sendiri BSD |
| [Media3](https://github.com/androidx/media), ExifInterface | Kompres video, data foto | Apache 2.0 |
| [Instrument Sans](https://github.com/Instrument/instrument-sans), [Geist Mono](https://github.com/vercel/geist-font) | Huruf | OFL 1.1 |
| [Lucide](https://lucide.dev) | Ikon | ISC |

> [!NOTE]
> APK yang sudah jadi memuat youtubedl-android dan FFmpeg yang berlisensi GPL 3.0. Karena itu, APK-nya disebarkan menurut [GPL 3.0](assets/lisensi/GPL-3.0.txt), termasuk kewajiban menyediakan kode sumbernya.

---

<sub>Kempis tidak berafiliasi dengan YouTube, TikTok, Instagram, Facebook, atau situs lain yang disebut di atas. Nama file di gambar hanya contoh.</sub>
