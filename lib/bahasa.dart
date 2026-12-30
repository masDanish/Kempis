import 'package:material_ui/material_ui.dart';

/// Kosong berarti mengikuti bahasa perangkat, selain itu `id` atau `en`.
String pilihanBahasa = '';

bool get inggris {
  final b = pilihanBahasa.isEmpty ? WidgetsBinding.instance.platformDispatcher.locale.languageCode : pilihanBahasa;
  return b != 'id' && b != 'in';
}

Locale get bahasaKini => Locale(inggris ? 'en' : 'id');

/// Setiap kalimat ditulis berpasangan di tempat dipakainya, jadi terjemahannya tidak pernah tertinggal.
String kata(String indonesia, String inggrisnya) => inggris ? inggrisnya : indonesia;

/// "3 file" atau "3 files".
String jumlahFile(int n) => inggris && n != 1 ? '$n files' : '$n file';

const semuaBahasa = ['', 'id', 'en'];

String namaBahasa(String b) => switch (b) {
  'id' => 'Bahasa Indonesia',
  'en' => 'English',
  _ => kata('Ikuti perangkat', 'Use device language'),
};

/// Teksnya dibaca langsung dari [kata], jadi seluruh tampilan digambar ulang, termasuk widget yang const.
void gantiBahasa(String b) {
  pilihanBahasa = b;
  void segarkan(Element e) {
    e.markNeedsBuild();
    e.visitChildren(segarkan);
  }

  WidgetsBinding.instance.rootElement?.visitChildren(segarkan);
}

/// Selama pilihannya mengikuti perangkat, tampilan ikut berganti begitu bahasa perangkatnya diganti.
void ikutiPerangkat(VoidCallback kabari) => WidgetsBinding.instance.addObserver(_Pengamat(kabari));

class _Pengamat with WidgetsBindingObserver {
  _Pengamat(this.kabari);
  final VoidCallback kabari;

  @override
  void didChangeLocales(List<Locale>? locales) {
    gantiBahasa(pilihanBahasa);
    kabari();
  }
}
