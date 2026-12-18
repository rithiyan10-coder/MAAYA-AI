# MAAYA AI — Android assistant prototype

MAAYA is a native Kotlin Android assistant for Tamil / Tanglish / English.

## Current verified setup
- Native Android chat screen, text input, tap-to-speak speech recognition and Android text-to-speech.
- Local on-device chat history and reminder scheduling.
- Cloudflare Worker backend deployed as `maaya-ai-api` with a Workers AI binding.
- Android API endpoint configured to `https://maaya-ai-api.maaya-ai.workers.dev/chat`.
- GitHub Actions workflow builds a debug APK.

## Not yet complete
- Supabase sign-in and cloud-synced conversation / long-term memory are not connected to the Android app. The Supabase project has MAAYA tables, but the app currently stores chat history locally.
- Always-on wake word, locked-screen activation, foreground microphone service and offline keyword spotting are not implemented. The current voice input is tap-to-speak.
- Web research is not included in this build.
- Samsung Galaxy A07 installation and real-device voice / notification testing still need to be completed.
- This is a debug build, not a signed production release.

## Build
Open GitHub Actions and run **Build MAAYA APK**. Download the artifact only after the workflow succeeds.

## Backend
The deployed Worker responds to `GET /health` and `POST /chat`. It uses Cloudflare Workers AI model `@cf/meta/llama-3.1-8b-instruct`. Chat messages are sent to Cloudflare for inference. Do not send passwords, verification codes, payment details, or highly sensitive information.
