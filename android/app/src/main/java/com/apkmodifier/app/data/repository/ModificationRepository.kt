package com.apkmodifier.app.data.repository

import com.apkmodifier.app.core.network.NetworkMonitor
import com.apkmodifier.app.core.security.SafeFileHandler
import com.apkmodifier.app.data.local.db.CachedModificationDao
import com.apkmodifier.app.data.local.db.CachedModificationEntity
import com.apkmodifier.app.data.local.prefs.UserPreferencesRepository
import com.apkmodifier.app.data.remote.CompatibilityCheckRequestDto
import com.apkmodifier.app.data.remote.CompatibilityCheckResponseDto
import com.apkmodifier.app.data.remote.NetworkClientFactory
import com.apkmodifier.app.engine.model.ApkAnalysisResult
import com.apkmodifier.app.engine.model.ModificationMetadata
import com.apkmodifier.app.engine.model.ModificationRecipe
import com.apkmodifier.app.engine.validation.RecipeSchemaValidator
import com.apkmodifier.app.engine.validation.RecipeValidationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

data class CachedModificationItem(
    val metadata: ModificationMetadata,
    val isDownloadedOffline: Boolean,
    val cachedRecipe: ModificationRecipe?
)

sealed interface CatalogSyncResult {
    data class Synced(val totalCount: Int, val catalogVersion: String) : CatalogSyncResult
    data object SkippedOffline : CatalogSyncResult
    data class Failed(val message: String) : CatalogSyncResult
}

class ModificationRepository(
    private val dao: CachedModificationDao,
    private val prefsRepository: UserPreferencesRepository,
    private val networkMonitor: NetworkMonitor,
    private val safeFileHandler: SafeFileHandler,
    private val okHttpClient: OkHttpClient = NetworkClientFactory.createOkHttpClient()
) {
    private val json = NetworkClientFactory.json

    val modifications: Flow<List<CachedModificationItem>> = dao.observeAll().map { rows ->
        rows.mapNotNull { row -> mapEntityToItem(row) }
    }

    val featuredModifications: Flow<List<CachedModificationItem>> = dao.observeFeatured().map { rows ->
        rows.mapNotNull { row -> mapEntityToItem(row) }
    }

    val downloadedOfflineCount: Flow<Int> = dao.observeOfflineDownloadedCount()

    fun observeModification(id: String): Flow<CachedModificationItem?> = dao.observeById(id).map { row ->
        row?.let(::mapEntityToItem)
    }

    suspend fun syncCatalog(): CatalogSyncResult = withContext(Dispatchers.IO) {
        val prefs = prefsRepository.preferencesFlow.first()
        if (prefs.offlineModeForced || !networkMonitor.isConnected.value) {
            return@withContext CatalogSyncResult.SkippedOffline
        }

        runCatching {
            val api = NetworkClientFactory.createCatalogApi(prefs.apiBaseUrl, okHttpClient)
            val response = api.getCatalog()
            if (!response.success || response.data == null) {
                error(response.error?.message ?: "Catalog sync failed with empty response.")
            }

            val now = System.currentTimeMillis()
            val items = response.data.items
            val entities = items.map { metadata ->
                val existing = dao.getById(metadata.id)
                val keepOfflineRecipe =
                    existing != null &&
                        existing.isDownloadedOffline &&
                        existing.recipeSha256 == metadata.recipeSha256 &&
                        !existing.recipeJson.isNullOrBlank()

                CachedModificationEntity(
                    id = metadata.id,
                    title = metadata.title,
                    summary = metadata.summary,
                    category = metadata.category.name,
                    isFeatured = metadata.isFeatured,
                    version = metadata.version,
                    targetPackagesText = metadata.compatibility.targetPackages.joinToString(","),
                    metadataJson = json.encodeToString(ModificationMetadata.serializer(), metadata),
                    recipeJson = if (keepOfflineRecipe) existing?.recipeJson else null,
                    recipeSha256 = metadata.recipeSha256,
                    isDownloadedOffline = keepOfflineRecipe,
                    updatedAt = metadata.updatedAt,
                    syncedAtEpochMs = now
                )
            }

            dao.upsertAll(entities)
            if (entities.isNotEmpty()) {
                dao.deleteRemovedRemoteEntries(entities.map { it.id })
            }
            val version = response.meta?.catalogVersion ?: "1.0"
            prefsRepository.recordCatalogSync(version, now)
            CatalogSyncResult.Synced(totalCount = entities.size, catalogVersion = version)
        }.getOrElse { ex ->
            CatalogSyncResult.Failed(ex.message ?: "Unable to connect to catalog server.")
        }
    }

    suspend fun downloadRecipeForOffline(modificationId: String): Result<ModificationRecipe> =
        withContext(Dispatchers.IO) {
            val prefs = prefsRepository.preferencesFlow.first()
            if (prefs.offlineModeForced || !networkMonitor.isConnected.value) {
                return@withContext Result.failure(
                    IllegalStateException("Offline mode is active. Connect to download recipe packages.")
                )
            }

            runCatching {
                val api = NetworkClientFactory.createCatalogApi(prefs.apiBaseUrl, okHttpClient)
                val response = api.getModificationRecipe(modificationId)
                val recipe = if (response.success && response.data != null) {
                    response.data
                } else {
                    error(response.error?.message ?: "Failed to fetch modification recipe.")
                }

                val cachedMeta = dao.getById(modificationId)?.let {
                    runCatching { json.decodeFromString<ModificationMetadata>(it.metadataJson) }.getOrNull()
                }
                if (cachedMeta != null && cachedMeta.recipeSha256 != recipe.sha256) {
                    error("Recipe integrity check failed: SHA-256 mismatch against catalog manifest.")
                }

                when (val validation = RecipeSchemaValidator.validate(recipe)) {
                    is RecipeValidationResult.Invalid -> {
                        error("Recipe rejected by schema security validator: ${validation.reasons.joinToString()}")
                    }
                    RecipeValidationResult.Valid -> Unit
                }

                val recipeJson = json.encodeToString(ModificationRecipe.serializer(), recipe)
                safeFileHandler.saveRecipeJson(modificationId, recipeJson)
                dao.updateRecipePayload(modificationId, recipeJson, downloaded = true)
                recipe
            }
        }

    suspend fun getOrFetchRecipe(modificationId: String): Result<ModificationRecipe> =
        withContext(Dispatchers.IO) {
            val entity = dao.getById(modificationId)
            val cachedJson = entity?.recipeJson
            if (!cachedJson.isNullOrBlank()) {
                val decoded = runCatching {
                    json.decodeFromString<ModificationRecipe>(cachedJson)
                }.getOrNull()
                if (decoded != null) {
                    return@withContext Result.success(decoded)
                }
            }
            downloadRecipeForOffline(modificationId)
        }

    suspend fun checkServerCompatibility(apk: ApkAnalysisResult): Result<CompatibilityCheckResponseDto> =
        withContext(Dispatchers.IO) {
            val pkg = apk.packageName
                ?: return@withContext Result.failure(IllegalStateException("Package name unavailable"))
            val prefs = prefsRepository.preferencesFlow.first()
            if (prefs.offlineModeForced || !networkMonitor.isConnected.value) {
                return@withContext Result.failure(IllegalStateException("Offline"))
            }
            runCatching {
                val api = NetworkClientFactory.createCatalogApi(prefs.apiBaseUrl, okHttpClient)
                val resp = api.checkCompatibility(
                    CompatibilityCheckRequestDto(
                        packageName = pkg,
                        versionCode = apk.versionCode,
                        minSdk = apk.minSdk
                    )
                )
                if (resp.success && resp.data != null) resp.data
                else error(resp.error?.message ?: "Server compatibility check failed")
            }
        }

    suspend fun clearOfflineRecipeCache() = withContext(Dispatchers.IO) {
        safeFileHandler.clearRecipeCache()
        dao.clearDownloadedRecipes()
    }

    private fun mapEntityToItem(entity: CachedModificationEntity): CachedModificationItem? {
        val metadata = runCatching {
            json.decodeFromString<ModificationMetadata>(entity.metadataJson)
        }.getOrNull() ?: return null

        val recipe = entity.recipeJson?.let { raw ->
            runCatching { json.decodeFromString<ModificationRecipe>(raw) }.getOrNull()
        }

        return CachedModificationItem(
            metadata = metadata,
            isDownloadedOffline = entity.isDownloadedOffline && recipe != null,
            cachedRecipe = recipe
        )
    }
}
