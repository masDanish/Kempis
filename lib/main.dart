import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import 'bagian.dart';
import 'baris.dart';
import 'mesin.dart';
import 'model.dart';
import 'tema.dart';

const _daftar = EventChannel('kempis/daftar');

/// Komponen di luar paket Flutter: namanya, keterangan sumbernya, dan berkas teks lisensinya.
const _komponen = [
  ('Instrument Sans', '', 'InstrumentSans-OFL.txt'),
  ('Geist Mono', '', 'GeistMono-OFL.txt'),
  ('Lucide', '', 'lucide-ISC.txt'),
  (
    'LibreOffice',
    'Versi 26.8.4.1 untuk Android, dipakai mengubah dokumen. Lisensinya Mozilla Public License 2.0, teksnya ada di https://mozilla.org/MPL/2.0/\n\n'
        'Kode sumbernya ada di https://www.libreoffice.org/about-us/source-code/\n\n'
        'Dua setelan bawaannya diubah: peringatan saat menyimpan CSV dimatikan, dan halaman HTML dibuka sebagai dokumen biasa.',
    '',
  ),
  ('yt-dlp', 'Dipakai mengunduh dari situs video. Dilepas ke domain publik lewat Unlicense, https://github.com/yt-dlp/yt-dlp', ''),
  (
    'youtubedl-android, FFmpeg, dan Python',
    'Dipakai menjalankan yt-dlp serta mengolah video dan audio. Kode sumbernya ada di https://github.com/JunkFood02/youtubedl-android dan https://ffmpeg.org',
    'GPL-3.0.txt',
  ),
  ('PDFBox untuk Android, Media3, ExifInterface, dan libarchive-android', '', 'Apache-2.0.txt'),
  ('libarchive', '', 'libarchive-BSD.txt'),
];

void main() {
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
    // Menu salin-tempel dan halaman lisensi bawaan ikut berbahasa Indonesia.
    locale: const Locale('id'),
    supportedLocales: const [Locale('id')],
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
          _pesan('Belum ada aplikasi yang bisa membuka file ini');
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
    for (final (kunci, awalan) in const [
      ('terlaluBesar', 'Lebih dari 5 GB, tidak ditambahkan'),
      ('tidakTerbaca', 'Tidak bisa dibaca'),
      ('belumDidukung', 'Formatnya belum bisa diubah'),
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
    if (t == null) return _pesan('Belum ada tautan yang disalin');
    setState(() => _tautan.text = t);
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
            hintText: 'Tautan video',
            hintStyle: Teks.isi.copyWith(color: w.redup),
            filled: true,
            fillColor: w.kartu,
            contentPadding: const EdgeInsets.fromLTRB(16, 14, 8, 14),
            enabledBorder: OutlineInputBorder(borderRadius: BorderRadius.circular(10), borderSide: BorderSide(color: w.tulisan.withValues(alpha: .16))),
            focusedBorder: OutlineInputBorder(borderRadius: BorderRadius.circular(10), borderSide: BorderSide(color: w.tulisan, width: 1.5)),
            suffixIcon: _tautan.text.isEmpty && context.hurufBesar
                ? TombolIkon(Ikon.tempel, 'Tempel tautan', _tempel, warna: w.tulisan)
                : _tautan.text.isEmpty
                ? TextButton.icon(
                    onPressed: _tempel,
                    icon: const Icon(Ikon.tempel, size: 18),
                    label: const Text('Tempel'),
                    style: TextButton.styleFrom(
                      foregroundColor: w.tulisan,
                      textStyle: Teks.keterangan.copyWith(fontWeight: FontWeight.w500, fontFamily: 'Instrument Sans'),
                      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(8)),
                    ),
                  )
                : TombolIkon(Ikon.tutup, 'Kosongkan tautan', () => setState(_tautan.clear)),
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
        Tombol('Unduh', _unduh, ikon: Ikon.unduh),
        const SizedBox(height: 24),
        if (isi.isEmpty)
          const _Keterangan([
            ('Lebih cepat', 'Di YouTube, TikTok, atau aplikasi lain, ketuk Bagikan lalu pilih Kempis'),
            ('Tautan file biasa', 'File langsung, Google Drive, dan Dropbox yang dibagikan umum juga bisa, sampai 5 GB'),
            ('Hak cipta', 'Unduh konten milik sendiri atau yang memang boleh disimpan'),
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
    final kata = _tab == Tugas.kompres ? 'Kompres' : 'Ubah';
    final Widget? utama;
    if (menunggu > 0) {
      utama = Tombol('$kata $menunggu file', () => perintah.invokeMethod('mulai', {'tugas': _tab.name, 'tingkat': _tingkat.name}));
    } else if (isi.any((b) => b.aktif)) {
      utama = Tombol('Batalkan semua', () => perintah.invokeMethod('batal', {'tugas': _tab.name}), utama: false);
    } else if (jadi.isNotEmpty) {
      utama = Tombol(
        jadi.length == 1 ? 'Bagikan hasilnya' : 'Bagikan ${jadi.length} hasil',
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
              Expanded(child: Tombol('Pilih file lain', _pilih, ikon: Ikon.tambah))
            else ...[
              Semantics(
                label: 'Tambah file',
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
  const _Kepala({required this.bersihkan, required this.folder});
  final VoidCallback? bersihkan;
  final VoidCallback folder;

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 4, 4, 4),
      child: Row(
        children: [
          CustomPaint(size: const Size.square(20), painter: _Tanda(w.tulisan, w.pita)),
          const SizedBox(width: 8),
          Expanded(
            child: Text('Kempis', style: Teks.isi.copyWith(fontSize: 18, fontWeight: FontWeight.w600, color: w.tulisan)),
          ),
          if (bersihkan != null) TombolIkon(Ikon.bersihkan, 'Kosongkan daftar', bersihkan),
          TombolIkon(Ikon.folder, 'Buka folder hasil', folder),
        ],
      ),
    );
  }
}

/// Tanda Kempis: dua arah yang menekan satu pita.
class _Tanda extends CustomPainter {
  _Tanda(this.tinta, this.pita);
  final Color tinta, pita;

  @override
  void paint(Canvas c, Size s) {
    c.scale(s.width / 20);
    final g = Paint()
      ..color = tinta
      ..style = PaintingStyle.stroke
      ..strokeWidth = 2
      ..strokeCap = StrokeCap.round
      ..strokeJoin = StrokeJoin.round;
    c.drawPath(Path()..moveTo(6, 1.5)..lineTo(10, 5.5)..lineTo(14, 1.5), g);
    c.drawPath(Path()..moveTo(6, 18.5)..lineTo(10, 14.5)..lineTo(14, 18.5), g);
    c.drawRRect(RRect.fromLTRBR(2, 8.2, 18, 11.8, const Radius.circular(1.8)), Paint()..color = pita);
  }

  @override
  bool shouldRepaint(_Tanda b) => b.tinta != tinta || b.pita != pita;
}

class _Navigasi extends StatelessWidget {
  const _Navigasi({required this.aktif, required this.berjalan, required this.pindah});
  final Tugas aktif;
  final Set<Tugas> berjalan;
  final ValueChanged<Tugas> pindah;

  static const _isi = {
    Tugas.kompres: (Ikon.kompres, 'Kompres'),
    Tugas.unduh: (Ikon.unduh, 'Unduh'),
    Tugas.ubah: (Ikon.ubah, 'Ubah format'),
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
                    label: berjalan.contains(t) ? '$nama, sedang berjalan' : nama,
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
          Text('Ruang yang dihemat', style: Teks.keterangan.copyWith(color: w.kedua)),
          const SizedBox(height: 4),
          FittedBox(
            fit: BoxFit.scaleDown,
            child: Text(ukuranTeks(asli - hasil), style: Teks.judul.copyWith(fontSize: 48, height: 52 / 48, letterSpacing: -.96, color: w.tulisan)),
          ),
          const SizedBox(height: 16),
          Pita(nilai: asli > 0 ? hasil / asli : 0, kempis: true, tebal: 12),
          const SizedBox(height: 8),
          Text(
            '${ukuranTeks(asli)} menjadi ${ukuranTeks(hasil)}, ${hemat(asli, hasil)}% lebih kecil',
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

  static const _teks = {
    Tugas.kompres: ('Perkecil file sampai 5 GB', 'Foto, video, PDF, Word, atau file apa saja. File aslinya tidak diubah.'),
    Tugas.unduh: ('Simpan video dari tautan', 'YouTube, TikTok, Instagram, Facebook, X, Pinterest, dan banyak situs lain'),
    Tugas.ubah: ('PDF jadi Word, video jadi MP3', 'Pilih filenya, lalu tentukan format tujuannya. Bekerja tanpa internet.'),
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
      Tombol('Pilih file', pilih, ikon: Ikon.tambah),
      const SizedBox(height: 24),
      if (tugas == Tugas.kompres)
        const _Keterangan([
          ('Foto dan video', 'Dikompres ulang, tetap tajam di layar'),
          ('Musik dan rekaman', 'Menjadi AAC yang jauh lebih hemat'),
          ('PDF dan dokumen Office', 'Gambarnya dikecilkan, tulisannya tetap tajam'),
          ('File lainnya', 'Menjadi ZIP yang isinya sama persis'),
        ], sekat: [Warna.lihat, Warna.dengar, Warna.bacaan, Warna.lain])
      else
        const _Keterangan([
          ('Dokumen', 'PDF, DOCX, DOC, ODT, RTF, TXT, HTML, EPUB, MD'),
          ('Tabel dan salindia', 'XLSX, XLS, ODS, CSV, JSON, PPTX, PPT, ODP'),
          ('Gambar', 'JPG, PNG, WEBP, AVIF, HEIC, GIF, BMP, TIFF, SVG, ICO'),
          ('Video', 'MP4, MKV, MOV, WEBM, AVI, 3GP, WMV, FLV, MPG'),
          ('Suara', 'MP3, M4A, WAV, FLAC, OGG, OPUS, AAC, WMA, AIFF, AMR'),
          ('Arsip dan subtitel', 'ZIP, 7Z, RAR, TAR.GZ, CBZ, SRT, VTT, ASS'),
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
          child: Text('Lisensi komponen', style: Teks.keterangan.copyWith(color: w.kedua)),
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
