import { NextRequest } from "next/server";
import { getAllCatalogMetadata } from "@/data/catalog";
import { jsonError, jsonSuccess } from "@/lib/response";
import { CompatibilityQuerySchema } from "@/lib/schema";

function evaluateCompatibility(params: {
  packageName: string;
  versionCode: number | null;
  minSdk: number | null;
}) {
  const catalog = getAllCatalogMetadata();

  const matches = catalog.map((item) => {
    const rules = item.compatibility;
    const packageAllowed =
      rules.targetPackages.includes("*") || rules.targetPackages.includes(params.packageName);

    let versionAllowed = true;
    if (
      params.versionCode !== null &&
      ((rules.minVersionCode !== null && params.versionCode < rules.minVersionCode) ||
        (rules.maxVersionCode !== null && params.versionCode > rules.maxVersionCode))
    ) {
      versionAllowed = false;
    }

    const status =
      packageAllowed && versionAllowed
        ? "compatible"
        : packageAllowed
          ? "incompatible_version"
          : "incompatible_package";

    return {
      modificationId: item.id,
      title: item.title,
      status,
      compatible: packageAllowed && versionAllowed,
      supportedVersionsLabel: rules.supportedVersionsLabel
    };
  });

  return {
    packageName: params.packageName,
    versionCode: params.versionCode,
    minSdk: params.minSdk,
    compatibleCount: matches.filter((m) => m.compatible).length,
    evaluations: matches
  };
}

export async function GET(request: NextRequest) {
  const sp = request.nextUrl.searchParams;
  const rawVersionCode = sp.get("versionCode");
  const rawMinSdk = sp.get("minSdk");

  const parsed = CompatibilityQuerySchema.safeParse({
    packageName: sp.get("packageName") ?? "",
    versionCode: rawVersionCode ? Number(rawVersionCode) : null,
    minSdk: rawMinSdk ? Number(rawMinSdk) : null
  });

  if (!parsed.success) {
    return jsonError("INVALID_COMPATIBILITY_QUERY", parsed.error.issues[0]?.message ?? "Invalid parameters", 400);
  }

  return jsonSuccess(evaluateCompatibility(parsed.data), { cacheControl: "no-store" });
}

export async function POST(request: NextRequest) {
  let body: unknown;
  try {
    body = await request.json();
  } catch {
    return jsonError("INVALID_JSON", "Request body must be valid JSON.", 400);
  }

  const parsed = CompatibilityQuerySchema.safeParse(body);
  if (!parsed.success) {
    return jsonError("INVALID_COMPATIBILITY_BODY", parsed.error.issues[0]?.message ?? "Invalid payload", 400);
  }

  return jsonSuccess(evaluateCompatibility(parsed.data), { cacheControl: "no-store" });
}
