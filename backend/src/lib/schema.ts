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

export const ParameterInputTypeSchema = z.enum([
  "text",
  "color_hex",
  "image_asset",
  "boolean",
  "select"
]);

export const RecipeParameterSpecSchema = z.object({
  key: z.string().regex(/^[a-z][a-z0-9_]{1,40}$/),
  label: z.string().min(1),
  type: ParameterInputTypeSchema,
  defaultValue: z.string(),
  helperText: z.string().nullable().optional().default(null),
  required: z.boolean().optional().default(true),
  options: z.array(z.string().min(1)).optional().default([])
});

export type RecipeParameterSpec = z.infer<typeof RecipeParameterSpecSchema>;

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

export const DexTemplateIdSchema = z.enum([
  "STARTUP_TOAST",
  "VPN_GUARD_PROVIDER",
  "ENV_HARDENING_PROVIDER",
  "CAPTURE_GUARD_DIALOG"
]);

export const ManifestComponentTypeSchema = z.enum([
  "provider",
  "uses-permission",
  "queries-package"
]);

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
    type: z.literal("XML_INSERT"),
    targetPath: safeRelativePath.refine(
      (p) => p.startsWith("res/") && p.endsWith(".xml"),
      "XML_INSERT targetPath must be inside res/*.xml"
    ),
    parentPath: z.string().min(1),
    afterId: z.string().nullable().optional().default(null),
    xmlSnippet: z.string().min(1).max(4096),
    ensureResourceIds: z.array(z.string().min(1)).optional().default([]),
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
    type: z.literal("RESOURCE_OBFUSCATE"),
    targetPath: z.literal("resources.arsc"),
    prefix: z.string().regex(/^[a-zA-Z_][a-zA-Z0-9_]{0,15}$/).default("am_"),
    renameFiles: z.boolean().optional().default(false),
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
    type: z.literal("MANIFEST_ADD_COMPONENT"),
    targetPath: z.literal("AndroidManifest.xml"),
    componentType: ManifestComponentTypeSchema,
    componentName: z.string().min(1).max(200),
    authorities: z.string().nullable().optional().default(null),
    exported: z.boolean().optional().default(false),
    initOrder: z.number().int().min(0).max(20000000).nullable().optional().default(null),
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
    type: z.literal("DEX_INJECT"),
    targetPath: z.string().regex(/^classes[0-9]*\.dex$/),
    templateId: DexTemplateIdSchema,
    hookTarget: z.string().min(1),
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
  tutorialStatus: z.enum(["PENDING_PHASE_2", "AVAILABLE"]).default("AVAILABLE"),
  previewScreenshots: z.array(PreviewCardSpecSchema).default([]),
  parameters: z.array(RecipeParameterSpecSchema).default([]),
  recipeSha256: z.string().regex(/^[a-f0-9]{64}$/),
  updatedAt: z.string().min(1)
});

export type ModificationMetadata = z.infer<typeof ModificationMetadataSchema>;

export const ModificationRecipeSchema = z.object({
  schemaVersion: z.number().int().min(1).max(2),
  modificationId: z.string().regex(/^[a-z0-9][a-z0-9-]{1,62}[a-z0-9]$/),
  recipeVersion: z.string().min(1),
  engineMinVersion: z.number().int().min(1).max(2),
  sha256: z.string().regex(/^[a-f0-9]{64}$/),
  compatibility: CompatibilityRulesSchema,
  operations: z.array(RecipeOperationSchema).min(1).max(50),
  parameters: z.array(RecipeParameterSpecSchema).default([]),
  requiredDependencies: z.array(z.string()).default([]),
  verificationChecks: z.array(z.string()).default([])
});

export type ModificationRecipe = z.infer<typeof ModificationRecipeSchema>;

export const CompatibilityQuerySchema = z.object({
  packageName: z.string().trim().min(1).max(200),
  versionCode: z.number().int().nonnegative().nullable().optional().default(null),
  minSdk: z.number().int().min(1).max(40).nullable().optional().default(null)
});
