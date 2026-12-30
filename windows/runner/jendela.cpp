#include "jendela.h"

#include <flutter/standard_method_codec.h>
#include <flutter_windows.h>
#include <shellapi.h>
#include <shlobj.h>
#include <shlwapi.h>

#include <algorithm>
#include <cmath>

#include "resource.h"

namespace {

constexpr UINT kPesanKabar = WM_APP + 1;
constexpr UINT kIdKabar = 1;
constexpr ULONG_PTR kTandaFile = 0x4B4D5053;  // "KMPS"
constexpr int kLebarMin = 900;
constexpr int kTinggiMin = 600;
constexpr const wchar_t kKunci[] = L"Software\\Kempis";

using Nilai = flutter::EncodableValue;

std::string Utf8(const std::wstring& s) {
  if (s.empty()) return {};
  int n = WideCharToMultiByte(CP_UTF8, 0, s.data(), static_cast<int>(s.size()),
                              nullptr, 0, nullptr, nullptr);
  std::string r(n, '\0');
  WideCharToMultiByte(CP_UTF8, 0, s.data(), static_cast<int>(s.size()),
                      r.data(), n, nullptr, nullptr);
  return r;
}

std::wstring Lebar(const std::string& s) {
  if (s.empty()) return {};
  int n = MultiByteToWideChar(CP_UTF8, 0, s.data(), static_cast<int>(s.size()),
                              nullptr, 0);
  std::wstring r(n, L'\0');
  MultiByteToWideChar(CP_UTF8, 0, s.data(), static_cast<int>(s.size()),
                      r.data(), n);
  return r;
}

Nilai Daftar(const std::vector<std::wstring>& v) {
  flutter::EncodableList l;
  for (const auto& s : v) l.push_back(Nilai(Utf8(s)));
  return Nilai(l);
}

std::wstring TeksDari(const Nilai* v) {
  if (v == nullptr) return {};
  const auto* s = std::get_if<std::string>(v);
  return s == nullptr ? std::wstring() : Lebar(*s);
}

std::vector<std::wstring> DariDrop(HDROP d) {
  std::vector<std::wstring> r;
  UINT n = DragQueryFileW(d, 0xFFFFFFFF, nullptr, 0);
  for (UINT i = 0; i < n; i++) {
    std::wstring s(DragQueryFileW(d, i, nullptr, 0) + 1, L'\0');
    s.resize(DragQueryFileW(d, i, s.data(), static_cast<UINT>(s.size())));
    r.push_back(s);
  }
  return r;
}

// Menerima file yang diseret dari Explorer.
class Penerima : public IDropTarget {
 public:
  explicit Penerima(Jendela* j) : j_(j) {}

  IFACEMETHODIMP QueryInterface(REFIID id, void** o) override {
    if (id == IID_IUnknown || id == IID_IDropTarget) {
      *o = static_cast<IDropTarget*>(this);
      AddRef();
      return S_OK;
    }
    *o = nullptr;
    return E_NOINTERFACE;
  }
  IFACEMETHODIMP_(ULONG) AddRef() override { return ++n_; }
  IFACEMETHODIMP_(ULONG) Release() override {
    ULONG n = --n_;
    if (n == 0) delete this;
    return n;
  }

  IFACEMETHODIMP DragEnter(IDataObject* d, DWORD, POINTL, DWORD* e) override {
    FORMATETC f = {CF_HDROP, nullptr, DVASPECT_CONTENT, -1, TYMED_HGLOBAL};
    ada_ = d->QueryGetData(&f) == S_OK;
    *e = ada_ ? DROPEFFECT_COPY : DROPEFFECT_NONE;
    if (ada_) j_->Seret(true);
    return S_OK;
  }
  IFACEMETHODIMP DragOver(DWORD, POINTL, DWORD* e) override {
    *e = ada_ ? DROPEFFECT_COPY : DROPEFFECT_NONE;
    return S_OK;
  }
  IFACEMETHODIMP DragLeave() override {
    if (ada_) j_->Seret(false);
    return S_OK;
  }
  IFACEMETHODIMP Drop(IDataObject* d, DWORD, POINTL, DWORD* e) override {
    FORMATETC f = {CF_HDROP, nullptr, DVASPECT_CONTENT, -1, TYMED_HGLOBAL};
    STGMEDIUM m = {};
    *e = DROPEFFECT_NONE;
    if (d->GetData(&f, &m) == S_OK) {
      std::vector<std::wstring> r = DariDrop(static_cast<HDROP>(m.hGlobal));
      ReleaseStgMedium(&m);
      *e = DROPEFFECT_COPY;
      j_->Jatuh(r);
    } else {
      j_->Seret(false);
    }
    return S_OK;
  }

 private:
  virtual ~Penerima() = default;
  Jendela* j_;
  ULONG n_ = 1;
  bool ada_ = false;
};

}  // namespace

Jendela::Jendela(flutter::BinaryMessenger* pembawa, HWND jendela, HWND isi)
    : jendela_(jendela), isi_(isi) {
  saluran_ = std::make_unique<flutter::MethodChannel<Nilai>>(
      pembawa, "kempis/jendela", &flutter::StandardMethodCodec::GetInstance());
  saluran_->SetMethodCallHandler(
      [this](const auto& c, auto h) { Perintah(c, std::move(h)); });
  tujuan_ = new Penerima(this);
  RegisterDragDrop(isi_, tujuan_);
}

Jendela::~Jendela() {
  HapusKabar();
  RevokeDragDrop(isi_);
  if (tujuan_ != nullptr) tujuan_->Release();
  if (taskbar_ != nullptr) taskbar_->Release();
}

bool Jendela::TeruskanKeYangSudahJalan() {
  CreateMutexW(nullptr, FALSE, L"Local\\KempisSatuJendela");
  if (GetLastError() != ERROR_ALREADY_EXISTS) return false;
  // Yang pertama mungkin baru dibuka, jadi jendelanya ditunggu sebentar.
  HWND lain = nullptr;
  for (int i = 0; i < 50 && lain == nullptr; i++) {
    lain = FindWindowW(L"KEMPIS_JENDELA", nullptr);
    if (lain == nullptr) Sleep(100);
  }
  if (lain == nullptr) return true;
  std::wstring isi;
  int n = 0;
  LPWSTR* a = CommandLineToArgvW(GetCommandLineW(), &n);
  for (int i = 1; a != nullptr && i < n; i++) {
    wchar_t penuh[32768];
    if (GetFullPathNameW(a[i], ARRAYSIZE(penuh), penuh, nullptr) == 0) continue;
    isi += penuh;
    isi += L'\n';
  }
  LocalFree(a);
  COPYDATASTRUCT d = {kTandaFile,
                      static_cast<DWORD>(isi.size() * sizeof(wchar_t)),
                      isi.data()};
  DWORD pid = 0;
  GetWindowThreadProcessId(lain, &pid);
  AllowSetForegroundWindow(pid);
  SendMessageTimeoutW(lain, WM_COPYDATA, 0, reinterpret_cast<LPARAM>(&d),
                      SMTO_ABORTIFHUNG, 5000, nullptr);
  return true;
}

void Jendela::Tampil() {
  WINDOWPLACEMENT t = {};
  DWORD n = sizeof(t);
  if (RegGetValueW(HKEY_CURRENT_USER, kKunci, L"Jendela", RRF_RT_REG_BINARY,
                   nullptr, &t, &n) == ERROR_SUCCESS &&
      n == sizeof(t) && t.length == sizeof(t) &&
      MonitorFromRect(&t.rcNormalPosition, MONITOR_DEFAULTTONULL) != nullptr) {
    if (t.showCmd != SW_SHOWMAXIMIZED) t.showCmd = SW_SHOWNORMAL;
    SetWindowPlacement(jendela_, &t);
    return;
  }
  // Pertama kali dibuka: di tengah layar, dan tidak lebih besar daripada layarnya.
  RECT r;
  GetWindowRect(jendela_, &r);
  MONITORINFO m = {sizeof(m)};
  GetMonitorInfoW(MonitorFromWindow(jendela_, MONITOR_DEFAULTTONEAREST), &m);
  int l = std::min(r.right - r.left, m.rcWork.right - m.rcWork.left);
  int g = std::min(r.bottom - r.top, m.rcWork.bottom - m.rcWork.top);
  SetWindowPos(jendela_, nullptr,
               m.rcWork.left + (m.rcWork.right - m.rcWork.left - l) / 2,
               m.rcWork.top + (m.rcWork.bottom - m.rcWork.top - g) / 2, l, g,
               SWP_NOZORDER);
  ShowWindow(jendela_, SW_SHOWNORMAL);
}

void Jendela::SimpanTempat() {
  WINDOWPLACEMENT t = {sizeof(t)};
  if (!GetWindowPlacement(jendela_, &t)) return;
  RegSetKeyValueW(HKEY_CURRENT_USER, kKunci, L"Jendela", REG_BINARY, &t,
                  sizeof(t));
}

std::optional<LRESULT> Jendela::Pesan(HWND, UINT pesan, WPARAM, LPARAM l) {
  switch (pesan) {
    case WM_GETMINMAXINFO: {
      double s = FlutterDesktopGetDpiForHWND(jendela_) / 96.0;
      auto* m = reinterpret_cast<MINMAXINFO*>(l);
      m->ptMinTrackSize = {static_cast<LONG>(kLebarMin * s),
                           static_cast<LONG>(kTinggiMin * s)};
      return 0;
    }
    case WM_CLOSE:
      SimpanTempat();
      if (boleh_tutup_) return std::nullopt;
      // Tampilannya yang memutuskan, karena mungkin masih ada pekerjaan.
      saluran_->InvokeMethod("tutup", nullptr);
      return 0;
    case WM_COPYDATA: {
      auto* d = reinterpret_cast<COPYDATASTRUCT*>(l);
      if (d->dwData != kTandaFile) return std::nullopt;
      KeDepan();
      std::wstring s(static_cast<const wchar_t*>(d->lpData),
                     d->cbData / sizeof(wchar_t));
      std::vector<std::wstring> r;
      size_t i = 0;
      for (size_t j; (j = s.find(L'\n', i)) != std::wstring::npos; i = j + 1) {
        r.push_back(s.substr(i, j - i));
      }
      if (!r.empty()) Jatuh(r);
      return TRUE;
    }
    case kPesanKabar:
      if (LOWORD(l) == NIN_BALLOONUSERCLICK || LOWORD(l) == WM_LBUTTONUP) {
        KeDepan();
        HapusKabar();
      } else if (LOWORD(l) == NIN_BALLOONTIMEOUT) {
        HapusKabar();
      }
      return 0;
  }
  return std::nullopt;
}

void Jendela::Seret(bool di_atas) {
  saluran_->InvokeMethod("seret", std::make_unique<Nilai>(di_atas));
}

void Jendela::Jatuh(const std::vector<std::wstring>& jalur) {
  saluran_->InvokeMethod("jatuh", std::make_unique<Nilai>(Daftar(jalur)));
}

void Jendela::KeDepan() {
  if (IsIconic(jendela_)) ShowWindow(jendela_, SW_RESTORE);
  SetForegroundWindow(jendela_);
}

std::vector<std::wstring> Jendela::Pilih(bool folder,
                                         const std::wstring& judul) {
  std::vector<std::wstring> r;
  IFileOpenDialog* d = nullptr;
  if (FAILED(CoCreateInstance(CLSID_FileOpenDialog, nullptr,
                              CLSCTX_INPROC_SERVER, IID_PPV_ARGS(&d)))) {
    return r;
  }
  DWORD o = 0;
  d->GetOptions(&o);
  d->SetOptions(o | FOS_FORCEFILESYSTEM | FOS_PATHMUSTEXIST |
                (folder ? FOS_PICKFOLDERS
                        : FOS_ALLOWMULTISELECT | FOS_FILEMUSTEXIST));
  if (!judul.empty()) d->SetTitle(judul.c_str());
  IShellItemArray* a = nullptr;
  if (SUCCEEDED(d->Show(jendela_)) && SUCCEEDED(d->GetResults(&a))) {
    DWORD n = 0;
    a->GetCount(&n);
    for (DWORD i = 0; i < n; i++) {
      IShellItem* x = nullptr;
      if (FAILED(a->GetItemAt(i, &x))) continue;
      PWSTR p = nullptr;
      if (SUCCEEDED(x->GetDisplayName(SIGDN_FILESYSPATH, &p))) {
        r.push_back(p);
        CoTaskMemFree(p);
      }
      x->Release();
    }
    a->Release();
  }
  d->Release();
  return r;
}

std::vector<std::wstring> Jendela::FileDisalin() {
  std::vector<std::wstring> r;
  if (!IsClipboardFormatAvailable(CF_HDROP) || !OpenClipboard(jendela_)) {
    return r;
  }
  if (HANDLE h = GetClipboardData(CF_HDROP)) {
    r = DariDrop(static_cast<HDROP>(h));
  }
  CloseClipboard();
  return r;
}

void Jendela::Kabar(const std::wstring& judul, const std::wstring& isi) {
  HapusKabar();
  NOTIFYICONDATAW n = {sizeof(n)};
  n.hWnd = jendela_;
  n.uID = kIdKabar;
  n.uFlags = NIF_ICON | NIF_MESSAGE | NIF_TIP;
  n.uCallbackMessage = kPesanKabar;
  n.hIcon = LoadIcon(GetModuleHandle(nullptr), MAKEINTRESOURCE(IDI_APP_ICON));
  wcsncpy_s(n.szTip, L"Kempis", _TRUNCATE);
  if (!Shell_NotifyIconW(NIM_ADD, &n)) return;
  ada_kabar_ = true;
  n.uFlags = NIF_INFO;
  n.dwInfoFlags = NIIF_USER | NIIF_LARGE_ICON;
  n.hBalloonIcon = n.hIcon;
  wcsncpy_s(n.szInfoTitle, judul.c_str(), _TRUNCATE);
  wcsncpy_s(n.szInfo, isi.empty() ? L" " : isi.c_str(), _TRUNCATE);
  Shell_NotifyIconW(NIM_MODIFY, &n);
  if (GetForegroundWindow() != jendela_) {
    FLASHWINFO f = {sizeof(f), jendela_, FLASHW_TRAY | FLASHW_TIMERNOFG, 0, 0};
    FlashWindowEx(&f);
  }
}

void Jendela::HapusKabar() {
  if (!ada_kabar_) return;
  NOTIFYICONDATAW n = {sizeof(n)};
  n.hWnd = jendela_;
  n.uID = kIdKabar;
  Shell_NotifyIconW(NIM_DELETE, &n);
  ada_kabar_ = false;
}

void Jendela::Kemajuan(double v) {
  if (taskbar_ == nullptr &&
      FAILED(CoCreateInstance(CLSID_TaskbarList, nullptr, CLSCTX_INPROC_SERVER,
                              IID_PPV_ARGS(&taskbar_)))) {
    taskbar_ = nullptr;
    return;
  }
  if (v < 0) {
    taskbar_->SetProgressState(jendela_, TBPF_NOPROGRESS);
  } else if (v > 1) {
    taskbar_->SetProgressState(jendela_, TBPF_INDETERMINATE);
  } else {
    taskbar_->SetProgressState(jendela_, TBPF_NORMAL);
    taskbar_->SetProgressValue(jendela_,
                               static_cast<ULONGLONG>(std::lround(v * 1000)),
                               1000);
  }
}

void Jendela::Perintah(
    const flutter::MethodCall<Nilai>& c,
    std::unique_ptr<flutter::MethodResult<Nilai>> h) {
  const std::string& n = c.method_name();
  std::wstring teks = TeksDari(c.arguments());
  if (n == "pilihFile") {
    h->Success(Daftar(Pilih(false, L"")));
  } else if (n == "pilihFolder") {
    std::vector<std::wstring> r = Pilih(true, teks);
    r.empty() ? h->Success() : h->Success(Nilai(Utf8(r[0])));
  } else if (n == "fileDisalin") {
    h->Success(Daftar(FileDisalin()));
  } else if (n == "buka") {
    // Program dan skrip tidak pernah dijalankan dari sini, cukup ditunjukkan.
    bool folder = PathIsDirectoryW(teks.c_str()) != FALSE;
    if (!folder && !PathFileExistsW(teks.c_str())) {
      h->Success(Nilai(false));
    } else if (!folder && AssocIsDangerous(PathFindExtensionW(teks.c_str()))) {
      h->Success(Nilai(true));
      if (PIDLIST_ABSOLUTE p = ILCreateFromPathW(teks.c_str())) {
        SHOpenFolderAndSelectItems(p, 0, nullptr, 0);
        ILFree(p);
      }
    } else {
      SHELLEXECUTEINFOW e = {sizeof(e)};
      e.hwnd = jendela_;
      e.fMask = SEE_MASK_FLAG_NO_UI;
      e.lpFile = teks.c_str();
      e.nShow = SW_SHOWNORMAL;
      BOOL ok = ShellExecuteExW(&e);
      if (!ok && GetLastError() == ERROR_NO_ASSOCIATION) {
        // Windows menawarkan aplikasi yang bisa dipakai.
        OPENASINFO o = {teks.c_str(), nullptr, OAIF_EXEC | OAIF_ALLOW_REGISTRATION};
        ok = SUCCEEDED(SHOpenWithDialog(jendela_, &o));
      }
      h->Success(Nilai(ok != FALSE));
    }
  } else if (n == "tampilkan") {
    if (PIDLIST_ABSOLUTE p = ILCreateFromPathW(teks.c_str())) {
      SHOpenFolderAndSelectItems(p, 0, nullptr, 0);
      ILFree(p);
    } else {
      PathRemoveFileSpecW(teks.data());
      ShellExecuteW(jendela_, L"open", teks.c_str(), nullptr, nullptr,
                    SW_SHOWNORMAL);
    }
    h->Success();
  } else if (n == "kabar") {
    const auto* l = std::get_if<flutter::EncodableList>(c.arguments());
    if (l != nullptr && l->size() == 2) {
      Kabar(TeksDari(&(*l)[0]), TeksDari(&(*l)[1]));
    }
    h->Success();
  } else if (n == "kemajuan") {
    const auto* v = std::get_if<double>(c.arguments());
    if (v != nullptr) Kemajuan(*v);
    h->Success();
  } else if (n == "keluar") {
    h->Success();
    boleh_tutup_ = true;
    PostMessageW(jendela_, WM_CLOSE, 0, 0);
  } else {
    h->NotImplemented();
  }
}
