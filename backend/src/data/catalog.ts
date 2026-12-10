import { z } from "zod";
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

type RawMetadataInput = Omit<
  z.input<typeof ModificationMetadataSchema>,
  "recipeSha256"
>;

type RawRecipeInput = Omit<
  z.input<typeof ModificationRecipeSchema>,
  "sha256"
>;

function defineEntry(
  rawMeta: RawMetadataInput,
  rawRecipe: RawRecipeInput
): CatalogEntry {
  const parsedRecipeWithoutHash = ModificationRecipeSchema.parse({
    ...rawRecipe,
    parameters: rawRecipe.parameters ?? rawMeta.parameters ?? [],
    sha256: "0".repeat(64)
  });
  const sha256 = computeRecipeDigest(parsedRecipeWithoutHash);
  const recipe: ModificationRecipe = {
    ...parsedRecipeWithoutHash,
    sha256
  };
  assertRecipeSafe(recipe);

  const metadata = ModificationMetadataSchema.parse({
    ...rawMeta,
    tutorialStatus: rawMeta.tutorialStatus ?? (rawMeta.tutorialUrl ? "AVAILABLE" : "AVAILABLE"),
    recipeSha256: sha256
  });
  return { metadata, recipe };
}

const ENTRIES: CatalogEntry[] = [
  // Tutorial #1: GHIzvUWxDG4 - Startup Toast Message
  defineEntry(
    {
      id: "startup-toast-banner",
      slug: "startup-toast-banner",
      title: "Custom Startup Toast Message",
      summary: "Injects a customizable Toast greeting shown automatically when launching the app.",
      description:
        "Automates adding a startup Toast message on launch without manual DEX/Smali editing. Compiles a clean helper hook in DEX and invokes it in the app's main launch entry point (Application.onCreate or Launcher Activity).",
      category: "utilities",
      version: "2.0.0",
      author: "App Web Vortex",
      isFeatured: true,
      tags: ["toast", "startup", "dex", "welcome", "tutorial"],
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "Any Android APK with classes.dex (API 26+)",
        minAndroidSdk: 26,
        requiresResourcesArsc: false,
        requiresDex: true,
        requiredFiles: ["AndroidManifest.xml", "classes.dex"]
      },
      dependencies: ["AndroidManifest.xml", "classes.dex"],
      expectedChanges: [
        "Injects lightweight ToastHelper class into classes.dex",
        "Hooks launch Application or Launcher Activity onCreate() to invoke ToastHelper.show(context)",
        "Rebuilds, zipaligns, and signs the APK with V1/V2/V3 schemes"
      ],
      warnings: [
        "Modified APKs are re-signed with your local workbench certificate; uninstall the original package before installing."
      ],
      limitations: [
        "Multi-process apps initializing a custom Application subclass display the Toast when the main UI starts."
      ],
      tutorialUrl: "https://youtu.be/GHIzvUWxDG4",
      tutorialStatus: "AVAILABLE",
      parameters: [
        {
          key: "toast_message",
          label: "Toast message text",
          type: "text",
          defaultValue: "Modified with APK Modifier",
          helperText: "Displayed briefly at startup when the app opens.",
          required: true
        }
      ],
      previewScreenshots: [
        {
          title: "Launch Startup Toast",
          subtitle: "Automatic DEX Hook",
          beforeLabel: "Silent launch",
          afterLabel: "Toast shown on start",
          accentHex: "#38BDF8"
        }
      ],
      updatedAt: "2026-12-10T12:00:00Z"
    },
    {
      schemaVersion: 1,
      modificationId: "startup-toast-banner",
      recipeVersion: "2.0.0",
      engineMinVersion: 2,
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "Any Android APK with classes.dex (API 26+)",
        minAndroidSdk: 26,
        requiresResourcesArsc: false,
        requiresDex: true,
        requiredFiles: ["AndroidManifest.xml", "classes.dex"]
      },
      operations: [
        {
          type: "DEX_INJECT",
          targetPath: "classes.dex",
          templateId: "STARTUP_TOAST",
          hookTarget: "launcher_or_application",
          description: "Compile and attach startup Toast hook using validated user message parameter."
        }
      ],
      requiredDependencies: ["DEX Bytecode Rewriter (dexlib2)", "APK Signer v1/v2/v3"],
      verificationChecks: [
        "Verify DEX opcodes parse cleanly after injection",
        "Verify output APK signature scheme v2/v3"
      ]
    }
  ),

  // Tutorial #2: BaudWK6F7OM - Protect Traffic from User-CA Proxies (HttpCanary/Reqable) without blocking VPN
  defineEntry(
    {
      id: "httpcanary-link-shield",
      slug: "httpcanary-link-shield",
      title: "HTTPS Strict Trust & Cleartext Shield",
      summary: "Configures network_security_config.xml to enforce system CA pinning and disable cleartext HTTP without blocking device VPNs.",
      description:
        "Protects your own app's API URLs from casual user-CA inspection tools (such as HttpCanary or Reqable) by strictly trusting system certificates only and disabling cleartext HTTP traffic in AndroidManifest.xml.",
      category: "developer_tools",
      version: "2.0.0",
      author: "App Web Vortex",
      isFeatured: true,
      tags: ["network-security", "https", "cleartext", "ca-trust", "hardening"],
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "Android 7.0+ APKs (API 24+)",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc"]
      },
      dependencies: ["AndroidManifest.xml", "resources.arsc"],
      expectedChanges: [
        "Creates or updates res/xml/network_security_config.xml with system-only trust anchors",
        "Registers @xml/network_security_config in resources.arsc if absent",
        "Sets android:usesCleartextTraffic=\"false\" and android:networkSecurityConfig on <application>"
      ],
      warnings: [
        "Strict HTTPS enforcement may break third-party HTTP (non-HTTPS) image or stream URLs unless cleartext is kept enabled."
      ],
      limitations: [
        "System-level root instrumentation cannot be prevented by manifest network security config alone."
      ],
      tutorialUrl: "https://youtu.be/BaudWK6F7OM",
      tutorialStatus: "AVAILABLE",
      parameters: [
        {
          key: "cleartext_permitted",
          label: "Allow HTTP (cleartext) links",
          type: "boolean",
          defaultValue: "false",
          helperText: "Keep disabled (false) for HTTPS-only protection; enable only if app streams use http://.",
          required: false
        }
      ],
      previewScreenshots: [
        {
          title: "Network Security Config",
          subtitle: "System CA Only + Manifest Link",
          beforeLabel: "Default trust policy",
          afterLabel: "@xml/network_security_config (system CA)",
          accentHex: "#34D399"
        }
      ],
      updatedAt: "2026-12-10T12:00:00Z"
    },
    {
      schemaVersion: 1,
      modificationId: "httpcanary-link-shield",
      recipeVersion: "2.0.0",
      engineMinVersion: 2,
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "Android 7.0+ APKs (API 24+)",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc"]
      },
      operations: [
        {
          type: "RESOURCE_REPLACE",
          targetPath: "res/xml/network_security_config.xml",
          resourceType: "xml",
          resourceKey: "network_security_config",
          payloadPreview:
            "<network-security-config><base-config cleartextTrafficPermitted=\"{{cleartext_permitted}}\"><trust-anchors><certificates src=\"system\" /></trust-anchors></base-config></network-security-config>",
          description: "Write compiled network_security_config.xml enforcing system CA trust anchors."
        },
        {
          type: "MANIFEST_EDIT",
          targetPath: "AndroidManifest.xml",
          elementTag: "application",
          attribute: "android:usesCleartextTraffic",
          value: "{{cleartext_permitted}}",
          description: "Update android:usesCleartextTraffic attribute on <application>."
        },
        {
          type: "MANIFEST_EDIT",
          targetPath: "AndroidManifest.xml",
          elementTag: "application",
          attribute: "android:networkSecurityConfig",
          value: "@xml/network_security_config",
          description: "Link @xml/network_security_config in AndroidManifest.xml."
        }
      ],
      requiredDependencies: ["Binary AXML Encoder", "ARSC Table Editor"],
      verificationChecks: [
        "Confirm network_security_config entry resolves in resources.arsc",
        "Validate binary AndroidManifest.xml structure"
      ]
    }
  ),

  // Tutorials #3 & #9: hiLCeUXL6oI + daXp8XKhz7k - Clean VPN Connection Guard
  defineEntry(
    {
      id: "vpn-connection-guard",
      slug: "vpn-connection-guard",
      title: "VPN Connection Guard",
      summary: "Detects VPN connections on launch and continuously while using the app.",
      description:
        "Monitors VPN tunnels both at startup and in real time during active app sessions using ConnectivityManager callbacks and Activity lifecycle checks.",
      category: "utilities",
      version: "2.0.0",
      author: "App Web Vortex",
      isFeatured: true,
      tags: ["vpn", "guard", "provider", "manifest", "dex"],
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "Any Android APK with classes.dex (API 26+)",
        minAndroidSdk: 26,
        requiresResourcesArsc: false,
        requiresDex: true,
        requiredFiles: ["AndroidManifest.xml", "classes.dex"]
      },
      dependencies: ["AndroidManifest.xml", "classes.dex", "ACCESS_NETWORK_STATE"],
      expectedChanges: [
        "Injects <pkg>.ApkModifierVpnGuardProvider into sequential classesN.dex",
        "Adds android.permission.ACCESS_NETWORK_STATE to AndroidManifest.xml",
        "Registers <provider android:initOrder=\"19999999\" android:exported=\"false\" /> in <application>"
      ],
      warnings: [
        "Uses ConnectivityManager NetworkCapabilities.TRANSPORT_VPN cleanly instead of opaque third-party hooks that trigger security warnings.",
        "Only apply to apps where active VPN tunneling conflicts with your own service terms."
      ],
      limitations: [
        "Users on corporate or private DNS VPNs will receive the warning/exit action when enabled."
      ],
      tutorialUrl: "https://youtu.be/hiLCeUXL6oI",
      tutorialStatus: "AVAILABLE",
      parameters: [
        {
          key: "vpn_warning_text",
          label: "VPN detected message",
          type: "text",
          defaultValue: "Please disconnect VPN to continue.",
          helperText: "Shown in a Toast when a VPN interface is active.",
          required: true
        },
        {
          key: "block_on_vpn",
          label: "Close process when VPN is active",
          type: "boolean",
          defaultValue: "true",
          helperText: "If false, displays the warning Toast without closing the app.",
          required: false
        }
      ],
      previewScreenshots: [
        {
          title: "Startup Provider Guard",
          subtitle: "Native ConnectivityManager Check",
          beforeLabel: "No VPN interface check",
          afterLabel: "initOrder=19999999 VpnGuardProvider",
          accentHex: "#F59E0B"
        }
      ],
      updatedAt: "2026-12-10T12:00:00Z"
    },
    {
      schemaVersion: 1,
      modificationId: "vpn-connection-guard",
      recipeVersion: "2.0.0",
      engineMinVersion: 2,
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "Any Android APK with classes.dex (API 26+)",
        minAndroidSdk: 26,
        requiresResourcesArsc: false,
        requiresDex: true,
        requiredFiles: ["AndroidManifest.xml", "classes.dex"]
      },
      operations: [
        {
          type: "MANIFEST_ADD_COMPONENT",
          targetPath: "AndroidManifest.xml",
          componentType: "uses-permission",
          componentName: "android.permission.ACCESS_NETWORK_STATE",
          description: "Ensure ACCESS_NETWORK_STATE permission is declared."
        },
        {
          type: "DEX_INJECT",
          targetPath: "classes.dex",
          templateId: "VPN_GUARD_PROVIDER",
          hookTarget: "provider",
          description: "Compile and inject package-scoped VpnGuardProvider class."
        },
        {
          type: "MANIFEST_ADD_COMPONENT",
          targetPath: "AndroidManifest.xml",
          componentType: "provider",
          componentName: "{{PACKAGE_NAME}}.ApkModifierVpnGuardProvider",
          authorities: "{{PACKAGE_NAME}}.apkmodifier.vpnguard",
          exported: false,
          initOrder: 19999999,
          description: "Register VpnGuardProvider with initOrder=19999999 in AndroidManifest.xml."
        }
      ],
      requiredDependencies: ["Smali Assembler (3.0.10)", "Binary Manifest Editor"],
      verificationChecks: [
        "Verify provider authority uniqueness",
        "Verify generated DEX verifier compatibility"
      ]
    }
  ),

  // Tutorial #13 (3-Stage App Protection): Detect Sniffer/Capture Tools with Custom Alert Dialog
  defineEntry(
    {
      id: "capture-tool-blocker-dialog",
      slug: "capture-tool-blocker-dialog",
      title: "Sniffer & Capture App Guard Dialog",
      summary: "Detects HTTP capture tools (HttpCanary, Reqable, PCAPdroid, etc.) and blocks launch with a custom dialog.",
      description:
        "Automates all 3 protection stages in one click: adds Android 11+ <queries> visibility entries for 8 capture apps, compiles res/layout/dialog_protection.xml with @id/protection_app_name in resources.arsc, dynamically resolves the new hex IDs and target empezar class (or launcher Activity), and shows a blocking AlertDialog.",
      category: "utilities",
      version: "2.2.0",
      author: "App Web Vortex",
      isFeatured: true,
      tags: ["httpcanary", "reqable", "pcapdroid", "appcreator24", "protection", "dialog", "queries"],
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "AppCreator 24 & standard Android APKs (API 26+)",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: true,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc", "classes.dex"]
      },
      dependencies: ["AndroidManifest.xml", "resources.arsc", "classes.dex"],
      expectedChanges: [
        "Adds 8 <package> visibility queries for packet-capture apps in AndroidManifest.xml",
        "Compiles res/layout/dialog_protection.xml and registers IDs automatically",
        "Hooks empezar.preiniciar_3() or Launcher Activity to show customizable AlertDialog"
      ],
      warnings: [
        "App exits immediately when any listed packet-capture app is installed on the device."
      ],
      limitations: [
        "Checks standard package names listed in Android <queries>."
      ],
      tutorialStatus: "AVAILABLE",
      parameters: [
        {
          key: "dialog_title",
          label: "Dialog Title",
          type: "text",
          defaultValue: "حماية المحتوى",
          helperText: "Heading displayed in the alert dialog.",
          required: true
        },
        {
          key: "dialog_subtitle",
          label: "Subtitle Text",
          type: "text",
          defaultValue: "تم اكتشاف تطبيق غير متوافق:",
          helperText: "Shown above the detected tool name.",
          required: true
        },
        {
          key: "dialog_hint",
          label: "Instruction Hint",
          type: "text",
          defaultValue: "احذف التطبيق أو عطله ثم أعد فتح التطبيق.",
          helperText: "Bottom instruction message.",
          required: true
        },
        {
          key: "dialog_exit_button",
          label: "Exit Button Label",
          type: "text",
          defaultValue: "خروج",
          helperText: "Dialog positive button label.",
          required: true
        },
        {
          key: "accent_color",
          label: "Accent Badge Color",
          type: "color_hex",
          defaultValue: "#FFD32F2F",
          helperText: "Highlight color for badge and detected tool name.",
          required: true
        }
      ],
      updatedAt: "2026-12-10T19:45:00Z"
    },
    {
      schemaVersion: 1,
      modificationId: "capture-tool-blocker-dialog",
      recipeVersion: "2.2.0",
      engineMinVersion: 2,
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "AppCreator 24 & standard Android APKs (API 26+)",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: true,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc", "classes.dex"]
      },
      operations: [
        {
          type: "MANIFEST_ADD_COMPONENT",
          targetPath: "AndroidManifest.xml",
          componentType: "queries-package",
          componentName: "com.guoshi.httpcanary",
          description: "Declare HttpCanary in AndroidManifest <queries>."
        },
        {
          type: "MANIFEST_ADD_COMPONENT",
          targetPath: "AndroidManifest.xml",
          componentType: "queries-package",
          componentName: "com.reqable.android",
          description: "Declare Reqable in AndroidManifest <queries>."
        },
        {
          type: "MANIFEST_ADD_COMPONENT",
          targetPath: "AndroidManifest.xml",
          componentType: "queries-package",
          componentName: "com.emanuelef.remote_capture",
          description: "Declare PCAPdroid in AndroidManifest <queries>."
        },
        {
          type: "MANIFEST_ADD_COMPONENT",
          targetPath: "AndroidManifest.xml",
          componentType: "queries-package",
          componentName: "com.minhui.networkcapture",
          description: "Declare NetCapture in AndroidManifest <queries>."
        },
        {
          type: "MANIFEST_ADD_COMPONENT",
          targetPath: "AndroidManifest.xml",
          componentType: "queries-package",
          componentName: "app.greyshirts.sslcapture",
          description: "Declare Packet Capture in AndroidManifest <queries>."
        },
        {
          type: "MANIFEST_ADD_COMPONENT",
          targetPath: "AndroidManifest.xml",
          componentType: "queries-package",
          componentName: "com.network.proxy",
          description: "Declare ProxyPin in AndroidManifest <queries>."
        },
        {
          type: "MANIFEST_ADD_COMPONENT",
          targetPath: "AndroidManifest.xml",
          componentType: "queries-package",
          componentName: "tech.httptoolkit.android.v1",
          description: "Declare HTTP Toolkit in AndroidManifest <queries>."
        },
        {
          type: "MANIFEST_ADD_COMPONENT",
          targetPath: "AndroidManifest.xml",
          componentType: "queries-package",
          componentName: "com.proxyman.proxymanandroid",
          description: "Declare Proxyman in AndroidManifest <queries>."
        },
        {
          type: "RESOURCE_REPLACE",
          targetPath: "res/layout/dialog_protection.xml",
          resourceType: "layout",
          resourceKey: "dialog_protection",
          payloadPreview:
            "<?xml version=\"1.0\" encoding=\"utf-8\"?><LinearLayout xmlns:android=\"http://schemas.android.com/apk/res/android\" android:layout_width=\"match_parent\" android:layout_height=\"wrap_content\" android:layout_margin=\"24dp\" android:orientation=\"vertical\" android:gravity=\"center_horizontal\" android:padding=\"24dp\" android:background=\"#FFFFFFFF\"><TextView android:layout_width=\"56dp\" android:layout_height=\"56dp\" android:gravity=\"center\" android:text=\"!\" android:textColor=\"#FFFFFFFF\" android:textSize=\"30sp\" android:textStyle=\"bold\" android:background=\"{{accent_color}}\" /><TextView android:layout_width=\"match_parent\" android:layout_height=\"wrap_content\" android:layout_marginTop=\"16dp\" android:gravity=\"center\" android:text=\"{{dialog_title}}\" android:textColor=\"#FF1F1F1F\" android:textSize=\"22sp\" android:textStyle=\"bold\" /><TextView android:layout_width=\"match_parent\" android:layout_height=\"wrap_content\" android:layout_marginTop=\"12dp\" android:gravity=\"center\" android:text=\"{{dialog_subtitle}}\" android:textColor=\"#FF5F6368\" android:textSize=\"15sp\" /><TextView android:id=\"@+id/protection_app_name\" android:layout_width=\"match_parent\" android:layout_height=\"wrap_content\" android:layout_marginTop=\"6dp\" android:gravity=\"center\" android:text=\"Network tool\" android:textColor=\"{{accent_color}}\" android:textSize=\"18sp\" android:textStyle=\"bold\" /><TextView android:layout_width=\"match_parent\" android:layout_height=\"wrap_content\" android:layout_marginTop=\"16dp\" android:gravity=\"center\" android:text=\"{{dialog_hint}}\" android:textColor=\"#FF5F6368\" android:textSize=\"14sp\" /></LinearLayout>",
          description: "Compile res/layout/dialog_protection.xml and allocate layout/id resource IDs."
        },
        {
          type: "DEX_INJECT",
          targetPath: "classes.dex",
          templateId: "CAPTURE_GUARD_DIALOG",
          hookTarget: "empezar_or_launcher",
          description: "Compile CaptureGuard helper with resolved ARSC IDs and hook empezar.preiniciar_3() or Launcher Activity."
        }
      ],
      requiredDependencies: ["ARSCLib Resource Compiler", "Smali/Dexlib2 Bytecode Rewriter", "AndroidManifest Queries Editor"],
      verificationChecks: [
        "Verify all 8 capture tool <package> entries inside <queries>",
        "Verify layout/dialog_protection and id/protection_app_name resource IDs match compiled DEX constants",
        "Verify output APK signature v2/v3"
      ]
    }
  ),

  // Tutorial #4: ZTZtNkwE7EU - ExoPlayer 10s Rewind/Forward Buttons
  defineEntry(
    {
      id: "exoplayer-10s-seek-controls",
      slug: "exoplayer-10s-seek-controls",
      title: "ExoPlayer 10s Forward & Rewind Buttons",
      summary: "Inserts visible exo_rew and exo_ffwd skip controls next to the Play button inside ExoPlayer layouts.",
      description:
        "Modifies compiled res/layout/exo_playback_control_view.xml in-place to insert ImageButton elements with @id/exo_rew (ExoMediaButton.Rewind) and @id/exo_ffwd (ExoMediaButton.FastForward) and android:visibility=\"visible\".",
      category: "layout_ux",
      version: "2.0.0",
      author: "App Web Vortex",
      isFeatured: true,
      tags: ["exoplayer", "video", "10s", "rewind", "fastforward", "layout"],
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "Apps using ExoPlayer controls (exo_playback_control_view)",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc", "res/layout/exo_playback_control_view.xml"]
      },
      dependencies: ["resources.arsc", "res/layout/exo_playback_control_view.xml"],
      expectedChanges: [
        "Ensures @id/exo_rew and @id/exo_ffwd IDs resolve inside resources.arsc",
        "Inserts Rewind & FastForward ImageButtons directly after @id/exo_play in exo_playback_control_view.xml"
      ],
      warnings: [
        "Only affects apps that bundle Media3/ExoPlayer's exo_playback_control_view layout."
      ],
      limitations: [
        "Default seek increment follows ExoPlayer's configured increment (typically 5s–15s)."
      ],
      tutorialUrl: "https://youtu.be/ZTZtNkwE7EU",
      tutorialStatus: "AVAILABLE",
      previewScreenshots: [
        {
          title: "Player Control Bar",
          subtitle: "exo_playback_control_view.xml",
          beforeLabel: "Play / Pause only",
          afterLabel: "Play + Rewind + FastForward",
          accentHex: "#38BDF8"
        }
      ],
      updatedAt: "2026-12-10T12:00:00Z"
    },
    {
      schemaVersion: 1,
      modificationId: "exoplayer-10s-seek-controls",
      recipeVersion: "2.0.0",
      engineMinVersion: 2,
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "Apps using ExoPlayer controls (exo_playback_control_view)",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc", "res/layout/exo_playback_control_view.xml"]
      },
      operations: [
        {
          type: "XML_INSERT",
          targetPath: "res/layout/exo_playback_control_view.xml",
          parentPath: "LinearLayout",
          afterId: "exo_play",
          xmlSnippet:
            "<controls><ImageButton android:id=\"@id/exo_rew\" style=\"@style/ExoMediaButton.Rewind\" android:visibility=\"visible\" /><ImageButton android:id=\"@id/exo_ffwd\" style=\"@style/ExoMediaButton.FastForward\" android:visibility=\"visible\" /></controls>",
          ensureResourceIds: ["id:exo_rew", "id:exo_ffwd"],
          description: "Insert visible Rewind and FastForward controls after @id/exo_play."
        }
      ],
      requiredDependencies: ["Binary Layout XML Editor", "ARSC Table Resolver"],
      verificationChecks: ["Verify exo_playback_control_view.xml binary XML structure"]
    }
  ),

  // Tutorial #5: i-2Az3MC5nk - Custom 10s Seek Icons in ExoPlayer
  defineEntry(
    {
      id: "exoplayer-custom-10s-icons",
      slug: "exoplayer-custom-10s-icons",
      title: "ExoPlayer Custom 10s Skip Icons (48dp)",
      summary: "Adds 48dp Rewind 10s and Forward 10s vector/PNG buttons with clean transparent backgrounds.",
      description:
        "Bundles crisp 10-second replay/forward drawables if missing in the target APK, registers their resource IDs in resources.arsc, and inserts sized 48dp ImageButtons referencing @id/exo_rew and @id/exo_ffwd cleanly.",
      category: "ui_theming",
      version: "2.0.0",
      author: "App Web Vortex",
      isFeatured: false,
      tags: ["exoplayer", "icons", "10s", "drawable", "layout"],
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "Apps bundling exo_playback_control_view.xml",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc", "res/layout/exo_playback_control_view.xml"]
      },
      dependencies: ["resources.arsc", "res/layout/exo_playback_control_view.xml"],
      expectedChanges: [
        "Adds am_ic_replay_10.png and am_ic_forward_10.png drawables into resources.arsc if quantum_ic_* drawables are absent",
        "Inserts 48.0dip Rewind and Forward ImageButtons beside @id/exo_play without background box fill"
      ],
      warnings: [
        "Works cleanly on ExoPlayer 2.x and Media3 UI layouts containing @id/exo_play."
      ],
      limitations: [
        "Does not rewrite Java/Smali seek increment constants."
      ],
      tutorialUrl: "https://youtu.be/i-2Az3MC5nk",
      tutorialStatus: "AVAILABLE",
      previewScreenshots: [
        {
          title: "Custom 10s Icon Controls",
          subtitle: "48dp Styled Skip Buttons",
          beforeLabel: "Default player icons",
          afterLabel: "48dp crisp 10s replay & forward",
          accentHex: "#A78BFA"
        }
      ],
      updatedAt: "2026-12-10T12:00:00Z"
    },
    {
      schemaVersion: 1,
      modificationId: "exoplayer-custom-10s-icons",
      recipeVersion: "2.0.0",
      engineMinVersion: 2,
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "Apps bundling exo_playback_control_view.xml",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc", "res/layout/exo_playback_control_view.xml"]
      },
      operations: [
        {
          type: "RESOURCE_REPLACE",
          targetPath: "res/drawable/am_ic_replay_10.png",
          resourceType: "drawable",
          resourceKey: "am_ic_replay_10",
          payloadPreview: "BUILTIN_REPLAY_10_ICON",
          description: "Ensure 10s rewind icon drawable exists in res/drawable and resources.arsc."
        },
        {
          type: "RESOURCE_REPLACE",
          targetPath: "res/drawable/am_ic_forward_10.png",
          resourceType: "drawable",
          resourceKey: "am_ic_forward_10",
          payloadPreview: "BUILTIN_FORWARD_10_ICON",
          description: "Ensure 10s forward icon drawable exists in res/drawable and resources.arsc."
        },
        {
          type: "XML_INSERT",
          targetPath: "res/layout/exo_playback_control_view.xml",
          parentPath: "LinearLayout",
          afterId: "exo_play",
          xmlSnippet:
            "<controls><ImageButton android:id=\"@id/exo_rew\" android:layout_width=\"48.0dip\" android:layout_height=\"48.0dip\" android:src=\"@drawable/am_ic_replay_10\" android:background=\"@null\" /><ImageButton android:id=\"@id/exo_ffwd\" android:layout_width=\"48.0dip\" android:layout_height=\"48.0dip\" android:src=\"@drawable/am_ic_forward_10\" android:background=\"@null\" /></controls>",
          ensureResourceIds: ["id:exo_rew", "id:exo_ffwd", "drawable:am_ic_replay_10", "drawable:am_ic_forward_10"],
          description: "Insert 48dp custom 10s rewind and forward icon buttons after @id/exo_play."
        }
      ],
      requiredDependencies: ["Binary Layout Editor", "ARSC Drawable Adder"],
      verificationChecks: ["Verify drawable entries and binary layout references match"]
    }
  ),

  // Tutorial #6: zFfd6r06kE4 - Fix JS Player Auto Rotation (AppCreator 24)
  defineEntry(
    {
      id: "appcreator-js-player-landscape",
      slug: "appcreator-js-player-landscape",
      title: "Fix JS Video Player Auto-Rotation",
      summary: "Sets sensorLandscape screen orientation on AppCreator 24 JS video player activities.",
      description:
        "Locates .t_video_playerjs (or matching video player activity) inside AndroidManifest.xml and injects android:screenOrientation=\"sensorLandscape\" so videos play cleanly in landscape orientation on both sides.",
      category: "layout_ux",
      version: "2.0.0",
      author: "App Web Vortex",
      isFeatured: false,
      tags: ["appcreator24", "rotation", "landscape", "playerjs", "manifest"],
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "AppCreator 24 builds with .t_video_playerjs activity",
        minAndroidSdk: 26,
        requiresResourcesArsc: false,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml"]
      },
      dependencies: ["AndroidManifest.xml"],
      expectedChanges: [
        "Finds .t_video_playerjs <activity> in AndroidManifest.xml",
        "Sets android:screenOrientation attribute to selected landscape mode"
      ],
      warnings: [
        "Applies when the APK declares .t_video_playerjs or a matching video_player activity in AndroidManifest.xml."
      ],
      limitations: [
        "Does not lock orientation on main menu/list activities."
      ],
      tutorialUrl: "https://youtu.be/zFfd6r06kE4",
      tutorialStatus: "AVAILABLE",
      parameters: [
        {
          key: "orientation",
          label: "Orientation mode",
          type: "select",
          defaultValue: "sensorLandscape",
          options: ["sensorLandscape", "landscape", "userLandscape", "fullSensor"],
          helperText: "sensorLandscape rotates freely between left and right landscape.",
          required: true
        }
      ],
      previewScreenshots: [
        {
          title: "Player Activity Orientation",
          subtitle: ".t_video_playerjs Manifest Attribute",
          beforeLabel: "unspecified (portrait stuck)",
          afterLabel: "sensorLandscape",
          accentHex: "#34D399"
        }
      ],
      updatedAt: "2026-12-10T12:00:00Z"
    },
    {
      schemaVersion: 1,
      modificationId: "appcreator-js-player-landscape",
      recipeVersion: "2.0.0",
      engineMinVersion: 2,
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "AppCreator 24 builds with .t_video_playerjs activity",
        minAndroidSdk: 26,
        requiresResourcesArsc: false,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml"]
      },
      operations: [
        {
          type: "MANIFEST_EDIT",
          targetPath: "AndroidManifest.xml",
          elementTag: "activity[@name='t_video_playerjs']",
          attribute: "android:screenOrientation",
          value: "{{orientation}}",
          description: "Set android:screenOrientation on JS player activity."
        }
      ],
      requiredDependencies: ["Binary AndroidManifest Editor"],
      verificationChecks: ["Verify AndroidManifest activity attribute encodes valid orientation flag"]
    }
  ),

  // Tutorial #7: jqhesUdpDyU - Change AppCreator 24 Loader Color
  defineEntry(
    {
      id: "appcreator-loader-accent-color",
      slug: "appcreator-loader-accent-color",
      title: "Custom Loader Accent Color",
      summary: "Replaces the default green Loader progress spinner color (accent_material_light) inside resources.arsc.",
      description:
        "Modifies color/accent_material_light (and colorAccent if present) directly inside resources.arsc to your chosen ARGB hex color so AppCreator 24 loaders match your app brand theme.",
      category: "ui_theming",
      version: "2.0.0",
      author: "App Web Vortex",
      isFeatured: true,
      tags: ["appcreator24", "loader", "color", "arsc", "theme"],
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "Apps with resources.arsc accent_material_light color",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc"]
      },
      dependencies: ["resources.arsc"],
      expectedChanges: [
        "Updates color/accent_material_light ARGB hex value directly in resources.arsc"
      ],
      warnings: [
        "Also affects standard Android widgets referencing accent_material_light."
      ],
      limitations: [
        "Requires valid 8-digit (#AARRGGBB) or 6-digit (#RRGGBB) hex color."
      ],
      tutorialUrl: "https://youtu.be/jqhesUdpDyU",
      tutorialStatus: "AVAILABLE",
      parameters: [
        {
          key: "color_hex",
          label: "New Loader Color (ARGB Hex)",
          type: "color_hex",
          defaultValue: "#FFDC2626",
          helperText: "Replaces AppCreator 24's default green #FF195927.",
          required: true
        }
      ],
      previewScreenshots: [
        {
          title: "Loader Spinner Color",
          subtitle: "resources.arsc color/accent_material_light",
          beforeLabel: "#FF195927 Green",
          afterLabel: "Custom ARGB Brand Color",
          accentHex: "#F87171"
        }
      ],
      updatedAt: "2026-12-10T12:00:00Z"
    },
    {
      schemaVersion: 1,
      modificationId: "appcreator-loader-accent-color",
      recipeVersion: "2.0.0",
      engineMinVersion: 2,
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "Apps with resources.arsc accent_material_light color",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc"]
      },
      operations: [
        {
          type: "RESOURCE_REPLACE",
          targetPath: "res/values/colors.xml",
          resourceType: "color",
          resourceKey: "accent_material_light",
          payloadPreview: "{{color_hex}}",
          description: "Update accent_material_light color entry in resources.arsc."
        }
      ],
      requiredDependencies: ["ARSC Color Resource Editor"],
      verificationChecks: ["Confirm ARGB hex color encoded cleanly in resources.arsc"]
    }
  ),

  // Tutorial #8: 2G57oN2Rqlg - Watermark Logo on Video Screen (t_video_exoplayer.xml)
  defineEntry(
    {
      id: "exoplayer-video-watermark-logo",
      slug: "exoplayer-video-watermark-logo",
      title: "Video Overlay Watermark Logo",
      summary: "Embeds your custom PNG brand logo persistently onto the ExoPlayer video overlay layout.",
      description:
        "Imports a custom PNG image into res/drawable/, registers it cleanly in resources.arsc, and inserts an ImageView (@id/iv_btn_fondo_b) inside res/layout/t_video_exoplayer.xml after bottom_menu so your channel/app watermark remains crisp during playback.",
      category: "ui_theming",
      version: "2.0.0",
      author: "App Web Vortex",
      isFeatured: false,
      tags: ["watermark", "logo", "exoplayer", "appcreator24", "png"],
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "AppCreator 24 builds with t_video_exoplayer.xml",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc", "res/layout/t_video_exoplayer.xml"]
      },
      dependencies: ["resources.arsc", "res/layout/t_video_exoplayer.xml"],
      expectedChanges: [
        "Packages selected PNG image as res/drawable/am_watermark_logo.png",
        "Registers @drawable/am_watermark_logo and @id/iv_btn_fondo_b in resources.arsc",
        "Inserts 70dp x 50dp overlay ImageView in t_video_exoplayer.xml"
      ],
      warnings: [
        "Use a transparent PNG logo for best visual appearance over video frames."
      ],
      limitations: [
        "Falls back to a clean built-in badge icon if no custom PNG file is selected."
      ],
      tutorialUrl: "https://youtu.be/2G57oN2Rqlg",
      tutorialStatus: "AVAILABLE",
      parameters: [
        {
          key: "logo_image",
          label: "Watermark Logo (PNG)",
          type: "image_asset",
          defaultValue: "BUILTIN_WATERMARK_BADGE",
          helperText: "Pick a PNG image from your device storage.",
          required: false
        }
      ],
      previewScreenshots: [
        {
          title: "Video Overlay Brand",
          subtitle: "t_video_exoplayer.xml ImageView",
          beforeLabel: "Clean video canvas",
          afterLabel: "70dp x 50dp @drawable/am_watermark_logo",
          accentHex: "#38BDF8"
        }
      ],
      updatedAt: "2026-12-10T12:00:00Z"
    },
    {
      schemaVersion: 1,
      modificationId: "exoplayer-video-watermark-logo",
      recipeVersion: "2.0.0",
      engineMinVersion: 2,
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "AppCreator 24 builds with t_video_exoplayer.xml",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc", "res/layout/t_video_exoplayer.xml"]
      },
      operations: [
        {
          type: "RESOURCE_REPLACE",
          targetPath: "res/drawable/am_watermark_logo.png",
          resourceType: "drawable",
          resourceKey: "am_watermark_logo",
          payloadPreview: "{{logo_image}}",
          description: "Add custom PNG watermark drawable and register in resources.arsc."
        },
        {
          type: "XML_INSERT",
          targetPath: "res/layout/t_video_exoplayer.xml",
          parentPath: "root",
          afterId: "bottom_menu",
          xmlSnippet:
            "<ImageView android:id=\"@id/iv_btn_fondo_b\" android:layout_width=\"70.0dip\" android:layout_height=\"50.0dip\" android:src=\"@drawable/am_watermark_logo\" android:translationX=\"-200.0dip\" />",
          ensureResourceIds: ["id:iv_btn_fondo_b", "drawable:am_watermark_logo"],
          description: "Insert watermark ImageView inside t_video_exoplayer.xml."
        }
      ],
      requiredDependencies: ["ARSC Drawable Packer", "Binary Layout Editor"],
      verificationChecks: ["Confirm drawable resource ID links cleanly in t_video_exoplayer.xml"]
    }
  ),

  // Tutorial #10: ib18dHVwqgs - Logo Inside ExoPlayer Control Bar
  defineEntry(
    {
      id: "exoplayer-controlbar-logo",
      slug: "exoplayer-controlbar-logo",
      title: "Player Control Bar Brand Logo",
      summary: "Places a compact 32dp custom PNG logo neatly beside the Play/Pause button in ExoPlayer controls.",
      description:
        "Adds your PNG image to res/drawable-hdpi-v4/am_bar_logo.png and inserts a 32.0dip ImageView with 8dp start margin right after @id/exo_pause inside exo_playback_control_view.xml.",
      category: "ui_theming",
      version: "2.0.0",
      author: "App Web Vortex",
      isFeatured: false,
      tags: ["exoplayer", "control-bar", "logo", "branding"],
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "Apps with exo_playback_control_view.xml",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc", "res/layout/exo_playback_control_view.xml"]
      },
      dependencies: ["resources.arsc", "res/layout/exo_playback_control_view.xml"],
      expectedChanges: [
        "Packages selected PNG image as res/drawable-hdpi-v4/am_bar_logo.png",
        "Inserts 32dp ImageView directly after @id/exo_pause in exo_playback_control_view.xml"
      ],
      warnings: [
        "Pick a square transparent PNG for best visual spacing beside playback icons."
      ],
      limitations: [
        "Only visible while playback control overlay is expanded."
      ],
      tutorialUrl: "https://youtu.be/ib18dHVwqgs",
      tutorialStatus: "AVAILABLE",
      parameters: [
        {
          key: "logo_image",
          label: "Control Bar Icon (PNG)",
          type: "image_asset",
          defaultValue: "BUILTIN_WATERMARK_BADGE",
          helperText: "Select a PNG logo from device storage.",
          required: false
        }
      ],
      previewScreenshots: [
        {
          title: "Inline Control Logo",
          subtitle: "After @id/exo_pause",
          beforeLabel: "[Prev] [Play] [Pause] [Next]",
          afterLabel: "[Play] [Pause] [32dp Logo] [Next]",
          accentHex: "#34D399"
        }
      ],
      updatedAt: "2026-12-10T12:00:00Z"
    },
    {
      schemaVersion: 1,
      modificationId: "exoplayer-controlbar-logo",
      recipeVersion: "2.0.0",
      engineMinVersion: 2,
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "Apps with exo_playback_control_view.xml",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc", "res/layout/exo_playback_control_view.xml"]
      },
      operations: [
        {
          type: "RESOURCE_REPLACE",
          targetPath: "res/drawable-hdpi-v4/am_bar_logo.png",
          resourceType: "drawable",
          resourceKey: "am_bar_logo",
          payloadPreview: "{{logo_image}}",
          description: "Add custom PNG icon to res/drawable-hdpi-v4 and register in resources.arsc."
        },
        {
          type: "XML_INSERT",
          targetPath: "res/layout/exo_playback_control_view.xml",
          parentPath: "LinearLayout",
          afterId: "exo_pause",
          xmlSnippet:
            "<ImageView android:layout_width=\"32.0dip\" android:layout_height=\"32.0dip\" android:layout_marginStart=\"8.0dip\" android:src=\"@drawable/am_bar_logo\" />",
          ensureResourceIds: ["drawable:am_bar_logo"],
          description: "Insert 32dp logo ImageView right after @id/exo_pause."
        }
      ],
      requiredDependencies: ["ARSC Drawable Packer", "Binary Layout Editor"],
      verificationChecks: ["Confirm control bar layout parses cleanly"]
    }
  ),

  // Tutorial #11: UMqpgM810Mo - Change ExoPlayer Control Bar Background
  defineEntry(
    {
      id: "exoplayer-controlbar-background",
      slug: "exoplayer-controlbar-background",
      title: "ExoPlayer Control Bar Background Color",
      summary: "Changes the translucent background tint of exo_playback_control_view.xml (default #CC757575 -> #80000000).",
      description:
        "Updates the root container's android:background color directly inside compiled res/layout/exo_playback_control_view.xml to a clean sleek dark scrim or custom ARGB hex value.",
      category: "ui_theming",
      version: "2.0.0",
      author: "App Web Vortex",
      isFeatured: false,
      tags: ["exoplayer", "background", "color", "dark-bar", "layout"],
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "Apps with exo_playback_control_view.xml",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "res/layout/exo_playback_control_view.xml"]
      },
      dependencies: ["res/layout/exo_playback_control_view.xml"],
      expectedChanges: [
        "Updates root element android:background attribute in exo_playback_control_view.xml to custom ARGB hex color"
      ],
      warnings: [
        "Avoid 100% opaque colors if you still want video frames visible underneath the overlay."
      ],
      limitations: [
        "Requires exo_playback_control_view.xml in res/layout/."
      ],
      tutorialUrl: "https://youtu.be/UMqpgM810Mo",
      tutorialStatus: "AVAILABLE",
      parameters: [
        {
          key: "bg_color_hex",
          label: "Control Bar Background (ARGB Hex)",
          type: "color_hex",
          defaultValue: "#80000000",
          helperText: "Use 8-digit hex (#AARRGGBB). Default #80000000 is 50% dark translucent.",
          required: true
        }
      ],
      previewScreenshots: [
        {
          title: "Player Scrim Tint",
          subtitle: "Root LinearLayout Background",
          beforeLabel: "#CC757575 Light Grey",
          afterLabel: "#80000000 Dark Obsidian",
          accentHex: "#64748B"
        }
      ],
      updatedAt: "2026-12-10T12:00:00Z"
    },
    {
      schemaVersion: 1,
      modificationId: "exoplayer-controlbar-background",
      recipeVersion: "2.0.0",
      engineMinVersion: 2,
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "Apps with exo_playback_control_view.xml",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "res/layout/exo_playback_control_view.xml"]
      },
      operations: [
        {
          type: "XML_EDIT",
          targetPath: "res/layout/exo_playback_control_view.xml",
          nodePath: "/LinearLayout",
          attribute: "android:background",
          newValue: "{{bg_color_hex}}",
          description: "Set root control bar container background ARGB color."
        }
      ],
      requiredDependencies: ["Binary Layout XML Editor"],
      verificationChecks: ["Validate background attribute encoded as TYPE_INT_COLOR_ARGB8"]
    }
  ),

  // Tutorial #12: k6QopNjgCwc - App Resource Confusion & Open-Source Runtime Hardening
  defineEntry(
    {
      id: "app-resource-hardening",
      slug: "app-resource-hardening",
      title: "Resource Obfuscation & Hardening",
      summary: "Applies safe resources.arsc entry confusion (keeping file paths intact) plus optional clean runtime environment checks.",
      description:
        "Implements MT Manager-style Resources Confusion natively in resources.arsc (renaming resource entry identifiers while keeping resource files and IDs stable), alongside optional open-source ContentProvider checks (root/emulator environment) and DEX debug metadata cleanup without closed third-party .so stubs.",
      category: "developer_tools",
      version: "2.0.0",
      author: "App Web Vortex",
      isFeatured: true,
      tags: ["obfuscation", "resources-confusion", "hardening", "arsc", "protection"],
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "Any Android APK with resources.arsc (API 26+)",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc"]
      },
      dependencies: ["AndroidManifest.xml", "resources.arsc"],
      expectedChanges: [
        "Obfuscates resource key names inside resources.arsc SpecString pool while keeping all R.* IDs and file paths valid",
        "Optionally injects clean open-source environment integrity ContentProvider (root / emulator guard)"
      ],
      warnings: [
        "Apps looking up their own resources dynamically via Resources.getIdentifier(\"name\", ...) at runtime should disable resource renaming.",
        "Avoids opaque binary DEX packers that falsely trigger antivirus/Play Protect flags."
      ],
      limitations: [
        "Performs transparent symbol/resource hardening rather than native .so encryption stubs."
      ],
      tutorialUrl: "https://youtu.be/k6QopNjgCwc",
      tutorialStatus: "AVAILABLE",
      parameters: [
        {
          key: "obfuscate_prefix",
          label: "Resource Key Prefix",
          type: "text",
          defaultValue: "am_res_",
          helperText: "Prefix used when obfuscating resource key names in resources.arsc.",
          required: true
        },
        {
          key: "root_check",
          label: "Enable Root Environment Check",
          type: "boolean",
          defaultValue: "false",
          helperText: "Optional runtime check alerting if su binaries exist.",
          required: false
        },
        {
          key: "emulator_check",
          label: "Enable Emulator Check",
          type: "boolean",
          defaultValue: "false",
          helperText: "Optional runtime check detecting generic emulator fingerprints.",
          required: false
        }
      ],
      previewScreenshots: [
        {
          title: "Resources Confusion",
          subtitle: "SpecStringPool Entry Renaming",
          beforeLabel: "readable_resource_names",
          afterLabel: "am_res_0x7f... (files untouched)",
          accentHex: "#38BDF8"
        }
      ],
      updatedAt: "2026-12-10T12:00:00Z"
    },
    {
      schemaVersion: 1,
      modificationId: "app-resource-hardening",
      recipeVersion: "2.0.0",
      engineMinVersion: 2,
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "Any Android APK with resources.arsc (API 26+)",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc"]
      },
      operations: [
        {
          type: "RESOURCE_OBFUSCATE",
          targetPath: "resources.arsc",
          prefix: "am_",
          renameFiles: false,
          description: "Obfuscate SpecString resource entry names inside resources.arsc while preserving paths."
        },
        {
          type: "DEX_INJECT",
          targetPath: "classes.dex",
          templateId: "ENV_HARDENING_PROVIDER",
          hookTarget: "provider",
          description: "Inject clean open-source runtime hardening helper (scrubs DEX debug metadata & applies enabled checks)."
        }
      ],
      requiredDependencies: ["ARSC SpecString Refactor", "DEX Bytecode Cleaner"],
      verificationChecks: [
        "Verify every resource ID resolves before and after SpecString renaming",
        "Verify APK archive alignment & signature"
      ]
    }
  ),

  // Core Recipe: Full RTL & Arabic Layout Support
  defineEntry(
    {
      id: "rtl-arabic-layout-enabler",
      slug: "rtl-arabic-layout-enabler",
      title: "Full RTL & Arabic Layout Support",
      summary: "Enables right-to-left layout mirroring in AndroidManifest.xml cleanly across Android activities.",
      description:
        "Sets android:supportsRtl=\"true\" inside binary AndroidManifest.xml so Arabic, Hebrew, and Urdu interfaces render symmetrically across navigation bars, toolbars, and ConstraintLayout/LinearLayout hierarchies.",
      category: "localization",
      version: "2.0.0",
      author: "APK Modifier Core",
      isFeatured: true,
      tags: ["rtl", "arabic", "localization", "manifest", "xml"],
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "Any Android app (API 26+)",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc"]
      },
      dependencies: ["AndroidManifest.xml", "Compiled resources.arsc"],
      expectedChanges: [
        "Sets android:supportsRtl=\"true\" on <application> in AndroidManifest.xml",
        "Rebuilds and re-signs APK with V1 + V2 + V3 schemes"
      ],
      warnings: [
        "Some custom Canvas views may still draw elements left-to-right regardless of manifest flags.",
        "Re-signing changes the app certificate; uninstall previous build before installing modified output."
      ],
      limitations: [
        "Does not add missing Arabic string translations automatically."
      ],
      tutorialUrl: null,
      tutorialStatus: "AVAILABLE",
      previewScreenshots: [
        {
          title: "Manifest RTL Flag",
          subtitle: "Application layout direction awareness",
          beforeLabel: "supportsRtl=false",
          afterLabel: "supportsRtl=true",
          accentHex: "#34D399"
        }
      ],
      updatedAt: "2026-12-10T12:00:00Z"
    },
    {
      schemaVersion: 1,
      modificationId: "rtl-arabic-layout-enabler",
      recipeVersion: "2.0.0",
      engineMinVersion: 1,
      compatibility: {
        targetPackages: ["*"],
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
        }
      ],
      requiredDependencies: ["Binary XML Manifest Editor", "APK Signer v1/v2/v3"],
      verificationChecks: [
        "Verify AndroidManifest.xml parses cleanly after binary XML rewrite",
        "Verify output APK signature scheme v2/v3"
      ]
    }
  ),

  // Core Recipe: AMOLED Obsidian Dark Theme
  defineEntry(
    {
      id: "material-you-dark-theme",
      slug: "material-you-dark-theme",
      title: "AMOLED Obsidian Dark Theme",
      summary: "Converts standard gray dark surface color tokens in resources.arsc into pure OLED obsidian tones.",
      description:
        "Updates night/dark background color entries (colorBackground, background_material_dark, windowBackground) inside resources.arsc to pure obsidian tones while preserving contrast.",
      category: "ui_theming",
      version: "2.0.0",
      author: "APK Modifier Core",
      isFeatured: false,
      tags: ["dark-mode", "amoled", "colors", "material3", "theming"],
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "Apps with compiled resources.arsc (API 26+)",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc"]
      },
      dependencies: ["resources.arsc"],
      expectedChanges: [
        "Overrides background_material_dark and colorBackground color resources in resources.arsc"
      ],
      warnings: [
        "Apps with hardcoded Compose colors inside DEX bytecode keep those inline colors."
      ],
      limitations: [
        "Applies to XML resource-driven Material views."
      ],
      parameters: [
        {
          key: "surface_hex",
          label: "Obsidian Background Hex",
          type: "color_hex",
          defaultValue: "#FF080B0F",
          helperText: "8-digit ARGB color applied to dark background tokens.",
          required: true
        }
      ],
      previewScreenshots: [
        {
          title: "Surface Palette",
          subtitle: "Night resource color tokens",
          beforeLabel: "#1E1E1E Grey",
          afterLabel: "#080B0F Obsidian",
          accentHex: "#38BDF8"
        }
      ],
      updatedAt: "2026-12-10T12:00:00Z"
    },
    {
      schemaVersion: 1,
      modificationId: "material-you-dark-theme",
      recipeVersion: "2.0.0",
      engineMinVersion: 1,
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "Apps with compiled resources.arsc (API 26+)",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc"]
      },
      operations: [
        {
          type: "RESOURCE_REPLACE",
          targetPath: "res/values-night/colors.xml",
          resourceType: "color",
          resourceKey: "background_material_dark",
          payloadPreview: "{{surface_hex}}",
          description: "Replace Material dark background color token in resources.arsc."
        },
        {
          type: "RESOURCE_REPLACE",
          targetPath: "res/values-night/colors.xml",
          resourceType: "color",
          resourceKey: "colorBackground",
          payloadPreview: "{{surface_hex}}",
          description: "Replace colorBackground token if defined in resources.arsc."
        }
      ],
      requiredDependencies: ["ARSC Color Editor"],
      verificationChecks: ["Confirm valid hex color tokens in resources.arsc"]
    }
  ),

  // Core Recipe: Developer Debug Proxy User-CA Trust
  defineEntry(
    {
      id: "dev-network-security-user-ca",
      slug: "dev-network-security-user-ca",
      title: "Developer QA Proxy User-CA Trust",
      summary: "Configures network_security_config.xml to trust user-installed QA certificates on personal test builds.",
      description:
        "Intended strictly for inspecting your own development or QA builds with debugging proxies without altering source code.",
      category: "developer_tools",
      version: "2.0.0",
      author: "APK Modifier DevSec",
      isFeatured: false,
      tags: ["network-security", "qa", "debugging", "http-proxy"],
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "User-owned QA/Debug APKs (API 26+)",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc"]
      },
      dependencies: ["AndroidManifest.xml", "res/xml/network_security_config.xml"],
      expectedChanges: [
        "Links android:networkSecurityConfig=\"@xml/network_security_config\" in AndroidManifest.xml",
        "Writes <base-config> with system and user certificate anchors in res/xml/network_security_config.xml"
      ],
      warnings: [
        "Only use on your own test/development builds. Never distribute debuggable configs publicly."
      ],
      limitations: [
        "Does not bypass custom TLS pinning inside native C++ libraries."
      ],
      previewScreenshots: [
        {
          title: "Network Trust Store",
          subtitle: "QA Proxy Debugging",
          beforeLabel: "System CAs only",
          afterLabel: "System + User QA CA",
          accentHex: "#FBBF24"
        }
      ],
      updatedAt: "2026-12-10T12:00:00Z"
    },
    {
      schemaVersion: 1,
      modificationId: "dev-network-security-user-ca",
      recipeVersion: "2.0.0",
      engineMinVersion: 1,
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "User-owned QA/Debug APKs (API 26+)",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml", "resources.arsc"]
      },
      operations: [
        {
          type: "RESOURCE_REPLACE",
          targetPath: "res/xml/network_security_config.xml",
          resourceType: "xml",
          resourceKey: "network_security_config",
          payloadPreview:
            "<network-security-config><base-config><trust-anchors><certificates src=\"system\" /><certificates src=\"user\" /></trust-anchors></base-config></network-security-config>",
          description: "Write compiled network_security_config.xml trusting system + user QA CAs."
        },
        {
          type: "MANIFEST_EDIT",
          targetPath: "AndroidManifest.xml",
          elementTag: "application",
          attribute: "android:networkSecurityConfig",
          value: "@xml/network_security_config",
          description: "Reference network_security_config XML resource on application node."
        }
      ],
      requiredDependencies: ["Binary XML Encoder"],
      verificationChecks: ["Confirm valid XML structure in network_security_config.xml"]
    }
  ),

  // Core Recipe: QA Side-by-Side Test Label
  defineEntry(
    {
      id: "side-by-side-test-label",
      slug: "side-by-side-test-label",
      title: "Custom App Label & [QA] Tag",
      summary: "Appends a custom badge or suffix to string/app_name inside resources.arsc.",
      description:
        "Updates the compiled app_name resource in resources.arsc or application label cleanly so modified builds are instantly recognizable on the launcher.",
      category: "utilities",
      version: "2.0.0",
      author: "APK Modifier Core",
      isFeatured: false,
      tags: ["qa", "label", "app_name", "arsc", "testing"],
      compatibility: {
        targetPackages: ["*"],
        supportedVersionsLabel: "Any Android APK",
        minAndroidSdk: 26,
        requiresResourcesArsc: true,
        requiresDex: false,
        requiredFiles: ["AndroidManifest.xml"]
      },
      dependencies: ["AndroidManifest.xml", "resources.arsc"],
      expectedChanges: [
        "Appends custom suffix to string/app_name inside resources.arsc (or android:label if literal)"
      ],
      warnings: [
        "Keeping the same packageName means Android requires uninstalling the original APK before installing the re-signed output."
      ],
      limitations: [
        "Does not rename packageName or ContentProvider authorities."
      ],
      parameters: [
        {
          key: "label_suffix",
          label: "App Label Suffix",
          type: "text",
          defaultValue: " [Mod]",
          helperText: "Text appended to the launcher app name.",
          required: true
        }
      ],
      previewScreenshots: [
        {
          title: "Launcher Label",
          subtitle: "Clear Mod Identification",
          beforeLabel: "MyApp",
          afterLabel: "MyApp [Mod]",
          accentHex: "#38BDF8"
        }
      ],
      updatedAt: "2026-12-10T12:00:00Z"
    },
    {
      schemaVersion: 1,
      modificationId: "side-by-side-test-label",
      recipeVersion: "2.0.0",
      engineMinVersion: 1,
      compatibility: {
        targetPackages: ["*"],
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
          newValue: "{{label_suffix}}",
          description: "Append suffix parameter to app_name string resource."
        }
      ],
      requiredDependencies: ["ARSC String Pool Editor"],
      verificationChecks: ["Ensure non-empty application label"]
    }
  ),

  // Core Package-Targeted Example preserved cleanly
  defineEntry(
    {
      id: "fossify-music-buffer-tune",
      slug: "fossify-music-buffer-tune",
      title: "Fossify Music — Smooth Seek Buffer Tuning",
      summary: "Package-targeted tuning recipe optimizing ExoPlayer pre-buffer integers for Fossify Music Player.",
      description:
        "Demonstrates package-targeted recipe matching. Adjusts integer buffer thresholds for org.fossify.musicplayer builds.",
      category: "performance",
      version: "2.0.0",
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
        "Increases playback buffer duration constant in integers resources"
      ],
      warnings: [
        "Strictly compatible only with org.fossify.musicplayer within version codes 10–500."
      ],
      limitations: [
        "Incompatible with other media apps."
      ],
      previewScreenshots: [
        {
          title: "Seek Latency",
          subtitle: "Pre-buffer thresholds",
          beforeLabel: "Default 1500ms",
          afterLabel: "Tuned 3500ms",
          accentHex: "#34D399"
        }
      ],
      updatedAt: "2026-12-10T12:00:00Z"
    },
    {
      schemaVersion: 1,
      modificationId: "fossify-music-buffer-tune",
      recipeVersion: "2.0.0",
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
        }
      ],
      requiredDependencies: ["ARSC Resource Editor"],
      verificationChecks: ["Verify resource table consistency"]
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
