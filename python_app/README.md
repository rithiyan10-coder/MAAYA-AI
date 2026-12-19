# MAAYA MARK.2 — Python app foundation

This directory is the isolated Python/Kivy implementation track. The existing native Android app and its branch remain unchanged.

## Phase 1 setup
- Dedicated Git branch: `feature/maaya-mark2-python`
- Python app root: `python_app/`
- Kivy dependency pinned in `requirements.txt`
- Android packaging settings in `buildozer.spec`
- Local conversation database is created automatically by the app at runtime.

## Desktop development
Use Python 3.10 or 3.11:

```bash
cd python_app
python -m venv .venv
# Linux/macOS
source .venv/bin/activate
# Windows PowerShell: .venv\Scripts\Activate.ps1
python -m pip install --upgrade pip
pip install -r requirements.txt
python main.py
```

## Android APK build
Buildozer is intended to run on Linux. On Windows, use WSL2 with Ubuntu. Install the system packages required by Buildozer, then:

```bash
cd python_app
pip install buildozer cython
buildozer android debug
```

The first build downloads Android build dependencies and can take a while. The debug APK is normally written under `bin/`. No APK is claimed as built until a real build completes successfully.

## Configuration and security
- AI endpoint defaults to the existing MAAYA Cloudflare Worker URL.
- Override it with the `MAAYA_API_URL` environment variable for desktop testing.
- Do not commit API tokens, signing keys, or other secrets.
- The app currently stores chat history locally in SQLite. Cloud-synced Supabase memory is not part of this foundation phase.

## Scope note
This is the project foundation, not a production-ready release. Actual Android speech recognition/TTS, background wake-word service, Supabase sync, permissions UX, release signing, and physical Samsung device testing remain later tasks.
