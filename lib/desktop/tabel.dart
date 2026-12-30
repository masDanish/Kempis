import 'package:material_ui/material_ui.dart';

import '../bahasa.dart';
import '../bagian.dart';
import '../model.dart';
import '../tema.dart';
import 'kendali.dart';

/// Daftar file sebagai tabel: bisa dipilih banyak, dibuka dengan klik dua kali, dan punya menu klik kanan.
class Tabel extends StatelessWidget {
  const Tabel({
    super.key,
    required this.tugas,
    required this.isi,
    required this.terpilih,
    required this.format,
    required this.pilih,
    required this.menu,
    required this.buka,
    required this.tampilkan,
    required this.ulang,
    required this.keluarkan,
    required this.ubahKe,
  });

  final Tugas tugas;
  final List<Berkas> isi;
  final Set<int> terpilih;
  final Map<String, List<String>> format;
  final void Function(Berkas) pilih, buka, tampilkan, ulang, keluarkan;
  final void Function(Berkas, Offset) menu;
  final void Function(Berkas, String) ubahKe;

  /// Lebar kolom di kanan nama. Kolom ukuran hilang saat jendelanya sempit.
  static (double ukuran, double tengah, double status) lebar(Tugas t, double l) => (
    l > 540 ? 72 : 0,
    switch (t) { Tugas.kompres => 76, Tugas.unduh => 0, Tugas.ubah => l > 760 ? 164 : 132 },
    l > 760 ? 200 : 156,
  );

  @override
  Widget build(BuildContext context) => LayoutBuilder(
    builder: (context, batas) {
      final w = context.w;
      final (u, t, s) = lebar(tugas, batas.maxWidth);
      Widget kepala(String x, {bool kanan = false}) =>
          Text(x, maxLines: 1, textAlign: kanan ? TextAlign.right : TextAlign.left, style: Teks.kecil.copyWith(color: w.redup, fontWeight: FontWeight.w500));
      return Column(
        children: [
          Container(
            height: 32,
            padding: const EdgeInsets.symmetric(horizontal: 20),
            decoration: BoxDecoration(border: Border(bottom: BorderSide(color: w.garis))),
            child: Row(
              children: [
                Expanded(child: kepala(kata('Nama', 'Name'))),
                if (u > 0) SizedBox(width: u, child: kepala(kata('Ukuran', 'Size'), kanan: true)),
                if (t > 0) ...[
                  if (tugas == Tugas.ubah) const SizedBox(width: 20),
                  SizedBox(width: t, child: kepala(tugas == Tugas.kompres ? kata('Hasil', 'Result') : kata('Ubah ke', 'Convert to'), kanan: tugas == Tugas.kompres)),
                ],
                const SizedBox(width: 20),
                SizedBox(width: s, child: kepala('Status')),
              ],
            ),
          ),
          Expanded(
            child: ListView.builder(
              itemCount: isi.length,
              itemBuilder: (context, i) => _BarisTabel(key: ValueKey(isi[i].id), b: isi[i], t: this, kolom: (u, t, s)),
            ),
          ),
        ],
      );
    },
  );
}

class _BarisTabel extends StatefulWidget {
  const _BarisTabel({super.key, required this.b, required this.t, required this.kolom});
  final Berkas b;
  final Tabel t;
  final (double, double, double) kolom;

  @override
  State<_BarisTabel> createState() => _BarisTabelState();
}

class _BarisTabelState extends State<_BarisTabel> {
  var _tunjuk = false;
  DateTime? _klik;

  /// Klik pertama langsung memilih; yang kedua dalam waktu singkat membuka. Tidak ada jeda menunggu klik kedua.
  void _tekan() {
    final kini = DateTime.now();
    final ganda = _klik != null && kini.difference(_klik!) < const Duration(milliseconds: 420);
    _klik = ganda ? null : kini;
    widget.t.pilih(widget.b);
    if (ganda) widget.t.buka(widget.b);
  }

  /// Baris kedua di bawah nama: penjelasan hasil atau penyebab gagalnya.
  String get _jelas {
    final b = widget.b;
    return switch (b.status) {
      Status.selesai => [
        if (b.hasilJumlah > 1) jumlahFile(b.hasilJumlah),
        if (b.hasilNama != null && b.hasilJumlah < 2 && b.hasilNama != b.nama) b.hasilNama!,
        if (b.catatan.isNotEmpty) b.catatan,
      ].join(', '),
      Status.gagal || Status.optimal => b.catatan,
      _ => '',
    };
  }

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    final b = widget.b, t = widget.t;
    final (lu, lt, ls) = widget.kolom;
    final gagal = b.status == Status.gagal, dipilih = t.terpilih.contains(b.id);
    final latar = Color.alphaBlend(
      dipilih ? w.pita.withValues(alpha: .1) : w.tulisan.withValues(alpha: _tunjuk ? .03 : 0),
      w.kartu,
    );
    Widget angka(String x, double l) => SizedBox(
      width: l,
      child: Text(x, maxLines: 1, textAlign: TextAlign.right, style: isi13.copyWith(color: w.kedua)),
    );
    return Muncul(
      id: b.id,
      child: Semantics(
        selected: dipilih,
        container: true,
        child: MouseRegion(
          onEnter: (_) => setState(() => _tunjuk = true),
          onExit: (_) => setState(() => _tunjuk = false),
          child: GestureDetector(
            behavior: HitTestBehavior.opaque,
            onTap: _tekan,
            onSecondaryTapUp: (d) => t.menu(b, d.globalPosition),
            child: Container(
              constraints: const BoxConstraints(minHeight: 56),
              padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 8),
              decoration: BoxDecoration(
                color: latar,
                border: Border(bottom: BorderSide(color: w.garis)),
              ),
              child: Row(
                children: [
                  SizedBox.square(dimension: 36, child: FittedBox(child: Lembar(b))),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Tooltip(
                      message: b.asal ?? b.nama,
                      waitDuration: const Duration(milliseconds: 900),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(b.nama, maxLines: 1, overflow: TextOverflow.ellipsis, style: Teks.keterangan.copyWith(fontWeight: FontWeight.w500, color: w.tulisan)),
                          if (_jelas.isNotEmpty)
                            Text(_jelas, maxLines: gagal ? 4 : 2, overflow: TextOverflow.ellipsis, style: Teks.kecil.copyWith(color: gagal ? w.salah : w.redup)),
                        ],
                      ),
                    ),
                  ),
                  if (lu > 0) angka(_ukuran, lu),
                  if (t.tugas == Tugas.kompres) angka(b.selesai ? ukuranTeks(b.hasilUkuran) : '', lt),
                  if (t.tugas == Tugas.ubah) ...[
                    const SizedBox(width: 20),
                    SizedBox(
                      width: lt,
                      child: b.status == Status.menunggu
                          ? PilihFormat(ke: b.ke, tujuan: t.format[b.ext] ?? const [], ubah: (f) => t.ubahKe(b, f))
                          : b.ke.isEmpty
                          ? null
                          : Padding(
                              padding: const EdgeInsets.only(left: 11),
                              child: Text(tampilFormat(b.ke), style: Teks.mono.copyWith(fontSize: 13, color: w.kedua)),
                            ),
                    ),
                  ],
                  const SizedBox(width: 20),
                  SizedBox(
                    width: ls,
                    child: Stack(
                      alignment: Alignment.centerRight,
                      children: [
                        SizedBox(width: ls, child: _status(w)),
                        if (_tunjuk) ColoredBox(color: latar, child: _tombol()),
                      ],
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }

  String get _ukuran {
    final b = widget.b;
    final n = b.tugas == Tugas.unduh ? b.hasilUkuran : b.ukuran;
    return n > 0 ? ukuranTeks(n) : '';
  }

  Widget _status(Warna w) {
    final b = widget.b;
    Text teks(String x, [Color? c]) => Text(x, maxLines: 1, overflow: TextOverflow.ellipsis, style: isi13.copyWith(color: c ?? w.kedua));
    final kompres = b.tugas == Tugas.kompres;
    return switch (b.status) {
      Status.menunggu => teks(kata('Siap', 'Ready')),
      Status.antre => teks(kata('Menunggu giliran', 'Waiting its turn')),
      Status.batal => teks(kata('Dibatalkan', 'Canceled')),
      Status.gagal => teks(kata('Gagal', 'Failed'), w.salah),
      Status.optimal => teks(kata('Sudah kecil', 'Already small')),
      Status.proses => Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          teks('${b.tahap.isEmpty ? kata('Menyiapkan', 'Preparing') : b.tahap}${b.kemajuan < 0 ? '' : ' ${(b.kemajuan * 100).floor()}%'}'),
          const SizedBox(height: 5),
          Pita(nilai: b.kemajuan, id: b.id),
        ],
      ),
      Status.selesai when kompres => Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Expanded(child: teks(kata('Sudah terdownload', 'Saved'))),
              Text('−${hemat(b.ukuran, b.hasilUkuran)}%', style: isi13.copyWith(fontWeight: FontWeight.w600, color: w.jingga)),
            ],
          ),
          const SizedBox(height: 5),
          Pita(nilai: b.ukuran > 0 ? b.hasilUkuran / b.ukuran : 1, kempis: true, id: b.id),
        ],
      ),
      Status.selesai => Row(
        children: [
          Icon(Ikon.centang, size: 16, color: w.jingga),
          const SizedBox(width: 6),
          Expanded(child: teks(kata('Sudah terdownload', 'Saved'))),
        ],
      ),
    };
  }

  /// Tombolnya baru tampak saat barisnya ditunjuk, supaya tabelnya tenang. Semuanya juga ada di menu klik kanan.
  Widget _tombol() {
    final b = widget.b, t = widget.t;
    return Padding(
      padding: const EdgeInsets.only(left: 8),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          if (b.selesai) IkonKecil(Ikon.folder, kata('Tampilkan di folder', 'Show in folder'), () => t.tampilkan(b)),
          if (b.status == Status.gagal && b.ext != 'terkunci' || b.status == Status.batal) IkonKecil(Ikon.ulang, kata('Coba lagi', 'Try again'), () => t.ulang(b)),
          IkonKecil(Ikon.tutup, b.aktif ? kata('Batalkan', 'Cancel') : kata('Keluarkan dari daftar', 'Remove from list'), () => t.keluarkan(b)),
        ],
      ),
    );
  }
}
