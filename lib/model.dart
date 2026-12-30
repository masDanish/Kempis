/// Data dari sisi Android. Android menyimpan daftarnya; Dart hanya menampilkan.
enum Tugas { kompres, unduh, ubah }

enum Status { menunggu, antre, proses, selesai, optimal, gagal, batal }

enum Tingkat {
  tinggi('Mutu tinggi', 'Nyaris tidak terlihat bedanya, resolusi foto dan video tetap'),
  seimbang('Seimbang', 'Jauh lebih kecil dan tetap tajam di layar HP, video maksimal 1080p'),
  kecil('Paling kecil', 'Untuk dikirim lewat chat, video maksimal 720p dan foto 2560 piksel');

  const Tingkat(this.judul, this.jelas);
  final String judul, jelas;
}

/// Pilihan simpan untuk unduhan. [kunci] dikirim ke Android.
enum Simpan {
  terbaik('terbaik', 'Terbaik', 'Video MP4 dengan resolusi tertinggi yang tersedia, filenya bisa besar'),
  p1080('1080', '1080p', 'Video MP4 dengan suara, paling tinggi 1080p'),
  p720('720', '720p', 'Video MP4 dengan suara, paling tinggi 720p'),
  p480('480', '480p', 'Video MP4 yang hemat kuota, paling tinggi 480p'),
  mp3('mp3', 'MP3', 'Suaranya saja, bisa diputar di mana pun'),
  m4a('m4a', 'M4A', 'Suaranya saja, mutu asli dan lebih kecil dari MP3');

  const Simpan(this.kunci, this.judul, this.jelas);
  final String kunci, judul, jelas;
}

class Berkas {
  Berkas.dari(Map m)
    : id = m['id'] as int,
      tugas = Tugas.values.byName(m['tugas'] as String),
      nama = m['nama'] as String,
      ukuran = m['ukuran'] as int,
      jenis = m['jenis'] as String,
      ext = m['ext'] as String,
      status = Status.values.byName(m['status'] as String),
      kemajuan = (m['kemajuan'] as num).toDouble(),
      tahap = m['tahap'] as String,
      catatan = m['catatan'] as String,
      ke = m['ke'] as String,
      asal = m['asal'] as String?,
      hasilJalur = m['hasilJalur'] as String?,
      tautan = (m['tautan'] as String?) ?? '',
      hasilNama = m['hasilNama'] as String?,
      hasilUkuran = (m['hasilUkuran'] as int?) ?? 0,
      hasilJumlah = (m['hasilJumlah'] as int?) ?? 0;

  final int id, ukuran, hasilUkuran, hasilJumlah;
  final Tugas tugas;
  final String nama, jenis, ext, tahap, catatan, ke, tautan;
  final Status status;

  /// Negatif berarti kemajuannya tidak bisa dihitung.
  final double kemajuan;
  final String? hasilNama;

  /// Letak file asli dan hasilnya di komputer. Kosong di Android.
  final String? asal, hasilJalur;

  bool get aktif => status == Status.proses || status == Status.antre;
  bool get selesai => status == Status.selesai;
}

class Keadaan {
  const Keadaan(this.semua);
  Keadaan.dari(Map m) : semua = [for (final x in m['isi'] as List) Berkas.dari(x as Map)];

  final List<Berkas> semua;

  List<Berkas> untuk(Tugas t) => [...semua.where((b) => b.tugas == t)];
}

extension DaftarBerkas on List<Berkas> {
  List<Berkas> yang(Status s) => [...where((b) => b.status == s)];
  int get asli => yang(Status.selesai).fold(0, (a, b) => a + b.ukuran);
  int get hasil => yang(Status.selesai).fold(0, (a, b) => a + b.hasilUkuran);
}

/// Ukuran dengan koma desimal Indonesia. Basis 1024, sama dengan batas 5 GB.
String ukuranTeks(int b) {
  const s = ['B', 'KB', 'MB', 'GB'];
  var v = b.toDouble();
  var i = 0;
  while (v >= 1024 && i < s.length - 1) {
    v /= 1024;
    i++;
  }
  final t = i == 0 || v >= 100 ? v.toStringAsFixed(0) : v.toStringAsFixed(i == 3 ? 2 : 1);
  return '${t.replaceAll('.', ',')} ${s[i]}';
}

/// Persentase hemat, dibulatkan ke bawah supaya tidak dilebihkan.
int hemat(int asli, int hasil) => asli <= 0 ? 0 : ((asli - hasil) * 100 / asli).floor();

/// Nama yang dikenal orang untuk tiap format.
const namaFormat = {
  'pdf': 'Dokumen', 'docx': 'Word', 'doc': 'Word lama', 'odt': 'LibreOffice', 'rtf': 'Teks kaya', 'txt': 'Teks polos',
  'html': 'Halaman web', 'epub': 'Buku digital', 'md': 'Markdown', 'xlsx': 'Excel', 'xls': 'Excel lama', 'ods': 'LibreOffice',
  'csv': 'Data tabel', 'json': 'Data JSON', 'pptx': 'PowerPoint', 'ppt': 'PowerPoint lama', 'odp': 'LibreOffice', 'odg': 'LibreOffice',
  'jpg': 'Foto', 'png': 'Tanpa rugi', 'webp': 'Web, ringan', 'avif': 'Paling ringan', 'gif': 'Bergerak', 'bmp': 'Bitmap',
  'tiff': 'Cetak', 'ico': 'Ikon', 'svg': 'Vektor', 'mp4': 'Semua HP', 'mkv': 'Matroska', 'mov': 'Apple', 'webm': 'Web',
  'avi': 'Pemutar lama', '3gp': 'HP lama', 'wmv': 'Windows', 'flv': 'Flash', 'mpg': 'DVD', 'mp3': 'Semua pemutar', 'm4a': 'AAC',
  'wav': 'Tanpa kompresi', 'flac': 'Tanpa rugi', 'ogg': 'Vorbis', 'opus': 'Paling hemat', 'aac': 'AAC mentah', 'wma': 'Windows',
  'aiff': 'Apple', 'amr': 'Rekaman suara', 'm4r': 'Nada iPhone', 'srt': 'Paling umum', 'vtt': 'Web', 'ass': 'Bergaya',
  'zip': 'Semua perangkat', '7z': 'Paling kecil', 'tgz': 'Linux',
};

const _golongan = {
  'Dokumen': ['pdf', 'docx', 'doc', 'odt', 'rtf', 'txt', 'html', 'epub', 'md'],
  'Tabel dan data': ['xlsx', 'xls', 'ods', 'csv', 'json'],
  'Salindia': ['pptx', 'ppt', 'odp', 'odg'],
  'Gambar': ['jpg', 'png', 'webp', 'avif', 'gif', 'bmp', 'tiff', 'ico', 'svg'],
  'Video': ['mp4', 'mkv', 'mov', 'webm', 'avi', '3gp', 'wmv', 'flv', 'mpg'],
  'Suara': ['mp3', 'm4a', 'wav', 'flac', 'ogg', 'opus', 'aac', 'wma', 'aiff', 'amr', 'm4r'],
  'Subtitel': ['srt', 'vtt', 'ass'],
  'Arsip': ['zip', '7z', 'tgz'],
};

/// Jenis file dari format hasilnya, untuk warna sekat di daftar.
String jenisHasil(String format) => switch (_golongan.entries.where((e) => e.value.contains(format)).firstOrNull?.key) {
  'Gambar' => 'gambar',
  'Video' => 'video',
  'Suara' => 'audio',
  'Arsip' => 'arsip',
  _ => 'dokumen',
};

/// Kelompokkan format tujuan, dengan urutan yang sama di setiap file.
Map<String, List<String>> golongkan(List<String> tujuan) => {
  for (final MapEntry(:key, :value) in _golongan.entries)
    if (value.any(tujuan.contains)) key: [...value.where(tujuan.contains)],
};
