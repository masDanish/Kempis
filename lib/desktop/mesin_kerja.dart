import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import '../model.dart';

/// Diganti saat pengujian.
MesinKerja Function(void Function(Keadaan) berubah, void Function() mati) buatMesin = MesinKerja.new;

/// Mesin kompres, unduh, dan ubah format. Jalan sebagai program terpisah, jadi file yang rusak tidak ikut
/// menjatuhkan tampilannya. Keduanya saling mengirim satu baris JSON setiap kali.
class MesinKerja {
  MesinKerja(this.berubah, this.mati);

  /// Dipanggil setiap daftar pekerjaannya berubah.
  final void Function(Keadaan) berubah;

  /// Dipanggil bila mesinnya berhenti sendiri atau tidak bisa dibuka.
  final void Function() mati;

  final _tunggu = <int, Completer<Object?>>{};
  Process? _p;
  var _n = 0;
  var _ditutup = false;

  static String get _folder => '${File(Platform.resolvedExecutable).parent.path}\\mesin';

  Future<void> mulai() async {
    try {
      final p = _p = await Process.start('$_folder\\java\\bin\\javaw.exe', [
        '-XX:+UseSerialGC',
        '-XX:MaxRAMPercentage=40',
        '-XX:TieredStopAtLevel=4',
        '-Dfile.encoding=UTF-8',
        '-Dkempis.alat=$_folder\\alat',
        '-cp',
        '$_folder\\jar\\*',
        'com.kempis.app.UtamaKt',
      ]);
      p.stdout.transform(utf8.decoder).transform(const LineSplitter()).listen(_baca);
      final data = Platform.environment['LOCALAPPDATA'];
      final catatan = data == null ? null : File('$data\\Kempis\\catatan.log');
      await catatan?.parent.create(recursive: true);
      final tulis = catatan?.openWrite();
      p.stderr.listen(tulis?.add ?? (_) {});
      unawaited(
        p.exitCode.then((_) {
          _p = null;
          for (final c in _tunggu.values) {
            c.complete(null);
          }
          _tunggu.clear();
          tulis?.close();
          if (!_ditutup) mati();
        }),
      );
    } on Exception {
      mati();
    }
  }

  void _baca(String baris) {
    final j = jsonDecode(baris) as Map;
    if (j['daftar'] case final Map d) {
      berubah(Keadaan.dari(d));
    } else if (j['n'] case final int n) {
      _tunggu.remove(n)?.complete(j['hasil']);
    }
  }

  Future<Object?> kirim(String perintah, [Map<String, Object?> isi = const {}]) {
    final p = _p;
    if (p == null) return Future.value();
    final n = ++_n;
    final c = _tunggu[n] = Completer();
    p.stdin.add(utf8.encode('${jsonEncode({'n': n, 'perintah': perintah, 'isi': isi})}\n'));
    return c.future;
  }

  Future<Uint8List?> gambar(int id) async => switch (await kirim('gambar', {'id': id})) {
    final String s => base64Decode(s),
    _ => null,
  };

  /// Semua pekerjaan dihentikan dan file sementaranya dihapus.
  Future<void> tutup() async {
    _ditutup = true;
    final p = _p;
    if (p == null) return;
    await p.stdin.close();
    await p.exitCode.timeout(const Duration(seconds: 4), onTimeout: () => p.kill() ? 0 : 1);
  }
}
