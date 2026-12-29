param([string]$Tools="$PSScriptRoot\..\tools",[string]$Out="$PSScriptRoot\..\delivery")
$ErrorActionPreference="Stop"
$PSNativeCommandUseErrorActionPreference=$true
Set-Location -LiteralPath $PSScriptRoot
$jdk=Join-Path $Tools 'jdk17.0.21_1\bin'
$build=Join-Path $Tools 'android-15'
$platform=Join-Path $Tools 'android-35\android.jar'
if ($env:JAVA_HOME -and !(Test-Path -LiteralPath "$jdk\javac.exe")) {
    $jdk=Join-Path $env:JAVA_HOME 'bin'
}
$sdk=if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { $env:ANDROID_SDK_ROOT }
if ($sdk -and !(Test-Path -LiteralPath "$build\aapt2.exe")) {
    $build=Join-Path $sdk 'build-tools\35.0.0'
}
if ($sdk -and !(Test-Path -LiteralPath $platform)) {
    $platform=Join-Path $sdk 'platforms\android-35\android.jar'
}
foreach ($tool in @("$jdk\javac.exe","$jdk\java.exe","$jdk\keytool.exe","$jdk\jar.exe",
                    "$build\aapt2.exe","$build\zipalign.exe","$build\lib\d8.jar",
                    "$build\lib\apksigner.jar",$platform)) {
    if (!(Test-Path -LiteralPath $tool -PathType Leaf)) {
        throw "Missing $tool. Check JAVA_HOME and ANDROID_HOME. See README.md for versions."
    }
}
$android=(Resolve-Path -LiteralPath $platform).Path
$env:JAVA_TOOL_OPTIONS="-Dfile.encoding=UTF-8"
$api="lib\classes.jar"
$svc="lib\service\classes.jar"
$ipc="lib\interface\classes.jar"
foreach ($jar in @($api,$svc,$ipc)) {
    if (!(Test-Path -LiteralPath $jar -PathType Leaf)) {
        throw "Missing $jar. Run ./module/prepare.ps1 from the repository root."
    }
}
$work="build\"+[guid]::NewGuid().ToString("N").Substring(0,8)
New-Item -Force -ItemType Directory -Path "$work\obj","$work\dex",$Out | Out-Null
$manifest=[xml](Get-Content -Raw AndroidManifest.xml)
$version=$manifest.manifest.GetAttribute('versionName','http://schemas.android.com/apk/res/android')
$apk=Join-Path $Out "EdgeGlass-LSPosed-$version.apk"
$src=(Get-ChildItem src -Filter '*.java').FullName
& "$jdk\javac.exe" -encoding UTF-8 -source 17 -target 17 -classpath "$android;$api;$svc;$ipc" -d "$work\obj" $src
& "$jdk\jar.exe" cf "$work\module.jar" -C "$work\obj" dev
& "$jdk\java.exe" -cp "$build\lib\d8.jar" com.android.tools.r8.D8 --release --lib $android --classpath $api --min-api 31 --output "$work\dex" "$work\module.jar" $svc $ipc
& "$build\aapt2.exe" compile --dir res -o "$work\res.zip"
& "$build\aapt2.exe" link -o "$work\base.apk" -I $android --manifest AndroidManifest.xml "$work\res.zip"
python -c "from zipfile import ZipFile;from pathlib import Path;import sys;w=Path(sys.argv[1]);z=ZipFile(w/'base.apk','a');[z.write(f,f.name) for f in (w/'dex').glob('classes*.dex')];[z.write(f) for f in Path('META-INF/xposed').glob('*') if f.is_file()];z.close()" $work
& "$build\zipalign.exe" -f 4 "$work\base.apk" "$work\aligned.apk"
$key="build\local-signing.p12"
if(!(Test-Path $key)){
  if(!(Test-Path 'build\local.pass')){
    [byte[]]$bytes=New-Object byte[] 32
    [System.Security.Cryptography.RandomNumberGenerator]::Fill($bytes)
    [System.Convert]::ToBase64String($bytes) | Set-Content -Encoding ascii build/local.pass
  }
  & "$jdk\keytool.exe" -genkeypair -alias edgeglass -keystore $key -storepass:file build/local.pass -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=Edge Glass Local'
}
& "$jdk\java.exe" -jar "$build\lib\apksigner.jar" sign --ks $key --ks-pass file:build/local.pass --v4-signing-enabled false --out $apk "$work\aligned.apk"
& "$jdk\java.exe" -jar "$build\lib\apksigner.jar" verify --verbose --print-certs $apk
& "$build\zipalign.exe" -c 4 $apk
& "$build\aapt2.exe" dump badging $apk | Select-String '^package:|^launchable|^sdkVersion|^targetSdkVersion|^uses-permission'
Get-FileHash $apk | Format-List
$work | Set-Content build/current.txt -Encoding ascii
