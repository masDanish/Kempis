import 'dart:io';

import 'package:flutter/gestures.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kempis/bahasa.dart';
import 'package:kempis/desktop/aplikasi.dart';
import 'package:kempis/desktop/kendali.dart';
import 'package:kempis/desktop/mesin_kerja.dart';
import 'package:kempis/model.dart';
import 'package:material_ui/material_ui.dart';

import 'kempis_test.dart' show contoh;

const _format = {
  'pdf': ['docx', 'doc', 'odt', 'rtf', 'txt', 'html', 'epub', 'md', 'xlsx', 'csv', 'pptx', 'jpg', 'png'],
};

/// Mesin tiruan yang mencatat perintahnya.
class Tiruan extends MesinKerja {
  Tiruan(super.berubah, super.mati) {
    kini = this;
  }
  static late Tiruan kini;
  final perintah = <(String, Map<String, Object?>)>[];

  @override
  Future<void> mulai() async {}

  @override
  Future<void> tutup() async {}

  @override
  Future<Object?> kirim(String p, [Map<String, Object?> isi = const {}]) async {
    perintah.add((p, isi));
    return switch (p) {
      'format' => _format,
      'setelan' || 'folder' => {'folder': isi['jalur'] ?? r'C:\Users\saya\Downloads\Kempis', 'bawaan': r'C:\Users\saya\Downloads\Kempis'},
      'tambah' => {'terlaluBesar': [], 'tidakTerbaca': [], 'belumDidukung': ['data.xyz'], 'dipotong': false},
      'unduh' => (isi['tautan'] as String).startsWith('http') ? null : 'Tautan ini tidak lengkap.',
      _ => null,
    };
  }

  Iterable<Map<String, Object?>> yang(String p) => perintah.where((x) => x.$1 == p).map((x) => x.$2);
}

final _jendela = <MethodCall>[];

Future<void> buka(WidgetTester tester, List<Map<String, Object?>> isi, {Size ukuran = const Size(1180, 730), Brightness b = Brightness.light}) async {
  tester.view
    ..physicalSize = ukuran
    ..devicePixelRatio = 1;
  tester.platformDispatcher.platformBrightnessTestValue = b;
  addTearDown(tester.view.reset);
  addTearDown(tester.platformDispatcher.clearAllTestValues);
  _jendela.clear();
  tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(const MethodChannel('kempis/jendela'), (c) async {
    _jendela.add(c);
    return switch (c.method) { 'pilihFile' => [r'C:\foto.jpg'], 'fileDisalin' => <String>[], 'buka' => true, _ => null };
  });
  buatMesin = Tiruan.new;
  await tester.pumpWidget(AplikasiDesktop(const [], key: UniqueKey()));
  await tester.pump();
  Tiruan.kini.berubah(Keadaan.dari({'isi': isi}));
  await tester.pump(const Duration(seconds: 2));
}

Future<void> tekan(WidgetTester tester, LogicalKeyboardKey k, {bool ctrl = false}) async {
  if (ctrl) await tester.sendKeyDownEvent(LogicalKeyboardKey.controlLeft);
  await tester.sendKeyEvent(k);
  if (ctrl) await tester.sendKeyUpEvent(LogicalKeyboardKey.controlLeft);
  await tester.pump(const Duration(milliseconds: 400));
}

void main() {
  setUp(() {
    pilihanBahasa = 'id';
    SimpananBahasa.berkas = null;
  });
  setUpAll(() async {
    for (final (nama, isi) in [
      ('Instrument Sans', ['InstrumentSans-400', 'InstrumentSans-500', 'InstrumentSans-600']),
      ('Geist Mono', ['GeistMono-400', 'GeistMono-500']),
      ('Lucide', ['Lucide']),
    ]) {
      final f = FontLoader(nama);
      for (final x in isi) {
        f.addFont(File('assets/huruf/$x.ttf').readAsBytes().then((b) => ByteData.sublistView(b)));
      }
      await f.load();
    }
  });

  for (final (bahasa, ukuran) in const [('id', Size(1180, 730)), ('id', Size(884, 561)), ('en', Size(1180, 730)), ('en', Size(884, 561))]) {
    testWidgets('semua halaman muat di ${ukuran.width.toInt()} x ${ukuran.height.toInt()}, $bahasa', (tester) async {
      pilihanBahasa = bahasa;
      for (final isi in [<Map<String, Object?>>[], contoh]) {
        await buka(tester, isi, ukuran: ukuran);
        for (final k in [LogicalKeyboardKey.digit2, LogicalKeyboardKey.digit3, LogicalKeyboardKey.digit1]) {
          await tekan(tester, k, ctrl: true);
          expect(tester.takeException(), isNull);
        }
      }
    });
  }

  testWidgets('tombol utama mengirim kualitas yang dipilih', (tester) async {
    await buka(tester, contoh);
    await tester.tap(find.text('Paling kecil'));
    await tester.pump(const Duration(milliseconds: 200));
    await tester.tap(find.text('Kompres 1 file'));
    expect(Tiruan.kini.yang('mulai').single, {'tugas': 'kompres', 'tingkat': 'kecil'});
  });

  testWidgets('memilih, membuka, dan mengeluarkan lewat papan tik', (tester) async {
    await buka(tester, contoh);
    final id = [for (final b in contoh.where((b) => b['tugas'] == 'kompres')) b['id']! as int];
    await tester.tap(find.text('liburan-bromo.mp4'));
    await tekan(tester, LogicalKeyboardKey.arrowDown);
    await tekan(tester, LogicalKeyboardKey.delete);
    // Baris kedua sedang berjalan, jadi dibatalkan dan bukan dihapus.
    expect(Tiruan.kini.yang('batal').single['ids'], [id[1]]);
    expect(Tiruan.kini.yang('hapus'), isEmpty);
    await tekan(tester, LogicalKeyboardKey.keyA, ctrl: true);
    await tekan(tester, LogicalKeyboardKey.delete);
    expect(Tiruan.kini.yang('hapus').single['ids'], [id[0], id[2], id[3]]);
    await tester.pump(const Duration(seconds: 1));
  });

  testWidgets('menu klik kanan muncul dan bekerja', (tester) async {
    await buka(tester, contoh);
    await tekan(tester, LogicalKeyboardKey.digit2, ctrl: true);
    await tester.tap(find.text('instagram.com'), buttons: kSecondaryButton);
    await tester.pumpAndSettle(const Duration(milliseconds: 100), EnginePhase.sendSemanticsUpdate, const Duration(seconds: 1)).catchError((_) => 0);
    await tester.tap(find.text('Coba lagi'));
    await tester.pump(const Duration(milliseconds: 400));
    expect(Tiruan.kini.yang('ulang'), hasLength(1));
  });

  testWidgets('format tujuan dipilih dari daftar', (tester) async {
    await buka(tester, contoh);
    await tekan(tester, LogicalKeyboardKey.digit3, ctrl: true);
    // Panel kanan mengganti semua PDF sekaligus.
    await tester.tap(find.byType(PilihFormat).last);
    await tester.pump(const Duration(milliseconds: 300));
    await tester.tap(find.text('EPUB'));
    await tester.pump(const Duration(milliseconds: 300));
    final p = Tiruan.kini.yang('ke').single;
    expect(p['ke'], 'epub');
    expect(p['ids'], hasLength(2));
  });

  testWidgets('file yang dijatuhkan masuk, yang tidak didukung diberitahukan', (tester) async {
    await buka(tester, contoh);
    Future<void> dari(String m, Object? isi) => tester.binding.defaultBinaryMessenger.handlePlatformMessage(
      'kempis/jendela',
      const StandardMethodCodec().encodeMethodCall(MethodCall(m, isi)),
      (_) {},
    );
    await dari('seret', true);
    await tester.pump();
    expect(find.text('Lepaskan untuk dikompres'), findsOneWidget);
    await dari('jatuh', [r'C:\a.jpg', r'C:\data.xyz']);
    await tester.pump(const Duration(milliseconds: 300));
    expect(find.text('Lepaskan untuk dikompres'), findsNothing);
    expect(Tiruan.kini.yang('tambah').single['jalur'], [r'C:\a.jpg', r'C:\data.xyz']);
    expect(find.textContaining('data.xyz'), findsOneWidget);
    // Masih ada yang berjalan, jadi menutup jendela ditanyakan dulu.
    await dari('tutup', null);
    await tester.pump(const Duration(milliseconds: 400));
    expect(_jendela.where((c) => c.method == 'keluar'), isEmpty);
    await tester.tap(find.text('Hentikan dan tutup'));
    await tester.pump(const Duration(milliseconds: 400));
    expect(_jendela.where((c) => c.method == 'keluar'), hasLength(1));
  });

  testWidgets('bahasa diganti dari bilah samping, mesinnya ikut diberi tahu', (tester) async {
    await buka(tester, contoh);
    await tester.tap(find.text('Bahasa Indonesia'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 400));
    await tester.tap(find.text('English'));
    await tester.pump(const Duration(milliseconds: 600));
    expect(find.text('Compress 1 file'), findsOneWidget);
    expect(find.textContaining('Kompres'), findsNothing);
    expect(find.text('Component licenses'), findsOneWidget);
    expect(Tiruan.kini.yang('bahasa').last, {'bahasa': 'en'});
  });

  testWidgets('kabar dikirim setelah semuanya selesai', (tester) async {
    await buka(tester, contoh);
    Tiruan.kini.berubah(
      Keadaan.dari({
        'isi': [
          for (final b in contoh)
            if (b['tugas'] == 'kompres' && b['status'] == 'proses') {...b, 'status': 'selesai', 'hasilNama': 'rekaman-rapat_kecil.m4a', 'hasilUkuran': 9 << 20, 'hasilJumlah': 1} else b,
        ],
      }),
    );
    await tester.pump(const Duration(seconds: 1));
    final k = _jendela.where((c) => c.method == 'kabar').single.arguments as List;
    expect(k.first, 'Sudah terdownload');
  });

  // Gambar untuk dilihat sendiri: set KEMPIS_GAMBAR ke folder tujuannya.
  final folder = Platform.environment['KEMPIS_GAMBAR'];
  for (final (bahasa, b) in [for (final x in ['id', 'en']) for (final t in Brightness.values) (x, t)]) {
    testWidgets('gambar $bahasa ${b.name}', skip: folder == null, (tester) async {
      pilihanBahasa = bahasa;
      for (final (nama, isi) in [('kosong', <Map<String, Object?>>[]), ('isi', contoh)]) {
        await buka(tester, isi, b: b);
        for (final (k, h) in [(LogicalKeyboardKey.digit2, 'unduh'), (LogicalKeyboardKey.digit3, 'ubah'), (LogicalKeyboardKey.digit1, 'kompres')]) {
          await tekan(tester, k, ctrl: true);
          await tester.pump(const Duration(seconds: 2));
          await expectLater(find.byType(AplikasiDesktop), matchesGoldenFile(Uri.file('$folder\\$bahasa-$h-$nama-${b.name}.png', windows: true)));
        }
      }
    });
  }
}
