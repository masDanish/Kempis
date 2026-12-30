import 'package:material_ui/material_ui.dart';

/// Latar, garis, dan tulisan seluruhnya abu-abu grafit. Jingga hanya dipakai pita ukuran,
/// tab yang aktif, dan satu angka penting, jadi langsung terlihat.
class Warna extends ThemeExtension<Warna> {
  const Warna({
    required this.dasar,
    required this.kartu,
    required this.angkat,
    required this.garis,
    required this.tulisan,
    required this.kedua,
    required this.redup,
    required this.pita,
    required this.alur,
    required this.jingga,
    required this.salah,
    required this.besi,
    required this.besiMuda,
    required this.kertas,
  });

  final Color dasar, kartu, angkat, garis, tulisan, kedua, redup;

  /// Pita ukuran dan jalur di bawahnya, lalu jingga yang cukup gelap untuk tulisan.
  final Color pita, alur, jingga, salah;

  /// Bahan mesin-mesin kertas pada gambar di halaman kosong.
  final Color besi, besiMuda, kertas;

  static const terang = Warna(
    dasar: Color(0xFFFAFAFA),
    kartu: Color(0xFFFFFFFF),
    angkat: Color(0xFFF4F4F5),
    garis: Color(0x14171717),
    tulisan: Color(0xFF171717),
    kedua: Color(0xFF525252),
    redup: Color(0xFF6E6E6E),
    pita: Color(0xFFE8590C),
    alur: Color(0xFFE4E4E7),
    jingga: Color(0xFFC2410C),
    salah: Color(0xFFC81E1E),
    besi: Color(0xFF2B2B2E),
    besiMuda: Color(0xFFB4B4BA),
    kertas: Color(0xFFFFFFFF),
  );

  static const gelap = Warna(
    dasar: Color(0xFF141415),
    kartu: Color(0xFF19191B),
    angkat: Color(0xFF232325),
    garis: Color(0x14EDEDED),
    tulisan: Color(0xFFEDEDED),
    kedua: Color(0xFFA1A1A6),
    redup: Color(0xFF8E8E94),
    pita: Color(0xFFFF7A2F),
    alur: Color(0xFF333337),
    jingga: Color(0xFFFF8F52),
    salah: Color(0xFFFF7B7F),
    besi: Color(0xFF45454A),
    besiMuda: Color(0xFF6C6C73),
    kertas: Color(0xFFE6E6E8),
  );

  /// Empat warna sekat map: apa yang dilihat, didengar, dibaca, dan selebihnya.
  static const lihat = Color(0xFF1B7C6F), dengar = Color(0xFFD69A1B), bacaan = Color(0xFF3A76BD), lain = Color(0xFF8F6B45);

  static Color jenis(String j) => switch (j) {
    'gambar' || 'video' => lihat,
    'audio' => dengar,
    'pdf' || 'dokumen' || 'tabel' || 'salindia' || 'teks' => bacaan,
    _ => lain,
  };

  @override
  Warna copyWith() => this;

  @override
  Warna lerp(Warna? b, double t) => t < .5 || b == null ? this : b;
}

extension Gaya on BuildContext {
  Warna get w => Theme.of(this).extension<Warna>()!;

  /// Pengguna memperbesar huruf cukup jauh sehingga tata letak sebaris tidak muat lagi.
  bool get hurufBesar => MediaQuery.textScalerOf(this).scale(16) > 21;
}

/// Lima ukuran huruf untuk seluruh aplikasi.
abstract final class Teks {
  static const angka = [FontFeature.tabularFigures()];
  static const kecil = TextStyle(fontSize: 12, height: 16 / 12, letterSpacing: .1, fontFeatures: angka);
  static const keterangan = TextStyle(fontSize: 14, height: 20 / 14, fontFeatures: angka);
  static const isi = TextStyle(fontSize: 16, height: 24 / 16, fontFeatures: angka);
  static const nama = TextStyle(fontSize: 16, height: 24 / 16, fontWeight: FontWeight.w500, fontFeatures: angka);
  static const judul = TextStyle(fontSize: 32, height: 36 / 32, fontWeight: FontWeight.w500, fontFeatures: angka);
  static const mono = TextStyle(fontFamily: 'Geist Mono', fontSize: 14, height: 20 / 14, fontWeight: FontWeight.w500);
}

/// Satu lengkung gerak untuk seluruh aplikasi.
const lengkung = Cubic(.22, 1, .36, 1);

ThemeData tema(Brightness b) {
  final w = b == Brightness.dark ? Warna.gelap : Warna.terang;
  return ThemeData(
    brightness: b,
    fontFamily: 'Instrument Sans',
    colorScheme: ColorScheme.fromSeed(seedColor: w.pita, brightness: b).copyWith(
      primary: w.tulisan,
      onPrimary: w.dasar,
      surface: w.dasar,
      onSurface: w.tulisan,
      error: w.salah,
    ),
    scaffoldBackgroundColor: w.dasar,
    splashFactory: NoSplash.splashFactory,
    highlightColor: w.garis,
    textSelectionTheme: TextSelectionThemeData(cursorColor: w.pita, selectionHandleColor: w.pita, selectionColor: w.pita.withValues(alpha: .24)),
    snackBarTheme: SnackBarThemeData(
      behavior: SnackBarBehavior.floating,
      elevation: 0,
      backgroundColor: w.tulisan,
      contentTextStyle: Teks.keterangan.copyWith(color: w.dasar, fontFamily: 'Instrument Sans'),
      closeIconColor: w.dasar,
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
    ),
    extensions: [w],
  );
}

/// Ikon Lucide. Pada ukuran 18, tebal garisnya tepat 1,5.
abstract final class Ikon {
  static const _f = 'Lucide';
  static const folder = IconData(0xe0d7, fontFamily: _f);
  static const tutup = IconData(0xe1b2, fontFamily: _f);
  static const tambah = IconData(0xe13d, fontFamily: _f);
  static const centang = IconData(0xe06c, fontFamily: _f);
  static const bawah = IconData(0xe06d, fontFamily: _f);
  static const bagikan = IconData(0xe156, fontFamily: _f);
  static const ulang = IconData(0xe149, fontFamily: _f);
  static const tempel = IconData(0xe3e8, fontFamily: _f);
  static const unduh = IconData(0xe455, fontFamily: _f);
  static const ubah = IconData(0xe411, fontFamily: _f);
  static const kompres = IconData(0xe43c, fontFamily: _f);
  static const bersihkan = IconData(0xe240, fontFamily: _f);
  static const kanan = IconData(0xe049, fontFamily: _f);
  static const bahasa = IconData(0xe0fe, fontFamily: _f);
}
