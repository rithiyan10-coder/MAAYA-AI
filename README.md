# MAAYA AI — Android starter

Native Kotlin Android starter for the MAAYA personal assistant concept.

## Included in this first commit
- Android app shell and dark purple interface
- Text input
- One-shot speech recognition using the Android speech service
- Text-to-speech output using installed device voices
- A few basic offline responses
- GitHub Actions workflow for a debug APK build

## Not implemented yet
- Advanced online AI brain or research agent
- Secure AI backend/API integration
- Persistent long-term memory
- Always-on custom wake word (Maaya)
- Reliable activation while the phone is locked
- Bundled offline large language model

The current speech recognition feature may use an online speech service depending on the Android device and installed recognition provider. It is not an always-listening wake-word service.

## Build
Open the repository Actions tab and run Build MAAYA APK, or push a commit to main. Download the MAAYA-debug-apk artifact from a successful workflow run.

For local builds, use JDK 17, Android SDK Platform 35, and Gradle 8.9 or compatible.
