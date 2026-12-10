import { NextRequest } from "next/server";
import { getRecipeById } from "@/data/catalog";
import { jsonError, jsonSuccess } from "@/lib/response";

export async function GET(
  _request: NextRequest,
  context: { params: Promise<{ id: string }> }
) {
  const { id } = await context.params;
  const recipe = getRecipeById(id);

  if (!recipe) {
    return jsonError("RECIPE_NOT_FOUND", `No recipe found for modification '${id}'.`, 404);
  }

  return jsonSuccess(recipe);
}
