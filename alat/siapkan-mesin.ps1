# Menyiapkan mesin dokumen (LibreOffice untuk Android) sebelum aplikasi dibangun pertama kali.
# Pustakanya sekitar 340 MB, jadi tidak ikut di folder kode dan diambil dari F-Droid oleh skrip ini.
#
#   powershell -ExecutionPolicy Bypass -File alat\siapkan-mesin.ps1
#
# Tambahkan -Emulator bila aplikasinya juga akan dijalankan di emulator x86_64.
param([switch]$Emulator)

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
Add-Type -AssemblyName System.IO.Compression.FileSystem

$utama = Join-Path (Split-Path -Parent $PSScriptRoot) 'android\app\src\main'
$unduhan = Join-Path $env:TEMP 'kempis-mesin'
New-Item -ItemType Directory -Force $unduhan | Out-Null

# LibreOffice 26.8.4.1, lisensi MPL 2.0. Sidiknya dicocokkan sebelum dipakai.
$daftar = @(
    @{ Versi = 139; Abi = 'arm64-v8a'; Sidik = '17f989dca2296b7293829e37062a28ba84203fa1ad7d3ff8dee60b57d486434c' }
    @{ Versi = 138; Abi = 'armeabi-v7a'; Sidik = '4c95f39916f780970738e351d7faceb4f4929f7364e4a206c37417beb15e6f34' }
)
if ($Emulator) { $daftar += @{ Versi = 137; Abi = 'x86_64'; Sidik = '93f4ea079a4ed7e75bfb8b6e834f863456016af676ddf9d231db5b9391e46884' } }

function Test-Sidik($berkas, $sidik) { (Test-Path $berkas) -and (Get-FileHash $berkas -Algorithm SHA256).Hash -eq $sidik }

function Expand-Entri($entri, $tujuan) {
    New-Item -ItemType Directory -Force (Split-Path -Parent $tujuan) | Out-Null
    [IO.Compression.ZipFileExtensions]::ExtractToFile($entri, $tujuan, $true)
}

foreach ($d in $daftar) {
    $apk = Join-Path $unduhan "libreoffice_$($d.Versi).apk"
    if (-not (Test-Sidik $apk $d.Sidik)) {
        foreach ($rak in 'repo', 'archive') {
            Write-Host "Mengunduh LibreOffice untuk $($d.Abi) dari f-droid.org/$rak"
            try { Invoke-WebRequest "https://f-droid.org/$rak/org.documentfoundation.libreoffice_$($d.Versi).apk" -OutFile $apk -UseBasicParsing } catch { Write-Host "  $($_.Exception.Message)" }
            if (Test-Sidik $apk $d.Sidik) { break }
        }
    }
    if (-not (Test-Sidik $apk $d.Sidik)) { throw "Unduhan untuk $($d.Abi) gagal atau sidiknya tidak cocok." }

    $zip = [IO.Compression.ZipFile]::OpenRead($apk)
    try {
        foreach ($e in $zip.Entries) {
            if ($e.FullName -like "lib/$($d.Abi)/*.so") { Expand-Entri $e (Join-Path $utama "jniLibs\$($d.Abi)\$($e.Name)") }
            elseif ($d.Versi -eq 139 -and $e.Name -and $e.FullName -like 'assets/*' -and $e.FullName -notlike 'assets/dexopt/*') { Expand-Entri $e (Join-Path $utama $e.FullName) }
        }
    }
    finally { $zip.Dispose() }
    Write-Host "Siap: $($d.Abi)"
}

# Dua setelan bawaan diubah: menyimpan CSV tidak menampilkan peringatan yang membuat mesin menunggu,
# dan halaman HTML dibuka sebagai dokumen biasa supaya bisa disimpan ke semua format.
function Set-Setelan($berkas, $pola, $ganti) {
    $jalur = Join-Path $utama "assets\share\registry\$berkas"
    $utf8 = New-Object Text.UTF8Encoding($false)
    $isi = [IO.File]::ReadAllText($jalur, $utf8)
    $baru = ([regex]$pola).Replace($isi, $ganti, 1)
    if ($baru -eq $isi) { throw "Setelan di $berkas tidak ditemukan." }
    [IO.File]::WriteAllText($jalur, $baru, $utf8)
}
Set-Setelan 'main.xcd' '(?s)("WarnActiveSheet".*?<value>)true(</value>)' '${1}false${2}'
Set-Setelan 'writer.xcd' '(?s)(<value>generic_HTML</value>.*?<prop oor:name="DocumentService"><value>com\.sun\.star\.text\.)WebDocument' '${1}TextDocument'
Write-Host 'Selesai. Aplikasi sudah bisa dibangun.'
