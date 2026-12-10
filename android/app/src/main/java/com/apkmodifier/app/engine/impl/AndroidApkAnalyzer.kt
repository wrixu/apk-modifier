package com.apkmodifier.app.engine.impl

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import com.apkmodifier.app.engine.interfaces.ApkAnalyzer
import com.apkmodifier.app.engine.model.ApkAnalysisResult
import com.apkmodifier.app.engine.model.ApkAnalysisStatus
import com.apkmodifier.app.engine.model.ApkSignatureInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.UUID

class AndroidApkAnalyzer(
    private val context: Context
) : ApkAnalyzer {

    override suspend fun analyze(
        apkFile: File,
        sourceUri: String?,
        displayName: String?
    ): ApkAnalysisResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val resolvedName = displayName?.takeIf { it.isNotBlank() } ?: apkFile.name
        val summary = ApkArchiveInspector.inspect(apkFile)

        if (!summary.isValidZip) {
            return@withContext ApkAnalysisResult(
                id = UUID.randomUUID().toString(),
                fileName = resolvedName,
                localFilePath = apkFile.absolutePath,
                sourceUri = sourceUri,
                fileSizeBytes = apkFile.length(),
                fileSha256 = summary.fileSha256,
                packageName = null,
                appLabel = null,
                versionName = null,
                versionCode = null,
                minSdk = null,
                targetSdk = null,
                signatureInfo = ApkSignatureInfo(
                    isSigned = false,
                    schemeSummary = "Invalid archive"
                ),
                hasAndroidManifest = false,
                hasResourcesArsc = false,
                dexCount = 0,
                archiveEntryCount = 0,
                nativeAbis = emptyList(),
                permissions = emptyList(),
                status = ApkAnalysisStatus.INVALID_ARCHIVE,
                errorMessage = summary.errorMessage ?: "Not a valid APK/ZIP archive.",
                analyzedAtEpochMs = now
            )
        }

        if (!summary.hasAndroidManifest) {
            return@withContext ApkAnalysisResult(
                id = UUID.randomUUID().toString(),
                fileName = resolvedName,
                localFilePath = apkFile.absolutePath,
                sourceUri = sourceUri,
                fileSizeBytes = apkFile.length(),
                fileSha256 = summary.fileSha256,
                packageName = null,
                appLabel = null,
                versionName = null,
                versionCode = null,
                minSdk = null,
                targetSdk = null,
                signatureInfo = buildSignatureFallback(summary),
                hasAndroidManifest = false,
                hasResourcesArsc = summary.hasResourcesArsc,
                dexCount = summary.dexCount,
                archiveEntryCount = summary.archiveEntryCount,
                nativeAbis = summary.nativeAbis,
                permissions = emptyList(),
                status = ApkAnalysisStatus.INVALID_ARCHIVE,
                errorMessage = "Archive does not contain AndroidManifest.xml.",
                analyzedAtEpochMs = now
            )
        }

        val pm = context.packageManager
        val packageInfo = readArchivePackageInfo(pm, apkFile.absolutePath)

        val appInfo = packageInfo?.applicationInfo
        if (appInfo != null) {
            appInfo.sourceDir = apkFile.absolutePath
            appInfo.publicSourceDir = apkFile.absolutePath
        }

        val appLabel = runCatching {
            appInfo?.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() }
        }.getOrNull()

        val versionCode = packageInfo?.let {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) it.longVersionCode
            else @Suppress("DEPRECATION") it.versionCode.toLong()
        }

        val minSdk = appInfo?.minSdkVersion?.takeIf { it > 0 }
        val targetSdk = appInfo?.targetSdkVersion?.takeIf { it > 0 }
        val permissions = packageInfo?.requestedPermissions?.toList().orEmpty()
        val signatureInfo = extractSignatureInfo(packageInfo, summary)

        val status = when {
            packageInfo == null -> ApkAnalysisStatus.PARTIAL
            packageInfo.packageName.isNullOrBlank() -> ApkAnalysisStatus.PARTIAL
            else -> ApkAnalysisStatus.ANALYZED
        }

        ApkAnalysisResult(
            id = UUID.randomUUID().toString(),
            fileName = resolvedName,
            localFilePath = apkFile.absolutePath,
            sourceUri = sourceUri,
            fileSizeBytes = apkFile.length(),
            fileSha256 = summary.fileSha256,
            packageName = packageInfo?.packageName,
            appLabel = appLabel,
            versionName = packageInfo?.versionName,
            versionCode = versionCode,
            minSdk = minSdk,
            targetSdk = targetSdk,
            signatureInfo = signatureInfo,
            hasAndroidManifest = summary.hasAndroidManifest,
            hasResourcesArsc = summary.hasResourcesArsc,
            dexCount = summary.dexCount,
            archiveEntryCount = summary.archiveEntryCount,
            nativeAbis = summary.nativeAbis,
            permissions = permissions,
            status = status,
            errorMessage = if (packageInfo == null) {
                "Archive structure verified, but PackageManager could not parse compiled AndroidManifest metadata."
            } else null,
            analyzedAtEpochMs = now
        )
    }

    @Suppress("DEPRECATION")
    private fun readArchivePackageInfo(pm: PackageManager, path: String): PackageInfo? {
        return runCatching {
            val baseFlags = PackageManager.GET_PERMISSIONS or PackageManager.GET_META_DATA
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(
                    path,
                    PackageManager.PackageInfoFlags.of(
                        (baseFlags or PackageManager.GET_SIGNING_CERTIFICATES).toLong()
                    )
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageArchiveInfo(path, baseFlags or PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                pm.getPackageArchiveInfo(path, baseFlags or PackageManager.GET_SIGNATURES)
            }
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun extractSignatureInfo(
        packageInfo: PackageInfo?,
        summary: ArchiveInspectionSummary
    ): ApkSignatureInfo {
        val signatures: Array<Signature>? = if (packageInfo != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo.signingInfo?.apkContentsSigners
                    ?: packageInfo.signingInfo?.signingCertificateHistory
            } else {
                packageInfo.signatures
            }
        } else null

        if (!signatures.isNullOrEmpty()) {
            val firstBytes = signatures[0].toByteArray()
            val certSha256 = ApkArchiveInspector.sha256Bytes(firstBytes)
            val cert = runCatching {
                CertificateFactory.getInstance("X.509")
                    .generateCertificate(ByteArrayInputStream(firstBytes)) as? X509Certificate
            }.getOrNull()

            val schemes = buildList {
                if (summary.hasMetaInfSignatureFiles) add("v1 JAR")
                if (summary.hasApkSigBlockV2OrV3) add("v2/v3 APK Signature")
            }.ifEmpty { listOf("Verified Certificate") }

            return ApkSignatureInfo(
                isSigned = true,
                schemeSummary = schemes.joinToString(" + "),
                certSha256 = certSha256,
                certSubject = cert?.subjectX500Principal?.name,
                issuer = cert?.issuerX500Principal?.name,
                certificateCount = signatures.size
            )
        }

        return buildSignatureFallback(summary)
    }

    private fun buildSignatureFallback(summary: ArchiveInspectionSummary): ApkSignatureInfo {
        val schemes = buildList {
            if (summary.hasMetaInfSignatureFiles) add("v1 JAR metadata")
            if (summary.hasApkSigBlockV2OrV3) add("v2/v3 Signature Block")
        }
        return if (schemes.isNotEmpty()) {
            ApkSignatureInfo(
                isSigned = true,
                schemeSummary = schemes.joinToString(" + "),
                certSha256 = null,
                certSubject = null,
                issuer = null,
                certificateCount = 0
            )
        } else {
            ApkSignatureInfo(
                isSigned = false,
                schemeSummary = "Unsigned",
                certificateCount = 0
            )
        }
    }
}
