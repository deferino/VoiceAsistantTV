# Features in detail

[← README](../README.md)

Everything the app understands and does. Settings are written as *Settings › section › row*.

## Basics

- **The remote's assistant/microphone key opens this app** (it is set as the default assistant).
- Press the key → speak → on silence (or OK) the speech is transcribed → the text is **typed into the focused search/text field**.
  If no field is found, the text is copied to the clipboard and shown on screen.
- **Pauses the music while you speak**: when listening starts, the app asks for temporary (transient) audio focus. Players that honor it (BitChord, most video apps) pause and resume by themselves when you are done; players that ignore audio focus keep playing. If the result opens another app (SmartTube, Nuvio, BitChord) the focus is given back a few seconds later, so the old sound does not flash back on first.
- The app also registers itself as the system speech recognizer (`SpeechRecognizer` / `RECOGNIZE_SPEECH`), but how other apps' own microphone buttons behave is up to those apps. In my testing SmartTube's own in-app voice search did **not** work while this app was installed.

## Search

- **Searches SmartTube and Nuvio together** (changeable in Settings):
  - *Search both and show the results* (default): after you speak, two rows of horizontal cards appear: **SmartTube · YouTube** videos on top (thumbnail,
    duration, channel, views, date) and **Nuvio · Movies / Series** below (poster, year, rating, genre, overview). Left/Right: browse,
    Up/Down: switch rows, OK: open (videos play in SmartTube, titles open in Nuvio). Buttons at the bottom: *Search all results in
    SmartTube* and *Type into the focused field*.
  - *Always search in SmartTube* opens SmartTube's search results directly; *Always search in Nuvio* shows only the Nuvio row; *Only type into the focused field* is the plain dictation mode.
  - The YouTube row uses a keyless web search; you can enter a YouTube Data API key in Settings. Nuvio has no search deep link, so titles come
    from Cinemeta (keyless); with a TMDB key you also get localized titles.

## Weather

- **Weather**: say "weather in London", "what's the weather like in Paris tomorrow", "will it rain tomorrow", "how many degrees is it in
  New York", "day after tomorrow weather in Berlin" (Turkish: "İstanbul hava durumu", "yarın Ankara'da hava nasıl olacak" …) and **only the weather panel**
  opens (current conditions, hourly and 7-day forecast; Open-Meteo, keyless). "Tomorrow" / "day after tomorrow" show that day's summary.
  If you don't name a city ("weather"), the default city from Settings is used (London in English, İstanbul in Turkish — change it in Settings).
  Everything that is not a weather question is searched as before; if the spoken place isn't a real place, it falls back to a normal search.
  Fahrenheit and mph are used when the interface is English and the TV's region is the US. The panel has *Close* and *Search in YouTube / Nuvio* buttons.

## Music and app commands

- **App-prefixed voice commands** (both languages; not used in *Only type into the focused field* mode):
  - **`bitchord <song>`** plays the best match in [BitChord](https://github.com/kushagrasinghx/BitChord) (the Android TV build must be installed): "bitchord duman bal aç", "play Blinding Lights on bitchord".
    The music starts in the background and a small card shows what is playing. BitChord TV's own screen ignores voice/search links, so this app connects to BitChord's
    media service and sends the standard *play from search* command (the one assistants use). BitChord needs internet to search.
  - **`spotify <song>`** plays the song in Spotify TV: "spotify duman bal", "play Blinding Lights on spotify". Spotify's TV app answers a voice *search* with its own *top results*
    screen instead of playing, but it does play a `spotify:track:` link started over its media service. So the app first looks the song up (see *Spotify song lookup* below), sends that link
    the way an assistant would, and the moment Spotify brings its own player screen to the front the app presses *Home* (through the accessibility service if it is on, otherwise a home intent):
    the music keeps playing and you are back on the home screen. Settings › Music › *Spotify player screen* chooses between this (*Background*, default) and leaving Spotify's screen open. *BitChord player screen* is the same choice for BitChord: it plays without any screen by default, or can open BitChord's own screen once the song starts. Without a lookup set up (or if it finds nothing) the app falls back to the top-results
    screen: press **OK** to play the highlighted result; the old song is paused so it doesn't come back while you choose. Spotify must be installed and signed in.
  - **Music without naming the app**: "duman bal çal", "tarkan şımarık dinle", "listen to Blinding Lights", "müzik aç duman bal", "play music Blinding Lights" use the app chosen in
    Settings › Music › *Music app* (*Automatic* = the music app you used last, otherwise the first installed one: Spotify, then BitChord; or a package name you type).
  - **`nuvio <title>`** and **`smarttube <query>`** only *search* in that app, whatever Settings › Search › *What to do when speech ends?* is set to (Nuvio: result cards; SmartTube: its search screen).
  - Only the app name plus "aç / open" ("spotify aç", "open nuvio") just opens that app.
  - Only tested with BitChord TV 1.9 and Spotify TV 1.134 on one TV. If the app is not installed the card says so.
  - The app name may also come last ("duman bal bitchord'da çal"). Verbs such as *aç / çal / dinle / ara / play / open / search* are dropped from the query.
  - **Mis-heard app names**: speech recognition often writes foreign names the way they sound in Turkish ("bitçörd", "bit chord", "spotifay", "smart tüp"). The app compares words by *sound*
    (letters that sound alike are merged, vowels are loosened) instead of exactly, and a few example commands with the app names are also given to the speech API as a hint, so short commands ("sesi aç", "müziği durdur") are recognized better.

## Name correction

- **Mis-heard names are corrected by a language model** (`QueryRefiner`): "spotifayda evril lavin kompilikeytıd çal" → "Spotify Avril Lavigne Complicated çal". After the transcription, whichever provider made it, the text goes to
  a language model at Groq (`openai/gpt-oss-120b`, or `openai/gpt-oss-20b`) with your Groq key, over a connection opened while you speak. With the early transcription this happens inside the
  silence wait, so it usually costs no extra time (0.15–0.65 s measured). Nothing is sent when there is nothing to correct: volume, media and timer commands, a plain "hava durumu", opening an installed app, or two letters or less.
  On any error, limit or time-out (1.5 s to connect, 1.8 s to read) the text is used as it was heard. Not used for typing (*Only type into the focused field*) or other apps' dictation.
  Settings › Speech to text › *Smart correction* switches the model or turns it off; it needs a Groq key (with another provider there is a separate line for it). It is not perfect: a name the model does not recognize stays as it is, and now and then it picks a wrong one.

## Everyday voice commands

- **Everyday voice commands** (both languages; checked before searching, not used in *Only type into the focused field* mode). Only whole short sentences count, so a song or film called "Stop" is still searched:
  - **Music control** — works on whatever player was active last (BitChord, Spotify, video apps): "durdur", "devam et", "sonraki şarkı", "önceki şarkı", "müziği kapat" /
    "pause", "resume", "next song", "previous song", "stop the music". The app sends the standard media keys to that player.
  - **Volume** — "sesi aç / kıs", "sesi yükselt / azalt", "sesi yüzde 30 yap", "sessize al", "sesi geri aç" / "volume up / down", "set volume to 40", "mute", "unmute".
    A step is five notches of the remote's volume key. Some TVs (an HDMI-ARC sound bar, for example) accept only one notch per call, so the app moves the volume notch by notch and
    checks each one: a big jump takes a few seconds (about 0.4 s per notch). Mute depends on what your TV does with the system mute.
  - **Sleep timer** — "30 dakika sonra müziği durdur", "yarım saat sonra kapat", "1 saat 30 dakika sonra durdur" / "stop the music in 30 minutes", "pause in an hour";
    "zamanlayıcıyı iptal et" / "cancel the timer" removes it. When the time is up the music is paused (the TV is not switched off). One timer at a time; a new one replaces the old one. 1 minute to 12 hours.
  - **Open any installed app** — "prime video aç", "open aurora", "launch smart tube". The app's name is matched by sound, like the music apps above ("youtube aç" opens SmartTube, "ayarlar aç" / "open settings" the TV's settings).
    Settings › Apps and text › *Apps opened by voice* lists every launchable app on the TV: untick the ones that must not open by voice, or use *Select all / Clear all*. A name that matches no app is searched as usual.

## Spotify song lookup

- **Spotify song lookup** (optional; Settings › Music): Spotify's own search is not open to apps without a key, so playing a song directly needs a free key for one of these:
  - **Spotify Web API** (best: Spotify's own ranking, ~0.3 s): create an app at [developer.spotify.com/dashboard](https://developer.spotify.com/dashboard) (Spotify requires the owner to have **Premium**
    for such apps) and enter its *Client ID* and *Client Secret*. Only Spotify's public catalog search is used (client-credentials token, no login). If Spotify refuses the keys (typically HTTP 403 because the owner has no Premium) they are skipped for 30 minutes and MusicLink is used.
  - **MusicLink** (no Premium needed): sign up at [musiclink.one](https://musiclink.one) (free key, 300 lookups a month) and enter the *API key*. The best match of Apple's public iTunes Search
    is mapped to its Spotify track. (The free Odesli/song.link API this idea started with was shut down in 2026.)
  Spotify keys are tried first, then MusicLink; keys are stored only on the TV. With neither, `spotify <song>` opens the results screen as described above.

## Settings

- **Choose the music app** (Settings › Music › *Music app*): *Automatic* (default), Spotify, BitChord, or *Enter another package name…* (any app with a public media service). Installed ones are marked ✓.
- **Choose the SmartTube / Nuvio package** (Settings › Search › *SmartTube package*, *Nuvio package*): *Automatic* (default), a preset list,
  or *Enter another package name…*. Presets: SmartTube `org.smarttube.stable`, SmartTube Beta `org.smarttube.beta`; Nuvio `com.nuvio.tv` (original),
  Nuvio Arc `com.nuvio.tv.test`, Nuvio Native Legacy `space.nuvio.nativelegacy`, Nuvio Reshaped `com.nuvioreshaped.tv`. Installed ones are marked ✓.
- **Fully remote-controlled** (arrows, OK, Back). No touch needed.
- **API settings live inside the app**: provider (Groq / Deepgram / OpenAI / your own server), address, key, model, speech language, silence length, etc.
  (*Speech language* is the language the speech service listens for; it is separate from the interface language. The default, *Turkish + English*, lets the assistant key work out which of the two
  you speak; for typing with the voice keyboard it means the interface language. With one language chosen it listens only for that one.)
