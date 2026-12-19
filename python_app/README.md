# MAAYA MARK.2 — Python/Kivy Android app

This is the separate Python implementation track. The existing Kotlin Android project and branch remain unchanged.

## Phase 1–5

- Foundation and minimal light-pink orb UI.
- Cloudflare Worker AI client and local SQLite history.
- Android Tamil speech recognition (ta-IN) and TextToSpeech adapter.
- Android microphone/network permissions and Buildozer setup.

## Phase 6 — Supabase cloud memory

The existing Supabase project already contains these MAAYA tables: maaya_conversations, maaya_messages, maaya_memories, and maaya_settings. They have RLS enabled and ownership policies using auth.uid() = owner_id. The app reuses this schema; it does not create duplicate tables.

The Python app now includes maaya_core/cloud_memory.py:
- Uses the project's public publishable key only; never uses a service-role key.
- Creates an anonymous Supabase Auth session on first cloud sync and stores its refresh session in the app-private data directory with restrictive file permissions.
- Saves and restores conversation messages through the existing MAAYA tables.
- Provides memory save/list/delete methods for long-term memory records.
- Falls back to local SQLite history if cloud sync is unavailable.

Required dashboard setting: enable Anonymous Sign-Ins in Supabase Auth > Providers before first cloud sync. Anonymous users are per-install identities; clearing app data or reinstalling can lose the local refresh session. Link a verified email/OAuth identity before relying on cross-device recovery. Do not treat anonymous sign-in as a permanent account.

The publishable key is designed for client apps. RLS is the security boundary; the service-role key must never be included in the Android app.

## Phase 7 — Wake-word status

The code includes an explicit opt-in safety gate in maaya_core/wake_word.py, but always-on wake-word detection is not implemented. No background microphone is opened. A production wake-word feature needs:
- A real offline wake-word model (for example, a selected licensed engine/model asset).
- A native Android foreground microphone service with a persistent notification and Android-version-specific microphone service declarations.
- Explicit user opt-in, stop control, battery testing, and privacy disclosure.

This cannot honestly be marked complete or device-tested without the model asset and a native Android service. The app remains tap-to-talk and closes voice resources when stopped.

## Phase 8 — Automated tests

GitHub Actions workflow: .github/workflows/maaya-python-ci.yml.
It runs Python compilation and unit tests on pushes and pull requests to this branch. Tests use mocked network responses, including Supabase access-token refresh; they do not send real user data to Supabase or Cloudflare.

Run locally:

```bash
cd python_app
python -m compileall -q .
python -m unittest discover -s tests -v
```

## Desktop preview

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

The desktop preview shows the orb and can use the AI endpoint. Android microphone input and device TTS require an Android build.

## Build a debug APK

Buildozer runs on Linux. On Windows, use WSL2 with Ubuntu. Install Buildozer system dependencies, then:

```bash
cd python_app
python -m pip install buildozer cython
buildozer android debug
```

A successful debug APK should appear in bin/. No APK or physical-device test is claimed until a real build and installation succeed.

## Remaining production work

- Verify live Supabase anonymous sign-in is enabled and test cloud sync on device.
- Test Cloudflare Worker and Supabase auth/network behavior on the Samsung Galaxy A07.
- Verify Tamil voice availability on the device and tune the Tamil/Tanglish speaking style.
- Implement and test the native foreground wake-word service and chosen offline model.
- Add account linking/recovery, secure token storage backed by Android Keystore, release signing, and production QA.
