package com.example.gstbilling.utils

import android.util.Base64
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

@Serializable
data class CloudLoginRequest(
    val username: String,
    val password: String,
    val role: String = ""
)

@Serializable
data class CloudLoginUserDto(
    val id: String = "",
    val username: String = "",
    val displayName: String = "",
    val role: String = "USER"
)

@Serializable
data class CloudLoginResponseEnvelope(
    val ok: Boolean = false,
    val token: String = "",
    val workspace: String = "",
    val user: CloudLoginUserDto? = null,
    val revision: Long = 0L,
    val updatedAt: Long = 0L,
    val message: String = "",
    val data: BackupBundle? = null
)

@Serializable
private data class TeamLinkPayload(
    val u: String = "",
    val w: String = ""
)

data class CloudLoginResult(
    val token: String,
    val workspaceId: String,
    val user: CloudLoginUserDto,
    val revision: Long,
    val message: String,
    val bundle: BackupBundle?
)

sealed class CloudSyncOutcome<out T> {
    data class Success<T>(val value: T, val revision: Long = 0L, val message: String = "Synced") : CloudSyncOutcome<T>()
    data class Error(val reason: String) : CloudSyncOutcome<Nothing>()
}

/**
 * Self-hosted Multi-User Cloud Sync & Team Auth REST client.
 * Communicates with the user's own PHP or Node.js sync endpoint using
 * either Admin master API key or server-signed per-user session tokens.
 */
object CloudSyncManager {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val workspaceRegex = Regex("^[a-zA-Z0-9_-]{3,40}$")
    private val teamLinkRegex = Regex("GSTLINK:[A-Za-z0-9_\\-+/=]+")
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 20_000

    fun normalizeServerUrl(serverUrl: String): String {
        val raw = serverUrl.trim()
        if (raw.isBlank()) return ""
        val uri = runCatching { URI(raw) }.getOrNull() ?: return raw
        val path = uri.path.orEmpty()
        return when {
            path.endsWith("/index.php", ignoreCase = true) ->
                raw.dropLast("index.php".length) + "sync.php"
            path.endsWith("/") && path.length > 1 ->
                raw + "sync.php"
            path.isBlank() || path == "/" ->
                raw.trimEnd('/') + "/sync.php"
            else -> raw
        }
    }

    fun validateServerAndWorkspace(serverUrl: String, workspaceId: String): String? {
        val urlText = normalizeServerUrl(serverUrl)
        if (urlText.isBlank()) return "Enter your SQL Admin Panel Server URL"
        val uri = runCatching { URI(urlText) }.getOrNull() ?: return "Invalid Server URL format"
        val scheme = uri.scheme?.lowercase()
        if (scheme != "https" && scheme != "http") {
            return "Server URL must start with https:// or http://"
        }
        if (uri.host.isNullOrBlank()) return "Server URL must include a valid domain or host"
        val workspace = workspaceId.trim()
        if (!workspaceRegex.matches(workspace)) {
            return "Company Code must be 3–40 characters (letters, numbers, _ or -)"
        }
        return null
    }

    fun validateSettings(settings: CloudSyncSettings): String? {
        validateServerAndWorkspace(settings.serverUrl, settings.workspaceId)?.let { return it }
        if (settings.apiKey.trim().length < 8) {
            return "Session Token or Secret API Key is missing. Please sign in again."
        }
        return null
    }

    /**
     * Generates a safe shareable Team Link Code containing ONLY Server URL + Company Code
     * (never includes any Admin master SYNC_API_KEY).
     */
    fun encodeTeamLinkCode(serverUrl: String, workspaceId: String): String {
        val cleanUrl = normalizeServerUrl(serverUrl)
        val cleanWs = workspaceId.trim().lowercase()
        if (cleanUrl.isBlank() || cleanWs.isBlank()) return ""
        val rawJson = json.encodeToString(TeamLinkPayload(u = cleanUrl, w = cleanWs))
        val encoded = Base64.encodeToString(rawJson.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        return "GSTLINK:$encoded"
    }

    /**
     * Extracts and decodes a Team Link Code even when pasted inside a full WhatsApp/SMS invite message.
     */
    fun decodeTeamLinkCode(input: String): Pair<String, String>? {
        val match = teamLinkRegex.find(input.trim())?.value ?: return null
        val b64 = match.removePrefix("GSTLINK:")
        return runCatching {
            val decodedBytes = Base64.decode(b64, Base64.URL_SAFE or Base64.NO_WRAP)
            val payload = json.decodeFromString<TeamLinkPayload>(String(decodedBytes, Charsets.UTF_8))
            val url = normalizeServerUrl(payload.u)
            val ws = payload.w.trim().lowercase()
            if (validateServerAndWorkspace(url, ws) == null) url to ws else null
        }.getOrNull()
    }

    private fun buildEndpointUrl(serverUrl: String, workspaceId: String, action: String? = null): String {
        val base = normalizeServerUrl(serverUrl)
        val encodedWs = URLEncoder.encode(workspaceId.trim().lowercase(), "UTF-8")
        val separator = if (base.contains("?")) "&" else "?"
        val actionParam = if (!action.isNullOrBlank()) "&action=${URLEncoder.encode(action, "UTF-8")}" else ""
        return "${base}${separator}workspace=${encodedWs}${actionParam}"
    }

    /**
     * Authenticates Admin / Manager / Staff directly against the sync server using
     * the Username & Password created by Admin, and returns a signed workspace session token + full snapshot.
     */
    suspend fun loginWithCredentials(
        serverUrl: String,
        workspaceId: String,
        username: String,
        password: String,
        expectedRole: UserRole?
    ): CloudSyncOutcome<CloudLoginResult> = withContext(Dispatchers.IO) {
        validateServerAndWorkspace(serverUrl, workspaceId)?.let { return@withContext CloudSyncOutcome.Error(it) }
        val cleanUser = username.trim().lowercase()
        if (cleanUser.isBlank() || password.isBlank()) {
            return@withContext CloudSyncOutcome.Error("Enter both Username and Password")
        }

        var conn: HttpURLConnection? = null
        try {
            val endpoint = buildEndpointUrl(serverUrl, workspaceId, action = "login")
            val reqBody = json.encodeToString(
                CloudLoginRequest(
                    username = cleanUser,
                    password = password,
                    role = expectedRole?.name.orEmpty()
                )
            )
            conn = (URI(endpoint).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("X-Sync-Workspace", workspaceId.trim())
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(reqBody)
                writer.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { s ->
                BufferedReader(InputStreamReader(s, Charsets.UTF_8)).use { it.readText() }
            }.orEmpty()

            val envelope = runCatching { json.decodeFromString<CloudLoginResponseEnvelope>(body) }.getOrNull()
            if (code !in 200..299) {
                val serverMsg = envelope?.message?.takeIf { it.isNotBlank() }
                return@withContext CloudSyncOutcome.Error(
                    serverMsg ?: when (code) {
                        401 -> "Invalid username or password"
                        403 -> "Access denied for selected role or account is disabled"
                        404 -> "Workspace not found on server. Ask Admin to sync first."
                        429 -> "Too many failed attempts. Please wait 15 minutes."
                        else -> "Login failed (HTTP $code)"
                    }
                )
            }
            if (envelope == null || !envelope.ok || envelope.token.isBlank() || envelope.user == null) {
                return@withContext CloudSyncOutcome.Error(
                    envelope?.message?.ifBlank { "Server returned an invalid login response. Please update server.js / sync.php." }
                        ?: "Server returned an invalid login response. Please update server.js / sync.php."
                )
            }

            CloudSyncOutcome.Success(
                value = CloudLoginResult(
                    token = envelope.token,
                    workspaceId = envelope.workspace.ifBlank { workspaceId.trim() },
                    user = envelope.user,
                    revision = envelope.revision,
                    message = envelope.message.ifBlank { "Signed in as ${envelope.user.displayName}" },
                    bundle = envelope.data
                ),
                revision = envelope.revision,
                message = envelope.message.ifBlank { "Signed in" }
            )
        } catch (e: Exception) {
            CloudSyncOutcome.Error("Cannot reach sync server: ${e.localizedMessage ?: e.javaClass.simpleName}")
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun pullSnapshot(settings: CloudSyncSettings): CloudSyncOutcome<BackupBundle?> = withContext(Dispatchers.IO) {
        validateSettings(settings)?.let { return@withContext CloudSyncOutcome.Error(it) }
        var conn: HttpURLConnection? = null
        try {
            val endpoint = buildEndpointUrl(settings.serverUrl, settings.workspaceId)
            conn = (URI(endpoint).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Authorization", "Bearer ${settings.apiKey.trim()}")
                setRequestProperty("X-Auth-Token", settings.apiKey.trim())
                setRequestProperty("X-Sync-Workspace", settings.workspaceId.trim().lowercase())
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
                val envMsg = runCatching { json.decodeFromString<CloudSyncResponseEnvelope>(body).message }.getOrNull()
                return@withContext CloudSyncOutcome.Error(
                    envMsg?.takeIf { it.isNotBlank() } ?: "Authentication failed (HTTP $code). Check Secret Key or sign in again."
                )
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
            val endpoint = buildEndpointUrl(settings.serverUrl, settings.workspaceId)
            val payload = json.encodeToString(bundle)
            conn = (URI(endpoint).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Authorization", "Bearer ${settings.apiKey.trim()}")
                setRequestProperty("X-Auth-Token", settings.apiKey.trim())
                setRequestProperty("X-Sync-Workspace", settings.workspaceId.trim().lowercase())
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
                val envMsg = runCatching { json.decodeFromString<CloudSyncResponseEnvelope>(body).message }.getOrNull()
                return@withContext CloudSyncOutcome.Error(
                    envMsg?.takeIf { it.isNotBlank() } ?: "Authentication failed (HTTP $code). Check Secret Key or sign in again."
                )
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
     * - Preserves all bills, clients, products, raw materials, purchases, expenses, receipts, and cash entries
     *   created across Admin, Manager, and Staff devices.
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
        val mergedRawMaterials = mergeById("raw_material", local.rawMaterials, remote.rawMaterials, { it.id }, { it.createdAt })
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
            rawMaterials = mergedRawMaterials,
            deletedIds = mergedDeleted,
            numberSettings = if (remoteNewer) remote.numberSettings else local.numberSettings,
            stockAlertSettings = if (remoteNewer) remote.stockAlertSettings else local.stockAlertSettings
        )
    }
}
