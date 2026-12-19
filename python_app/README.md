# MAAYA MARK.2 — Python/Kivy Android app

This is the separate Python implementation track. The existing Kotlin Android project and its branch are preserved unchanged.

## Implemented phases

- **Phase 1 — Foundation:** isolated branch, Kivy app structure, Buildozer config and setup notes.
- **Phase 2 — Orb UI:** light-pink screen, animated central orb, holographic rings and one microphone control. No dashboard, cards, chat bubbles or bottom navigation.
- **Phase 3 — AI + memory:** Cloudflare Worker client and persistent SQLite conversation history. The request format matches the existing Kotlin app: `message` plus `history` entries with `role` and `text`; assistant turns use role `model`.
- **Phase 4 — Voice:** Android SpeechRecognizer listens using Tamil (India) locale (`ta-IN`); Android TextToSpeech speaks replies, with an English fallback if Tamil voice data is unavailable. Desktop mode keeps the UI preview but reports that microphone input requires Android.
- **Phase 5 — Android readiness:** microphone/internet permissions, Android packaging dependency, lifecycle cleanup, and build/test instructions.

## Cloudflare configuration

The default endpoint is the existing MAAYA Worker:

`https://maaya-ai-api.maaya-ai.workers.dev/chat`

For desktop or alternate deployments, set `MAAYA_API_URL` before launching. The app does not contain a Cloudflare API token. Keep all credentials and signing keys out of Git.

The Worker must accept a POST JSON body with:
- `message`: latest user utterance
- `history`: recent conversation items shaped as `{"role":"user"|"model","text":"..."}`

It must return JSON containing a non-empty `reply` string.

## Local development (desktop preview)

Use Python 3.10 or 3.11:

```bash
cd python_app
python -m venv .venv
# Linux/macOS
source .venv/bin/activate
# Windows PowerShell
.venv\\Scripts\\Activate.ps1
python -m pip install --upgrade pip
pip install -r requirements.txt
python main.py
```

The desktop preview can show the orb and call the AI endpoint, but Android speech input and device TTS are only available in the Android build.

## Tests

From `python_app/`:

```bash
python -m unittest discover -s tests -v
```

These tests cover SQLite persistence/history ordering and the Cloudflare request/response contract using a mocked network response. They do not test a live Worker or Android device.

## Build a debug APK

Buildozer should be run on Linux. On Windows, use WSL2 with Ubuntu. Install Buildozer's system dependencies first, then:

```bash
cd python_app
python -m pip install buildozer cython
buildozer android debug
```

The first build downloads Android SDK/NDK and Gradle components and can take considerable time. A successful APK should appear in `bin/`. **No APK is claimed as built or device-tested by this repository update.**

## Important remaining production work

- Test the APK on the Samsung Galaxy A07 and verify the installed Tamil speech engine/voice.
- Verify the live Cloudflare Worker response and tune Tamil/Tanglish system behavior on the server.
- Add authenticated Supabase sync if cloud memory is required; current memory is local SQLite on this device.
- Implement a user-controlled foreground microphone service / wake-word feature. This build does not continuously listen in the background and cannot activate from a wake word while closed or locked.
- Add release signing, privacy disclosures, network retry/backoff and production QA before distribution.

## Privacy and controls

Conversation history is stored locally in the app's private data directory. Android microphone permission is requested when the user taps MIC. No background recording is implemented. Removing the app's private data clears this local conversation database.
