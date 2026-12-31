# umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
# Tests the benchmark library and CalProbe's reading of RAW blocks on the PC. Needs a JDK on the PATH or in JAVA_HOME, and Zig as the C compiler.
param([Parameter(Mandatory=$true)][string]$Zig,[string]$Jdk=$env:JAVA_HOME)
$ErrorActionPreference='Stop'
function Confirm-Tool {if($LASTEXITCODE){throw "Tool returned $LASTEXITCODE"}}
$probe=Split-Path $PSScriptRoot
Set-Location $PSScriptRoot;New-Item -ItemType Directory -Force build\pc | Out-Null
$c='cc','-target','x86_64-windows-gnu','-std=gnu99','-O2'
& $Zig @c rawtest.c -o build\pc\rawtest.exe;Confirm-Tool
& .\build\pc\rawtest.exe;Confirm-Tool
& $Zig @c -shared "-I$Jdk\include" "-I$Jdk\include\win32" bench.c bench7.c raw7.c -o build\pc\umbraprobe.dll;Confirm-Tool
& "$Jdk\bin\javac.exe" -encoding ASCII -d build\pc "$probe\src\Bench.java" "$probe\host\BenchTest.java";Confirm-Tool
& "$Jdk\bin\java.exe" "-Djava.library.path=build\pc" -cp build\pc cam.umbra.probe.BenchTest;Confirm-Tool
