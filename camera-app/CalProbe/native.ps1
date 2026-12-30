# umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
# Builds lib/armeabi/libstrip.so. Steps run one by one because the NDK's gcc driver
# cannot find its own assembler from this long folder path.
param([Parameter(Mandatory=$true)][string]$Ndk)
$ErrorActionPreference='Stop'
$p="$Ndk\toolchains\arm-linux-androideabi-4.9\prebuilt\windows-x86_64\bin\arm-linux-androideabi-"
$inc="$Ndk\sysroot\usr\include";$sys="$Ndk\platforms\android-14\arch-arm\usr\lib"
function Confirm-Tool {if($LASTEXITCODE){throw "Tool returned $LASTEXITCODE"}}
Set-Location $PSScriptRoot;New-Item -ItemType Directory -Force build,lib\armeabi | Out-Null
& "${p}gcc.exe" -Wno-attributes -std=gnu99 -O3 -fPIC -fvisibility=hidden -march=armv5te -mfloat-abi=soft -D__ANDROID_API__=9 "-I$inc\arm-linux-androideabi" "-I$inc" -S strip.c -o build\strip.s;Confirm-Tool
& "${p}as.exe" -march=armv5te -mfloat-abi=soft -meabi=5 --noexecstack build\strip.s -o build\strip.o;Confirm-Tool
& "${p}gcc.exe" -Wno-attributes -std=gnu99 -O3 -fPIC -fvisibility=hidden -march=armv5te -mfloat-abi=soft -D__ANDROID_API__=9 "-I$inc\arm-linux-androideabi" "-I$inc" -S direct.c -o build\direct.s;Confirm-Tool
& "${p}as.exe" -march=armv5te -mfloat-abi=soft -meabi=5 --noexecstack build\direct.s -o build\direct.o;Confirm-Tool
& "${p}gcc.exe" -Wno-attributes -std=gnu99 -O3 -fPIC -fvisibility=hidden -march=armv7-a -mtune=cortex-a5 -marm -mfpu=vfpv3-d16 -mfloat-abi=softfp -falign-functions=64 "-I$inc\arm-linux-androideabi" "-I$inc" -S direct7.c -o build\direct7.s;Confirm-Tool
& "${p}as.exe" -march=armv7-a -mfpu=vfpv3-d16 -mfloat-abi=softfp -meabi=5 --noexecstack build\direct7.s -o build\direct7.o;Confirm-Tool
& "${p}gcc.exe" -Wno-attributes -std=gnu99 -O3 -fPIC -fvisibility=hidden -march=armv7-a -mtune=cortex-a5 -marm -mfloat-abi=soft "-I$inc\arm-linux-androideabi" "-I$inc" -S packed7.c -o build\packed7.s;Confirm-Tool
& "${p}as.exe" -march=armv7-a -mfloat-abi=soft -meabi=5 --noexecstack build\packed7.s -o build\packed7.o;Confirm-Tool
$gcc=& "${p}gcc.exe" -print-libgcc-file-name
& "${p}ld.exe" -shared -soname libstrip.so --no-undefined -s -z noexecstack --hash-style=sysv -X --eh-frame-hdr -m armelf_linux_eabi "$sys\crtbegin_so.o" build\strip.o build\packed7.o build\direct.o build\direct7.o $gcc "-L$sys" -lc -ldl $gcc "$sys\crtend_so.o" -o lib\armeabi\libstrip.so;Confirm-Tool
