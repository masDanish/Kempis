import 'dart:math' as math;

import 'package:material_ui/material_ui.dart';

import 'bahasa.dart';
import 'model.dart';
import 'tema.dart';

/// Tiga mesin di bengkel kertas: alat pres, baki masuk, dan rol cetak.
/// Bergerak sekali saat halamannya dibuka, lalu diam.
class Mesin extends StatelessWidget {
  const Mesin(this.tugas, {super.key});
  final Tugas tugas;

  @override
  Widget build(BuildContext context) => ExcludeSemantics(
    child: ConstrainedBox(
      constraints: const BoxConstraints(maxHeight: 232),
      child: AspectRatio(
        aspectRatio: 320 / 200,
        child: TweenAnimationBuilder<double>(
          tween: Tween(begin: MediaQuery.disableAnimationsOf(context) ? 1 : 0, end: 1),
          duration: const Duration(milliseconds: 1100),
          curve: const Interval(.25, 1, curve: lengkung),
          builder: (context, t, _) => CustomPaint(painter: _Pelukis(tugas, t, context.w)),
        ),
      ),
    ),
  );
}

class _Pelukis extends CustomPainter {
  _Pelukis(this.tugas, this.t, this.w);
  final Tugas tugas;
  final double t;
  final Warna w;

  static const _tulisanKertas = Color(0xFF2B2B2E);
  static const _garisKertas = Color(0xFFD2D2D6);
  static const _tepiKertas = Color(0xFFC6C6CB);

  @override
  bool shouldRepaint(_Pelukis b) => b.t != t || b.w != w || b.tugas != tugas;

  @override
  void paint(Canvas c, Size s) {
    c.scale(s.width / 320);
    switch (tugas) {
      case Tugas.kompres:
        _pres(c);
      case Tugas.unduh:
        _baki(c);
      case Tugas.ubah:
        _rol(c);
    }
  }

  Paint _isi(Color x) => Paint()..color = x;

  void _kotak(Canvas c, double x, double y, double l, double t, Color x2, [double r = 3]) =>
      c.drawRRect(RRect.fromRectAndRadius(Rect.fromLTWH(x, y, l, t), Radius.circular(r)), _isi(x2));

  void _bayang(Canvas c, double x, double l) => c.drawRRect(
    RRect.fromRectAndRadius(Rect.fromLTWH(x, 190, l, 5), const Radius.circular(3)),
    _isi(const Color(0x1A000000))..maskFilter = const MaskFilter.blur(BlurStyle.normal, 3),
  );

  static Color _diAtas(Color x) => ThemeData.estimateBrightnessForColor(x) == Brightness.light ? _tulisanKertas : Colors.white;

  void _tulis(Canvas c, String s, Offset tengah, Color x, [double ukuran = 11]) {
    final p = TextPainter(
      text: TextSpan(
        text: s,
        style: TextStyle(fontFamily: 'Geist Mono', fontSize: ukuran, height: 1, fontWeight: FontWeight.w500, color: x),
      ),
      textDirection: TextDirection.ltr,
    )..layout();
    p.paint(c, tengah - Offset(p.width / 2, p.height / 2));
    p.dispose();
  }

  // ---- Alat pres: tumpukan file ditekan sampai tipis.

  void _pres(Canvas c) {
    const lapis = [
      ('MP4', Warna.lihat, 0.0),
      ('MP3', Warna.dengar, 3.0),
      ('PDF', Warna.bacaan, -2.0),
      ('ZIP', Warna.lain, 1.0),
    ];
    const alas = 176.0;
    final tinggi = 30 - 11 * t, jeda = 5 * (1 - t);
    final atas = alas - 4 * tinggi - 3 * jeda;
    _bayang(c, 56, 208);
    // Tiang dan palang.
    for (final x in [70.0, 244.0]) {
      _kotak(c, x, 26, 6, alas - 26, w.besiMuda, 2);
    }
    _kotak(c, 56, 22, 208, 14, w.besi, 4);
    _kotak(c, 48, alas, 224, 14, w.besi, 4);
    // Ulir dan engkol.
    _kotak(c, 155, 8, 10, atas - 18, w.besiMuda, 2);
    c.save();
    c.clipRect(Rect.fromLTWH(155, 36, 10, math.max(0, atas - 46)));
    for (var y = 30.0 - 4 * (1 - t); y < atas; y += 5) {
      c.drawLine(Offset(154, y + 3), Offset(166, y), Paint()..color = w.besi.withValues(alpha: .55)..strokeWidth = 1.2);
    }
    c.restore();
    _kotak(c, 124, 4, 72, 6, w.pita, 3);
    _kotak(c, 118, 2, 10, 10, w.besi, 5);
    _kotak(c, 192, 2, 10, 10, w.besi, 5);
    // Landasan penekan.
    _kotak(c, 146, atas - 18, 28, 8, w.besi, 2);
    _kotak(c, 84, atas - 10, 152, 10, w.besi, 3);
    var y = atas;
    for (final (nama, warna, geser) in lapis) {
      final x = 94.0 + geser * (1 - .6 * t);
      _kotak(c, x + 118, y + (tinggi - 16) / 2, 44, 16, warna, 3);
      _tulis(c, nama, Offset(x + 146, y + tinggi / 2), _diAtas(warna));
      final kotak = Rect.fromLTWH(x, y, 130, tinggi - .8);
      c.drawRRect(RRect.fromRectAndRadius(kotak, const Radius.circular(1.5)), _isi(w.kertas));
      // Tepi ratusan lembar kertas.
      final garis = Paint()..color = _garisKertas..strokeWidth = .8;
      final n = 6;
      for (var i = 1; i < n; i++) {
        final gy = y + (tinggi - .8) * i / n;
        c.drawLine(Offset(x + 1, gy), Offset(x + 129, gy), garis);
      }
      c.drawRRect(
        RRect.fromRectAndRadius(kotak, const Radius.circular(1.5)),
        Paint()..style = PaintingStyle.stroke..strokeWidth = .8..color = _tepiKertas,
      );
      y += tinggi + jeda;
    }
    // Pita pengikat, ikut memendek bersama tumpukannya.
    c.drawRect(Rect.fromLTWH(112, atas, 14, alas - atas), _isi(w.pita));
  }

  // ---- Baki masuk: video dari tautan mendarat di folder.

  void _lembar(Canvas c, Offset pusat, double putar, Size s, void Function(Rect) isi) {
    c.save();
    c.translate(pusat.dx, pusat.dy);
    c.rotate(putar);
    final k = Rect.fromCenter(center: Offset.zero, width: s.width, height: s.height);
    c.drawRRect(
      RRect.fromRectAndRadius(k.shift(const Offset(0, 1.5)), const Radius.circular(5)),
      _isi(const Color(0x22000000))..maskFilter = const MaskFilter.blur(BlurStyle.normal, 3),
    );
    c.drawRRect(RRect.fromRectAndRadius(k, const Radius.circular(5)), _isi(w.kertas));
    isi(k);
    c.drawRRect(
      RRect.fromRectAndRadius(k, const Radius.circular(5)),
      Paint()..style = PaintingStyle.stroke..strokeWidth = .8..color = _tepiKertas,
    );
    c.restore();
  }

  void _baki(Canvas c) {
    _bayang(c, 60, 200);
    // Dinding belakang baki.
    _kotak(c, 64, 112, 192, 60, w.besi, 6);
    // Foto.
    _lembar(c, const Offset(108, 106), -.13, const Size(76, 124), (k) {
      final g = RRect.fromRectAndRadius(Rect.fromLTWH(k.left + 7, k.top + 7, 62, 50), const Radius.circular(3));
      c.save();
      c.clipRRect(g);
      c.drawRRect(g, _isi(const Color(0xFFCFE6E2)));
      c.drawCircle(Offset(k.left + 52, k.top + 22), 6, _isi(Warna.dengar));
      c.drawPath(
        Path()..addPolygon([
          Offset(k.left, k.top + 62), Offset(k.left + 26, k.top + 30), Offset(k.left + 40, k.top + 46),
          Offset(k.left + 50, k.top + 36), Offset(k.left + 76, k.top + 62),
        ], true),
        _isi(Warna.lihat),
      );
      c.restore();
    });
    // Rekaman suara.
    _lembar(c, const Offset(212, 108), .11, const Size(76, 120), (k) {
      const tinggi = <double>[10, 22, 14, 30, 20, 36, 16, 26, 12, 18];
      for (var i = 0; i < tinggi.length; i++) {
        _kotak(c, k.left + 10 + i * 5.8, k.top + 32 - tinggi[i] / 2, 3, tinggi[i], Warna.dengar, 1.5);
      }
    });
    // Video jatuh ke dalam baki.
    final y = 92 - 84 * (1 - t);
    _lembar(c, Offset(160, y), .03 * (1 - t), const Size(100, 132), (k) {
      final g = Rect.fromLTWH(k.left + 7, k.top + 7, 86, 58);
      c.drawRRect(RRect.fromRectAndRadius(g, const Radius.circular(3)), _isi(_tulisanKertas));
      c.drawCircle(g.center, 15, _isi(w.pita));
      c.drawPath(
        Path()..addPolygon([g.center + const Offset(-4.5, -7), g.center + const Offset(7.5, 0), g.center + const Offset(-4.5, 7)], true),
        _isi(Colors.white),
      );
    });
    // Dinding depan baki dengan label.
    c.drawPath(
      Path()
        ..moveTo(52, 122)
        ..lineTo(118, 122)
        ..quadraticBezierTo(124, 122, 127, 127)
        ..quadraticBezierTo(131, 134, 139, 134)
        ..lineTo(181, 134)
        ..quadraticBezierTo(189, 134, 193, 127)
        ..quadraticBezierTo(196, 122, 202, 122)
        ..lineTo(268, 122)
        ..lineTo(262, 184)
        ..quadraticBezierTo(261, 190, 255, 190)
        ..lineTo(65, 190)
        ..quadraticBezierTo(59, 190, 58, 184)
        ..close(),
      _isi(w.besi),
    );
    _kotak(c, 122, 150, 76, 22, w.kertas, 3);
    _kotak(c, 122, 150, 6, 22, w.pita, 1);
    _tulis(c, kata('Unduhan', 'Downloads'), const Offset(163, 161), _tulisanKertas);
  }

  // ---- Rol cetak: masuk sebagai PDF, keluar sebagai DOCX.

  void _rol(Canvas c) {
    final g = 14 * t;
    _bayang(c, 88, 144);
    void baris(double x, double y, double l, [Color warna = _garisKertas, double t = 3]) => _kotak(c, x, y, l, t, warna, 1.5);
    // Label menempel di tepi kertas (x = 220), jadi tulisannya di tengah bagian yang terlihat.
    void tab(String s, double y, Color warna, double l) {
      _kotak(c, 214, y, 6 + l, 18, warna, 3);
      _tulis(c, s, Offset(220 + l / 2, y + 9), _diAtas(warna));
    }

    // Lembar masuk, sebagian sudah tertelan rol.
    c.save();
    c.clipRect(const Rect.fromLTWH(0, 0, 320, 92));
    tab('PDF', 16 + g, Warna.bacaan, 32);
    final m = Rect.fromLTWH(100, 4 + g, 120, 120);
    c.drawRRect(RRect.fromRectAndRadius(m, const Radius.circular(4)), _isi(w.kertas));
    c.drawRRect(RRect.fromRectAndRadius(m, const Radius.circular(4)), Paint()..style = PaintingStyle.stroke..strokeWidth = .8..color = _tepiKertas);
    baris(112, 18 + g, 56, _tulisanKertas, 5);
    for (final (i, l) in const [(0, 96.0), (1, 90.0), (2, 96.0), (3, 72.0), (4, 96.0), (5, 84.0)]) {
      baris(112, 32 + g + i * 9, l);
    }
    c.restore();

    // Lembar keluar.
    c.save();
    c.clipRect(const Rect.fromLTWH(0, 112, 320, 88));
    final a = 190.0 - 96 + 6 * t - 14 * (1 - t);
    tab('DOCX', a + 64, Warna.bacaan, 38);
    final k = Rect.fromLTWH(100, a, 120, 92);
    c.drawRRect(RRect.fromRectAndRadius(k, const Radius.circular(4)), _isi(w.kertas));
    c.drawRRect(RRect.fromRectAndRadius(k, const Radius.circular(4)), Paint()..style = PaintingStyle.stroke..strokeWidth = .8..color = _tepiKertas);
    baris(112, a + 26, 56, Warna.bacaan, 5);
    for (final (i, l) in const [(0, 96.0), (1, 90.0), (2, 96.0), (3, 60.0)]) {
      baris(112, a + 40 + i * 9, l, const Color(0xFFB9C9DD));
    }
    baris(173, a + 66.0, 1.5, w.pita, 5);
    c.restore();

    // Rumah mesin dan rolnya.
    _kotak(c, 60, 84, 200, 36, w.besi, 8);
    _kotak(c, 84, 92, 152, 20, w.besiMuda, 4);
    c.save();
    c.clipRRect(RRect.fromRectAndRadius(const Rect.fromLTWH(84, 92, 152, 20), const Radius.circular(4)));
    for (var i = -1; i < 5; i++) {
      final ry = 92 + (i * 6 + 6 * t) % 24 - 2;
      c.drawRect(Rect.fromLTWH(84, ry, 152, 1), _isi(w.besi.withValues(alpha: .35)));
    }
    c.drawRect(const Rect.fromLTWH(84, 94, 152, 3), _isi(const Color(0x40FFFFFF)));
    c.restore();
    // Engkol jingga di kedua ujung.
    _kotak(c, 48, 94, 14, 16, w.pita, 4);
    _kotak(c, 258, 94, 14, 16, w.pita, 4);
  }
}
