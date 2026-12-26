# Asks for a Deepgram API key (hidden while you type), sends it to the TV over adb and selects Deepgram there.
# The key is not shown, not logged and not written to any file on this computer.
# Usage: powershell -ExecutionPolicy Bypass -File scripts\deepgram-key.ps1
param([Security.SecureString]$Key)
function Say($turkish, $english) { "$turkish`r`n$english" }

$tvFile = Join-Path $PSScriptRoot 'tv.txt'
if (-not (Test-Path $tvFile)) { Say 'scripts\tv.txt yok: önce TV adresini bu dosyaya yaz.' 'scripts\tv.txt is missing: put the TV address in it first.'; exit 1 }
$tv = (Get-Content $tvFile -TotalCount 1).Trim()
$adb = (Get-Command adb -ErrorAction SilentlyContinue).Source
if (-not $adb) {
    $adb = @("$env:ANDROID_HOME\platform-tools\adb.exe", "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe", "$PSScriptRoot\..\platform-tools\adb.exe") |
        Where-Object { Test-Path $_ } | Select-Object -First 1
}
if (-not $adb) { Say 'adb bulunamadı.' 'adb was not found.'; exit 1 }
& $adb connect $tv | Out-Null
if ("$(& $adb -s $tv get-state)".Trim() -ne 'device') { Say 'TV''ye bağlanılamadı. TV açık mı?' 'Could not connect to the TV. Is it on?'; exit 1 }

if (-not $Key) { $Key = Read-Host (Say 'Deepgram API anahtarı (yapıştırıp Enter''a bas, görünmez)' 'Deepgram API key (paste it and press Enter, it stays hidden)') -AsSecureString }
$plain = [Net.NetworkCredential]::new('', $Key).Password.Trim()
# Only characters that need no quoting on the way to the TV.
if ($plain -notmatch '^[A-Za-z0-9_-]{20,200}$') { Say 'Bu bir Deepgram anahtarına benzemiyor; hiçbir şey gönderilmedi.' 'This does not look like a Deepgram key; nothing was sent.'; exit 2 }
if ($plain.StartsWith('gsk_')) { Say 'Bu bir Groq anahtarı; hiçbir şey gönderilmedi.' 'This is a Groq key; nothing was sent.'; exit 2 }
$out = & $adb -s $tv shell am broadcast --include-stopped-packages -n com.voiceasistanttv.stt/.ConfigReceiver -a com.voiceasistanttv.stt.CONFIG `
    --es provider deepgram --es model nova-3 --es language multi --es deepgramKey $plain
$plain = $null
if ("$out" -match 'result=1') { Say 'Tamam: anahtar TV''de, konuşma tanıma artık Deepgram Nova-3.' 'Done: the key is on the TV, speech recognition now uses Deepgram Nova-3.' }
else { Say 'TV anahtarı kabul etmedi. Uygulama kurulu mu?' 'The TV did not accept the key. Is the app installed?'; exit 3 }
