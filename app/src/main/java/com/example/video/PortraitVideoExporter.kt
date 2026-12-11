package com.example.video

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class VideoMotionStyle(
    val displayName: String,
    val description: String
) {
    BREATHING_GLOW("Breathing Glow", "Pulsa lembut dengan cahaya twilight hangat"),
    CINEMATIC_ZOOM("Cinematic Zoom", "Zoom sinematik perlahan & transisi adegan"),
    ASTRAL_SPARKLE("Astral Sparkle", "Kilau partikel bintang dengan bingkai editorial")
}

object PortraitVideoExporter {

    suspend fun exportPortraitReelMp4(
        context: Context,
        frames: List<Bitmap>,
        personaName: String,
        tagline: String,
        motionStyle: VideoMotionStyle,
        onProgress: (Float) -> Unit = {}
    ): File = withContext(Dispatchers.Default) {
        require(frames.isNotEmpty()) { "At least one portrait bitmap is required." }

        val width = 720
        val height = 960
        val fps = 24
        val durationSeconds = 4
        val totalFrames = fps * durationSeconds

        val outDir = File(context.filesDir, "reels").apply { mkdirs() }
        val outFile = File(outDir, "luna_reel_${System.currentTimeMillis()}.mp4")

        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
            )
            setInteger(MediaFormat.KEY_BIT_RATE, 2_400_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

        var muxerStarted = false
        var trackIndex = -1
        var outputFrameIndex = 0L

        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = codec.createInputSurface()
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 42f
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                setShadowLayer(12f, 0f, 3f, Color.argb(180, 0, 0, 0))
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(230, 245, 200, 214)
                textSize = 24f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                setShadowLayer(8f, 0f, 2f, Color.argb(160, 0, 0, 0))
            }

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) {
                    codec.signalEndOfInputStream()
                }
                while (true) {
                    val status = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                    when {
                        status == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }
                        status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (muxerStarted) throw RuntimeException("Output format changed twice")
                            trackIndex = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                        status >= 0 -> {
                            val encodedData = codec.getOutputBuffer(status)
                                ?: throw RuntimeException("Encoder output buffer was null")
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                bufferInfo.size = 0
                            }
                            if (bufferInfo.size > 0 && muxerStarted) {
                                encodedData.position(bufferInfo.offset)
                                encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                val ptsUs = outputFrameIndex * (1_000_000L / fps)
                                outputFrameIndex++
                                val writeInfo = MediaCodec.BufferInfo().apply {
                                    set(bufferInfo.offset, bufferInfo.size, ptsUs, bufferInfo.flags)
                                }
                                muxer.writeSampleData(trackIndex, encodedData, writeInfo)
                            }
                            codec.releaseOutputBuffer(status, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                break
                            }
                        }
                    }
                }
            }

            for (i in 0 until totalFrames) {
                val progress = i.toFloat() / (totalFrames - 1).coerceAtLeast(1).toFloat()
                val canvas = inputSurface.lockCanvas(null)
                try {
                    drawAnimatedFrame(
                        canvas = canvas,
                        width = width,
                        height = height,
                        frames = frames,
                        progress = progress,
                        motionStyle = motionStyle,
                        personaName = personaName,
                        tagline = tagline,
                        paint = paint,
                        particlePaint = particlePaint,
                        titlePaint = titlePaint,
                        subPaint = subPaint
                    )
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }
                drainEncoder(endOfStream = false)
                onProgress((i + 1).toFloat() / totalFrames.toFloat())
            }

            drainEncoder(endOfStream = true)
            inputSurface.release()
        } finally {
            try {
                codec.stop()
            } catch (_: Exception) {
            }
            try {
                codec.release()
            } catch (_: Exception) {
            }
            try {
                if (muxerStarted) muxer.stop()
            } catch (_: Exception) {
            }
            try {
                muxer.release()
            } catch (_: Exception) {
            }
        }

        outFile
    }

    private fun drawAnimatedFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        frames: List<Bitmap>,
        progress: Float,
        motionStyle: VideoMotionStyle,
        personaName: String,
        tagline: String,
        paint: Paint,
        particlePaint: Paint,
        titlePaint: Paint,
        subPaint: Paint
    ) {
        canvas.drawColor(Color.rgb(13, 10, 20))

        // Select current & next bitmap for multi-frame crossfades
        val count = frames.size
        val scaledProgress = progress * count
        val currentIdx = scaledProgress.toInt().coerceIn(0, count - 1)
        val nextIdx = (currentIdx + 1) % count
        val localT = scaledProgress - currentIdx

        val currentBmp = frames[currentIdx]
        val nextBmp = frames[nextIdx]

        val baseScale = when (motionStyle) {
            VideoMotionStyle.BREATHING_GLOW -> 1.04f + 0.05f * sin(progress * 2f * PI).toFloat()
            VideoMotionStyle.CINEMATIC_ZOOM -> 1.02f + 0.14f * progress
            VideoMotionStyle.ASTRAL_SPARKLE -> 1.05f + 0.04f * cos(progress * 2f * PI).toFloat()
        }

        val panX = when (motionStyle) {
            VideoMotionStyle.CINEMATIC_ZOOM -> (progress - 0.5f) * 34f
            VideoMotionStyle.ASTRAL_SPARKLE -> sin(progress * 2f * PI).toFloat() * 14f
            VideoMotionStyle.BREATHING_GLOW -> 0f
        }
        val panY = when (motionStyle) {
            VideoMotionStyle.BREATHING_GLOW -> sin(progress * 2f * PI).toFloat() * 10f
            else -> 0f
        }

        paint.alpha = 255
        drawCenterCropBitmap(canvas, currentBmp, width, height, baseScale, panX, panY, paint)

        if (count > 1 && localT > 0.7f) {
            val crossAlpha = (((localT - 0.7f) / 0.3f) * 255f).toInt().coerceIn(0, 255)
            paint.alpha = crossAlpha
            drawCenterCropBitmap(canvas, nextBmp, width, height, baseScale, panX, panY, paint)
            paint.alpha = 255
        }

        // Twilight gradient scrim
        val scrimPaint = Paint().apply {
            shader = LinearGradient(
                0f,
                height * 0.45f,
                0f,
                height.toFloat(),
                intArrayOf(Color.TRANSPARENT, Color.argb(190, 13, 10, 20), Color.argb(235, 13, 10, 20)),
                floatArrayOf(0f, 0.7f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrimPaint)

        // Subtle bokeh / sparkle particles
        val particleCount = if (motionStyle == VideoMotionStyle.ASTRAL_SPARKLE) 18 else 10
        for (p in 0 until particleCount) {
            val seed = (p * 137.5f) % 360f
            val px = ((seed / 360f) * width + sin((progress * 2f * PI) + p).toFloat() * 28f)
            val py = ((height * ((p * 0.19f + progress * 0.45f) % 1.0f)))
            val radius = when (motionStyle) {
                VideoMotionStyle.ASTRAL_SPARKLE -> 3f + (p % 4) * 1.8f
                else -> 6f + (p % 5) * 4f
            }
            val alpha = ((0.35f + 0.45f * sin(progress * 2f * PI + p).toFloat()) * 140f)
                .toInt().coerceIn(20, 170)
            particlePaint.shader = RadialGradient(
                px, py, radius * 2f,
                intArrayOf(
                    if (p % 2 == 0) Color.argb(alpha, 245, 169, 184) else Color.argb(alpha, 246, 200, 146),
                    Color.TRANSPARENT
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(px, py, radius * 2f, particlePaint)
        }

        // Editorial title watermark at bottom
        if (personaName.isNotBlank()) {
            canvas.drawText(personaName, 44f, height - 98f, titlePaint)
        }
        if (tagline.isNotBlank()) {
            canvas.drawText(tagline.take(44), 44f, height - 56f, subPaint)
        }
    }

    private fun drawCenterCropBitmap(
        canvas: Canvas,
        bitmap: Bitmap,
        targetW: Int,
        targetH: Int,
        extraScale: Float,
        panX: Float,
        panY: Float,
        paint: Paint
    ) {
        val bw = bitmap.width.toFloat().coerceAtLeast(1f)
        val bh = bitmap.height.toFloat().coerceAtLeast(1f)
        val fillScale = maxOf(targetW / bw, targetH / bh) * extraScale
        val dx = (targetW - bw * fillScale) / 2f + panX
        val dy = (targetH - bh * fillScale) / 2f + panY

        val matrix = Matrix().apply {
            postScale(fillScale, fillScale)
            postTranslate(dx, dy)
        }
        canvas.drawBitmap(bitmap, matrix, paint)
    }

    suspend fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        displayNamePrefix: String
    ): Uri? = withContext(Dispatchers.IO) {
        val fileName = "${displayNamePrefix}_${System.currentTimeMillis()}.jpg"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/LunaAI")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext null
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } else {
            val dir = File(context.filesDir, "gallery_exports").apply { mkdirs() }
            val file = File(dir, fileName)
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            Uri.fromFile(file)
        }
    }

    suspend fun saveVideoToGallery(
        context: Context,
        mp4File: File,
        displayNamePrefix: String
    ): Uri? = withContext(Dispatchers.IO) {
        val fileName = "${displayNamePrefix}_${System.currentTimeMillis()}.mp4"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/LunaAI")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext null
            resolver.openOutputStream(uri)?.use { out ->
                mp4File.inputStream().use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } else {
            Uri.fromFile(mp4File)
        }
    }

    suspend fun saveAvatarBitmapToInternal(
        context: Context,
        bitmap: Bitmap
    ): String = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "avatars").apply { mkdirs() }
        val file = File(dir, "gen_avatar_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        file.absolutePath
    }
}
