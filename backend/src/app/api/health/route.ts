import { getAllCatalogMetadata } from "@/data/catalog";
import { getCatalogVersion, jsonSuccess } from "@/lib/response";

export async function GET() {
  return jsonSuccess(
    {
      status: "ok",
      service: "apk-modifier-api",
      catalogVersion: getCatalogVersion(),
      totalModifications: getAllCatalogMetadata().length,
      apkUploadsAccepted: false
    },
    { cacheControl: "no-store" }
  );
}
