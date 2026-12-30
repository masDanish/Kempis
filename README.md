<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="gambar/sampul-gelap.png">
    <img src="gambar/sampul-terang.png" alt="Kempis: compress, download, and convert files" width="100%">
  </picture>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-10%20and%20up-C2410C?style=flat-square&logo=android&logoColor=white" alt="Android 10 and up">
  <img src="https://img.shields.io/badge/Windows-10%20and%2011-C2410C?style=flat-square" alt="Windows 10 and 11">
  <img src="https://img.shields.io/badge/Flutter-3.50-45454A?style=flat-square&logo=flutter&logoColor=white" alt="Flutter 3.50">
  <img src="https://img.shields.io/badge/Kotlin-2.4-45454A?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin 2.4">
  <img src="https://img.shields.io/badge/version-1.3.0-45454A?style=flat-square" alt="Version 1.3.0">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-45454A?style=flat-square" alt="MIT license"></a>
</p>

**Kempis** is an app for Android and Windows that shrinks files, downloads videos from links, and converts file formats. No account and no ads. Compressing and converting run entirely on your own phone or computer, so your files are never sent anywhere. The app is available in English and Indonesian.

<p align="center">
  <a href="https://github.com/masDanish/Kempis/releases/latest"><b>Get Kempis</b></a> ·
  <a href="#compress">Compress</a> ·
  <a href="#download">Download</a> ·
  <a href="#convert">Convert</a> ·
  <a href="#kempis-for-windows">Kempis for Windows</a> ·
  <a href="#how-it-works">How it works</a> ·
  <a href="#building">Building</a> ·
  <a href="#license">License</a>
</p>

## Compress

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="gambar/kompres-gelap.png">
  <img src="gambar/kompres-terang.png" alt="Three compress screens: choosing files and quality, working, then results that are 79% smaller" width="100%">
</picture>

Choose one file or many at once, up to 5 GB each. The original is never changed, and a result that isn't smaller is not saved.

| File type | What happens |
|---|---|
| Photos | JPG stays JPG. PNG, HEIC, and others become WebP. Photo details and rotation are kept |
| Video | HEVC on the phone's own chip, or H.264 when HEVC isn't available |
| Audio | AAC (M4A) |
| PDF | Pictures inside are shrunk, text stays text. Locked or digitally signed PDFs are skipped |
| Word, Excel, PowerPoint, ODF, EPUB | Photos inside are shrunk, the format stays the same |
| Everything else | Becomes a ZIP with no data lost |

Measured on test files:

| Test file | Original | Result | Smaller by |
|---|--:|--:|--:|
| One-minute WAV recording | 10.1 MB | 969 KB | 90% |
| Scanned diploma, A4 PDF at 300 dpi | 2.8 MB | 367 KB | 87% |
| PNG screenshot | 3.9 MB | 515 KB | 87% |
| Word document with three 12 MP photos | 15.8 MB | 2.6 MB | 83% |
| CSV table | 7.5 MB | 1.6 MB | 78% |
| 12 MP JPG photo | 5.2 MB | 2.3 MB | 55% |

<sub>Balanced quality, measured with version 1.1.0 on an Android 16 emulator. Results for other files depend on what is in them.</sub>

## Download

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="gambar/unduh-gelap.png">
  <img src="gambar/unduh-terang.png" alt="Three download screens: pasting a link, downloading, then three saved files" width="100%">
</picture>

Paste a link into Kempis, or tap **Share** in YouTube, TikTok, and other apps, then choose Kempis. Save it as an MP4 video (best, 1080p, 720p, 480p) or just the sound (MP3, M4A).

- **Tried so far:** YouTube, TikTok, Instagram, Facebook, X, Pinterest, SoundCloud, Bilibili, and Bluesky
- **Regular files:** direct links and public Google Drive and Dropbox files work too
- **Clean:** TikTok videos come from the version without a watermark
- **Not possible:** private, paid, or age-restricted content, live streams, and sites that ask you to sign in

When a site changes, the downloader updates itself and tries once more.

> [!IMPORTANT]
> Only download content that is yours or that you are allowed to save. Many sites restrict downloading in their terms.

## Convert

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="gambar/ubah-format-gelap.png">
  <img src="gambar/ubah-format-terang.png" alt="Three convert screens: choosing files, picking a format for a PDF, then results ready to share" width="100%">
</picture>

| From | To |
|---|---|
| PDF | DOCX, DOC, ODT, RTF, TXT, HTML, EPUB, MD, XLSX, CSV, PPTX, JPG, PNG |
| Word, ODT, RTF, HTML, Markdown, EPUB, plain text | PDF, DOCX, DOC, ODT, RTF, TXT, HTML, EPUB, MD, JPG, PNG |
| Excel, ODS, CSV, TSV, JSON | PDF, XLSX, XLS, ODS, CSV, DOCX, HTML, JSON, JPG, PNG |
| PowerPoint, ODP | PDF, PPTX, PPT, ODP, DOCX, JPG, PNG, TXT |
| Visio, WMF, EMF, ODG, Publisher | PDF, PNG, JPG, SVG, ODG |
| Images, including HEIC, RAW, PSD, SVG | JPG, PNG, PDF, WebP, AVIF, GIF, BMP, TIFF, ICO, DOCX. GIF and WebP also to MP4 |
| Video | MP4, MKV, MOV, WebM, AVI, 3GP, WMV, FLV, MPG, GIF, MP3, M4A, WAV, FLAC, OGG, Opus |
| Audio | MP3, M4A, WAV, FLAC, OGG, Opus, AAC, WMA, AIFF, AMR, M4R |
| Subtitles | SRT, VTT, ASS, TXT |
| Archives, including RAR and ISO | ZIP, 7Z, TGZ. CBZ and CBR comics also to PDF |

Kempis recognizes a file by its contents, not by its name. Out of 832 test conversions on an Android 16 emulator, 818 succeeded. The rest can't be done at all: password-protected archives, and videos without sound that were asked to become audio.

A scanned PDF stays a picture, because Kempis doesn't read text inside photos.

## Notifications

<img src="gambar/notifikasi.png" alt="Saved notification for Invoice.xlsx, with Open and Share buttons" width="420">

Every finished file brings up a **Saved** notification with Open and Share buttons. Results are saved in `Download/Kempis`.

## Language

Kempis follows your device: Indonesian on a device set to Indonesian, English everywhere else. To choose it yourself, tap the language icon at the top of the Android app, or the language button at the bottom of the sidebar on Windows.

## Kempis for Windows

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="gambar/windows-kompres-gelap.png">
  <img src="gambar/windows-kompres-terang.png" alt="The Kempis window on Windows: the file list in the middle, quality and space saved on the right" width="100%">
</picture>

It does the same work as the Android version, with a layout made for a wide screen, a mouse, and a keyboard.

- **Drag and drop** files or folders onto the window, or paste with `Ctrl+V`
- **Right-click** a row to open its result, show it in its folder, or remove it from the list
- **Shortcuts:** `Ctrl+1`, `2`, `3` switch pages, `Ctrl+O` adds files, `Ctrl+Enter` starts
- **Progress** shows on the taskbar, and a **Saved** notification appears when a file is done
- Results are saved in `Downloads\Kempis`, and you can choose another folder

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="gambar/windows-ubah-gelap.png">
  <img src="gambar/windows-ubah-terang.png" alt="The Convert page on Windows, where every file has its own target format" width="100%">
</picture>

It needs 64-bit Windows 10 version 1809 or later, or Windows 11, and about 1.3 GB of space. Out of 751 test conversions on Windows 11, 737 succeeded. The rest can't be done at all, just like on Android. Videos are compressed to H.264 (HDR videos to HEVC) so they play right away.

> [!NOTE]
> The installer isn't digitally signed yet, so Windows SmartScreen may show a warning. Choose **More info**, then **Run anyway**.

## How it works

On Android, a background service on the Kotlin side does all the work. Flutter only shows the list. On Windows, the same Kotlin code runs as a separate program next to the window.

```mermaid
flowchart LR
    A["Interface<br>Flutter"] <--> B["Background<br>service"]
    B --> C["Compress<br>Media3, PDFBox"]
    B --> D["Download<br>yt-dlp, FFmpeg"]
    B --> E["Convert<br>LibreOffice, FFmpeg, libarchive"]
    C --> F["Download/Kempis<br>and notification"]
    D --> F
    E --> F
```

<details>
<summary>What's in the code</summary>

File names, identifiers, and comments in the code are in Indonesian.

| File | What it holds |
|---|---|
| `lib/` | Interface: `main.dart` pages, `baris.dart` one file in the list, `bagian.dart` shared pieces, `mesin.dart` the machine drawings, `tema.dart` colors and type, `model.dart` data and number formats, `bahasa.dart` the language choice |
| `android/app/src/main/kotlin/com/kempis/app/` | All the work, detailed below |
| `Model.kt`, `Alat.kt` | Quality settings, the file list, reading and writing files, result names, and space checks |
| `Bahasa.kt`, `Pilihan.kt` | English and Indonesian messages, and the saved language choice |
| `LayananKerja.kt`, `Pemberitahuan.kt`, `MainActivity.kt` | The queue and canceling, notifications, then the file picker, open, and share |
| `Kompres.kt` | Compressing, with `Gambar.kt`, `Media.kt`, `Dokumen.kt`, and `Arsip.kt` |
| `Unduh.kt` | Direct links, yt-dlp, and its error messages |
| `Ubah.kt` | Converting, with `UbahDokumen.kt`, `UbahPdf.kt`, `UbahGambar.kt`, `UbahMedia.kt`, and `UbahArsip.kt`. The format list is in `Format.kt`, and file recognition is in `Kenali.kt` |
| `Kantor.kt`, `MesinKantor.kt`, `Ffmpeg.kt` | LibreOffice in a separate process, and FFmpeg |
| `pdf/`, `tabel/` | Reads PDFs and rebuilds them as paragraphs, tables, and slides, plus CSV and spreadsheets |
| `android/app/src/main/cpp/` | The C++ bridge to LibreOffice |
| `alat/siapkan-mesin.ps1` | Fetches the LibreOffice libraries for Android |
| `lib/desktop/` | Windows interface: `aplikasi.dart` the window and its pages, `tabel.dart` the file list, `kendali.dart` buttons and choices, `mesin_kerja.dart` the link to the engine |
| `mesin-windows/` | The Windows engine. The Kotlin code from Android is copied at build time, then its Android parts are replaced by `src/main/kotlin/android/` and `src/main/kotlin/kempis/` |
| `windows/` | The Windows window: dialogs, drag and drop, notifications, and the taskbar are in `runner/jendela.cpp`. The installer is `pemasang.iss` |
| `alat/siapkan-windows.ps1` | Puts together the Windows engine and its components |

</details>

## Building

### Android

You need Windows with PowerShell, Flutter 3.50 or later, and Android SDK 36.

```powershell
git clone https://github.com/masDanish/Kempis.git
cd Kempis
powershell -ExecutionPolicy Bypass -File alat\siapkan-mesin.ps1
flutter build apk --release --target-platform android-arm64
```

- Run `siapkan-mesin.ps1` just once. It downloads LibreOffice from F-Droid (about 175 MB, 340 MB unpacked) and checks its fingerprint.
- For older 32-bit phones, change `android-arm64` to `android-arm`.
- The APK is about 157 MB, because LibreOffice, FFmpeg, and Python are inside it.
- The APK is signed with the debug key of the computer that builds it. To distribute it widely, create your own release key.

### Windows

You need Visual Studio with the C++ desktop components, JDK 21, FFmpeg (`winget install Gyan.FFmpeg`), and [Inno Setup](https://jrsoftware.org/isinfo.php) 7.

```powershell
powershell -ExecutionPolicy Bypass -File alat\siapkan-windows.ps1 -Jdk "C:\path\to\jdk-21"
flutter build windows --release
ISCC.exe windows\pemasang.iss
```

`siapkan-windows.ps1` downloads LibreOffice, yt-dlp, and Deno (about 430 MB), checks their fingerprints, then builds the engine in a temporary folder. The installer appears in `build\pemasang`.

> [!TIP]
> Keep the code outside OneDrive, so thousands of build files aren't synced.

## License

Kempis is open source under the [MIT](LICENSE) license. Anyone may use, change, and share it, as long as the copyright notice is included.

Third-party components keep their own licenses:

| Component | Used for | License |
|---|---|---|
| [LibreOffice](https://www.libreoffice.org) 26.8.4.1 | Documents, tables, slides | MPL 2.0, including its files in `cpp/LibreOfficeKit` and `java/org/libreoffice`. The setup script changes two of its default settings |
| [yt-dlp](https://github.com/yt-dlp/yt-dlp) 2026.12.12 | Downloads | Unlicense |
| [youtubedl-android](https://github.com/JunkFood02/youtubedl-android) 0.18.1 with FFmpeg and Python | Downloads, video, audio | GPL 3.0, Python itself PSF |
| [PDFBox for Android](https://github.com/TomRoush/PdfBox-Android) 2.0.27.0 | Reading and writing PDF | Apache 2.0 |
| [libarchive-android](https://github.com/zhanghai/libarchive-android) 1.1.6 | Archives | Apache 2.0, libarchive itself BSD |
| [PDFBox](https://pdfbox.apache.org) 2.0.35, [JNA](https://github.com/java-native-access/jna) | PDF and Windows libraries, Windows version only | Apache 2.0 |
| [FFmpeg](https://www.gyan.dev/ffmpeg/builds/) 9.1 built by gyan.dev | Video, audio, images, Windows version only | GPL 3.0 |
| [Deno](https://github.com/denoland/deno) 2.9.10 | Used by yt-dlp, Windows version only | MIT |
| [OpenJDK](https://github.com/microsoft/openjdk-jdk21u) 21 built by Microsoft | Runs the Windows engine | GPL 2.0 with Classpath Exception |
| [Media3](https://github.com/androidx/media), ExifInterface | Compressing video, photo details | Apache 2.0 |
| [Instrument Sans](https://github.com/Instrument/instrument-sans), [Geist Mono](https://github.com/vercel/geist-font) | Typefaces | OFL 1.1 |
| [Lucide](https://lucide.dev) | Icons | ISC |

> [!NOTE]
> The finished APK contains youtubedl-android and FFmpeg, which are licensed under GPL 3.0. The Windows installer contains FFmpeg, also under GPL 3.0. Both are therefore distributed under [GPL 3.0](assets/lisensi/GPL-3.0.txt), including its duty to provide the source code.

---

<sub>Kempis is not affiliated with YouTube, TikTok, Instagram, Facebook, or any other site mentioned above. File names in the pictures are only examples.</sub>
