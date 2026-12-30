# Menyusun folder "mesin" untuk Kempis versi Windows: mesin Kotlin, Java, FFmpeg, yt-dlp, Deno, dan LibreOffice.
# Ukurannya sekitar 1 GB, jadi tidak ikut di folder kode.
#
#   powershell -ExecutionPolicy Bypass -File alat\siapkan-windows.ps1
#
# Setelah itu:
#   flutter build windows --release
#   ISCC.exe windows\pemasang.iss        (Inno Setup 7, hasilnya di build\pemasang)
#
# Untuk menjalankan dari folder build, salin atau tautkan folder "mesin" ke samping kempis.exe.
#
# Yang harus sudah terpasang: JDK 21 yang memuat jlink, dan FFmpeg rakitan gyan.dev (winget install Gyan.FFmpeg).
param(
    [string]$Ke = (Join-Path $env:TEMP 'kempis-windows\mesin'),
    [string]$Unduhan = (Join-Path $env:TEMP 'kempis-windows\unduhan'),
    [string]$Jdk = $env:JAVA_HOME,
    [string]$Ffmpeg = ''
)

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

$akar = Split-Path -Parent $PSScriptRoot
$kerja = Split-Path -Parent $Ke
New-Item -ItemType Directory -Force $Ke, $Unduhan | Out-Null

# Sidiknya dicocokkan sebelum dipakai.
$versiYtdlp = '2026.12.12'
$daftar = @{
    lo = @{ Nama = 'LibreOffice_26.8.4_Win_x86-64.msi'; Alamat = 'https://download.documentfoundation.org/libreoffice/stable/26.8.4/win/x86_64/LibreOffice_26.8.4_Win_x86-64.msi'; Sidik = 'ee44cbdb322e78eb730ccc4f6a3363443f71918b8ac7970dd3297a44da4588db' }
    ytdlp = @{ Nama = 'yt-dlp_win.zip'; Alamat = "https://github.com/yt-dlp/yt-dlp/releases/download/$versiYtdlp/yt-dlp_win.zip"; Sidik = '838224680e56894d2873fad6441c29a6f52641d96f7ecfd03dd3c799be53a9d7' }
    deno = @{ Nama = 'deno.zip'; Alamat = 'https://github.com/denoland/deno/releases/download/v2.9.10/deno-x86_64-pc-windows-msvc.zip'; Sidik = 'a450f28de01bcad49005eb4a1963883e871c19a0a1f642292882e5d079f3482d' }
}
function Get-Komponen($k) {
    $d = $daftar[$k]; $f = Join-Path $Unduhan $d.Nama
    if (-not (Test-Path $f) -or (Get-FileHash $f).Hash -ne $d.Sidik) {
        Write-Host "Mengunduh $($d.Nama)"
        Invoke-WebRequest $d.Alamat -OutFile $f -UseBasicParsing
        if ((Get-FileHash $f).Hash -ne $d.Sidik) { throw "Sidik $($d.Nama) tidak cocok. Bila alamatnya sedang gangguan, unduh sendiri ke $f." }
    }
    $f
}
function Copy-Folder($dari, $tuju, [string[]]$tambahan = @()) {
    robocopy $dari $tuju /MIR /NFL /NDL /NJH /NJS /NP /MT:16 @tambahan | Out-Null
    if ($LASTEXITCODE -ge 8) { throw "Gagal menyalin $dari" }
    $global:LASTEXITCODE = 0
}

# Java secukupnya, dirakit dari JDK.
if (-not $Jdk -or -not (Test-Path "$Jdk\bin\jlink.exe")) { throw 'JDK 21 dengan jlink tidak ditemukan. Isi JAVA_HOME atau -Jdk.' }
$java = Join-Path $Ke 'java'
if (-not (Test-Path "$java\bin\javaw.exe")) {
    Write-Host 'Merakit Java'
    if (Test-Path $java) { Remove-Item $java -Recurse -Force }
    & "$Jdk\bin\jlink.exe" --module-path "$Jdk\jmods" --add-modules java.base,java.desktop,java.xml,java.logging,java.sql,jdk.unsupported,jdk.crypto.ec,jdk.charsets --strip-debug --no-header-files --no-man-pages --compress zip-0 --output $java
    if ($LASTEXITCODE) { throw 'jlink gagal' }
}

Write-Host 'Merakit mesin Kotlin'
$env:JAVA_HOME = $Jdk
$rakit = Join-Path $kerja 'rakit'
& "$akar\android\gradlew.bat" -p "$akar\mesin-windows" kumpulkan "-Prakit=$rakit" --console=plain -q
if ($LASTEXITCODE) { throw 'Mesin Kotlin gagal dirakit' }
Copy-Folder "$rakit\jar" "$Ke\jar"

$alat = Join-Path $Ke 'alat'
Write-Host 'Menyalin FFmpeg, yt-dlp, dan Deno'
if (-not $Ffmpeg) {
    $c = Get-Command ffmpeg -ErrorAction SilentlyContinue
    if (-not $c) { throw 'FFmpeg tidak ditemukan. Pasang dengan: winget install Gyan.FFmpeg' }
    $Ffmpeg = Split-Path -Parent $c.Source
}
New-Item -ItemType Directory -Force "$alat\ffmpeg" | Out-Null
Copy-Item "$Ffmpeg\ffmpeg.exe", "$Ffmpeg\ffprobe.exe" "$alat\ffmpeg"
Copy-Item "$Ffmpeg\..\LICENSE", "$Ffmpeg\..\README.txt" "$alat\ffmpeg" -ErrorAction SilentlyContinue
Expand-Archive (Get-Komponen ytdlp) "$alat\yt-dlp" -Force
[IO.File]::WriteAllText("$alat\yt-dlp\versi.txt", $versiYtdlp)
Expand-Archive (Get-Komponen deno) $alat -Force

# LibreOffice tanpa bantuan, galeri, Python, pembaruan otomatis, serta kamus dan terjemahan selain Indonesia dan Inggris.
$penuh = Join-Path $kerja 'libreoffice'
if (-not (Test-Path "$penuh\program\soffice.bin")) {
    $msi = Get-Komponen lo
    Write-Host 'Membuka LibreOffice'
    $p = Start-Process msiexec.exe -ArgumentList "/a `"$msi`" /qn TARGETDIR=`"$penuh`"" -Wait -PassThru
    if ($p.ExitCode) { throw "msiexec $($p.ExitCode)" }
}
Write-Host 'Memangkas LibreOffice'
$kantor = Join-Path $alat 'kantor'
Copy-Folder "$penuh\program" "$kantor\program" @('/XD', 'python-core-*', 'resource', 'wizards', 'intl', 'opencl', 'shell', '/XF',
    'python*', 'pyuno*', 'updater*', 'update_service.exe', 'updchk*', 'updatecheck*', 'mar.exe', 'minidump_upload.exe', 'quickstart.exe', 'spsupp*', 'twain32shim.exe', 'opencltest.exe',
    'so_activex.dll', 'intro*.png', 's[bcdmw]*.exe', 'unopkg.*', 'Engine12.dll', 'libpq.dll', 'postgresql*', 'LanguageToollo.dll', 'gengal.exe', 'odbcconfig.exe', 'regview.exe', 'senddoc.exe')
Copy-Folder "$penuh\program\resource\common" "$kantor\program\resource\common"
Copy-Folder "$penuh\program\resource\id" "$kantor\program\resource\id"
Copy-Folder "$penuh\share" "$kantor\share" @('/XD', 'extensions', 'gallery', 'template', 'firebird', 'wizards', 'Scripts', 'autocorr', 'labels', 'tipoftheday', 'fingerprint', '/XF', 'Langpack-*.xcd', 'fcfg_langpack_*.xcd', 'registry_*.xcd',
    'cjk_*.xcd', 'ctl_*.xcd', 'images_*.zip', 'onlineupdate.xcd', 'postgresql.xcd', 'librelogo.xcd', 'reportbuilder.xcd', 'base.xcd')
foreach ($b in 'en-US', 'id') { Copy-Item "$penuh\share\registry\Langpack-$b.xcd" "$kantor\share\registry"; Copy-Item "$penuh\share\registry\res\*_$b.xcd", "$penuh\share\registry\res\*_$b-*.xcd" "$kantor\share\registry\res" -ErrorAction SilentlyContinue }
Copy-Item "$penuh\share\config\images_colibre.zip" "$kantor\share\config"
foreach ($b in 'dict-en', 'dict-id') { Copy-Folder "$penuh\share\extensions\$b" "$kantor\share\extensions\$b" }
# Pemasangnya biasanya menaruh huruf ini di Windows. Di sini cukup dikenal LibreOffice sendiri.
New-Item -ItemType Directory -Force "$kantor\share\fonts\truetype" | Out-Null
foreach ($f in 'Liberation*', 'Carlito*', 'Caladea*', 'DejaVu*', 'NotoSans-*', 'NotoSerif-*', 'LinLib*', 'opens___*') { Copy-Item "$penuh\Fonts\$f" "$kantor\share\fonts\truetype" }
Copy-Item "$penuh\presets" $kantor -Recurse -Force
Copy-Item "$penuh\LICENSE.html", "$penuh\NOTICE", "$penuh\license.txt" $kantor
Copy-Item "$penuh\System64\*.dll" "$kantor\program"
# Diisi pemasangnya; tanpa ini LibreOffice mengira dirinya belum terpasang.
$ini = "$kantor\program\bootstrap.ini"
[IO.File]::WriteAllText($ini, ([IO.File]::ReadAllText($ini) -replace '<installmode>', ''))

# Pustaka Visual C++ yang dibutuhkan jendelanya, supaya tidak perlu dipasang terpisah.
New-Item -ItemType Directory -Force "$kerja\vc" | Out-Null
foreach ($f in 'msvcp140.dll', 'vcruntime140.dll', 'vcruntime140_1.dll') { Copy-Item "$penuh\System64\$f" "$kerja\vc" }

$besar = (Get-ChildItem $Ke -Recurse -File | Measure-Object Length -Sum).Sum
Write-Host ("Selesai: {0}, {1:N0} MB" -f $Ke, ($besar / 1MB))
