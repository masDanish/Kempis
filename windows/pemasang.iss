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
VersionInfoDescription=Kempis Setup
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
; Mengikuti bahasa Windows. Selain bahasa Indonesia, dipakai yang pertama di daftar, yaitu bahasa Inggris.
ShowLanguageDialog=no

[Languages]
Name: "en"; MessagesFile: "compiler:Default.isl"
Name: "id"; MessagesFile: "compiler:Default.isl"

[LangOptions]
id.LanguageName=Bahasa Indonesia
id.LanguageID=$0421

[Tasks]
Name: "desktop"; Description: "{cm:CreateDesktopIcon}"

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
Filename: "{app}\kempis.exe"; Description: "{cm:LaunchProgram,Kempis}"; Flags: nowait postinstall skipifsilent

; Hanya setelan dan berkas sementara. Hasil di folder Downloads tidak disentuh.
[UninstallDelete]
Type: filesandordirs; Name: "{localappdata}\Kempis"

[Registry]
Root: HKCU; Subkey: "Software\Kempis"; Flags: uninsdeletekey dontcreatekey

[Messages]
en.WelcomeLabel2=This will install [name/ver] on your computer.%n%nEverything it needs is already in this file, so no internet connection is required.
en.ConfirmUninstall=Remove %1 from this computer?%n%nYour results in the Downloads folder will not be removed.
en.UninstalledMost=%1 was removed.%n%nSome files could not be removed. You can delete them yourself.
id.SetupAppTitle=Pasang
id.SetupWindowTitle=Pasang %1
id.UninstallAppTitle=Hapus
id.UninstallAppFullTitle=Hapus %1
id.ConfirmTitle=Konfirmasi
id.ErrorTitle=Gagal
id.InformationTitle=Informasi
id.SetupFileCorrupt=Berkas pemasangnya rusak. Unduh lagi dari halaman rilis Kempis.
id.SetupFileCorruptOrWrongVer=Berkas pemasangnya rusak. Unduh lagi dari halaman rilis Kempis.
id.SetupAlreadyRunning=Pemasangnya sudah berjalan.
id.WinVersionTooLowError=Kempis membutuhkan %1 versi %2 atau yang lebih baru.
id.OnlyOnTheseArchitectures=Kempis hanya berjalan di Windows 64-bit.
id.ErrorCreatingDir=Folder "%1" tidak bisa dibuat
id.ExitSetupTitle=Batalkan pemasangan
id.ExitSetupMessage=Kempis belum terpasang. Pemasangnya bisa dibuka lagi kapan saja.%n%nKeluar sekarang?
id.ButtonBack=< &Kembali
id.ButtonNext=&Lanjut >
id.ButtonInstall=&Pasang
id.ButtonOK=OK
id.ButtonCancel=Batal
id.ButtonYes=&Ya
id.ButtonYesToAll=Ya untuk &semua
id.ButtonNo=&Tidak
id.ButtonNoToAll=T&idak untuk semua
id.ButtonFinish=&Selesai
id.ButtonBrowse=&Telusuri...
id.ButtonWizardBrowse=T&elusuri...
id.ButtonNewFolder=&Folder baru
id.ClickNext=Klik Lanjut untuk meneruskan, atau Batal untuk keluar.
id.BrowseDialogTitle=Pilih folder
id.BrowseDialogLabel=Pilih folder dari daftar, lalu klik OK.
id.NewFolderName=Folder baru
id.WelcomeLabel1=Pasang [name]
id.WelcomeLabel2=[name/ver] akan dipasang di komputer ini.%n%nSemua komponennya sudah ada di dalam berkas ini, jadi pemasangannya tidak membutuhkan internet.
id.WizardSelectDir=Lokasi pemasangan
id.SelectDirDesc=Di mana [name] akan dipasang?
id.SelectDirLabel3=[name] akan dipasang di folder berikut.
id.SelectDirBrowseLabel=Klik Lanjut untuk meneruskan, atau Telusuri untuk memilih folder lain.
id.DiskSpaceGBLabel=Dibutuhkan ruang kosong paling sedikit [gb] GB.
id.DiskSpaceMBLabel=Dibutuhkan ruang kosong paling sedikit [mb] MB.
id.InvalidPath=Tulis lokasi lengkap beserta huruf drive, misalnya:%n%nC:\Aplikasi\Kempis
id.InvalidDrive=Drive yang dipilih tidak ada atau tidak bisa dibuka. Pilih yang lain.
id.DiskSpaceWarningTitle=Ruang tidak cukup
id.DiskSpaceWarning=Dibutuhkan ruang kosong %1 KB, tetapi di drive ini hanya tersisa %2 KB.%n%nTetap lanjutkan?
id.DirNameTooLong=Nama folder atau lokasinya terlalu panjang.
id.InvalidDirName=Nama foldernya tidak sah.
id.DirExistsTitle=Folder sudah ada
id.DirExists=Folder:%n%n%1%n%nsudah ada. Tetap pasang di sana?
id.DirDoesntExistTitle=Folder belum ada
id.DirDoesntExist=Folder:%n%n%1%n%nbelum ada. Buat folder itu?
id.WizardSelectTasks=Pilihan tambahan
id.SelectTasksDesc=Apa lagi yang perlu disiapkan?
id.SelectTasksLabel2=Pilih yang diinginkan, lalu klik Lanjut.
id.WizardReady=Siap memasang
id.ReadyLabel1=[name] siap dipasang di komputer ini.
id.ReadyLabel2a=Klik Pasang untuk mulai, atau Kembali untuk mengubah pilihan.
id.ReadyLabel2b=Klik Pasang untuk mulai.
id.ReadyMemoDir=Lokasi:
id.ReadyMemoTasks=Pilihan tambahan:
id.WizardPreparing=Bersiap memasang
id.PreparingDesc=Menyiapkan pemasangan [name].
id.CannotContinue=Pemasangan tidak bisa dilanjutkan. Klik Batal untuk keluar.
id.ApplicationsFound=Aplikasi berikut sedang memakai berkas yang akan diperbarui. Sebaiknya izinkan pemasang menutupnya.
id.ApplicationsFound2=Aplikasi berikut sedang memakai berkas yang akan diperbarui. Sebaiknya izinkan pemasang menutupnya.
id.CloseApplications=&Tutup aplikasinya otomatis
id.DontCloseApplications=&Jangan ditutup
id.ErrorCloseApplications=Tidak semua aplikasi bisa ditutup otomatis. Tutup dulu Kempis sebelum melanjutkan.
id.WizardInstalling=Memasang
id.InstallingLabel=Tunggu sebentar, [name] sedang dipasang.
id.FinishedHeadingLabel=[name] sudah terpasang
id.FinishedLabelNoIcons=[name] siap dipakai.
id.FinishedLabel=[name] siap dipakai. Pintasannya ada di menu Start.
id.ClickFinish=Klik Selesai untuk menutup.
id.SetupAborted=Pemasangan tidak selesai.%n%nPerbaiki masalahnya, lalu jalankan pemasang ini lagi.
id.AbortRetryIgnoreSelectAction=Pilih tindakan
id.AbortRetryIgnoreRetry=&Coba lagi
id.AbortRetryIgnoreIgnore=&Abaikan dan lanjutkan
id.AbortRetryIgnoreCancel=Batalkan pemasangan
id.RetryCancelSelectAction=Pilih tindakan
id.RetryCancelRetry=&Coba lagi
id.RetryCancelCancel=Batal
id.StatusClosingApplications=Menutup aplikasi...
id.StatusCreateDirs=Membuat folder...
id.StatusExtractFiles=Menyalin berkas...
id.StatusCreateIcons=Membuat pintasan...
id.StatusCreateRegistryEntries=Menyimpan setelan...
id.StatusSavingUninstall=Menyimpan catatan penghapusan...
id.StatusRunProgram=Menyelesaikan...
id.StatusRollback=Mengembalikan perubahan...
id.ErrorExecutingProgram=Tidak bisa menjalankan:%n%1
id.ErrorReadingSource=Gagal membaca berkas sumber:
id.ErrorCopying=Gagal menyalin berkas:
id.ErrorReplacingExistingFile=Gagal mengganti berkas yang sudah ada:
id.ErrorRenamingTemp=Gagal mengganti nama berkas di folder tujuan:
id.ErrorCreatingTemp=Gagal membuat berkas di folder tujuan:
id.UninstallNotFound=Berkas "%1" tidak ada, jadi penghapusan tidak bisa dilakukan.
id.ConfirmUninstall=Hapus %1 dari komputer ini?%n%nHasil di folder Downloads tidak ikut dihapus.
id.UninstallStatusLabel=Tunggu sebentar, %1 sedang dihapus.
id.UninstalledAll=%1 sudah dihapus dari komputer ini.
id.UninstalledMost=%1 sudah dihapus.%n%nSebagian berkas tidak bisa dihapus dan boleh dihapus sendiri.
id.WizardUninstalling=Menghapus
id.StatusUninstalling=Menghapus %1...
id.ShutdownBlockReasonInstallingApp=Memasang %1.
id.ShutdownBlockReasonUninstallingApp=Menghapus %1.

[CustomMessages]
id.CreateDesktopIcon=Buat pintasan di desktop
id.UninstallProgram=Hapus %1
id.LaunchProgram=Buka %1
