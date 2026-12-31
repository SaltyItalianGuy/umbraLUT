# umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
# Runs the real shooting and saving code on the PC against the simulated camera, with failures at random moments, and checks fixed rules.
# Without a camera and without the emulator. A run without a broken rule does not prove that a camera won't freeze.
# harness.ps1 [-Repo folder] [-Seeds 60] [-From 1] [-Jobs 2]   the known dangers (only with -From 1), then this many seeds
# harness.ps1 -Seed 17 [-With 'photos=2 fault=save+fails:1']   one seed again, everything stays in build/harness/runs/one
param([string]$Repo,[int]$Seeds=60,[int]$From=1,[int]$Seed=0,[string]$With='',[int]$Jobs=2)
$ErrorActionPreference='Stop'
function Confirm-Tool {if($LASTEXITCODE){throw "Tool returned $LASTEXITCODE"}}
$here=$PSScriptRoot;$home0=Split-Path (Split-Path $here)
if(!$Repo){$Repo=Split-Path (Split-Path $home0)}
$Repo=(Resolve-Path $Repo).Path;$app="$Repo/camera-app/AlderApp";$dir="$home0/build/harness";$java="$dir/src/cam/alder/intercept"
foreach($d in "$dir/src","$dir/classes"){if(Test-Path $d){Remove-Item -Recurse -Force $d}}
New-Item -ItemType Directory -Force $java,"$dir/classes","$dir/lib" | Out-Null
# Only the C code, the paths of Linux and the log differ from the app. Nothing that ships is changed.
$native=[regex]'static native (\S+) (\w+)\(([^)]*)\)(\s*throws [\w.]+)?;'
foreach($f in Get-ChildItem "$app/app","$app/engine" -Filter *.java){
 $name=$f.BaseName;if($name -in 'Main','SonyMap'){continue}
 $t=(Get-Content $f.FullName -Raw).Replace('System.loadLibrary("strip");','').Replace('"/proc/','HostNative.PROC+"/')
 foreach($m in $native.Matches($t)){
  $type,$method,$takes,$throws=$m.Groups[1..4].Value
  $names=@($takes.Split(',') | Where-Object {$_.Trim()} | ForEach-Object {$_.Trim().Split(' ')[-1]}) -join ','
  $back=if($type -eq 'void'){''}else{'return '}
  $t=$t.Replace($m.Value,"static $type $method($takes)$throws{${back}HostNative.${name}_$method($names);}")
 }
 if($t -match '\bnative \w+ \w+\('){throw "$name.java still has a native method"}
 if($name -eq 'Sd'){$old='root.getCanonicalPath()+"/"+relative';if(!$t.Contains($old)){throw 'Sd.java has changed, see harness.ps1'};$t=$t.Replace($old,"root.getCanonicalPath()+File.separator+relative.replace('/',File.separatorChar)")}
 if($name -eq 'Trace'){$old='synchronized void line(String s){';if(!$t.Contains($old)){throw 'Trace.java has changed, see harness.ps1'};$t=$t.Replace($old,$old+'Main.tap(s);')}
 $t | Set-Content -Encoding ascii "$java/$($f.Name)"
}
Push-Location "$app/chip"
try{& python copyrows.py "$dir/lib/libumbracopy.so" | Out-Null;Confirm-Tool;& python areas.py "$dir/lib/libumbramap.so" | Out-Null;Confirm-Tool}finally{Pop-Location}
Copy-Item "$app/raw/FRONT.BIN" $dir
if(!(Test-Path "$dir/looks/LOOKB.ALT")){& node "$here/looks.js" "$Repo/desktop" "$dir/looks";Confirm-Tool}
$files=@(Get-ChildItem "$here/cam/alder/intercept" -Filter Host*.java)+@(Get-ChildItem "$app/mock" -Filter *.java)+@(Get-Item "$app/mock/view/com/sony/scalar/meta/Histogram.java") | ForEach-Object FullName
& javac -encoding ASCII -nowarn -Xlint:none -d "$dir/classes" -sourcepath "$here;$dir/src" @files
Confirm-Tool
Push-Location $dir
try{
 if($Seed){& java -cp classes cam.alder.intercept.HostAll one "seed=$Seed" @($With.Split(' ') | Where-Object {$_})}
 else{& java -Xmx64m -cp classes cam.alder.intercept.HostAll $From $Seeds $Jobs}
}finally{Pop-Location}
exit $LASTEXITCODE
