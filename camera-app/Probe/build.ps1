# umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
# Builds Umbra Probe, the test app. README.md says how. Uses umbraLUT's own sources and changes nothing outside this folder.
param([switch]$Simulation,[string]$Keystore="$HOME/.android/debug.keystore",[string]$Alias='androiddebugkey',[string]$Password='android',[string]$Sdk="$env:LOCALAPPDATA/Android/Sdk")
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$tool="$Sdk/build-tools/34.0.0"
$api='../api10.jar'
$app='../UmbraApp'
$dir="build/$(if($Simulation){'mock'}else{'release'})"
$strip='../CalProbe/lib/armeabi/libstrip.so'
foreach($f in $api,$strip){if(!(Test-Path $f)){throw "Missing: $f. docs/BUILDING.md says where it comes from."}}
function Confirm-Tool {if($LASTEXITCODE){throw "Tool returned $LASTEXITCODE"}}
if(Test-Path $dir){Remove-Item -Recurse -Force $dir}
New-Item -ItemType Directory -Force "$dir/classes","$dir/gen","$dir/host","$dir/unit","$dir/lib/armeabi" | Out-Null

# The log of umbraLUT, with the probe's name, folder and file names. Everything else in it stays the same.
$trace=[IO.File]::ReadAllText("$PSScriptRoot/$app/engine/Trace.java")
foreach($r in @('"A7PROBE"','"UPROBE"'),@('A7PROBE/','UPROBE/'),@('APP%04d.TXT','RUN%05d.TXT'),@('Main.NAME+" "+Main.VERSION','ProbeScreen.NAME+" "+ProbeScreen.VERSION')){
 if(!$trace.Contains($r[0])){throw "Trace.java no longer has $($r[0])"}
 $trace=$trace.Replace($r[0],$r[1])
}
[IO.File]::WriteAllText("$PSScriptRoot/$dir/gen/Trace.java",$trace)

$java=@(Get-ChildItem "$app/app","$app/engine",'../CameraView/src' -Filter *.java | Where-Object {$_.Name -ne 'Trace.java' -and !($Simulation -and $_.Name -eq 'SonyMap.java')} | ForEach-Object FullName)
$java+=(Resolve-Path "$app/test/Builtin.java").Path
$java+=@(Get-ChildItem app,src,"$dir/gen" -Recurse -Filter *.java -ErrorAction SilentlyContinue | ForEach-Object FullName)
# sim/ has a ScalarProperties of its own, which can pretend to be another camera.
if($Simulation){$java+=@(Get-ChildItem "$app/mock",sim -Recurse -Filter *.java | Where-Object {!($_.Name -eq 'ScalarProperties.java' -and $_.FullName -match '[\\/]mock[\\/]')} | ForEach-Object FullName)}
& javac -encoding ASCII -source 7 -target 7 -Xlint:-options -bootclasspath $api -d "$dir/classes" @java
Confirm-Tool
# BodyTest compares with the real SonyMap, which the simulation replaces.
$tests=@(Get-ChildItem host -Filter *.java | Where-Object {!($Simulation -and $_.Name -eq 'BodyTest.java')})
& javac -encoding ASCII -Xlint:-options -cp "$dir/classes;$api" -d "$dir/host" @($tests | ForEach-Object FullName)
Confirm-Tool
# The look that the app brings along, and its test.
& node "$app/test/looks.js" "$dir/assets/looks" GOLD55
Confirm-Tool
& javac -encoding ASCII -Xlint:-options -cp "$dir/classes;$api" -d "$dir/host" "$app/test/host/BuiltinTest.java"
Confirm-Tool
& java -cp "$dir/host;$dir/classes;$api" cam.umbra.intercept.BuiltinTest "$dir/unit" "$dir/assets/looks"
Confirm-Tool
# Each class in host/ with the name *Test is a test. Its argument is an empty folder.
foreach($t in $tests | Where-Object {$_.Name -like '*Test.java'}){
 $own="$dir/unit/$($t.BaseName)";New-Item -ItemType Directory -Force $own | Out-Null
 & java --add-opens java.base/java.lang=ALL-UNNAMED -cp "$dir/host;$dir/classes;$api" "cam.umbra.intercept.$($t.BaseName)" $own
 Confirm-Tool
}
& jar cf "$dir/classes.jar" -C "$dir/classes" .
Confirm-Tool
& "$tool/d8.bat" --min-api 10 --lib $api --output $dir "$dir/classes.jar"
Confirm-Tool

# umbraLUT's three libraries, and the probe's own when they are there.
Copy-Item $strip "$dir/lib/armeabi/"
$here="$PSScriptRoot/$dir/lib/armeabi"
Push-Location "$app/chip"
try{
 & python copyrows.py "$here/libumbracopy.so";Confirm-Tool
 & python areas.py "$here/libumbramap.so";Confirm-Tool
}finally{Pop-Location}
if(Test-Path lib/armeabi){Copy-Item lib/armeabi/*.so "$dir/lib/armeabi/"}

$manifest=[IO.File]::ReadAllText("$PSScriptRoot/AndroidManifest.xml")
if($Simulation){$manifest=$manifest.Replace('package="cam.umbra.probe"','package="cam.umbra.probesim"').Replace('<application ','<application android:name="cam.umbra.intercept.SimProbe" ')}
[IO.File]::WriteAllText("$PSScriptRoot/$dir/AndroidManifest.xml",$manifest)
Copy-Item "$app/sample/SAMPLE.YUV" "$dir/assets/"
& "$tool/aapt.exe" package -f -0 PACK -S res -A "$dir/assets" -M "$dir/AndroidManifest.xml" -I $api -F "$dir/raw.apk"
Confirm-Tool
Push-Location $dir
try{
 & "$tool/aapt.exe" add raw.apk classes.dex @(Get-ChildItem lib/armeabi -Filter *.so | ForEach-Object {"lib/armeabi/$($_.Name)"}) | Out-Null
 Confirm-Tool
 & "$tool/zipalign.exe" -f 4 raw.apk aligned.apk
 Confirm-Tool
 & "$tool/apksigner.bat" sign --ks $Keystore --ks-key-alias $Alias --ks-pass "pass:$Password" --key-pass "pass:$Password" --min-sdk-version 10 --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled false --v4-signing-enabled false --out Probe.apk aligned.apk
 Confirm-Tool
 & "$tool/apksigner.bat" verify --min-sdk-version 10 Probe.apk
 Confirm-Tool
 & "$tool/aapt.exe" dump badging Probe.apk | Select-String 'package:|sdkVersion|launchable-activity'|ForEach-Object Line
}finally{Pop-Location}
