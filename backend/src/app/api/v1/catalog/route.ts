import { NextRequest } from "next/server";
import { filterCatalog } from "@/data/catalog";
import { jsonSuccess } from "@/lib/response";
import { sanitizeSearchParam } from "@/lib/security";

export async function GET(request: NextRequest) {
  const { searchParams } = request.nextUrl;
  const q = sanitizeSearchParam(searchParams.get("q"));
  const category = sanitizeSearchParam(searchParams.get("category"), 40);
  const packageName = sanitizeSearchParam(searchParams.get("packageName"), 180);
  const featuredOnly = searchParams.get("featured") === "true";

  const items = filterCatalog({
    q,
    category,
    packageName,
    featuredOnly
  });

  return jsonSuccess({
    total: items.length,
    items
  });
}
