import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../bagian.dart';
import '../mesin.dart';
import '../model.dart';
import '../tema.dart';
import 'jendela.dart';
import 'kendali.dart';
import 'mesin_kerja.dart';
import 'tabel.dart';

/// Komponen yang ikut dibawa versi Windows.
const _komponen = [
  ('Instrument Sans', '', 'InstrumentSans-OFL.txt'),
  ('Geist Mono', '', 'GeistMono-OFL.txt'),
  ('Lucide', '', 'lucide-ISC.txt'),
  (
    'LibreOffice',
    'Versi 26.8.4 untuk Windows, dipakai mengubah dokumen dan menggambar halaman PDF. Lisensinya Mozilla Public License 2.0, teksnya ada di '
        'https://mozilla.org/MPL/2.0/\n\nKode sumbernya ada di https://www.libreoffice.org/about-us/source-code/',
    '',
  ),
  ('yt-dlp', 'Dipakai mengunduh dari situs video. Dilepas ke domain publik lewat Unlicense, https://github.com/yt-dlp/yt-dlp', ''),
  ('Deno', 'Dipakai yt-dlp untuk membaca halaman YouTube. Lisensi MIT, https://github.com/denoland/deno', 'Deno-MIT.txt'),
  ('FFmpeg', 'Rakitan Windows dari https://www.gyan.dev/ffmpeg/builds/, dipakai mengolah video, audio, dan gambar. Kode sumbernya ada di https://ffmpeg.org', 'GPL-3.0.txt'),
  ('OpenJDK', 'Rakitan Microsoft versi 21. Lisensinya GPL 2 dengan Classpath Exception, teksnya ada di folder mesin\\java\\legal. Kode sumbernya ada di https://github.com/microsoft/openjdk-jdk21u', ''),
  ('PDFBox, ExifInterface, Gson, Commons Logging, JNA, dan Kotlin', '', 'Apache-2.0.txt'),
  ('kXML dan JSON-java', 'kXML berlisensi BSD, https://github.com/kobjects/kxml2. JSON-java dilepas ke domain publik, https://github.com/stleary/JSON-java', ''),
];

void mulaiDesktop(List<String> arg) {
  LicenseRegistry.addLicense(() async* {
    for (final (nama, sumber, berkas) in _komponen) {
      final teks = berkas.isEmpty ? '' : await rootBundle.loadString('assets/lisensi/$berkas');
      yield LicenseEntryWithLineBreaks([nama], [sumber, teks].where((t) => t.isNotEmpty).join('\n\n'));
    }
  });
  runApp(AplikasiDesktop(arg));
}

class AplikasiDesktop extends StatelessWidget {
  const AplikasiDesktop(this.arg, {super.key});
  final List<String> arg;

  static ThemeData _tema(Brightness b) {
    final t = tema(b), w = b == Brightness.dark ? Warna.gelap : Warna.terang;
    return t.copyWith(
      visualDensity: VisualDensity.compact,
      tooltipTheme: TooltipThemeData(
        waitDuration: const Duration(milliseconds: 500),
        decoration: BoxDecoration(color: w.tulisan, borderRadius: BorderRadius.circular(6)),
        textStyle: Teks.kecil.copyWith(color: w.dasar, fontFamily: 'Instrument Sans'),
        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 5),
      ),
    );
  }

  @override
  Widget build(BuildContext context) => MaterialApp(
    title: 'Kempis',
    debugShowCheckedModeBanner: false,
    locale: const Locale('id'),
    supportedLocales: const [Locale('id')],
    localizationsDelegates: GlobalMaterialLocalizations.delegates,
    theme: _tema(Brightness.light),
    darkTheme: _tema(Brightness.dark),
    home: BerandaDesktop(arg),
  );
}

class BerandaDesktop extends StatefulWidget {
  const BerandaDesktop(this.arg, {super.key});
  final List<String> arg;

  @override
  State<BerandaDesktop> createState() => _BerandaDesktopState();
}

const _nama = {
  Tugas.kompres: (Ikon.kompres, 'Kompres'),
  Tugas.unduh: (Ikon.unduh, 'Unduh'),
  Tugas.ubah: (Ikon.ubah, 'Ubah format'),
};

class _BerandaDesktopState extends State<BerandaDesktop> {
  late var _mesin = _baru();
  final _tautan = TextEditingController();
  final _fokusTautan = FocusNode(debugLabel: 'tautan');
  final _fokus = FocusNode(debugLabel: 'beranda');
  var _k = const Keadaan([]);
  var _tab = Tugas.kompres;
  var _tingkat = Tingkat.seimbang;
  var _simpan = Simpan.p1080;
  Map<String, List<String>> _format = const {};
  String? _folder, _bawaan;
  var _mati = false, _seret = false, _bertanya = false;
  final _terpilih = <int>{};

  /// Titik awal untuk Shift+klik.
  int? _jangkar;

  MesinKerja _baru() => buatMesin(_berubah, () => mounted ? setState(() => _mati = true) : null);

  @override
  void initState() {
    super.initState();
    ambilGambar = (id) => _mesin.gambar(id);
    Jendela.dengar(_dariJendela);
    _mulai();
  }

  Future<void> _mulai() async {
    await _mesin.mulai();
    final f = await _mesin.kirim('format');
    final s = await _mesin.kirim('setelan');
    if (!mounted) return;
    setState(() {
      if (f is Map) _format = {for (final e in f.entries) e.key as String: (e.value as List).cast<String>()};
      _aturFolder(s);
    });
    if (widget.arg.isNotEmpty) await _tambah(widget.arg);
  }

  void _aturFolder(Object? s) {
    if (s case {'folder': final String f, 'bawaan': final String b}) {
      _folder = f;
      _bawaan = b;
    }
  }

  Future<void> _hidupkan() async {
    setState(() {
      _mati = false;
      _k = const Keadaan([]);
      _mesin = _baru();
    });
    await _mulai();
  }

  @override
  void dispose() {
    _tautan.dispose();
    _fokusTautan.dispose();
    _fokus.dispose();
    super.dispose();
  }

  void _dariJendela(String apa, Object? isi) {
    if (!mounted) return;
    switch (apa) {
      case 'seret':
        setState(() => _seret = isi == true);
      case 'jatuh':
        setState(() => _seret = false);
        _tambah((isi as List).cast<String>());
      case 'tutup':
        _tutup();
    }
  }

  void _berubah(Keadaan k) {
    if (!mounted) return;
    final lama = {for (final b in _k.semua) b.id: b};
    setState(() {
      _k = k;
      _terpilih.retainAll([for (final b in k.semua) b.id]);
    });
    final jalan = [...k.semua.where((b) => b.aktif)];
    if (jalan.isEmpty) {
      Jendela.kemajuan(-1);
    } else {
      // Yang sudah selesai di antrean yang sama ikut dihitung supaya angkanya tidak pernah mundur jauh.
      final n = [...k.semua.where((b) => b.status == Status.proses)];
      final diketahui = n.where((b) => b.kemajuan >= 0);
      final selesai = k.semua.where((b) => !b.aktif && b.status != Status.menunggu).length;
      Jendela.kemajuan(diketahui.isEmpty ? 2 : (selesai + diketahui.fold(0.0, (a, b) => a + b.kemajuan)) / (selesai + jalan.length));
    }
    for (final t in Tugas.values) {
      final isi = k.untuk(t);
      if (isi.any((b) => b.aktif)) continue;
      final baru = [...isi.where((b) => (b.selesai || b.status == Status.optimal || b.status == Status.gagal) && (lama[b.id]?.aktif ?? false))];
      if (baru.isNotEmpty) _kabari(t, isi);
    }
  }

  void _kabari(Tugas t, List<Berkas> isi) {
    final jadi = isi.yang(Status.selesai), gagal = isi.yang(Status.gagal).length;
    if (jadi.isEmpty) {
      Jendela.kabar(gagal > 0 ? '$gagal file gagal' : 'Sudah kecil', gagal > 0 ? isi.yang(Status.gagal).last.catatan : 'File aslinya dibiarkan apa adanya.');
      return;
    }
    final apa = jadi.length == 1 ? jadi.first.hasilNama ?? jadi.first.nama : '${jadi.length} file';
    Jendela.kabar(
      'Sudah terdownload',
      [
        t == Tugas.kompres ? '$apa, ${hemat(isi.asli, isi.hasil)}% lebih kecil' : apa,
        if (gagal > 0) '$gagal gagal',
      ].join(', '),
    );
  }

  void _pesan(String t) => ScaffoldMessenger.of(context)
    ..hideCurrentSnackBar()
    ..showSnackBar(SnackBar(content: Text(t), width: 460, duration: const Duration(seconds: 6), showCloseIcon: true));

  Future<void> _tambah(List<String> jalur) async {
    if (jalur.isEmpty) return;
    if (_tab == Tugas.unduh) setState(() => _tab = Tugas.kompres);
    final r = await _mesin.kirim('tambah', {'jalur': jalur, 'tugas': _tab.name});
    if (!mounted || r is! Map) return;
    String nama(String k) {
      final n = (r[k] as List? ?? const []).cast<String>();
      return n.length > 4 ? '${n.take(3).join(', ')}, dan ${n.length - 3} lainnya' : n.join(', ');
    }

    final pesan = [
      for (final (k, awalan) in const [
        ('terlaluBesar', 'Lebih dari 5 GB, tidak ditambahkan'),
        ('tidakTerbaca', 'Tidak bisa dibaca'),
        ('belumDidukung', 'Formatnya belum bisa diubah'),
      ])
        if (nama(k).isNotEmpty) '$awalan: ${nama(k)}',
      if (r['dipotong'] == true) 'Hanya 2.000 file pertama yang ditambahkan',
    ];
    if (pesan.isNotEmpty) _pesan(pesan.join('\n'));
  }

  Future<void> _pilih() async => _tambah(await Jendela.pilihFile());

  Future<void> _pilihFolder() async {
    final f = await Jendela.pilihFolder('Tambahkan semua file di folder ini');
    if (f != null) await _tambah([f]);
  }

  Future<void> _gantiFolder() async {
    final f = await Jendela.pilihFolder('Simpan hasil ke folder ini');
    if (f != null) await _setFolder(f);
  }

  Future<void> _setFolder(String? f) async {
    final s = await _mesin.kirim('folder', {'jalur': ?f});
    if (mounted) setState(() => _aturFolder(s));
  }

  Future<void> _bukaFolder() async {
    if (_folder != null && !await Jendela.buka(_folder!)) _pesan('Folder hasil tidak ditemukan');
  }

  Future<void> _unduh() async {
    final galat = await _mesin.kirim('unduh', {'tautan': _tautan.text, 'ke': _simpan.kunci});
    if (!mounted) return;
    if (galat is String) return _pesan(galat);
    setState(_tautan.clear);
  }

  /// File yang disalin di Explorer masuk ke daftar, tautan yang disalin masuk ke halaman unduh.
  Future<void> _tempel() async {
    final f = await Jendela.fileDisalin();
    if (f.isNotEmpty) return _tambah(f);
    final t = (await Clipboard.getData('text/plain'))?.text;
    final tautan = t == null ? null : await _mesin.kirim('tautan', {'teks': t});
    if (!mounted) return;
    if (tautan is! String) return _pesan('Belum ada file atau tautan yang disalin');
    setState(() {
      _tab = Tugas.unduh;
      _tautan.text = tautan;
    });
    _fokusTautan.requestFocus();
  }

  void _kerjakan() {
    if (_tab == Tugas.unduh) {
      if (_tautan.text.trim().isNotEmpty) _unduh();
    } else if (_isi.yang(Status.menunggu).isNotEmpty) {
      _mesin.kirim('mulai', {'tugas': _tab.name, 'tingkat': _tingkat.name});
    }
  }

  List<Berkas> get _isi => _tab == Tugas.unduh ? [..._k.untuk(_tab).reversed] : _k.untuk(_tab);

  void _pindah(Tugas t) => setState(() {
    _tab = t;
    _terpilih.clear();
    _jangkar = null;
  });

  Future<void> _buka(Berkas b) async {
    final j = b.selesai ? b.hasilJalur : b.asal;
    if (j == null) return;
    if (b.selesai && b.hasilJumlah > 1) return Jendela.tampilkan(j);
    if (!await Jendela.buka(j)) _pesan('File ini tidak bisa dibuka. Mungkin sudah dipindahkan, atau belum ada aplikasi untuk membukanya.');
  }

  void _tampilkan(Berkas b) {
    final j = b.hasilJalur ?? b.asal;
    if (j != null) Jendela.tampilkan(j);
  }

  /// Yang sedang berjalan dibatalkan, selain itu dikeluarkan dari daftar. File di komputer tidak disentuh.
  void _keluarkan(Iterable<int> ids) {
    final jalan = [for (final b in _isi) if (ids.contains(b.id) && b.aktif) b.id];
    final diam = [for (final b in _isi) if (ids.contains(b.id) && !b.aktif) b.id];
    if (jalan.isNotEmpty) _mesin.kirim('batal', {'ids': jalan});
    if (diam.isNotEmpty) _mesin.kirim('hapus', {'ids': diam});
  }

  void _pilihBaris(Berkas b, {bool tetap = false}) {
    final papan = HardwareKeyboard.instance;
    final isi = _isi;
    setState(() {
      if (papan.isShiftPressed && _jangkar != null) {
        final i = isi.indexWhere((x) => x.id == _jangkar), j = isi.indexWhere((x) => x.id == b.id);
        if (i >= 0) {
          _terpilih
            ..clear()
            ..addAll([for (var n = i < j ? i : j; n <= (i < j ? j : i); n++) isi[n].id]);
          return;
        }
      }
      _jangkar = b.id;
      if (papan.isControlPressed) {
        if (!_terpilih.remove(b.id)) _terpilih.add(b.id);
      } else if (!(tetap && _terpilih.contains(b.id))) {
        _terpilih
          ..clear()
          ..add(b.id);
      }
    });
    _fokus.requestFocus();
  }

  Future<void> _menu(Berkas b, Offset di) async {
    _pilihBaris(b, tetap: true);
    final w = context.w;
    final ids = {..._terpilih};
    final ulang = [for (final x in _isi) if (ids.contains(x.id) && !x.aktif && x.status != Status.menunggu && x.ext != 'terkunci' && !x.selesai) x.id];
    PopupMenuItem<VoidCallback> satu(String t, VoidCallback f, [String pintas = '']) => PopupMenuItem(
      value: f,
      height: 32,
      padding: const EdgeInsets.symmetric(horizontal: 12),
      child: Row(
        children: [
          Expanded(child: Text(t, style: isi13.copyWith(color: w.tulisan))),
          const SizedBox(width: 24),
          Text(pintas, style: Teks.kecil.copyWith(color: w.redup)),
        ],
      ),
    );
    final f = await showMenu<VoidCallback>(
      context: context,
      position: RelativeRect.fromLTRB(di.dx, di.dy, di.dx, di.dy),
      color: w.kartu,
      surfaceTintColor: Colors.transparent,
      menuPadding: const EdgeInsets.symmetric(vertical: 4),
      constraints: const BoxConstraints(minWidth: 220),
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(8), side: BorderSide(color: w.garis)),
      items: [
        if (ids.length == 1 && b.selesai) satu('Buka hasil', () => _buka(b), 'Enter'),
        if (ids.length == 1 && (b.hasilJalur ?? b.asal) != null) satu(b.selesai ? 'Tampilkan hasil di folder' : 'Tampilkan di folder', () => _tampilkan(b)),
        if (ids.length == 1 && b.tugas == Tugas.unduh && b.tautan.isNotEmpty) satu('Salin tautan', () => Clipboard.setData(ClipboardData(text: b.tautan))),
        if (ulang.isNotEmpty) satu(ulang.length == 1 ? 'Coba lagi' : 'Coba lagi ${ulang.length} file', () => _ulang(ulang)),
        satu(b.aktif ? 'Batalkan' : 'Keluarkan dari daftar', () => _keluarkan(ids), 'Delete'),
      ],
    );
    f?.call();
  }

  Future<void> _ulang(List<int> ids) async {
    await _mesin.kirim('ulang', {'ids': ids});
    // Di HP file yang gagal kembali menunggu; di sini langsung dikerjakan lagi.
    if (_tab != Tugas.unduh) await _mesin.kirim('mulai', {'ids': ids, 'tingkat': _tingkat.name});
  }

  Future<void> _tutup() async {
    if (_bertanya) return;
    final n = _k.semua.where((b) => b.aktif).length;
    if (n > 0 && !_mati) {
      _bertanya = true;
      final w = context.w;
      final ya = await showDialog<bool>(
        context: context,
        builder: (context) => AlertDialog(
          backgroundColor: w.kartu,
          surfaceTintColor: Colors.transparent,
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12), side: BorderSide(color: w.garis)),
          title: Text('Masih ada $n pekerjaan yang berjalan', style: Teks.isi.copyWith(fontSize: 18, fontWeight: FontWeight.w500, color: w.tulisan)),
          content: SizedBox(
            width: 360,
            child: Text('Kalau Kempis ditutup sekarang, pekerjaan itu dihentikan. File asli dan hasil yang sudah jadi tetap aman.', style: Teks.keterangan.copyWith(color: w.kedua)),
          ),
          actions: [
            TombolDesktop('Hentikan dan tutup', () => Navigator.pop(context, true)),
            TombolDesktop('Lanjutkan pekerjaan', () => Navigator.pop(context, false), utama: true),
          ],
        ),
      );
      _bertanya = false;
      if (ya != true) return;
    }
    await _mesin.tutup();
    await Jendela.keluar();
  }

  KeyEventResult _tombol(FocusNode _, KeyEvent e) {
    if (e is! KeyDownEvent) return KeyEventResult.ignored;
    final mengetik = FocusManager.instance.primaryFocus?.context?.findAncestorWidgetOfExactType<EditableText>() != null;
    final ctrl = HardwareKeyboard.instance.isControlPressed;
    final isi = _isi;
    switch (e.logicalKey) {
      case LogicalKeyboardKey.keyO when ctrl && HardwareKeyboard.instance.isShiftPressed:
        _pilihFolder();
      case LogicalKeyboardKey.keyO when ctrl:
        _pilih();
      case LogicalKeyboardKey.digit1 when ctrl:
        _pindah(Tugas.kompres);
      case LogicalKeyboardKey.digit2 when ctrl:
        _pindah(Tugas.unduh);
      case LogicalKeyboardKey.digit3 when ctrl:
        _pindah(Tugas.ubah);
      case LogicalKeyboardKey.enter when ctrl:
        _kerjakan();
      case LogicalKeyboardKey.keyV when ctrl && !mengetik:
        _tempel();
      case LogicalKeyboardKey.keyA when ctrl && !mengetik:
        setState(() => _terpilih.addAll([for (final b in isi) b.id]));
      case LogicalKeyboardKey.delete when !mengetik && _terpilih.isNotEmpty:
        _keluarkan({..._terpilih});
      case LogicalKeyboardKey.enter when !mengetik && _terpilih.length == 1 && _fokus.hasPrimaryFocus:
        _buka(isi.firstWhere((b) => b.id == _terpilih.first));
      case LogicalKeyboardKey.escape when _terpilih.isNotEmpty:
        setState(_terpilih.clear);
      case LogicalKeyboardKey.arrowDown || LogicalKeyboardKey.arrowUp when !mengetik && isi.isNotEmpty && _fokus.hasPrimaryFocus:
        final i = isi.indexWhere((b) => b.id == _jangkar);
        final j = i < 0 ? 0 : (i + (e.logicalKey == LogicalKeyboardKey.arrowDown ? 1 : -1)).clamp(0, isi.length - 1);
        setState(() {
          _jangkar = isi[j].id;
          _terpilih
            ..clear()
            ..add(isi[j].id);
        });
      default:
        return KeyEventResult.ignored;
    }
    return KeyEventResult.handled;
  }

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    final isi = _isi;
    return Focus(
      focusNode: _fokus,
      autofocus: true,
      onKeyEvent: _tombol,
      child: Scaffold(
        body: Stack(
          children: [
            Row(
              children: [
                _Sisi(aktif: _tab, semua: _k.semua, pindah: _pindah),
                Expanded(
                  child: Container(
                    decoration: BoxDecoration(color: w.kartu, border: Border(left: BorderSide(color: w.garis))),
                    child: Column(
                      children: [
                        _bilah(isi),
                        if (_mati) _MesinMati(_hidupkan),
                        Expanded(
                          child: Row(
                            crossAxisAlignment: CrossAxisAlignment.stretch,
                            children: [
                              Expanded(
                                child: GestureDetector(
                                  behavior: HitTestBehavior.opaque,
                                  onTap: () {
                                    _fokus.requestFocus();
                                    if (_terpilih.isNotEmpty) setState(_terpilih.clear);
                                  },
                                  child: _utama(isi),
                                ),
                              ),
                              _panel(isi),
                            ],
                          ),
                        ),
                        _Status(isi, _tab),
                      ],
                    ),
                  ),
                ),
              ],
            ),
            if (_seret) _Jatuhkan(_tab == Tugas.ubah ? 'Lepaskan untuk diubah formatnya' : 'Lepaskan untuk dikompres'),
          ],
        ),
      ),
    );
  }

  Widget _bilah(List<Berkas> isi) {
    final w = context.w;
    return Container(
      height: 56,
      padding: const EdgeInsets.symmetric(horizontal: 20),
      decoration: BoxDecoration(border: Border(bottom: BorderSide(color: w.garis))),
      child: _tab == Tugas.unduh
          ? Row(
              children: [
                Expanded(child: _isianTautan()),
                const SizedBox(width: 8),
                TombolDesktop('Unduh', _tautan.text.trim().isEmpty ? null : _unduh, utama: true, ikon: Ikon.unduh, pintas: 'Enter'),
                const SizedBox(width: 8),
                TombolDesktop('Kosongkan', isi.any((b) => !b.aktif) ? () => _mesin.kirim('hapus', {'tugas': _tab.name}) : null, ikon: Ikon.bersihkan),
              ],
            )
          : Row(
              children: [
                TombolDesktop('Tambah file', _pilih, ikon: Ikon.tambah, pintas: 'Ctrl+O'),
                const SizedBox(width: 8),
                TombolDesktop('Tambah folder', _pilihFolder, ikon: Ikon.folder, pintas: 'Ctrl+Shift+O'),
                const Spacer(),
                TombolDesktop('Kosongkan', isi.any((b) => !b.aktif) ? () => _mesin.kirim('hapus', {'tugas': _tab.name}) : null, ikon: Ikon.bersihkan),
              ],
            ),
    );
  }

  Widget _isianTautan() {
    final w = context.w;
    OutlineInputBorder tepi(Color c, double t) => OutlineInputBorder(borderRadius: BorderRadius.circular(6), borderSide: BorderSide(color: c, width: t));
    return SizedBox(
      height: 32,
      child: TextField(
        controller: _tautan,
        focusNode: _fokusTautan,
        onChanged: (_) => setState(() {}),
        onSubmitted: (_) => _tautan.text.trim().isEmpty ? null : _unduh(),
        style: isi13.copyWith(color: w.tulisan),
        textAlignVertical: TextAlignVertical.center,
        decoration: InputDecoration(
          hintText: 'Tempel tautan video di sini',
          hintStyle: isi13.copyWith(color: w.redup),
          isDense: true,
          visualDensity: VisualDensity.standard,
          constraints: const BoxConstraints(minHeight: 32, maxHeight: 32),
          contentPadding: const EdgeInsets.symmetric(horizontal: 12, vertical: 7),
          enabledBorder: tepi(w.tulisan.withValues(alpha: .18), 1),
          focusedBorder: tepi(w.tulisan, 1.5),
          suffixIconConstraints: const BoxConstraints(minHeight: 28, minWidth: 32),
          suffixIcon: _tautan.text.isEmpty ? null : IkonKecil(Ikon.tutup, 'Kosongkan tautan', () => setState(_tautan.clear)),
        ),
      ),
    );
  }

  Widget _utama(List<Berkas> isi) => isi.isEmpty
      ? _Kosong(_tab, pilih: _tab == Tugas.unduh ? _tempel : _pilih)
      : Tabel(
          key: ValueKey(_tab),
          tugas: _tab,
          isi: isi,
          terpilih: _terpilih,
          format: _format,
          pilih: _pilihBaris,
          menu: _menu,
          buka: _buka,
          tampilkan: _tampilkan,
          ulang: (b) => _ulang([b.id]),
          keluarkan: (b) => _keluarkan([b.id]),
          ubahKe: (b, ke) => _mesin.kirim('ke', {'ke': ke, 'ids': _terpilih.contains(b.id) ? [..._terpilih] : [b.id]}),
        );

  Widget _panel(List<Berkas> isi) {
    final w = context.w;
    final menunggu = isi.yang(Status.menunggu);
    final jalan = isi.any((b) => b.aktif);
    Widget judul(String t) => Padding(padding: const EdgeInsets.fromLTRB(8, 0, 8, 6), child: Text(t, style: isi13.copyWith(fontWeight: FontWeight.w600, color: w.tulisan)));
    final jenis = <String, List<Berkas>>{};
    if (_tab == Tugas.ubah) {
      for (final b in menunggu) {
        (jenis[b.ext] ??= []).add(b);
      }
    }
    return Container(
      width: MediaQuery.sizeOf(context).width < 1080 ? 252 : 284,
      decoration: BoxDecoration(color: w.dasar, border: Border(left: BorderSide(color: w.garis))),
      child: Column(
        children: [
          Expanded(
            child: ListView(
              padding: const EdgeInsets.fromLTRB(12, 18, 12, 16),
              children: [
                if (_tab == Tugas.kompres) ...[
                  judul('Kualitas'),
                  for (final t in Tingkat.values)
                    PilihanBulat(
                      judul: t.judul,
                      jelas: switch (t) {
                        Tingkat.tinggi => 'Nyaris tidak terlihat bedanya, resolusi foto dan video tetap',
                        Tingkat.seimbang => 'Jauh lebih kecil dan tetap tajam, video maksimal 1080p',
                        Tingkat.kecil => 'Untuk dikirim lewat chat, video maksimal 720p dan foto 2560 piksel',
                      },
                      aktif: t == _tingkat,
                      tekan: () => setState(() => _tingkat = t),
                    ),
                ],
                if (_tab == Tugas.unduh) ...[
                  judul('Simpan sebagai'),
                  for (final s in Simpan.values)
                    PilihanBulat(judul: s.judul, jelas: s == _simpan ? s.jelas : null, aktif: s == _simpan, tekan: () => setState(() => _simpan = s)),
                ],
                if (jenis.isNotEmpty) ...[
                  judul('Ubah semua ke'),
                  for (final MapEntry(key: ext, value: b) in jenis.entries)
                    Padding(
                      padding: const EdgeInsets.fromLTRB(8, 0, 8, 8),
                      child: Row(
                        children: [
                          Expanded(
                            flex: 4,
                            child: Text(
                              '${b.length} ${tampilFormat(ext)}',
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: isi13.copyWith(color: w.kedua),
                            ),
                          ),
                          Expanded(
                            flex: 7,
                            child: PilihFormat(
                              ke: b.first.ke,
                              tujuan: _format[ext] ?? const [],
                              ubah: (ke) => _mesin.kirim('ke', {'ke': ke, 'ids': [for (final x in b) x.id]}),
                            ),
                          ),
                        ],
                      ),
                    ),
                ],
                if (_tab == Tugas.ubah && jenis.isEmpty) ...[
                  judul('Format tujuan'),
                  Padding(
                    padding: const EdgeInsets.symmetric(horizontal: 8),
                    child: Text('Muncul di sini setelah ada file yang menunggu diubah.', style: Teks.kecil.copyWith(color: w.redup)),
                  ),
                ],
                const SizedBox(height: 22),
                judul('Simpan ke'),
                Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 8),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Tooltip(
                        message: _folder ?? '',
                        child: Text(_ringkas(_folder ?? ''), maxLines: 2, overflow: TextOverflow.ellipsis, style: isi13.copyWith(color: w.kedua)),
                      ),
                      const SizedBox(height: 8),
                      Wrap(
                        spacing: 6,
                        runSpacing: 6,
                        children: [
                          TombolDesktop('Ganti', _gantiFolder),
                          TombolDesktop('Buka', _bukaFolder),
                          if (_folder != _bawaan) TombolDesktop('Kembalikan', () => _setFolder(null)),
                        ],
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
          if (_tab == Tugas.kompres && isi.yang(Status.selesai).isNotEmpty) _Ringkasan(isi),
          if (_tab != Tugas.unduh || jalan)
            Container(
              padding: const EdgeInsets.all(20),
              decoration: BoxDecoration(border: Border(top: BorderSide(color: w.garis))),
              child: menunggu.isEmpty && jalan
                  ? TombolDesktop('Batalkan semua', () => _mesin.kirim('batal', {'tugas': _tab.name}), lebar: true)
                  : TombolDesktop(
                      '${_tab == Tugas.kompres ? 'Kompres' : 'Ubah'}${menunggu.isEmpty ? '' : ' ${menunggu.length} file'}',
                      menunggu.isEmpty || _mati ? null : _kerjakan,
                      utama: true,
                      lebar: true,
                      pintas: 'Ctrl+Enter',
                    ),
            ),
        ],
      ),
    );
  }

  /// C:\Users\nama\Downloads\Kempis cukup ditulis Downloads\Kempis.
  static String _ringkas(String f) {
    final b = f.split('\\');
    return b.length > 3 && b[1].toLowerCase() == 'users' ? b.skip(3).join('\\') : f;
  }
}

class _Sisi extends StatelessWidget {
  const _Sisi({required this.aktif, required this.semua, required this.pindah});
  final Tugas aktif;
  final List<Berkas> semua;
  final ValueChanged<Tugas> pindah;

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    return SizedBox(
      width: MediaQuery.sizeOf(context).width < 1080 ? 184 : 204,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Container(
            height: 56,
            padding: const EdgeInsets.only(left: 22),
            child: Row(
              children: [
                CustomPaint(size: const Size.square(20), painter: Tanda(w.tulisan, w.pita)),
                const SizedBox(width: 10),
                Text('Kempis', style: Teks.isi.copyWith(fontSize: 17, fontWeight: FontWeight.w600, color: w.tulisan)),
              ],
            ),
          ),
          const SizedBox(height: 6),
          for (final (i, t) in Tugas.values.indexed) _satu(context, t, i + 1),
          const Spacer(),
          Padding(
            padding: const EdgeInsets.fromLTRB(10, 0, 10, 12),
            child: InkWell(
              borderRadius: BorderRadius.circular(6),
              hoverColor: w.tulisan.withValues(alpha: .05),
              onTap: () => showLicensePage(context: context, applicationName: 'Kempis'),
              child: Padding(
                padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 7),
                child: Text('Lisensi komponen', style: Teks.kecil.copyWith(color: w.redup)),
              ),
            ),
          ),
        ],
      ),
    );
  }

  Widget _satu(BuildContext context, Tugas t, int nomor) {
    final w = context.w;
    final (ikon, nama) = _nama[t]!;
    final jalan = semua.where((b) => b.tugas == t && b.aktif).length;
    final buka = t == aktif;
    return Padding(
      padding: const EdgeInsets.fromLTRB(10, 0, 10, 2),
      child: Tooltip(
        message: 'Ctrl+$nomor',
        child: Semantics(
          selected: buka,
          button: true,
          child: Material(
            color: buka ? w.tulisan.withValues(alpha: .07) : Colors.transparent,
            borderRadius: BorderRadius.circular(6),
            clipBehavior: Clip.antiAlias,
            child: InkWell(
              hoverColor: w.tulisan.withValues(alpha: .05),
              onTap: () => pindah(t),
              child: SizedBox(
                height: 36,
                child: Row(
                  children: [
                    // Pita jingga menandai halaman yang terbuka, sama seperti di HP.
                    AnimatedContainer(
                      duration: const Duration(milliseconds: 200),
                      curve: lengkung,
                      width: 4,
                      height: buka ? 18 : 0,
                      decoration: BoxDecoration(color: w.pita, borderRadius: BorderRadius.circular(2)),
                    ),
                    const SizedBox(width: 9),
                    Icon(ikon, size: 18, color: buka ? w.tulisan : w.redup),
                    const SizedBox(width: 10),
                    Expanded(
                      child: Text(nama, style: Teks.keterangan.copyWith(fontWeight: FontWeight.w500, color: buka ? w.tulisan : w.kedua)),
                    ),
                    if (jalan > 0)
                      Padding(
                        padding: const EdgeInsets.only(right: 12),
                        child: Text('$jalan', semanticsLabel: '$jalan sedang berjalan', style: Teks.mono.copyWith(fontSize: 12, color: w.jingga)),
                      ),
                  ],
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}

/// Ruang yang dihemat, dengan pita yang mengempis dari ukuran asli ke ukuran hasil.
class _Ringkasan extends StatelessWidget {
  const _Ringkasan(this.isi);
  final List<Berkas> isi;

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    final asli = isi.asli, hasil = isi.hasil;
    return Container(
      padding: const EdgeInsets.fromLTRB(20, 16, 20, 18),
      decoration: BoxDecoration(border: Border(top: BorderSide(color: w.garis))),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text('Ruang yang dihemat', style: isi13.copyWith(color: w.kedua)),
          Text(ukuranTeks(asli - hasil), style: Teks.judul.copyWith(letterSpacing: -.6, color: w.tulisan)),
          const SizedBox(height: 10),
          Pita(nilai: asli > 0 ? hasil / asli : 0, kempis: true, tebal: 8),
          const SizedBox(height: 8),
          Text('${ukuranTeks(asli)} menjadi ${ukuranTeks(hasil)}, ${hemat(asli, hasil)}% lebih kecil', style: Teks.kecil.copyWith(color: w.kedua)),
        ],
      ),
    );
  }
}

class _Status extends StatelessWidget {
  const _Status(this.isi, this.tugas);
  final List<Berkas> isi;
  final Tugas tugas;

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    int n(Status s) => isi.yang(s).length;
    final total = isi.fold(0, (a, b) => a + b.ukuran);
    final bagian = [
      isi.isEmpty ? 'Belum ada ${tugas == Tugas.unduh ? 'unduhan' : 'file'}' : '${isi.length} ${tugas == Tugas.unduh ? 'unduhan' : 'file'}',
      if (total > 0) ukuranTeks(total),
      if (n(Status.proses) + n(Status.antre) > 0) '${n(Status.proses) + n(Status.antre)} berjalan',
      if (n(Status.selesai) > 0) '${n(Status.selesai)} selesai',
      if (n(Status.optimal) > 0) '${n(Status.optimal)} sudah kecil',
      if (n(Status.gagal) > 0) '${n(Status.gagal)} gagal',
    ];
    return Container(
      height: 30,
      padding: const EdgeInsets.symmetric(horizontal: 20),
      decoration: BoxDecoration(color: w.dasar, border: Border(top: BorderSide(color: w.garis))),
      child: Row(
        children: [
          for (final (i, t) in bagian.indexed) ...[
            if (i > 0) Container(width: 1, height: 12, margin: const EdgeInsets.symmetric(horizontal: 10), color: w.tulisan.withValues(alpha: .16)),
            Text(t, style: Teks.kecil.copyWith(color: w.kedua)),
          ],
        ],
      ),
    );
  }
}

class _MesinMati extends StatelessWidget {
  const _MesinMati(this.hidupkan);
  final VoidCallback hidupkan;

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    return Container(
      color: w.angkat,
      padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 10),
      child: Row(
        children: [
          Expanded(
            child: Text('Mesin Kempis berhenti. File asli tidak berubah. Kalau terjadi terus, pasang ulang Kempis.', style: isi13.copyWith(color: w.salah)),
          ),
          TombolDesktop('Jalankan lagi', hidupkan),
        ],
      ),
    );
  }
}

/// Menutupi jendela selama file diseret di atasnya.
class _Jatuhkan extends StatelessWidget {
  const _Jatuhkan(this.teks);
  final String teks;

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    return Positioned.fill(
      child: Container(
        color: w.dasar.withValues(alpha: .92),
        padding: const EdgeInsets.all(12),
        child: Container(
          alignment: Alignment.center,
          decoration: BoxDecoration(borderRadius: BorderRadius.circular(10), border: Border.all(color: w.pita, width: 2)),
          child: Text(teks, style: Teks.judul.copyWith(fontSize: 24, height: 32 / 24, color: w.tulisan)),
        ),
      ),
    );
  }
}

class _Kosong extends StatelessWidget {
  const _Kosong(this.tugas, {required this.pilih});
  final Tugas tugas;
  final VoidCallback pilih;

  static const _teks = {
    Tugas.kompres: ('Seret file ke sini', 'Foto, video, PDF, Word, atau file apa saja sampai 5 GB. File aslinya tidak diubah.', 'Pilih file'),
    Tugas.unduh: ('Simpan video dari tautan', 'YouTube, TikTok, Instagram, Facebook, X, Pinterest, dan banyak situs lain. Unduh konten milik sendiri atau yang memang boleh disimpan.', 'Tempel tautan'),
    Tugas.ubah: ('Seret file untuk diubah formatnya', 'PDF jadi Word, video jadi MP3, dan ratusan pasangan lain. Bekerja tanpa internet.', 'Pilih file'),
  };

  static const _format = [
    ('Dokumen', 'PDF DOCX DOC ODT RTF TXT HTML EPUB MD'),
    ('Tabel dan salindia', 'XLSX XLS ODS CSV JSON PPTX PPT ODP'),
    ('Gambar', 'JPG PNG WEBP AVIF HEIC GIF BMP TIFF SVG ICO'),
    ('Video', 'MP4 MKV MOV WEBM AVI 3GP WMV FLV MPG'),
    ('Suara', 'MP3 M4A WAV FLAC OGG OPUS AAC WMA AIFF'),
    ('Arsip dan subtitel', 'ZIP 7Z RAR TAR.GZ CBZ SRT VTT ASS'),
  ];

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    final (judul, jelas, tombol) = _teks[tugas]!;
    return LayoutBuilder(
      builder: (context, batas) => SingleChildScrollView(
        child: ConstrainedBox(
          constraints: BoxConstraints(minHeight: batas.maxHeight),
          child: Center(
            child: Padding(
              padding: const EdgeInsets.all(32),
              child: ConstrainedBox(
                constraints: const BoxConstraints(maxWidth: 520),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    ConstrainedBox(constraints: const BoxConstraints(maxHeight: 200), child: Mesin(tugas)),
                    const SizedBox(height: 20),
                    Text(judul, textAlign: TextAlign.center, style: Teks.judul.copyWith(fontSize: 26, height: 32 / 26, color: w.tulisan)),
                    const SizedBox(height: 8),
                    ConstrainedBox(
                      constraints: const BoxConstraints(maxWidth: 400),
                      child: Text(jelas, textAlign: TextAlign.center, style: Teks.keterangan.copyWith(color: w.kedua)),
                    ),
                    const SizedBox(height: 18),
                    TombolDesktop(tombol, pilih, utama: true, ikon: tugas == Tugas.unduh ? Ikon.tempel : Ikon.tambah, pintas: tugas == Tugas.unduh ? 'Ctrl+V' : 'Ctrl+O'),
                    if (tugas == Tugas.ubah) ...[
                      const SizedBox(height: 28),
                      for (var i = 0; i < _format.length; i += 2)
                        Container(
                          padding: const EdgeInsets.symmetric(vertical: 10),
                          decoration: BoxDecoration(border: Border(top: BorderSide(color: w.garis))),
                          child: Row(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              for (final (j, (nama, isi)) in _format.skip(i).take(2).indexed) ...[
                                if (j > 0) const SizedBox(width: 24),
                                Expanded(
                                  child: Column(
                                    crossAxisAlignment: CrossAxisAlignment.start,
                                    children: [
                                      Text(nama, style: isi13.copyWith(fontWeight: FontWeight.w500, color: w.tulisan)),
                                      Text(isi, style: Teks.mono.copyWith(fontSize: 11, height: 17 / 11, fontWeight: FontWeight.w400, color: w.kedua)),
                                    ],
                                  ),
                                ),
                              ],
                            ],
                          ),
                        ),
                    ],
                  ],
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
