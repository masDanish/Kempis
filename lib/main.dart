import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import 'bahasa.dart';
import 'bagian.dart';
import 'baris.dart';
import 'desktop/aplikasi.dart';
import 'mesin.dart';
import 'model.dart';
import 'tema.dart';

const _daftar = EventChannel('kempis/daftar');

/// Komponen di luar paket Flutter: namanya, keterangan sumbernya, dan berkas teks lisensinya.
List<(String, String, String)> get _komponen => [
  ('Instrument Sans', '', 'InstrumentSans-OFL.txt'),
  ('Geist Mono', '', 'GeistMono-OFL.txt'),
  ('Lucide', '', 'lucide-ISC.txt'),
  (
    'LibreOffice',
    kata(
      'Versi 26.8.4.1 untuk Android, dipakai mengubah dokumen. Lisensinya Mozilla Public License 2.0, teksnya ada di https://mozilla.org/MPL/2.0/\n\n'
          'Kode sumbernya ada di https://www.libreoffice.org/about-us/source-code/\n\n'
          'Dua setelan bawaannya diubah: peringatan saat menyimpan CSV dimatikan, dan halaman HTML dibuka sebagai dokumen biasa.',
      'Version 26.8.4.1 for Android, used to convert documents. Licensed under the Mozilla Public License 2.0, available at https://mozilla.org/MPL/2.0/\n\n'
          'The source code is at https://www.libreoffice.org/about-us/source-code/\n\n'
          'Two default settings were changed: the warning when saving CSV is turned off, and HTML pages open as regular documents.',
    ),
    '',
  ),
  (
    'yt-dlp',
    '${kata('Dipakai mengunduh dari situs video. Dilepas ke domain publik lewat Unlicense', 'Used to download from video sites. Released into the public domain under the Unlicense')}, https://github.com/yt-dlp/yt-dlp',
    '',
  ),
  (
    kata('youtubedl-android, FFmpeg, dan Python', 'youtubedl-android, FFmpeg, and Python'),
    kata(
      'Dipakai menjalankan yt-dlp serta mengolah video dan audio. Kode sumbernya ada di https://github.com/JunkFood02/youtubedl-android dan https://ffmpeg.org',
      'Used to run yt-dlp and to process video and audio. The source code is at https://github.com/JunkFood02/youtubedl-android and https://ffmpeg.org',
    ),
    'GPL-3.0.txt',
  ),
  (kata('PDFBox untuk Android, Media3, ExifInterface, dan libarchive-android', 'PDFBox for Android, Media3, ExifInterface, and libarchive-android'), '', 'Apache-2.0.txt'),
  ('libarchive', '', 'libarchive-BSD.txt'),
];

Future<void> main(List<String> arg) async {
  WidgetsFlutterBinding.ensureInitialized();
  if (Platform.isWindows) return mulaiDesktop(arg);
  pilihanBahasa = await perintah.invokeMethod<String>('bahasa') ?? '';
  // Bahasa HP bisa diganti selagi aplikasi terbuka.
  ikutiPerangkat(() => perintah.invokeMethod('bahasa'));
  LicenseRegistry.addLicense(() async* {
    for (final (nama, sumber, berkas) in _komponen) {
      final teks = berkas.isEmpty ? '' : await rootBundle.loadString('assets/lisensi/$berkas');
      yield LicenseEntryWithLineBreaks([nama], [sumber, teks].where((t) => t.isNotEmpty).join('\n\n'));
    }
  });
  runApp(const Aplikasi());
}

class Aplikasi extends StatelessWidget {
  const Aplikasi({super.key});

  @override
  Widget build(BuildContext context) => MaterialApp(
    title: 'Kempis',
    debugShowCheckedModeBanner: false,
    // Menu salin-tempel dan halaman lisensi bawaan ikut bahasa yang dipilih.
    locale: bahasaKini,
    supportedLocales: const [Locale('id'), Locale('en')],
    localizationsDelegates: GlobalMaterialLocalizations.delegates,
    theme: tema(Brightness.light),
    darkTheme: tema(Brightness.dark),
    home: const Beranda(),
  );
}

class Beranda extends StatefulWidget {
  const Beranda({super.key});

  @override
  State<Beranda> createState() => _BerandaState();
}

class _BerandaState extends State<Beranda> {
  final _aliran = _daftar.receiveBroadcastStream().map((e) => Keadaan.dari(e as Map));
  final _tautan = TextEditingController();
  var _tab = Tugas.kompres;
  var _tingkat = Tingkat.seimbang;
  var _simpan = Simpan.p1080;
  Map<String, List<String>> _format = const {};

  @override
  void initState() {
    super.initState();
    perintah.setMethodCallHandler((c) async {
      switch (c.method) {
        case 'tautan':
          _terima(await perintah.invokeMethod<String>('tautanMasuk') ?? c.arguments as String?);
        case 'tidakAdaAplikasi':
          _pesan(kata('Belum ada aplikasi yang bisa membuka file ini', 'No app can open this file yet'));
      }
    });
    _mulai();
  }

  Future<void> _mulai() async {
    final f = await perintah.invokeMapMethod<String, List>('format');
    if (mounted && f != null) setState(() => _format = {for (final e in f.entries) e.key: e.value.cast<String>()});
    _terima(await perintah.invokeMethod<String>('tautanMasuk'));
  }

  @override
  void dispose() {
    perintah.setMethodCallHandler(null);
    _tautan.dispose();
    super.dispose();
  }

  /// Tautan dari tombol Bagikan di aplikasi lain.
  void _terima(String? t) {
    if (!mounted || t == null) return;
    setState(() {
      _tab = Tugas.unduh;
      _tautan.text = t;
    });
  }

  void _pesan(String t) => ScaffoldMessenger.of(context)
    ..hideCurrentSnackBar()
    ..showSnackBar(SnackBar(content: Text(t), duration: const Duration(seconds: 6), showCloseIcon: true));

  Future<void> _pilih() async {
    final r = await perintah.invokeMapMethod<String, List>('pilih', {'tugas': _tab.name});
    if (!mounted || r == null) return;
    for (final (kunci, awalan) in [
      ('terlaluBesar', kata('Lebih dari 5 GB, tidak ditambahkan', 'Larger than 5 GB, not added')),
      ('tidakTerbaca', kata('Tidak bisa dibaca', "Can't be read")),
      ('belumDidukung', kata('Formatnya belum bisa diubah', "This format can't be converted yet")),
    ]) {
      final n = r[kunci] ?? const [];
      if (n.isNotEmpty) return _pesan('$awalan: ${n.join(', ')}');
    }
  }

  Future<void> _unduh() async {
    FocusScope.of(context).unfocus();
    final galat = await perintah.invokeMethod<String>('unduh', {'tautan': _tautan.text, 'ke': _simpan.kunci});
    if (!mounted) return;
    if (galat != null) return _pesan(galat);
    setState(_tautan.clear);
  }

  Future<void> _tempel() async {
    final t = await perintah.invokeMethod<String>('tempel');
    if (!mounted) return;
    if (t == null) return _pesan(kata('Belum ada tautan yang disalin', 'No link has been copied yet'));
    setState(() => _tautan.text = t);
  }

  Future<void> _bahasa() async {
    final w = context.w;
    final b = await showModalBottomSheet<String>(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      backgroundColor: w.kartu,
      elevation: 0,
      shape: const RoundedRectangleBorder(borderRadius: BorderRadius.vertical(top: Radius.circular(20))),
      sheetAnimationStyle: const AnimationStyle(duration: Duration(milliseconds: 320), curve: lengkung),
      builder: (context) => const _PilihBahasa(),
    );
    if (b == null || b == pilihanBahasa) return;
    // Pesan yang masih tampil ditulis dalam bahasa sebelumnya.
    if (mounted) ScaffoldMessenger.of(context).hideCurrentSnackBar();
    gantiBahasa(b);
    await perintah.invokeMethod('bahasa', {'pilihan': b});
  }

  Future<void> _tujuan(Berkas b, List<Berkas> isi) async {
    final lain = [...isi.where((x) => x.id != b.id && x.ext == b.ext && x.status == Status.menunggu)];
    final r = await pilihTujuan(context, b, _format[b.ext] ?? const [], lain.length);
    if (r == null) return;
    final (ke, semua) = r;
    await perintah.invokeMethod('ke', {
      'ke': ke,
      'ids': [b.id, if (semua) ...lain.map((x) => x.id)],
    });
  }

  @override
  Widget build(BuildContext context) => StreamBuilder<Keadaan>(
    stream: _aliran,
    builder: (context, snap) {
      final k = snap.data ?? const Keadaan([]);
      final isi = k.untuk(_tab);
      final w = context.w;
      return AnnotatedRegion<SystemUiOverlayStyle>(
        value: (Theme.of(context).brightness == Brightness.dark ? SystemUiOverlayStyle.light : SystemUiOverlayStyle.dark).copyWith(
          statusBarColor: Colors.transparent,
          systemNavigationBarColor: w.kartu,
        ),
        child: Scaffold(
          body: SafeArea(
            bottom: false,
            child: Column(
              children: [
                _Kepala(
                  bersihkan: isi.any((b) => !b.aktif) ? () => perintah.invokeMethod('hapus', {'tugas': _tab.name}) : null,
                  folder: () => perintah.invokeMethod('folder'),
                  bahasa: _bahasa,
                ),
                Expanded(
                  child: AnimatedSwitcher(
                    duration: const Duration(milliseconds: 160),
                    switchInCurve: lengkung,
                    transitionBuilder: (anak, a) => FadeTransition(opacity: a, child: anak),
                    child: KeyedSubtree(key: ValueKey(_tab), child: _halaman(isi)),
                  ),
                ),
              ],
            ),
          ),
          bottomNavigationBar: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              ?_aksi(isi),
              _Navigasi(
                aktif: _tab,
                berjalan: {for (final b in k.semua) if (b.aktif) b.tugas},
                pindah: (t) => setState(() => _tab = t),
              ),
            ],
          ),
        ),
      );
    },
  );

  Widget _halaman(List<Berkas> isi) => switch (_tab) {
    Tugas.kompres => isi.isEmpty ? _Kosong(Tugas.kompres, pilih: _pilih) : _daftarKompres(isi),
    Tugas.unduh => _halamanUnduh(isi),
    Tugas.ubah => isi.isEmpty ? _Kosong(Tugas.ubah, pilih: _pilih) : _daftarBerkas(isi, const []),
  };

  Widget _daftarKompres(List<Berkas> isi) => _daftarBerkas(isi, [
    if (isi.yang(Status.selesai).isNotEmpty) _Ringkasan(isi),
    if (isi.yang(Status.menunggu).isNotEmpty) ...[
      Pilihan(semua: Tingkat.values, nilai: _tingkat, nama: (t) => t.judul, ubah: (t) => setState(() => _tingkat = t)),
      Padding(
        padding: const EdgeInsets.fromLTRB(4, 8, 4, 0),
        child: Text(_tingkat.jelas, style: Teks.keterangan.copyWith(color: context.w.kedua)),
      ),
    ],
  ]);

  Widget _daftarBerkas(List<Berkas> isi, List<Widget> atas) => _gulir([...atas, if (atas.isNotEmpty) const SizedBox(height: 16)], isi);

  /// Bagian atas halaman, lalu baris-barisnya dalam satu kartu. Hanya baris yang terlihat yang dibuat,
  /// jadi ratusan file tetap ringan.
  Widget _gulir(List<Widget> atas, List<Berkas> isi) => CustomScrollView(
    keyboardDismissBehavior: ScrollViewKeyboardDismissBehavior.onDrag,
    slivers: [
      SliverPadding(padding: const EdgeInsets.fromLTRB(16, 8, 16, 0), sliver: SliverList.list(children: atas)),
      SliverPadding(
        padding: const EdgeInsets.fromLTRB(16, 0, 16, 24),
        sliver: DecoratedSliver(
          decoration: BoxDecoration(
            color: context.w.kartu,
            borderRadius: BorderRadius.circular(16),
            border: isi.isEmpty ? null : Border.all(color: context.w.garis),
          ),
          sliver: SliverList.separated(
            itemCount: isi.length,
            separatorBuilder: (context, _) => Divider(height: 1, thickness: 1, indent: 76, color: context.w.garis),
            itemBuilder: (context, i) {
              final b = isi[i];
              return Material(
                key: ValueKey(b.id),
                type: MaterialType.transparency,
                child: Baris(
                  b,
                  pesan: _pesan,
                  sudut: BorderRadius.vertical(
                    top: Radius.circular(i == 0 ? 16 : 0),
                    bottom: Radius.circular(i == isi.length - 1 ? 16 : 0),
                  ),
                  pilihFormat: b.tugas == Tugas.ubah && b.ext != 'terkunci' ? () => _tujuan(b, isi) : null,
                ),
              );
            },
          ),
        ),
      ),
    ],
  );

  Widget _halamanUnduh(List<Berkas> isi) {
    final w = context.w;
    return _gulir(
      [
        if (isi.isEmpty) const _Pembuka(Tugas.unduh),
        TextField(
          controller: _tautan,
          onChanged: (_) => setState(() {}),
          onSubmitted: (_) => _unduh(),
          keyboardType: TextInputType.url,
          textInputAction: TextInputAction.go,
          autocorrect: false,
          style: Teks.isi.copyWith(color: w.tulisan),
          decoration: InputDecoration(
            hintText: kata('Tautan video', 'Video link'),
            hintStyle: Teks.isi.copyWith(color: w.redup),
            filled: true,
            fillColor: w.kartu,
            contentPadding: const EdgeInsets.fromLTRB(16, 14, 8, 14),
            enabledBorder: OutlineInputBorder(borderRadius: BorderRadius.circular(10), borderSide: BorderSide(color: w.tulisan.withValues(alpha: .16))),
            focusedBorder: OutlineInputBorder(borderRadius: BorderRadius.circular(10), borderSide: BorderSide(color: w.tulisan, width: 1.5)),
            suffixIcon: _tautan.text.isEmpty && context.hurufBesar
                ? TombolIkon(Ikon.tempel, kata('Tempel tautan', 'Paste link'), _tempel, warna: w.tulisan)
                : _tautan.text.isEmpty
                ? TextButton.icon(
                    onPressed: _tempel,
                    icon: const Icon(Ikon.tempel, size: 18),
                    label: Text(kata('Tempel', 'Paste')),
                    style: TextButton.styleFrom(
                      foregroundColor: w.tulisan,
                      textStyle: Teks.keterangan.copyWith(fontWeight: FontWeight.w500, fontFamily: 'Instrument Sans'),
                      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(8)),
                    ),
                  )
                : TombolIkon(Ikon.tutup, kata('Kosongkan tautan', 'Clear link'), () => setState(_tautan.clear)),
          ),
        ),
        const SizedBox(height: 12),
        Pilihan(
          semua: Simpan.values,
          nilai: _simpan,
          nama: (s) => s.judul,
          ubah: (s) {
            // Papan ketik ditutup supaya tombol Unduh kelihatan.
            FocusScope.of(context).unfocus();
            setState(() => _simpan = s);
          },
        ),
        Padding(
          padding: const EdgeInsets.fromLTRB(4, 8, 4, 16),
          child: Text(_simpan.jelas, style: Teks.keterangan.copyWith(color: w.kedua)),
        ),
        Tombol(kata('Unduh', 'Download'), _unduh, ikon: Ikon.unduh),
        const SizedBox(height: 24),
        if (isi.isEmpty)
          _Keterangan([
            (kata('Lebih cepat', 'Faster'), kata('Di YouTube, TikTok, atau aplikasi lain, ketuk Bagikan lalu pilih Kempis', 'In YouTube, TikTok, or another app, tap Share, then choose Kempis')),
            (kata('Tautan file biasa', 'Regular file links'), kata('File langsung, Google Drive, dan Dropbox yang dibagikan umum juga bisa, sampai 5 GB', 'Direct files and public Google Drive or Dropbox links work too, up to 5 GB')),
            (kata('Hak cipta', 'Copyright'), kata('Unduh konten milik sendiri atau yang memang boleh disimpan', 'Download your own content, or content you are allowed to save')),
          ]),
        if (isi.isEmpty) const _Lisensi(),
      ],
      [...isi.reversed],
    );
  }

  /// Tombol utama halaman, selalu di tempat yang sama di atas navigasi.
  Widget? _aksi(List<Berkas> isi) {
    if (_tab == Tugas.unduh || isi.isEmpty) return null;
    final menunggu = isi.yang(Status.menunggu).length, jadi = isi.yang(Status.selesai);
    final kerja = _tab == Tugas.kompres ? kata('Kompres', 'Compress') : kata('Ubah', 'Convert');
    final Widget? utama;
    if (menunggu > 0) {
      utama = Tombol('$kerja ${jumlahFile(menunggu)}', () => perintah.invokeMethod('mulai', {'tugas': _tab.name, 'tingkat': _tingkat.name}));
    } else if (isi.any((b) => b.aktif)) {
      utama = Tombol(kata('Batalkan semua', 'Cancel all'), () => perintah.invokeMethod('batal', {'tugas': _tab.name}), utama: false);
    } else if (jadi.isNotEmpty) {
      utama = Tombol(
        jadi.length == 1 ? kata('Bagikan hasilnya', 'Share the result') : kata('Bagikan ${jadi.length} hasil', 'Share ${jadi.length} results'),
        () => perintah.invokeMethod('bagikan', {'ids': [for (final b in jadi) b.id]}),
        ikon: Ikon.bagikan,
      );
    } else {
      utama = null;
    }
    return Container(
      decoration: BoxDecoration(color: context.w.dasar, border: Border(top: BorderSide(color: context.w.garis))),
      padding: const EdgeInsets.fromLTRB(16, 12, 16, 12),
      child: IntrinsicHeight(
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            if (utama == null)
              Expanded(child: Tombol(kata('Pilih file lain', 'Choose more files'), _pilih, ikon: Ikon.tambah))
            else ...[
              Semantics(
                label: kata('Tambah file', 'Add files'),
                child: SizedBox(width: 56, child: Material(
                  color: context.w.angkat,
                  shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(10), side: BorderSide(color: context.w.garis)),
                  clipBehavior: Clip.antiAlias,
                  child: InkWell(onTap: _pilih, child: Icon(Ikon.tambah, size: 18, color: context.w.tulisan)),
                )),
              ),
              const SizedBox(width: 8),
              Expanded(child: utama),
            ],
          ],
        ),
      ),
    );
  }
}

class _Kepala extends StatelessWidget {
  const _Kepala({required this.bersihkan, required this.folder, required this.bahasa});
  final VoidCallback? bersihkan;
  final VoidCallback folder, bahasa;

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 4, 4, 4),
      child: Row(
        children: [
          CustomPaint(size: const Size.square(20), painter: Tanda(w.tulisan, w.pita)),
          const SizedBox(width: 8),
          Expanded(
            child: Text('Kempis', style: Teks.isi.copyWith(fontSize: 18, fontWeight: FontWeight.w600, color: w.tulisan)),
          ),
          if (bersihkan != null) TombolIkon(Ikon.bersihkan, kata('Kosongkan daftar', 'Clear list'), bersihkan),
          TombolIkon(Ikon.bahasa, kata('Bahasa', 'Language'), bahasa),
          TombolIkon(Ikon.folder, kata('Buka folder hasil', 'Open output folder'), folder),
        ],
      ),
    );
  }
}

/// Tiga pilihan bahasa. Nama bahasanya ditulis dalam bahasa itu sendiri, jadi selalu bisa dikenali.
class _PilihBahasa extends StatelessWidget {
  const _PilihBahasa();

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    return SingleChildScrollView(
      padding: const EdgeInsets.fromLTRB(0, 12, 0, 16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(20, 0, 8, 4),
            child: Row(
              children: [
                Expanded(child: Text(kata('Bahasa', 'Language'), style: Teks.isi.copyWith(fontSize: 20, fontWeight: FontWeight.w500, color: w.tulisan))),
                TombolIkon(Ikon.tutup, kata('Tutup', 'Close'), () => Navigator.pop(context)),
              ],
            ),
          ),
          for (final b in semuaBahasa)
            Semantics(
              inMutuallyExclusiveGroup: true,
              checked: b == pilihanBahasa,
              child: InkWell(
                onTap: () => Navigator.pop(context, b),
                child: Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 14),
                  child: Row(
                    children: [
                      Expanded(child: Text(namaBahasa(b), style: Teks.isi.copyWith(color: w.tulisan))),
                      if (b == pilihanBahasa) Icon(Ikon.centang, size: 20, color: w.jingga),
                    ],
                  ),
                ),
              ),
            ),
        ],
      ),
    );
  }
}

class _Navigasi extends StatelessWidget {
  const _Navigasi({required this.aktif, required this.berjalan, required this.pindah});
  final Tugas aktif;
  final Set<Tugas> berjalan;
  final ValueChanged<Tugas> pindah;

  static Map<Tugas, (IconData, String)> get _isi => {
    Tugas.kompres: (Ikon.kompres, kata('Kompres', 'Compress')),
    Tugas.unduh: (Ikon.unduh, kata('Unduh', 'Download')),
    Tugas.ubah: (Ikon.ubah, kata('Ubah format', 'Convert')),
  };

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    return Container(
      decoration: BoxDecoration(color: w.kartu, border: Border(top: BorderSide(color: w.garis))),
      child: SafeArea(
        top: false,
        child: Padding(
          padding: const EdgeInsets.fromLTRB(8, 4, 8, 4),
          child: Row(
            children: [
              for (final MapEntry(key: t, value: (ikon, nama)) in _isi.entries)
                Expanded(
                  child: Semantics(
                    selected: t == aktif,
                    button: true,
                    label: berjalan.contains(t) ? kata('$nama, sedang berjalan', '$nama, in progress') : nama,
                    excludeSemantics: true,
                    onTap: () => pindah(t),
                    child: InkWell(
                      borderRadius: BorderRadius.circular(10),
                      onTap: () => pindah(t),
                      child: Padding(
                        padding: const EdgeInsets.fromLTRB(4, 0, 4, 6),
                        child: Column(
                          children: [
                            // Pita jingga menandai halaman yang terbuka.
                            AnimatedScale(
                              scale: t == aktif ? 1 : 0,
                              duration: const Duration(milliseconds: 200),
                              curve: lengkung,
                              child: Container(width: 24, height: 4, decoration: BoxDecoration(color: w.pita, borderRadius: BorderRadius.circular(2))),
                            ),
                            const SizedBox(height: 8),
                            Badge(
                              isLabelVisible: berjalan.contains(t),
                              smallSize: 8,
                              backgroundColor: w.pita,
                              child: Icon(ikon, size: 20, color: t == aktif ? w.tulisan : w.redup),
                            ),
                            const SizedBox(height: 4),
                            Text(
                              nama,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              textScaler: MediaQuery.textScalerOf(context).clamp(maxScaleFactor: 1.3),
                              style: Teks.kecil.copyWith(fontWeight: FontWeight.w500, color: t == aktif ? w.tulisan : w.redup),
                            ),
                          ],
                        ),
                      ),
                    ),
                  ),
                ),
            ],
          ),
        ),
      ),
    );
  }
}

/// Angka terbesar di layar: berapa banyak ruang yang dihemat.
class _Ringkasan extends StatelessWidget {
  const _Ringkasan(this.isi);
  final List<Berkas> isi;

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    final asli = isi.asli, hasil = isi.hasil;
    return Padding(
      padding: const EdgeInsets.fromLTRB(4, 8, 4, 16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(kata('Ruang yang dihemat', 'Space saved'), style: Teks.keterangan.copyWith(color: w.kedua)),
          const SizedBox(height: 4),
          FittedBox(
            fit: BoxFit.scaleDown,
            child: Text(ukuranTeks(asli - hasil), style: Teks.judul.copyWith(fontSize: 48, height: 52 / 48, letterSpacing: -.96, color: w.tulisan)),
          ),
          const SizedBox(height: 16),
          Pita(nilai: asli > 0 ? hasil / asli : 0, kempis: true, tebal: 12),
          const SizedBox(height: 8),
          Text(
            kata('${ukuranTeks(asli)} menjadi ${ukuranTeks(hasil)}, ${hemat(asli, hasil)}% lebih kecil', '${ukuranTeks(asli)} to ${ukuranTeks(hasil)}, ${hemat(asli, hasil)}% smaller'),
            style: Teks.keterangan.copyWith(color: w.kedua),
          ),
        ],
      ),
    );
  }
}

/// Mesin, judul, dan satu kalimat penjelas di halaman yang masih kosong.
class _Pembuka extends StatelessWidget {
  const _Pembuka(this.tugas);
  final Tugas tugas;

  static Map<Tugas, (String, String)> get _teks => {
    Tugas.kompres: (kata('Perkecil file sampai 5 GB', 'Shrink files up to 5 GB'), kata('Foto, video, PDF, Word, atau file apa saja. File aslinya tidak diubah.', 'Photos, videos, PDFs, Word documents, or any other file. The originals are never changed.')),
    Tugas.unduh: (kata('Simpan video dari tautan', 'Save videos from a link'), kata('YouTube, TikTok, Instagram, Facebook, X, Pinterest, dan banyak situs lain', 'YouTube, TikTok, Instagram, Facebook, X, Pinterest, and many other sites')),
    Tugas.ubah: (kata('PDF jadi Word, video jadi MP3', 'PDF to Word, video to MP3'), kata('Pilih filenya, lalu tentukan format tujuannya. Bekerja tanpa internet.', 'Choose files, then pick the format you want. Works offline.')),
  };

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    final (judul, jelas) = _teks[tugas]!;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Center(child: Mesin(tugas)),
        const SizedBox(height: 24),
        JudulSeimbang(judul, gaya: Teks.judul.copyWith(color: w.tulisan)),
        const SizedBox(height: 8),
        Text(jelas, style: Teks.isi.copyWith(color: w.kedua)),
        const SizedBox(height: 20),
      ],
    );
  }
}

class _Kosong extends StatelessWidget {
  const _Kosong(this.tugas, {required this.pilih});
  final Tugas tugas;
  final VoidCallback pilih;

  @override
  Widget build(BuildContext context) => ListView(
    padding: const EdgeInsets.fromLTRB(16, 8, 16, 24),
    children: [
      _Pembuka(tugas),
      Tombol(kata('Pilih file', 'Choose files'), pilih, ikon: Ikon.tambah),
      const SizedBox(height: 24),
      if (tugas == Tugas.kompres)
        _Keterangan([
          (kata('Foto dan video', 'Photos and videos'), kata('Dikompres ulang, tetap tajam di layar', 'Compressed again, still sharp on screen')),
          (kata('Musik dan rekaman', 'Music and recordings'), kata('Menjadi AAC yang jauh lebih hemat', 'Turned into much smaller AAC')),
          (kata('PDF dan dokumen Office', 'PDFs and Office documents'), kata('Gambarnya dikecilkan, tulisannya tetap tajam', 'Images shrink, text stays sharp')),
          (kata('File lainnya', 'Other files'), kata('Menjadi ZIP yang isinya sama persis', 'Zipped, with exactly the same contents')),
        ], sekat: const [Warna.lihat, Warna.dengar, Warna.bacaan, Warna.lain])
      else
        _Keterangan([
          (kata('Dokumen', 'Documents'), 'PDF, DOCX, DOC, ODT, RTF, TXT, HTML, EPUB, MD'),
          (kata('Tabel dan salindia', 'Spreadsheets and slides'), 'XLSX, XLS, ODS, CSV, JSON, PPTX, PPT, ODP'),
          (kata('Gambar', 'Images'), 'JPG, PNG, WEBP, AVIF, HEIC, GIF, BMP, TIFF, SVG, ICO'),
          ('Video', 'MP4, MKV, MOV, WEBM, AVI, 3GP, WMV, FLV, MPG'),
          (kata('Suara', 'Audio'), 'MP3, M4A, WAV, FLAC, OGG, OPUS, AAC, WMA, AIFF, AMR'),
          (kata('Arsip dan subtitel', 'Archives and subtitles'), 'ZIP, 7Z, RAR, TAR.GZ, CBZ, SRT, VTT, ASS'),
        ], mono: true),
      const _Lisensi(),
    ],
  );
}

/// Aplikasi ini memuat komponen GPL dan MPL, jadi lisensinya harus bisa dibaca pemakainya.
class _Lisensi extends StatelessWidget {
  const _Lisensi();

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    return Semantics(
      button: true,
      child: InkWell(
        onTap: () => showLicensePage(context: context, applicationName: 'Kempis'),
        child: Container(
          constraints: const BoxConstraints(minHeight: 48),
          alignment: Alignment.centerLeft,
          decoration: BoxDecoration(border: Border(top: BorderSide(color: w.garis))),
          child: Text(kata('Lisensi komponen', 'Component licenses'), style: Teks.keterangan.copyWith(color: w.kedua)),
        ),
      ),
    );
  }
}

/// Daftar penjelasan. Warna sekatnya sama dengan warna file di gambar dan di daftar.
class _Keterangan extends StatelessWidget {
  const _Keterangan(this.isi, {this.sekat, this.mono = false});
  final List<(String, String)> isi;
  final List<Color>? sekat;
  final bool mono;

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    return Column(
      children: [
        for (final (i, (judul, jelas)) in isi.indexed)
          Container(
            decoration: BoxDecoration(border: Border(top: BorderSide(color: w.garis))),
            padding: const EdgeInsets.symmetric(vertical: 12),
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                if (sekat != null)
                  Container(
                    width: 12,
                    height: 16,
                    margin: const EdgeInsets.only(top: 4, right: 12),
                    decoration: BoxDecoration(color: sekat![i], borderRadius: BorderRadius.circular(4)),
                  ),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(judul, style: Teks.nama.copyWith(color: w.tulisan)),
                      Text(
                        jelas,
                        style: mono
                            ? Teks.mono.copyWith(fontSize: 12, height: 20 / 12, fontWeight: FontWeight.w400, color: w.kedua)
                            : Teks.keterangan.copyWith(color: w.kedua),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
      ],
    );
  }
}
