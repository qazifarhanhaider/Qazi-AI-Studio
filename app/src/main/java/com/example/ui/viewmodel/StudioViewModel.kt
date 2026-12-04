package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.ai.ExternalProviderAdapters
import com.example.data.ai.FirebaseAiEngine
import com.example.data.firebase.StudioRepository
import com.example.data.media.MediaFileManager
import com.example.data.media.VideoExportPipeline
import com.example.data.model.AiModelProvider
import com.example.data.model.ExportConfig
import com.example.data.model.GenerationJob
import com.example.data.model.StoryScene
import com.example.data.model.StudioCharacter
import com.example.data.model.StudioProject
import com.example.data.model.TimelineClip
import com.example.data.model.UiState
import com.example.data.model.UserStudioProfile
import com.example.data.preferences.SecureCredentialStore
import com.example.localization.StudioLang
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private const val TAG = "StudioViewModel"
private const val STOP_TIMEOUT_MS = 5000L

@OptIn(ExperimentalCoroutinesApi::class)
class StudioViewModel(
    private val currentUserId: String,
    private val currentDisplayName: String,
    private val repository: StudioRepository,
    private val credentialStore: SecureCredentialStore,
    private val aiEngine: FirebaseAiEngine,
    private val externalAdapters: ExternalProviderAdapters,
    private val mediaManager: MediaFileManager,
    private val exportPipeline: VideoExportPipeline
) : ViewModel() {

    private fun <T> Flow<T>.toUiStateFlow(errorFallback: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, errorFallback, root)
                emit(UiState.Error(root.message ?: errorFallback))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val language: StateFlow<StudioLang> = credentialStore.languageFlow
        .map { StudioLang.fromCode(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), StudioLang.EN)

    val activeProjectId: StateFlow<String> = credentialStore.activeProjectIdFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), "")

    val userProfile: StateFlow<UiState<UserStudioProfile?>> =
        repository.observeUserProfile(currentUserId).toUiStateFlow("Failed to load profile")

    val projectsState: StateFlow<UiState<List<StudioProject>>> =
        repository.observeProjects(currentUserId).toUiStateFlow("Failed to load projects")

    val charactersState: StateFlow<UiState<List<StudioCharacter>>> =
        repository.observeCharacters(currentUserId).toUiStateFlow("Failed to load characters")

    val modelsState: StateFlow<UiState<List<AiModelProvider>>> =
        repository.observeModels(currentUserId).toUiStateFlow("Failed to load model registry")

    val jobsState: StateFlow<UiState<List<GenerationJob>>> =
        repository.observeJobs(currentUserId).toUiStateFlow("Failed to load generation jobs")

    val scenesState: StateFlow<UiState<List<StoryScene>>> = activeProjectId
        .flatMapLatest { pid ->
            if (pid.isBlank()) flowOf(emptyList())
            else repository.observeScenes(currentUserId, pid).map { list -> list.sortedBy { it.sceneNumber } }
        }
        .toUiStateFlow("Failed to load scenes")

    private val _storyAnalysisState = MutableStateFlow<UiState<String>>(UiState.Idle)
    val storyAnalysisState: StateFlow<UiState<String>> = _storyAnalysisState.asStateFlow()

    private val _imageGenState = MutableStateFlow<UiState<String>>(UiState.Idle)
    val imageGenState: StateFlow<UiState<String>> = _imageGenState.asStateFlow()

    private val _voiceGenState = MutableStateFlow<UiState<String>>(UiState.Idle)
    val voiceGenState: StateFlow<UiState<String>> = _voiceGenState.asStateFlow()

    private val _videoGenState = MutableStateFlow<UiState<String>>(UiState.Idle)
    val videoGenState: StateFlow<UiState<String>> = _videoGenState.asStateFlow()

    private val _exportState = MutableStateFlow<UiState<String>>(UiState.Idle)
    val exportState: StateFlow<UiState<String>> = _exportState.asStateFlow()

    private val _exportProgress = MutableStateFlow(0 to "")
    val exportProgress: StateFlow<Pair<Int, String>> = _exportProgress.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _timelineClips = MutableStateFlow<List<TimelineClip>>(emptyList())
    val timelineClips: StateFlow<List<TimelineClip>> = _timelineClips.asStateFlow()

    private var activeMediaPlayer: MediaPlayer? = null

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId, currentDisplayName)
            repository.seedDefaultModelsIfEmpty(currentUserId)
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun setLanguage(lang: StudioLang) {
        viewModelScope.launch {
            credentialStore.setLanguage(lang.code)
            val profile = (userProfile.value as? UiState.Success)?.data
            if (profile != null) {
                repository.updateUserSettings(
                    userId = currentUserId,
                    displayName = profile.displayName,
                    languageCode = lang.code,
                    backendUrl = profile.backendUrl,
                    allowPaidProviders = profile.allowPaidProviders
                )
            }
        }
    }

    fun selectActiveProject(projectId: String) {
        viewModelScope.launch {
            credentialStore.setActiveProjectId(projectId)
        }
    }

    fun createProject(
        title: String,
        languageCode: String,
        aspectRatio: String,
        targetDurationSec: Long,
        storyText: String = "",
        onCreated: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.createProject(
                StudioProject(
                    userId = currentUserId,
                    title = title.ifBlank { "Untitled Film" },
                    language = languageCode,
                    storyText = storyText,
                    aspectRatio = aspectRatio,
                    targetDurationSec = targetDurationSec.coerceIn(5L, 7200L),
                    workflowStage = "draft"
                )
            )
            result.onSuccess { id ->
                credentialStore.setActiveProjectId(id)
                _statusBanner.value = "Project created"
                onCreated(id)
            }.onFailure {
                _statusBanner.value = it.localizedMessage ?: "Failed to create project"
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
                .onSuccess {
                    if (activeProjectId.value == projectId) {
                        credentialStore.setActiveProjectId("")
                    }
                    _statusBanner.value = "Project deleted"
                }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    // --- PHASE 2: STORY ENGINE ---
    fun saveStoryDraft(projectId: String, title: String, storyText: String, languageCode: String, targetDuration: Long) {
        viewModelScope.launch {
            repository.updateProject(
                projectId,
                mapOf(
                    "title" to title.ifBlank { "Untitled Film" }.take(160),
                    "storyText" to storyText.take(500000),
                    "language" to languageCode,
                    "targetDurationSec" to targetDuration.coerceIn(5L, 7200L)
                )
            ).onSuccess {
                _statusBanner.value = "Original story saved safely"
            }.onFailure {
                _statusBanner.value = it.localizedMessage
            }
        }
    }

    fun analyzeStory(
        projectId: String,
        title: String,
        storyText: String,
        languageCode: String,
        targetDurationSec: Int
    ) {
        if (storyText.isBlank()) {
            _storyAnalysisState.value = UiState.Error("Please paste or enter a story before analyzing.")
            return
        }
        viewModelScope.launch {
            _storyAnalysisState.value = UiState.Loading
            try {
                // Save original story first so it is never lost
                repository.updateProject(
                    projectId,
                    mapOf(
                        "title" to title.ifBlank { "Untitled Film" }.take(160),
                        "storyText" to storyText.take(500000),
                        "language" to languageCode,
                        "targetDurationSec" to targetDurationSec.toLong().coerceIn(5L, 7200L)
                    )
                )

                val analysis = aiEngine.analyzeStory(
                    storyText = storyText,
                    language = languageCode,
                    targetDurationSec = targetDurationSec,
                    projectId = projectId,
                    onStreamChunk = { partial ->
                        _storyAnalysisState.value = UiState.Streaming("Parsing structured JSON (${partial.length} chars)...")
                    }
                )

                repository.replaceProjectScenes(projectId, analysis.scenes).getOrThrow()

                val existingChars = (charactersState.value as? UiState.Success)?.data.orEmpty()
                analysis.characters.forEach { newChar ->
                    if (existingChars.none { it.name.equals(newChar.name, ignoreCase = true) }) {
                        repository.createCharacter(newChar)
                    }
                }

                val totalDur = analysis.scenes.sumOf { it.durationSec }
                repository.updateProject(
                    projectId,
                    mapOf(
                        "workflowStage" to "analyzed",
                        "sceneCount" to analysis.scenes.size.toLong(),
                        "totalDurationSec" to totalDur,
                        "continuityNotes" to analysis.continuityNotes.take(10000)
                    )
                )

                _storyAnalysisState.value = UiState.Success(analysis.rawJson)
                _statusBanner.value = "Extracted ${analysis.scenes.size} scenes & ${analysis.characters.size} characters"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Story analysis failed", e)
                _storyAnalysisState.value = UiState.Error(e.localizedMessage ?: "Story analysis failed")
            }
        }
    }

    fun updateScene(projectId: String, scene: StoryScene) {
        viewModelScope.launch {
            repository.updateSceneFields(
                projectId,
                scene.id,
                mapOf(
                    "sceneNumber" to scene.sceneNumber,
                    "sceneDescription" to scene.sceneDescription.take(10000),
                    "characters" to scene.characters.take(20),
                    "location" to scene.location.take(500),
                    "action" to scene.action.take(5000),
                    "dialogue" to scene.dialogue.take(10000),
                    "narration" to scene.narration.take(10000),
                    "camera" to scene.camera.take(500),
                    "lighting" to scene.lighting.take(500),
                    "backgroundDetails" to scene.backgroundDetails.take(2000),
                    "previousSceneReference" to scene.previousSceneReference.take(1000),
                    "imagePrompt" to scene.imagePrompt.take(5000),
                    "videoPrompt" to scene.videoPrompt.take(5000),
                    "durationSec" to scene.durationSec.coerceIn(1L, 600L)
                )
            ).onSuccess {
                _statusBanner.value = "Scene ${scene.sceneNumber} updated"
            }.onFailure {
                _statusBanner.value = it.localizedMessage
            }
        }
    }

    fun addBlankScene(projectId: String, nextNumber: Long) {
        viewModelScope.launch {
            repository.createScene(
                projectId,
                StoryScene(
                    userId = currentUserId,
                    projectId = projectId,
                    sceneNumber = nextNumber,
                    sceneDescription = "New scene",
                    location = "Studio Set",
                    durationSec = 5L
                )
            )
        }
    }

    fun deleteScene(projectId: String, sceneId: String) {
        viewModelScope.launch {
            repository.deleteScene(projectId, sceneId)
        }
    }

    fun exportScenesToJson(scenes: List<StoryScene>): String {
        val arr = JSONArray()
        scenes.forEach { s ->
            arr.put(JSONObject().apply {
                put("scene_id", s.sceneNumber)
                put("scene_description", s.sceneDescription)
                put("characters", JSONArray(s.characters))
                put("location", s.location)
                put("action", s.action)
                put("dialogue", s.dialogue)
                put("narration", s.narration)
                put("camera", s.camera)
                put("lighting", s.lighting)
                put("previous_scene_reference", s.previousSceneReference)
                put("image_prompt", s.imagePrompt)
                put("video_prompt", s.videoPrompt)
                put("duration", s.durationSec)
            })
        }
        return arr.toString(2)
    }

    // --- PHASE 3: CHARACTER DATABASE ---
    fun createOrUpdateCharacter(character: StudioCharacter) {
        viewModelScope.launch {
            if (character.id.isBlank()) {
                repository.createCharacter(character.copy(userId = currentUserId, projectId = activeProjectId.value))
            } else {
                repository.updateCharacterFields(
                    character.id,
                    mapOf(
                        "name" to character.name.take(120),
                        "appearanceDescription" to character.appearanceDescription.take(5000),
                        "clothingDescription" to character.clothingDescription.take(5000),
                        "voiceProfile" to character.voiceProfile.take(500),
                        "voiceLanguage" to character.voiceLanguage,
                        "voiceGender" to character.voiceGender,
                        "characterHistory" to character.characterHistory.take(10000),
                        "approvalStatus" to character.approvalStatus
                    )
                )
            }.onSuccess {
                _statusBanner.value = "Character saved"
            }.onFailure {
                _statusBanner.value = it.localizedMessage
            }
        }
    }

    fun approveCharacter(characterId: String, approved: Boolean) {
        viewModelScope.launch {
            repository.updateCharacterFields(
                characterId,
                mapOf("approvalStatus" to if (approved) "approved" else "draft")
            )
        }
    }

    fun deleteCharacter(characterId: String) {
        viewModelScope.launch {
            repository.deleteCharacter(characterId)
        }
    }

    fun attachCharacterPhotoFromPicker(characterId: String, uri: Uri, isFace: Boolean) {
        viewModelScope.launch {
            val suffix = if (isFace) "face" else "body"
            val path = mediaManager.copyUriToLocalImage(uri, "characters", "${characterId}_$suffix")
            if (path != null) {
                val field = if (isFace) "faceImagePath" else "fullBodyImagePath"
                repository.updateCharacterFields(characterId, mapOf(field to path))
                _statusBanner.value = "Reference image attached"
            } else {
                _statusBanner.value = "Could not load selected image"
            }
        }
    }

    fun generateCharacterReference(character: StudioCharacter, generateFullBody: Boolean) {
        viewModelScope.launch {
            _imageGenState.value = UiState.Loading
            try {
                val provider = selectActiveImageProvider()
                val prompt = if (generateFullBody) {
                    "Full body character reference sheet, standing pose, neutral studio backdrop, ${character.name}, ${character.appearanceDescription}, wearing ${character.clothingDescription}, consistent film production reference"
                } else {
                    "Close-up character face portrait reference, studio rim lighting, ${character.name}, ${character.appearanceDescription}, wearing ${character.clothingDescription}, photorealistic cinema cast reference"
                }
                val refs = listOfNotNull(
                    if (generateFullBody) mediaManager.loadBitmap(character.faceImagePath) else null
                )
                val bitmap = dispatchImageGeneration(provider, prompt, "1:1", "1K", refs)
                val savedPath = mediaManager.saveBitmap(
                    "characters",
                    "${character.id}_${if (generateFullBody) "body" else "face"}_${System.currentTimeMillis()}",
                    bitmap
                )
                val field = if (generateFullBody) "fullBodyImagePath" else "faceImagePath"
                repository.updateCharacterFields(character.id, mapOf(field to savedPath))
                _imageGenState.value = UiState.Success(savedPath)
                _statusBanner.value = "Character reference generated"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Character image generation failed", e)
                _imageGenState.value = UiState.Error(e.localizedMessage ?: "Character generation failed")
            }
        }
    }

    // --- PHASE 4 & 5: IMAGE GENERATION + CONTINUITY ENGINE ---
    private fun selectActiveImageProvider(): AiModelProvider {
        val models = (modelsState.value as? UiState.Success)?.data.orEmpty()
        val allowPaid = (userProfile.value as? UiState.Success)?.data?.allowPaidProviders ?: false
        val imageProviders = models.filter { it.capability == "image" && it.enabled }
        val preferred = imageProviders.firstOrNull { it.preferred } ?: imageProviders.firstOrNull()
        if (preferred != null && preferred.pricingTier == "paid" && !allowPaid) {
            val freeFallback = imageProviders.firstOrNull { it.pricingTier != "paid" }
            if (freeFallback != null && (freeFallback.endpointUrl.startsWith("firebase://") || credentialStore.hasProviderApiKey(freeFallback.id))) {
                return freeFallback
            }
            throw IllegalStateException("Paid provider '${preferred.providerName}' requires permission in Settings, or configure a free provider key in AI Model Manager.")
        }
        return preferred ?: throw IllegalStateException("No enabled image provider found in AI Model Manager.")
    }

    private suspend fun dispatchImageGeneration(
        provider: AiModelProvider,
        prompt: String,
        aspectRatio: String,
        quality: String,
        references: List<Bitmap>
    ): Bitmap {
        return if (provider.endpointUrl.startsWith("firebase://")) {
            aiEngine.generateGeminiImage(prompt, aspectRatio, quality, references)
        } else {
            val key = credentialStore.getProviderApiKey(provider.id)
            externalAdapters.generateExternalImage(provider, key, prompt, aspectRatio, references.firstOrNull())
        }
    }

    fun generateSceneImageWithContinuity(
        project: StudioProject,
        scene: StoryScene,
        previousScene: StoryScene?,
        aspectRatio: String,
        quality: String,
        customPromptOverride: String? = null,
        img2ImgBitmap: Bitmap? = null
    ) {
        viewModelScope.launch {
            _imageGenState.value = UiState.Loading
            try {
                val provider = selectActiveImageProvider()
                val allChars = (charactersState.value as? UiState.Success)?.data.orEmpty()
                val prevBitmap = previousScene?.approvedImagePath?.let { mediaManager.loadBitmap(it) }
                val charRefs = allChars
                    .filter { char -> scene.characters.any { it.equals(char.name, ignoreCase = true) } }
                    .flatMap { listOfNotNull(mediaManager.loadBitmap(it.faceImagePath), mediaManager.loadBitmap(it.fullBodyImagePath)) }
                    .take(3)

                val (continuitySummary, continuityPrompt) = if (customPromptOverride.isNullOrBlank()) {
                    aiEngine.prepareContinuityPrompt(previousScene, prevBitmap, scene, allChars)
                } else {
                    "Custom prompt override applied" to customPromptOverride
                }

                val combinedRefs = buildList {
                    if (img2ImgBitmap != null) add(img2ImgBitmap)
                    if (prevBitmap != null) add(prevBitmap)
                    addAll(charRefs)
                }.take(4)

                val bitmap = dispatchImageGeneration(provider, continuityPrompt, aspectRatio, quality, combinedRefs)
                val savedPath = mediaManager.saveBitmap(
                    project.id,
                    "scene_${scene.sceneNumber}_${System.currentTimeMillis()}",
                    bitmap
                )
                repository.updateSceneFields(
                    project.id,
                    scene.id,
                    mapOf(
                        "continuitySummary" to continuitySummary.take(5000),
                        "approvedImagePath" to savedPath,
                        "approvalStatus" to "generated",
                        "imagePrompt" to continuityPrompt.take(5000)
                    )
                )
                _imageGenState.value = UiState.Success(savedPath)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Scene image generation failed", e)
                _imageGenState.value = UiState.Error(e.localizedMessage ?: "Image generation failed")
            }
        }
    }

    fun runSequentialContinuity(project: StudioProject, scenes: List<StoryScene>, aspectRatio: String, quality: String) {
        viewModelScope.launch {
            _imageGenState.value = UiState.Loading
            try {
                val provider = selectActiveImageProvider()
                val allChars = (charactersState.value as? UiState.Success)?.data.orEmpty()
                val ordered = scenes.sortedBy { it.sceneNumber }
                var previousScene: StoryScene? = null
                var previousBitmap: Bitmap? = null

                for ((idx, scene) in ordered.withIndex()) {
                    _imageGenState.value = UiState.Streaming("Continuity Engine: Scene ${idx + 1}/${ordered.size}...")
                    if (scene.approvalStatus == "approved" && scene.approvedImagePath.isNotBlank()) {
                        previousScene = scene
                        previousBitmap = mediaManager.loadBitmap(scene.approvedImagePath)
                        continue
                    }
                    val charRefs = allChars
                        .filter { c -> scene.characters.any { it.equals(c.name, ignoreCase = true) } }
                        .mapNotNull { mediaManager.loadBitmap(it.faceImagePath) }
                        .take(2)
                    val (summary, prompt) = aiEngine.prepareContinuityPrompt(previousScene, previousBitmap, scene, allChars)
                    val refs = buildList {
                        if (previousBitmap != null) add(previousBitmap)
                        addAll(charRefs)
                    }
                    val bmp = dispatchImageGeneration(provider, prompt, aspectRatio, quality, refs)
                    val path = mediaManager.saveBitmap(project.id, "scene_${scene.sceneNumber}_${System.currentTimeMillis()}", bmp)
                    repository.updateSceneFields(
                        project.id,
                        scene.id,
                        mapOf(
                            "continuitySummary" to summary.take(5000),
                            "approvedImagePath" to path,
                            "approvalStatus" to "generated",
                            "imagePrompt" to prompt.take(5000)
                        )
                    )
                    previousScene = scene.copy(approvedImagePath = path, continuitySummary = summary)
                    previousBitmap = bmp
                }
                _imageGenState.value = UiState.Success("Completed ${ordered.size} continuity scenes")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Sequential continuity failed", e)
                _imageGenState.value = UiState.Error(e.localizedMessage ?: "Continuity sequence failed")
            }
        }
    }

    fun setSceneApproval(projectId: String, sceneId: String, status: String) {
        viewModelScope.launch {
            repository.updateSceneFields(projectId, sceneId, mapOf("approvalStatus" to status))
        }
    }

    // --- PHASE 6: VOICE ENGINE ---
    fun synthesizeSceneVoice(
        projectId: String,
        scene: StoryScene,
        isNarratorMode: Boolean,
        textToSpeak: String,
        languageCode: String,
        gender: String,
        emotion: String,
        speed: Float,
        pauseMs: Int
    ) {
        if (textToSpeak.isBlank()) {
            _voiceGenState.value = UiState.Error("No text provided for voice synthesis.")
            return
        }
        viewModelScope.launch {
            _voiceGenState.value = UiState.Loading
            try {
                val models = (modelsState.value as? UiState.Success)?.data.orEmpty()
                val voiceProvider = models.filter { it.capability == "voice" && it.enabled }
                    .let { list -> list.firstOrNull { it.preferred } ?: list.firstOrNull() }

                val prefix = if (isNarratorMode) "narrator" else "dialogue"
                val outFile = mediaManager.getAudioFile(projectId, "scene_${scene.sceneNumber}_${prefix}_${System.currentTimeMillis()}.wav")

                val producedFile = if (voiceProvider != null && voiceProvider.endpointUrl.startsWith("http")) {
                    externalAdapters.synthesizeRemoteVoice(
                        provider = voiceProvider,
                        apiKey = credentialStore.getProviderApiKey(voiceProvider.id),
                        text = textToSpeak,
                        language = languageCode,
                        gender = gender,
                        emotion = emotion,
                        speed = speed,
                        outputFile = outFile
                    )
                } else {
                    externalAdapters.synthesizeOnDeviceTts(
                        text = textToSpeak,
                        languageCode = languageCode,
                        gender = gender,
                        speed = speed,
                        pauseMs = pauseMs,
                        outputFile = outFile
                    )
                }

                val field = if (isNarratorMode) "narrationAudioPath" else "dialogueAudioPath"
                repository.updateSceneFields(projectId, scene.id, mapOf(field to producedFile.absolutePath))
                _voiceGenState.value = UiState.Success(producedFile.absolutePath)
                _statusBanner.value = "Audio synthesized (${producedFile.name})"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice synthesis failed", e)
                _voiceGenState.value = UiState.Error(e.localizedMessage ?: "Voice synthesis failed")
            }
        }
    }

    fun playAudioPreview(filePath: String) {
        try {
            activeMediaPlayer?.release()
            val file = File(filePath)
            if (!file.exists()) {
                _statusBanner.value = "Audio file not found"
                return
            }
            activeMediaPlayer = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                start()
            }
        } catch (e: Exception) {
            _statusBanner.value = "Audio playback error: ${e.localizedMessage}"
        }
    }

    // --- PHASE 7: VIDEO GENERATION ENGINE ---
    fun submitSceneVideoJob(
        projectId: String,
        scene: StoryScene,
        motionPrompt: String,
        cameraMovement: String,
        quality: String
    ) {
        viewModelScope.launch {
            _videoGenState.value = UiState.Loading
            try {
                val models = (modelsState.value as? UiState.Success)?.data.orEmpty()
                val provider = models.filter { it.capability == "video" && it.enabled }
                    .let { list -> list.firstOrNull { it.preferred } ?: list.firstOrNull() }
                    ?: throw IllegalStateException("No video generation provider configured in AI Model Manager.")

                val allowPaid = (userProfile.value as? UiState.Success)?.data?.allowPaidProviders ?: false
                if (provider.pricingTier == "paid" && !allowPaid) {
                    throw IllegalStateException("Paid video provider requires explicit permission in Settings.")
                }
                if (provider.endpointUrl.isBlank()) {
                    throw IllegalStateException("Configure your Video Backend or Provider endpoint URL in AI Model Manager or Settings.")
                }

                val refBmp = mediaManager.loadBitmap(scene.approvedImagePath)
                val jobId = repository.createJob(
                    GenerationJob(
                        userId = currentUserId,
                        projectId = projectId,
                        sceneId = scene.id,
                        jobType = "video",
                        providerName = provider.providerName,
                        jobStatus = "queued",
                        progressPercent = 5L
                    )
                ).getOrThrow()

                val submission = externalAdapters.submitVideoGenerationJob(
                    endpointUrl = provider.endpointUrl,
                    apiKey = credentialStore.getProviderApiKey(provider.id),
                    modelName = provider.modelName,
                    motionPrompt = motionPrompt,
                    cameraMovement = cameraMovement,
                    durationSec = scene.durationSec.toInt(),
                    quality = quality,
                    referenceImage = refBmp
                )

                repository.updateSceneFields(
                    projectId,
                    scene.id,
                    mapOf(
                        "videoJobId" to submission.jobId,
                        "videoJobStatus" to "processing",
                        "videoJobError" to "",
                        "videoPrompt" to motionPrompt.take(5000)
                    )
                )
                repository.updateJobFields(jobId, mapOf("jobStatus" to "processing", "progressPercent" to 25L))

                if (submission.outputUrl.isNotBlank()) {
                    val outVideo = mediaManager.getVideoFile(projectId, "scene_${scene.sceneNumber}.mp4")
                    externalAdapters.downloadFileToLocal(submission.outputUrl, outVideo)
                    repository.updateSceneFields(
                        projectId,
                        scene.id,
                        mapOf("generatedVideoPath" to outVideo.absolutePath, "videoJobStatus" to "completed")
                    )
                    repository.updateJobFields(
                        jobId,
                        mapOf("jobStatus" to "completed", "progressPercent" to 100L, "outputPath" to outVideo.absolutePath)
                    )
                    _videoGenState.value = UiState.Success(outVideo.absolutePath)
                } else {
                    // Poll job endpoint if backend returned an async jobId
                    val base = provider.endpointUrl.substringBefore("/api/")
                    val pollUrl = "$base/api/jobs/${submission.jobId}"
                    repeat(20) {
                        delay(3000L)
                        val poll = externalAdapters.pollVideoJob(pollUrl, credentialStore.getProviderApiKey(provider.id))
                        repository.updateJobFields(jobId, mapOf("progressPercent" to poll.progressPercent.toLong()))
                        if (poll.status == "completed" && poll.outputUrl.isNotBlank()) {
                            val outVideo = mediaManager.getVideoFile(projectId, "scene_${scene.sceneNumber}.mp4")
                            externalAdapters.downloadFileToLocal(poll.outputUrl, outVideo)
                            repository.updateSceneFields(
                                projectId,
                                scene.id,
                                mapOf("generatedVideoPath" to outVideo.absolutePath, "videoJobStatus" to "completed")
                            )
                            repository.updateJobFields(
                                jobId,
                                mapOf("jobStatus" to "completed", "progressPercent" to 100L, "outputPath" to outVideo.absolutePath)
                            )
                            _videoGenState.value = UiState.Success(outVideo.absolutePath)
                            return@launch
                        } else if (poll.status == "failed") {
                            throw IllegalStateException(poll.errorMessage.ifBlank { "Video job failed on provider." })
                        }
                    }
                    _videoGenState.value = UiState.Success("Job ${submission.jobId} submitted and processing.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Video job failed"
                repository.updateSceneFields(
                    projectId,
                    scene.id,
                    mapOf("videoJobStatus" to "failed", "videoJobError" to msg.take(2000))
                )
                _videoGenState.value = UiState.Error(msg)
            }
        }
    }

    // --- PHASE 8 & 9: VIDEO EDITOR & FINAL MP4 EXPORT ---
    fun syncTimelineFromScenes(scenes: List<StoryScene>) {
        _timelineClips.value = scenes.sortedBy { it.sceneNumber }.map { s ->
            TimelineClip(
                sceneId = s.id,
                sceneNumber = s.sceneNumber.toInt(),
                title = s.location.ifBlank { "Scene ${s.sceneNumber}" },
                imagePath = s.approvedImagePath,
                videoPath = s.generatedVideoPath,
                audioPath = s.narrationAudioPath.ifBlank { s.dialogueAudioPath },
                subtitleText = s.dialogue.ifBlank { s.narration },
                durationSec = s.durationSec.toInt().coerceAtLeast(2)
            )
        }
    }

    fun updateTimelineClip(index: Int, transform: (TimelineClip) -> TimelineClip) {
        val current = _timelineClips.value.toMutableList()
        if (index in current.indices) {
            current[index] = transform(current[index])
            _timelineClips.value = current
        }
    }

    fun moveTimelineClip(fromIndex: Int, toIndex: Int) {
        val current = _timelineClips.value.toMutableList()
        if (fromIndex in current.indices && toIndex in current.indices) {
            val item = current.removeAt(fromIndex)
            current.add(toIndex, item)
            _timelineClips.value = current
        }
    }

    fun splitTimelineClip(index: Int) {
        val current = _timelineClips.value.toMutableList()
        val clip = current.getOrNull(index) ?: return
        val mid = (clip.trimStartSec + clip.trimEndSec) / 2f
        if (mid - clip.trimStartSec < 0.8f) return
        val firstHalf = clip.copy(trimEndSec = mid, title = "${clip.title} (A)")
        val secondHalf = clip.copy(trimStartSec = mid, title = "${clip.title} (B)")
        current[index] = firstHalf
        current.add(index + 1, secondHalf)
        _timelineClips.value = current
    }

    fun mergeWithNextClip(index: Int) {
        val current = _timelineClips.value.toMutableList()
        if (index !in 0 until current.size - 1) return
        val a = current[index]
        val b = current[index + 1]
        current[index] = a.copy(
            trimEndSec = a.trimEndSec + (b.trimEndSec - b.trimStartSec),
            subtitleText = listOf(a.subtitleText, b.subtitleText).filter { it.isNotBlank() }.joinToString(" ")
        )
        current.removeAt(index + 1)
        _timelineClips.value = current
    }

    fun renderFinalMp4(project: StudioProject, config: ExportConfig) {
        viewModelScope.launch {
            _exportState.value = UiState.Loading
            _exportProgress.value = 1 to "Preparing MediaCodec pipeline..."
            val outFile = mediaManager.getExportFile(project.id, "qazi_export_${System.currentTimeMillis()}.mp4")
            val result = exportPipeline.renderTimelineToMp4(
                clips = _timelineClips.value,
                config = config,
                outputFile = outFile,
                onProgress = { pct, label -> _exportProgress.value = pct to label }
            )
            result.onSuccess { mp4 ->
                repository.updateProject(
                    project.id,
                    mapOf("exportedVideoPath" to mp4.absolutePath, "workflowStage" to "exported")
                )
                _exportState.value = UiState.Success(mp4.absolutePath)
                _statusBanner.value = "MP4 exported (${mp4.name})"
            }.onFailure { err ->
                _exportState.value = UiState.Error(err.localizedMessage ?: "Export failed")
            }
        }
    }

    fun saveExportToGallery(mp4Path: String, title: String) {
        viewModelScope.launch {
            mediaManager.saveVideoToDeviceGallery(File(mp4Path), title.ifBlank { "Qazi_Movie" })
                .onSuccess { _statusBanner.value = "Saved to Movies/QaziAIStudio" }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    // --- PHASE 10: AI MODEL MANAGER ---
    fun saveProvider(provider: AiModelProvider, localApiKey: String) {
        viewModelScope.launch {
            val res = if (provider.id.isBlank()) {
                repository.createModel(provider.copy(userId = currentUserId))
            } else {
                repository.updateModelFields(
                    provider.id,
                    mapOf(
                        "providerName" to provider.providerName.take(120),
                        "modelName" to provider.modelName.take(200),
                        "capability" to provider.capability,
                        "endpointUrl" to provider.endpointUrl.take(500),
                        "pricingTier" to provider.pricingTier,
                        "usageLimitNote" to provider.usageLimitNote.take(500),
                        "enabled" to provider.enabled,
                        "preferred" to provider.preferred,
                        "providerStatus" to if (localApiKey.isNotBlank() || provider.endpointUrl.startsWith("firebase://") || provider.endpointUrl.startsWith("android://")) "ready" else provider.providerStatus
                    )
                ).map { provider.id }
            }
            res.onSuccess { id ->
                if (localApiKey.isNotBlank()) {
                    credentialStore.saveProviderApiKey(id, localApiKey)
                }
                _statusBanner.value = "Provider saved"
            }.onFailure {
                _statusBanner.value = it.localizedMessage
            }
        }
    }

    fun getLocalApiKey(providerId: String): String = credentialStore.getProviderApiKey(providerId)

    fun testProviderConnection(provider: AiModelProvider) {
        viewModelScope.launch {
            repository.updateModelFields(provider.id, mapOf("providerStatus" to "testing", "lastError" to ""))
            val key = credentialStore.getProviderApiKey(provider.id)
            val result = externalAdapters.testProviderConnection(provider, key, aiEngine)
            result.onSuccess { msg ->
                repository.updateModelFields(provider.id, mapOf("providerStatus" to "ready", "lastError" to ""))
                _statusBanner.value = msg
            }.onFailure { err ->
                val errMsg = err.localizedMessage ?: "Connection failed"
                repository.updateModelFields(provider.id, mapOf("providerStatus" to "error", "lastError" to errMsg.take(1000)))
                _statusBanner.value = errMsg
            }
        }
    }

    fun deleteProvider(providerId: String) {
        viewModelScope.launch {
            repository.deleteModel(providerId)
        }
    }

    // --- SETTINGS ---
    fun updateSettings(displayName: String, languageCode: String, backendUrl: String, allowPaid: Boolean) {
        viewModelScope.launch {
            credentialStore.setLanguage(languageCode)
            repository.updateUserSettings(currentUserId, displayName, languageCode, backendUrl, allowPaid)
                .onSuccess { _statusBanner.value = "Settings updated" }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    override fun onCleared() {
        super.onCleared()
        activeMediaPlayer?.release()
        activeMediaPlayer = null
    }

    companion object {
        fun provideFactory(
            context: Context,
            userId: String,
            displayName: String
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val appContext = context.applicationContext
                val dbId = appContext.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                StudioViewModel(
                    currentUserId = userId,
                    currentDisplayName = displayName,
                    repository = StudioRepository(db),
                    credentialStore = SecureCredentialStore(appContext),
                    aiEngine = FirebaseAiEngine(),
                    externalAdapters = ExternalProviderAdapters(appContext),
                    mediaManager = MediaFileManager(appContext),
                    exportPipeline = VideoExportPipeline()
                )
            }
        }
    }
}
