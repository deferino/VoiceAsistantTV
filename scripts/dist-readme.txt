VOICE SEARCH (STT) - ANDROID TV SETUP
=====================================

Press the assistant / microphone key on your TV remote and this app opens: you speak, and the
text is typed into the focused field, or searched in SmartTube / Nuvio. Say "weather in London"
(or "what's the weather tomorrow") and a weather panel appears instead.
The app speaks Turkish and English (Settings - Interface language).

PREPARE (one time, on the TV)
1. Settings - Device Preferences - About - press OK on "Build" 7 times (developer mode turns on).
2. Settings - Device Preferences - Developer options - turn ON "USB debugging" and, if you see it,
   "Network debugging".
3. Note the TV's IP address (Settings - Network and Internet - your connected network).
4. Get a free Groq API key at https://console.groq.com/keys
   (speech recognition needs a key; Deepgram and OpenAI keys work too)

INSTALL (on a Windows 10 / 11 computer on the same network as the TV)
1. Extract everything in this zip into one folder (keep all files together).
2. Double-click install.bat   (the installer's language follows Windows).
3. Type the TV's IP address. On the first connection the TV may ask "Allow USB debugging?" -
   tick "Always allow" and press OK.
4. Answer the questions (Enter takes the recommended answer): the speech service, the model and the
   API key. The key stays hidden and is tried right away. The other keys are optional.
5. When you see "SETUP COMPLETE", the app is ready: press the assistant key on the remote.

WITHOUT A COMPUTER (version 0.3.0 and later)
Install VoiceSearch.apk on the TV (for example from a USB stick), open the app, and choose
Status - Set up on this TV. Then: Enter keys from your phone.

UPDATES
In the app: Status - Check for updates. Settings, keys and the assistant key stay.

UPDATING FROM VERSION 0.1.x
The signature changed, so remove the old version first: install.bat uninstall
Then run install.bat. The app's settings are lost, so have your API keys at hand.

CHANGE THE SERVICE, MODEL OR KEYS LATER
From a command prompt: install.bat settings

UNDO / GO BACK
From a command prompt: install.bat uninstall
(Restores the assistant settings the TV had before, and removes the app.)

IF SOMETHING GOES WRONG
- install.log shows what was done.
- If the key does nothing, restart the TV and run install.bat again.
- Your speech is sent to the API provider you choose (default: Groq). The microphone is only
  used while the listening screen is open.

License: GPL-3.0. Source code and details are on the GitHub page.
