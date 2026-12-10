import { describe, expect, it } from "vitest";
import { NextRequest } from "next/server";
import { GET as healthGet } from "@/app/api/health/route";
import { GET as catalogGet } from "@/app/api/v1/catalog/route";
import { GET as modificationGet } from "@/app/api/v1/modifications/[id]/route";
import { GET as recipeGet } from "@/app/api/v1/modifications/[id]/recipe/route";
import {
  GET as compatGet,
  POST as compatPost
} from "@/app/api/v1/compatibility/route";
import { GET as updatesGet } from "@/app/api/v1/updates/route";
import { getAllCatalogMetadata, getRecipeById } from "@/data/catalog";
import { ModificationRecipeSchema } from "@/lib/schema";
import { assertRecipeSafe } from "@/lib/security";

describe("APK Modifier Backend API", () => {
  it("exposes healthy status with zero APK upload acceptance", async () => {
    const res = await healthGet();
    expect(res.status).toBe(200);
    const body = await res.json();
    expect(body.success).toBe(true);
    expect(body.data.apkUploadsAccepted).toBe(false);
    expect(body.data.totalModifications).toBeGreaterThanOrEqual(14);
  });

  it("validates every catalog metadata SHA-256 matches its recipe SHA-256", () => {
    const catalog = getAllCatalogMetadata();
    for (const item of catalog) {
      const recipe = getRecipeById(item.id);
      expect(recipe).not.toBeNull();
      expect(recipe?.sha256).toBe(item.recipeSha256);
    }
  });

  it("filters catalog by search query and category", async () => {
    const req = new NextRequest(
      "https://example.com/api/v1/catalog?q=rtl&category=localization"
    );
    const res = await catalogGet(req);
    expect(res.status).toBe(200);
    const body = await res.json();
    expect(body.success).toBe(true);
    expect(body.data.total).toBe(1);
    expect(body.data.items[0].id).toBe("rtl-arabic-layout-enabler");
  });

  it("returns 404 for unknown modification and recipe", async () => {
    const modRes = await modificationGet(
      new NextRequest("https://example.com/api/v1/modifications/unknown-id"),
      { params: Promise.resolve({ id: "unknown-id" }) }
    );
    expect(modRes.status).toBe(404);

    const recRes = await recipeGet(
      new NextRequest("https://example.com/api/v1/modifications/unknown-id/recipe"),
      { params: Promise.resolve({ id: "unknown-id" }) }
    );
    expect(recRes.status).toBe(404);
  });

  it("evaluates package compatibility via GET and POST without APK upload", async () => {
    const getReq = new NextRequest(
      "https://example.com/api/v1/compatibility?packageName=org.fossify.musicplayer&versionCode=120&minSdk=26"
    );
    const getRes = await compatGet(getReq);
    expect(getRes.status).toBe(200);
    const getBody = await getRes.json();
    expect(getBody.data.compatibleCount).toBeGreaterThanOrEqual(7);

    const postReq = new NextRequest("https://example.com/api/v1/compatibility", {
      method: "POST",
      body: JSON.stringify({
        packageName: "com.unrelated.app",
        versionCode: 5,
        minSdk: 26
      })
    });
    const postRes = await compatPost(postReq);
    expect(postRes.status).toBe(200);
    const postBody = await postRes.json();
    const fossifyEval = postBody.data.evaluations.find(
      (e: { modificationId: string }) => e.modificationId === "fossify-music-buffer-tune"
    );
    expect(fossifyEval.compatible).toBe(false);
  });

  it("checks catalog and app update status", async () => {
    const req = new NextRequest(
      "https://example.com/api/v1/updates?appVersionCode=1&catalogVersion=old"
    );
    const res = await updatesGet(req);
    expect(res.status).toBe(200);
    const body = await res.json();
    expect(body.data.catalogUpdateAvailable).toBe(true);
    expect(body.data.forceUpdateRequired).toBe(false);
    expect(body.data).toHaveProperty("apkDownloadUrl");
    expect(body.data).toHaveProperty("apkSha256");
    expect(body.data).toHaveProperty("apkSizeBytes");
    expect(body.data).toHaveProperty("releaseNotes");
  });

  it("rejects path traversal and forbidden bypass recipes in schema security layer", () => {
    const traversal = ModificationRecipeSchema.safeParse({
      schemaVersion: 1,
      modificationId: "bad-recipe",
      recipeVersion: "1.0.0",
      engineMinVersion: 1,
      sha256: "a".repeat(64),
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "Any",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml"]
      },
      operations: [
        {
          type: "XML_EDIT",
          targetPath: "res/../../etc/passwd.xml",
          nodePath: "/a",
          attribute: "x",
          newValue: "1",
          description: "Traversal test"
        }
      ]
    });
    expect(traversal.success).toBe(false);

    const forbidden = ModificationRecipeSchema.parse({
      schemaVersion: 1,
      modificationId: "bad-bypass",
      recipeVersion: "1.0.0",
      engineMinVersion: 1,
      sha256: "b".repeat(64),
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "Any",
        minAndroidSdk: 26,
        requiresResourcesArsc: false,
        requiresDex: true,
        requiredFiles: ["AndroidManifest.xml"]
      },
      operations: [
        {
          type: "SMALI_PATCH",
          targetPath: "smali/com/test/Pay.smali",
          methodSignature: "check()Z",
          findPattern: "BillingClient",
          replaceWith: "const/4 v0, 0x1",
          description: "Bypass check"
        }
      ]
    });
    expect(() => assertRecipeSafe(forbidden)).toThrow();
  });

  it("includes Phase 2 tutorial modifications with interactive parameters and rejects unapproved DEX templates", () => {
    const catalog = getAllCatalogMetadata();
    const ids = new Set(catalog.map((c) => c.id));
    expect(ids.has("startup-toast-banner")).toBe(true);
    expect(ids.has("httpcanary-link-shield")).toBe(true);
    expect(ids.has("vpn-connection-guard")).toBe(true);
    expect(ids.has("exoplayer-10s-seek-controls")).toBe(true);
    expect(ids.has("exoplayer-custom-10s-icons")).toBe(true);
    expect(ids.has("appcreator-js-player-landscape")).toBe(true);
    expect(ids.has("appcreator-loader-accent-color")).toBe(true);
    expect(ids.has("capture-tool-blocker-dialog")).toBe(true);
    expect(ids.has("exoplayer-video-watermark-logo")).toBe(true);
    expect(ids.has("exoplayer-controlbar-logo")).toBe(true);
    expect(ids.has("exoplayer-controlbar-background")).toBe(true);
    expect(ids.has("app-resource-hardening")).toBe(true);

    const toastRecipe = getRecipeById("startup-toast-banner");
    expect(toastRecipe?.parameters.some((p) => p.key === "toast_message")).toBe(true);

    const captureRecipe = getRecipeById("capture-tool-blocker-dialog");
    expect(captureRecipe?.operations.some((op) => op.type === "DEX_INJECT" && op.templateId === "CAPTURE_GUARD_DIALOG")).toBe(true);
    expect(captureRecipe?.operations.filter((op) => op.type === "MANIFEST_ADD_COMPONENT" && op.componentType === "queries-package").length).toBe(8);

    const unapprovedDex = ModificationRecipeSchema.safeParse({
      schemaVersion: 1,
      modificationId: "bad-dex-template",
      recipeVersion: "1.0.0",
      engineMinVersion: 2,
      sha256: "c".repeat(64),
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "Any",
        minAndroidSdk: 26,
        requiresResourcesArsc: false,
        requiresDex: true,
        requiredFiles: ["AndroidManifest.xml", "classes.dex"]
      },
      operations: [
        {
          type: "DEX_INJECT",
          targetPath: "classes.dex",
          templateId: "ARBITRARY_REMOTE_DEX",
          hookTarget: "application",
          description: "Should be rejected by allowlist"
        }
      ]
    });
    expect(unapprovedDex.success).toBe(false);
  });
});
