# Voice Search (STT) — a lightweight, cloud-based speech-to-text app for Android TV

**English** · [Türkçe](README.tr.md)

![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue) ![Android TV](https://img.shields.io/badge/Android%20TV-6.0%2B-green) ![APK](https://img.shields.io/badge/APK-~290%20KB-lightgrey)

A small Android TV app that takes over the remote's **assistant / microphone key**: you speak, the audio is transcribed by a
cloud speech-to-text API (Groq `whisper-large-v3-turbo` by default; Deepgram Nova-3 or any OpenAI-compatible endpoint works too), and the text is
typed into the focused field, searched in **SmartTube** and **Nuvio** (Google-Assistant-style result cards), or — for weather
questions — shown as a **weather panel**. Derived from the architecture of [Sayboard](https://github.com/ElishaAz/Sayboard) (GPL-3.0);
there is no on-device speech model, RAM/CPU use is tiny, and the microphone is only open while you speak.

The app, the installer and the voice commands work in **English and Turkish**
(Settings → *Interface language / Arayüz dili*; "Automatic" follows the TV's system language).

<p align="center">
  <img src="docs/img/settings.png" width="49%" alt="Settings: sections on the left, one line per setting on the right">
  <img src="docs/img/language.png" width="49%" alt="Interface language picker">
</p>

> Developed and tested on a **TCL Smart TV Pro (Android 11)** only. Provided **as is**, without warranty (GPL-3.0).
> Not affiliated with SmartTube, Nuvio, BitChord, Spotify, Apple, MusicLink, Deepgram, Groq, OpenAI, TMDB, YouTube or Open-Meteo.

<p align="center">
  <img src="docs/img/weather.png" width="49%" alt="Weather panel (“weather in london”)">
  <img src="docs/img/results.png" width="49%" alt="Search results: SmartTube / YouTube row and Nuvio movies row">
</p>

Everyday voice commands — volume, sleep timer, music control, and opening apps (Settings › Apps and text › *Apps opened by voice* chooses which apps may be opened):

<p align="center">
  <img src="docs/img/listening.png" width="32%" alt="The listening card that opens with the assistant key">
  <img src="docs/img/command-volume.png" width="32%" alt="“set volume to 10” shows Volume 10%">
  <img src="docs/img/command-timer.png" width="32%" alt="“stop the music in 30 minutes” sets a sleep timer">
</p>
<p align="center"><img src="docs/img/apps-picker.png" width="49%" alt="Settings › Apps opened by voice: untick the apps that must not open by voice"></p>

## What it does

Press the assistant / microphone key and say:

- **What you want to watch** — "interstellar": YouTube videos (open in SmartTube) and movies / series (open in Nuvio) side by side
- **Weather** — "weather in London", "will it rain tomorrow"
- **Music** — "spotify duman bal", "play Blinding Lights on bitchord", "pause", "next song"
- **Volume and sleep timer** — "volume up", "set volume to 40", "stop the music in 30 minutes"
- **An app's name** — "open Prime Video"

It also:

- types what you say into the focused text field
- corrects mis-heard song, artist and film names with a language model (optional, not always right)
- lets you choose the speech service: Groq, Deepgram, OpenAI or your own server
- stays small: about 290 KB, no third-party libraries, no ads, no tracking, and the microphone is only open while you speak

**All commands and details: [docs/FEATURES.md](docs/FEATURES.md)**

## What you need

- **An Android TV device** (Android 6.0 or newer) whose remote has an assistant / microphone key
- **An API key for speech recognition.** The app does not understand speech without one. Groq has a free plan ([get a key](https://console.groq.com/keys)); Deepgram ([get a key](https://console.deepgram.com)) and
  OpenAI work too. Only your own server can do without a key.
- **For the installation:** either a Windows computer on the same network, once ([Quick install](#quick-install-windows--recommended)), or only the TV and a phone ([Install without a computer](#install-without-a-computer)).
- **To open what you find:** [SmartTube](https://github.com/yuliskov/SmartTube) for videos, [Nuvio](https://github.com/NuvioMedia/NuvioTV) for movies and series, Spotify or [BitChord](https://github.com/kushagrasinghx/BitChord) for music.
  They are separate apps that you install yourself.

## Remote control

| Key | In Settings | While listening | On the results |
|---|---|---|---|
| Arrows | Move between sections and rows | — | Left / Right: browse, Up / Down: switch rows |
| OK | Open / change the row | Finish now and transcribe | Open the selected card |
| Assistant key | Start listening | Finish now (starts over if you have not spoken yet) | **Start a new search** |
| Back | Back to the sections, then exit | Cancel | Close |

## Quick install (Windows — recommended)

1. Download **`VoiceSearch-installer.zip`** from the [Releases](../../releases) page and extract it into one folder (keep the files together).
2. **One-time preparation on the TV:** Settings → Device Preferences → About → press OK on *Build* 7 times (developer mode).
   Then Developer options → turn **USB debugging** (and **Network debugging**, if present) *ON*. Note the TV's IP address (Settings → Network & Internet).
3. Double-click **`install.bat`** (the installer's language follows Windows) and enter the TV's IP address. On the first
   connection the TV asks "Allow USB debugging?" — choose **Always allow**. (The computer and the TV must be on the same router.)
4. Answer the questions, Enter takes the recommended answer: which **speech service** (Groq, Deepgram, OpenAI or your own server), which **model**, its **API key**, and whether mis-heard names should be corrected.
   Weather city, TMDB, YouTube, Spotify and MusicLink keys are optional. Keys stay hidden while you paste them and are tried right away, so a wrong one is noticed before you leave the computer.
5. When you see "SETUP COMPLETE", the app is ready: press the **assistant / microphone key** on the remote and speak.

`install.bat` does this: offers to download adb from Google's official address if needed → connects to the TV → installs (or updates) the APK →
grants the microphone permission → sets the app as default assistant, speech-recognition and accessibility service → asks for the service, model and API keys,
tries the keys and sends them to the TV → opens the Settings screen. Log: `install.log`. To undo: `install.bat uninstall` (restores the previous assistant settings and removes the app).

- **Change the service, model or keys later:** `install.bat settings` asks the same questions again without installing anything. When you update the app, its settings stay as they are unless you choose otherwise.
- Unattended: `install.bat auto` (the TV address must be in `tv.txt` or the `VT_TV` environment variable). Settings come from a `config.json` next to `install.bat` (`{"provider": "deepgram", "deepgramKey": "…", "groqKey": "…"}`),
  or a single Groq key from `VT_KEY`.
- Force the installer language with `VT_LANG=en` or `VT_LANG=tr`.
- If the installer fails, read `install.log`. Most common causes: debugging is off on the TV, a wrong IP, or the TV's permission prompt was not accepted.
- The API key is sent over adb to the app's internal settings receiver (`ConfigReceiver`); it requires `android.permission.DUMP`, so only adb/shell can send it
  and no other app on the TV can change settings. The key is never written to logs.
- **Updating from 0.1.x:** those versions were signed with a debug key, later ones with a release key, and Android does not install one over the other. Run `install.bat uninstall` once, then `install.bat`
  (the app's settings are lost, so have your API keys at hand). Later updates install over each other.
- **Checking the download:** from 0.2.0 on, the APK in the release is signed with the certificate whose SHA-256 is
  `daca6da8e579b715eb77334c4d76154ac95acd4293f7368df66e6bfada03929a`. `apksigner verify --print-certs VoiceSearch.apk` (Android SDK build-tools) shows it.
- If you don't want to trust a prebuilt APK, build it yourself (`scripts\release.bat` → `dist\`, signed with your computer's debug key; `scripts\sign-release.ps1` signs with your own release key).

## Install without a computer

The app can set itself up: it signs in to the TV's own adb from the inside and runs the same setup script as `install.bat`.

1. **On the TV:** turn on **USB debugging** (and **Network debugging**, if present) as in step 2 above.
2. Get **`VoiceSearch.apk`** from the [Releases](../../releases) page onto the TV, for example with the *Downloader* app or a USB stick and a file manager, and install it. (Releases before 0.3.0 have only the zip.)
3. Open the app → **Status** → *Set up on this TV* → **Start**. The TV asks "Allow USB debugging?" — choose **Allow**. About 15 seconds later the microphone permission, the assistant key,
   the speech recognition and the typing service are set.
4. *Enter keys from your phone*: the TV shows a QR code. Scan it with the camera of a phone in the same network (or open the address shown and type the code), choose the service and model and paste the API key. Groq, Deepgram and OpenAI keys are tried before anything is saved.
5. You can turn USB debugging off again.

- It works on TVs whose debugging listens on network port 5555. TVs that only offer *Wireless debugging* with a pairing code need `install.bat`.
- The key for the adb connection is made for this one setup, kept only in memory and never stored. adb gives far-reaching rights on the TV, so the app uses it only for this script, which you can read: [`scripts/tv-setup.sh`](scripts/tv-setup.sh).
- The page for the phone exists only while its panel is open on the TV; it closes after saving, after five wrong codes, and when you leave the app. It is plain HTTP, so the key crosses **your home network** unencrypted. If you don't want that, type the key with the remote or use `install.bat`.

## Updates

**Status** → *Check for updates* asks GitHub for the newest release, shows what is new and installs it over the app after you confirm. Settings, API keys, permissions and the assistant key stay; neither adb nor a computer is needed.
The app never looks for updates by itself. Android asks once whether this app may install apps. An installation with a different signature (0.1.x or your own build) cannot be updated this way.

## Build from source (developers)

You need **Android Studio** (comes with the SDK and platform-tools) and a computer on the same network as the TV.

1. Enable network debugging on the TV (see above). The port is usually `5555`.
2. Copy `scripts\tv.example.txt` to `scripts\tv.txt` and write `IP:5555` in it (e.g. `192.168.1.50:5555`).
3. API key (free): get a Groq key at <https://console.groq.com/keys>. Copy `scripts\config.example.json` to `config.json` in the project root and put
   it in `apiKey` (the key is not embedded in the APK; it is sent to the TV at install time and the file is deleted once imported). You can also skip this and enter the key in the app.
4. Run `scripts\build.bat` → `app\build\outputs\apk\debug\app-debug.apk`
5. With the TV on, run `scripts\install.bat`: it installs the APK, grants the microphone permission, makes the app the **default assistant + speech-recognition + accessibility service** and opens Settings.

Translations live in `app/src/main/res/values/strings.xml` (English, the default) and `values-tr/strings.xml` (Turkish); `Lang.kt` picks the language at run time.

### Test

1. Open the app ("Voice Search (STT)" in the app list; "Sesli Arama (STT)" on a Turkish TV).
2. Settings › Speech to text › *Test the connection* → you should see "Connection successful ✓".
3. Settings › Tests › *Microphone / listening test* → speak; the level should move.
4. Go to a search box, press the **remote's microphone key** and speak.

### Troubleshooting

| Symptom | What to do |
|---|---|
| Pressing the mic key **does nothing** (TCL / MediaTek TV) | Root cause: the TV firmware blocks 3rd-party apps from being started in the background through the `APP_AUTO_START` permission (default *ignore*); the system can't bind to our assistant service and remembers the failure. `scripts\setup.bat` grants the permission (`cmd appops set … APP_AUTO_START allow`) and resets the binding. It persists across reboots; the script re-applies it on every install. |
| The mic key still opens Google Assistant | Run `scripts\keys.bat` and press the key; see whether it appears in `logs\keys.log`. Also try *Remote key test* in the app. Then `scripts\logcat.bat clear`, press the key, `scripts\logcat.bat` and read `logs\logcat.log`. |
| The remote's microphone is silent (level always 0) | Some remotes send audio over Bluetooth/a private channel and don't expose it to 3rd-party apps. Try *Audio source* and *Microphone device* in Settings; otherwise you need a USB or phone microphone. |
| Text isn't typed, it is copied to the clipboard | The accessibility service may be off (see *Typing into the field* under Settings › Status) or the app's search box is non-standard. |
| "No connection / 401" | Check the address, key and model in Settings. |
| Filing an issue? | Attach `install.log` / `logs\*.log` only **after replacing your TV's IP address with `x.x.x.x`**, and never paste an API key (or any part of one) anywhere public. |
| Go back to the original state | `scripts\restore.bat` — restores the assistant / recognition / accessibility settings from before the install. |

## Manual commands (if you prefer not to use the scripts)

```
adb connect IP:5555
adb install -r -g app\build\outputs\apk\debug\app-debug.apk
adb shell pm grant com.voiceasistanttv.stt android.permission.RECORD_AUDIO
adb shell settings put secure voice_recognition_service com.voiceasistanttv.stt/com.voiceasistanttv.stt.CloudRecognitionService
adb shell cmd appops set com.voiceasistanttv.stt APP_AUTO_START allow
adb shell cmd role add-role-holder android.app.role.ASSISTANT com.voiceasistanttv.stt
adb shell settings delete secure voice_interaction_service
adb shell settings put secure assistant com.voiceasistanttv.stt/com.voiceasistanttv.stt.AssistService
adb shell settings put secure voice_interaction_service com.voiceasistanttv.stt/com.voiceasistanttv.stt.AssistService
adb shell settings put secure enabled_accessibility_services com.voiceasistanttv.stt/com.voiceasistanttv.stt.InjectorService
adb shell settings put secure accessibility_enabled 1
```

## API providers

It uses `POST {address}/audio/transcriptions` (OpenAI compatible) or Deepgram's own `POST {address}/listen`, so it works with:

- **Groq** (default, free tier): `https://api.groq.com/openai/v1`, model `whisper-large-v3-turbo`
  - The free plan has a limit **per day and per model** (100 requests for each model when measured in December 2026; the answers' `x-ratelimit-*` headers show it, `adb logcat -s VoiceTV | findstr limit:` prints what is left).
    One spoken sentence normally costs one request, sometimes two. When `whisper-large-v3-turbo` is used up the app switches to `whisper-large-v3` (its own 100) until the first is available again. Smart correction counts against its own model's 100.
- **Deepgram**: `https://api.deepgram.com/v1`, model `nova-3`. The default speech language is *Multilingual (TR + EN Auto)* (`language=multi` with Turkish and English as hints), for sentences that mix the two; one language can be chosen too. If the answer comes back in a third language (short Turkish sentences were sometimes taken for Persian) or only repeats an app name, the app asks once more in the interface language; that costs a second request and about half a second to a second.
  On the assistant key the app names are sent as `keyterm`s; the hint text setting is for Whisper only. Deepgram and Groq work together with **two keys**: Deepgram hears, Groq corrects the names. A Groq key that was already entered is kept for that.
  - Enter the key on the TV (Settings › Speech to text › *Deepgram API key*). If you have the source code, you can also send it from the computer without showing it: `powershell -ExecutionPolicy Bypass -File scripts\deepgram-key.ps1`
    (the script is not in the installer package; it reads the TV's address from `scripts\tv.txt`)
  - Over adb or in `config.json`: `provider` = `deepgram`, `deepgramKey`, `groqKey` (address, model and language follow the provider if they are not given).
- **OpenAI**: `https://api.openai.com/v1`, model `gpt-4o-mini-transcribe` / `whisper-1`
- **Your own server** (e.g. faster-whisper-server on your LAN): `http://192.168.1.10:8000/v1`, the key may be empty

## Privacy

- **Audio**: your speech is sent to the API provider you choose (default Groq) and nowhere else; the app doesn't store it. The microphone is only used while the listening screen is open. Check the provider's data-use terms for free tiers. If you pause for about half a second the clip is sent right away (see Performance); if you keep talking, that early answer is discarded and the whole phrase is sent again, so a long phrase with pauses can cost one extra request.
- **Smart correction** (on by default, needs a Groq key): the recognized text of a search or music command also goes to Groq, even if another provider made the transcription. Commands handled on the TV are not sent. Turn it off in Settings › Speech to text.
- **Recognized text**: searched words go to YouTube (keyless web search), Cinemeta / TMDB (movies/series) and — for weather questions — Open-Meteo (the city name only).
- **Spotify song lookup** (only if you entered keys): the recognized song words go to Spotify's search (`api.spotify.com`, with your own app's token from `accounts.spotify.com`), or — with a MusicLink key — to Apple's iTunes Search (the words only) and then MusicLink (an Apple Music song link plus your key). Nothing else is sent.
- **Voice commands for music, volume, the timer and opening apps** are handled on the TV: nothing besides the transcription request leaves the device for them. The list of installed apps is read locally (it is only used to match what you said) and is never sent anywhere.
- **Connection warm-up**: when listening starts, the app sends empty `HEAD` requests to the speech server, Groq (for smart correction) and the search servers (YouTube, TMDB) so results arrive faster. If Spotify is your music app and a song-lookup key is set, the same is done for the lookup servers (Apple's iTunes Search + MusicLink, or the Spotify Web API). They contain no speech or personal data; the servers only see that a connection was made (your IP address).
- The **accessibility service** doesn't read or record screen content; after you speak it only finds the focused text field and types the text there. It is also used to press *Home* once (when Spotify's own player screen opens over a `spotify` command; can be turned off in Settings › Music).
- **Updates:** only when you choose *Check for updates*, the app asks `api.github.com` for the newest release and downloads it from GitHub. Nothing about you or the TV is sent beyond what any web request shows (your IP address).
- API keys are kept only in the app's settings on the TV (not embedded in the APK, not logged). The installer sends each key only to the service it belongs to (one small request to try it) and to your TV; it does not save or log them.
- No analytics, ads or tracking.

## Credits

- Weather data: **[Open-Meteo.com](https://open-meteo.com/)** (CC BY 4.0), also credited in the weather panel.
- Movie/series data: Cinemeta (Stremio) and optionally TMDB. *This product uses the TMDB API but is not endorsed or certified by TMDB.*
- Video search comes from YouTube; results open in SmartTube. SmartTube and Nuvio are separate apps; this project is not affiliated with them and does not include them — you install them yourself.
- Architecture idea: [Sayboard](https://github.com/ElishaAz/Sayboard) (GPL-3.0), see `NOTICE.md`.

## Performance

- The release APK is about **290 KB** (both languages included) (R8 + resource shrinking). No third-party libraries — only the Android framework.
- While you speak, connections to the search servers (and, for Spotify songs, the song-lookup servers) are warmed up in the background (DNS + TLS, ~0.5 s). When speech ends, the searches use ready connections: in my measurement (TCL TV, my own network) a movie search returned in ~40 ms with a warm connection; a cold first request can take hundreds of ms to a few seconds. Results depend on your network.
- **Early transcription**: after about half a second of silence the clip is already sent to the speech API while the app keeps listening. If you stay quiet, that answer is used (about 0.6 s faster than waiting out the full silence); if you speak again it is thrown away and the full phrase is sent at the end. The silence length setting still decides when listening ends.
- **Music command speed**: if you used a music command (BitChord or Spotify) in the last two hours, the app connects to that app's media service while you are still speaking (this also starts the app if it was closed), so the request goes out the moment the words are recognized. On my TV a BitChord song starts about 1 s after the command is sent.
- The microphone and network are only used when you press the key; the app does nothing in the background on its own.

## Layout

```
app/src/main/java/com/voiceasistanttv/stt/
  Transcriber.kt          microphone + silence detection + upload
  SttClient.kt            speech clients: OpenAI-compatible (multipart) and Deepgram (raw WAV)
  AssistService.kt        assistant key (VoiceInteractionService)
  AppLauncher.kt          find and open SmartTube / Nuvio
  MediaSearch.kt          movie/series search (Cinemeta / TMDB)
  GroqLimit.kt            remembers which Groq model has reached its daily limit, so the other one is asked
  QueryRefiner.kt         corrects mis-heard names after the transcription (language model at Groq)
  YouTubeSearch.kt        YouTube video search (web / Data API)
  VoiceRoute.kt           app-prefixed commands ("bitchord ...", "spotify ...", "nuvio ...", "smarttube ...", "... cal") with sound-based name matching
  MusicApps.kt            music apps (Spotify, BitChord, custom package): which one a command uses
  SpotifyLookup.kt        song name -> Spotify track (Spotify Web API search, or iTunes Search + MusicLink)
  MusicPlayer.kt          plays a song / opens search results in a music app through its media session
  ListenFocus.kt          audio focus: pauses other apps' sound while listening
  VoiceCommands.kt        everyday commands: music control, volume, sleep timer (parsing in EN+TR, media keys, volume walk)
  SleepTimer.kt           sleep timer (AlarmManager) + the receiver that pauses the music
  AppIndex.kt             launchable apps, "open <app>" parsing and sound-based name matching
  Weather.kt              weather-question parsing (city/day, EN+TR) + Open-Meteo client
  Prewarm.kt              connection warm-up while listening
  NetLog.kt               network call timing (logcat, tag VoiceTV)
  ConfigReceiver.kt       lets the installer send settings (API key) over adb (DUMP-protected)
  WeatherUi.kt            weather panel cards + Canvas-drawn weather icons
  ResultCards.kt          result cards + small image loader
  AssistActivity.kt       listening screen
  CloudRecognitionService.kt  SpeechRecognizer service
  InjectorService.kt      typing into the focused field (accessibility)
  MainActivity.kt         remote-friendly settings screen (sections on the left, settings on the right)
  SelfSetup.kt            "Set up on this TV": runs scripts/tv-setup.sh through the TV's own adb
  AdbClient.kt            the small adb client for it (127.0.0.1 only)
  PhoneSetup.kt           "Enter keys from your phone": the page on the home network
  QrCode.kt               the QR code for that page (own small encoder, no library)
  Updater.kt              "Check for updates": GitHub release, download, checks, Android's installer
  Panels.kt               side panels of the settings screen (choices, check list, text input, messages)
  KeyTestActivity.kt      remote key test
  Config.kt               all settings (SharedPreferences), presets of the speech providers, import of config.json
  TextDelivery.kt         hands the text to the focused field, or to the clipboard
  Ui.kt                   colours, shapes and shared views of every screen
  Wav.kt                  PCM -> WAV
  App.kt                  application class
  Lang.kt                 interface language (Automatic / Türkçe / English) + string lookup
app/src/main/res/values/strings.xml      English strings (default)
app/src/main/res/values-tr/strings.xml   Turkish strings
README.tr.md              README in Turkish
docs/FEATURES.md          every command and feature in detail
docs/img/                 README screenshots
install.bat               end-user installer (adb + APK + assistant assignment; `install.bat settings` for the questions only, `install.bat uninstall` to undo; English/Turkish messages)
scripts/                  all (build+install+test) / update / build / install / setup / restore / logcat / keys / diag / shot (TV screenshot)
scripts/tv-settings.ps1   the installer's questions: service, model, API keys (tries them, sends them to the TV)
scripts/release.bat       release APK + dist\VoiceSearch-installer.zip, signed with the debug key
scripts/sign-release.ps1  the same package signed with your release key; creates the key on the first run. Upload both dist\VoiceSearch-installer.zip and dist\VoiceSearch.apk to GitHub Releases (the updater looks for the APK)
```

## License

This project is free software under the **GNU General Public License v3** — see [`LICENSE.txt`](LICENSE.txt). You may use, study, modify and
redistribute it, provided derived works stay under the same license with their source available. It comes **without any warranty**.
Copyright (C) 2026 the VoiceAsistantTV contributors.

| Part | License / terms |
|---|---|
| This project (source, scripts, translations, app icon and TV banner — drawn for this project) | GPL-3.0 |
| [Sayboard](https://github.com/ElishaAz/Sayboard) by ElishaAz — architecture idea this project is derived from | GPL-3.0 |
| Gradle Wrapper (`gradlew`, `gradlew.bat`, `gradle/wrapper/`) | Apache License 2.0 (Gradle Inc.) |
| Third-party libraries inside the APK | none — only Android framework APIs are used |
| Weather data — [Open-Meteo.com](https://open-meteo.com/) | CC BY 4.0 (credited in the weather panel). Its free API is meant for non-commercial use |
| Movie/series data — Cinemeta (Stremio), TMDB | their own terms; *This product uses the TMDB API but is not endorsed or certified by TMDB.* |
| Speech recognition — Groq / Deepgram / OpenAI / your own server | **your** API key and **that provider's** terms of service apply |
| Screenshots in `docs/img/` | UI of this app; the thumbnails and posters in them belong to their owners and are shown only to illustrate the interface |

SmartTube, Nuvio, BitChord, Spotify, Apple, MusicLink, YouTube, Deepgram, Groq, OpenAI, TMDB and Open-Meteo are trademarks/products of their respective owners; this project is not affiliated with
them and does not include their software. See [`NOTICE.md`](NOTICE.md) for details.
