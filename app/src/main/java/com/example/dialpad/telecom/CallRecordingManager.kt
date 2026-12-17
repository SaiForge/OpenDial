package com.example.dialpad.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import androidx.compose.runtime.Immutable
import com.example.dialpad.data.PermissionsHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Immutable
data class CallRecordingItem(
    val file: File,
    val name: String,
    val timestampMillis: Long,
    val sizeBytes: Long
)

@Immutable
data class RecordingUiState(
    val isRecording: Boolean = false,
    val durationSeconds: Long = 0L,
    val currentFileName: String? = null,
    val statusMessage: String? = null
)

class CallRecordingManager(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var recordingActive = false
    private var recordJob: Job? = null
    private var timerJob: Job? = null
    private var currentOutputFile: File? = null

    private val _state = MutableStateFlow(RecordingUiState())
    val state: StateFlow<RecordingUiState> = _state.asStateFlow()

    fun recordingsDirectory(): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        return File(base, "Recordings").apply {
            if (!exists()) mkdirs()
        }
    }

    @SuppressLint("MissingPermission")
    fun startRecording(callerLabel: String): Boolean {
        if (recordingActive || recordJob?.isActive == true) return true
        if (!PermissionsHelper.isGranted(context, Manifest.permission.RECORD_AUDIO)) {
            _state.update { it.copy(statusMessage = "Microphone permission required to record") }
            return false
        }

        val dir = recordingsDirectory()
        val safeName = callerLabel
            .replace(Regex("[^A-Za-z0-9+_-]"), "_")
            .trim('_')
            .ifBlank { "Call" }
            .take(28)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val targetFile = File(dir, "${safeName}_$stamp.m4a")

        recordingActive = true
        currentOutputFile = targetFile
        _state.value = RecordingUiState(
            isRecording = true,
            durationSeconds = 0L,
            currentFileName = targetFile.name,
            statusMessage = null
        )

        recordJob = scope.launch {
            runRecordingLoop(targetFile)
        }
        startTimer()
        return true
    }

    fun stopRecording(): File? {
        recordingActive = false
        timerJob?.cancel()
        timerJob = null

        val finishedFile = currentOutputFile
        return if (finishedFile != null && finishedFile.exists() && finishedFile.length() > 0L) {
            finishedFile
        } else {
            null
        }
    }

    fun clearStatusMessage() {
        _state.update { it.copy(statusMessage = null) }
    }

    fun listRecordings(): List<CallRecordingItem> {
        val dir = recordingsDirectory()
        val files = dir.listFiles { f ->
            f.isFile && f.extension.equals("m4a", ignoreCase = true) && f.length() > 0L
        } ?: return emptyList()
        return files
            .sortedByDescending { it.lastModified() }
            .map { file ->
                CallRecordingItem(
                    file = file,
                    name = file.nameWithoutExtension,
                    timestampMillis = file.lastModified(),
                    sizeBytes = file.length()
                )
            }
    }

    fun deleteRecording(file: File): Boolean {
        return try {
            file.delete()
        } catch (_: Exception) {
            false
        }
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (recordingActive && isActive) {
                delay(1000L)
                if (recordingActive) {
                    _state.update {
                        if (it.isRecording) it.copy(durationSeconds = it.durationSeconds + 1L) else it
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun runRecordingLoop(targetFile: File) {
        val sampleRate = 44100
        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val audioFormat = AudioFormat.ENCODING_PCM_16BIT
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
            .coerceAtLeast(4096)
        val bufferSize = minBuf * 2

        val candidateSources = listOf(
            MediaRecorder.AudioSource.VOICE_CALL,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.MIC
        )

        val audioManager = context.getSystemService(AudioManager::class.java)
        var chosenRecord: AudioRecord? = null
        var sawSilencedPolicy = false

        for (source in candidateSources) {
            if (!recordingActive) break
            val ar = try {
                AudioRecord(source, sampleRate, channelConfig, audioFormat, bufferSize)
            } catch (_: Exception) {
                null
            }
            if (ar != null && ar.state == AudioRecord.STATE_INITIALIZED) {
                try {
                    ar.startRecording()
                    if (ar.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        // Read a brief chunk so AudioService registers the active recording config
                        val probeBuf = ByteArray(minBuf)
                        ar.read(probeBuf, 0, probeBuf.size)
                        delay(150L)
                        val sessionId = ar.audioSessionId
                        val silenced = audioManager?.activeRecordingConfigurations
                            ?.firstOrNull { it.clientAudioSessionId == sessionId }
                            ?.isClientSilenced == true
                        if (!silenced) {
                            chosenRecord = ar
                            break
                        } else {
                            sawSilencedPolicy = true
                        }
                    }
                } catch (_: Exception) {
                }
            }
            try {
                ar?.stop()
            } catch (_: Exception) {
            }
            try {
                ar?.release()
            } catch (_: Exception) {
            }
        }

        if (chosenRecord == null) {
            recordingActive = false
            timerJob?.cancel()
            currentOutputFile = null
            targetFile.delete()
            _state.value = RecordingUiState(
                isRecording = false,
                statusMessage = if (sawSilencedPolicy) {
                    "Android blocks call recording for non-system apps on this device"
                } else {
                    "Call recording is unavailable on this device"
                }
            )
            return
        }

        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var trackIndex = -1
        var sawNonZeroAudio = false
        var silenceCheckFrames = 0
        var silencedByPolicy = false

        try {
            val mediaFormat = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC,
                sampleRate,
                1
            ).apply {
                setInteger(
                    MediaFormat.KEY_AAC_PROFILE,
                    MediaCodecInfo.CodecProfileLevel.AACObjectLC
                )
                setInteger(MediaFormat.KEY_BIT_RATE, 96000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, bufferSize)
            }

            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                configure(mediaFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }
            muxer = MediaMuxer(targetFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val pcmBuffer = ByteArray(minBuf)
            val bufferInfo = MediaCodec.BufferInfo()
            var presentationTimeUs = 0L

            while (recordingActive) {
                val readBytes = chosenRecord.read(pcmBuffer, 0, pcmBuffer.size)
                if (readBytes <= 0) {
                    delay(10L)
                    continue
                }

                if (!sawNonZeroAudio) {
                    var i = 0
                    while (i + 1 < readBytes) {
                        val sample = (pcmBuffer[i + 1].toInt() shl 8) or (pcmBuffer[i].toInt() and 0xFF)
                        if (abs(sample) > 12) {
                            sawNonZeroAudio = true
                            break
                        }
                        i += 2
                    }
                    silenceCheckFrames++
                    // After ~1.8s of PCM, check if Android AudioPolicy silenced this session
                    if (!sawNonZeroAudio && silenceCheckFrames == 40) {
                        val sessionId = chosenRecord.audioSessionId
                        val isSilenced = audioManager?.activeRecordingConfigurations
                            ?.firstOrNull { it.clientAudioSessionId == sessionId }
                            ?.isClientSilenced == true
                        if (isSilenced) {
                            silencedByPolicy = true
                            break
                        }
                    }
                }

                val inputIdx = codec.dequeueInputBuffer(10_000L)
                if (inputIdx >= 0) {
                    val inputBuf: ByteBuffer? = codec.getInputBuffer(inputIdx)
                    inputBuf?.clear()
                    inputBuf?.put(pcmBuffer, 0, readBytes)
                    val sampleCount = readBytes / 2
                    codec.queueInputBuffer(inputIdx, 0, readBytes, presentationTimeUs, 0)
                    presentationTimeUs += (sampleCount * 1_000_000L) / sampleRate
                }

                drainCodec(codec, muxer, bufferInfo, trackIndex, muxerStarted) { newTrack, started ->
                    trackIndex = newTrack
                    muxerStarted = started
                }
            }

            // Signal end of stream to MediaCodec
            val eosIdx = codec.dequeueInputBuffer(10_000L)
            if (eosIdx >= 0) {
                codec.queueInputBuffer(
                    eosIdx,
                    0,
                    0,
                    presentationTimeUs,
                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                )
            }
            drainCodec(codec, muxer, bufferInfo, trackIndex, muxerStarted, waitEos = true) { newTrack, started ->
                trackIndex = newTrack
                muxerStarted = started
            }
        } catch (_: Exception) {
            sawNonZeroAudio = false
        } finally {
            recordingActive = false
            timerJob?.cancel()
            timerJob = null
            try {
                chosenRecord.stop()
            } catch (_: Exception) {
            }
            try {
                chosenRecord.release()
            } catch (_: Exception) {
            }
            try {
                codec?.stop()
                codec?.release()
            } catch (_: Exception) {
            }
            try {
                if (muxerStarted) {
                    muxer?.stop()
                }
                muxer?.release()
            } catch (_: Exception) {
            }

            val finalMessage = when {
                silencedByPolicy -> {
                    targetFile.delete()
                    currentOutputFile = null
                    "Android blocks call audio capture for non-system dialers on this device"
                }
                !sawNonZeroAudio -> {
                    targetFile.delete()
                    currentOutputFile = null
                    "No audio captured during call (blocked by device audio policy)"
                }
                targetFile.exists() && targetFile.length() > 0L -> "Recording saved"
                else -> {
                    targetFile.delete()
                    currentOutputFile = null
                    null
                }
            }

            _state.value = RecordingUiState(
                isRecording = false,
                durationSeconds = 0L,
                currentFileName = null,
                statusMessage = finalMessage
            )
        }
    }

    private fun drainCodec(
        codec: MediaCodec,
        muxer: MediaMuxer,
        bufferInfo: MediaCodec.BufferInfo,
        initialTrackIndex: Int,
        initialMuxerStarted: Boolean,
        waitEos: Boolean = false,
        onMuxerState: (Int, Boolean) -> Unit
    ) {
        var trackIndex = initialTrackIndex
        var muxerStarted = initialMuxerStarted
        while (true) {
            val outIdx = codec.dequeueOutputBuffer(bufferInfo, if (waitEos) 10_000L else 0L)
            when {
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!muxerStarted) {
                        trackIndex = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                        muxerStarted = true
                        onMuxerState(trackIndex, true)
                    }
                }
                outIdx >= 0 -> {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0 &&
                        (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                        muxerStarted && trackIndex >= 0
                    ) {
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        muxer.writeSampleData(trackIndex, outBuf, bufferInfo)
                    }
                    val isEos = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                    codec.releaseOutputBuffer(outIdx, false)
                    if (isEos) break
                }
                else -> break
            }
        }
    }
}
