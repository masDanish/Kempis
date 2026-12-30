import 'package:flutter/services.dart';

/// Hal-hal yang hanya bisa dilakukan Windows: memilih file, membukanya, dan memberi kabar.
abstract final class Jendela {
  static const _c = MethodChannel('kempis/jendela');

  /// [apa] yang dikirim jendela: seret, lepas, jatuh, tutup.
  static void dengar(void Function(String apa, Object? isi) f) => _c.setMethodCallHandler((c) async => f(c.method, c.arguments));

  static Future<List<String>> pilihFile() async => await _c.invokeListMethod<String>('pilihFile') ?? const [];
  static Future<String?> pilihFolder(String judul) => _c.invokeMethod<String>('pilihFolder', judul);

  /// File yang disalin di Explorer, untuk Ctrl+V.
  static Future<List<String>> fileDisalin() async => await _c.invokeListMethod<String>('fileDisalin') ?? const [];

  static Future<bool> buka(String jalur) async => await _c.invokeMethod<bool>('buka', jalur) ?? false;

  /// Membuka Explorer dengan file ini terpilih.
  static Future<void> tampilkan(String jalur) => _c.invokeMethod('tampilkan', jalur);

  static Future<void> kabar(String judul, String isi) => _c.invokeMethod('kabar', [judul, isi]);

  /// Kemajuan di tombol taskbar. Negatif menghapusnya, lebih dari 1 berarti tidak bisa dihitung.
  static Future<void> kemajuan(double v) => _c.invokeMethod('kemajuan', v);

  static Future<void> keluar() => _c.invokeMethod('keluar');
}
