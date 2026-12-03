package com.najim.android.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.najim.android.feedback.GuidanceGate
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.najim.android.R
import com.najim.android.domain.SpokenReview

/** Local recognition preferred. System provider only after separate explicit consent;
 * no automatic fallback, audio files, password dictation or automatic login.
 */
@Composable
internal fun VoiceInputPanel(lifecycleOwner: LifecycleOwner, enabled: Boolean,
                            onListening: (Boolean) -> Unit,
                            beginCapture: (() -> Unit) -> GuidanceGate.Capture?,
                            endCapture: (GuidanceGate.Capture) -> Unit,
                            onAccepted: (String) -> Unit) {
    val context = LocalContext.current
    val currentListening by rememberUpdatedState(onListening)
    val currentAccepted by rememberUpdatedState(onAccepted)
    val currentEnabled by rememberUpdatedState(enabled)
    val currentBeginCapture by rememberUpdatedState(beginCapture)
    val currentEndCapture by rememberUpdatedState(endCapture)
    var ownerActive by remember { mutableStateOf(true) }
    var capture by remember { mutableStateOf<GuidanceGate.Capture?>(null) }
    var review by remember { mutableStateOf<SpokenReview?>(null) }
    var systemConfirmation by remember { mutableStateOf<Any?>(null) }
    var language by remember { mutableStateOf("ar-SA") }
    var notice by remember { mutableStateOf<Int?>(null) }
    var listening by remember { mutableStateOf(false) }
    val main = remember { Handler(Looper.getMainLooper()) }
    var recognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    var timeout by remember { mutableStateOf<Runnable?>(null) }
    fun finish() {
        timeout?.let(main::removeCallbacks)
        timeout = null
        val old = recognizer
        val lease = capture
        recognizer = null
        capture = null
        try {
            if (old != null) {
                runCatching { old.cancel() }
                runCatching { old.destroy() }
            }
        } finally {
            listening = false
            if (lease != null) {
                currentEndCapture(lease)
                currentListening(false)
            }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (ownerActive) notice = if (it) R.string.voice_permission_granted else R.string.voice_permission_denied
    }
    fun localAvailable(): Boolean = Build.VERSION.SDK_INT >= 31 && runCatching {
        SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    }.getOrDefault(false)
    DisposableEffect(lifecycleOwner) {
        ownerActive = true
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                finish()
                review = null
                systemConfirmation = null
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            ownerActive = false
            lifecycleOwner.lifecycle.removeObserver(observer)
            finish()
            review = null
            systemConfirmation = null
        }
    }
    LaunchedEffect(enabled) {
        if (!enabled) {
            finish()
            review = null
            systemConfirmation = null
        }
    }
    fun begin(systemProvider: Boolean) {
        if (!ownerActive || !currentEnabled || recognizer != null || capture != null ||
            !lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        review = null
        systemConfirmation = null
        notice = null
        if (!systemProvider && !localAvailable()) {
            notice = R.string.voice_unavailable
        } else if (systemProvider && !runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)) {
            notice = R.string.voice_no_service
        } else if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            notice = R.string.voice_permission
            try { permission.launch(Manifest.permission.RECORD_AUDIO) }
            catch (_: RuntimeException) { notice = R.string.voice_unavailable }
        } else if (recognizer == null && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            try {
                val lease = currentBeginCapture {
                    finish()
                    review = null
                    systemConfirmation = null
                } ?: run {
                    notice = R.string.voice_recognizer_busy
                    return
                }
                capture = lease
                listening = true
                currentListening(true)
                val instance = if (systemProvider) SpeechRecognizer.createSpeechRecognizer(context)
                    else if (Build.VERSION.SDK_INT >= 31) SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                    else { finish(); return }
                recognizer = instance
                instance.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) = Unit
                    override fun onBeginningOfSpeech() = Unit
                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() = Unit
                    override fun onPartialResults(partialResults: Bundle?) = Unit
                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                    override fun onError(error: Int) {
                        if (recognizer !== instance) return
                        finish()
                        notice = when (error) {
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> R.string.voice_permission_denied
                            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> R.string.voice_language_unavailable
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> R.string.voice_network_failure
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> R.string.voice_recognizer_busy
                            SpeechRecognizer.ERROR_NO_MATCH -> R.string.voice_no_match
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> R.string.voice_speech_timeout
                            SpeechRecognizer.ERROR_AUDIO -> R.string.voice_audio_failure
                            else -> R.string.voice_failed
                        }
                    }
                    override fun onResults(results: Bundle?) {
                        if (recognizer !== instance) return
                        val next = if (ownerActive && currentEnabled &&
                            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
                            SpokenReview.from(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty())
                        else null
                        finish()
                        review = next
                        notice = if (next == null) R.string.voice_failed else null
                    }
                })
                val limit = Runnable {
                    if (recognizer === instance) {
                        finish()
                        notice = R.string.voice_speech_timeout
                    }
                }
                timeout = limit
                if (!main.postDelayed(limit, 12_000L)) {
                    finish()
                    notice = R.string.voice_failed
                    return
                }
                instance.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                })
            } catch (_: RuntimeException) {
                finish()
                notice = R.string.voice_unavailable
            }
        }
    }
    AdaptiveActionPair(
        first = { modifier ->
            FilterChip(selected = language == "ar-SA", onClick = { language = "ar-SA"; review = null; systemConfirmation = null },
                modifier = modifier, enabled = enabled && !listening, label = { Text(stringResource(R.string.voice_arabic)) })
        },
        second = { modifier ->
            FilterChip(selected = language == "en-US", onClick = { language = "en-US"; review = null; systemConfirmation = null },
                modifier = modifier, enabled = enabled && !listening, label = { Text(stringResource(R.string.voice_english)) })
        }
    )
    OutlinedButton(onClick = { begin(false) }, enabled = enabled && !listening,
        modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.voice_input))
    }
    OutlinedButton(onClick = {
        if (ownerActive && currentEnabled && !listening &&
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
            systemConfirmation = Any()
    }, enabled = enabled && !listening,
        modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.voice_system)) }
    val approval = systemConfirmation
    if (approval != null && enabled && !listening) {
        AlertDialog(onDismissRequest = { if (systemConfirmation === approval) systemConfirmation = null },
            title = { Text(stringResource(R.string.voice_system)) },
            text = { Text(stringResource(R.string.voice_system_warning)) },
            confirmButton = { TextButton(onClick = {
                if (ownerActive && systemConfirmation === approval) {
                    systemConfirmation = null
                    begin(true)
                }
            }) { Text(stringResource(R.string.voice_system_accept)) } },
            dismissButton = { TextButton(onClick = { if (systemConfirmation === approval) systemConfirmation = null }) {
                Text(stringResource(R.string.voice_discard))
            } })
    }
    Text(stringResource(R.string.voice_hint), style = MaterialTheme.typography.bodySmall)
    if (listening) {
        StatusNotice(stringResource(R.string.voice_listening))
        OutlinedButton(onClick = { finish() }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.voice_stop))
        }
    }
    notice?.let { StatusNotice(stringResource(it)) }
    val displayed = review
    if (displayed != null && enabled && !listening) {
        Text(stringResource(if (displayed.options.size > 1) R.string.voice_review_multiple else R.string.voice_review))
        for ((index, reviewed) in displayed.options.withIndex()) {
            OutlinedButton(onClick = {
                if (ownerActive && currentEnabled && !listening &&
                    lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                    displayed.select(review, index)?.let { selected ->
                        review = null
                        currentAccepted(selected)
                    }
                }
            }, modifier = Modifier.fillMaxWidth()) {
                val privateLabel = stringResource(R.string.voice_private_option, index + 1)
                Text(stringResource(R.string.voice_accept_number, reviewed),
                    modifier = Modifier.clearAndSetSemantics { contentDescription = privateLabel })
            }
        }
        OutlinedButton(onClick = { if (review === displayed) review = null }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.voice_discard))
        }
    }
}
