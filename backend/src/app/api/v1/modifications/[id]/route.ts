import { NextRequest } from "next/server";
import { getModificationById } from "@/data/catalog";
import { jsonError, jsonSuccess } from "@/lib/response";

export async function GET(
  _request: NextRequest,
  context: { params: Promise<{ id: string }> }
) {
  const { id } = await context.params;
  const item = getModificationById(id);

  if (!item) {
    return jsonError("MODIFICATION_NOT_FOUND", `No modification found with id '${id}'.`, 404);
  }

  return jsonSuccess(item);
}
