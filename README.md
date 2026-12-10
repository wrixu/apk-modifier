# APK Modifier

**APK Modifier** is a modular Android developer tool and backend catalog platform built to automate Android APK customizations through validated, declarative modification recipes.

> **Project Phase Notice (Phase 1 — Foundation):**
> This repository delivers the complete Android application architecture, dark-first Material 3 UI, Storage Access Framework (SAF) APK selection, local APK metadata analysis, Room/DataStore offline caching, multilingual localization (English, Arabic with full RTL, French), live Vercel TypeScript REST API, and the modular **Recipe Engine Foundation**.
>
> The binary APK patching engine (XML/Smali/Manifest/Asset binary rewriting and APK re-signing) is intentionally **not** implemented in Phase 1 and uses a clearly labeled `MockPatchEngine` preview provider. No APK file is altered or falsely reported as patched.

---

## Live Links & Artifacts

- **GitHub Repository:** https://github.com/wrixu/apk-modifier
- **Live Production Backend API (Vercel):** https://apk-modifier-api.vercel.app
- **Health Check:** https://apk-modifier-api.vercel.app/api/health
- **Catalog Endpoint:** https://apk-modifier-api.vercel.app/api/v1/catalog

---

## Repository Structure

```text
apk-modifier/
├── android/          # Native Kotlin + Jetpack Compose Android application
├── backend/          # Vercel TypeScript Next.js REST API (catalog, recipes, compatibility, updates)
├── docs/             # Architecture, API specification, and Recipe Schema documentation
└── .github/workflows # Continuous Integration workflows for Android and Backend
```

---

## Key Features Implemented (Phase 1)

### Android Application (`android/`)
- **7 Complete Screens:** Home, Modification Library, Modification Details, APK Analysis, 7-Stage Processing Pipeline, Results & History, and Settings.
- **Dark-First Developer Aesthetic:** Custom Obsidian Workbench Material 3 palette with Light and System theme support, responsive phone/tablet layouts (`NavigationBar` + `NavigationRail`), and monospace technical typography.
- **Local APK Selection & Analysis:** Storage Access Framework (`OpenDocument`) import into isolated app storage, `PackageManager` + ZIP archive inspection (package name, label, version name/code, file size, `minSdk` / `targetSdk`, certificate SHA-256 & signing scheme, DEX count, native ABIs, and SHA-256 digest).
- **Online & Offline Architecture:** Room database (`recent_apks`, `cached_modifications`, `processing_history`), DataStore Preferences, WorkManager background sync & cleanup, and offline recipe package downloads verified with SHA-256 and strict schema validation.
- **Multilingual & Full RTL Support:** Complete string externalization for English (`en`), Arabic (`ar` with automatic RTL layout direction), and French (`fr`).
- **Recipe Engine Foundation:** UI-independent `ApkAnalyzer`, `CompatibilityChecker`, `PatchEngine`, `RecipeSchemaValidator`, and clearly flagged `MockPatchEngine` across all 7 canonical stages.

### Backend API (`backend/`)
- Hosted on Vercel using Next.js App Router + TypeScript + Zod strict schema validation.
- Endpoints for catalog discovery, modification details, checksummed recipe downloads, package compatibility checks, and update polling.
- **Privacy Guarantee:** Original APK binaries are never uploaded or accepted by the backend.

---

## Setup, Build & Testing

### 1. Android Application (`android/`)

**Prerequisites:**
- JDK 17 or JDK 21 (recommended: OpenJDK 21)
- Android SDK Platform 35 & Build-Tools 35.0.0

**Local Configuration:**
```bash
cd android
cp local.properties.example local.properties
# Edit local.properties and set sdk.dir to your Android SDK location
```

**Run Unit & Integration Tests:**
```bash
./gradlew testDebugUnitTest
```

**Build Debug APK:**
```bash
./gradlew assembleDebug
```
The compiled APK is produced at:
`android/app/build/outputs/apk/debug/app-debug.apk`

**Install on a Connected Device (`adb`):**
```bash
adb install -r android/app/build/outputs/apk/debug/app-debug.apk
```

### 2. Backend API (`backend/`)

**Prerequisites:**
- Node.js 20+ (tested on Node 24)

**Local Development & Verification:**
```bash
cd backend
cp .env.example .env.local
npm install
npm run typecheck
npm test
npm run build
npm run dev
```

**Vercel Production Deployment:**
1. Link project via `vercel link --project apk-modifier-api`
2. Configure environment variables (`CATALOG_VERSION`, `MIN_ANDROID_APP_VERSION_CODE`, `LATEST_ANDROID_APP_VERSION_CODE`, `LATEST_ANDROID_APP_VERSION_NAME`, `RECIPE_INTEGRITY_HMAC_SECRET`) in Vercel Project Settings (never commit secrets or embed them in Android).
3. Deploy with `vercel deploy --prod`.

---

## Documentation

- [Architecture Guide](docs/ARCHITECTURE.md)
- [Backend REST API Specification](docs/API_SPEC.md)
- [Recipe Engine Schema](docs/RECIPE_SCHEMA.md)
