# APK Modifier — Architecture Guide

## 1. System Overview

APK Modifier separates concerns cleanly across three layers:
1. **Android Presentation & Application Layer (`ui/`, `core/`)**: Material 3 Jetpack Compose screens, unidirectional data flow (`StateFlow`), SAF file picking, localized strings + RTL handling.
2. **Data & Offline Synchronization Layer (`data/`)**: Room database for cached catalog metadata, offline recipes, recently analyzed APKs, and processing history; DataStore for user preferences; Retrofit/OkHttp over HTTPS for remote synchronization; WorkManager for background sync and cache cleanup.
3. **Engine Foundation (`engine/`)**: Pure Kotlin/platform-independent interfaces and strict schema models designed so a real Phase 2 binary patching engine can replace `MockPatchEngine` with zero UI rewrites.

## 2. Clean Engine Abstraction (`engine/`)

```text
+--------------------+       +-------------------------+
|   Processing UI    | ----> |   ProcessingRepository  |
+--------------------+       +-------------------------+
                                          |
                     +--------------------+--------------------+
                     v                    v                    v
            +---------------+   +-------------------+   +-------------+
            |  ApkAnalyzer  |   | CompatibilityChk  |   | PatchEngine |
            +---------------+   +-------------------+   +-------------+
                     |                    |                    |
        Phase 1: AndroidApkAnalyzer  DefaultCompatChk   MockPatchEngine (Simulated)
        Phase 2: AndroidApkAnalyzer  DefaultCompatChk   RecipeBinaryPatchEngine (Real)
```

### Key Interfaces
- `ApkAnalyzer`: Reads local `.apk` files without modifying or uploading them. Extracts package name, version name/code, file size, `minSdk` / `targetSdk`, certificate SHA-256 fingerprint, DEX count, native ABI folders, and structural validity.
- `CompatibilityChecker`: Evaluates an `ApkAnalysisResult` against a `ModificationRecipe` or catalog entry (`minSdk`, supported package rules, supported version codes, required archive components like `resources.arsc` or `classes.dex`).
- `PatchEngine`: Streams `ProcessingProgress` across the 7 canonical pipeline stages and returns `PatchExecutionResult` (`Success`, `MockSimulated`, `Failed`, or `Cancelled`).

## 3. Offline-First & Privacy Guarantees

- **Zero APK Uploads**: Only lightweight metadata query parameters (`packageName`, `versionCode`, `minSdk`) may optionally be queried for compatibility checks when online. Binary APKs remain strictly inside app-private isolated workspace directories.
- **Strict Recipe Validation**: Before any downloaded or cached recipe is accepted or previewed, `RecipeSchemaValidator` verifies:
  - Allowed schema version (`1`)
  - Safe target paths (no `..`, no absolute paths, no symlinks)
  - Allowed declarative operation types only (`XML_EDIT`, `RESOURCE_REPLACE`, `SMALI_PATCH`, `MANIFEST_EDIT`, `ASSET_REPLACE`)
  - Absence of forbidden security-bypass targets (billing, auth, DRM, license checks)
  - SHA-256 integrity checksum verification against server manifest
