# Backend REST API Specification (`/api/v1`)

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
Health check endpoint reporting service status, catalog version, and uptime.

### `GET /api/v1/catalog`
Returns the list of available modifications.
- Optional query parameters:
  - `q`: Search keyword (matches title, summary, tags, package targets)
  - `category`: Filter by category slug/name
  - `packageName`: Prioritize/filter modifications relevant to a package name
  - `featured`: `true` to return featured items only

### `GET /api/v1/modifications/:id`
Returns full metadata for a single modification, including supported apps/versions, requirements, warnings, preview visuals, tutorial reference status, and recipe SHA-256 checksum.

### `GET /api/v1/modifications/:id/recipe`
Returns the validated declarative `ModificationRecipe` JSON payload together with its SHA-256 integrity digest. Used for offline download & caching.

### `GET /api/v1/compatibility` & `POST /api/v1/compatibility`
Evaluates server-known compatibility hints for a given `packageName`, `versionCode`, and `minSdk` without receiving or storing any APK binary.

### `GET /api/v1/updates`
Returns latest catalog version, minimum recommended Android app version, and list of modified recipe IDs since `catalogVersion`.
