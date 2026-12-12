package com.example.gstbilling.utils

import com.example.gstbilling.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder

@Serializable
data class CloudSyncStatus(
    val isSyncing: Boolean = false,
    val lastSuccess: Boolean? = null,
    val message: String = "Not configured",
    val lastSyncedAt: Long = 0L,
    val revision: Long = 0L
)

@Serializable
data class CloudSyncResponseEnvelope(
    val ok: Boolean = false,
    val revision: Long = 0L,
    val updatedAt: Long = 0L,
    val message: String = "",
    val data: BackupBundle? = null
)

sealed class CloudSyncOutcome<out T> {
    data class Success<T>(val value: T, val revision: Long = 0L, val message: String = "Synced") : CloudSyncOutcome<T>()
    data class Error(val reason: String) : CloudSyncOutcome<Nothing>()
}

/**
 * Self-hosted Cloud Sync REST client.
 * Communicates with the user's own PHP or Node.js sync endpoint using Bearer token auth.
 */
object CloudSyncManager {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val workspaceRegex = Regex("^[a-zA-Z0-9_-]{3,40}$")
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 20_000

    fun validateSettings(settings: CloudSyncSettings): String? {
        val urlText = settings.serverUrl.trim()
        if (urlText.isBlank()) return "Enter your Cloud Sync Server URL"
        val uri = runCatching { URI(urlText) }.getOrNull() ?: return "Invalid Server URL format"
        val scheme = uri.scheme?.lowercase()
        if (scheme != "https" && scheme != "http") {
            return "Server URL must start with https:// or http://"
        }
        if (uri.host.isNullOrBlank()) return "Server URL must include a valid domain or host"
        val workspace = settings.workspaceId.trim()
        if (!workspaceRegex.matches(workspace)) {
            return "Workspace ID must be 3–40 characters (letters, numbers, _ or -)"
        }
        if (settings.apiKey.trim().length < 8) {
            return "Secret API Key must be at least 8 characters"
        }
        return null
    }

    private fun buildEndpointUrl(settings: CloudSyncSettings): String {
        val base = settings.serverUrl.trim()
        val encodedWs = URLEncoder.encode(settings.workspaceId.trim(), "UTF-8")
        val separator = if (base.contains("?")) "&" else "?"
        return "${base}${separator}workspace=${encodedWs}"
    }

    suspend fun pullSnapshot(settings: CloudSyncSettings): CloudSyncOutcome<BackupBundle?> = withContext(Dispatchers.IO) {
        validateSettings(settings)?.let { return@withContext CloudSyncOutcome.Error(it) }
        var conn: HttpURLConnection? = null
        try {
            val endpoint = buildEndpointUrl(settings)
            conn = (URI(endpoint).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Authorization", "Bearer ${settings.apiKey.trim()}")
                setRequestProperty("X-Sync-Workspace", settings.workspaceId.trim())
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { s ->
                BufferedReader(InputStreamReader(s, Charsets.UTF_8)).use { it.readText() }
            }.orEmpty()

            if (code == 404) {
                return@withContext CloudSyncOutcome.Success(null, 0L, "New cloud workspace initialized")
            }
            if (code == 401 || code == 403) {
                return@withContext CloudSyncOutcome.Error("Authentication failed (HTTP $code). Check your Secret API Key.")
            }
            if (code !in 200..299) {
                return@withContext CloudSyncOutcome.Error("Server returned HTTP $code: ${body.take(140)}")
            }
            if (body.isBlank()) {
                return@withContext CloudSyncOutcome.Success(null, 0L, "Cloud workspace is empty")
            }
            val envelope = runCatching { json.decodeFromString<CloudSyncResponseEnvelope>(body) }.getOrNull()
            if (envelope != null && envelope.ok) {
                CloudSyncOutcome.Success(envelope.data, envelope.revision, envelope.message.ifBlank { "Pulled rev #${envelope.revision}" })
            } else {
                // Fallback: allow raw BackupBundle JSON if custom server returns bundle directly
                val directBundle = runCatching { json.decodeFromString<BackupBundle>(body) }.getOrNull()
                if (directBundle != null) {
                    CloudSyncOutcome.Success(directBundle, directBundle.revision, "Pulled rev #${directBundle.revision}")
                } else {
                    CloudSyncOutcome.Error(envelope?.message?.ifBlank { "Invalid JSON response from sync server" } ?: "Invalid JSON response from sync server")
                }
            }
        } catch (e: Exception) {
            CloudSyncOutcome.Error("Sync connection failed: ${e.localizedMessage ?: e.javaClass.simpleName}")
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun pushSnapshot(settings: CloudSyncSettings, bundle: BackupBundle): CloudSyncOutcome<Long> = withContext(Dispatchers.IO) {
        validateSettings(settings)?.let { return@withContext CloudSyncOutcome.Error(it) }
        var conn: HttpURLConnection? = null
        try {
            val endpoint = buildEndpointUrl(settings)
            val payload = json.encodeToString(bundle)
            conn = (URI(endpoint).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Authorization", "Bearer ${settings.apiKey.trim()}")
                setRequestProperty("X-Sync-Workspace", settings.workspaceId.trim())
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload)
                writer.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { s ->
                BufferedReader(InputStreamReader(s, Charsets.UTF_8)).use { it.readText() }
            }.orEmpty()

            if (code == 401 || code == 403) {
                return@withContext CloudSyncOutcome.Error("Authentication failed (HTTP $code). Check your Secret API Key.")
            }
            if (code !in 200..299) {
                return@withContext CloudSyncOutcome.Error("Upload failed (HTTP $code): ${body.take(140)}")
            }
            val envelope = runCatching { json.decodeFromString<CloudSyncResponseEnvelope>(body) }.getOrNull()
            val newRev = envelope?.revision?.takeIf { it > 0 } ?: bundle.revision
            CloudSyncOutcome.Success(newRev, newRev, envelope?.message?.ifBlank { "Synced rev #$newRev" } ?: "Synced rev #$newRev")
        } catch (e: Exception) {
            CloudSyncOutcome.Error("Upload failed: ${e.localizedMessage ?: e.javaClass.simpleName}")
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Merges a local BackupBundle and a remote BackupBundle cleanly across multiple users/devices.
     * - Respects deletion tombstones (`deletedIds`) so deleted items don't resurrect.
     * - For timestamped entities (bills, users), keeps the newer `updatedAt`.
     * - For other records, prefers remote when remote.exportedAt > local.exportedAt on ID conflict,
     *   while preserving all non-conflicting local records.
     */
    fun mergeBundles(local: BackupBundle, remote: BackupBundle): BackupBundle {
        val mergedDeleted = mutableMapOf<String, Long>()
        local.deletedIds.forEach { (k, ts) -> mergedDeleted[k] = maxOf(mergedDeleted[k] ?: 0L, ts) }
        remote.deletedIds.forEach { (k, ts) -> mergedDeleted[k] = maxOf(mergedDeleted[k] ?: 0L, ts) }

        fun isDeleted(prefix: String, id: String, updatedAt: Long = 0L): Boolean {
            val delTs = mergedDeleted["$prefix:$id"] ?: return false
            return updatedAt <= 0L || delTs >= updatedAt
        }

        val remoteNewer = remote.exportedAt >= local.exportedAt

        fun <T> mergeById(
            prefix: String,
            localList: List<T>,
            remoteList: List<T>,
            idOf: (T) -> String,
            tsOf: (T) -> Long = { 0L }
        ): List<T> {
            val map = LinkedHashMap<String, T>()
            localList.forEach { item ->
                val id = idOf(item)
                if (!isDeleted(prefix, id, tsOf(item))) {
                    map[id] = item
                }
            }
            remoteList.forEach { rItem ->
                val id = idOf(rItem)
                val rTs = tsOf(rItem)
                if (isDeleted(prefix, id, rTs)) return@forEach
                val existing = map[id]
                if (existing == null) {
                    map[id] = rItem
                } else {
                    val lTs = tsOf(existing)
                    val takeRemote = if (lTs > 0L || rTs > 0L) rTs >= lTs else remoteNewer
                    if (takeRemote) map[id] = rItem
                }
            }
            return map.values.toList()
        }

        val mergedProfiles = mergeById("profile", local.profiles, remote.profiles, { it.id })
        val mergedBills = mergeById("bill", local.bills, remote.bills, { it.id }, { it.updatedAt })
        val mergedClients = mergeById("client", local.clients, remote.clients, { it.id })
        val mergedProducts = mergeById("product", local.products, remote.products, { it.id })
        val mergedPurchases = mergeById("purchase", local.purchases, remote.purchases, { it.id }, { it.createdAt })
        val mergedExpenses = mergeById("expense", local.expenses, remote.expenses, { it.id }, { it.createdAt })
        val mergedReceipts = mergeById("receipt", local.receipts, remote.receipts, { it.id }, { it.createdAt })
        val mergedCash = mergeById("cash", local.cashEntries, remote.cashEntries, { it.id }, { it.createdAt })
        val mergedRecurring = mergeById("recurring", local.recurring, remote.recurring, { it.id }, { it.createdAt })
        val mergedUsers = mergeById("user", local.users, remote.users, { it.id }, { it.updatedAt })

        return BackupBundle(
            version = local.version,
            revision = maxOf(local.revision, remote.revision) + 1L,
            exportedAt = System.currentTimeMillis(),
            lastModifiedBy = local.lastModifiedBy.ifBlank { remote.lastModifiedBy },
            profiles = mergedProfiles,
            bills = mergedBills,
            clients = mergedClients,
            products = mergedProducts,
            purchases = mergedPurchases,
            expenses = mergedExpenses,
            receipts = mergedReceipts,
            cashEntries = mergedCash,
            recurring = mergedRecurring,
            users = mergedUsers,
            deletedIds = mergedDeleted,
            numberSettings = if (remoteNewer) remote.numberSettings else local.numberSettings,
            stockAlertSettings = if (remoteNewer) remote.stockAlertSettings else local.stockAlertSettings
        )
    }
}
