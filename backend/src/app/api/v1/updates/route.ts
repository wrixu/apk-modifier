import { NextRequest } from "next/server";
import { getAllCatalogMetadata } from "@/data/catalog";
import { getCatalogVersion, jsonSuccess } from "@/lib/response";

export async function GET(request: NextRequest) {
  const sp = request.nextUrl.searchParams;
  const clientAppVersionCode = Number(sp.get("appVersionCode") ?? "1") || 1;
  const clientCatalogVersion = sp.get("catalogVersion") ?? "";

  const currentCatalogVersion = getCatalogVersion();
  const minAppVersionCode = Number(process.env.MIN_ANDROID_APP_VERSION_CODE ?? "1") || 1;
  const latestAppVersionCode = Number(process.env.LATEST_ANDROID_APP_VERSION_CODE ?? "1") || 1;
  const latestAppVersionName = process.env.LATEST_ANDROID_APP_VERSION_NAME ?? "1.0.0-foundation";

  const catalog = getAllCatalogMetadata();

  return jsonSuccess(
    {
      catalogUpdateAvailable: clientCatalogVersion !== currentCatalogVersion,
      latestCatalogVersion: currentCatalogVersion,
      totalRecipes: catalog.length,
      updatedModificationIds: catalog.map((item) => item.id),
      appUpdateAvailable: latestAppVersionCode > clientAppVersionCode,
      forceUpdateRequired: clientAppVersionCode < minAppVersionCode,
      latestAppVersionCode,
      latestAppVersionName
    },
    { cacheControl: "public, s-maxage=60, stale-while-revalidate=120" }
  );
}
