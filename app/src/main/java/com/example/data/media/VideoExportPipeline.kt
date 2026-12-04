package com.example.data.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import com.example.data.model.ExportConfig
import com.example.data.model.TimelineClip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

class VideoExportPipeline {

    suspend fun renderTimelineToMp4(
        clips: List<TimelineClip>,
        config: ExportConfig,
        outputFile: File,
        onProgress: (Int, String) -> Unit
    ): Result<File> = withContext(Dispatchers.Default) {
        if (clips.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("Timeline has no clips to render."))
        }

        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        try {
            outputFile.parentFile?.mkdirs()
            if (outputFile.exists()) outputFile.delete()

            val (width, height) = resolveDimensions(config.aspectRatio, config.resolution)
            val fps = 24
            val mime = MediaFormat.MIMETYPE_VIDEO_AVC
            val format = MediaFormat.createVideoFormat(mime, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, if (width >= 1920) 6_000_000 else 3_200_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            encoder = MediaCodec.createEncoderByType(mime)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = encoder.createInputSurface()
            encoder.start()

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            var muxerStarted = false
            val bufferInfo = MediaCodec.BufferInfo()

            val totalFrames = clips.sumOf { clip ->
                val effectiveSec = (clip.trimEndSec - clip.trimStartSec).coerceAtLeast(1f)
                (effectiveSec * fps).roundToInt()
            }.coerceAtLeast(1)

            var renderedFrames = 0
            val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = (height * 0.036f).coerceAtLeast(24f)
                textAlign = Paint.Align.CENTER
                setShadowLayer(6f, 0f, 2f, Color.BLACK)
            }
            val subtitleBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(150, 7, 7, 17)
            }

            for ((clipIndex, clip) in clips.withIndex()) {
                val clipBitmap = loadClipBitmap(clip.imagePath, width, height)
                val clipDuration = (clip.trimEndSec - clip.trimStartSec).coerceAtLeast(1f)
                val frameCount = (clipDuration * fps).roundToInt().coerceAtLeast(1)

                for (f in 0 until frameCount) {
                    val progressFraction = f.toFloat() / frameCount.toFloat()
                    val canvas = inputSurface.lockCanvas(null)
                    try {
                        canvas.drawColor(Color.rgb(7, 7, 17))
                        if (clipBitmap != null) {
                            // Subtle cinematic push-in zoom (Ken Burns)
                            val zoom = 1f + (progressFraction * 0.06f)
                            val dstW = width * zoom
                            val dstH = height * zoom
                            val dx = (width - dstW) / 2f
                            val dy = (height - dstH) / 2f
                            canvas.drawBitmap(clipBitmap, null, RectF(dx, dy, dx + dstW, dy + dstH), null)
                        } else {
                            // Render clean studio slate if scene image has not been generated yet
                            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = Color.rgb(192, 132, 252)
                                textSize = width * 0.04f
                                textAlign = Paint.Align.CENTER
                            }
                            canvas.drawText(
                                "Scene ${clip.sceneNumber}: ${clip.title.take(36)}",
                                width / 2f,
                                height / 2f,
                                titlePaint
                            )
                        }

                        // Crossfade / fade-in alpha at start of clip
                        if (clip.transitionType != "Cut" && f < fps / 2) {
                            val alpha = ((1f - (f.toFloat() / (fps / 2f))) * 200).roundToInt().coerceIn(0, 255)
                            canvas.drawColor(Color.argb(alpha, 7, 7, 17))
                        }

                        // Burn-in subtitles if enabled
                        if (config.includeSubtitles && clip.subtitleText.isNotBlank()) {
                            val subText = clip.subtitleText.take(96)
                            val boxTop = height * 0.80f
                            val boxBottom = height * 0.92f
                            canvas.drawRoundRect(
                                RectF(width * 0.08f, boxTop, width * 0.92f, boxBottom),
                                18f,
                                18f,
                                subtitleBoxPaint
                            )
                            canvas.drawText(subText, width / 2f, (boxTop + boxBottom) / 2f + subtitlePaint.textSize * 0.35f, subtitlePaint)
                        }
                    } finally {
                        inputSurface.unlockCanvasAndPost(canvas)
                    }

                    // Drain encoder output
                    val drainResult = drainEncoder(encoder, muxer, bufferInfo, trackIndex, muxerStarted, false)
                    trackIndex = drainResult.first
                    muxerStarted = drainResult.second

                    renderedFrames++
                    if (renderedFrames % 8 == 0 || renderedFrames == totalFrames) {
                        val pct = ((renderedFrames.toFloat() / totalFrames) * 100).roundToInt().coerceIn(1, 99)
                        onProgress(pct, "Rendering scene ${clipIndex + 1}/${clips.size}...")
                    }
                }
                clipBitmap?.recycle()
            }

            encoder.signalEndOfInputStream()
            val finalDrain = drainEncoder(encoder, muxer, bufferInfo, trackIndex, muxerStarted, true)
            muxerStarted = finalDrain.second

            onProgress(100, "Finalized MP4 export")
            if (!muxerStarted || !outputFile.exists() || outputFile.length() == 0L) {
                return@withContext Result.failure(IllegalStateException("MP4 muxer produced an empty file."))
            }
            Result.success(outputFile)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            try { encoder?.stop() } catch (_: Exception) {}
            try { encoder?.release() } catch (_: Exception) {}
            try { muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
        }
    }

    private fun drainEncoder(
        encoder: MediaCodec,
        muxer: MediaMuxer,
        bufferInfo: MediaCodec.BufferInfo,
        currentTrackIndex: Int,
        currentMuxerStarted: Boolean,
        endOfStream: Boolean
    ): Pair<Int, Boolean> {
        var trackIndex = currentTrackIndex
        var muxerStarted = currentMuxerStarted
        while (true) {
            val outIndex = encoder.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
            if (outIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!endOfStream) break
            } else if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (!muxerStarted) {
                    trackIndex = muxer.addTrack(encoder.outputFormat)
                    muxer.start()
                    muxerStarted = true
                }
            } else if (outIndex >= 0) {
                val encodedData = encoder.getOutputBuffer(outIndex)
                if (encodedData != null && bufferInfo.size > 0 && muxerStarted && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                    encodedData.position(bufferInfo.offset)
                    encodedData.limit(bufferInfo.offset + bufferInfo.size)
                    muxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                }
                encoder.releaseOutputBuffer(outIndex, false)
                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
            }
        }
        return trackIndex to muxerStarted
    }

    private fun loadClipBitmap(path: String, targetW: Int, targetH: Int): Bitmap? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        val raw = BitmapFactory.decodeFile(file.absolutePath) ?: return null
        return Bitmap.createScaledBitmap(raw, targetW, targetH, true).also {
            if (it !== raw) raw.recycle()
        }
    }

    private fun resolveDimensions(aspectRatio: String, resolution: String): Pair<Int, Int> {
        val baseShort = when (resolution) {
            "4K" -> 1080 // Safe hardware encoder ceiling across mobile devices
            "1080p" -> 1080
            else -> 720
        }
        return when (aspectRatio) {
            "9:16" -> {
                val w = (baseShort / 16) * 16
                val h = (((w * 16f) / 9f).roundToInt() / 16) * 16
                w to h
            }
            "1:1" -> {
                val s = (baseShort / 16) * 16
                s to s
            }
            else -> {
                val h = (baseShort / 16) * 16
                val w = (((h * 16f) / 9f).roundToInt() / 16) * 16
                w to h
            }
        }
    }
}
