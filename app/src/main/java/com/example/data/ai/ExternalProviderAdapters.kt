package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import com.example.data.model.AiModelProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class VideoJobSubmission(
    val jobId: String,
    val status: String,
    val outputUrl: String = ""
)

data class VideoJobPollResult(
    val status: String,
    val progressPercent: Int,
    val outputUrl: String = "",
    val errorMessage: String = ""
)

class ExternalProviderAdapters(private val context: Context) {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun testProviderConnection(
        provider: AiModelProvider,
        apiKey: String,
        aiEngine: FirebaseAiEngine
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            when {
                provider.endpointUrl.startsWith("firebase://") -> {
                    val reply = aiEngine.pingGeminiConnection()
                    Result.success("Firebase AI Logic OK ($reply)")
                }
                provider.endpointUrl.startsWith("android://tts") -> {
                    val status = checkOnDeviceTtsReady()
                    Result.success(status)
                }
                provider.endpointUrl.isBlank() -> {
                    Result.failure(IllegalArgumentException("Endpoint URL is empty. Configure a server URL first."))
                }
                else -> {
                    val reqBuilder = Request.Builder()
                        .url(provider.endpointUrl)
                        .get()
                    if (apiKey.isNotBlank()) {
                        reqBuilder.addHeader("Authorization", "Bearer $apiKey")
                    }
                    httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                        if (resp.isSuccessful || resp.code == 405 || resp.code == 400) {
                            Result.success("Endpoint reachable (HTTP ${resp.code})")
                        } else {
                            Result.failure(IllegalStateException("HTTP ${resp.code}: ${resp.message}"))
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun generateExternalImage(
        provider: AiModelProvider,
        apiKey: String,
        prompt: String,
        aspectRatio: String,
        referenceBitmap: Bitmap? = null
    ): Bitmap = withContext(Dispatchers.IO) {
        val url = provider.endpointUrl.trim()
        require(url.isNotBlank()) { "Provider ${provider.providerName} has no endpoint URL configured." }

        val payload = JSONObject().apply {
            put("inputs", prompt)
            put("prompt", prompt)
            put("model", provider.modelName)
            put("aspect_ratio", aspectRatio)
            if (referenceBitmap != null) {
                val baos = ByteArrayOutputStream()
                referenceBitmap.compress(Bitmap.CompressFormat.JPEG, 85, baos)
                put("reference_image_base64", Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP))
            }
        }

        val reqBuilder = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMediaType))
        if (apiKey.isNotBlank()) {
            reqBuilder.addHeader("Authorization", "Bearer $apiKey")
        }

        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            val contentType = resp.header("Content-Type").orEmpty()
            val bytes = resp.body?.bytes() ?: ByteArray(0)
            if (!resp.isSuccessful) {
                val errBody = bytes.decodeToString().take(400)
                throw IllegalStateException("Image provider HTTP ${resp.code}: $errBody")
            }
            if (contentType.contains("application/json")) {
                val obj = JSONObject(bytes.decodeToString())
                val b64 = obj.optString("imageBase64").ifBlank { obj.optString("image_base64") }
                if (b64.isNotBlank()) {
                    val decoded = Base64.decode(b64, Base64.DEFAULT)
                    return@withContext BitmapFactory.decodeByteArray(decoded, 0, decoded.size)
                        ?: throw IllegalStateException("Failed to decode base64 image from provider.")
                }
                throw IllegalStateException(obj.optString("error", "Provider returned JSON without image data."))
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: throw IllegalStateException("Provider response could not be decoded as an image.")
        }
    }

    suspend fun synthesizeRemoteVoice(
        provider: AiModelProvider,
        apiKey: String,
        text: String,
        language: String,
        gender: String,
        emotion: String,
        speed: Float,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        val url = provider.endpointUrl.trim()
        require(url.isNotBlank()) { "Voice provider ${provider.providerName} requires a configured endpoint URL." }

        val payload = JSONObject().apply {
            put("text", text)
            put("input", text)
            put("model", provider.modelName)
            put("language", language)
            put("gender", gender)
            put("emotion", emotion)
            put("speed", speed.toDouble())
        }
        val reqBuilder = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMediaType))
        if (apiKey.isNotBlank()) {
            reqBuilder.addHeader("Authorization", "Bearer $apiKey")
        }

        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            val bytes = resp.body?.bytes() ?: ByteArray(0)
            if (!resp.isSuccessful) {
                throw IllegalStateException("Voice provider HTTP ${resp.code}: ${bytes.decodeToString().take(300)}")
            }
            outputFile.parentFile?.mkdirs()
            outputFile.writeBytes(bytes)
            outputFile
        }
    }

    suspend fun synthesizeOnDeviceTts(
        text: String,
        languageCode: String,
        gender: String,
        speed: Float,
        pauseMs: Int,
        outputFile: File
    ): File = withContext(Dispatchers.Main) {
        val processedText = if (pauseMs > 0) {
            text.replace(".", ". ").trim()
        } else text

        suspendCancellableCoroutine { cont ->
            var tts: TextToSpeech? = null
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status != TextToSpeech.SUCCESS) {
                    tts?.shutdown()
                    if (cont.isActive) {
                        cont.resumeWithException(IllegalStateException("Android TextToSpeech initialization failed (code $status)."))
                    }
                    return@TextToSpeech
                }
                try {
                    val engine = tts!!
                    val locale = when (languageCode) {
                        "ur" -> Locale.forLanguageTag("ur-PK")
                        "hi" -> Locale.forLanguageTag("hi-IN")
                        else -> Locale.US
                    }
                    val langResult = engine.setLanguage(locale)
                    if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                        engine.setLanguage(Locale.US)
                    }
                    engine.setSpeechRate(speed.coerceIn(0.5f, 2.0f))
                    engine.setPitch(
                        when (gender) {
                            "male" -> 0.85f
                            "female" -> 1.12f
                            else -> 1.0f
                        }
                    )
                    outputFile.parentFile?.mkdirs()
                    val utteranceId = UUID.randomUUID().toString()
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(id: String?) {}
                        override fun onDone(id: String?) {
                            engine.shutdown()
                            if (cont.isActive) cont.resume(outputFile)
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onError(id: String?) {
                            engine.shutdown()
                            if (cont.isActive) cont.resumeWithException(IllegalStateException("TTS synthesis failed."))
                        }
                        override fun onError(id: String?, errorCode: Int) {
                            engine.shutdown()
                            if (cont.isActive) cont.resumeWithException(IllegalStateException("TTS synthesis error code $errorCode."))
                        }
                    })
                    val params = Bundle()
                    val res = engine.synthesizeToFile(processedText, params, outputFile, utteranceId)
                    if (res != TextToSpeech.SUCCESS) {
                        engine.shutdown()
                        if (cont.isActive) cont.resumeWithException(IllegalStateException("synthesizeToFile rejected request."))
                    }
                } catch (e: Exception) {
                    tts?.shutdown()
                    if (cont.isActive) cont.resumeWithException(e)
                }
            }
            cont.invokeOnCancellation { tts?.shutdown() }
        }
    }

    private suspend fun checkOnDeviceTtsReady(): String = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            var tts: TextToSpeech? = null
            tts = TextToSpeech(context.applicationContext) { status ->
                tts?.shutdown()
                if (cont.isActive) {
                    if (status == TextToSpeech.SUCCESS) {
                        cont.resume("Android On-Device TTS ready (EN/UR/HI)")
                    } else {
                        cont.resumeWithException(IllegalStateException("TTS unavailable (status $status)"))
                    }
                }
            }
            cont.invokeOnCancellation { tts?.shutdown() }
        }
    }

    suspend fun submitVideoGenerationJob(
        endpointUrl: String,
        apiKey: String,
        modelName: String,
        motionPrompt: String,
        cameraMovement: String,
        durationSec: Int,
        quality: String,
        referenceImage: Bitmap?
    ): VideoJobSubmission = withContext(Dispatchers.IO) {
        val url = endpointUrl.trim()
        require(url.isNotBlank()) { "No Video Provider endpoint URL configured. Configure your backend or provider endpoint in AI Model Manager or Settings." }

        val payload = JSONObject().apply {
            put("model", modelName)
            put("prompt", motionPrompt)
            put("camera_movement", cameraMovement)
            put("duration_sec", durationSec)
            put("quality", quality)
            if (referenceImage != null) {
                val baos = ByteArrayOutputStream()
                referenceImage.compress(Bitmap.CompressFormat.JPEG, 85, baos)
                put("image_base64", Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP))
            }
        }
        val reqBuilder = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMediaType))
        if (apiKey.isNotBlank()) {
            reqBuilder.addHeader("Authorization", "Bearer $apiKey")
        }

        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Video provider HTTP ${resp.code}: ${raw.take(400)}")
            }
            val obj = JSONObject(raw)
            VideoJobSubmission(
                jobId = obj.optString("jobId").ifBlank { obj.optString("id") },
                status = obj.optString("status", "queued"),
                outputUrl = obj.optString("outputUrl", "")
            )
        }
    }

    suspend fun pollVideoJob(
        statusEndpointUrl: String,
        apiKey: String
    ): VideoJobPollResult = withContext(Dispatchers.IO) {
        val reqBuilder = Request.Builder().url(statusEndpointUrl).get()
        if (apiKey.isNotBlank()) {
            reqBuilder.addHeader("Authorization", "Bearer $apiKey")
        }
        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Job poll HTTP ${resp.code}: ${raw.take(300)}")
            }
            val obj = JSONObject(raw)
            VideoJobPollResult(
                status = obj.optString("status", "processing"),
                progressPercent = obj.optInt("progressPercent", 50),
                outputUrl = obj.optString("outputUrl", ""),
                errorMessage = obj.optString("error", "")
            )
        }
    }

    suspend fun downloadFileToLocal(url: String, outputFile: File): File = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).get().build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Download failed HTTP ${resp.code}")
            }
            val bytes = resp.body?.bytes() ?: ByteArray(0)
            outputFile.parentFile?.mkdirs()
            outputFile.writeBytes(bytes)
            outputFile
        }
    }
}
