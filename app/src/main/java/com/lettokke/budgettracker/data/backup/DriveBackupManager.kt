package com.lettokke.budgettracker.data.backup

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.Scope
import com.lettokke.budgettracker.data.repository.BudgetRepository
import com.lettokke.budgettracker.domain.logic.BackupMerger
import com.lettokke.budgettracker.domain.logic.BackupPayload
import com.lettokke.budgettracker.domain.logic.BudgetSettingsRecord
import com.lettokke.budgettracker.domain.logic.TransactionRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

sealed class BackupSyncOutcome {
    data class Success(
        val message: String,
        val uploaded: Boolean,
        val addedCount: Int,
        val updatedCount: Int,
        val deletedCount: Int
    ) : BackupSyncOutcome()

    data class NeedsConsent(val intent: Intent) : BackupSyncOutcome()
    data class NotSignedIn(val message: String = "Sign in with Google to enable Drive backup.") : BackupSyncOutcome()
    data class Offline(val message: String = "Offline — data saved safely on this phone.") : BackupSyncOutcome()
    data class Error(val message: String) : BackupSyncOutcome()
}

class DriveBackupManager(
    private val context: Context,
    private val repository: BudgetRepository,
    private val driveClient: GoogleDriveClient = GoogleDriveClient()
) {
    private val mutex = Mutex()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun getSignInClient(): GoogleSignInClient {
        val options = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestScopes(Scope(GoogleDriveClient.DRIVE_APPDATA_SCOPE))
            .build()
        return GoogleSignIn.getClient(context, options)
    }

    fun getSignedInEmail(): String? =
        GoogleSignIn.getLastSignedInAccount(context)?.email

    fun isOnline(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    suspend fun syncAndMerge(restoreOnlyLabel: Boolean = false): BackupSyncOutcome =
        mutex.withLock {
            withContext(Dispatchers.IO) {
                val account = GoogleSignIn.getLastSignedInAccount(context)?.account
                if (account == null) {
                    repository.updateSyncResult("Sign in required for Drive backup")
                    return@withContext BackupSyncOutcome.NotSignedIn()
                }
                repository.setSignedInEmail(account.name)

                if (!isOnline()) {
                    repository.updateSyncResult("Offline — waiting for internet")
                    return@withContext BackupSyncOutcome.Offline()
                }

                val accessToken = try {
                    GoogleAuthUtil.getToken(
                        context,
                        account,
                        "oauth2:${GoogleDriveClient.DRIVE_APPDATA_SCOPE}"
                    )
                } catch (e: UserRecoverableAuthException) {
                    repository.updateSyncResult("Google Drive permission needed")
                    val intent = e.intent
                    return@withContext if (intent != null) {
                        BackupSyncOutcome.NeedsConsent(intent)
                    } else {
                        BackupSyncOutcome.Error("Drive permission required. Please sign in again.")
                    }
                } catch (e: Exception) {
                    val msg = e.message ?: "Failed to get Google Drive token"
                    repository.updateSyncResult("Auth error: $msg")
                    return@withContext BackupSyncOutcome.Error(msg)
                }

                try {
                    // Always download & merge remote FIRST so a stale or empty phone never overwrites newer data.
                    val remoteFile = driveClient.downloadBackup(accessToken)
                    val remotePayload = remoteFile?.jsonContent?.let { raw ->
                        runCatching { json.decodeFromString<BackupPayload>(raw) }.getOrNull()
                    }

                    // Safety check: if remote file exists but failed to parse, refuse to overwrite it blindly.
                    if (remoteFile != null && remotePayload == null) {
                        val msg = "Existing Drive backup could not be read; refused to overwrite it."
                        repository.updateSyncResult(msg)
                        return@withContext BackupSyncOutcome.Error(msg)
                    }

                    val now = System.currentTimeMillis()
                    val deviceId = repository.getOrCreateDeviceId()
                    val localTransactions = repository.getAllTransactionsIncludingDeleted()
                        .map { TransactionRecord.fromDomain(it) }
                    val localSettings = BudgetSettingsRecord.fromDomain(repository.getBudgetSettings())

                    val localPayload = BackupPayload(
                        schemaVersion = BackupPayload.CURRENT_SCHEMA_VERSION,
                        exportedAt = now,
                        deviceId = deviceId,
                        transactions = localTransactions,
                        settings = localSettings
                    )

                    val mergeResult = BackupMerger.merge(
                        local = localPayload,
                        remote = remotePayload,
                        nowMs = now
                    )

                    // Apply remote additions/updates/deletions (tombstones) locally
                    if (mergeResult.localToUpsert.isNotEmpty()) {
                        repository.upsertMergedTransactions(mergeResult.localToUpsert)
                    }
                    repository.applyMergedSettings(mergeResult.mergedSettings)

                    var uploaded = false
                    if (mergeResult.shouldUploadToRemote) {
                        val serialized = json.encodeToString(BackupPayload.serializer(), mergeResult.mergedPayload)
                        driveClient.uploadBackup(accessToken, remoteFile?.fileId, serialized)
                        uploaded = true
                    }

                    val summary = buildSummaryMessage(
                        restoreOnlyLabel = restoreOnlyLabel,
                        hadRemote = remotePayload != null,
                        uploaded = uploaded,
                        added = mergeResult.addedFromRemoteCount,
                        updated = mergeResult.updatedFromRemoteCount,
                        deleted = mergeResult.deletedFromRemoteCount
                    )

                    repository.updateSyncResult(
                        status = summary,
                        lastBackupTimeMs = now,
                        lastRemoteExportedAtMs = mergeResult.mergedPayload.exportedAt
                    )

                    BackupSyncOutcome.Success(
                        message = summary,
                        uploaded = uploaded,
                        addedCount = mergeResult.addedFromRemoteCount,
                        updatedCount = mergeResult.updatedFromRemoteCount,
                        deletedCount = mergeResult.deletedFromRemoteCount
                    )
                } catch (e: DriveApiException) {
                    if (e.statusCode == 401) {
                        runCatching { GoogleAuthUtil.clearToken(context, accessToken) }
                    }
                    val msg = if (e.statusCode == 403) {
                        "Drive API access denied (403). Verify Drive API is enabled & OAuth SHA-1 matches."
                    } else {
                        e.message ?: "Google Drive error (${e.statusCode})"
                    }
                    repository.updateSyncResult(msg)
                    BackupSyncOutcome.Error(msg)
                } catch (e: Exception) {
                    val msg = e.message ?: "Backup failed"
                    repository.updateSyncResult("Backup error: $msg")
                    BackupSyncOutcome.Error(msg)
                }
            }
        }

    private fun buildSummaryMessage(
        restoreOnlyLabel: Boolean,
        hadRemote: Boolean,
        uploaded: Boolean,
        added: Int,
        updated: Int,
        deleted: Int
    ): String {
        val parts = mutableListOf<String>()
        if (added > 0) parts.add("$added added")
        if (updated > 0) parts.add("$updated updated")
        if (deleted > 0) parts.add("$deleted deleted")

        return when {
            restoreOnlyLabel && !hadRemote -> "No backup found on Google Drive yet."
            parts.isNotEmpty() && uploaded -> "Synced (${parts.joinToString(", ")}) & uploaded backup."
            parts.isNotEmpty() -> "Restored (${parts.joinToString(", ")})."
            uploaded -> "Backup uploaded to Google Drive."
            else -> "Already up to date."
        }
    }
}
