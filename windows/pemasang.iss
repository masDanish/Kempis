; Pemasang Kempis untuk Windows. Jalankan alat\siapkan-windows.ps1 dan "flutter build windows --release" lebih dulu.
; ISCC.exe windows\pemasang.iss [/DPaket=<folder berisi mesin dan vc>] [/DHasil=<folder hasil>]
#ifndef Paket
  #define Paket GetEnv("TEMP") + "\kempis-windows"
#endif
#ifndef Hasil
  #define Hasil "..\build\pemasang"
#endif
#define Rilis "..\build\windows\x64\runner\Release"
#define Versi GetStringFileInfo(Rilis + "\kempis.exe", "ProductVersion")
#if Pos("+", Versi) > 0
  #define Versi Copy(Versi, 1, Pos("+", Versi) - 1)
#endif

[Setup]
AppId={{6E1C4B0A-93A7-4B57-9C5B-3D0C8E3D7A42}
AppName=Kempis
AppVersion={#Versi}
AppVerName=Kempis {#Versi}
AppPublisher=Danish Dhiahurrahman
AppPublisherURL=https://github.com/masDanish/Kempis
AppSupportURL=https://github.com/masDanish/Kempis/issues
VersionInfoVersion={#Versi}
VersionInfoDescription=Pemasang Kempis
DefaultDirName={autopf}\Kempis
DisableProgramGroupPage=yes
DisableWelcomePage=no
; Untuk akun sendiri, jadi tidak perlu hak administrator.
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
MinVersion=10.0.17763
CloseApplications=yes
RestartApplications=no
Compression=lzma2/max
SolidCompression=yes
LZMAUseSeparateProcess=yes
LZMANumBlockThreads=4
LZMABlockSize=65536
WizardStyle=modern dynamic
SetupIconFile=runner\resources\app_icon.ico
WizardImageFile=runner\resources\pemasang_samping.png
WizardSmallImageFile=runner\resources\pemasang_pojok.png
WizardImageFileDynamicDark=runner\resources\pemasang_samping.png
WizardSmallImageFileDynamicDark=runner\resources\pemasang_pojok.png
UninstallDisplayIcon={app}\kempis.exe
UninstallDisplayName=Kempis
OutputDir={#Hasil}
OutputBaseFilename=Kempis-{#Versi}-Windows
ShowLanguageDialog=no

[Languages]
Name: "id"; MessagesFile: "compiler:Default.isl"

[LangOptions]
LanguageName=Bahasa Indonesia
LanguageID=$0421

[Tasks]
Name: "desktop"; Description: "Buat pintasan di desktop"

[Files]
Source: "{#Rilis}\*"; DestDir: "{app}"; Excludes: "\mesin"; Flags: ignoreversion recursesubdirs createallsubdirs
Source: "{#Paket}\vc\*"; DestDir: "{app}"; Flags: ignoreversion
Source: "{#Paket}\mesin\*"; DestDir: "{app}\mesin"; Flags: ignoreversion recursesubdirs createallsubdirs
Source: "..\LICENSE"; DestDir: "{app}"; DestName: "LICENSE.txt"; Flags: ignoreversion

; Sisa versi lama dihapus supaya pustaka yang sudah tidak dipakai tidak ikut termuat.
[InstallDelete]
Type: filesandordirs; Name: "{app}\mesin\jar"
Type: filesandordirs; Name: "{app}\mesin\java"
Type: filesandordirs; Name: "{app}\mesin\alat\yt-dlp"

[Icons]
Name: "{autoprograms}\Kempis"; Filename: "{app}\kempis.exe"
Name: "{autodesktop}\Kempis"; Filename: "{app}\kempis.exe"; Tasks: desktop

[Run]
Filename: "{app}\kempis.exe"; Description: "Buka Kempis"; Flags: nowait postinstall skipifsilent

; Hanya setelan dan berkas sementara. Hasil di folder Downloads tidak disentuh.
[UninstallDelete]
Type: filesandordirs; Name: "{localappdata}\Kempis"

[Registry]
Root: HKCU; Subkey: "Software\Kempis"; Flags: uninsdeletekey dontcreatekey

[Messages]
SetupAppTitle=Pasang
SetupWindowTitle=Pasang %1
UninstallAppTitle=Hapus
UninstallAppFullTitle=Hapus %1
ConfirmTitle=Konfirmasi
ErrorTitle=Gagal
InformationTitle=Informasi
SetupFileCorrupt=Berkas pemasangnya rusak. Unduh lagi dari halaman rilis Kempis.
SetupFileCorruptOrWrongVer=Berkas pemasangnya rusak. Unduh lagi dari halaman rilis Kempis.
SetupAlreadyRunning=Pemasangnya sudah berjalan.
WinVersionTooLowError=Kempis membutuhkan %1 versi %2 atau yang lebih baru.
OnlyOnTheseArchitectures=Kempis hanya berjalan di Windows 64-bit.
ErrorCreatingDir=Folder "%1" tidak bisa dibuat
ExitSetupTitle=Batalkan pemasangan
ExitSetupMessage=Kempis belum terpasang. Pemasangnya bisa dibuka lagi kapan saja.%n%nKeluar sekarang?
ButtonBack=< &Kembali
ButtonNext=&Lanjut >
ButtonInstall=&Pasang
ButtonOK=OK
ButtonCancel=Batal
ButtonYes=&Ya
ButtonYesToAll=Ya untuk &semua
ButtonNo=&Tidak
ButtonNoToAll=T&idak untuk semua
ButtonFinish=&Selesai
ButtonBrowse=&Telusuri...
ButtonWizardBrowse=T&elusuri...
ButtonNewFolder=&Folder baru
ClickNext=Klik Lanjut untuk meneruskan, atau Batal untuk keluar.
BrowseDialogTitle=Pilih folder
BrowseDialogLabel=Pilih folder dari daftar, lalu klik OK.
NewFolderName=Folder baru
WelcomeLabel1=Pasang [name]
WelcomeLabel2=[name/ver] akan dipasang di komputer ini.%n%nSemua komponennya sudah ada di dalam berkas ini, jadi pemasangannya tidak membutuhkan internet.
WizardSelectDir=Lokasi pemasangan
SelectDirDesc=Di mana [name] akan dipasang?
SelectDirLabel3=[name] akan dipasang di folder berikut.
SelectDirBrowseLabel=Klik Lanjut untuk meneruskan, atau Telusuri untuk memilih folder lain.
DiskSpaceGBLabel=Dibutuhkan ruang kosong paling sedikit [gb] GB.
DiskSpaceMBLabel=Dibutuhkan ruang kosong paling sedikit [mb] MB.
InvalidPath=Tulis lokasi lengkap beserta huruf drive, misalnya:%n%nC:\Aplikasi\Kempis
InvalidDrive=Drive yang dipilih tidak ada atau tidak bisa dibuka. Pilih yang lain.
DiskSpaceWarningTitle=Ruang tidak cukup
DiskSpaceWarning=Dibutuhkan ruang kosong %1 KB, tetapi di drive ini hanya tersisa %2 KB.%n%nTetap lanjutkan?
DirNameTooLong=Nama folder atau lokasinya terlalu panjang.
InvalidDirName=Nama foldernya tidak sah.
DirExistsTitle=Folder sudah ada
DirExists=Folder:%n%n%1%n%nsudah ada. Tetap pasang di sana?
DirDoesntExistTitle=Folder belum ada
DirDoesntExist=Folder:%n%n%1%n%nbelum ada. Buat folder itu?
WizardSelectTasks=Pilihan tambahan
SelectTasksDesc=Apa lagi yang perlu disiapkan?
SelectTasksLabel2=Pilih yang diinginkan, lalu klik Lanjut.
WizardReady=Siap memasang
ReadyLabel1=[name] siap dipasang di komputer ini.
ReadyLabel2a=Klik Pasang untuk mulai, atau Kembali untuk mengubah pilihan.
ReadyLabel2b=Klik Pasang untuk mulai.
ReadyMemoDir=Lokasi:
ReadyMemoTasks=Pilihan tambahan:
WizardPreparing=Bersiap memasang
PreparingDesc=Menyiapkan pemasangan [name].
CannotContinue=Pemasangan tidak bisa dilanjutkan. Klik Batal untuk keluar.
ApplicationsFound=Aplikasi berikut sedang memakai berkas yang akan diperbarui. Sebaiknya izinkan pemasang menutupnya.
ApplicationsFound2=Aplikasi berikut sedang memakai berkas yang akan diperbarui. Sebaiknya izinkan pemasang menutupnya.
CloseApplications=&Tutup aplikasinya otomatis
DontCloseApplications=&Jangan ditutup
ErrorCloseApplications=Tidak semua aplikasi bisa ditutup otomatis. Tutup dulu Kempis sebelum melanjutkan.
WizardInstalling=Memasang
InstallingLabel=Tunggu sebentar, [name] sedang dipasang.
FinishedHeadingLabel=[name] sudah terpasang
FinishedLabelNoIcons=[name] siap dipakai.
FinishedLabel=[name] siap dipakai. Pintasannya ada di menu Start.
ClickFinish=Klik Selesai untuk menutup.
SetupAborted=Pemasangan tidak selesai.%n%nPerbaiki masalahnya, lalu jalankan pemasang ini lagi.
AbortRetryIgnoreSelectAction=Pilih tindakan
AbortRetryIgnoreRetry=&Coba lagi
AbortRetryIgnoreIgnore=&Abaikan dan lanjutkan
AbortRetryIgnoreCancel=Batalkan pemasangan
RetryCancelSelectAction=Pilih tindakan
RetryCancelRetry=&Coba lagi
RetryCancelCancel=Batal
StatusClosingApplications=Menutup aplikasi...
StatusCreateDirs=Membuat folder...
StatusExtractFiles=Menyalin berkas...
StatusCreateIcons=Membuat pintasan...
StatusCreateRegistryEntries=Menyimpan setelan...
StatusSavingUninstall=Menyimpan catatan penghapusan...
StatusRunProgram=Menyelesaikan...
StatusRollback=Mengembalikan perubahan...
ErrorExecutingProgram=Tidak bisa menjalankan:%n%1
ErrorReadingSource=Gagal membaca berkas sumber:
ErrorCopying=Gagal menyalin berkas:
ErrorReplacingExistingFile=Gagal mengganti berkas yang sudah ada:
ErrorRenamingTemp=Gagal mengganti nama berkas di folder tujuan:
ErrorCreatingTemp=Gagal membuat berkas di folder tujuan:
UninstallNotFound=Berkas "%1" tidak ada, jadi penghapusan tidak bisa dilakukan.
ConfirmUninstall=Hapus %1 dari komputer ini?%n%nHasil di folder Downloads tidak ikut dihapus.
UninstallStatusLabel=Tunggu sebentar, %1 sedang dihapus.
UninstalledAll=%1 sudah dihapus dari komputer ini.
UninstalledMost=%1 sudah dihapus.%n%nSebagian berkas tidak bisa dihapus dan boleh dihapus sendiri.
WizardUninstalling=Menghapus
StatusUninstalling=Menghapus %1...
ShutdownBlockReasonInstallingApp=Memasang %1.
ShutdownBlockReasonUninstallingApp=Menghapus %1.

[CustomMessages]
UninstallProgram=Hapus %1
LaunchProgram=Buka %1
