import 'dart:io';

import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kempis/main.dart';
import 'package:kempis/model.dart';
import 'package:material_ui/material_ui.dart';

var _id = 0;

Map<String, Object?> berkas(
  String tugas,
  String nama,
  String status, {
  int ukuran = 1000 * 1024,
  String jenis = 'video',
  String? ext,
  int hasil = 0,
  String? hasilNama,
  int jumlah = 1,
  double kemajuan = 0,
  String tahap = '',
  String catatan = '',
  String ke = '',
}) => {
  'id': ++_id, 'tugas': tugas, 'nama': nama, 'ukuran': ukuran, 'jenis': jenis, 'ext': ext ?? nama.split('.').last, //
  'status': status, 'kemajuan': kemajuan, 'tahap': tahap, 'catatan': catatan, 'ke': ke, 'tautan': null,
  'hasilNama': hasil == 0 ? null : hasilNama ?? nama, 'hasilUkuran': hasil, 'hasilJumlah': hasil == 0 ? 0 : jumlah, 'hasilFolder': '',
};

final contoh = [
  berkas('kompres', 'liburan-bromo.mp4', 'selesai', ukuran: 412 * 1024 * 1024, hasil: 96 * 1024 * 1024, catatan: 'Resolusi tetap'),
  berkas('kompres', 'rekaman-rapat.wav', 'proses', ukuran: 88 * 1024 * 1024, jenis: 'audio', kemajuan: .42, tahap: 'Mengompres'),
  berkas('kompres', 'skripsi-final-revisi-3-benar-benar-final.pdf', 'menunggu', ukuran: 24 * 1024 * 1024, jenis: 'pdf'),
  berkas('kompres', 'foto.heic', 'optimal', jenis: 'gambar', catatan: 'File ini sudah kecil. File asli dibiarkan apa adanya.'),
  berkas('unduh', 'Resep rendang padang', 'selesai', ukuran: 0, ext: '', hasil: 38 * 1024 * 1024, hasilNama: 'Resep rendang padang.mp4', catatan: '1080p'),
  berkas('unduh', 'tiktok.com', 'proses', ukuran: 0, ext: '', jenis: 'tautan', kemajuan: -1, tahap: 'Memeriksa tautan'),
  berkas('unduh', 'instagram.com', 'gagal', ukuran: 0, ext: '', jenis: 'tautan', catatan: 'Kontennya pribadi, jadi tidak bisa diunduh.'),
  berkas('ubah', 'faktur.pdf', 'menunggu', jenis: 'pdf', ke: 'docx'),
  berkas('ubah', 'proposal.pdf', 'menunggu', jenis: 'pdf', ke: 'docx'),
  berkas('ubah', 'anggaran.xlsx', 'selesai', jenis: 'tabel', ke: 'pdf', hasil: 210 * 1024, hasilNama: 'anggaran.pdf'),
  berkas('ubah', 'rusak.docx', 'gagal', jenis: 'dokumen', ke: 'pdf', catatan: 'Dokumen ini tidak bisa dibuka. Mungkin rusak atau dikunci dengan sandi.'),
];

const _format = {
  'pdf': ['docx', 'doc', 'odt', 'rtf', 'txt', 'html', 'epub', 'md', 'xlsx', 'csv', 'pptx', 'jpg', 'png'],
};

final _panggilan = <MethodCall>[];

/// Memasang data tiruan, dan menutup alirannya di akhir tes supaya tidak terbawa ke tes lain.
Future<void> tampilkan(WidgetTester tester, List<Map<String, Object?>> isi, {String? tautan}) async {
  final m = tester.binding.defaultBinaryMessenger;
  _panggilan.clear();
  m.setMockMethodCallHandler(const MethodChannel('kempis/perintah'), (c) async {
    _panggilan.add(c);
    return switch (c.method) { 'format' => _format, 'tautanMasuk' => tautan, _ => null };
  });
  m.setMockStreamHandler(const EventChannel('kempis/daftar'), MockStreamHandler.inline(onListen: (_, s) => s.success({'isi': isi})));
  await tester.pumpWidget(const Aplikasi());
  await tenang(tester);
}

/// pumpAndSettle tidak pernah selesai selama pita kemajuan tanpa akhir tampil.
Future<void> tenang(WidgetTester tester) async {
  for (var i = 0; i < 16; i++) {
    await tester.pump(const Duration(milliseconds: 100));
  }
}

Future<void> _huruf() async {
  const daftar = {
    'Instrument Sans': ['InstrumentSans-400', 'InstrumentSans-500', 'InstrumentSans-600'],
    'Geist Mono': ['GeistMono-400', 'GeistMono-500'],
    'Lucide': ['Lucide'],
  };
  for (final e in daftar.entries) {
    final l = FontLoader(e.key);
    for (final f in e.value) {
      l.addFont(File('assets/huruf/$f.ttf').readAsBytes().then((b) => ByteData.sublistView(b)));
    }
    await l.load();
  }
}

void _layar(WidgetTester tester, Size s, {double huruf = 1, Brightness terang = Brightness.light}) {
  tester.view.physicalSize = s * 2;
  tester.view.devicePixelRatio = 2;
  tester.platformDispatcher.textScaleFactorTestValue = huruf;
  tester.platformDispatcher.platformBrightnessTestValue = terang;
  addTearDown(tester.view.reset);
  addTearDown(tester.platformDispatcher.clearAllTestValues);
}

/// Tab navigasi, bukan tombol utama yang namanya mirip.
Finder tab(String nama) => find.descendant(of: find.byWidgetPredicate((w) => '${w.runtimeType}' == '_Navigasi'), matching: find.text(nama));

void main() {
  setUpAll(_huruf);

  test('ukuran dan persentase', () {
    expect(ukuranTeks(0), '0 B');
    expect(ukuranTeks(1536), '1,5 KB');
    expect(ukuranTeks(5 * 1024 * 1024 * 1024), '5,00 GB');
    expect(hemat(1000, 251), 74);
    expect(hemat(0, 0), 0);
  });

  test('semua format tujuan punya nama dan golongan', () {
    final semua = namaFormat.keys.toList();
    expect(golongkan(semua).values.expand((x) => x).toSet(), semua.toSet());
  });

  for (final huruf in [1.0, 2.0]) {
    for (final isi in [<Map<String, Object?>>[], contoh]) {
      testWidgets('ketiga halaman muat di layar kecil, huruf ${huruf}x, ${isi.length} file', (tester) async {
        _layar(tester, const Size(320, 640), huruf: huruf);
        await tampilkan(tester, isi);
        for (final t in ['Kompres', 'Unduh', 'Ubah format']) {
          await tester.tap(tab(t));
          await tenang(tester);
          expect(tester.takeException(), isNull, reason: t);
          await tester.drag(find.byType(Scrollable).first, const Offset(0, -900));
          await tenang(tester);
          expect(tester.takeException(), isNull, reason: '$t digulir');
        }
        await tester.pumpWidget(const SizedBox());
      });
    }

    testWidgets('daftar format tujuan muat, huruf ${huruf}x', (tester) async {
      _layar(tester, const Size(320, 640), huruf: huruf);
      await tampilkan(tester, contoh);
      await tester.tap(tab('Ubah format'));
      await tenang(tester);
      await tester.tap(find.text('faktur.pdf'));
      await tenang(tester);
      expect(find.text('PDF ke format apa'), findsOneWidget);
      expect(tester.takeException(), isNull);
      await tester.scrollUntilVisible(find.text('XLSX'), 80, scrollable: find.byType(Scrollable).last);
      await tenang(tester);
      await tester.tap(find.text('XLSX'));
      await tenang(tester);
      final c = _panggilan.lastWhere((c) => c.method == 'ke').arguments as Map;
      expect(c['ke'], 'xlsx');
      expect((c['ids'] as List).length, 2);
      await tester.pumpWidget(const SizedBox());
    });
  }

  testWidgets('tautan yang dibagikan membuka halaman unduh', (tester) async {
    _layar(tester, const Size(360, 780));
    await tampilkan(tester, [], tautan: 'https://vt.tiktok.com/abc/');
    expect(find.text('https://vt.tiktok.com/abc/'), findsOneWidget);
    await tester.ensureVisible(find.text('Terbaik'));
    await tenang(tester);
    await tester.tap(find.text('MP3'));
    await tenang(tester);
    await tester.tap(find.widgetWithText(InkWell, 'Unduh').first);
    await tenang(tester);
    final c = _panggilan.lastWhere((c) => c.method == 'unduh').arguments as Map;
    expect(c, {'tautan': 'https://vt.tiktok.com/abc/', 'ke': 'mp3'});
    await tester.pumpWidget(const SizedBox());
  });

  testWidgets('file yang selesai bertuliskan sudah terdownload', (tester) async {
    _layar(tester, const Size(360, 780));
    await tampilkan(tester, contoh);
    expect(find.textContaining('Sudah terdownload'), findsOneWidget);
    expect(find.text('Kompres 1 file'), findsOneWidget);
    await tester.pumpWidget(const SizedBox());
  });

  // Potret layar untuk diperiksa mata: flutter test --update-goldens --dart-define=POTRET=true
  if (const bool.fromEnvironment('POTRET')) {
    for (final terang in Brightness.values) {
      for (final (nama, isi) in [('kosong', <Map<String, Object?>>[]), ('isi', contoh)]) {
        for (final t in ['Kompres', 'Unduh', 'Ubah format']) {
          testWidgets('potret ${terang.name} $nama $t', (tester) async {
            _layar(tester, const Size(360, 780), terang: terang);
            await tampilkan(tester, isi);
            await tester.tap(tab(t));
            await tenang(tester);
            await expectLater(find.byType(Aplikasi), matchesGoldenFile('potret/${terang.name}-$nama-${t.split(' ').first}.png'));
            if (isi.isNotEmpty && t == 'Ubah format') {
              await tester.tap(find.text('faktur.pdf'));
              await tenang(tester);
              await expectLater(find.byType(Aplikasi), matchesGoldenFile('potret/${terang.name}-tujuan.png'));
            }
            await tester.pumpWidget(const SizedBox());
          });
        }
      }
    }
  }
}
