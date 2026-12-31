# umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
# Builds the camera app. docs/BUILDING.md says what has to be there first.
# -Test makes the same app under its own name, Umbra Test, so that it can sit beside a released one. It brings two looks along, see test/Builtin.java.
param([switch]$Simulation,[switch]$Test,[string]$Keystore="$HOME/.android/debug.keystore",[string]$Alias='androiddebugkey',[string]$Password='android',[string]$Sdk="$env:LOCALAPPDATA/Android/Sdk")
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$tool="$Sdk/build-tools/34.0.0"
$api='../api10.jar'
$dir="build/$(if($Simulation){'mock'}elseif($Test){'test'}else{'release'})"
$libs='libumbracopy.so','libstrip.so','libumbramap.so'
# The two files for the image chip are made here, chip/README.md says how.
New-Item -ItemType Directory -Force ../CalProbe/lib/armeabi | Out-Null
Push-Location chip
try{
 & python copyrows.py ../../CalProbe/lib/armeabi/libumbracopy.so;if($LASTEXITCODE){throw 'copyrows.py failed'}
 & python areas.py ../../CalProbe/lib/armeabi/libumbramap.so;if($LASTEXITCODE){throw 'areas.py failed'}
}finally{Pop-Location}
foreach($f in @($api,'sample/SAMPLE.YUV','raw/FRONT.BIN')+@($libs|ForEach-Object {"../CalProbe/lib/armeabi/$_"})){if(!(Test-Path $f)){throw "Missing: $f. docs/BUILDING.md says where it comes from."}}
function Confirm-Tool {if($LASTEXITCODE){throw "Tool returned $LASTEXITCODE"}}
if(Test-Path $dir){Remove-Item -Recurse -Force $dir}
New-Item -ItemType Directory -Force "$dir/classes","$dir/lib/armeabi" | Out-Null
New-Item -ItemType Directory -Force build/host,build/unit | Out-Null
& javac -encoding ASCII -d build/host ../CameraView/src/HudFormat.java ../CameraView/src/Wheels.java ../CameraView/host/HudTest.java
Confirm-Tool
& java -cp build/host cam.umbra.view.HudTest
Confirm-Tool
$src=@(Get-ChildItem app,engine,../CameraView/src -Filter *.java | ForEach-Object FullName)
if($Test -or $Simulation){$src+=@(Get-ChildItem test -Filter *.java | ForEach-Object FullName)}
if($Simulation){$src=@($src | Where-Object {$_ -notlike '*\engine\SonyMap.java'});$src+=@(Get-ChildItem mock -Recurse -Filter *.java | ForEach-Object FullName)}
& javac -encoding ASCII -source 7 -target 7 -Xlint:-options -bootclasspath $api -d "$dir/classes" @src
Confirm-Tool
if(!$Simulation){
 & javac -encoding ASCII -Xlint:-options -cp "$dir/classes;$api" -d build/host @(Get-ChildItem host -Filter *.java | ForEach-Object FullName)
 Confirm-Tool
 & java -cp "build/host;$dir/classes;$api" cam.umbra.intercept.AppTest
 Confirm-Tool
}
if($Test -or $Simulation){
 & node test/looks.js "$dir/assets/looks" GOLD55 GOLD200
 Confirm-Tool
 & javac -encoding ASCII -Xlint:-options -cp "$dir/classes;$api" -d build/host test/host/BuiltinTest.java
 Confirm-Tool
 & java -cp "build/host;$dir/classes;$api" cam.umbra.intercept.BuiltinTest build/unit "$dir/assets/looks"
 Confirm-Tool
}
& jar cf "$dir/classes.jar" -C "$dir/classes" .
Confirm-Tool
& "$tool/d8.bat" --min-api 10 --lib $api --output $dir "$dir/classes.jar"
Confirm-Tool
$manifest=Get-Content AndroidManifest.xml -Raw
if($Simulation){$manifest=$manifest.Replace('package="cam.umbra.app"','package="cam.umbra.appsim"').Replace('cam.umbra.intercept.Main','cam.umbra.intercept.SimMain').Replace('cam.umbra.intercept.Again','cam.umbra.intercept.SimAgain')}
if($Test){$manifest=$manifest.Replace('package="cam.umbra.app"','package="cam.umbra.test"').Replace('cam.umbra.intercept.Main','cam.umbra.intercept.TestMain').Replace('cam.umbra.intercept.Again','cam.umbra.intercept.TestAgain').Replace('android:label="@string/app_name"','android:label="Umbra Test"')}
$manifest|Set-Content -Encoding ascii "$dir/AndroidManifest.xml"
New-Item -ItemType Directory -Force "$dir/assets"|Out-Null;Copy-Item sample/SAMPLE.YUV,raw/FRONT.BIN "$dir/assets/"
& "$tool/aapt.exe" package -f -0 PACK -S res -A "$dir/assets" -M "$dir/AndroidManifest.xml" -I $api -F "$dir/raw.apk"
Confirm-Tool
$libs | ForEach-Object {Copy-Item "../CalProbe/lib/armeabi/$_" "$dir/lib/armeabi/"}
Push-Location $dir
try{
 & "$tool/aapt.exe" add raw.apk classes.dex @($libs | ForEach-Object {"lib/armeabi/$_"}) | Out-Null
 Confirm-Tool
 & "$tool/zipalign.exe" -f 4 raw.apk aligned.apk
 Confirm-Tool
 & "$tool/apksigner.bat" sign --ks $Keystore --ks-key-alias $Alias --ks-pass "pass:$Password" --key-pass "pass:$Password" --min-sdk-version 10 --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled false --v4-signing-enabled false --out Umbra.apk aligned.apk
 Confirm-Tool
 & "$tool/apksigner.bat" verify --min-sdk-version 10 Umbra.apk
 Confirm-Tool
 & "$tool/aapt.exe" dump badging Umbra.apk | Select-String 'package:|sdkVersion|launchable-activity'|ForEach-Object Line
}finally{Pop-Location}
