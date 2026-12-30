#ifndef RUNNER_JENDELA_H_
#define RUNNER_JENDELA_H_

#include <flutter/binary_messenger.h>
#include <flutter/encodable_value.h>
#include <flutter/method_channel.h>
#include <shobjidl.h>
#include <windows.h>

#include <memory>
#include <optional>
#include <string>
#include <vector>

// Fungsi Windows yang dipakai tampilan Dart: memilih file, seret dan jatuhkan,
// membuka file, notifikasi, kemajuan di taskbar, dan ukuran jendela.
class Jendela {
 public:
  Jendela(flutter::BinaryMessenger* pembawa, HWND jendela, HWND isi);
  ~Jendela();

  Jendela(const Jendela&) = delete;
  Jendela& operator=(const Jendela&) = delete;

  // true bila Kempis lain sudah jalan dan sudah diberi tahu.
  static bool TeruskanKeYangSudahJalan();

  // Menampilkan jendela di tempat dan ukuran terakhirnya.
  void Tampil();

  std::optional<LRESULT> Pesan(HWND hwnd, UINT pesan, WPARAM w, LPARAM l);

  // Dipanggil saat file diseret atau dijatuhkan ke jendela.
  void Seret(bool di_atas);
  void Jatuh(const std::vector<std::wstring>& jalur);

 private:
  void Perintah(const flutter::MethodCall<flutter::EncodableValue>& c,
                std::unique_ptr<flutter::MethodResult<flutter::EncodableValue>> h);
  std::vector<std::wstring> Pilih(bool folder, const std::wstring& judul);
  std::vector<std::wstring> FileDisalin();
  void Kabar(const std::wstring& judul, const std::wstring& isi);
  void HapusKabar();
  void Kemajuan(double v);
  void KeDepan();
  void SimpanTempat();

  HWND jendela_;
  HWND isi_;
  std::unique_ptr<flutter::MethodChannel<flutter::EncodableValue>> saluran_;
  IDropTarget* tujuan_ = nullptr;
  ITaskbarList3* taskbar_ = nullptr;
  bool ada_kabar_ = false;
  bool boleh_tutup_ = false;
};

#endif  // RUNNER_JENDELA_H_
