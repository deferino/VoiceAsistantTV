# Builds the release, signs it with your own release key and prepares dist\VoiceSearch-installer.zip for GitHub Releases.
# The password is asked by keytool / apksigner themselves: this script never sees it and nothing writes it to a file.
# The key lives outside the project folder (..\VoiceAsistantTV-Key), so it cannot be committed. On the first run it is created.
# Usage: powershell -ExecutionPolicy Bypass -File scripts\sign-release.ps1 [-Keystore path] [-Alias name]
param([string]$Keystore, [string]$Alias = 'voiceasistanttv')
function Say($turkish, $english) { Write-Host "$turkish`r`n$english`r`n" }
$root = (Resolve-Path "$PSScriptRoot\..").Path
if (-not $Keystore) { $Keystore = Join-Path (Split-Path $root) 'VoiceAsistantTV-Key\voiceasistanttv.jks' }

# keytool comes with the JDK, apksigner with the Android SDK
$java = @($env:JAVA_HOME, "$env:ProgramFiles\Android\Android Studio\jbr", "$env:LOCALAPPDATA\Programs\Android Studio\jbr") |
    Where-Object { $_ -and (Test-Path "$_\bin\keytool.exe") } | Select-Object -First 1
if (-not $java) { $k = Get-Command keytool -ErrorAction SilentlyContinue; if ($k) { $java = Split-Path (Split-Path $k.Source) } }
if (-not $java) { Say 'keytool bulunamadı (JDK veya Android Studio gerekli).' 'keytool was not found (a JDK or Android Studio is needed).'; exit 1 }
$env:JAVA_HOME = $java
$sdk = @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, "$env:LOCALAPPDATA\Android\Sdk") | Where-Object { $_ -and (Test-Path "$_\build-tools") } | Select-Object -First 1
$signer = if ($sdk) { Get-ChildItem "$sdk\build-tools\*\apksigner.bat" | Sort-Object { [version]($_.Directory.Name -replace '[^0-9.].*$', '') } | Select-Object -Last 1 }
if (-not $signer) { Say 'apksigner bulunamadı (Android SDK build-tools gerekli).' 'apksigner was not found (Android SDK build-tools are needed).'; exit 1 }

if (-not (Test-Path $Keystore)) {
    Say "Yeni imza anahtarı oluşturuluyor: $Keystore`r`nBir parola belirle (en az 6 karakter; yazarken görünmez)." "Creating a new release key. Choose a password (at least 6 characters; it stays hidden)."
    New-Item -ItemType Directory -Force (Split-Path $Keystore) | Out-Null
    & "$java\bin\keytool.exe" -genkeypair -storetype PKCS12 -keystore $Keystore -alias $Alias -keyalg RSA -keysize 4096 -validity 10950 -dname 'CN=VoiceAsistantTV'
    if ($LASTEXITCODE -ne 0 -or -not (Test-Path $Keystore)) { Say 'Anahtar oluşturulamadı.' 'The key could not be created.'; exit 2 }
    Say 'Anahtar hazır. Bu dosyayı ve parolasını yedekle: kaybolursa sonraki sürümler eskisinin üzerine kurulamaz.' 'The key is ready. Back up this file and its password: without them later versions cannot update this one.'
}

Say 'Derleniyor...' 'Building...'
& "$PSScriptRoot\release.bat" auto
if ($LASTEXITCODE -ne 0) { exit 3 }
$apk = "$root\dist\VoiceSearch.apk"; $zip = "$root\dist\VoiceSearch-installer.zip"
Remove-Item $zip   # made by release.bat with the debug signature; made again below once the APK is signed

Say 'İmzalanıyor: anahtar parolasını yaz (görünmez).' 'Signing: type the key password (it stays hidden).'
& $signer.FullName sign --ks $Keystore --ks-key-alias $Alias --v4-signing-enabled false $apk
if ($LASTEXITCODE -ne 0) { Remove-Item $apk; Say 'İmzalanamadı (parola yanlış olabilir). Betiği yeniden çalıştır.' 'Signing failed (wrong password?). Run the script again.'; exit 4 }
$cert = & $signer.FullName verify --print-certs $apk
if ($LASTEXITCODE -ne 0 -or "$cert" -match 'CN=Android Debug') { Remove-Item $apk; Say 'İmza doğrulanamadı.' 'The signature could not be verified.'; exit 5 }
Compress-Archive -DestinationPath $zip -Path $apk, "$root\dist\install.bat", "$root\dist\tv-setup.sh", "$root\dist\tv-settings.ps1", "$root\dist\restore-defaults.sh", "$root\dist\README.txt"
$cert | Where-Object { $_ -match 'certificate (DN|SHA-256)' }
Say "TAMAM: dist\VoiceSearch-installer.zip imzalandı ($((Get-Item $zip).Length) bayt)." 'DONE: the signed package is ready for GitHub Releases.'
