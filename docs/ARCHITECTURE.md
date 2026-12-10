# APK Modifier — Architecture Guide

## 1. System Overview

APK Modifier uses a modular, clean-architecture layout divided across three layers:

1. **Android Presentation Layer (`ui/`, `core/`)**
   - Jetpack Compose + Material 3 with a custom Obsidian Workbench dark-first theme (`ApkModifierTheme`), plus Light and System modes.
   - Adaptive navigation (`ApkModifierNavHost`) supporting compact phone `NavigationBar` and wide-screen `NavigationRail`.
   - Unidirectional data flow with `ViewModel` + `StateFlow` across all 7 screens: Home, Modification Library, Modification Details, APK Analysis, 7-Stage Processing Pipeline, Results & History, and Settings.
   - Localization managed via `LocaleManager` (`AppCompatDelegate.setApplicationLocales`) and `LayoutDirection` override for English (`en`), Arabic (`ar` full RTL), and French (`fr`).

2. **Data & Offline Synchronization Layer (`data/`)**
   - **Room (`ApkModifierDatabase`)**: Persists `RecentApkEntity`, `CachedModificationEntity`, and `ProcessingHistoryEntity`.
   - **DataStore (`UserPreferencesRepository`)**: Stores theme, language, offline mode override, validated HTTPS API base URL, active APK ID, and sync metadata.
   - **Retrofit + Kotlinx Serialization (`CatalogApiService`, `NetworkClientFactory`)**: Fetches catalog metadata, modification details, checksummed recipes, compatibility hints, and update checks over HTTPS.
   - **WorkManager (`CatalogSyncWorker`, `CacheCleanupWorker`)**: Handles periodic background catalog synchronization and cleanup of temporary processing directories.
   - **SAF & File Safety (`SafeFileHandler`)**: Imports SAF-selected APKs into isolated app-private workspace storage (`filesDir/workspace/imports/`), stores verified recipes in `filesDir/workspace/recipes/`, isolates per-run temporary folders in `filesDir/workspace/processing/`, and exposes export/share artifacts safely via `FileProvider`.

3. **Recipe Engine Foundation (`engine/`)**
   - Completely independent from Compose/UI components so a real binary patching engine can replace `MockPatchEngine` in Phase 2 without UI or repository redesign.

## 2. Engine Foundation Design (`engine/`)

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
        Phase 2: AndroidApkAnalyzer  DefaultCompatChk   BinaryRecipePatchEngine (Future)
```

### Core Contracts
- `ApkAnalyzer` (`AndroidApkAnalyzer` + `ApkArchiveInspector`): Inspects local APK archives without modifying or uploading them. Extracts package name, app label, version name/code, file size, `minSdk` / `targetSdk`, signing scheme (`v1 JAR`, `v2/v3 APK Signature Block`), X.509 certificate SHA-256, DEX count, native ABIs, and file SHA-256.
- `CompatibilityChecker` (`DefaultCompatibilityChecker`): Evaluates an `ApkAnalysisResult` against `CompatibilityRules` (`targetPackages`, `minVersionCode`, `maxVersionCode`, `minAndroidSdk`, `requiresResourcesArsc`, `requiresDex`, `AndroidManifest.xml`).
- `PatchEngine` (`MockPatchEngine` in Phase 1): Streams `ProcessingEvent` progress across all 7 canonical stages (`PREPARING_APK`, `CHECKING_COMPATIBILITY`, `PREPARING_MODIFICATION`, `APPLYING_CHANGES`, `REBUILDING_APK`, `SIGNING_APK`, `VERIFYING_OUTPUT`) and emits `PatchExecutionResult` (`MockSimulated`, `Success`, `Failed`, or `Cancelled`).

## 3. Security & Privacy Guarantees

- **100% Local APK Inspection:** Original APK files remain inside app-private isolated workspace directories and are never uploaded to the backend.
- **Strict Declarative Recipe Validation (`RecipeSchemaValidator`):**
  - Enforces `schemaVersion == 1` and operation count bounds.
  - Rejects path traversal (`..`, `\`, `:`, leading `/`, null bytes) and restricts paths by operation type (`res/`, `assets/`, `smali`, `AndroidManifest.xml`).
  - Rejects dynamic execution patterns (`Runtime.getRuntime`, `ProcessBuilder`, shell invocations, `DexClassLoader`) and prohibited targets (billing, auth, DRM, signature bypasses).
  - Verifies recipe SHA-256 checksums against catalog manifest metadata before offline storage or execution.
