# Qazi AI Studio — Architecture, Firebase, Backend & APK Build Guide

## 1. Android App Architecture
- **UI**: Jetpack Compose + Material 3 (`QaziAiStudioTheme`) with dark obsidian palette, purple/electric-blue gradients, custom Google Fonts (`Space Grotesk`, `Plus Jakarta Sans`, `JetBrains Mono`, `Noto Sans Arabic`), and live English / Urdu RTL layout switching.
- **Navigation**: Adaptive `NavigationBar` (mobile) / `NavigationRail` (tablet/foldable) + Jetpack Navigation Compose across all 9 studio modules:
  1. Full Story Creator (`StoryCreatorScreen`)
  2. AI Character Creator (`CharacterCreatorScreen`)
  3. AI Image Generator & Scene Continuity Engine (`ImageGeneratorScreen`)
  4. AI Video Generator (`VideoGeneratorScreen`)
  5. Voice Studio (`VoiceStudioScreen`)
  6. Professional Video Editor & Final MP4 Export (`VideoEditorExportScreen`)
  7. My Projects (`ProjectsScreen`)
  8. AI Model Manager (`ModelManagerScreen`)
  9. Settings (`SettingsScreen`)

## 2. Firebase Integration
- **Authentication**: Google Sign-In via Jetpack Credential Manager (`GetSignInWithGoogleOption` & `GetGoogleIdOption`) gated at root composition (`MainActivity.kt`).
- **Firestore**: User-scoped collections (`/users/{userId}`, `projects`, `scenes`, `characters`, `models`, `jobs`) connected to the provisioned named database (`R.string.firestore_database_id`) and protected by zero-trust `firestore.rules`.
- **Firebase AI Logic & App Check**: `configureAppCheck(this, intent)` runs in `MainActivity.onCreate()` before `setContent`. Gemini calls use `gemini-4-hydrogen` (`ThinkingLevel.LOW`) with `gemini-3.5-flash-lite` failover (`ThinkingLevel.MINIMAL`) and `gemini-nano-banana-2.1` for runtime image synthesis & multimodal scene continuity.

## 3. Environment Variables & API Provider Configuration
- **Android**: No `GEMINI_API_KEY` is required for Firebase AI Logic (protected by App Check). Third-party API keys (e.g., Hugging Face token, external video/Kokoro endpoints) are entered in **AI Model Manager** and stored locally on-device via `SecureCredentialStore` (`Context.MODE_PRIVATE`), never in Firestore or source code.
- **Backend (`/backend/.env.example`)**:
  - `FIRESTORE_DATABASE_ID`
  - `HF_API_TOKEN`
  - `KOKORO_TTS_URL`
  - `VIDEO_PROVIDER_URL` / `VIDEO_PROVIDER_KEY`

## 4. Backend API Contract (`/backend/src/index.ts`)
- `POST /api/story/analyze`
- `POST /api/characters/generate`
- `POST /api/images/generate`
- `POST /api/videos/generate`
- `GET  /api/jobs/{jobId}`
- `POST /api/voices/generate`
- `POST /api/projects/save`
- `POST /api/export/render`

Deploy to Cloud Run:
```bash
cd backend
gcloud run deploy qazi-ai-studio-backend --source . --region us-central1 --allow-unauthenticated
```

## 5. Android APK Build Instructions
```bash
gradle :app:assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`.
For release AAB/APK:
```bash
gradle :app:bundleRelease
```
