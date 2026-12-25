package eu.kanade.tachiyomi.data.sync.service

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import com.google.api.client.auth.oauth2.BearerToken
import com.google.api.client.auth.oauth2.ClientParametersAuthentication
import com.google.api.client.auth.oauth2.Credential
import com.google.api.client.auth.oauth2.TokenResponseException
import com.google.api.client.googleapis.auth.oauth2.GoogleAuthorizationCodeTokenRequest
import com.google.api.client.googleapis.auth.oauth2.GoogleOAuthConstants
import com.google.api.client.googleapis.auth.oauth2.GoogleRefreshTokenRequest
import com.google.api.client.googleapis.auth.oauth2.GoogleTokenResponse
import com.google.api.client.http.InputStreamContent
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import com.google.api.services.drive.Drive
import com.google.api.services.drive.DriveScopes
import com.google.api.services.drive.model.File
import eu.kanade.domain.sync.SyncPreferences
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.data.backup.models.Backup
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import logcat.LogPriority
import logcat.logcat
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import tachiyomi.i18n.sy.SYMR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.IOException
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

class GoogleDriveSyncService(context: Context, json: Json, syncPreferences: SyncPreferences) : SyncService(
    context,
    json,
    syncPreferences,
) {
    constructor(context: Context) : this(
        context,
        Json {
            encodeDefaults = true
            ignoreUnknownKeys = true
        },
        Injekt.get<SyncPreferences>(),
    )

    enum class DeleteSyncDataStatus {
        NOT_INITIALIZED,
        NO_FILES,
        SUCCESS,
        ERROR,
    }

    private val appName = context.stringResource(MR.strings.app_name)

    private val remoteFileName = "${appName}_sync.proto.gz"

    private val googleDriveService = GoogleDriveService(context)

    private val protoBuf: ProtoBuf = Injekt.get()

    override suspend fun doSync(syncData: SyncData): Backup? {
        beforeSync()

        try {
            val remoteSData = pullSyncData()

            if (remoteSData != null) {
                // Get local unique device ID
                val localDeviceId = syncPreferences.uniqueDeviceID()
                val lastSyncDeviceId = remoteSData.deviceId

                // Log the device IDs
                logcat(LogPriority.DEBUG, "SyncService") {
                    "Local device ID: $localDeviceId, Last sync device ID: $lastSyncDeviceId"
                }

                // check if the last sync was done by the same device if so overwrite the remote data with the local data
                return if (lastSyncDeviceId == localDeviceId) {
                    pushSyncData(syncData)
                    syncData.backup
                } else {
                    // Merge the local and remote sync data
                    val mergedSyncData = mergeSyncData(syncData, remoteSData)
                    pushSyncData(mergedSyncData)
                    mergedSyncData.backup
                }
            }

            pushSyncData(syncData)
            return syncData.backup
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, "SyncService") { "Error syncing: ${e.message}" }
            return null
        }
    }

    private suspend fun beforeSync() {
        googleDriveService.refreshToken()
    }

    private fun pullSyncData(): SyncData? {
        val drive = googleDriveService.driveService
            ?: throw Exception(context.stringResource(SYMR.strings.google_drive_not_signed_in))

        val fileList = getAppDataFileList(drive)
        if (fileList.isEmpty()) {
            logcat(LogPriority.INFO) { "No files found in app data" }
            return null
        }

        val gdriveFileId = fileList[0].id
        logcat(LogPriority.DEBUG) { "Google Drive File ID: $gdriveFileId" }

        try {
            drive.files().get(gdriveFileId).executeMediaAsInputStream().use { inputStream ->
                GZIPInputStream(inputStream).use { gzipInputStream ->
                    val byteArray = gzipInputStream.readBytes()
                    val backup = protoBuf.decodeFromByteArray(Backup.serializer(), byteArray)
                    val deviceId = fileList[0].appProperties["deviceId"] ?: ""
                    return SyncData(deviceId = deviceId, backup = backup)
                }
            }
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, throwable = e) { "Error downloading file" }
            throw Exception("Failed to download sync data: ${e.message}", e)
        }
    }

    private suspend fun pushSyncData(syncData: SyncData) {
        val drive = googleDriveService.driveService
            ?: throw Exception(context.stringResource(SYMR.strings.google_drive_not_signed_in))

        val fileList = getAppDataFileList(drive)
        val backup = syncData.backup ?: return

        val byteArray = protoBuf.encodeToByteArray(Backup.serializer(), backup)
        if (byteArray.isEmpty()) {
            throw IllegalStateException(context.stringResource(MR.strings.empty_backup_error))
        }

        PipedOutputStream().use { pos ->
            PipedInputStream(pos).use { pis ->
                withIOContext {
                    launch {
                        GZIPOutputStream(pos).use { gzipOutputStream ->
                            gzipOutputStream.write(byteArray)
                        }
                    }

                    val mediaContent = InputStreamContent("application/octet-stream", pis)

                    if (fileList.isNotEmpty()) {
                        val fileId = fileList[0].id
                        val fileMetadata = File().apply {
                            name = remoteFileName
                            mimeType = "application/octet-stream"
                            appProperties = mapOf("deviceId" to syncData.deviceId)
                        }
                        drive.files().update(fileId, fileMetadata, mediaContent).execute()
                        logcat(LogPriority.DEBUG) {
                            "Updated existing sync data file in Google Drive with file ID: $fileId"
                        }
                    } else {
                        val fileMetadata = File().apply {
                            name = remoteFileName
                            mimeType = "application/octet-stream"
                            parents = listOf("appDataFolder")
                            appProperties = mapOf("deviceId" to syncData.deviceId)
                        }
                        val uploadedFile = drive.files().create(fileMetadata, mediaContent)
                            .setFields("id")
                            .execute()
                        logcat(LogPriority.DEBUG) {
                            "Created new sync data file in Google Drive with file ID: ${uploadedFile.id}"
                        }
                    }
                }
            }
        }
    }

    private fun getAppDataFileList(drive: Drive): MutableList<File> {
        try {
            // Search for the existing file by name in the appData folder
            // KMK -->
            // The file is uploaded as application/octet-stream, and the type Drive stores for it isn't up to us, so
            // match the name alone. If more than one file got created, take the last one written.
            val query = "name = '$remoteFileName'"
            // KMK <--
            val fileList = drive.files()
                .list()
                .setSpaces("appDataFolder")
                .setQ(query)
                // KMK -->
                .setOrderBy("modifiedTime desc")
                // KMK <--
                .setFields("files(id, name, createdTime, appProperties)")
                .execute()
                .files
            logcat { "AppData folder file list: $fileList" }

            return fileList
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, throwable = e) { "Error no sync data found in appData folder" }
            return mutableListOf()
        }
    }

    suspend fun deleteSyncDataFromGoogleDrive(): DeleteSyncDataStatus {
        val drive = googleDriveService.driveService

        if (drive == null) {
            logcat(LogPriority.ERROR) { "Google Drive service not initialized" }
            return DeleteSyncDataStatus.NOT_INITIALIZED
        }
        googleDriveService.refreshToken()

        return withIOContext {
            try {
                val appDataFileList = getAppDataFileList(drive)

                if (appDataFileList.isEmpty()) {
                    this@GoogleDriveSyncService
                        .logcat(LogPriority.DEBUG) { "No sync data file found in appData folder of Google Drive" }
                    DeleteSyncDataStatus.NO_FILES
                } else {
                    for (file in appDataFileList) {
                        drive.files().delete(file.id).execute()
                        this@GoogleDriveSyncService.logcat(
                            LogPriority.DEBUG,
                        ) { "Deleted sync data file in appData folder of Google Drive with file ID: ${file.id}" }
                    }
                    DeleteSyncDataStatus.SUCCESS
                }
            } catch (e: Exception) {
                this@GoogleDriveSyncService.logcat(LogPriority.ERROR, throwable = e) {
                    "Error occurred while interacting with Google Drive"
                }
                DeleteSyncDataStatus.ERROR
            }
        }
    }
}

class GoogleDriveService(private val context: Context) {
    var driveService: Drive? = null
    companion object {
        val CLIENT_ID: String get() = BuildConfig.GOOGLE_DRIVE_CLIENT_ID
        val REDIRECT_URI: String get() = BuildConfig.GOOGLE_DRIVE_REDIRECT
        private const val PKCE_PREFS = "gdrive_oauth_pkce"
        private const val PKCE_VERIFIER_KEY = "code_verifier"
        private const val AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth"
    }
    private val syncPreferences = Injekt.get<SyncPreferences>()

    init {
        initGoogleDriveService()
    }

    private fun generateAndStoreCodeVerifier(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        val verifier = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        context.getSharedPreferences(PKCE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(PKCE_VERIFIER_KEY, verifier)
            .apply()
        return verifier
    }

    private fun consumeCodeVerifier(): String? {
        val prefs = context.getSharedPreferences(PKCE_PREFS, Context.MODE_PRIVATE)
        val verifier = prefs.getString(PKCE_VERIFIER_KEY, null)
        prefs.edit().remove(PKCE_VERIFIER_KEY).apply()
        return verifier
    }

    private fun codeChallengeS256(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    /**
     * Initializes the Google Drive service by obtaining the access token and refresh token from the SyncPreferences
     * and setting up the service using the obtained tokens.
     */
    private fun initGoogleDriveService() {
        val accessToken = syncPreferences.googleDriveAccessToken.get()
        val refreshToken = syncPreferences.googleDriveRefreshToken.get()

        if (accessToken == "" || refreshToken == "") {
            driveService = null
            return
        }

        try {
            setupGoogleDriveService(accessToken, refreshToken)
        } catch (e: IOException) {
            this@GoogleDriveService.logcat(LogPriority.WARN, throwable = e) {
                "Google Drive service unavailable during initialization"
            }
            driveService = null
        }
    }

    /**
     * Launches an Intent to open the user's default browser for Google Drive sign-in.
     */
    fun getSignInIntent(): Intent {
        val authorizationUrl = generateAuthorizationUrl()

        return Intent(Intent.ACTION_VIEW).apply {
            data = Uri.parse(authorizationUrl)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Generates the Android OAuth 2.0 + PKCE (S256) authorization URL for Google Drive.
     */
    private fun generateAuthorizationUrl(): String {
        val verifier = generateAndStoreCodeVerifier()
        val challenge = codeChallengeS256(verifier)
        val scopes = listOf(DriveScopes.DRIVE_FILE, DriveScopes.DRIVE_APPDATA).joinToString(" ")

        return Uri.parse(AUTH_ENDPOINT).buildUpon()
            .appendQueryParameter("client_id", CLIENT_ID)
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", scopes)
            .appendQueryParameter("access_type", "offline")
            .appendQueryParameter("prompt", "consent")
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .build()
            .toString()
    }

    internal suspend fun refreshToken() = withIOContext {
        val refreshToken = syncPreferences.googleDriveRefreshToken.get()

        if (refreshToken == "") {
            throw Exception(context.stringResource(SYMR.strings.google_drive_not_signed_in))
        }

        val jsonFactory: GsonFactory = GsonFactory.getDefaultInstance()

        try {
            val tokenResponse = GoogleRefreshTokenRequest(
                NetHttpTransport(),
                jsonFactory,
                refreshToken,
                CLIENT_ID,
                null,
            ).execute()

            val newAccessToken = tokenResponse.accessToken
                ?: throw IOException("No access token received from Google")
            val newRefreshToken = tokenResponse.refreshToken ?: refreshToken

            syncPreferences.googleDriveAccessToken.set(newAccessToken)
            syncPreferences.googleDriveRefreshToken.set(newRefreshToken)
            setupGoogleDriveService(newAccessToken, newRefreshToken)
        } catch (e: TokenResponseException) {
            if (e.details.error == "invalid_grant") {
                this@GoogleDriveService.logcat(LogPriority.ERROR, throwable = e) {
                    "Refresh token is invalid, prompt user to sign in again"
                }
                syncPreferences.googleDriveAccessToken.set("")
                syncPreferences.googleDriveRefreshToken.set("")
                driveService = null
                throw e.message?.let { Exception(it, e) } ?: Exception("Unknown error", e)
            } else {
                this@GoogleDriveService.logcat(LogPriority.ERROR) { "Failed to refresh access token ${e.message}" }
                throw e.message?.let { Exception(it, e) } ?: Exception("Unknown error", e)
            }
        } catch (e: IOException) {
            this@GoogleDriveService.logcat(LogPriority.ERROR, throwable = e) { "Failed to refresh access token" }
            throw e.message?.let { Exception(it, e) } ?: Exception("Unknown error", e)
        }
    }

    /**
     * Sets up the Google Drive service using the provided access token and refresh token.
     */
    private fun setupGoogleDriveService(accessToken: String, refreshToken: String) {
        val jsonFactory: GsonFactory = GsonFactory.getDefaultInstance()

        val credential = Credential.Builder(BearerToken.authorizationHeaderAccessMethod())
            .setJsonFactory(jsonFactory)
            .setTransport(NetHttpTransport())
            .setTokenServerEncodedUrl(GoogleOAuthConstants.TOKEN_SERVER_URL)
            .setClientAuthentication(ClientParametersAuthentication(CLIENT_ID, null))
            .build()

        credential.accessToken = accessToken
        credential.refreshToken = refreshToken

        driveService = Drive.Builder(
            NetHttpTransport(),
            jsonFactory,
            credential,
        ).setApplicationName(context.stringResource(MR.strings.app_name))
            .build()
    }

    /**
     * Handles the authorization code returned after the user grants Google Drive access.
     */
    fun handleAuthorizationCode(
        authorizationCode: String,
        activity: Activity,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit,
    ) {
        val jsonFactory: GsonFactory = GsonFactory.getDefaultInstance()

        try {
            val codeVerifier = consumeCodeVerifier()
                ?: throw IOException("Missing OAuth PKCE verifier; please try signing in again")
            val tokenResponse: GoogleTokenResponse = GoogleAuthorizationCodeTokenRequest(
                NetHttpTransport(),
                jsonFactory,
                CLIENT_ID,
                null,
                authorizationCode,
                REDIRECT_URI,
            ).setGrantType("authorization_code")
                .set("code_verifier", codeVerifier)
                .execute()

            val accessToken = tokenResponse.accessToken
                ?: throw IOException("No access token received from Google")
            val refreshToken = tokenResponse.refreshToken
                ?: syncPreferences.googleDriveRefreshToken.get().ifBlank { null }
                ?: throw IOException("No refresh token received from Google")

            syncPreferences.googleDriveAccessToken.set(accessToken)
            syncPreferences.googleDriveRefreshToken.set(refreshToken)

            setupGoogleDriveService(accessToken, refreshToken)

            activity.runOnUiThread {
                onSuccess()
            }
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, throwable = e) { "Failed to handle authorization code" }
            activity.runOnUiThread {
                onFailure(e.localizedMessage ?: "Unknown error")
            }
        }
    }
}
