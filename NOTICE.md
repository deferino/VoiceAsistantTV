# NOTICE

Copyright (C) 2026 VoiceAsistantTV contributors.

This program is free software: you can redistribute it and/or modify it under the terms of the **GNU General Public License v3** (`LICENSE.txt`).
It is distributed WITHOUT ANY WARRANTY.

## Derivation

This project is a derivative work based on **Sayboard** (https://github.com/ElishaAz/Sayboard, GPL-3.0).

Taken from Sayboard:
- the general architecture idea (RecognitionService + AudioRecord loop + text-entry flow),
- the Gradle wrapper files and the license text.

Changed:
- Vosk (offline model) was removed completely; a cloud STT client (`SttClient`: OpenAI-compatible servers and Deepgram) was added.
- Instead of a keyboard (IME), the app is built for Android TV: assistant-key takeover (VoiceInteractionService), a listening screen and typing through accessibility.
- androidx / Compose dependencies were removed; only Android framework APIs are used.
- Added: remote-friendly settings screen, SmartTube / Nuvio result cards, weather panel, correction of mis-heard names, English + Turkish UI, installer scripts.

## Bundled third-party files

| File | License |
|---|---|
| `gradlew`, `gradlew.bat`, `gradle/wrapper/*` | Apache License 2.0 (Gradle Inc.) |
| `LICENSE.txt` | GNU GPL v3 text (Free Software Foundation) |

The APK contains no third-party libraries. The app icon, the TV banner and the weather icons (drawn with Canvas) were created for this project and are covered by the same GPL-3.0 license.

## Services used at run time

- Weather: [Open-Meteo.com](https://open-meteo.com/) (data CC BY 4.0; the free API is for non-commercial use).
- Movies and series: Cinemeta (Stremio) and, optionally, TMDB. *This product uses the TMDB API but is not endorsed or certified by TMDB.*
- Speech recognition: the service chosen by the user (Groq by default; Deepgram, OpenAI or any OpenAI-compatible server), used with the **user's own API key**; that provider's terms apply.
- Correction of mis-heard names (optional, on when a Groq key is set): a language model at Groq (`openai/gpt-oss-120b` or `openai/gpt-oss-20b`), used with the **user's own Groq key**; Groq's terms apply.
- YouTube search: keyless web search, or an optional YouTube Data API key.
- Music (optional): [BitChord](https://github.com/kushagrasinghx/BitChord) (GPL-3.0) and Spotify are only controlled through their public media services (the standard Android *play from search* command); none of their code is included here. Spotify needs its own app and your own account. Optional song lookup for Spotify uses public web services under their own terms: Spotify's Web API (your own developer app), Apple's iTunes Search API and MusicLink (your own free key); nothing of theirs is included here.

## Trademarks

YouTube, SmartTube, Nuvio, BitChord, Spotify, Apple (iTunes), MusicLink, Groq, Deepgram, OpenAI, TMDB, Stremio and Open-Meteo are trademarks or products of their respective owners. This project is not affiliated with, endorsed by or sponsored by them, and it does not include their software.

## Screenshots

`docs/img/` contains screenshots of this app's own interface. Thumbnails and posters visible in them belong to their owners and are shown only to illustrate the UI.
