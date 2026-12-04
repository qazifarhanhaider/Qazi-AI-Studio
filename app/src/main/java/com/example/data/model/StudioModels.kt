package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Streaming(val text: String) : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class StudioModuleRoute(val route: String) {
    DASHBOARD("dashboard"),
    STORY_CREATOR("story_creator"),
    CHARACTER_CREATOR("character_creator"),
    IMAGE_GENERATOR("image_generator"),
    VIDEO_GENERATOR("video_generator"),
    VOICE_STUDIO("voice_studio"),
    VIDEO_EDITOR("video_editor"),
    MY_PROJECTS("my_projects"),
    MODEL_MANAGER("model_manager"),
    SETTINGS("settings")
}

@Keep
@IgnoreExtraProperties
data class UserStudioProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Creator",
    val languageCode: String = "en",
    val backendUrl: String = "",
    val allowPaidProviders: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("displayName", displayName.ifBlank { "Creator" }.take(100))
        put("languageCode", if (languageCode == "ur") "ur" else "en")
        put("backendUrl", backendUrl.take(500))
        put("allowPaidProviders", allowPaidProviders)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class StudioProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "Untitled Production",
    val language: String = "en",
    val storyText: String = "",
    val aspectRatio: String = "16:9",
    val targetDurationSec: Long = 60L,
    val totalDurationSec: Long = 0L,
    val workflowStage: String = "draft",
    val sceneCount: Long = 0L,
    val continuityNotes: String = "",
    val exportedVideoPath: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("title", title.ifBlank { "Untitled Production" }.take(160))
        put("language", language.takeIf { it in listOf("en", "ur", "hi") } ?: "en")
        put("storyText", storyText.take(500000))
        put("aspectRatio", aspectRatio.takeIf { it in listOf("16:9", "9:16", "1:1") } ?: "16:9")
        put("targetDurationSec", targetDurationSec.coerceIn(5L, 7200L))
        put("totalDurationSec", totalDurationSec.coerceIn(0L, 7200L))
        put("workflowStage", workflowStage.takeIf { it in listOf("draft", "analyzed", "generating", "editing", "exported") } ?: "draft")
        put("sceneCount", sceneCount.coerceIn(0L, 500L))
        put("continuityNotes", continuityNotes.take(10000))
        put("exportedVideoPath", exportedVideoPath.take(1000))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class StoryScene(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val sceneNumber: Long = 1L,
    val sceneDescription: String = "",
    val characters: List<String> = emptyList(),
    val location: String = "",
    val action: String = "",
    val dialogue: String = "",
    val narration: String = "",
    val camera: String = "",
    val lighting: String = "",
    val backgroundDetails: String = "",
    val previousSceneReference: String = "",
    val imagePrompt: String = "",
    val videoPrompt: String = "",
    val durationSec: Long = 5L,
    val continuitySummary: String = "",
    val approvedImagePath: String = "",
    val generatedVideoPath: String = "",
    val narrationAudioPath: String = "",
    val dialogueAudioPath: String = "",
    val approvalStatus: String = "pending",
    val videoJobId: String = "",
    val videoJobStatus: String = "idle",
    val videoJobError: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String, projectIdValue: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("projectId", projectIdValue)
        put("sceneNumber", sceneNumber.coerceIn(1L, 500L))
        put("sceneDescription", sceneDescription.take(10000))
        put("characters", characters.take(20).map { it.take(120) })
        put("location", location.take(500))
        put("action", action.take(5000))
        put("dialogue", dialogue.take(10000))
        put("narration", narration.take(10000))
        put("camera", camera.take(500))
        put("lighting", lighting.take(500))
        put("backgroundDetails", backgroundDetails.take(2000))
        put("previousSceneReference", previousSceneReference.take(1000))
        put("imagePrompt", imagePrompt.take(5000))
        put("videoPrompt", videoPrompt.take(5000))
        put("durationSec", durationSec.coerceIn(1L, 600L))
        put("continuitySummary", continuitySummary.take(5000))
        put("approvedImagePath", approvedImagePath.take(1000))
        put("generatedVideoPath", generatedVideoPath.take(1000))
        put("narrationAudioPath", narrationAudioPath.take(1000))
        put("dialogueAudioPath", dialogueAudioPath.take(1000))
        put("approvalStatus", approvalStatus.takeIf { it in listOf("pending", "generated", "approved", "rejected") } ?: "pending")
        put("videoJobId", videoJobId.take(200))
        put("videoJobStatus", videoJobStatus.takeIf { it in listOf("idle", "queued", "processing", "completed", "failed") } ?: "idle")
        put("videoJobError", videoJobError.take(2000))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class StudioCharacter(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val name: String = "",
    val appearanceDescription: String = "",
    val clothingDescription: String = "",
    val voiceProfile: String = "",
    val voiceLanguage: String = "en",
    val voiceGender: String = "female",
    val characterHistory: String = "",
    val faceImagePath: String = "",
    val fullBodyImagePath: String = "",
    val approvalStatus: String = "draft",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("projectId", projectId.take(128))
        put("name", name.ifBlank { "Unnamed Character" }.take(120))
        put("appearanceDescription", appearanceDescription.take(5000))
        put("clothingDescription", clothingDescription.take(5000))
        put("voiceProfile", voiceProfile.take(500))
        put("voiceLanguage", voiceLanguage.takeIf { it in listOf("en", "ur", "hi") } ?: "en")
        put("voiceGender", voiceGender.takeIf { it in listOf("female", "male", "neutral") } ?: "female")
        put("characterHistory", characterHistory.take(10000))
        put("faceImagePath", faceImagePath.take(1000))
        put("fullBodyImagePath", fullBodyImagePath.take(1000))
        put("approvalStatus", approvalStatus.takeIf { it in listOf("draft", "approved") } ?: "draft")
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class AiModelProvider(
    @DocumentId val id: String = "",
    val userId: String = "",
    val providerName: String = "",
    val modelName: String = "",
    val capability: String = "story",
    val endpointUrl: String = "",
    val pricingTier: String = "free",
    val usageLimitNote: String = "",
    val providerStatus: String = "ready",
    val lastError: String = "",
    val enabled: Boolean = true,
    val preferred: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("providerName", providerName.ifBlank { "Provider" }.take(120))
        put("modelName", modelName.ifBlank { "default-model" }.take(200))
        put("capability", capability.takeIf { it in listOf("story", "image", "voice", "video") } ?: "story")
        put("endpointUrl", endpointUrl.take(500))
        put("pricingTier", pricingTier.takeIf { it in listOf("free", "freemium", "paid") } ?: "free")
        put("usageLimitNote", usageLimitNote.take(500))
        put("providerStatus", providerStatus.takeIf { it in listOf("ready", "unconfigured", "error", "testing") } ?: "unconfigured")
        put("lastError", lastError.take(1000))
        put("enabled", enabled)
        put("preferred", preferred)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class GenerationJob(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val sceneId: String = "",
    val jobType: String = "image",
    val providerName: String = "",
    val jobStatus: String = "queued",
    val progressPercent: Long = 0L,
    val outputPath: String = "",
    val errorMessage: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("projectId", projectId.ifBlank { "default" }.take(128))
        put("sceneId", sceneId.take(128))
        put("jobType", jobType.takeIf { it in listOf("image", "voice", "video", "export") } ?: "image")
        put("providerName", providerName.ifBlank { "Studio" }.take(120))
        put("jobStatus", jobStatus.takeIf { it in listOf("queued", "processing", "completed", "failed") } ?: "queued")
        put("progressPercent", progressPercent.coerceIn(0L, 100L))
        put("outputPath", outputPath.take(1000))
        put("errorMessage", errorMessage.take(2000))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

data class TimelineClip(
    val sceneId: String,
    val sceneNumber: Int,
    val title: String,
    val imagePath: String,
    val videoPath: String,
    val audioPath: String,
    val subtitleText: String,
    val durationSec: Int,
    val trimStartSec: Float = 0f,
    val trimEndSec: Float = durationSec.toFloat(),
    val transitionType: String = "Crossfade"
)

data class ExportConfig(
    val aspectRatio: String = "16:9",
    val resolution: String = "1080p",
    val includeNarration: Boolean = true,
    val includeSubtitles: Boolean = true,
    val bgMusicPath: String = "",
    val voiceVolume: Float = 1.0f,
    val musicVolume: Float = 0.25f
)
