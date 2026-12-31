# umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
# Builds Probe/lib/armeabi/libumbraprobe.so for the probe app, step by step like CalProbe/native.ps1 and with its flags.
param([Parameter(Mandatory=$true)][string]$Ndk)
$ErrorActionPreference='Stop'
$p="$Ndk\toolchains\arm-linux-androideabi-4.9\prebuilt\windows-x86_64\bin\arm-linux-androideabi-"
$inc="$Ndk\sysroot\usr\include";$sys="$Ndk\platforms\android-14\arch-arm\usr\lib"
$lib="$(Split-Path $PSScriptRoot)\lib\armeabi"
function Confirm-Tool {if($LASTEXITCODE){throw "Tool returned $LASTEXITCODE"}}
Set-Location $PSScriptRoot;New-Item -ItemType Directory -Force build,$lib | Out-Null
$all='-Wno-attributes','-std=gnu99','-O3','-fPIC','-fvisibility=hidden',"-I$inc\arm-linux-androideabi","-I$inc"
function Build($name,$gcc,$as){
 & "${p}gcc.exe" @all @gcc -S "$name.c" -o "build\$name.s";Confirm-Tool
 & "${p}as.exe" @as -meabi=5 --noexecstack "build\$name.s" -o "build\$name.o";Confirm-Tool
}
# As strip.c and direct.c, as direct7.c, as packed7.c
Build bench ('-march=armv5te','-mfloat-abi=soft','-D__ANDROID_API__=9') ('-march=armv5te','-mfloat-abi=soft')
Build bench7 ('-march=armv7-a','-mtune=cortex-a5','-marm','-mfpu=vfpv3-d16','-mfloat-abi=softfp','-falign-functions=64') ('-march=armv7-a','-mfpu=vfpv3-d16','-mfloat-abi=softfp')
Build raw7 ('-march=armv7-a','-mtune=cortex-a5','-marm','-mfloat-abi=soft') ('-march=armv7-a','-mfloat-abi=soft')
$gcc=& "${p}gcc.exe" -print-libgcc-file-name
& "${p}ld.exe" -shared -soname libumbraprobe.so --no-undefined -s -z noexecstack --hash-style=sysv -X --eh-frame-hdr -m armelf_linux_eabi "$sys\crtbegin_so.o" build\bench.o build\bench7.o build\raw7.o $gcc "-L$sys" -lc $gcc "$sys\crtend_so.o" -o "$lib\libumbraprobe.so";Confirm-Tool
