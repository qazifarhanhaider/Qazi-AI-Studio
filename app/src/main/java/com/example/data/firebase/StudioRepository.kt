package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.AiModelProvider
import com.example.data.model.GenerationJob
import com.example.data.model.StoryScene
import com.example.data.model.StudioCharacter
import com.example.data.model.StudioProject
import com.example.data.model.UserStudioProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class StudioRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun <T> observeCollection(
        uid: String,
        path: String,
        query: Query,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        require(uid.isNotBlank()) { "Authenticated userId cannot be blank." }
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    // --- USER PROFILE ---
    fun observeUserProfile(userId: String): Flow<UserStudioProfile?> = flow {
        require(userId.isNotBlank()) { "userId cannot be blank" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserStudioProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(userId: String, displayName: String, defaultLang: String = "en"): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "UID mismatch" }
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val profile = UserStudioProfile(
                    userId = uid,
                    displayName = displayName.ifBlank { "Studio Creator" },
                    languageCode = if (defaultLang == "ur") "ur" else "en",
                    backendUrl = "",
                    allowPaidProviders = false
                )
                docRef.set(profile.toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserSettings(
        userId: String,
        displayName: String,
        languageCode: String,
        backendUrl: String,
        allowPaidProviders: Boolean
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to displayName.ifBlank { "Creator" }.take(100),
                    "languageCode" to if (languageCode == "ur") "ur" else "en",
                    "backendUrl" to backendUrl.trim().take(500),
                    "allowPaidProviders" to allowPaidProviders,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- PROJECTS ---
    fun observeProjects(userId: String): Flow<List<StudioProject>> =
        observeCollection(
            uid = userId,
            path = "users/$userId/projects",
            query = db.collection("users").document(userId).collection("projects"),
            clazz = StudioProject::class.java
        )

    suspend fun createProject(project: StudioProject): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("users").document(uid).collection("projects").document()
        return try {
            docRef.set(project.toCreateMap(uid)).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateProject(
        projectId: String,
        fields: Map<String, Any>
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("users").document(uid).collection("projects").document(projectId)
        return try {
            require(projectId.isNotBlank())
            val payload = fields.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val projectRef = db.collection("users").document(uid).collection("projects").document(projectId)
        return try {
            val scenesSnap = projectRef.collection("scenes").get().await()
            val batch = db.batch()
            scenesSnap.documents.forEach { batch.delete(it.reference) }
            batch.delete(projectRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, projectRef.path)
            Result.failure(e)
        }
    }

    // --- SCENES ---
    fun observeScenes(userId: String, projectId: String): Flow<List<StoryScene>> =
        observeCollection(
            uid = userId,
            path = "users/$userId/projects/$projectId/scenes",
            query = db.collection("users").document(userId)
                .collection("projects").document(projectId)
                .collection("scenes"),
            clazz = StoryScene::class.java
        )

    suspend fun replaceProjectScenes(projectId: String, scenes: List<StoryScene>): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val scenesCol = db.collection("users").document(uid).collection("projects").document(projectId).collection("scenes")
        return try {
            val existing = scenesCol.get().await()
            val batch = db.batch()
            existing.documents.forEach { batch.delete(it.reference) }
            scenes.forEach { scene ->
                val newRef = scenesCol.document()
                batch.set(newRef, scene.toCreateMap(uid, projectId))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, scenesCol.path)
            Result.failure(e)
        }
    }

    suspend fun createScene(projectId: String, scene: StoryScene): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("users").document(uid)
            .collection("projects").document(projectId)
            .collection("scenes").document()
        return try {
            docRef.set(scene.toCreateMap(uid, projectId)).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateSceneFields(projectId: String, sceneId: String, fields: Map<String, Any>): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("users").document(uid)
            .collection("projects").document(projectId)
            .collection("scenes").document(sceneId)
        return try {
            val payload = fields.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteScene(projectId: String, sceneId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("users").document(uid)
            .collection("projects").document(projectId)
            .collection("scenes").document(sceneId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // --- CHARACTERS ---
    fun observeCharacters(userId: String): Flow<List<StudioCharacter>> =
        observeCollection(
            uid = userId,
            path = "users/$userId/characters",
            query = db.collection("users").document(userId).collection("characters"),
            clazz = StudioCharacter::class.java
        )

    suspend fun createCharacter(character: StudioCharacter): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("users").document(uid).collection("characters").document()
        return try {
            docRef.set(character.toCreateMap(uid)).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateCharacterFields(characterId: String, fields: Map<String, Any>): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("users").document(uid).collection("characters").document(characterId)
        return try {
            val payload = fields.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteCharacter(characterId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("users").document(uid).collection("characters").document(characterId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // --- AI MODEL REGISTRY ---
    fun observeModels(userId: String): Flow<List<AiModelProvider>> =
        observeCollection(
            uid = userId,
            path = "users/$userId/models",
            query = db.collection("users").document(userId).collection("models"),
            clazz = AiModelProvider::class.java
        )

    suspend fun seedDefaultModelsIfEmpty(userId: String): Result<Unit> {
        val colRef = db.collection("users").document(userId).collection("models")
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val snap = colRef.limit(1).get().await()
            if (snap.isEmpty) {
                val defaults = listOf(
                    AiModelProvider(
                        providerName = "Firebase AI Logic (Gemini)",
                        modelName = "gemini-4-hydrogen",
                        capability = "story",
                        endpointUrl = "firebase://ai-logic",
                        pricingTier = "free",
                        usageLimitNote = "App Check protected; automatic fallback to gemini-3.5-flash-lite",
                        providerStatus = "ready",
                        enabled = true,
                        preferred = true
                    ),
                    AiModelProvider(
                        providerName = "Firebase AI Logic (Nano Banana)",
                        modelName = "gemini-nano-banana-2.1",
                        capability = "image",
                        endpointUrl = "firebase://ai-logic",
                        pricingTier = "paid",
                        usageLimitNote = "Requires Firebase Blaze billing plan for image generation",
                        providerStatus = "ready",
                        enabled = true,
                        preferred = true
                    ),
                    AiModelProvider(
                        providerName = "Hugging Face Inference (FLUX.1-schnell)",
                        modelName = "black-forest-labs/FLUX.1-schnell",
                        capability = "image",
                        endpointUrl = "https://api-inference.huggingface.co/models/black-forest-labs/FLUX.1-schnell",
                        pricingTier = "free",
                        usageLimitNote = "Free tier rate-limited; configure local HF token in Model Manager",
                        providerStatus = "unconfigured",
                        enabled = true,
                        preferred = false
                    ),
                    AiModelProvider(
                        providerName = "Hugging Face (SDXL Base)",
                        modelName = "stabilityai/stable-diffusion-xl-base-1.0",
                        capability = "image",
                        endpointUrl = "https://api-inference.huggingface.co/models/stabilityai/stable-diffusion-xl-base-1.0",
                        pricingTier = "free",
                        usageLimitNote = "Free tier rate-limited; configure local HF token",
                        providerStatus = "unconfigured",
                        enabled = true,
                        preferred = false
                    ),
                    AiModelProvider(
                        providerName = "Android On-Device TTS",
                        modelName = "system-tts-ur-hi-en",
                        capability = "voice",
                        endpointUrl = "android://tts",
                        pricingTier = "free",
                        usageLimitNote = "On-device WAV synthesis; supports Urdu, Hindi, English",
                        providerStatus = "ready",
                        enabled = true,
                        preferred = true
                    ),
                    AiModelProvider(
                        providerName = "Kokoro / Piper TTS Server",
                        modelName = "kokoro-v1-82m",
                        capability = "voice",
                        endpointUrl = "",
                        pricingTier = "free",
                        usageLimitNote = "Self-hosted or Cloud Run /api/voices/generate endpoint",
                        providerStatus = "unconfigured",
                        enabled = true,
                        preferred = false
                    ),
                    AiModelProvider(
                        providerName = "Cloud Video Backend Adapter",
                        modelName = "wan2.1-i2v-free-tier",
                        capability = "video",
                        endpointUrl = "",
                        pricingTier = "freemium",
                        usageLimitNote = "Configure Cloud Run backend or Hugging Face/Replicate video endpoint",
                        providerStatus = "unconfigured",
                        enabled = true,
                        preferred = true
                    )
                )
                val batch = db.batch()
                defaults.forEach { model ->
                    val doc = colRef.document()
                    batch.set(doc, model.toCreateMap(uid))
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, colRef.path)
            Result.failure(e)
        }
    }

    suspend fun createModel(provider: AiModelProvider): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("users").document(uid).collection("models").document()
        return try {
            docRef.set(provider.toCreateMap(uid)).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateModelFields(providerId: String, fields: Map<String, Any>): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("users").document(uid).collection("models").document(providerId)
        return try {
            val payload = fields.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteModel(providerId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("users").document(uid).collection("models").document(providerId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // --- JOBS ---
    fun observeJobs(userId: String): Flow<List<GenerationJob>> =
        observeCollection(
            uid = userId,
            path = "users/$userId/jobs",
            query = db.collection("users").document(userId).collection("jobs"),
            clazz = GenerationJob::class.java
        )

    suspend fun createJob(job: GenerationJob): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("users").document(uid).collection("jobs").document()
        return try {
            docRef.set(job.toCreateMap(uid)).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateJobFields(jobId: String, fields: Map<String, Any>): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("users").document(uid).collection("jobs").document(jobId)
        return try {
            val payload = fields.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }
}
