package com.example.audio

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.sqrt
import kotlinx.coroutines.suspendCancellableCoroutine

class WavAudioPlayer {
    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    @Volatile
    private var activeTrack: AudioTrack? = null

    @Volatile
    private var activeMediaPlayer: MediaPlayer? = null

    @Volatile
    private var stopRequested = false

    suspend fun playAudioBytes(bytes: ByteArray, context: Context? = null) {
        if (bytes.isEmpty()) return
        if (isRiffWav(bytes)) {
            playWavBytes(bytes)
        } else if (context != null) {
            playEncodedAudioBytes(bytes, context)
        } else {
            playWavBytes(bytes)
        }
    }

    private fun isRiffWav(bytes: ByteArray): Boolean =
        bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()

    suspend fun playEncodedAudioBytes(audioBytes: ByteArray, context: Context) = withContext(Dispatchers.IO) {
        stop()
        if (audioBytes.isEmpty()) return@withContext
        stopRequested = false
        val tempFile = File.createTempFile("luna_tts_", ".mp3", context.cacheDir)
        try {
            tempFile.writeBytes(audioBytes)
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(tempFile.absolutePath)
                prepare()
            }
            activeMediaPlayer = player
            _isPlaying.value = true

            suspendCancellableCoroutine<Unit> { cont ->
                player.setOnCompletionListener {
                    if (cont.isActive) cont.resume(Unit)
                }
                player.setOnErrorListener { _, _, _ ->
                    if (cont.isActive) cont.resume(Unit)
                    true
                }
                cont.invokeOnCancellation {
                    try {
                        player.stop()
                    } catch (_: Exception) {
                    }
                }
                if (!stopRequested) {
                    player.start()
                } else if (cont.isActive) {
                    cont.resume(Unit)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("WavAudioPlayer", "Encoded audio playback error", e)
        } finally {
            try {
                activeMediaPlayer?.release()
            } catch (_: Exception) {
            }
            activeMediaPlayer = null
            _isPlaying.value = false
            tempFile.delete()
        }
    }

    suspend fun playWavBytes(wavBytes: ByteArray) = withContext(Dispatchers.IO) {
        stop()
        if (wavBytes.size <= 44) return@withContext

        stopRequested = false
        val sampleRate = parseSampleRate(wavBytes) ?: 24000
        val pcmOffset = findDataChunkOffset(wavBytes)
        val pcmLength = wavBytes.size - pcmOffset
        if (pcmLength <= 0) return@withContext

        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        activeTrack = track
        _isPlaying.value = true

        try {
            track.play()
            var offset = pcmOffset
            val chunkSize = minBuf
            while (offset < wavBytes.size && !stopRequested) {
                val toWrite = minOf(chunkSize, wavBytes.size - offset)
                val written = track.write(wavBytes, offset, toWrite)
                if (written < 0) break
                offset += written
            }
            if (!stopRequested) {
                try {
                    track.stop()
                } catch (_: IllegalStateException) {
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("WavAudioPlayer", "Playback error", e)
        } finally {
            try {
                track.release()
            } catch (_: Exception) {
            }
            if (activeTrack === track) activeTrack = null
            _isPlaying.value = false
        }
    }

    fun stop() {
        stopRequested = true
        try {
            activeTrack?.pause()
            activeTrack?.flush()
            activeTrack?.stop()
        } catch (_: Exception) {
        }
        try {
            activeMediaPlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        } catch (_: Exception) {
        }
        activeMediaPlayer = null
        _isPlaying.value = false
    }

    private fun parseSampleRate(wav: ByteArray): Int? {
        if (wav.size < 28) return null
        return ((wav[24].toInt() and 0xFF)) or
            ((wav[25].toInt() and 0xFF) shl 8) or
            ((wav[26].toInt() and 0xFF) shl 16) or
            ((wav[27].toInt() and 0xFF) shl 24)
    }

    private fun findDataChunkOffset(wav: ByteArray): Int {
        // Standard 44-byte RIFF header check
        if (wav.size >= 44 &&
            wav[0] == 'R'.code.toByte() &&
            wav[1] == 'I'.code.toByte() &&
            wav[2] == 'F'.code.toByte() &&
            wav[3] == 'F'.code.toByte()
        ) {
            var pos = 12
            while (pos + 8 <= wav.size) {
                val id = String(wav, pos, 4, Charsets.US_ASCII)
                val size = ((wav[pos + 4].toInt() and 0xFF)) or
                    ((wav[pos + 5].toInt() and 0xFF) shl 8) or
                    ((wav[pos + 6].toInt() and 0xFF) shl 16) or
                    ((wav[pos + 7].toInt() and 0xFF) shl 24)
                if (id == "data") {
                    return (pos + 8).coerceAtMost(wav.size)
                }
                if (size <= 0) break
                pos += 8 + size
            }
            return 44
        }
        return 0
    }
}

class SpeechInputController(
    private val context: Context,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onPartialResult: (String) -> Unit,
    private val onFinalResult: (String) -> Unit,
    private val onError: (String) -> Unit
) {
    private var recognizer: SpeechRecognizer? = null

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(languageTag: String = "id-ID") {
        if (!isAvailable()) {
            onError("Speech recognition service is unavailable on this device.")
            return
        }
        stop()

        val sr = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                onListeningChanged(true)
            }

            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                onListeningChanged(false)
            }

            override fun onError(error: Int) {
                onListeningChanged(false)
                val message = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH -> "Tidak ada suara yang terdeteksi. Coba lagi."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Waktu mendengarkan habis."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Izin mikrofon diperlukan."
                    else -> "Gagal mengenali suara (kode $error)."
                }
                onError(message)
            }

            override fun onResults(results: Bundle?) {
                onListeningChanged(false)
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = matches?.firstOrNull().orEmpty().trim()
                if (text.isNotEmpty()) {
                    onFinalResult(text)
                } else {
                    onError("Tidak ada teks yang dikenali.")
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = matches?.firstOrNull().orEmpty().trim()
                if (text.isNotEmpty()) {
                    onPartialResult(text)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        sr.startListening(intent)
    }

    fun stop() {
        try {
            recognizer?.stopListening()
            recognizer?.destroy()
        } catch (_: Exception) {
        }
        recognizer = null
        onListeningChanged(false)
    }
}

suspend fun speakNaturally(context: Context, text: String) = suspendCancellableCoroutine<Unit> { continuation ->
    val finished = AtomicBoolean(false)
    val engineRef = AtomicReference<TextToSpeech?>()
    val utteranceId = UUID.randomUUID().toString()

    fun finish(error: Throwable? = null) {
        if (finished.compareAndSet(false, true)) {
            engineRef.getAndSet(null)?.shutdown()
            if (continuation.isActive) {
                if (error == null) continuation.resume(Unit) else continuation.resumeWithException(error)
            }
        }
    }

    continuation.invokeOnCancellation {
        finished.set(true)
        engineRef.getAndSet(null)?.apply {
            stop()
            shutdown()
        }
    }

    val engine = TextToSpeech(context.applicationContext) { status ->
        Handler(Looper.getMainLooper()).post {
            if (finished.get()) return@post
            val tts = engineRef.get() ?: return@post
            if (status != TextToSpeech.SUCCESS) {
                finish(IllegalStateException("Android Text-to-Speech tidak berhasil diinisialisasi."))
                return@post
            }

            try {
                val languageResult = tts.setLanguage(Locale.forLanguageTag("id-ID"))
                if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
                    languageResult == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    tts.setLanguage(Locale.getDefault())
                }
                tts.setSpeechRate(0.94f)
                tts.setPitch(0.98f)
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) = Unit
                    override fun onDone(id: String?) {
                        if (id == utteranceId) finish()
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) {
                        if (id == utteranceId) {
                            finish(IllegalStateException("Android Text-to-Speech gagal memutar suara."))
                        }
                    }

                    override fun onError(id: String?, errorCode: Int) {
                        if (id == utteranceId) {
                            finish(IllegalStateException("Android Text-to-Speech gagal memutar suara ($errorCode)."))
                        }
                    }
                })
                val result = tts.speak(
                    text.replace(Regex("[*_`#~]"), "")
                        .replace(Regex("\\s+"), " ")
                        .trim(),
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    utteranceId
                )
                if (result == TextToSpeech.ERROR) {
                    finish(IllegalStateException("Android Text-to-Speech menolak teks."))
                }
            } catch (e: Exception) {
                finish(e)
            }
        }
    }
    engineRef.set(engine)
}

class ContinuousAudioRecorder(
    private val onAmplitudeChanged: (Float) -> Unit,
    private val onRecordingStateChanged: (Boolean) -> Unit
) {
    private var audioRecord: AudioRecord? = null
    private var recordingJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.IO)

    fun start() {
        if (audioRecord != null) return
        val sampleRate = 16000
        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val audioFormat = AudioFormat.ENCODING_PCM_16BIT
        val minBufSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat).coerceAtLeast(4096)

        try {
            val record = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                channelConfig,
                audioFormat,
                minBufSize
            )
            if (record.state == AudioRecord.STATE_INITIALIZED) {
                record.startRecording()
                audioRecord = record
                onRecordingStateChanged(true)

                recordingJob = scope.launch {
                    val buffer = ByteArray(minBufSize)
                    while (isActive && record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        val read = record.read(buffer, 0, buffer.size)
                        if (read > 0) {
                            var sum = 0.0
                            val shorts = read / 2
                            for (i in 0 until shorts) {
                                val s = (buffer[i * 2].toInt() and 0xFF) or (buffer[i * 2 + 1].toInt() shl 8)
                                val sample = s.toShort().toDouble()
                                sum += sample * sample
                            }
                            val rms = if (shorts > 0) sqrt(sum / shorts) else 0.0
                            val db = if (rms > 0) (20 * kotlin.math.log10(rms / 32767.0)).toFloat() else -60f
                            val normalized = ((db + 60f) / 60f).coerceIn(0f, 1f)
                            onAmplitudeChanged(normalized)
                        }
                        delay(50L)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("ContinuousAudio", "Failed to start AudioRecord", e)
            stop()
        }
    }

    fun stop() {
        recordingJob?.cancel()
        recordingJob = null
        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {
        }
        audioRecord = null
        onRecordingStateChanged(false)
        onAmplitudeChanged(0f)
    }
}

