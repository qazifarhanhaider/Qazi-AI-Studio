package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.StoryScene
import com.example.data.model.StudioCharacter
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "FirebaseAiEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AnalyzedStoryResult(
    val characters: List<StudioCharacter>,
    val scenes: List<StoryScene>,
    val rawJson: String,
    val continuityNotes: String
)

class FirebaseAiEngine {

    private val storySchema = Schema.obj(
        properties = mapOf(
            "continuityNotes" to Schema.string(description = "Overall visual, lighting, wardrobe, and architecture continuity guide across the film"),
            "characters" to Schema.array(
                description = "All characters identified in the story",
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(description = "Character name"),
                        "appearanceDescription" to Schema.string(description = "Face, hair, age, build, distinguishing traits"),
                        "clothingDescription" to Schema.string(description = "Consistent outfit and accessories"),
                        "voiceProfile" to Schema.string(description = "Tone, pacing, emotion, and accent"),
                        "voiceLanguage" to Schema.enumeration(listOf("en", "ur", "hi"), description = "Spoken language"),
                        "voiceGender" to Schema.enumeration(listOf("female", "male", "neutral"), description = "Voice gender"),
                        "characterHistory" to Schema.string(description = "Role and backstory in the story")
                    )
                )
            ),
            "scenes" to Schema.array(
                description = "Sequential film scenes in JSON",
                items = Schema.obj(
                    properties = mapOf(
                        "scene_id" to Schema.integer(description = "1-based sequential scene number"),
                        "scene_description" to Schema.string(description = "Narrative summary of what happens in this scene"),
                        "characters" to Schema.array(items = Schema.string(), description = "Names of characters present"),
                        "location" to Schema.string(description = "Physical setting and architecture"),
                        "action" to Schema.string(description = "Character movements and blocking"),
                        "dialogue" to Schema.string(description = "Spoken dialogue lines formatted with speaker names"),
                        "narration" to Schema.string(description = "Narrator voiceover lines for this scene"),
                        "camera" to Schema.string(description = "Camera angle, lens, and movement"),
                        "lighting" to Schema.string(description = "Lighting mood, color temperature, time of day"),
                        "background_details" to Schema.string(description = "Props, background elements, weather"),
                        "previous_scene_reference" to Schema.string(description = "Visual continuity carry-over from previous scene"),
                        "image_prompt" to Schema.string(description = "Detailed visual keyframe prompt preserving character and location continuity"),
                        "video_prompt" to Schema.string(description = "Motion and camera animation prompt for image-to-video"),
                        "duration" to Schema.integer(description = "Scene duration in seconds (3 to 20)")
                    )
                )
            )
        )
    )

    private fun storyConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = storySchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryStoryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = storyConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackStoryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = storyConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun textConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryTextModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = textConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackTextModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = textConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Gemini model timed out; falling back to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary Gemini model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun analyzeStory(
        storyText: String,
        language: String,
        targetDurationSec: Int,
        projectId: String,
        onStreamChunk: (String) -> Unit = {}
    ): AnalyzedStoryResult {
        // Chunk very large stories so unlimited-length input stays within model context safely
        val chunks = chunkStoryText(storyText, maxCharsPerChunk = 18_000)
        val allCharacters = linkedMapOf<String, StudioCharacter>()
        val allScenes = mutableListOf<StoryScene>()
        val rawJsonParts = mutableListOf<String>()
        val continuityNotesBuilder = StringBuilder()

        var runningSceneNumber = 1
        val perChunkDuration = (targetDurationSec / chunks.size.coerceAtLeast(1)).coerceAtLeast(10)

        for ((chunkIdx, chunkText) in chunks.withIndex()) {
            val priorNames = allCharacters.keys.joinToString(", ").ifBlank { "None yet" }
            val prevSceneRef = allScenes.lastOrNull()?.let {
                "Scene ${it.sceneNumber} at ${it.location}: ${it.sceneDescription}"
            } ?: "Opening of story"

            val prompt = buildString {
                appendLine("You are an expert AI film director and script supervisor for Qazi AI Studio.")
                appendLine("Analyze story segment ${chunkIdx + 1} of ${chunks.size}.")
                appendLine("Story language code: $language. Preserve original dialogue/narration in the story's language (English, Urdu, or Hindi) while making image_prompt and video_prompt descriptive cinematic English.")
                appendLine("Target segment duration: ~$perChunkDuration seconds.")
                appendLine("Previously identified characters: $priorNames")
                appendLine("Previous scene continuity anchor: $prevSceneRef")
                appendLine("Break the segment into sequential scenes with detailed characters, locations, dialogue, narration, camera angles, lighting, background details, continuity links, image_prompt, video_prompt, and duration.")
                appendLine("--- STORY TEXT ---")
                appendLine(chunkText)
            }

            val jsonString = runWithFallback(primaryStoryModel, fallbackStoryModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text.orEmpty()
                    if (delta.isNotEmpty()) {
                        buffer.append(delta)
                        onStreamChunk(buffer.toString())
                    }
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                throw IllegalStateException("Story engine returned an empty response.")
            }
            rawJsonParts.add(jsonString)

            val root = JSONObject(jsonString)
            val notes = root.optString("continuityNotes", "")
            if (notes.isNotBlank()) {
                if (continuityNotesBuilder.isNotEmpty()) continuityNotesBuilder.append("\n")
                continuityNotesBuilder.append(notes)
            }

            val charsArray = root.optJSONArray("characters")
            if (charsArray != null) {
                for (i in 0 until charsArray.length()) {
                    val obj = charsArray.optJSONObject(i) ?: continue
                    val name = obj.optString("name").trim()
                    if (name.isNotBlank() && !allCharacters.containsKey(name.lowercase())) {
                        allCharacters[name.lowercase()] = StudioCharacter(
                            projectId = projectId,
                            name = name,
                            appearanceDescription = obj.optString("appearanceDescription"),
                            clothingDescription = obj.optString("clothingDescription"),
                            voiceProfile = obj.optString("voiceProfile"),
                            voiceLanguage = obj.optString("voiceLanguage", language).takeIf { it in listOf("en", "ur", "hi") } ?: "en",
                            voiceGender = obj.optString("voiceGender", "female").takeIf { it in listOf("female", "male", "neutral") } ?: "female",
                            characterHistory = obj.optString("characterHistory"),
                            approvalStatus = "draft"
                        )
                    }
                }
            }

            val scenesArray = root.optJSONArray("scenes")
            if (scenesArray != null) {
                for (i in 0 until scenesArray.length()) {
                    val obj = scenesArray.optJSONObject(i) ?: continue
                    val charsJson = obj.optJSONArray("characters")
                    val sceneChars = buildList {
                        if (charsJson != null) {
                            for (c in 0 until charsJson.length()) {
                                val cname = charsJson.optString(c).trim()
                                if (cname.isNotBlank()) add(cname)
                            }
                        }
                    }
                    allScenes.add(
                        StoryScene(
                            projectId = projectId,
                            sceneNumber = runningSceneNumber.toLong(),
                            sceneDescription = obj.optString("scene_description"),
                            characters = sceneChars,
                            location = obj.optString("location"),
                            action = obj.optString("action"),
                            dialogue = obj.optString("dialogue"),
                            narration = obj.optString("narration"),
                            camera = obj.optString("camera"),
                            lighting = obj.optString("lighting"),
                            backgroundDetails = obj.optString("background_details"),
                            previousSceneReference = obj.optString("previous_scene_reference"),
                            imagePrompt = obj.optString("image_prompt"),
                            videoPrompt = obj.optString("video_prompt"),
                            durationSec = obj.optInt("duration", 5).coerceIn(2, 60).toLong(),
                            approvalStatus = "pending",
                            videoJobStatus = "idle"
                        )
                    )
                    runningSceneNumber++
                }
            }
        }

        return AnalyzedStoryResult(
            characters = allCharacters.values.toList(),
            scenes = allScenes,
            rawJson = rawJsonParts.joinToString("\n"),
            continuityNotes = continuityNotesBuilder.toString()
        )
    }

    suspend fun prepareContinuityPrompt(
        previousScene: StoryScene?,
        previousSceneBitmap: Bitmap?,
        nextScene: StoryScene,
        characters: List<StudioCharacter>
    ): Pair<String, String> {
        val relevantChars = characters.filter { char ->
            nextScene.characters.any { it.equals(char.name, ignoreCase = true) }
        }
        val charBible = relevantChars.joinToString("\n") { c ->
            "- ${c.name}: Appearance=${c.appearanceDescription}; Clothing=${c.clothingDescription}"
        }.ifBlank { "No specific characters locked" }

        val instruction = buildString {
            appendLine("You are the Scene Continuity Supervisor.")
            if (previousScene != null) {
                appendLine("Previous Scene #${previousScene.sceneNumber}: Location=${previousScene.location}, Lighting=${previousScene.lighting}, Background=${previousScene.backgroundDetails}")
            }
            appendLine("Character Bible (MUST remain identical unless story requires change):")
            appendLine(charBible)
            appendLine("Next Scene #${nextScene.sceneNumber}:")
            appendLine("Description: ${nextScene.sceneDescription}")
            appendLine("Location: ${nextScene.location}")
            appendLine("Action: ${nextScene.action}")
            appendLine("Camera: ${nextScene.camera}")
            appendLine("Lighting: ${nextScene.lighting}")
            appendLine("Background: ${nextScene.backgroundDetails}")
            appendLine("Return two lines:")
            appendLine("CONTINUITY_SUMMARY: <1-2 sentences explaining preserved traits, props, wardrobe, lighting>")
            appendLine("IMAGE_PROMPT: <Single cohesive cinematic image prompt incorporating continuity>")
        }

        val responseText = runWithFallback(primaryTextModel, fallbackTextModel) { model ->
            val promptContent = content {
                if (previousSceneBitmap != null) {
                    image(previousSceneBitmap)
                }
                text(instruction)
            }
            val buffer = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        val summary = responseText.lines()
            .firstOrNull { it.startsWith("CONTINUITY_SUMMARY:", ignoreCase = true) }
            ?.substringAfter(":")?.trim()
            ?: "Maintained wardrobe, lighting, and location continuity from scene ${previousScene?.sceneNumber ?: 0}."

        val refinedPrompt = responseText.lines()
            .firstOrNull { it.startsWith("IMAGE_PROMPT:", ignoreCase = true) }
            ?.substringAfter(":")?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: nextScene.imagePrompt.ifBlank { "${nextScene.sceneDescription}, ${nextScene.location}, ${nextScene.lighting}" }

        return summary to refinedPrompt
    }

    suspend fun generateGeminiImage(
        prompt: String,
        aspectRatioCode: String,
        imageSizeLabel: String,
        referenceBitmaps: List<Bitmap> = emptyList()
    ): Bitmap {
        val ratio = when (aspectRatioCode) {
            "9:16" -> AspectRatio.PORTRAIT_9x16
            "1:1" -> AspectRatio.SQUARE_1x1
            else -> AspectRatio.LANDSCAPE_16x9
        }
        val size = when (imageSizeLabel) {
            "2K" -> ImageSize.SIZE_2K
            else -> ImageSize.SIZE_1K
        }
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            imageConfig = ImageConfig.builder()
                .setAspectRatio(ratio)
                .setImageSize(size)
                .build()
        }
        val imageModel = Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = config
        )

        return withTimeout(IMAGE_TIMEOUT_MS) {
            val response = if (referenceBitmaps.isEmpty()) {
                imageModel.generateContent(prompt)
            } else {
                imageModel.generateContent(
                    content {
                        referenceBitmaps.take(4).forEach { bmp -> image(bmp) }
                        text(prompt)
                    }
                )
            }
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            imagePart?.image
                ?: throw IllegalStateException("Gemini image model returned no image bytes.")
        }
    }

    suspend fun pingGeminiConnection(): String {
        val reply = runWithFallback(primaryTextModel, fallbackTextModel) { model ->
            model.generateContent("Reply with OK").text.orEmpty()
        }
        return reply.ifBlank { "Connected" }
    }

    private fun chunkStoryText(text: String, maxCharsPerChunk: Int): List<String> {
        val trimmed = text.trim()
        if (trimmed.length <= maxCharsPerChunk) return listOf(trimmed)
        val chunks = mutableListOf<String>()
        var index = 0
        while (index < trimmed.length) {
            var end = (index + maxCharsPerChunk).coerceAtMost(trimmed.length)
            if (end < trimmed.length) {
                val newlineBreak = trimmed.lastIndexOf('\n', end)
                if (newlineBreak > index + maxCharsPerChunk / 2) {
                    end = newlineBreak + 1
                }
            }
            chunks.add(trimmed.substring(index, end))
            index = end
        }
        return chunks
    }
}
