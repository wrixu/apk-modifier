package com.apkmodifier.app.engine.impl.patcher

import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Security
import java.security.cert.X509Certificate
import java.util.Date

data class SigningCredentials(
    val privateKey: PrivateKey,
    val certificates: List<X509Certificate>
)

data class SigningVerificationSummary(
    val isVerified: Boolean,
    val verifiedSchemes: String,
    val certSha256: String?,
    val errors: List<String>
)

/**
 * Real on-device APK signer powered by official AOSP `apksig` (V1 + V2 + V3).
 * Uses a locally generated RSA-2048 workbench certificate stored inside private app storage
 * (or ephemeral memory keystore in isolated JVM test environments).
 */
class ApkSigningService(
    private val keystoreFile: File?
) {
    companion object {
        private const val KEY_ALIAS = "apk_modifier_workbench"
        private const val KEYSTORE_TYPE = "PKCS12"
        private val DEFAULT_STORE_PASS = charArrayOf('a', 'p', 'k', 'm', 'o', 'd', '_', 'w', 'o', 'r', 'k')

        init {
            if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
                Security.addProvider(BouncyCastleProvider())
            }
        }
    }

    fun loadOrCreateCredentials(): SigningCredentials {
        if (keystoreFile != null && keystoreFile.exists() && keystoreFile.length() > 0L) {
            val loaded = runCatching {
                val ks = KeyStore.getInstance(KEYSTORE_TYPE)
                FileInputStream(keystoreFile).use { fis ->
                    ks.load(fis, DEFAULT_STORE_PASS)
                }
                val key = ks.getKey(KEY_ALIAS, DEFAULT_STORE_PASS) as? PrivateKey
                    ?: error("Missing private key in keystore.")
                val chain = ks.getCertificateChain(KEY_ALIAS)
                    ?.filterIsInstance<X509Certificate>()
                    ?.takeIf { it.isNotEmpty() }
                    ?: error("Missing X.509 certificate chain in keystore.")
                SigningCredentials(key, chain)
            }.getOrNull()
            if (loaded != null) return loaded
        }

        val generated = generateSelfSignedRsa2048()
        if (keystoreFile != null) {
            keystoreFile.parentFile?.mkdirs()
            val ks = KeyStore.getInstance(KEYSTORE_TYPE)
            ks.load(null, null)
            ks.setKeyEntry(
                KEY_ALIAS,
                generated.privateKey,
                DEFAULT_STORE_PASS,
                generated.certificates.toTypedArray()
            )
            FileOutputStream(keystoreFile).use { fos ->
                ks.store(fos, DEFAULT_STORE_PASS)
            }
        }
        return generated
    }

    fun signApk(
        inputAlignedApk: File,
        outputSignedApk: File,
        minSdkVersion: Int
    ): SigningVerificationSummary {
        require(inputAlignedApk.exists() && inputAlignedApk.isFile) {
            "Input aligned APK does not exist: ${inputAlignedApk.absolutePath}"
        }
        outputSignedApk.parentFile?.mkdirs()
        if (outputSignedApk.exists()) {
            outputSignedApk.delete()
        }

        val credentials = loadOrCreateCredentials()
        val signerConfig = ApkSigner.SignerConfig.Builder(
            KEY_ALIAS,
            credentials.privateKey,
            credentials.certificates
        ).build()

        val safeMinSdk = minSdkVersion.coerceIn(1, 35)
        val signer = ApkSigner.Builder(listOf(signerConfig))
            .setInputApk(inputAlignedApk)
            .setOutputApk(outputSignedApk)
            .setMinSdkVersion(safeMinSdk)
            .setV1SigningEnabled(true)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(true)
            .setV4SigningEnabled(false)
            .setDebuggableApkPermitted(true)
            .setCreatedBy("APK Modifier Workbench")
            .build()

        signer.sign()
        return verifyApk(outputSignedApk, safeMinSdk)
    }

    fun verifyApk(
        signedApk: File,
        minSdkVersion: Int = 21
    ): SigningVerificationSummary {
        val verifier = ApkVerifier.Builder(signedApk)
            .setMinCheckedPlatformVersion(minSdkVersion.coerceIn(1, 35))
            .build()
        val result = verifier.verify()

        val schemes = buildList {
            if (result.isVerifiedUsingV1Scheme) add("V1")
            if (result.isVerifiedUsingV2Scheme) add("V2")
            if (result.isVerifiedUsingV3Scheme) add("V3")
        }

        val certSha = result.signerCertificates.firstOrNull()?.encoded?.let { der ->
            java.security.MessageDigest.getInstance("SHA-256")
                .digest(der)
                .joinToString("") { "%02x".format(it) }
        }

        return SigningVerificationSummary(
            isVerified = result.isVerified,
            verifiedSchemes = schemes.joinToString(" + ").ifBlank { "None" },
            certSha256 = certSha,
            errors = result.allErrors.map { it.toString() }
        )
    }

    private fun generateSelfSignedRsa2048(): SigningCredentials {
        val keyGen = KeyPairGenerator.getInstance("RSA")
        keyGen.initialize(2048, SecureRandom())
        val pair = keyGen.generateKeyPair()

        val now = System.currentTimeMillis()
        val notBefore = Date(now - 86_400_000L)
        val notAfter = Date(now + 25L * 365L * 86_400_000L)
        val serial = BigInteger(64, SecureRandom()).abs().add(BigInteger.ONE)
        val owner = X500Name("CN=APK Modifier Workbench, OU=LocalSigning, O=APK Modifier, C=US")

        val certBuilder = JcaX509v3CertificateBuilder(
            owner,
            serial,
            notBefore,
            notAfter,
            owner,
            pair.public
        )
        val contentSigner = JcaContentSignerBuilder("SHA256withRSA")
            .build(pair.private)
        val certHolder = certBuilder.build(contentSigner)
        val x509 = JcaX509CertificateConverter()
            .getCertificate(certHolder)

        return SigningCredentials(pair.private, listOf(x509))
    }
}
