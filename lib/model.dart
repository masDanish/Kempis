import 'bahasa.dart';

/// Data dari sisi Android. Android menyimpan daftarnya; Dart hanya menampilkan.
enum Tugas { kompres, unduh, ubah }

enum Status { menunggu, antre, proses, selesai, optimal, gagal, batal }

enum Tingkat {
  tinggi,
  seimbang,
  kecil;

  String get judul => switch (this) {
    tinggi => kata('Mutu tinggi', 'High quality'),
    seimbang => kata('Seimbang', 'Balanced'),
    kecil => kata('Paling kecil', 'Smallest'),
  };

  String get jelas => switch (this) {
    tinggi => kata('Nyaris tidak terlihat bedanya, resolusi foto dan video tetap', 'Almost no visible difference, and photos and videos keep their resolution'),
    seimbang => kata('Jauh lebih kecil dan tetap tajam di layar HP, video maksimal 1080p', 'Much smaller and still sharp on a phone, videos up to 1080p'),
    kecil => kata('Untuk dikirim lewat chat, video maksimal 720p dan foto 2560 piksel', 'For sending in chats, videos up to 720p and photos up to 2560 pixels'),
  };
}

/// Pilihan simpan untuk unduhan. [kunci] dikirim ke Android.
enum Simpan {
  terbaik('terbaik'),
  p1080('1080'),
  p720('720'),
  p480('480'),
  mp3('mp3'),
  m4a('m4a');

  const Simpan(this.kunci);
  final String kunci;

  String get judul => switch (this) {
    terbaik => kata('Terbaik', 'Best'),
    mp3 || m4a => kunci.toUpperCase(),
    _ => '${kunci}p',
  };

  String get jelas => switch (this) {
    terbaik => kata('Video MP4 dengan resolusi tertinggi yang tersedia, filenya bisa besar', 'MP4 video at the highest resolution available, files can be large'),
    p1080 || p720 => kata('Video MP4 dengan suara, paling tinggi $judul', 'MP4 video with sound, up to $judul'),
    p480 => kata('Video MP4 yang hemat kuota, paling tinggi 480p', 'MP4 video that saves data, up to 480p'),
    mp3 => kata('Suaranya saja, bisa diputar di mana pun', 'Audio only, plays anywhere'),
    m4a => kata('Suaranya saja, mutu asli dan lebih kecil dari MP3', 'Audio only, original quality and smaller than MP3'),
  };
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

/// Ukuran dengan koma desimal, atau titik dalam bahasa Inggris. Basis 1024, sama dengan batas 5 GB.
String ukuranTeks(int b) {
  const s = ['B', 'KB', 'MB', 'GB'];
  var v = b.toDouble();
  var i = 0;
  while (v >= 1024 && i < s.length - 1) {
    v /= 1024;
    i++;
  }
  final t = i == 0 || v >= 100 ? v.toStringAsFixed(0) : v.toStringAsFixed(i == 3 ? 2 : 1);
  return '${kata(t.replaceAll('.', ','), t)} ${s[i]}';
}

/// Persentase hemat, dibulatkan ke bawah supaya tidak dilebihkan.
int hemat(int asli, int hasil) => asli <= 0 ? 0 : ((asli - hasil) * 100 / asli).floor();

/// Nama yang dikenal orang untuk tiap format.
Map<String, String> get namaFormat => {
  'pdf': kata('Dokumen', 'Document'), 'docx': 'Word', 'doc': kata('Word lama', 'Older Word'), 'odt': 'LibreOffice',
  'rtf': kata('Teks kaya', 'Rich text'), 'txt': kata('Teks polos', 'Plain text'), 'html': kata('Halaman web', 'Web page'),
  'epub': kata('Buku digital', 'E-book'), 'md': 'Markdown', 'xlsx': 'Excel', 'xls': kata('Excel lama', 'Older Excel'), 'ods': 'LibreOffice',
  'csv': kata('Data tabel', 'Table data'), 'json': kata('Data JSON', 'JSON data'), 'pptx': 'PowerPoint',
  'ppt': kata('PowerPoint lama', 'Older PowerPoint'), 'odp': 'LibreOffice', 'odg': 'LibreOffice',
  'jpg': kata('Foto', 'Photo'), 'png': kata('Tanpa rugi', 'Lossless'), 'webp': kata('Web, ringan', 'Web, light'),
  'avif': kata('Paling ringan', 'Lightest'), 'gif': kata('Bergerak', 'Animated'), 'bmp': 'Bitmap',
  'tiff': kata('Cetak', 'Print'), 'ico': kata('Ikon', 'Icon'), 'svg': kata('Vektor', 'Vector'),
  'mp4': kata('Semua HP', 'All phones'), 'mkv': 'Matroska', 'mov': 'Apple', 'webm': 'Web', 'avi': kata('Pemutar lama', 'Older players'),
  '3gp': kata('HP lama', 'Old phones'), 'wmv': 'Windows', 'flv': 'Flash', 'mpg': 'DVD', 'mp3': kata('Semua pemutar', 'All players'), 'm4a': 'AAC',
  'wav': kata('Tanpa kompresi', 'Uncompressed'), 'flac': kata('Tanpa rugi', 'Lossless'), 'ogg': 'Vorbis', 'opus': kata('Paling hemat', 'Most compact'),
  'aac': kata('AAC mentah', 'Raw AAC'), 'wma': 'Windows', 'aiff': 'Apple', 'amr': kata('Rekaman suara', 'Voice recording'),
  'm4r': kata('Nada iPhone', 'iPhone ringtone'), 'srt': kata('Paling umum', 'Most common'), 'vtt': 'Web', 'ass': kata('Bergaya', 'Styled'),
  'zip': kata('Semua perangkat', 'All devices'), '7z': kata('Paling kecil', 'Smallest'), 'tgz': 'Linux',
};

const _golongan = {
  'dokumen': ['pdf', 'docx', 'doc', 'odt', 'rtf', 'txt', 'html', 'epub', 'md'],
  'tabel': ['xlsx', 'xls', 'ods', 'csv', 'json'],
  'salindia': ['pptx', 'ppt', 'odp', 'odg'],
  'gambar': ['jpg', 'png', 'webp', 'avif', 'gif', 'bmp', 'tiff', 'ico', 'svg'],
  'video': ['mp4', 'mkv', 'mov', 'webm', 'avi', '3gp', 'wmv', 'flv', 'mpg'],
  'audio': ['mp3', 'm4a', 'wav', 'flac', 'ogg', 'opus', 'aac', 'wma', 'aiff', 'amr', 'm4r'],
  'subtitel': ['srt', 'vtt', 'ass'],
  'arsip': ['zip', '7z', 'tgz'],
};

String _namaGolongan(String g) => switch (g) {
  'dokumen' => kata('Dokumen', 'Documents'),
  'tabel' => kata('Tabel dan data', 'Tables and data'),
  'salindia' => kata('Salindia', 'Slides'),
  'gambar' => kata('Gambar', 'Images'),
  'video' => 'Video',
  'audio' => kata('Suara', 'Audio'),
  'subtitel' => kata('Subtitel', 'Subtitles'),
  _ => kata('Arsip', 'Archives'),
};

/// Jenis file dari format hasilnya, untuk warna sekat di daftar.
String jenisHasil(String format) => switch (_golongan.entries.where((e) => e.value.contains(format)).firstOrNull?.key) {
  final g? when const {'gambar', 'video', 'audio', 'arsip'}.contains(g) => g,
  _ => 'dokumen',
};

/// Kelompokkan format tujuan, dengan urutan yang sama di setiap file.
Map<String, List<String>> golongkan(List<String> tujuan) => {
  for (final MapEntry(:key, :value) in _golongan.entries)
    if (value.any(tujuan.contains)) _namaGolongan(key): [...value.where(tujuan.contains)],
};
