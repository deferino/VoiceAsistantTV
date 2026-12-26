# Asks how the app should work (speech service, model, API keys, ...), tries the keys and sends everything to the TV over adb.
# Called by install.bat after the app is installed; "install.bat settings" runs only this part.
# Keys stay hidden while you type them. They go only to the service they belong to (to try them) and to the TV; they are not logged or saved here.
# Exit codes: 0 settings sent, 2 sent but without a key for speech recognition, 3 nothing changed, 4 the TV did not accept them
param([string]$Adb = 'adb', [string]$Tv, [string]$Lang = 'en', [switch]$Auto, [switch]$Update, [switch]$Reset)
$ProgressPreference = 'SilentlyContinue'
$OutputEncoding = New-Object Text.UTF8Encoding $false
try { [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12 } catch {}
$pkg = 'com.voiceasistanttv.stt'
$set = [ordered]@{}
$turkish = $Lang -eq 'tr'

function T($tr, $en) { if ($turkish) { $tr } else { $en } }
function Say($text, $color = 'Gray') { Write-Host "  $text" -ForegroundColor $color }

function Ask($prompt) {
    if ([Console]::IsInputRedirected) { Write-Host "  ${prompt}: "; $v = [Console]::In.ReadLine() } else { $v = Read-Host "  $prompt" }
    "$v".Trim()
}

function AskHidden($prompt) {
    if ([Console]::IsInputRedirected) { Write-Host "  ${prompt}: "; $v = [Console]::In.ReadLine() }
    else {
        $v = [Net.NetworkCredential]::new('', (Read-Host "  $prompt" -AsSecureString)).Password
        # In the classic console window Ctrl+V arrives here as a control character instead of the text.
        if ($v.IndexOf([char]22) -ge 0) { $v = Get-Clipboard -Raw }
    }
    "$v".Trim().Trim('"').Trim()
}

function YesNo($prompt) { (Ask "$prompt $(T '[e/H]' '[y/N]')") -match '^[eEyY]' }

# A numbered list; Enter takes the first one. Returns the number.
function Pick($title, [string[]]$options) {
    Write-Host ''
    Say $title 'White'
    for ($i = 1; $i -le $options.Count; $i++) { Say "  $i) $($options[$i - 1])" }
    while ($true) {
        $a = Ask (T "Numara [Enter = 1]" "Number [Enter = 1]")
        if ($a -eq '') { return 1 }
        if ($a -match '^\d$' -and [int]$a -ge 1 -and [int]$a -le $options.Count) { return [int]$a }
        Say (T "1 ile $($options.Count) arasında bir numara yaz." "Type a number from 1 to $($options.Count).") 'Yellow'
    }
}

# HTTP status of a small request that needs the key; 0 = no answer. Costs nothing at any of these services.
function Status($url, $headers, $body) {
    try {
        $a = @{ Uri = $url; Headers = $headers; TimeoutSec = 12; UseBasicParsing = $true }
        if ($body) { $a.Method = 'Post'; $a.Body = $body }
        [int](Invoke-WebRequest @a).StatusCode
    } catch { if ($_.Exception.Response) { [int]$_.Exception.Response.StatusCode } else { 0 } }
}

# Asks for a key until the service accepts it. "" = left empty. $check gets the key and returns the HTTP status ($null = cannot be tried).
function AskKey($name, $site, [scriptblock]$check, [int[]]$wrong = @(401)) {
    Write-Host ''
    Say "$name$(if ($name -notlike '*Secret') { T ' API anahtarı' ' API key' })" 'White'
    if ($site) { Say (T "Buradan alınır: $site" "Get it here: $site") }
    Say (T 'Yapıştırıp Enter''a bas (sağ tık veya Ctrl+V). Ekranda yalnızca * görünür. Boş bırakırsan atlanır.' 'Paste it and press Enter (right-click or Ctrl+V). Only * is shown. Leave it empty to skip.')
    while ($true) {
        $k = AskHidden (T 'Anahtar' 'Key')
        if ($k -eq '') { return '' }
        # Only characters that every one of these services uses in its keys.
        if ($k -notmatch '^[A-Za-z0-9_.-]{8,600}$') { Say (T 'Bu bir anahtara benzemiyor (boşluk veya eksik karakter?). Tekrar dene.' 'This does not look like a key (a space, or part of it missing?). Try again.') 'Yellow'; continue }
        if (($name -eq 'Groq') -ne $k.StartsWith('gsk_') -and ($name -eq 'Groq' -or $k.StartsWith('gsk_'))) {
            Say (T "Bu $(if ($name -eq 'Groq') { 'bir Groq anahtarı değil (gsk_ ile başlar)' } else { 'bir Groq anahtarı' }). Tekrar dene." "This is $(if ($name -eq 'Groq') { 'not a Groq key (they start with gsk_)' } else { 'a Groq key' }). Try again.") 'Yellow'; continue
        }
        $code = & $check $k
        if ($code -in $wrong) { Say (T "$name bu anahtarı kabul etmedi. Tekrar dene ya da boş bırak." "$name did not accept this key. Try again or leave it empty.") 'Yellow'; continue }
        if ($code -eq 200) { Say (T 'Anahtar çalışıyor.' 'The key works.') 'Green' }
        elseif ($null -ne $code) { Say (T 'Anahtar şu an denenemedi, yazdığın gibi kullanılacak.' 'The key could not be tried now; it is used as you typed it.') 'Yellow' }
        return $k
    }
}

function Bearer($k) { @{ Authorization = "Bearer $k" } }
function AskGroqKey { AskKey 'Groq' 'https://console.groq.com/keys' { param($k) Status 'https://api.groq.com/openai/v1/models' (Bearer $k) } }

function AskSpeech {
    switch (Pick (T 'Konuşmanı hangi servis yazıya çevirsin?' 'Which service should turn your speech into text?') @(
            (T 'Groq (Whisper): ücretsiz katmanı var, hızlı. Önerilen' 'Groq (Whisper): has a free plan, fast. Recommended'),
            (T 'Deepgram (Nova-3): Türkçe ve İngilizce karışık cümleleri de tanır' 'Deepgram (Nova-3): also understands Turkish and English mixed in one sentence'),
            'OpenAI',
            (T 'Kendi sunucum (OpenAI uyumlu)' 'My own server (OpenAI compatible)'))) {
        1 {
            $set.provider = 'groq'; $set.baseUrl = 'https://api.groq.com/openai/v1'
            $set.model = @('whisper-large-v3-turbo', 'whisper-large-v3')[(Pick 'Model' @((T 'whisper-large-v3-turbo: daha hızlı. Önerilen' 'whisper-large-v3-turbo: faster. Recommended'), 'whisper-large-v3')) - 1]
            $k = AskGroqKey
            if ($k) { $set.apiKey = $k; $set.groqKey = $k }
        }
        2 {
            $set.provider = 'deepgram'; $set.baseUrl = 'https://api.deepgram.com/v1'; $set.model = 'nova-3'
            $k = AskKey 'Deepgram' 'https://console.deepgram.com' { param($k) Status 'https://api.deepgram.com/v1/auth/token' @{ Authorization = "Token $k" } }
            if ($k) { $set.deepgramKey = $k }
        }
        3 {
            $set.provider = 'openai'; $set.baseUrl = 'https://api.openai.com/v1'
            $set.model = @('gpt-4o-mini-transcribe', 'gpt-4o-transcribe', 'whisper-1')[(Pick 'Model' @((T 'gpt-4o-mini-transcribe: önerilen' 'gpt-4o-mini-transcribe: recommended'), 'gpt-4o-transcribe', 'whisper-1')) - 1]
            $k = AskKey 'OpenAI' 'https://platform.openai.com/api-keys' { param($k) Status 'https://api.openai.com/v1/models' (Bearer $k) }
            if ($k) { $set.apiKey = $k }
        }
        4 {
            $set.provider = 'custom'
            Write-Host ''
            while ($true) {
                $url = (Ask (T 'Sunucunun adresi (örnek: http://192.168.1.10:8000/v1)' 'Address of the server (example: http://192.168.1.10:8000/v1)')).TrimEnd('/')
                if ($url -match '^https?://[^\s''"]+$') { break }
                if ($url -eq '' -and [Console]::IsInputRedirected) { exit 3 }
                Say (T 'Adres http:// veya https:// ile başlamalı.' 'The address must start with http:// or https://.') 'Yellow'
            }
            $set.baseUrl = $url
            $m = Ask (T 'Model adı [Enter = whisper-1]' 'Name of the model [Enter = whisper-1]')
            $set.model = if ($m) { $m } else { 'whisper-1' }
            $k = AskKey (T 'Sunucu' 'Server') '' { param($k) Status "$url/models" (Bearer $k) }
            if ($k) { $set.apiKey = $k }
            else {
                # Otherwise a key that is already on the TV (Groq's, for example) would be sent to this server.
                if ($Update) { $set.apiKey = 'none' }
                if ((Status "$url/models" @{}) -eq 0) { Say (T 'Bu adrese bilgisayardan ulaşılamadı. Sunucu açık mı? Adres yine de kaydedilecek.' 'This computer cannot reach the address. Is the server on? The address is saved anyway.') 'Yellow' }
            }
        }
    }
    $script:hasKey = [bool]$k -or $set.provider -eq 'custom'
    if ($script:hasKey) { return }
    if ($Update) { Say (T 'Anahtar girilmedi: bu servisin TV''de kayıtlı bir anahtarı yoksa konuşma tanıma çalışmaz.' 'No key entered: without one already saved on the TV for this service, speech recognition does not work.') 'Yellow' }
    else { Say (T 'Anahtar olmadan konuşma tanıma çalışmaz. Sonra TV''de Ayarlar > Konuşma tanıma bölümünden girebilirsin.' 'Speech recognition does not work without a key. You can enter it later on the TV: Settings > Speech to text.') 'Yellow' }
}

function AskCorrection {
    $c = Pick (T 'Yanlış anlaşılan şarkı, sanatçı ve film adlarını yapay zekâ düzeltsin mi? (Groq anahtarı ister)' 'Should a language model correct mis-heard song, artist and film names? (needs a Groq key)') @(
        (T 'Evet, GPT-OSS 120B. Önerilen' 'Yes, GPT-OSS 120B. Recommended'), (T 'Evet, GPT-OSS 20B: daha hızlı' 'Yes, GPT-OSS 20B: faster'), (T 'Hayır' 'No'))
    $set.refineModel = @('openai/gpt-oss-120b', 'openai/gpt-oss-20b', 'off')[$c - 1]
    if ($c -eq 3 -or $set.provider -eq 'groq') { return }
    $k = AskGroqKey
    if ($k) { $set.groqKey = $k }
    else { Say (T 'Groq anahtarı girilmedi: TV''de kayıtlı bir Groq anahtarı yoksa adlar düzeltilmez.' 'No Groq key entered: names are only corrected if a Groq key is already saved on the TV.') 'Yellow' }
}

function AskExtras {
    Write-Host ''
    if (-not (YesNo (T 'Şehir, TMDB, YouTube veya Spotify ayarı da yapmak ister misin? (gerekli değil)' 'Set the weather city or TMDB, YouTube or Spotify keys too? (not required)'))) { return }
    Write-Host ''
    $city = Ask (T 'Hava durumu şehri (boş = değişmesin)' 'City for the weather (empty = no change)')
    if ($city) { $set.weatherCity = $city }
    $k = AskKey 'TMDB' 'https://www.themoviedb.org/settings/api' { param($k)
        # v4 "Read Access Token" or v3 key, told apart by the length as in the app
        if ($k.Length -gt 40) { Status 'https://api.themoviedb.org/3/configuration' (Bearer $k) } else { Status "https://api.themoviedb.org/3/configuration?api_key=$k" @{} } }
    if ($k) { $set.tmdbKey = $k }
    $k = AskKey 'YouTube Data' 'https://console.cloud.google.com/apis/credentials' { param($k) Status 'https://www.googleapis.com/youtube/v3/i18nLanguages?part=snippet' @{ 'X-goog-api-key' = $k } } @(400, 401)
    if ($k) { $set.youtubeKey = $k }
    Write-Host ''
    $id = Ask (T 'Spotify Client ID, https://developer.spotify.com/dashboard (boş = atla)' 'Spotify Client ID, https://developer.spotify.com/dashboard (empty = skip)')
    if ($id -match '^[A-Za-z0-9]{8,64}$') {
        $k = AskKey 'Spotify Client Secret' '' { param($k)
            Status 'https://accounts.spotify.com/api/token' @{ Authorization = 'Basic ' + [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes("${id}:$k")) } @{ grant_type = 'client_credentials' } } @(400, 401)
        if ($k) { $set.spotifyId = $id; $set.spotifySecret = $k }
    } elseif ($id) { Say (T 'Bu bir Client ID''ye benzemiyor, atlandı.' 'This does not look like a Client ID, skipped.') 'Yellow' }
    $k = AskKey 'MusicLink' 'https://musiclink.one' { $null }
    if ($k) { $set.musicLinkKey = $k }
}

# config.json next to install.bat: any of the app's settings (see scripts/config.example.json in the source code)
function ReadConfig {
    try { $o = Get-Content -Raw -Encoding UTF8 'config.json' | ConvertFrom-Json } catch { Say (T 'config.json okunamadı (yazım hatası?).' 'config.json could not be read (a typo?).') 'Yellow'; return }
    foreach ($p in $o.PSObject.Properties) {
        if ($p.Name -match '^[A-Za-z]{2,30}$' -and ($p.Value -is [bool] -or $p.Value -is [int] -or ($p.Value -is [string] -and $p.Value -ne '' -and $p.Value -notlike 'PASTE_*'))) { $set[$p.Name] = $p.Value }
    }
    $script:hasKey = [bool]($set.apiKey -or $set.groqKey -or $set.deepgramKey)
}

# Over stdin, so that the keys do not show up in the command line of a process on this computer.
function Send {
    $cmd = "am broadcast --include-stopped-packages -n $pkg/.ConfigReceiver -a $pkg.CONFIG"
    foreach ($k in $set.Keys) {
        $v = $set[$k]
        $cmd += if ($v -is [bool]) { " --ez $k $("$v".ToLower())" } elseif ($v -is [int]) { " --ei $k $v" } else { " --es $k '" + $v.Replace("'", "'\''") + "'" }
    }
    $out = "$cmd 2>&1; exit #" | & $Adb -s $Tv shell sh 2>&1 | Out-String
    $out -match 'result=1'
}

$script:hasKey = $true
if ($env:VT_KEY) { $set.apiKey = $env:VT_KEY.Trim(); if ($set.apiKey -notmatch '^[A-Za-z0-9_.-]{8,600}$') { Say (T 'VT_KEY bir anahtara benzemiyor, gönderilmedi.' 'VT_KEY does not look like a key, it was not sent.') 'Yellow'; exit 3 } }
elseif ((Test-Path 'config.json') -and ($Auto -or -not (YesNo (T 'config.json bulundu. Onun yerine soruları yanıtlamak ister misin?' 'config.json found. Answer the questions instead of using it?')))) { ReadConfig }
elseif ($Auto) { exit 3 }
elseif ($Update -and -not $Reset -and (Pick (T 'Uygulama bu TV''de zaten kuruluydu.' 'The app was already installed on this TV.') @((T 'Ayarları olduğu gibi kalsın' 'Keep its settings'), (T 'Servisi, modeli ve anahtarları yeniden ayarla' 'Set the service, model and keys again'))) -eq 1) { exit 3 }
else { AskSpeech; AskCorrection; AskExtras }

if ($set.Count -eq 0) { exit 3 }
Write-Host ''
if (-not (Send)) { Say (T 'TV ayarları kabul etmedi. TV''de Ayarlar ekranından elle girebilirsin.' 'The TV did not accept the settings. You can enter them on the TV, in Settings.') 'Yellow'; exit 4 }
Say (T 'Ayarlar TV''ye gönderildi:' 'Settings sent to the TV:') 'Green'
$names = @{ provider = (T 'Servis' 'Service'); baseUrl = (T 'Adres' 'Address'); model = 'Model'; refineModel = (T 'Ad düzeltme' 'Name correction'); weatherCity = (T 'Hava durumu şehri' 'Weather city')
    apiKey = (T 'Servisin anahtarı' 'Key of the service'); deepgramKey = (T 'Deepgram anahtarı' 'Deepgram key'); groqKey = (T 'Groq anahtarı' 'Groq key') }
foreach ($k in $set.Keys) {
    if (($k -eq 'baseUrl' -and $set.provider -ne 'custom') -or ($k -eq 'groqKey' -and $set.provider -eq 'groq')) { continue }
    # A key is never shown, only that there is one.
    $v = if ($k -match 'Key$|Secret$') { if ($set[$k] -eq 'none') { '-' } else { T 'girildi' 'entered' } } elseif ('off' -eq $set[$k]) { T 'kapalı' 'off' } else { $set[$k] }
    Say "  $(if ($names[$k]) { $names[$k] } else { $k }): $v"
}
if (-not $script:hasKey) { exit 2 }
exit 0
