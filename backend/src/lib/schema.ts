import { z } from "zod";

export const ModificationCategorySchema = z.enum([
  "ui_theming",
  "localization",
  "layout_ux",
  "developer_tools",
  "utilities",
  "performance"
]);

export type ModificationCategory = z.infer<typeof ModificationCategorySchema>;

export const PreviewCardSpecSchema = z.object({
  title: z.string().min(1),
  subtitle: z.string().min(1),
  beforeLabel: z.string().min(1),
  afterLabel: z.string().min(1),
  accentHex: z.string().regex(/^#[0-9A-Fa-f]{6}$/)
});

export const CompatibilityRulesSchema = z.object({
  targetPackages: z.array(z.string().min(1)).min(1),
  minVersionCode: z.number().int().nonnegative().nullable().optional().default(null),
  maxVersionCode: z.number().int().nonnegative().nullable().optional().default(null),
  supportedVersionsLabel: z.string().min(1),
  minAndroidSdk: z.number().int().min(16).max(36),
  requiresResourcesArsc: z.boolean(),
  requiresDex: z.boolean(),
  requiredFiles: z.array(z.string().min(1))
});

const safeRelativePath = z
  .string()
  .min(1)
  .refine(
    (p) =>
      !p.startsWith("/") &&
      !p.startsWith("\\") &&
      !p.includes("..") &&
      !p.includes("\\") &&
      !p.includes("\u0000") &&
      !p.includes(":"),
    { message: "Unsafe relative archive path" }
  );

export const RecipeOperationSchema = z.discriminatedUnion("type", [
  z.object({
    type: z.literal("XML_EDIT"),
    targetPath: safeRelativePath.refine(
      (p) => p.startsWith("res/") && p.endsWith(".xml"),
      "XML_EDIT targetPath must be inside res/*.xml"
    ),
    nodePath: z.string().min(1),
    attribute: z.string().min(1),
    newValue: z.string(),
    description: z.string().min(1)
  }),
  z.object({
    type: z.literal("RESOURCE_REPLACE"),
    targetPath: safeRelativePath.refine(
      (p) => p.startsWith("res/"),
      "RESOURCE_REPLACE targetPath must be inside res/"
    ),
    resourceType: z.string().min(1),
    resourceKey: z.string().min(1),
    payloadPreview: z.string().min(1),
    description: z.string().min(1)
  }),
  z.object({
    type: z.literal("MANIFEST_EDIT"),
    targetPath: z.literal("AndroidManifest.xml"),
    elementTag: z.string().min(1),
    attribute: z.string().min(1),
    value: z.string().min(1),
    description: z.string().min(1)
  }),
  z.object({
    type: z.literal("SMALI_PATCH"),
    targetPath: safeRelativePath.refine(
      (p) => p.startsWith("smali") && p.endsWith(".smali"),
      "SMALI_PATCH targetPath must start with smali and end with .smali"
    ),
    methodSignature: z.string().min(1),
    findPattern: z.string().min(1),
    replaceWith: z.string().min(1),
    description: z.string().min(1)
  }),
  z.object({
    type: z.literal("ASSET_REPLACE"),
    targetPath: safeRelativePath.refine(
      (p) => p.startsWith("assets/"),
      "ASSET_REPLACE targetPath must start with assets/"
    ),
    expectedAssetSha256: z.string().regex(/^[a-fA-F0-9]{64}$/),
    mimeType: z.string().min(1),
    description: z.string().min(1)
  })
]);

export type RecipeOperation = z.infer<typeof RecipeOperationSchema>;

export const ModificationMetadataSchema = z.object({
  id: z.string().regex(/^[a-z0-9][a-z0-9-]{1,62}[a-z0-9]$/),
  slug: z.string().min(1),
  title: z.string().min(1),
  summary: z.string().min(1),
  description: z.string().min(1),
  category: ModificationCategorySchema,
  version: z.string().min(1),
  author: z.string().min(1),
  isFeatured: z.boolean(),
  tags: z.array(z.string().min(1)),
  compatibility: CompatibilityRulesSchema,
  dependencies: z.array(z.string()),
  expectedChanges: z.array(z.string().min(1)),
  warnings: z.array(z.string()),
  limitations: z.array(z.string()),
  tutorialUrl: z.string().url().nullable().optional().default(null),
  tutorialStatus: z.enum(["PENDING_PHASE_2", "AVAILABLE"]).default("PENDING_PHASE_2"),
  previewScreenshots: z.array(PreviewCardSpecSchema).default([]),
  recipeSha256: z.string().regex(/^[a-f0-9]{64}$/),
  updatedAt: z.string().min(1)
});

export type ModificationMetadata = z.infer<typeof ModificationMetadataSchema>;

export const ModificationRecipeSchema = z.object({
  schemaVersion: z.literal(1),
  modificationId: z.string().regex(/^[a-z0-9][a-z0-9-]{1,62}[a-z0-9]$/),
  recipeVersion: z.string().min(1),
  engineMinVersion: z.number().int().min(1).max(1),
  sha256: z.string().regex(/^[a-f0-9]{64}$/),
  compatibility: CompatibilityRulesSchema,
  operations: z.array(RecipeOperationSchema).min(1).max(50),
  requiredDependencies: z.array(z.string()).default([]),
  verificationChecks: z.array(z.string()).default([])
});

export type ModificationRecipe = z.infer<typeof ModificationRecipeSchema>;

export const CompatibilityQuerySchema = z.object({
  packageName: z.string().trim().min(1).max(200),
  versionCode: z.number().int().nonnegative().nullable().optional().default(null),
  minSdk: z.number().int().min(1).max(40).nullable().optional().default(null)
});
