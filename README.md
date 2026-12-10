# APK Modifier

**APK Modifier** is a modular Android developer tool and backend catalog platform built to automate Android APK customizations through validated, declarative modification recipes.

> **Project Phase Notice (Phase 2 — On-Device Binary Patch Engine):**
> This repository delivers the complete Android application with an audited, strictly schema-validated **Real On-Device Binary APK Patching & Signing Engine** (`RealPatchEngine`, `ARSCLib`, AOSP `smali`/`dexlib2`, AOSP `apksig` V1/V2/V3, and BouncyCastle local RSA-2048 workbench signing), alongside a live Vercel TypeScript REST API (`v2.0.0`) housing all 16 declarative recipes (covering all 12 `App Web Vortex` tutorials plus core Android workbench customizations).
>
> Security boundary: `RealPatchEngine` strictly forbids arbitrary remote code, scripts, or DEX blobs; `DEX_INJECT` accepts only audited local templates compiled from source (`STARTUP_TOAST`, `VPN_GUARD_PROVIDER`, `ENV_HARDENING_PROVIDER`), original APKs never leave the device, and no payment/auth/DRM bypasses are included. (`MockPatchEngine` remains available for offline preview/test verification.)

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

## Key Features Implemented (Phase 2)

### Android Application (`android/`)
- **7 Complete Screens:** Home, Modification Library, Modification Details (with interactive parameter editors for text, hex colors + swatches, booleans, options, and SAF image pickers), APK Analysis, 7-Stage Processing Pipeline, Results & History (with real signed APK export/share/install handoff), and Settings.
- **Audited Binary Patch Engine (`engine/impl/patcher/`):**
  - **Binary XML & Manifest Editing (`BinaryXmlEditor`):** Modifies binary `AndroidManifest.xml` and `res/**/*.xml` layouts (`XML_EDIT`, `XML_INSERT`, `MANIFEST_EDIT`, `MANIFEST_ADD_COMPONENT`) using `ARSCLib`.
  - **ARSC Resources & Image Assets (`BinaryResourceEditor`):** Updates/inserts `resources.arsc` (`color`, `string`, `integer`, `id`, `drawable`) entries, injects SAF-imported user PNGs or pure-JVM generated icons/watermarks, and performs safe resource identifier obfuscation (`RESOURCE_OBFUSCATE`).
  - **Audited Smali/DEX Injection (`DexPatchEngine`):** Uses AOSP `smali` + `dexlib2` to compile audited local DEX templates (`STARTUP_TOAST`, `VPN_GUARD_PROVIDER`, `ENV_HARDENING_PROVIDER`) and inject lifecycle hooks without external `.dex`/`.so` blobs.
  - **Local Keystore & V1/V2/V3 Signing (`ApkSigningService`):** Generates and stores an isolated local PKCS12 RSA-2048 certificate via BouncyCastle, aligns `resources.arsc` uncompressed (`ZipEntry.STORED` for Android 11+), signs with AOSP `apksig` (`v1` + `v2` + `v3`), and verifies signature integrity before export.
- **Dark-First Developer Aesthetic:** Custom Obsidian Workbench Material 3 palette with Light and System theme support, responsive phone/tablet layouts (`NavigationBar` + `NavigationRail`), and monospace technical typography.
- **Local APK Selection & Analysis:** Storage Access Framework (`OpenDocument`) import into isolated app storage, `PackageManager` + ZIP archive inspection (package name, label, version name/code, file size, `minSdk` / `targetSdk`, certificate SHA-256 & signing scheme, DEX count, native ABIs, and SHA-256 digest).
- **Online & Offline Architecture:** Room database (`recent_apks`, `cached_modifications`, `processing_history`), DataStore Preferences, WorkManager background sync & cleanup, and offline recipe package downloads verified with SHA-256 and strict schema validation.
- **Multilingual & Full RTL Support:** Complete string externalization for English (`en`), Arabic (`ar` with automatic RTL layout direction), and French (`fr`).

### Backend API (`backend/`)
- Hosted on Vercel using Next.js App Router + TypeScript + Zod strict schema validation (`API v2.0.0`, Catalog `2026.12.2`).
- Manages 16 validated declarative recipes (all 12 `App Web Vortex` tutorials plus 4 core workbench recipes) with interactive parameter definitions (`parameters`), compatibility rules, checksummed recipe downloads, and update polling.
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
