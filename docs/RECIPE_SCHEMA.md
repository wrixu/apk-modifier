# Declarative Recipe Schema Specification (`v1`)

Recipes are strictly declarative JSON documents. They **never** contain shell scripts, native binaries, JavaScript, or arbitrary executable code.

## Supported Operations

| Operation Type | Target Scope | Example Use Case |
| --- | --- | --- |
| `XML_EDIT` | `res/values/*.xml`, `res/xml/*.xml`, `res/layout/*.xml` | Enable dynamic colors, adjust dimension insets, configure network security XML |
| `RESOURCE_REPLACE` | `res/mipmap-*`, `res/drawable*`, `res/font/*` | Replace adaptive launcher icon layers or custom reading fonts |
| `MANIFEST_EDIT` | `AndroidManifest.xml` | Enable `android:supportsRtl="true"`, configure test application label |
| `SMALI_PATCH` | `smali*/**/*.smali` | Declarative exact-match method/const replacement with before/after verification |
| `ASSET_REPLACE` | `assets/**` | Replace bundled JSON/font/style asset with checksummed bundled asset |

## Security Validation Rules

1. Target paths must be relative APK archive paths matching allowed prefixes (`res/`, `assets/`, `smali`, `AndroidManifest.xml`).
2. Path traversal (`..`, `\`, leading `/`, null bytes) is strictly rejected.
3. No operation may target payment, license verification, authentication, signature verification bypass, or DRM subsystems.
4. Recipe payload must match its declared SHA-256 checksum before entering offline storage or the processing pipeline.
