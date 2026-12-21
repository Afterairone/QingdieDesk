$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
if($env:JAVA_HOME){$env:Path="$env:JAVA_HOME/bin;$env:Path"}
$sdk=$env:ANDROID_HOME
if(!$sdk){$sdk=$env:ANDROID_SDK_ROOT}
if(!$sdk){throw 'Set ANDROID_HOME to your Android SDK path.'}
$b=Join-Path $sdk 'build-tools/35.0.0'
$j=Join-Path $sdk 'platforms/android-36/android.jar'
if(!(Test-Path $j)){throw 'Install Android SDK Platform 36.'}
$key="$HOME/.android/debug.keystore"
if(!(Test-Path $key)){
 New-Item -ItemType Directory -Force "$HOME/.android" | Out-Null
 keytool -genkeypair -keystore $key -storepass android -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
 if($LASTEXITCODE){throw 'Debug key generation failed'}
}
New-Item -Force -ItemType Directory classes | Out-Null
javac -encoding UTF-8 -source 8 -target 8 -classpath "$j;lib/*" -d classes Main.java DeskTile.java Workspace.java Glass.java Options.java Monitor.java Header.java Bar.java PaneDeck.java DirectLayers.java InputRouter.java DockController.java Tasks.java Live.java Link.java Wireless.java
if($LASTEXITCODE){throw "Build failed at line $($MyInvocation.ScriptLineNumber)"}
jar cf code.jar -C classes .
if($LASTEXITCODE){throw "Build failed at line $($MyInvocation.ScriptLineNumber)"}
& "$b/d8.bat" --min-api 26 --lib $j code.jar lib/api.jar lib/provider.jar lib/shared.jar lib/aidl.jar lib/conscrypt.jar lib/adb.jar lib/spake.jar lib/bcprov.jar lib/bcpkix.jar lib/bcutil.jar
if($LASTEXITCODE){throw "Build failed at line $($MyInvocation.ScriptLineNumber)"}
& "$b/aapt.exe" package -f -M AndroidManifest.xml -S res -I $j -F raw.apk native
if($LASTEXITCODE){throw "Build failed at line $($MyInvocation.ScriptLineNumber)"}
& "$b/aapt.exe" add raw.apk classes.dex
if($LASTEXITCODE){throw "Build failed at line $($MyInvocation.ScriptLineNumber)"}
if(Test-Path classes2.dex){& "$b/aapt.exe" add raw.apk classes2.dex}
if($LASTEXITCODE){throw "Build failed at line $($MyInvocation.ScriptLineNumber)"}
& "$b/zipalign.exe" -f 4 raw.apk aligned.apk
if($LASTEXITCODE){throw "Build failed at line $($MyInvocation.ScriptLineNumber)"}
& "$b/apksigner.bat" sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android --out Desk.apk aligned.apk
if($LASTEXITCODE){throw "Build failed at line $($MyInvocation.ScriptLineNumber)"}
& "$b/apksigner.bat" verify Desk.apk
if($LASTEXITCODE){throw "Build failed at line $($MyInvocation.ScriptLineNumber)"}
