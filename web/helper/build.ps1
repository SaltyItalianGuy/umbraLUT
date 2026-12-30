# Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
# Makes web\dist\umbraLUT-Installer.exe, the portable helper, and web\dist\helper.json, which build.js puts into the page.
#   powershell -ExecutionPolicy Bypass -File web\helper\build.ps1 -Apk "...\umbraLUT-A7-v0.19.1.apk"
# It needs desktop\dist\installer.zip and licences.txt, made by desktop\installer\pack.py (see desktop\build.ps1).
# -Test makes umbraLUT-Installer-test.exe instead. It presses its own buttons, only with a pretend camera. Never give that one to anybody.
# -Python is the Python with the packages in desktop\installer\requirements.txt.
param([Parameter(Mandatory)][string]$Apk, [switch]$Test, [string]$Python = "$PSScriptRoot\..\..\.venv\Scripts\python.exe")
if (Test-Path $Python) { $Python = (Resolve-Path $Python).Path }
$ErrorActionPreference = 'Stop'
$here = $PSScriptRoot; $desk = (Resolve-Path "$here\..\..\desktop").Path; $out = "$here\..\dist"; New-Item -ItemType Directory -Force $out | Out-Null
# The starter looks, about a minute
node "$here\looks.js"; if ($LASTEXITCODE) { throw 'Making the looks failed' }
# Smaller
& $Python -B "$here\trim.py"; if ($LASTEXITCODE) { throw 'Trimming failed' }
$file = if ($Test) { "$out\umbraLUT-Installer-test.exe" } else { "$out\umbraLUT-Installer.exe" }
$references = 'System.Windows.Forms.dll', 'System.Drawing.dll', 'System.Security.dll', 'System.IO.Compression.dll', 'System.IO.Compression.FileSystem.dll', 'System.Web.Extensions.dll' | ForEach-Object { "/reference:$_" }
[string[]]$extra = @(); if ($Test) { $extra += '/define:TEST' }
& "$env:WINDIR\Microsoft.NET\Framework64\v4.0.30319\csc.exe" /nologo /codepage:65001 /target:winexe /optimize @extra "/win32icon:$desk\launcher\icon.ico" "/win32manifest:$here\app.manifest" $references "/out:$file" "/resource:$out\installer.zip,installer.zip" "/resource:$Apk,camera.apk" "/resource:$out\looks.bin,looks.bin" "/resource:$desk\dist\licences.txt,licences.txt" "$here\Helper.cs" "$here\Starter.cs" "$desk\launcher\Installer.cs" "$desk\launcher\Eject.cs" "$desk\launcher\Camera.cs" "$here\Downloads.cs"
if ($LASTEXITCODE) { throw 'Build failed' }
if (-not $Test) {
  $version = (Split-Path $Apk -Leaf) -replace '^.*-v|\.apk$', ''
  [IO.File]::WriteAllText("$out\helper.json", (@{ file = 'umbraLUT-Installer.exe'; version = $version; size = (Get-Item $file).Length; sha256 = (Get-FileHash $file -Algorithm SHA256).Hash.ToLower() } | ConvertTo-Json -Compress))
}
Get-Item $file | Select-Object Name, Length
