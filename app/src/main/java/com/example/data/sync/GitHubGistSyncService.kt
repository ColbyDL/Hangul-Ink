package com.example.data.sync

import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

const val BACKUP_FILENAME = "hangul_ink_progress.json"

data class GistFilePayload(
    val content: String
)

data class GistWriteRequest(
    val description: String,
    val public: Boolean = false,
    val files: Map<String, GistFilePayload>
)

data class GistFileResponse(
    val filename: String? = null,
    val content: String? = null
)

data class GistResponse(
    val id: String,
    @Json(name = "html_url") val htmlUrl: String? = null,
    val description: String? = null,
    val files: Map<String, GistFileResponse> = emptyMap()
)

data class HangulBackupPayload(
    val schemaVersion: Int = 2,
    val exportedAtMillis: Long,
    val totalXp: Int,
    val currentStreak: Int,
    val bestStreak: Int,
    val lastStudyDayEpoch: Long,
    val baseIntervalMinutes: Int,
    val againDelayMinutes: Int,
    val easyMultiplier: Float,
    val maxIntervalHours: Int,
    val dailyReviewGoal: Int,
    val newCardsPerBatch: Int = 10,
    val newCardFrequencyMinutes: Int = 60,
    val cards: List<CardBackupItem>
)

data class CardBackupItem(
    val cardId: String,
    val repetitions: Int,
    val intervalMinutes: Double,
    val easeFactor: Double,
    val nextReviewAtMillis: Long,
    val lapses: Int,
    val totalReviews: Int,
    val correctReviews: Int,
    val lastReviewedAtMillis: Long
)

interface GitHubGistApi {
    @GET("gists")
    suspend fun listGists(
        @Header("Authorization") authHeader: String,
        @Header("Accept") accept: String = "application/vnd.github+json"
    ): Response<List<GistResponse>>

    @GET("gists/{gistId}")
    suspend fun getGist(
        @Header("Authorization") authHeader: String,
        @Path("gistId") gistId: String,
        @Header("Accept") accept: String = "application/vnd.github+json"
    ): Response<GistResponse>

    @POST("gists")
    suspend fun createGist(
        @Header("Authorization") authHeader: String,
        @Body request: GistWriteRequest,
        @Header("Accept") accept: String = "application/vnd.github+json"
    ): Response<GistResponse>

    @PATCH("gists/{gistId}")
    suspend fun updateGist(
        @Header("Authorization") authHeader: String,
        @Path("gistId") gistId: String,
        @Body request: GistWriteRequest,
        @Header("Accept") accept: String = "application/vnd.github+json"
    ): Response<GistResponse>
}

sealed interface GitHubSyncOutcome {
    data class PushSuccess(val gistId: String, val gistUrl: String, val cardsCount: Int) : GitHubSyncOutcome
    data class PullSuccess(val payload: HangulBackupPayload, val gistId: String, val gistUrl: String) : GitHubSyncOutcome
    data class Error(val message: String) : GitHubSyncOutcome
}

class GitHubGistSyncService {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val backupAdapter = moshi.adapter(HangulBackupPayload::class.java).indent("  ")

    private val api: GitHubGistApi by lazy {
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()

        Retrofit.Builder()
            .baseUrl("https://api.github.com/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GitHubGistApi::class.java)
    }

    fun serializePayload(payload: HangulBackupPayload): String = backupAdapter.toJson(payload)

    suspend fun pushBackup(
        token: String,
        existingGistId: String,
        payload: HangulBackupPayload
    ): GitHubSyncOutcome {
        val cleanToken = token.trim()
        if (cleanToken.isEmpty()) {
            return GitHubSyncOutcome.Error("Enter a GitHub Personal Access Token with 'gist' scope first.")
        }
        val authHeader = "Bearer $cleanToken"
        val jsonContent = serializePayload(payload)
        val body = GistWriteRequest(
            description = "Hangul Ink SRS Progress & Streak Backup",
            public = false,
            files = mapOf(BACKUP_FILENAME to GistFilePayload(jsonContent))
        )

        return try {
            val targetId = existingGistId.trim().ifEmpty { findExistingBackupGistId(authHeader) }
            val response = if (!targetId.isNullOrEmpty()) {
                api.updateGist(authHeader, targetId, body)
            } else {
                api.createGist(authHeader, body)
            }

            if (response.isSuccessful) {
                val gist = response.body()
                    ?: return GitHubSyncOutcome.Error("GitHub returned an empty response.")
                GitHubSyncOutcome.PushSuccess(
                    gistId = gist.id,
                    gistUrl = gist.htmlUrl ?: "https://gist.github.com/${gist.id}",
                    cardsCount = payload.cards.size
                )
            } else {
                GitHubSyncOutcome.Error(formatHttpError(response.code()))
            }
        } catch (e: Exception) {
            GitHubSyncOutcome.Error("Network error: ${e.localizedMessage ?: "Unable to reach GitHub"}")
        }
    }

    suspend fun pullBackup(
        token: String,
        existingGistId: String
    ): GitHubSyncOutcome {
        val cleanToken = token.trim()
        if (cleanToken.isEmpty()) {
            return GitHubSyncOutcome.Error("Enter a GitHub Personal Access Token with 'gist' scope first.")
        }
        val authHeader = "Bearer $cleanToken"

        return try {
            val targetId = existingGistId.trim().ifEmpty { findExistingBackupGistId(authHeader) }
                ?: return GitHubSyncOutcome.Error("No Hangul Ink backup Gist found on this GitHub account yet.")

            val response = api.getGist(authHeader, targetId)
            if (!response.isSuccessful) {
                return GitHubSyncOutcome.Error(formatHttpError(response.code()))
            }
            val gist = response.body()
                ?: return GitHubSyncOutcome.Error("GitHub returned an empty Gist.")
            val fileContent = gist.files[BACKUP_FILENAME]?.content
                ?: return GitHubSyncOutcome.Error("Gist does not contain $BACKUP_FILENAME.")

            val decoded = backupAdapter.fromJson(fileContent)
                ?: return GitHubSyncOutcome.Error("Backup JSON could not be parsed.")

            GitHubSyncOutcome.PullSuccess(
                payload = decoded,
                gistId = gist.id,
                gistUrl = gist.htmlUrl ?: "https://gist.github.com/${gist.id}"
            )
        } catch (e: Exception) {
            GitHubSyncOutcome.Error("Network error: ${e.localizedMessage ?: "Unable to reach GitHub"}")
        }
    }

    private suspend fun findExistingBackupGistId(authHeader: String): String? {
        val listResponse = api.listGists(authHeader)
        if (!listResponse.isSuccessful) return null
        return listResponse.body()
            ?.firstOrNull { gist -> gist.files.containsKey(BACKUP_FILENAME) }
            ?.id
    }

    private fun formatHttpError(code: Int): String = when (code) {
        401 -> "Authentication failed (401). Check that your GitHub token is valid."
        403 -> "Permission denied (403). Make sure your token has the 'gist' scope."
        404 -> "Backup Gist not found (404). Clear the Gist ID to create a fresh backup."
        422 -> "GitHub rejected the backup payload (422)."
        else -> "GitHub API returned HTTP $code."
    }
}
