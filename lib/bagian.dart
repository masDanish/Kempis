import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import 'model.dart';
import 'tema.dart';

const perintah = MethodChannel('kempis/perintah');

/// Gambar mini hasil sebuah file. Versi desktop menggantinya dengan miliknya sendiri.
Future<Uint8List?> Function(int id) ambilGambar = (id) => perintah.invokeMethod<Uint8List>('gambar', {'id': id});

/// Tombol ikon 44 x 44 dengan keterangan untuk pembaca layar.
class TombolIkon extends StatelessWidget {
  const TombolIkon(this.ikon, this.label, this.tekan, {super.key, this.warna});
  final IconData ikon;
  final String label;
  final VoidCallback? tekan;
  final Color? warna;

  @override
  Widget build(BuildContext context) => Tooltip(
    message: label,
    child: Semantics(
      button: true,
      label: label,
      child: InkResponse(
        onTap: tekan,
        radius: 22,
        containedInkWell: true,
        highlightShape: BoxShape.rectangle,
        borderRadius: BorderRadius.circular(10),
        child: SizedBox.square(dimension: 44, child: Icon(ikon, size: 18, color: warna ?? context.w.kedua)),
      ),
    ),
  );
}

/// Tombol besar. [utama] hitam pekat, selain itu permukaan abu-abu bergaris tipis.
class Tombol extends StatefulWidget {
  const Tombol(this.label, this.tekan, {super.key, this.ikon, this.utama = true});
  final String label;
  final VoidCallback? tekan;
  final IconData? ikon;
  final bool utama;

  @override
  State<Tombol> createState() => _TombolState();
}

class _TombolState extends State<Tombol> {
  var _turun = false;

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    final depan = widget.utama ? w.dasar : w.tulisan;
    return AnimatedScale(
      scale: _turun ? .98 : 1,
      duration: const Duration(milliseconds: 120),
      curve: lengkung,
      child: Material(
        color: widget.utama ? w.tulisan : w.angkat,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(10),
          side: widget.utama ? BorderSide.none : BorderSide(color: w.garis),
        ),
        clipBehavior: Clip.antiAlias,
        child: InkWell(
          onTap: widget.tekan,
          onHighlightChanged: (v) => setState(() => _turun = v),
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
            child: Row(
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                if (widget.ikon != null) ...[Icon(widget.ikon, size: 18, color: depan), const SizedBox(width: 8)],
                Flexible(child: Text(widget.label, textAlign: TextAlign.center, style: Teks.nama.copyWith(color: depan))),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

/// Beberapa pilihan dalam satu wadah. Kolomnya berkurang bila huruf diperbesar.
class Pilihan<T> extends StatelessWidget {
  const Pilihan({super.key, required this.semua, required this.nilai, required this.nama, required this.ubah, this.kolom = 3});
  final List<T> semua;
  final T nilai;
  final String Function(T) nama;
  final ValueChanged<T> ubah;
  final int kolom;

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    // Yang terpilih selalu lebih terang daripada wadahnya, di mode terang maupun gelap.
    final gelap = Theme.of(context).brightness == Brightness.dark;
    final wadah = gelap ? w.kartu : w.angkat, naik = gelap ? w.alur : w.kartu;
    final n = context.hurufBesar ? (kolom > 3 ? 2 : 1) : kolom;
    Widget satu(T x) {
      final aktif = x == nilai;
      return Expanded(
        child: Semantics(
          inMutuallyExclusiveGroup: true,
          selected: aktif,
          button: true,
          child: Padding(
            padding: const EdgeInsets.all(2),
            child: AnimatedContainer(
              duration: const Duration(milliseconds: 160),
              curve: lengkung,
              decoration: BoxDecoration(
                color: aktif ? naik : naik.withValues(alpha: 0),
                borderRadius: BorderRadius.circular(8),
                border: Border.all(color: aktif ? w.garis : w.garis.withValues(alpha: 0)),
              ),
              child: InkWell(
                borderRadius: BorderRadius.circular(8),
                onTap: () => ubah(x),
                child: Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 4, vertical: 9),
                  child: Text(
                    nama(x),
                    textAlign: TextAlign.center,
                    style: Teks.keterangan.copyWith(color: aktif ? w.tulisan : w.kedua, fontWeight: FontWeight.w500),
                  ),
                ),
              ),
            ),
          ),
        ),
      );
    }

    return Container(
      padding: const EdgeInsets.all(2),
      decoration: BoxDecoration(color: wadah, borderRadius: BorderRadius.circular(12), border: Border.all(color: w.garis)),
      child: Column(
        children: [
          for (var i = 0; i < semua.length; i += n)
            Row(
              children: [
                for (var j = i; j < i + n; j++) j < semua.length ? satu(semua[j]) : const Expanded(child: SizedBox()),
              ],
            ),
        ],
      ),
    );
  }
}

/// Pita ukuran, ciri khas Kempis: jalurnya sepanjang ukuran asli, pitanya mengempis ke ukuran hasil.
class Pita extends StatefulWidget {
  const Pita({super.key, required this.nilai, this.kempis = false, this.tebal = 4, this.id});

  /// 0 sampai 1, atau negatif bila kemajuannya tidak bisa dihitung.
  final double nilai;

  /// Mulai penuh lalu menyusut, dipakai saat file selesai dikompres.
  final bool kempis;
  final double tebal;

  /// Penanda filenya, supaya gerak mengempis hanya diputar sekali walau daftarnya digulir.
  final int? id;

  @override
  State<Pita> createState() => _PitaState();
}

class _PitaState extends State<Pita> {
  static final _sudah = <int>{};
  late double _awal;

  @override
  void initState() {
    super.initState();
    _atur();
  }

  @override
  void didUpdateWidget(Pita lama) {
    super.didUpdateWidget(lama);
    if (lama.kempis != widget.kempis) _atur();
  }

  void _atur() {
    final id = widget.id;
    _awal = widget.kempis && (id == null || _sudah.add(id)) ? 1 : widget.nilai.clamp(0, 1);
  }

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    final diam = MediaQuery.disableAnimationsOf(context);
    final Pita(:nilai, :kempis, :tebal) = widget;
    if (nilai < 0) {
      return ClipRRect(
        borderRadius: BorderRadius.circular(tebal / 2),
        child: LinearProgressIndicator(value: diam ? .5 : null, minHeight: tebal, color: w.pita, backgroundColor: w.alur),
      );
    }
    return TweenAnimationBuilder<double>(
      key: ValueKey(kempis),
      tween: Tween(begin: _awal, end: nilai.clamp(0, 1)),
      duration: diam ? Duration.zero : Duration(milliseconds: kempis ? 900 : 300),
      curve: lengkung,
      builder: (context, v, _) => CustomPaint(
        size: Size(double.infinity, tebal),
        painter: _PelukisPita(v, w.pita, w.alur),
      ),
    );
  }
}

class _PelukisPita extends CustomPainter {
  _PelukisPita(this.v, this.pita, this.alur);
  final double v;
  final Color pita, alur;

  @override
  void paint(Canvas c, Size s) {
    final r = Radius.circular(s.height / 2);
    c.drawRRect(RRect.fromRectAndRadius(Offset.zero & s, r), Paint()..color = alur);
    if (v > 0) {
      c.drawRRect(RRect.fromRectAndRadius(Offset.zero & Size((s.width * v).clamp(s.height, s.width), s.height), r), Paint()..color = pita);
    }
  }

  @override
  bool shouldRepaint(_PelukisPita b) => b.v != v || b.pita != pita || b.alur != alur;
}

/// Lembar kecil bertuliskan formatnya, dengan sekat berwarna menurut jenis file.
/// Begitu hasilnya jadi, foto dan video menampilkan gambarnya sendiri.
class Lembar extends StatefulWidget {
  const Lembar(this.b, {super.key});
  final Berkas b;

  @override
  State<Lembar> createState() => _LembarState();
}

class _LembarState extends State<Lembar> {
  static final _ingatan = <int, Uint8List?>{};
  Uint8List? _gambar;

  @override
  void initState() {
    super.initState();
    _muat();
  }

  @override
  void didUpdateWidget(Lembar lama) {
    super.didUpdateWidget(lama);
    if (lama.b.status != widget.b.status) _muat();
  }

  Future<void> _muat() async {
    final b = widget.b;
    if (!b.selesai) return;
    if (!_ingatan.containsKey(b.id)) _ingatan[b.id] = await ambilGambar(b.id);
    if (mounted) setState(() => _gambar = _ingatan[b.id]);
  }

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    final b = widget.b;
    final g = b.selesai ? _gambar : null;
    if (g != null) {
      return Container(
        width: 48,
        height: 48,
        clipBehavior: Clip.antiAlias,
        decoration: BoxDecoration(borderRadius: BorderRadius.circular(6)),
        // Garis tipis supaya gambar putih tetap terlihat tepinya di atas kartu putih.
        foregroundDecoration: BoxDecoration(borderRadius: BorderRadius.circular(6), border: Border.all(color: w.garis)),
        child: Image.memory(g, fit: BoxFit.cover, gaplessPlayback: true),
      );
    }
    final nama = b.selesai && b.hasilNama != null && b.hasilNama!.contains('.') ? b.hasilNama!.split('.').last : b.ext;
    return SizedBox.square(
      dimension: 48,
      child: CustomPaint(
        painter: _PelukisLembar(w, Warna.jenis(b.selesai && b.tugas == Tugas.ubah ? jenisHasil(b.ke) : b.jenis)),
        child: Padding(
          padding: const EdgeInsets.fromLTRB(5, 20, 11, 8),
          child: FittedBox(
            fit: BoxFit.scaleDown,
            child: Text(
              nama.isEmpty || nama.length > 5 ? (b.tugas == Tugas.unduh ? 'URL' : 'FILE') : nama.toUpperCase(),
              textScaler: TextScaler.noScaling,
              style: Teks.mono.copyWith(fontSize: 12, height: 1, color: w.kedua),
            ),
          ),
        ),
      ),
    );
  }
}

class _PelukisLembar extends CustomPainter {
  _PelukisLembar(this.w, this.sekat);
  final Warna w;
  final Color sekat;

  @override
  void paint(Canvas c, Size s) {
    c.drawRRect(RRect.fromLTRBR(36, 22, 46, 36, const Radius.circular(3)), Paint()..color = sekat);
    final p = Path()
      ..moveTo(6, 2)
      ..lineTo(29, 2)
      ..lineTo(40, 13)
      ..lineTo(40, 42)
      ..quadraticBezierTo(40, 46, 36, 46)
      ..lineTo(6, 46)
      ..quadraticBezierTo(2, 46, 2, 42)
      ..lineTo(2, 6)
      ..quadraticBezierTo(2, 2, 6, 2)
      ..close();
    final garis = Paint()
      ..style = PaintingStyle.stroke
      ..strokeWidth = 1
      ..strokeJoin = StrokeJoin.round
      ..color = Color.alphaBlend(w.tulisan.withValues(alpha: .18), w.kartu);
    c.drawPath(p, Paint()..color = w.kartu);
    c.drawPath(p, garis);
    c.drawPath(Path()..moveTo(29, 2)..lineTo(29, 13)..lineTo(40, 13), garis);
  }

  @override
  bool shouldRepaint(_PelukisLembar b) => b.w != w || b.sekat != sekat;
}

/// Muncul sekali dengan sedikit naik. Tidak diulang saat barisnya digulir keluar lalu kembali.
class Muncul extends StatefulWidget {
  const Muncul({super.key, required this.id, required this.child});
  final int id;
  final Widget child;

  @override
  State<Muncul> createState() => _MunculState();
}

class _MunculState extends State<Muncul> {
  static final _pernah = <int>{};
  late final _baru = _pernah.add(widget.id);

  @override
  Widget build(BuildContext context) {
    if (!_baru || MediaQuery.disableAnimationsOf(context)) return widget.child;
    return TweenAnimationBuilder<double>(
      tween: Tween(begin: 0, end: 1),
      duration: const Duration(milliseconds: 320),
      curve: lengkung,
      builder: (context, t, anak) => Opacity(opacity: t, child: Transform.translate(offset: Offset(0, 8 * (1 - t)), child: anak)),
      child: widget.child,
    );
  }
}

/// Judul yang lebarnya dirapatkan sampai baris-barisnya hampir sama panjang, jadi tidak ada satu kata yang tertinggal
/// sendirian di baris terakhir.
class JudulSeimbang extends StatelessWidget {
  const JudulSeimbang(this.teks, {super.key, required this.gaya});
  final String teks;
  final TextStyle gaya;

  @override
  Widget build(BuildContext context) => LayoutBuilder(
    builder: (context, batas) {
      final p = TextPainter(
        text: TextSpan(text: teks, style: DefaultTextStyle.of(context).style.merge(gaya)),
        textDirection: TextDirection.ltr,
        textScaler: MediaQuery.textScalerOf(context),
      );
      int baris(double lebar) => (p..layout(maxWidth: lebar)).computeLineMetrics().length;
      final jumlah = baris(batas.maxWidth);
      var sempit = 0.0, cukup = batas.maxWidth;
      while (jumlah > 1 && cukup - sempit > 4) {
        final tengah = (sempit + cukup) / 2;
        baris(tengah) > jumlah ? sempit = tengah : cukup = tengah;
      }
      p.dispose();
      return ConstrainedBox(constraints: BoxConstraints(maxWidth: cukup), child: Text(teks, style: gaya));
    },
  );
}

/// Tanda Kempis: dua arah yang menekan satu pita.
class Tanda extends CustomPainter {
  Tanda(this.tinta, this.pita);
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
  bool shouldRepaint(Tanda b) => b.tinta != tinta || b.pita != pita;
}
