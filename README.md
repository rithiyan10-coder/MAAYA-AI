# MAAYA AI — Android assistant prototype

MAAYA is a native Kotlin Android prototype for a friendly Tamil / Tanglish / English assistant.

## Implemented in the repository
- Native Android chat screen
- Text input and tap-to-speak speech recognition
- Android text-to-speech output (device voice availability varies)
- Basic offline replies for a few common commands
- On-device conversation history using private app preferences
- Clear chat memory control
- Optional hosted AI backend integration code using Cloudflare Workers AI
- GitHub Actions workflow intended to build a debug APK

## Not yet completed or verified
- The Cloudflare Worker has not been deployed. The Android app still contains a placeholder URL until a real Worker URL is configured.
- The Android APK build has not yet completed successfully, so there is no verified installable APK artifact.
- Always-on “Maaya” wake word and locked-screen activation are not implemented. The app uses tap-to-speak; continuous microphone listening would require a clearly visible foreground service, explicit permission, and device-specific testing.
- Web research, reminders, external app actions, and a full personal knowledge/memory system are not implemented.
- Offline AI is not bundled; offline mode is limited to basic canned responses.

## Privacy notes
Conversation history is stored locally inside the app's private storage and can be cleared with the in-app button. When the online backend is configured, messages and recent conversation context are sent to the selected AI service for a reply. Do not enter passwords, payment details, or highly sensitive personal information.

## Backend deployment
See backend/README.md. Deploying the Worker requires signing in to the Cloudflare account that owns it. No account credentials or API tokens should be committed to this repository.

## Build
Open the repository Actions tab and run Build MAAYA APK, or push a commit to the main branch. Download MAAYA-debug-apk only after a workflow run finishes successfully.

The workflow uses JDK 17, Android SDK Platform 35, and Gradle 8.9.
