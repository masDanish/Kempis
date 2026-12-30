import 'package:material_ui/material_ui.dart';

import 'bahasa.dart';
import 'bagian.dart';
import 'model.dart';
import 'tema.dart';

/// Satu file atau satu unduhan. Semua keadaan memakai susunan yang sama supaya daftarnya tetap rapi.
class Baris extends StatelessWidget {
  const Baris(this.b, {super.key, required this.pesan, required this.sudut, this.pilihFormat});
  final Berkas b;
  final void Function(String) pesan;

  /// Lengkung untuk baris pertama dan terakhir, supaya sentuhan tidak keluar dari kartunya.
  final BorderRadius sudut;

  /// Membuka daftar format tujuan, hanya untuk ubah format.
  final VoidCallback? pilihFormat;

  void _kirim(String apa) => perintah.invokeMethod(apa, {'id': b.id});

  Future<void> _buka() async {
    final ok = await perintah.invokeMethod<bool>('buka', {'id': b.id});
    if (ok != true) pesan(kata('Belum ada aplikasi yang bisa membuka file ini', 'No app can open this file yet'));
  }

  String get _nama => b.selesai
      ? b.hasilJumlah > 1
            ? '${b.nama.contains('.') ? b.nama.substring(0, b.nama.lastIndexOf('.')) : b.nama}, ${jumlahFile(b.hasilJumlah)}'
            : b.hasilNama ?? b.nama
      : b.nama;

  String get _keterangan {
    final u = b.ukuran > 0 ? ukuranTeks(b.ukuran) : '';
    switch (b.status) {
      case Status.menunggu:
        return u;
      case Status.antre:
        return kata('Menunggu giliran', 'Waiting its turn');
      case Status.proses:
        final p = b.kemajuan < 0 ? '' : ' ${(b.kemajuan * 100).floor()}%';
        return '${b.tahap.isEmpty ? kata('Menyiapkan', 'Preparing') : b.tahap}$p';
      case Status.selesai:
        final h = ukuranTeks(b.hasilUkuran);
        return switch (b.tugas) {
          Tugas.kompres => [kata('Sudah terdownload', 'Saved'), '$u → $h', b.catatan],
          Tugas.unduh => [kata('Sudah terdownload', 'Saved'), b.catatan.isEmpty ? h : '$h, ${b.catatan}'],
          Tugas.ubah => [kata('Sudah terdownload', 'Saved'), h, b.catatan],
        }.where((x) => x.isNotEmpty).join('\n');
      case Status.batal:
        return kata('Dibatalkan', 'Canceled');
      case Status.optimal || Status.gagal:
        return b.catatan;
    }
  }

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    final jadi = b.selesai;
    final gagal = b.status == Status.gagal;
    final hematnya = jadi && b.tugas == Tugas.kompres ? hemat(b.ukuran, b.hasilUkuran) : 0;
    final pilih = pilihFormat != null && b.status == Status.menunggu;
    final tombol = [
      if (jadi) TombolIkon(Ikon.bagikan, kata('Bagikan', 'Share'), () => perintah.invokeMethod('bagikan', {'ids': [b.id]})),
      if (gagal && b.ext != 'terkunci' || b.status == Status.batal) TombolIkon(Ikon.ulang, kata('Coba lagi', 'Try again'), () => _kirim('ulang')),
      if (b.aktif) TombolIkon(Ikon.tutup, kata('Batalkan', 'Cancel'), () => _kirim('batal'), warna: w.redup),
      if (!b.aktif && !jadi) TombolIkon(Ikon.tutup, kata('Keluarkan dari daftar', 'Remove from list'), () => _kirim('hapus'), warna: w.redup),
    ];
    final teks = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(_nama, maxLines: 1, overflow: TextOverflow.ellipsis, style: Teks.nama.copyWith(color: w.tulisan)),
        Text(
          _keterangan,
          maxLines: b.aktif ? 2 : 6,
          overflow: TextOverflow.ellipsis,
          style: Teks.keterangan.copyWith(color: gagal ? w.salah : w.kedua),
        ),
      ],
    );
    return Muncul(
      id: b.id,
      child: Semantics(
        container: true,
        child: InkWell(
          borderRadius: sudut,
          onTap: jadi ? _buka : (pilih ? pilihFormat : null),
          child: Padding(
            padding: const EdgeInsets.fromLTRB(16, 12, 4, 12),
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Lembar(b),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Expanded(child: teks),
                          if (hematnya > 0 && !context.hurufBesar)
                            Padding(
                              padding: const EdgeInsets.only(left: 8),
                              child: Text('−$hematnya%', style: Teks.nama.copyWith(color: w.jingga)),
                            ),
                          ...tombol,
                        ],
                      ),
                      if (pilih)
                        Padding(
                          padding: const EdgeInsets.only(top: 8, right: 12),
                          child: _KeFormat(b.ke, pilihFormat!),
                        )
                      // Setelah selesai, pita hanya berarti di kompres: panjangnya adalah sisa ukurannya.
                      else if (b.aktif || jadi && b.tugas == Tugas.kompres || b.status == Status.menunggu)
                        Padding(
                          padding: const EdgeInsets.only(top: 8, right: 12),
                          child: Pita(
                            nilai: switch (b.status) {
                              Status.proses => b.kemajuan,
                              Status.selesai => b.ukuran > 0 ? b.hasilUkuran / b.ukuran : 1,
                              _ => 0,
                            },
                            kempis: jadi,
                            id: b.id,
                          ),
                        ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

/// Tombol "ke DOCX" pada file yang menunggu diubah.
class _KeFormat extends StatelessWidget {
  const _KeFormat(this.ke, this.tekan);
  final String ke;
  final VoidCallback tekan;

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    return Semantics(
      button: true,
      label: kata('Format tujuan ${ke.toUpperCase()}, ketuk untuk mengganti', 'Convert to ${ke.toUpperCase()}, tap to change'),
      excludeSemantics: true,
      child: Material(
        color: w.angkat,
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(8), side: BorderSide(color: w.garis)),
        clipBehavior: Clip.antiAlias,
        child: InkWell(
          onTap: tekan,
          child: ConstrainedBox(
            constraints: const BoxConstraints(minHeight: 40),
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Icon(Ikon.kanan, size: 18, color: w.redup),
                  const SizedBox(width: 8),
                  Text(_tampil(ke), style: Teks.mono.copyWith(color: w.tulisan)),
                  const SizedBox(width: 8),
                  Flexible(
                    child: Text(namaFormat[ke] ?? '', maxLines: 1, overflow: TextOverflow.ellipsis, style: Teks.keterangan.copyWith(color: w.redup)),
                  ),
                  const SizedBox(width: 8),
                  Icon(Ikon.bawah, size: 18, color: w.redup),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

String _tampil(String f) => f == 'tgz' ? 'TAR.GZ' : f.toUpperCase();

/// Daftar format tujuan untuk satu file. Mengembalikan formatnya dan apakah berlaku untuk file sejenis.
Future<(String, bool)?> pilihTujuan(BuildContext context, Berkas b, List<String> tujuan, int sejenis) {
  final w = context.w;
  return showModalBottomSheet<(String, bool)>(
    context: context,
    isScrollControlled: true,
    useSafeArea: true,
    backgroundColor: w.kartu,
    elevation: 0,
    shape: const RoundedRectangleBorder(borderRadius: BorderRadius.vertical(top: Radius.circular(20))),
    sheetAnimationStyle: const AnimationStyle(duration: Duration(milliseconds: 320), curve: lengkung),
    builder: (context) => _Tujuan(b, golongkan(tujuan), sejenis),
  );
}

class _Tujuan extends StatefulWidget {
  const _Tujuan(this.b, this.golongan, this.sejenis);
  final Berkas b;
  final Map<String, List<String>> golongan;
  final int sejenis;

  @override
  State<_Tujuan> createState() => _TujuanState();
}

class _TujuanState extends State<_Tujuan> {
  late var _semua = widget.sejenis > 0;

  @override
  Widget build(BuildContext context) {
    final w = context.w;
    final kolom = context.hurufBesar ? 2 : 3;
    return ConstrainedBox(
      constraints: BoxConstraints(maxHeight: MediaQuery.sizeOf(context).height * .82),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(20, 12, 8, 4),
            child: Row(
              children: [
                Expanded(
                  child: Text(
                    kata('${widget.b.ext.toUpperCase()} ke format apa', 'Convert ${widget.b.ext.toUpperCase()} to'),
                    style: Teks.isi.copyWith(fontSize: 20, fontWeight: FontWeight.w500, color: w.tulisan),
                  ),
                ),
                TombolIkon(Ikon.tutup, kata('Tutup', 'Close'), () => Navigator.pop(context)),
              ],
            ),
          ),
          if (widget.sejenis > 0)
            MergeSemantics(
              child: InkWell(
                onTap: () => setState(() => _semua = !_semua),
                child: Padding(
                  padding: const EdgeInsets.fromLTRB(20, 4, 12, 4),
                  child: Row(
                    children: [
                      Expanded(
                        child: Text(
                          kata('Pakai juga untuk ${widget.sejenis} file ${widget.b.ext.toUpperCase()} lainnya', 'Also use for the other ${widget.b.ext.toUpperCase()} files (${widget.sejenis})'),
                          style: Teks.keterangan.copyWith(color: w.kedua),
                        ),
                      ),
                      Switch(
                        value: _semua,
                        onChanged: (v) => setState(() => _semua = v),
                        activeTrackColor: w.tulisan,
                        activeThumbColor: w.dasar,
                      ),
                    ],
                  ),
                ),
              ),
            ),
          Flexible(
            child: ListView(
              shrinkWrap: true,
              padding: const EdgeInsets.fromLTRB(16, 4, 16, 24),
              children: [
                for (final MapEntry(key: judul, value: isi) in widget.golongan.entries) ...[
                  Padding(
                    padding: const EdgeInsets.fromLTRB(4, 16, 4, 8),
                    child: Text(judul, style: Teks.keterangan.copyWith(color: w.redup)),
                  ),
                  for (var i = 0; i < isi.length; i += kolom)
                    Padding(
                      padding: const EdgeInsets.only(bottom: 8),
                      child: IntrinsicHeight(
                        child: Row(
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          children: [
                            for (var j = i; j < i + kolom; j++) ...[
                              if (j > i) const SizedBox(width: 8),
                              Expanded(child: j < isi.length ? _satu(isi[j]) : const SizedBox()),
                            ],
                          ],
                        ),
                      ),
                    ),
                ],
              ],
            ),
          ),
        ],
      ),
    );
  }

  Widget _satu(String f) {
    final w = context.w;
    final aktif = f == widget.b.ke;
    return Semantics(
      button: true,
      selected: aktif,
      child: Material(
        color: aktif ? w.tulisan : w.angkat,
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(10), side: BorderSide(color: w.garis)),
        clipBehavior: Clip.antiAlias,
        child: InkWell(
          onTap: () => Navigator.pop(context, (f, _semua)),
          child: Padding(
            padding: const EdgeInsets.fromLTRB(12, 10, 8, 10),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(_tampil(f), style: Teks.mono.copyWith(fontSize: 16, color: aktif ? w.dasar : w.tulisan)),
                Text(namaFormat[f] ?? '', style: Teks.kecil.copyWith(color: aktif ? w.dasar.withValues(alpha: .72) : w.redup)),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
