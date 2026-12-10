import crypto from "node:crypto";
import type { ModificationRecipe } from "./schema";

const FORBIDDEN_PATTERNS = [
  "runtime.getruntime",
  "processbuilder",
  "/system/bin/",
  "/bin/sh",
  "su -c",
  "dexclassloader",
  "billingclient",
  "inapppurchase",
  "play_billing_bypass",
  "drm_bypass",
  "license_bypass",
  "auth_bypass",
  "signature_spoof",
  "<script",
  "javascript:"
];

export function computeRecipeDigest(
  recipe: Omit<ModificationRecipe, "sha256" | "parameters"> & {
    parameters?: ModificationRecipe["parameters"];
  }
): string {
  const canonical = JSON.stringify({
    schemaVersion: recipe.schemaVersion,
    modificationId: recipe.modificationId,
    recipeVersion: recipe.recipeVersion,
    engineMinVersion: recipe.engineMinVersion,
    compatibility: recipe.compatibility,
    operations: recipe.operations,
    parameters: recipe.parameters ?? [],
    requiredDependencies: recipe.requiredDependencies,
    verificationChecks: recipe.verificationChecks
  });
  return crypto.createHash("sha256").update(canonical, "utf8").digest("hex");
}

export function assertRecipeSafe(recipe: ModificationRecipe): void {
  const serialized = JSON.stringify(recipe).toLowerCase();
  for (const pattern of FORBIDDEN_PATTERNS) {
    if (serialized.includes(pattern)) {
      throw new Error(`Security policy violation: forbidden token '${pattern}' in recipe ${recipe.modificationId}`);
    }
  }
}

export function sanitizeSearchParam(input: string | null, maxLen = 100): string {
  if (!input) return "";
  return input
    .replace(/[\u0000-\u001F\u007F]/g, "")
    .trim()
    .slice(0, maxLen);
}
