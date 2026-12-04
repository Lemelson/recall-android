package com.recall.android.feature.editor

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.recall.android.designsystem.components.RecallGlassIconButton
import com.recall.android.designsystem.components.RecallSecondaryButton
import com.recall.android.designsystem.glass.LiquidGlassPill
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.domain.ai.AIModelCatalog
import com.recall.android.domain.ai.AIQuotaStatus
import com.recall.android.domain.model.AIProvider
import com.recall.android.domain.model.TranscriptionProvider
import com.recall.android.domain.model.UserSettings
import com.recall.android.domain.repository.AICardService
import com.recall.android.domain.repository.HapticsService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

internal const val MAX_RECORDING_SECONDS = 300

internal fun formatTimer(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    return String.format(Locale.US, "%d:%02d", safe / 60, safe % 60)
}

internal data class ActiveAIModelBadges(
    val llmLabel: String,
    val sttLabel: String,
)

internal fun resolveActiveAIModelBadges(settings: UserSettings?): ActiveAIModelBadges {
    if (settings == null) {
        return ActiveAIModelBadges(
            llmLabel = "Claude Opus 5.5",
            sttLabel = "Deepgram Nova-3",
        )
    }
    val llmLabel = when (settings.aiProvider) {
        AIProvider.ANTHROPIC -> {
            val id = settings.anthropicModel.trim().ifEmpty { UserSettings.DEFAULT_ANTHROPIC_MODEL }
            AIModelCatalog.findById(id)?.displayName ?: id
        }
        AIProvider.OPENROUTER -> {
            val id = settings.openRouterModel.trim().ifEmpty { UserSettings.DEFAULT_OPENROUTER_MODEL }
            AIModelCatalog.findById(id)?.displayName ?: id.substringAfterLast('/')
        }
    }
    val sttLabel = when (settings.transcriptionProvider) {
        TranscriptionProvider.DEEPGRAM -> {
            val model = settings.deepgramModel.trim().ifEmpty { UserSettings.DEFAULT_DEEPGRAM_MODEL }
            val pretty = model.replaceFirstChar { ch ->
                if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString()
            }
            "Deepgram $pretty"
        }
        TranscriptionProvider.OPENROUTER_WHISPER -> "OpenRouter Whisper"
    }
    return ActiveAIModelBadges(llmLabel = llmLabel, sttLabel = sttLabel)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ActiveAIModelBadgeRow(
    llmLabel: String,
    sttLabel: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    val aiViolet = Color(0xFF8C4DF2)
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
        verticalArrangement = Arrangement.spacedBy(RecallSpacing.xxs),
    ) {
        LiquidGlassPill(
            tint = aiViolet.copy(alpha = if (palette.isDark) 0.24f else 0.13f),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = if (palette.isDark) Color(0xFFC4A0FF) else aiViolet,
                modifier = Modifier.size(13.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = llmLabel,
                style = RecallTypography.caption2.copy(fontWeight = FontWeight.SemiBold),
                color = if (palette.isDark) Color(0xFFD8C2FF) else aiViolet,
            )
        }

        LiquidGlassPill(
            tint = palette.accent.copy(alpha = if (palette.isDark) 0.22f else 0.12f),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(13.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = sttLabel,
                style = RecallTypography.caption2.copy(fontWeight = FontWeight.SemiBold),
                color = palette.accent,
            )
        }
    }
}

/**
 * Reusable Spokenly-style voice dictation state controller backed by Android `MediaRecorder`
 * and [AICardService.transcribeAudio] (Deepgram Nova-3 by default).
 */
@Stable
internal class SpokenlyDictationController(
    val isRecording: Boolean,
    val isTranscribing: Boolean,
    val recordingElapsedSeconds: Int,
    val onToggleRecording: () -> Unit,
    val onCancelRecording: () -> Unit,
)

@Composable
internal fun rememberSpokenlyDictationController(
    aiCardService: AICardService,
    hapticsService: HapticsService?,
    quotaStatus: AIQuotaStatus? = null,
    onTranscript: (String) -> Unit,
    onError: (String) -> Unit,
    onBeforeStart: () -> Unit = {},
    onTranscribed: () -> Unit = {},
): SpokenlyDictationController {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val latestQuota by rememberUpdatedState(quotaStatus)
    val latestOnTranscript by rememberUpdatedState(onTranscript)
    val latestOnError by rememberUpdatedState(onError)
    val latestOnBeforeStart by rememberUpdatedState(onBeforeStart)
    val latestOnTranscribed by rememberUpdatedState(onTranscribed)

    var isRecording by remember { mutableStateOf(false) }
    var isTranscribing by remember { mutableStateOf(false) }
    var recordingElapsedSeconds by remember { mutableIntStateOf(0) }
    var recorderHolder by remember { mutableStateOf<AudioCaptureSession?>(null) }

    fun cancelRecording() {
        recorderHolder?.cancelAndDelete()
        recorderHolder = null
        isRecording = false
        recordingElapsedSeconds = 0
        hapticsService?.selection()
    }

    fun stopRecordingAndTranscribe() {
        val session = recorderHolder
        recorderHolder = null
        isRecording = false
        if (session == null) return

        val file = session.stopAndGetFile()
        if (file == null || !file.exists() || file.length() == 0L) {
            latestOnError("Recording was empty — try speaking again.")
            return
        }
        hapticsService?.impact(HapticsService.Impact.LIGHT)
        isTranscribing = true
        scope.launch {
            runCatching {
                val bytes = withContext(Dispatchers.IO) {
                    val data = file.readBytes()
                    file.delete()
                    data
                }
                aiCardService.transcribeAudio(bytes, mimeType = "audio/mp4")
            }.onSuccess { result ->
                isTranscribing = false
                latestOnTranscript(result.transcript)
                latestOnTranscribed()
                hapticsService?.notify(HapticsService.Notify.SUCCESS)
            }.onFailure { err ->
                isTranscribing = false
                latestOnError(err.message ?: "Voice transcription failed.")
                hapticsService?.notify(HapticsService.Notify.ERROR)
            }
        }
    }

    fun startRecording() {
        val quota = latestQuota
        if (quota != null && !quota.hasPersonalKey && quota.isTranscriptionQuotaExceeded) {
            latestOnError("Weekly dictation allowance reached. Add a personal Deepgram or OpenRouter key in Settings.")
            hapticsService?.notify(HapticsService.Notify.WARNING)
            return
        }
        latestOnBeforeStart()
        runCatching {
            AudioCaptureSession.start(context)
        }.onSuccess { session ->
            recorderHolder = session
            isRecording = true
            hapticsService?.impact(HapticsService.Impact.MEDIUM)
        }.onFailure { err ->
            latestOnError("Couldn't start audio recording: ${err.message.orEmpty()}")
            hapticsService?.notify(HapticsService.Notify.ERROR)
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            startRecording()
        } else {
            latestOnError("Microphone permission is needed for voice dictation.")
        }
    }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            recordingElapsedSeconds = 0
            while (isRecording) {
                delay(1_000L)
                recordingElapsedSeconds += 1
                if (recordingElapsedSeconds >= MAX_RECORDING_SECONDS) {
                    stopRecordingAndTranscribe()
                    break
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            recorderHolder?.cancelAndDelete()
            recorderHolder = null
        }
    }

    return SpokenlyDictationController(
        isRecording = isRecording,
        isTranscribing = isTranscribing,
        recordingElapsedSeconds = recordingElapsedSeconds,
        onToggleRecording = {
            if (isTranscribing) return@SpokenlyDictationController
            if (isRecording) {
                stopRecordingAndTranscribe()
            } else {
                val hasPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED
                if (hasPermission) {
                    startRecording()
                } else {
                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        },
        onCancelRecording = { cancelRecording() },
    )
}

/**
 * Spokenly-style one-tap Deepgram Nova-3 voice dictation bar with pulsing live recording indicator,
 * elapsed timer, cancel button, and transcribing spinner.
 */
@Composable
internal fun SpokenlyDictationBar(
    controller: SpokenlyDictationController,
    sttLabel: String,
    modifier: Modifier = Modifier,
    idleLabel: String = "Dictate",
    enabled: Boolean = true,
    trailingContent: (@Composable RowScope.() -> Unit)? = null,
) {
    val palette = LocalRecallColors.current
    val pulseTransition = rememberInfiniteTransition(label = "DictationPulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "DictationPulseAlpha",
    )

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
    ) {
        RecallSecondaryButton(
            text = when {
                controller.isRecording -> "Stop · ${formatTimer(controller.recordingElapsedSeconds)}"
                controller.isTranscribing -> "Transcribing…"
                else -> "$idleLabel · $sttLabel"
            },
            icon = if (controller.isRecording) Icons.Rounded.StopCircle else Icons.Rounded.Mic,
            tint = if (controller.isRecording) palette.error else palette.accent,
            enabled = enabled && !controller.isTranscribing,
            contentPadding = PaddingValues(horizontal = RecallSpacing.m, vertical = 9.dp),
            onClick = controller.onToggleRecording,
        )

        if (controller.isRecording) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .alpha(pulseAlpha)
                    .background(palette.error, CircleShape),
            )
            RecallGlassIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = "Cancel voice recording",
                tint = palette.textSecondary,
                size = 38.dp,
                onClick = controller.onCancelRecording,
            )
        }

        if (controller.isTranscribing) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = palette.accent,
            )
        }

        if (trailingContent != null && !controller.isRecording) {
            trailingContent()
        }
    }
}

/**
 * Lightweight Android `MediaRecorder` wrapper capturing M4A/AAC audio (16kHz / 64kbps)
 * for Deepgram Nova-3 / Whisper voice transcription.
 */
internal class AudioCaptureSession private constructor(
    private val recorder: MediaRecorder,
    private val outputFile: File,
) {
    fun stopAndGetFile(): File? {
        return try {
            recorder.stop()
            recorder.release()
            outputFile
        } catch (_: Exception) {
            runCatching { recorder.release() }
            outputFile.delete()
            null
        }
    }

    fun cancelAndDelete() {
        runCatching { recorder.stop() }
        runCatching { recorder.release() }
        outputFile.delete()
    }

    companion object {
        @Suppress("DEPRECATION")
        fun start(context: Context): AudioCaptureSession {
            val file = File(context.cacheDir, "ai_dictation_${System.currentTimeMillis()}.m4a")
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                MediaRecorder()
            }
            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(16_000)
                setAudioEncodingBitRate(64_000)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            return AudioCaptureSession(recorder, file)
        }
    }
}
