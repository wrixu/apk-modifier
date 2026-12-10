import {
  type ModificationMetadata,
  ModificationMetadataSchema,
  type ModificationRecipe,
  ModificationRecipeSchema
} from "@/lib/schema";
import { assertRecipeSafe, computeRecipeDigest } from "@/lib/security";

interface CatalogEntry {
  metadata: ModificationMetadata;
  recipe: ModificationRecipe;
}

function defineEntry(
  rawMeta: Omit<ModificationMetadata, "recipeSha256">,
  rawRecipe: Omit<ModificationRecipe, "sha256">
): CatalogEntry {
  const sha256 = computeRecipeDigest(rawRecipe);
  const recipe = ModificationRecipeSchema.parse({ ...rawRecipe, sha256 });
  assertRecipeSafe(recipe);
  const metadata = ModificationMetadataSchema.parse({
    ...rawMeta,
    recipeSha256: sha256
  });
  return { metadata, recipe };
}

const ENTRIES: CatalogEntry[] = [
  defineEntry(
    {
      id: "rtl-arabic-layout-enabler",
      slug: "rtl-arabic-layout-enabler",
      title: "Full RTL & Arabic Layout Support",
      summary: "Enables right-to-left layout mirroring in AndroidManifest.xml and aligns start/end resource attributes.",
      description:
        "Adds android:supportsRtl=\"true\" inside AndroidManifest.xml and patches legacy left/right padding attributes to start/end equivalents so Arabic, Hebrew, and Urdu interfaces render symmetrically.",
      category: "localization",
      version: "1.2.0",
      author: "APK Modifier Core",
      isFeatured: true,
      tags: ["rtl", "arabic", "localization", "manifest", "xml"],
      compatibility: {
        targetPackages: ["*"],
        minVersionCode: null,
        maxVersionCode: null,
        supportedVersionsLabel: "Any Android app (API 26+)",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc"]
      },
      dependencies: ["AndroidManifest.xml", "Compiled resources.arsc"],
      expectedChanges: [
        "Sets android:supportsRtl=\"true\" on <application> in AndroidManifest.xml",
        "Updates res/values/styles.xml layoutDirection attribute to locale",
        "Preserves original package signature placeholder until Phase 2 re-signing"
      ],
      warnings: [
        "Some custom Canvas views may still draw text left-to-right regardless of manifest flags.",
        "Re-signing changes the app certificate; uninstall previous build before installing Phase 2 output."
      ],
      limitations: [
        "Phase 1 executes dry-run schema validation only without modifying the APK binary."
      ],
      tutorialUrl: null,
      tutorialStatus: "PENDING_PHASE_2",
      previewScreenshots: [
        {
          title: "Manifest RTL Flag",
          subtitle: "Application layout direction awareness",
          beforeLabel: "supportsRtl=false",
          afterLabel: "supportsRtl=true",
          accentHex: "#34D399"
        },
        {
          title: "Symmetrical Spacing",
          subtitle: "Padding & gravity mirroring",
          beforeLabel: "paddingLeft fixed",
          afterLabel: "paddingStart locale",
          accentHex: "#38BDF8"
        }
      ],
      updatedAt: "2026-12-08T10:00:00Z"
    },
    {
      schemaVersion: 1,
      modificationId: "rtl-arabic-layout-enabler",
      recipeVersion: "1.2.0",
      engineMinVersion: 1,
      compatibility: {
        targetPackages: ["*"],
        minVersionCode: null,
        maxVersionCode: null,
        supportedVersionsLabel: "Any Android app (API 26+)",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc"]
      },
      operations: [
        {
          type: "MANIFEST_EDIT",
          targetPath: "AndroidManifest.xml",
          elementTag: "application",
          attribute: "android:supportsRtl",
          value: "true",
          description: "Enable system RTL layout mirroring on the application node."
        },
        {
          type: "XML_EDIT",
          targetPath: "res/values/styles.xml",
          nodePath: "/resources/style[@name='AppTheme']",
          attribute: "android:layoutDirection",
          newValue: "locale",
          description: "Instruct root theme style to inherit active device locale direction."
        }
      ],
      requiredDependencies: ["AAPT2 Resource Table", "Binary XML Manifest Editor"],
      verificationChecks: [
        "Verify AndroidManifest.xml parses cleanly after binary XML rewrite",
        "Verify resources.arsc table integrity checksum"
      ]
    }
  ),
  defineEntry(
    {
      id: "material-you-dark-theme",
      slug: "material-you-dark-theme",
      title: "AMOLED Obsidian Dark Theme",
      summary: "Converts standard gray dark surfaces into high-contrast OLED charcoal colors across values-night.",
      description:
        "Refines res/values-night/colors.xml background and surface tokens to pure obsidian tones while preserving readable foreground contrast ratios.",
      category: "ui_theming",
      version: "1.0.4",
      author: "APK Modifier Core",
      isFeatured: true,
      tags: ["dark-mode", "amoled", "colors", "material3", "theming"],
      compatibility: {
        targetPackages: ["*"],
        minVersionCode: null,
        maxVersionCode: null,
        supportedVersionsLabel: "Apps with compiled resources.arsc (API 26+)",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc"]
      },
      dependencies: ["resources.arsc", "res/values-night/colors.xml"],
      expectedChanges: [
        "Overrides windowBackground and surface color resources in night qualifier",
        "Adjusts statusBarColor and navigationBarColor to match deep obsidian background"
      ],
      warnings: [
        "Apps with hardcoded Compose colors inside DEX bytecode will retain those colors until targeted Smali/Compose edits are added."
      ],
      limitations: [
        "Applies to XML resource-driven Material views.",
        "Phase 1 preview mode simulates changes only."
      ],
      tutorialUrl: null,
      tutorialStatus: "PENDING_PHASE_2",
      previewScreenshots: [
        {
          title: "Surface Palette",
          subtitle: "Night resource color tokens",
          beforeLabel: "#1E1E1E Grey",
          afterLabel: "#080B0F Obsidian",
          accentHex: "#38BDF8"
        }
      ],
      updatedAt: "2026-12-07T14:30:00Z"
    },
    {
      schemaVersion: 1,
      modificationId: "material-you-dark-theme",
      recipeVersion: "1.0.4",
      engineMinVersion: 1,
      compatibility: {
        targetPackages: ["*"],
        minVersionCode: null,
        maxVersionCode: null,
        supportedVersionsLabel: "Apps with compiled resources.arsc (API 26+)",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc"]
      },
      operations: [
        {
          type: "XML_EDIT",
          targetPath: "res/values-night/colors.xml",
          nodePath: "/resources/color[@name='colorBackground']",
          attribute: "text",
          newValue: "#080B0F",
          description: "Replace night background color token with pure obsidian."
        },
        {
          type: "XML_EDIT",
          targetPath: "res/values-night/colors.xml",
          nodePath: "/resources/color[@name='colorSurface']",
          attribute: "text",
          newValue: "#11161D",
          description: "Replace elevated surface token with slate charcoal."
        }
      ],
      requiredDependencies: ["ARSC Resource Compiler"],
      verificationChecks: ["Confirm valid hex color tokens in resources.arsc"]
    }
  ),
  defineEntry(
    {
      id: "edge-to-edge-nav-insets",
      slug: "edge-to-edge-nav-insets",
      title: "Transparent Gesture Bar & Edge-to-Edge",
      summary: "Updates window navigation bar flags for modern gesture navigation transparency on Android 10–15.",
      description:
        "Modifies styles.xml window attributes to remove opaque navigation bar scrims and enable clean edge-to-edge window rendering.",
      category: "layout_ux",
      version: "1.1.0",
      author: "APK Modifier Core",
      isFeatured: true,
      tags: ["edge-to-edge", "navigation-bar", "styles", "android-15"],
      compatibility: {
        targetPackages: ["*"],
        minVersionCode: null,
        maxVersionCode: null,
        supportedVersionsLabel: "Android 10+ target apps",
        minAndroidSdk: 29,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc"]
      },
      dependencies: ["resources.arsc", "res/values/styles.xml"],
      expectedChanges: [
        "Sets android:navigationBarColor to @android:color/transparent",
        "Sets android:enforceNavigationBarContrast to false in v29+ styles"
      ],
      warnings: [
        "May overlap bottom buttons on apps that do not consume WindowInsets padding."
      ],
      limitations: [
        "Works best on apps targeting SDK 29 or newer."
      ],
      tutorialUrl: null,
      tutorialStatus: "PENDING_PHASE_2",
      previewScreenshots: [
        {
          title: "Navigation Bar",
          subtitle: "System gesture pill overlay",
          beforeLabel: "Opaque Black Bar",
          afterLabel: "Transparent Edge-to-Edge",
          accentHex: "#A78BFA"
        }
      ],
      updatedAt: "2026-12-06T18:00:00Z"
    },
    {
      schemaVersion: 1,
      modificationId: "edge-to-edge-nav-insets",
      recipeVersion: "1.1.0",
      engineMinVersion: 1,
      compatibility: {
        targetPackages: ["*"],
        minVersionCode: null,
        maxVersionCode: null,
        supportedVersionsLabel: "Android 10+ target apps",
        minAndroidSdk: 29,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc"]
      },
      operations: [
        {
          type: "XML_EDIT",
          targetPath: "res/values/styles.xml",
          nodePath: "/resources/style[@name='AppTheme']/item[@name='android:navigationBarColor']",
          attribute: "text",
          newValue: "@android:color/transparent",
          description: "Set transparent navigation bar color in base theme."
        },
        {
          type: "XML_EDIT",
          targetPath: "res/values-v29/styles.xml",
          nodePath: "/resources/style[@name='AppTheme']/item[@name='android:enforceNavigationBarContrast']",
          attribute: "text",
          newValue: "false",
          description: "Disable automatic translucent contrast scrim on API 29+."
        }
      ],
      requiredDependencies: ["ARSC Resource Compiler"],
      verificationChecks: ["Validate XML style hierarchy attributes"]
    }
  ),
  defineEntry(
    {
      id: "dev-network-security-user-ca",
      slug: "dev-network-security-user-ca",
      title: "Developer Debug Proxy User-CA Trust",
      summary: "Configures network_security_config.xml to trust user-installed debugging certificates on personal test builds.",
      description:
        "Intended strictly for inspecting your own development or QA builds with tools like mitmproxy or HTTP Toolkit without modifying source code.",
      category: "developer_tools",
      version: "1.0.2",
      author: "APK Modifier DevSec",
      isFeatured: false,
      tags: ["network-security", "qa", "debugging", "http-proxy"],
      compatibility: {
        targetPackages: ["*"],
        minVersionCode: null,
        maxVersionCode: null,
        supportedVersionsLabel: "User-owned QA/Debug APKs (API 26+)",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc"]
      },
      dependencies: ["AndroidManifest.xml", "res/xml/network_security_config.xml"],
      expectedChanges: [
        "Links android:networkSecurityConfig=\"@xml/network_security_config\" in AndroidManifest.xml",
        "Adds <certificates src=\"user\" /> under <base-config> for QA inspection"
      ],
      warnings: [
        "Only use on your own test/development builds. Do not distribute debuggable configs publicly.",
        "Apps implementing custom OkHttp CertificatePinner in bytecode require separate developer instrumentation."
      ],
      limitations: [
        "Does not bypass custom TLS pinning inside native C++ libraries."
      ],
      tutorialUrl: null,
      tutorialStatus: "PENDING_PHASE_2",
      previewScreenshots: [
        {
          title: "Network Trust Store",
          subtitle: "QA Proxy Debugging",
          beforeLabel: "System CAs only",
          afterLabel: "System + User QA CA",
          accentHex: "#FBBF24"
        }
      ],
      updatedAt: "2026-12-05T09:15:00Z"
    },
    {
      schemaVersion: 1,
      modificationId: "dev-network-security-user-ca",
      recipeVersion: "1.0.2",
      engineMinVersion: 1,
      compatibility: {
        targetPackages: ["*"],
        minVersionCode: null,
        maxVersionCode: null,
        supportedVersionsLabel: "User-owned QA/Debug APKs (API 26+)",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc"]
      },
      operations: [
        {
          type: "MANIFEST_EDIT",
          targetPath: "AndroidManifest.xml",
          elementTag: "application",
          attribute: "android:networkSecurityConfig",
          value: "@xml/network_security_config",
          description: "Reference network_security_config XML resource on application node."
        },
        {
          type: "XML_EDIT",
          targetPath: "res/xml/network_security_config.xml",
          nodePath: "/network-security-config/base-config/trust-anchors",
          attribute: "certificates",
          newValue: "user",
          description: "Allow user-installed QA certificates alongside system anchors."
        }
      ],
      requiredDependencies: ["Binary XML Editor"],
      verificationChecks: ["Confirm valid XML structure in network_security_config.xml"]
    }
  ),
  defineEntry(
    {
      id: "adaptive-icon-padding-fix",
      slug: "adaptive-icon-padding-fix",
      title: "Adaptive Launcher Icon Safe-Zone Fix",
      summary: "Normalizes foreground inset padding on adaptive mipmap icons to stop launcher cropping.",
      description:
        "Adjusts <inset> bounds inside mipmap-anydpi-v26/ic_launcher.xml so oversized legacy foreground icons fit cleanly inside the 72dp Material safe zone.",
      category: "ui_theming",
      version: "1.0.1",
      author: "APK Modifier Core",
      isFeatured: false,
      tags: ["adaptive-icon", "mipmap", "launcher", "xml"],
      compatibility: {
        targetPackages: ["*"],
        minVersionCode: null,
        maxVersionCode: null,
        supportedVersionsLabel: "Android 8.0+ APKs",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc"]
      },
      dependencies: ["res/mipmap-anydpi-v26/ic_launcher.xml"],
      expectedChanges: [
        "Applies 18% safe-zone inset margin to adaptive icon foreground drawable",
        "Replaces round launcher layer reference consistently"
      ],
      warnings: [
        "APKs lacking adaptive-icon XML files will skip the round variant safely."
      ],
      limitations: [
        "Only affects launchers using Android 8.0+ adaptive icon masks."
      ],
      tutorialUrl: null,
      tutorialStatus: "PENDING_PHASE_2",
      previewScreenshots: [
        {
          title: "Launcher Masking",
          subtitle: "72dp Adaptive Safe Zone",
          beforeLabel: "Edges clipped",
          afterLabel: "Balanced 18% inset",
          accentHex: "#34D399"
        }
      ],
      updatedAt: "2026-12-04T16:40:00Z"
    },
    {
      schemaVersion: 1,
      modificationId: "adaptive-icon-padding-fix",
      recipeVersion: "1.0.1",
      engineMinVersion: 1,
      compatibility: {
        targetPackages: ["*"],
        minVersionCode: null,
        maxVersionCode: null,
        supportedVersionsLabel: "Android 8.0+ APKs",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc"]
      },
      operations: [
        {
          type: "RESOURCE_REPLACE",
          targetPath: "res/mipmap-anydpi-v26/ic_launcher.xml",
          resourceType: "mipmap",
          resourceKey: "ic_launcher",
          payloadPreview: "<adaptive-icon><foreground><inset android:inset=\"18%\"/></foreground></adaptive-icon>",
          description: "Wrap adaptive foreground layer with balanced 18% safe-zone inset."
        }
      ],
      requiredDependencies: ["AAPT2 Resource Compiler"],
      verificationChecks: ["Confirm mipmap adaptive-icon resource compilation"]
    }
  ),
  defineEntry(
    {
      id: "side-by-side-test-label",
      slug: "side-by-side-test-label",
      title: "QA Side-by-Side Test Label & Variant",
      summary: "Appends a [QA] badge to android:label so personal test builds are distinguishable in the app drawer.",
      description:
        "Updates the application label in AndroidManifest.xml and strings.xml for distinguishing personal modified test APKs without altering app functionality.",
      category: "utilities",
      version: "1.0.0",
      author: "APK Modifier Core",
      isFeatured: false,
      tags: ["qa", "label", "manifest", "testing"],
      compatibility: {
        targetPackages: ["*"],
        minVersionCode: null,
        maxVersionCode: null,
        supportedVersionsLabel: "Any Android APK",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml"]
      },
      dependencies: ["AndroidManifest.xml"],
      expectedChanges: [
        "Updates app_name string or application label with [QA] suffix",
        "Preserves package name and activity components"
      ],
      warnings: [
        "Keeping the same packageName means Android requires uninstalling the original signed APK before installing a re-signed build."
      ],
      limitations: [
        "Does not rename ContentProvider authorities."
      ],
      tutorialUrl: null,
      tutorialStatus: "PENDING_PHASE_2",
      previewScreenshots: [
        {
          title: "Launcher Label",
          subtitle: "Clear QA Identification",
          beforeLabel: "MyApp",
          afterLabel: "MyApp [QA]",
          accentHex: "#38BDF8"
        }
      ],
      updatedAt: "2026-12-03T11:20:00Z"
    },
    {
      schemaVersion: 1,
      modificationId: "side-by-side-test-label",
      recipeVersion: "1.0.0",
      engineMinVersion: 1,
      compatibility: {
        targetPackages: ["*"],
        minVersionCode: null,
        maxVersionCode: null,
        supportedVersionsLabel: "Any Android APK",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml"]
      },
      operations: [
        {
          type: "XML_EDIT",
          targetPath: "res/values/strings.xml",
          nodePath: "/resources/string[@name='app_name']",
          attribute: "suffix",
          newValue: " [QA]",
          description: "Append [QA] label tag to app_name string resource."
        }
      ],
      requiredDependencies: ["ARSC String Pool Editor"],
      verificationChecks: ["Ensure non-empty application label in manifest"]
    }
  ),
  defineEntry(
    {
      id: "fossify-music-buffer-tune",
      slug: "fossify-music-buffer-tune",
      title: "Fossify Music — Smooth Seek Buffer Tuning",
      summary: "Package-targeted tuning recipe optimizing ExoPlayer pre-buffer integers for Fossify Music Player.",
      description:
        "Demonstrates package-targeted recipe matching. Adjusts integer buffer thresholds and declarative player configuration for org.fossify.musicplayer builds.",
      category: "performance",
      version: "1.0.0",
      author: "APK Modifier Community",
      isFeatured: false,
      tags: ["fossify", "audio", "buffer", "performance", "targeted"],
      compatibility: {
        targetPackages: ["org.fossify.musicplayer"],
        minVersionCode: 10,
        maxVersionCode: 500,
        supportedVersionsLabel: "org.fossify.musicplayer (code 10–500)",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: true,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc", "classes.dex"]
      },
      dependencies: ["org.fossify.musicplayer", "resources.arsc", "classes.dex"],
      expectedChanges: [
        "Increases playback buffer duration constant in integers.xml",
        "Applies declarative Smali seek threshold refinement"
      ],
      warnings: [
        "Strictly compatible only with org.fossify.musicplayer within version codes 10–500."
      ],
      limitations: [
        "Incompatible with other media apps."
      ],
      tutorialUrl: null,
      tutorialStatus: "PENDING_PHASE_2",
      previewScreenshots: [
        {
          title: "Seek Latency",
          subtitle: "Pre-buffer thresholds",
          beforeLabel: "Default 1500ms",
          afterLabel: "Tuned 3500ms",
          accentHex: "#34D399"
        }
      ],
      updatedAt: "2026-12-02T15:00:00Z"
    },
    {
      schemaVersion: 1,
      modificationId: "fossify-music-buffer-tune",
      recipeVersion: "1.0.0",
      engineMinVersion: 1,
      compatibility: {
        targetPackages: ["org.fossify.musicplayer"],
        minVersionCode: 10,
        maxVersionCode: 500,
        supportedVersionsLabel: "org.fossify.musicplayer (code 10–500)",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: true,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc", "classes.dex"]
      },
      operations: [
        {
          type: "XML_EDIT",
          targetPath: "res/values/integers.xml",
          nodePath: "/resources/integer[@name='exo_playback_buffer_ms']",
          attribute: "text",
          newValue: "3500",
          description: "Increase default seek buffer integer value to 3500ms."
        },
        {
          type: "SMALI_PATCH",
          targetPath: "smali/org/fossify/musicplayer/playback/PlaybackConfig.smali",
          methodSignature: "getSeekBufferMs()I",
          findPattern: "const/16 v0, 0x5dc",
          replaceWith: "const/16 v0, 0xdac",
          description: "Match Smali seek buffer constant to 3500ms (0xdac)."
        }
      ],
      requiredDependencies: ["Baksmali/Smali Assembler", "ARSC Editor"],
      verificationChecks: ["Verify DEX method register count and opcode validity"]
    }
  ),
  defineEntry(
    {
      id: "jelly-browser-reader-font",
      slug: "jelly-browser-reader-font",
      title: "LineageOS Jelly — Crisp Serif Reading Asset",
      summary: "Replaces the bundled reader-mode stylesheet asset in LineageOS Jelly browser builds.",
      description:
        "Demonstrates checksummed ASSET_REPLACE workflow targeting org.lineageos.jelly reader CSS assets for improved long-form readability.",
      category: "layout_ux",
      version: "1.0.0",
      author: "APK Modifier Community",
      isFeatured: false,
      tags: ["jelly", "browser", "reader", "assets", "targeted"],
      compatibility: {
        targetPackages: ["org.lineageos.jelly"],
        minVersionCode: 1,
        maxVersionCode: 999999,
        supportedVersionsLabel: "org.lineageos.jelly (all standard builds)",
        minAndroidSdk: 26,
        requiresResourcesArsc: false,
        requiresDex: true,
        requiredFiles: ["AndroidManifest.xml", "classes.dex"]
      },
      dependencies: ["org.lineageos.jelly", "assets/reader.css"],
      expectedChanges: [
        "Replaces assets/reader.css with high-legibility dark-friendly typography sheet"
      ],
      warnings: [
        "Requires exact package org.lineageos.jelly."
      ],
      limitations: [
        "Only affects reader mode styling."
      ],
      tutorialUrl: null,
      tutorialStatus: "PENDING_PHASE_2",
      previewScreenshots: [
        {
          title: "Reader Stylesheet",
          subtitle: "Line-height & Typography",
          beforeLabel: "Default 1.35 line-height",
          afterLabel: "Refined 1.65 + warm slate",
          accentHex: "#38BDF8"
        }
      ],
      updatedAt: "2026-12-01T12:00:00Z"
    },
    {
      schemaVersion: 1,
      modificationId: "jelly-browser-reader-font",
      recipeVersion: "1.0.0",
      engineMinVersion: 1,
      compatibility: {
        targetPackages: ["org.lineageos.jelly"],
        minVersionCode: 1,
        maxVersionCode: 999999,
        supportedVersionsLabel: "org.lineageos.jelly (all standard builds)",
        minAndroidSdk: 26,
        requiresResourcesArsc: false,
        requiresDex: true,
        requiredFiles: ["AndroidManifest.xml", "classes.dex"]
      },
      operations: [
        {
          type: "ASSET_REPLACE",
          targetPath: "assets/reader.css",
          expectedAssetSha256: "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
          mimeType: "text/css",
          description: "Replace reader CSS asset with verified typography stylesheet."
        }
      ],
      requiredDependencies: ["ZIP Asset Packager"],
      verificationChecks: ["Confirm SHA-256 of injected asset matches manifest"]
    }
  )
];

export function getAllCatalogMetadata(): ModificationMetadata[] {
  return ENTRIES.map((e) => e.metadata);
}

export function getModificationById(id: string): ModificationMetadata | null {
  return ENTRIES.find((e) => e.metadata.id === id)?.metadata ?? null;
}

export function getRecipeById(id: string): ModificationRecipe | null {
  return ENTRIES.find((e) => e.metadata.id === id)?.recipe ?? null;
}

export function filterCatalog(params: {
  q?: string;
  category?: string;
  packageName?: string;
  featuredOnly?: boolean;
}): ModificationMetadata[] {
  const query = params.q?.toLowerCase().trim() ?? "";
  const category = params.category?.toLowerCase().trim() ?? "";
  const pkg = params.packageName?.trim() ?? "";

  let items = getAllCatalogMetadata();

  if (params.featuredOnly) {
    items = items.filter((item) => item.isFeatured);
  }

  if (category && category !== "all") {
    items = items.filter((item) => item.category === category);
  }

  if (query) {
    items = items.filter(
      (item) =>
        item.title.toLowerCase().includes(query) ||
        item.summary.toLowerCase().includes(query) ||
        item.description.toLowerCase().includes(query) ||
        item.tags.some((t) => t.toLowerCase().includes(query)) ||
        item.compatibility.targetPackages.some((p) => p.toLowerCase().includes(query))
    );
  }

  if (pkg) {
    items = items.filter(
      (item) =>
        item.compatibility.targetPackages.includes("*") ||
        item.compatibility.targetPackages.includes(pkg)
    );
  }

  return items;
}
