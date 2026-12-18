# MAAYA long-term memory

## Chosen production direction
- Native Android: Kotlin + AndroidX/Jetpack Compose, Java 17 toolchain, Android API 35 target for the existing prototype; keep minSdk 26 until device testing proves a higher minimum is necessary.
- Cloud memory: the existing Supabase project in ap-south-1 (Mumbai), PostgreSQL with RLS. Keep curated memories separate from raw chat transcripts.
- AI: keep the model behind the Cloudflare Worker; never ship provider secrets or Supabase service-role credentials in the APK.
- Voice: Android speech/audio services with an explicitly enabled foreground microphone service; wake-word and AirPods routing need real A07 device tests.

## Memory design
- `maaya_memories`: durable, searchable facts/preferences/goals/projects the user explicitly confirms or approves. No automatic expiry.
- `maaya_conversations` and `maaya_messages`: conversation history; default transcript retention is 90 days and is configurable from 0 to 3650 days.
- `maaya_settings`: language/voice preferences and memory controls.
- Full-text search is available now. Semantic/vector retrieval is a later enhancement after selecting and testing one embedding model; do not mix vector dimensions/models.

## Privacy and security
- Every table has Row Level Security; every row is scoped to `auth.uid()`.
- Anonymous/public roles receive no table privileges.
- Never place a service-role key in the Android app.
- Do not silently save secrets, passwords, payment data, or sensitive personal details as long-term memory.
- Provide in-app review, edit, export, pause-memory, delete-one, and delete-all controls before production.
- The database migration is not yet applied because the linked Supabase project currently reports INACTIVE. Restore it in Supabase Dashboard before applying migrations or testing persistence.

## Current integration gap
The Android prototype currently retains only the last 12 messages in local preferences and the Cloudflare Worker accepts unauthenticated chat requests. This schema is a secure foundation, not a claim that cloud memory is already live. Next implement Supabase Auth, authenticated Worker requests, memory extraction/retrieval, transcript cleanup, and APK tests.
