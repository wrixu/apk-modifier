# APK Modifier

**APK Modifier** is a modular Android developer tool and backend catalog platform built to automate legitimate Android APK customizations through validated, declarative modification recipes.

> **Project Phase Notice (Phase 1 — Foundation):**
> This repository implements the full Android application architecture, dark-first Material 3 UI, Storage Access Framework (SAF) APK selection, local APK metadata analysis, Room/DataStore offline caching, multilingual localization (English, Arabic RTL, French), Vercel TypeScript REST API, and the modular **Recipe Engine Foundation**.
>
> The binary APK patching engine (XML/Smali/Manifest/Asset rewriting and re-signing) is intentionally **not** implemented in Phase 1 and uses a clearly labeled `MockPatchEngine` preview provider. No APK file is falsely reported as patched.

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

## Core Architecture

- **Android Stack:** Kotlin, Jetpack Compose, Material 3, MVVM / Clean Architecture, Navigation Compose, Coroutines & Flow, Room, DataStore Preferences, WorkManager, Retrofit + OkHttp + Kotlinx Serialization, Android Storage Access Framework (SAF).
- **Backend Stack:** TypeScript, Next.js App Router API routes, Zod strict schema validation, Vercel deployment.
- **Localization:** English (`en`), Arabic (`ar` with full RTL layout), French (`fr`).
- **Security & Privacy:**
  - All APK inspection occurs **100% locally** on the user's device; original APK files are never uploaded to the backend.
  - Strict declarative Recipe Schema validation rejects arbitrary shell commands, dynamic script execution, path traversal, and unauthorized bypass targets (billing, auth, DRM).
  - Isolated temporary workspaces with deterministic cleanup (`CacheCleanupWorker`).

---

## Quick Start

### 1. Android Application (`android/`)

**Prerequisites:**
- JDK 17 or JDK 21 (recommended: OpenJDK 21)
- Android SDK Platform 35 & Build-Tools 35.0.0

**Build & Test:**
```bash
cd android
cp local.properties.example local.properties
# Edit local.properties with your sdk.dir path

./gradlew testDebugUnitTest
./gradlew assembleDebug
```

Debug APK output path:
`android/app/build/outputs/apk/debug/app-debug.apk`

### 2. Backend API (`backend/`)

**Prerequisites:**
- Node.js 20+

**Local Development & Test:**
```bash
cd backend
cp .env.example .env.local
npm install
npm test
npm run dev
```

---

## Documentation

- [Architecture Guide](docs/ARCHITECTURE.md)
- [Backend REST API Specification](docs/API_SPEC.md)
- [Recipe Engine Schema](docs/RECIPE_SCHEMA.md)
