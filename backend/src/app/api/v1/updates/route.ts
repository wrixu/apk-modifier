import { NextRequest } from "next/server";
import { getAllCatalogMetadata } from "@/data/catalog";
import { getCatalogVersion, jsonSuccess } from "@/lib/response";

export async function GET(request: NextRequest) {
  const sp = request.nextUrl.searchParams;
  const clientAppVersionCode = Number(sp.get("appVersionCode") ?? "1") || 1;
  const clientCatalogVersion = sp.get("catalogVersion") ?? "";

  const currentCatalogVersion = getCatalogVersion();
  const minAppVersionCode = Number(process.env.MIN_ANDROID_APP_VERSION_CODE ?? "1") || 1;
  const latestAppVersionCode = Number(process.env.LATEST_ANDROID_APP_VERSION_CODE ?? "5") || 5;
  const latestAppVersionName = process.env.LATEST_ANDROID_APP_VERSION_NAME ?? "2.3.0";

  const rawDownloadUrl = process.env.LATEST_APK_DOWNLOAD_URL?.trim() ?? "";
  const apkDownloadUrl = rawDownloadUrl.startsWith("https://") ? rawDownloadUrl : null;
  const rawSha = process.env.LATEST_APK_SHA256?.trim().toLowerCase() ?? "";
  const apkSha256 = /^[a-f0-9]{64}$/.test(rawSha) ? rawSha : null;
  const parsedSize = Number(process.env.LATEST_APK_SIZE_BYTES ?? "");
  const apkSizeBytes = Number.isFinite(parsedSize) && parsedSize > 0 ? parsedSize : null;
  const releaseNotes = process.env.LATEST_APK_RELEASE_NOTES?.trim() || null;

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
      latestAppVersionName,
      apkDownloadUrl,
      apkSha256,
      apkSizeBytes,
      releaseNotes
    },
    { cacheControl: "public, s-maxage=60, stale-while-revalidate=120" }
  );
}
