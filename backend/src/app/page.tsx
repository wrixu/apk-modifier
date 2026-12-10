import { getAllCatalogMetadata } from "@/data/catalog";
import { getCatalogVersion } from "@/lib/response";

export default function HomePage() {
  const catalog = getAllCatalogMetadata();
  const catalogVersion = getCatalogVersion();

  return (
    <main
      style={{
        minHeight: "100vh",
        backgroundColor: "#0B0F14",
        color: "#F1F5F9",
        fontFamily: "system-ui, -apple-system, sans-serif",
        padding: "48px 24px"
      }}
    >
      <div style={{ maxWidth: 880, margin: "0 auto" }}>
        <div
          style={{
            display: "inline-block",
            padding: "4px 12px",
            borderRadius: 999,
            border: "1px solid #243042",
            backgroundColor: "#121821",
            color: "#38BDF8",
            fontSize: 13,
            marginBottom: 16
          }}
        >
          API v1.0.0 • Catalog {catalogVersion}
        </div>
        <h1 style={{ fontSize: 36, margin: "0 0 12px" }}>APK Modifier Backend API</h1>
        <p style={{ color: "#94A3B8", fontSize: 16, lineHeight: 1.6 }}>
          Privacy-first recipe catalog, compatibility metadata, and versioning REST API for the APK Modifier Android
          application. Original APK files are analyzed locally on device and are never uploaded here.
        </p>

        <section
          style={{
            marginTop: 32,
            padding: 24,
            borderRadius: 14,
            backgroundColor: "#121821",
            border: "1px solid #243042"
          }}
        >
          <h2 style={{ marginTop: 0, fontSize: 20 }}>Available Endpoints ({catalog.length} verified recipes)</h2>
          <ul style={{ lineHeight: 2, color: "#CBD5E1", paddingLeft: 20 }}>
            <li>
              <code>GET /api/health</code> — Service status &amp; catalog version
            </li>
            <li>
              <code>GET /api/v1/catalog</code> — Search &amp; filter modification metadata
            </li>
            <li>
              <code>GET /api/v1/modifications/:id</code> — Detailed modification metadata
            </li>
            <li>
              <code>GET /api/v1/modifications/:id/recipe</code> — Validated declarative recipe JSON + SHA-256 digest
            </li>
            <li>
              <code>GET | POST /api/v1/compatibility</code> — Check compatibility by packageName / versionCode / minSdk
            </li>
            <li>
              <code>GET /api/v1/updates</code> — Catalog &amp; Android app update check
            </li>
          </ul>
        </section>
      </div>
    </main>
  );
}
