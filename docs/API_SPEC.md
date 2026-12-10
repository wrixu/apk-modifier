# Backend REST API Specification (`/api/v1`)

**Production Base URL:** `https://apk-modifier-api.vercel.app`

All endpoints return a consistent JSON envelope:

```json
{
  "success": true,
  "data": { ... },
  "meta": {
    "apiVersion": "1.0.0",
    "catalogVersion": "2026.12.1",
    "generatedAt": "2026-12-10T15:00:00.000Z"
  },
  "error": null
}
```

## Endpoints

### `GET /api/health`
Health check endpoint reporting service status, active catalog version, total verified recipes, and `apkUploadsAccepted: false`.

### `GET /api/v1/catalog`
Returns the list of available modifications.
- Optional query parameters:
  - `q`: Search keyword (matches title, summary, description, tags, package targets)
  - `category`: Filter by category (`ui_theming`, `localization`, `layout_ux`, `developer_tools`, `utilities`, `performance`)
  - `packageName`: Filter modifications compatible with a specific package name
  - `featured`: `true` to return featured items only

### `GET /api/v1/modifications/:id`
Returns full metadata for a single modification, including supported apps/versions, requirements, warnings, preview visuals, tutorial status, and `recipeSha256`.

### `GET /api/v1/modifications/:id/recipe`
Returns the validated declarative `ModificationRecipe` JSON payload (`schemaVersion: 1`) together with its SHA-256 integrity digest. Used for offline download & caching.

### `GET /api/v1/compatibility` & `POST /api/v1/compatibility`
Evaluates server-known compatibility hints for a given `packageName`, optional `versionCode`, and optional `minSdk` without receiving or storing any APK binary.

### `GET /api/v1/updates`
Returns latest catalog version, minimum/latest Android app version metadata, and updated modification IDs relative to `catalogVersion`.
