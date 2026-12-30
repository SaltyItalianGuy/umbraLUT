# Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
# Makes dist\Umbra Studio.exe, one file with the whole app inside, using the C# compiler that comes with Windows.
#   powershell -ExecutionPolicy Bypass -File desktop\build.ps1 -Apk path\to\umbraLUT-A7-v0.19.1.apk
#   powershell -ExecutionPolicy Bypass -File desktop\build.ps1 -NoInstaller
# -Apk file      the camera app that Studio can install
# -Python file   the Python with the packages in installer\requirements.txt, .venv in the main folder if you leave it out
# -NoInstaller   leaves out the camera app and everything that installs it (Sony-PMCA-RE by ma1co). Needs nothing but Windows
param([switch]$NoInstaller, [string]$Apk, [string]$Python = "$PSScriptRoot\..\.venv\Scripts\python.exe")
$ErrorActionPreference = 'Stop'
if ($Apk) { $Apk = (Resolve-Path $Apk).Path }
if (Test-Path $Python) { $Python = (Resolve-Path $Python).Path }
Set-Location $PSScriptRoot
New-Item -ItemType Directory -Force dist | Out-Null
$resources = @('index.html', 'style.css', 'engine.js', 'liveview.js', 'luts.js', 'film.js', 'looks.js', 'samples.js', 'photo.js', 'gpu.js', 'app.js', 'gold200.look.json', 'camera/sample.yuv', 'camera/kodak-portra-400.look.json', 'camera/kodak-ektachrome-e100.look.json', 'camera/cinestill-50d.look.json', 'camera/aerochrome-style.look.json' | ForEach-Object { "/resource:$($_ -replace '/', '\'),app.$_" })
if (-not $NoInstaller) {
  if (-not $Apk) { throw 'Say which camera app goes in with -Apk, or build without it with -NoInstaller.' }
  $newest = Get-Item $Apk
  $made = Get-Item 'dist\installer.zip' -ErrorAction SilentlyContinue
  if (-not $made -or (Get-ChildItem installer, ..\LICENSE, ..\NOTICE.md, ..\CREDITS.md -Recurse -File | Where-Object LastWriteTime -gt $made.LastWriteTime)) {
    & $Python -B installer\pack.py
    if ($LASTEXITCODE) { throw 'Packing the installer failed' }
  }
  Copy-Item $newest.FullName dist\camera.apk -Force
  $resources += '/resource:dist\installer.zip,installer.zip', '/resource:dist\camera.apk,camera.apk', '/resource:dist\licences.txt,licences.txt'
  "Camera app inside: $($newest.Name)"
}
$references = 'System.Windows.Forms.dll', 'System.Security.dll', 'System.IO.Compression.dll', 'System.IO.Compression.FileSystem.dll' | ForEach-Object { "/reference:$_" }
& "$env:WINDIR\Microsoft.NET\Framework64\v4.0.30319\csc.exe" /nologo /codepage:65001 /target:winexe /optimize /win32icon:launcher\icon.ico $references "/out:dist\Umbra Studio.exe" $resources launcher\Launcher.cs launcher\Eject.cs launcher\Camera.cs launcher\Installer.cs
if ($LASTEXITCODE) { throw 'Build failed' }
Get-Item 'dist\Umbra Studio.exe' | Select-Object Name, Length
