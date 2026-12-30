import 'package:material_ui/material_ui.dart';

import '../bahasa.dart';
import '../model.dart';
import '../tema.dart';

/// Tulisan 13 untuk tombol, tabel, dan panel. Layar komputer dibaca lebih jauh tetapi lebih rapat daripada HP.
const isi13 = TextStyle(fontSize: 13, height: 18 / 13, fontFeatures: Teks.angka);

/// Tombol setinggi 32. [utama] hitam pekat seperti di HP.
class TombolDesktop extends StatelessWidget {
  const TombolDesktop(this.label, this.tekan, {super.key, this.ikon, this.utama = false, this.lebar = false, this.pintas});
  final String label;
  final VoidCallback? tekan;
  final IconData? ikon;
  final bool utama, lebar;

  /// Pintasan papan tik, ditampilkan di keterangan saat ditunjuk.
  final String? pintas;

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    final mati = tekan == null;
    final depan = (utama ? w.dasar : w.tulisan).withValues(alpha: mati ? .5 : 1);
    final t = Material(
      color: utama ? w.tulisan.withValues(alpha: mati ? .32 : 1) : w.kartu,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(6),
        side: utama ? BorderSide.none : BorderSide(color: w.tulisan.withValues(alpha: .14)),
      ),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: tekan,
        hoverColor: utama ? w.dasar.withValues(alpha: .14) : w.tulisan.withValues(alpha: .05),
        focusColor: w.pita.withValues(alpha: .28),
        child: SizedBox(
          height: lebar ? 40 : 32,
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 12),
            child: Row(
              mainAxisSize: lebar ? MainAxisSize.max : MainAxisSize.min,
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                if (ikon != null) ...[Icon(ikon, size: 16, color: depan), const SizedBox(width: 8)],
                Flexible(
                  child: Text(label, maxLines: 1, overflow: TextOverflow.ellipsis, style: (lebar ? Teks.keterangan : isi13).copyWith(color: depan, fontWeight: FontWeight.w500)),
                ),
              ],
            ),
          ),
        ),
      ),
    );
    return pintas == null ? t : Tooltip(message: pintas, child: t);
  }
}

/// Tombol ikon 28 x 28 untuk baris tabel.
class IkonKecil extends StatelessWidget {
  const IkonKecil(this.ikon, this.label, this.tekan, {super.key});
  final IconData ikon;
  final String label;
  final VoidCallback tekan;

  @override
  Widget build(BuildContext context) => Tooltip(
    message: label,
    child: Semantics(
      button: true,
      label: label,
      child: InkWell(
        borderRadius: BorderRadius.circular(6),
        hoverColor: context.w.tulisan.withValues(alpha: .08),
        onTap: tekan,
        child: SizedBox.square(dimension: 28, child: Icon(ikon, size: 16, color: context.w.kedua)),
      ),
    ),
  );
}

/// Satu pilihan dengan bulatan di depannya.
class PilihanBulat extends StatelessWidget {
  const PilihanBulat({super.key, required this.judul, required this.aktif, required this.tekan, this.jelas});
  final String judul;
  final String? jelas;
  final bool aktif;
  final VoidCallback tekan;

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    return Semantics(
      inMutuallyExclusiveGroup: true,
      checked: aktif,
      child: InkWell(
        borderRadius: BorderRadius.circular(6),
        hoverColor: w.tulisan.withValues(alpha: .05),
        onTap: tekan,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 7),
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              AnimatedContainer(
                duration: const Duration(milliseconds: 140),
                curve: lengkung,
                width: 16,
                height: 16,
                margin: const EdgeInsets.only(top: 1, right: 10),
                decoration: BoxDecoration(
                  shape: BoxShape.circle,
                  color: w.kartu,
                  border: Border.all(color: aktif ? w.tulisan : w.tulisan.withValues(alpha: .36), width: aktif ? 5 : 1.5),
                ),
              ),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(judul, style: isi13.copyWith(color: w.tulisan, fontWeight: FontWeight.w500)),
                    if (jelas != null) Text(jelas!, style: Teks.kecil.copyWith(color: w.redup)),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

String tampilFormat(String f) => f == 'tgz' ? 'TAR.GZ' : f.toUpperCase();

/// Tombol format tujuan. Daftarnya muncul tepat di bawah tombolnya.
class PilihFormat extends StatelessWidget {
  const PilihFormat({super.key, required this.ke, required this.tujuan, required this.ubah});
  final String ke;
  final List<String> tujuan;
  final ValueChanged<String> ubah;

  Future<void> _buka(BuildContext context) async {
    final kotak = context.findRenderObject()! as RenderBox;
    final r = kotak.localToGlobal(Offset.zero) & kotak.size;
    final f = await showGeneralDialog<String>(
      context: context,
      barrierDismissible: true,
      barrierLabel: kata('Tutup', 'Close'),
      barrierColor: Colors.transparent,
      transitionDuration: const Duration(milliseconds: 140),
      transitionBuilder: (context, a, _, anak) => FadeTransition(opacity: CurvedAnimation(parent: a, curve: lengkung), child: anak),
      pageBuilder: (context, _, _) => CustomSingleChildLayout(delegate: _DiDekat(r), child: _DaftarFormat(golongkan(tujuan), ke)),
    );
    if (f != null) ubah(f);
  }

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    return Semantics(
      button: true,
      label: kata('Format tujuan ${tampilFormat(ke)}', 'Convert to ${tampilFormat(ke)}'),
      excludeSemantics: true,
      child: Material(
        color: w.angkat,
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(6), side: BorderSide(color: w.garis)),
        clipBehavior: Clip.antiAlias,
        child: InkWell(
          onTap: () => _buka(context),
          hoverColor: w.tulisan.withValues(alpha: .05),
          child: SizedBox(
            height: 30,
            child: Padding(
              padding: const EdgeInsets.fromLTRB(10, 0, 6, 0),
              child: Row(
                children: [
                  Text(tampilFormat(ke), style: Teks.mono.copyWith(fontSize: 13, color: w.tulisan)),
                  const SizedBox(width: 8),
                  Expanded(child: Text(namaFormat[ke] ?? '', maxLines: 1, overflow: TextOverflow.ellipsis, style: Teks.kecil.copyWith(color: w.redup))),
                  Icon(Ikon.bawah, size: 14, color: w.redup),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

/// Di bawah [r] bila muat, kalau tidak di atasnya.
class _DiDekat extends SingleChildLayoutDelegate {
  _DiDekat(this.r);
  final Rect r;

  @override
  BoxConstraints getConstraintsForChild(BoxConstraints c) => BoxConstraints(maxWidth: 372, maxHeight: (c.maxHeight - 16).clamp(120, 520));

  @override
  Offset getPositionForChild(Size s, Size a) {
    final x = r.left.clamp(8.0, (s.width - a.width - 8).clamp(8.0, double.infinity));
    final y = r.bottom + 4 + a.height <= s.height - 8 ? r.bottom + 4 : (r.top - 4 - a.height >= 8 ? r.top - 4 - a.height : (s.height - a.height) / 2);
    return Offset(x, y);
  }

  @override
  bool shouldRelayout(_DiDekat b) => b.r != r;
}

class _DaftarFormat extends StatelessWidget {
  const _DaftarFormat(this.golongan, this.ke);
  final Map<String, List<String>> golongan;
  final String ke;

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    return Material(
      color: w.kartu,
      elevation: 12,
      shadowColor: Colors.black.withValues(alpha: .4),
      surfaceTintColor: Colors.transparent,
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(10), side: BorderSide(color: w.garis)),
      clipBehavior: Clip.antiAlias,
      child: SingleChildScrollView(
        padding: const EdgeInsets.fromLTRB(12, 4, 12, 12),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            for (final MapEntry(key: judul, value: isi) in golongan.entries) ...[
              Padding(padding: const EdgeInsets.fromLTRB(2, 10, 2, 6), child: Text(judul, style: Teks.kecil.copyWith(color: w.redup))),
              Wrap(
                spacing: 6,
                runSpacing: 6,
                children: [
                  for (final f in isi)
                    SizedBox(
                      width: 111,
                      child: Material(
                        color: f == ke ? w.tulisan : w.angkat,
                        borderRadius: BorderRadius.circular(6),
                        clipBehavior: Clip.antiAlias,
                        child: InkWell(
                          autofocus: f == ke,
                          hoverColor: (f == ke ? w.dasar : w.tulisan).withValues(alpha: .08),
                          onTap: () => Navigator.pop(context, f),
                          child: Padding(
                            padding: const EdgeInsets.fromLTRB(10, 6, 6, 6),
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(tampilFormat(f), style: Teks.mono.copyWith(fontSize: 13, height: 18 / 13, color: f == ke ? w.dasar : w.tulisan)),
                                Text(
                                  f == 'mp4' ? kata('Paling umum', 'Most common') : namaFormat[f] ?? '',
                                  maxLines: 1,
                                  overflow: TextOverflow.ellipsis,
                                  style: Teks.kecil.copyWith(color: f == ke ? w.dasar.withValues(alpha: .72) : w.redup),
                                ),
                              ],
                            ),
                          ),
                        ),
                      ),
                    ),
                ],
              ),
            ],
          ],
        ),
      ),
    );
  }
}
