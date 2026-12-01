package com.najim.android

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.najim.android.ocr.GalleryImport
import com.najim.android.ocr.GalleryState
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.najim.android.auth.AndroidGatewayTransport
import com.najim.android.auth.LoginAttemptController
import com.najim.android.auth.LoginAttemptState
import com.najim.android.auth.DiagnosticActionScope
import com.najim.android.auth.SessionRefreshController
import com.najim.android.auth.SessionViewState
import com.najim.android.network.DiscoveryState
import com.najim.android.network.WifiDiscovery
import com.najim.android.network.NetworkActionScope
import com.najim.android.ui.FoundationScreen
import com.najim.android.ui.NajimTheme
import com.najim.android.storage.AndroidVault
import com.najim.android.storage.ProfileController
import com.najim.android.storage.ProfileState
import java.util.concurrent.Executors
import com.najim.android.settings.AppearanceMode
import com.najim.android.settings.AppearancePreferences
import com.najim.android.feedback.AndroidTonePlayer
import com.najim.android.feedback.ArabicSpeech
import com.najim.android.feedback.GuidanceGate
import com.najim.android.feedback.SpeechPolicy
import com.najim.android.feedback.SpeechCue

class MainActivity : ComponentActivity() {
    private val tonePlayer = AndroidTonePlayer()
    private lateinit var speechPlayer: ArabicSpeech
    private val guidance = GuidanceGate({ cue ->
        tonePlayer.stop()
        speechPlayer.speak(cue)
    }, tonePlayer::play)
    private var resumed by mutableStateOf(false)
    private var started = false
    private var startingDiscovery = false
    private var attemptHttpApproved = false
    private var audioAllowed = false
    private val speechEnabled = mutableStateOf(false)
    private val speechAvailable = mutableStateOf(false)
    private val speechSaving = mutableStateOf(false)
    private val speechFailed = mutableStateOf(false)
    private val feedbackEnabled = mutableStateOf(false)
    private val feedbackReady = mutableStateOf(false)
    private val feedbackSaving = mutableStateOf(false)
    private val feedbackFailed = mutableStateOf(false)
    private val appearance = mutableStateOf(AppearanceMode.SYSTEM)
    private val appearanceReady = mutableStateOf(false)
    private val appearanceSaving = mutableStateOf(false)
    private val appearanceFailed = mutableStateOf(false)
    private lateinit var appearancePreferences: AppearancePreferences
    private val discoveryState = mutableStateOf<DiscoveryState>(DiscoveryState.Unavailable)
    private val attemptState = mutableStateOf<LoginAttemptState>(LoginAttemptState.Idle)
    private val inputGeneration = mutableStateOf(0)
    private lateinit var discovery: WifiDiscovery
    private lateinit var attempts: LoginAttemptController
    private lateinit var profiles: ProfileController
    private val profileState = mutableStateOf(ProfileState())
    private lateinit var session: SessionRefreshController
    private val sessionState = mutableStateOf<SessionViewState>(SessionViewState.Idle)
    private val statusDiagnostics = mutableStateOf<List<com.najim.android.auth.GatewayDiagnostic>>(emptyList())
    private lateinit var gallery: GalleryImport
    private var galleryNetwork: DiscoveryState? = null
    private val galleryState = mutableStateOf<GalleryState>(GalleryState.Idle)
    private val picker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (::gallery.isInitialized) gallery.pickerResult(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Protect credentials, scanned images and subscriber session information from
        // ordinary screenshots, screen recording and recent-task previews.
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        gallery = GalleryImport(applicationContext.contentResolver, galleryWorker) {
            galleryState.value = it
            if (it == GalleryState.Idle) galleryNetwork = null
        }
        val main = Handler(Looper.getMainLooper())
        val transport = AndroidGatewayTransport(applicationContext) { selected, report, cancelled ->
            main.post {
                if (started && !isDestroyed && discoveryState.value == selected && !cancelled() &&
                    sessionState.value == SessionViewState.Loading) {
                    statusDiagnostics.value = (statusDiagnostics.value + report).takeLast(2)
                }
            }
        }
        speechPlayer = ArabicSpeech(applicationContext) { available ->
            speechAvailable.value = available
        }
        appearancePreferences = AppearancePreferences(applicationContext)
        storageWorker.execute {
            val loaded = runCatching { appearancePreferences.read() }
            val audio = runCatching { appearancePreferences.readFeedbackEnabled() }
            val speech = runCatching { appearancePreferences.readSpeechEnabled() }
            main.post {
                if (!isDestroyed) {
                    appearance.value = loaded.getOrDefault(AppearanceMode.SYSTEM)
                    appearanceFailed.value = loaded.isFailure
                    appearanceReady.value = true
                    feedbackEnabled.value = audio.getOrDefault(false)
                    feedbackFailed.value = audio.isFailure
                    feedbackReady.value = true
                    audioAllowed = feedbackEnabled.value && audio.isSuccess
                    speechEnabled.value = speech.getOrDefault(false)
                    speechFailed.value = speech.isFailure
                    syncGuidance()
                }
            }
        }
        profiles = ProfileController(storageWorker, { task -> main.post { task() } },
            AndroidVault.create(applicationContext), { profileState.value = it })
        attempts = LoginAttemptController(
            worker = loginWorker,
            dispatch = { task -> main.post { task() } },
            login = transport::login,
            publish = { next ->
                val previous = attemptState.value
                attemptState.value = next
                if (previous != next && next !is LoginAttemptState.Finished) {
                    speechPlayer.silence()
                    tonePlayer.stop()
                }
                // The explicit login approval covers verification/status reads of
                // that same successful attempt only, never a later automatic downgrade.
                if (started && next is LoginAttemptState.Finished && ::session.isInitialized) {
                    when (next.result) {
                        com.najim.android.auth.GatewayLoginResult.MATCHING_SESSION -> refreshInitialSession(false)
                        com.najim.android.auth.GatewayLoginResult.LEGACY_MATCHING_SESSION -> refreshInitialSession(true)
                        com.najim.android.auth.GatewayLoginResult.ALREADY_CONNECTED,
                        com.najim.android.auth.GatewayLoginResult.SESSION_UNVERIFIED -> refreshInitialSession(attemptHttpApproved)
                        else -> Unit
                    }
                }
                if (next is LoginAttemptState.Finished || next == LoginAttemptState.Cancelled)
                    attemptHttpApproved = false
                // Discovery may have changed while the old login worker was cancelling.
                // Once it drains, read only the current network, never replay credentials.
                if ((next == LoginAttemptState.Cancelled ||
                        (next == LoginAttemptState.Idle && previous == LoginAttemptState.Cancelling)) &&
                    started && ::session.isInitialized) refreshInitialSession()
                // Start any follow-up read first so Loading does not cut the login cue.
                if (previous != next) guidance.emit(SpeechPolicy.login(next))
            },
            saveConfirmed = { profiles.save(it) }
        )
        session = SessionRefreshController(loginWorker, { task -> main.post { task() } },
            transport::refreshStatus, { next ->
                val previous = sessionState.value
                sessionState.value = next
                if (next !is SessionViewState.Snapshot)
                    statusDiagnostics.value = emptyList()
                if (previous != next) {
                    if (next == SessionViewState.Loading || next is SessionViewState.Snapshot)
                        speechPlayer.silenceMetrics()
                    else speechPlayer.silence()
                    guidance.emit(SpeechPolicy.session(next))
                }
            }, transport::logout)
        discovery = WifiDiscovery(this) {
            val changed = discoveryState.value != it
            if (changed) {
                guidance.cancelCapture()
                tonePlayer.stop()
                speechPlayer.silence()
            }
            // Publish the new selection before synchronous controller notifications.
            discoveryState.value = it
            attempts.networkChanged(it)
            session.networkChanged(it)
            if (changed && started && !startingDiscovery) {
                // Even A -> B -> A before recomposition invalidates the old form,
                // profile selection, credentials and per-attempt approvals.
                inputGeneration.value += 1
                gallery.cancel()
                profiles.reload()
                refreshInitialSession()
            }
        }
        enableEdgeToEdge()
        setContent {
            NajimTheme(appearance.value) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    key(inputGeneration.value) {
                        val scope = NetworkActionScope(discoveryState.value, inputGeneration.value)
                        FoundationScreen(scope.network, {
                            val before = discoveryState.value
                            discovery.refresh()
                            if (before == discoveryState.value) refreshInitialSession()
                        }, attemptState.value,
                            lifecycleOwner = this@MainActivity,
                            appearance = appearance.value,
                            appearanceReady = appearanceReady.value,
                            appearanceSaving = appearanceSaving.value,
                            appearanceFailed = appearanceFailed.value,
                            changeAppearance = ::changeAppearance,
                            feedbackEnabled = feedbackEnabled.value,
                            feedbackReady = feedbackReady.value,
                            feedbackSaving = feedbackSaving.value,
                            feedbackFailed = feedbackFailed.value,
                            changeFeedback = ::changeFeedback,
                            speechEnabled = speechEnabled.value,
                            speechAvailable = speechAvailable.value,
                            speechSaving = speechSaving.value,
                            speechFailed = speechFailed.value,
                            changeSpeech = ::changeSpeech,
                            readSessionAloud = { expected ->
                                val active = expected.status as? com.najim.android.auth.SessionStatus.Active
                                if (resumed && acceptsNetworkAction(scope) && guidance.mayOutput() &&
                                    sessionState.value === expected && active != null && !session.busy) {
                                    tonePlayer.stop()
                                    if (!speechAvailable.value) {
                                        // Initialization never queues sensitive session metrics.
                                        // A fresh explicit tap is required once the local voice is ready.
                                        speechPlayer.prepare()
                                        false
                                    } else speechPlayer.speakMetrics(active.account.metrics, active.legacy)
                                } else false
                            },
                            silenceAudio = { tonePlayer.stop(); speechPlayer.silence() },
                            beginVoiceCapture = { cancel ->
                                if (!acceptsScanAction(scope)) null
                                else guidance.beginCapture(cancel)?.also {
                                    tonePlayer.stop()
                                    speechPlayer.silence()
                                }
                            },
                            endVoiceCapture = guidance::endCapture,
                            scanAccepted = {
                                if (!acceptsScanAction(scope)) false
                                else {
                                    guidance.emit(SpeechCue.SCAN_ACCEPTED)
                                    true
                                }
                            },
                            profileState = profileState.value,
                            refreshProfiles = { profiles.refresh() },
                            createProfile = { name ->
                                if (!acceptsNetworkAction(scope)) false
                                else profiles.create(scope.network, name)
                            },
                            setRetention = { profile, mode ->
                                if (!acceptsNetworkAction(scope) || session.busy || attemptState.value == LoginAttemptState.Running ||
                                    attemptState.value == LoginAttemptState.Cancelling || galleryState.value != GalleryState.Idle) false
                                else profiles.setRetention(scope.network, profile, mode)
                            },
                            loadCard = { profile, card, fill ->
                                if (!acceptsNetworkAction(scope) || session.busy || attemptState.value == LoginAttemptState.Running ||
                                    attemptState.value == LoginAttemptState.Cancelling || galleryState.value != GalleryState.Idle) false
                                else profiles.loadCard(scope.network, profile, card) { record ->
                                    if (acceptsNetworkAction(scope)) fill(record)
                                }
                            },
                            deleteCard = { profile, card ->
                                if (!acceptsNetworkAction(scope) || session.busy || attemptState.value == LoginAttemptState.Running ||
                                    attemptState.value == LoginAttemptState.Cancelling || galleryState.value != GalleryState.Idle) false
                                else profiles.deleteCard(scope.network, profile, card)
                            },
                            sessionState = sessionState.value,
                            sessionForeground = resumed,
                            pollSession = { expected ->
                                if (!resumed || !acceptsNetworkAction(scope) || profiles.busy ||
                                    attemptState.value == LoginAttemptState.Running ||
                                    attemptState.value == LoginAttemptState.Cancelling ||
                                    galleryState.value != GalleryState.Idle) false
                                else session.refreshPeriodic(scope.network, expected)
                            },
                            statusDiagnostics = statusDiagnostics.value,
                            allowLoginDiagnosticCopy = { expected ->
                                DiagnosticActionScope.permits(scope, discoveryState.value, inputGeneration.value,
                                    started && resumed, expected, attemptState.value)
                            },
                            allowStatusDiagnosticCopy = { expected, reports ->
                                DiagnosticActionScope.permits(scope, discoveryState.value, inputGeneration.value,
                                    started && resumed, expected, sessionState.value) &&
                                    reports === statusDiagnostics.value
                            },
                            refreshSession = { legacy, consent ->
                                if (!resumed || !acceptsNetworkAction(scope) ||
                                    attemptState.value == LoginAttemptState.Running ||
                                    attemptState.value == LoginAttemptState.Cancelling ||
                                    galleryState.value != GalleryState.Idle) false
                                else session.refresh(scope.network, legacy, consent)
                            }, clearSession = {
                                if (resumed && scope.permits(discoveryState.value, inputGeneration.value, started))
                                    session.invalidate()
                            },
                            logoutSession = { expected, consent ->
                                if (!resumed || !acceptsNetworkAction(scope) ||
                                    attemptState.value == LoginAttemptState.Running ||
                                    attemptState.value == LoginAttemptState.Cancelling ||
                                    galleryState.value != GalleryState.Idle) false
                                else session.logout(scope.network, expected, consent)
                            },
                            galleryState = galleryState.value,
                            chooseImage = { mode ->
                                if (acceptsScanAction(scope) && gallery.beginPicker(mode)) {
                                    galleryNetwork = scope.network
                                    try { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                                    catch (_: RuntimeException) { gallery.pickerResult(null) }
                                }
                            }, confirmImage = { expected ->
                                if (acceptsScanAction(scope)) gallery.confirm(expected) else null
                            }, cancelImage = {
                                if (acceptsScanAction(scope)) gallery.cancel()
                            },
                            startLogin = { user, password, mode, consent, saveChoice ->
                                if (!resumed || !acceptsNetworkAction(scope) || session.busy || profiles.busy ||
                                    (saveChoice != null && !profiles.accepts(saveChoice.profile))) false
                                else {
                                    session.invalidate()
                                    attemptHttpApproved = mode.requiresConsent && consent
                                    attempts.start(scope.network, user, password, mode, consent, saveChoice).also {
                                        if (!it) attemptHttpApproved = false
                                    }
                                }
                            }, cancelLogin = attempts::cancel)
                    }
                }
            }
        }
    }

    // Scanning itself is local and must also work without a Wi-Fi gateway.
    private fun acceptsScanAction(scope: NetworkActionScope): Boolean =
        started && resumed && scope.sameLifetime(discoveryState.value, inputGeneration.value)

    private fun acceptsNetworkAction(scope: NetworkActionScope): Boolean =
        scope.permits(discoveryState.value, inputGeneration.value, started)

    private fun changeAppearance(mode: AppearanceMode) {
        if (!appearanceReady.value || appearanceSaving.value || mode == appearance.value) return
        appearanceSaving.value = true
        appearanceFailed.value = false
        val main = Handler(Looper.getMainLooper())
        storageWorker.execute {
            val saved = runCatching { appearancePreferences.write(mode) }.getOrDefault(false)
            main.post {
                if (!isDestroyed) {
                    if (saved) appearance.value = mode
                    appearanceFailed.value = !saved
                    appearanceSaving.value = false
                }
            }
        }
    }

    private fun changeFeedback(enabled: Boolean) {
        if (!feedbackReady.value || feedbackSaving.value || speechSaving.value ||
            (enabled == feedbackEnabled.value && !feedbackFailed.value)) return
        feedbackSaving.value = true
        feedbackFailed.value = false
        if (!enabled) {
            audioAllowed = false
            syncGuidance()
        }
        val main = Handler(Looper.getMainLooper())
        storageWorker.execute {
            val saved = runCatching { appearancePreferences.writeFeedbackEnabled(enabled) }.getOrDefault(false)
            main.post {
                if (!isDestroyed) {
                    if (saved) feedbackEnabled.value = enabled
                    feedbackFailed.value = !saved
                    // Fail silent if disabling could not be persisted, until explicit retry.
                    audioAllowed = saved && enabled
                    syncGuidance()
                    feedbackSaving.value = false
                }
            }
        }
    }

    private fun syncGuidance() {
        val speech = speechEnabled.value && !speechFailed.value && !speechSaving.value
        guidance.configure(audioAllowed, speech)
        guidance.foreground(resumed)
        if (resumed && audioAllowed && speech) speechPlayer.prepare() else speechPlayer.stop()
        if (!resumed || !audioAllowed || speech) tonePlayer.stop()
    }

    private fun changeSpeech(enabled: Boolean) {
        if (!feedbackReady.value || !audioAllowed || feedbackSaving.value || speechSaving.value ||
            (enabled == speechEnabled.value && !speechFailed.value)) return
        speechSaving.value = true
        speechFailed.value = false
        syncGuidance()
        val main = Handler(Looper.getMainLooper())
        storageWorker.execute {
            val saved = runCatching { appearancePreferences.writeSpeechEnabled(enabled) }.getOrDefault(false)
            main.post {
                if (!isDestroyed) {
                    if (saved) speechEnabled.value = enabled
                    speechFailed.value = !saved
                    speechSaving.value = false
                    syncGuidance()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        syncGuidance()
    }

    override fun onPause() {
        resumed = false
        guidance.foreground(false)
        guidance.cancelCapture()
        syncGuidance()
        super.onPause()
    }

    override fun onStart() {
        super.onStart()
        started = true
        startingDiscovery = true
        try { discovery.start() } finally { startingDiscovery = false }
        // A picker may outlive onStop. Compare its original network with the
        // newly observed selection, not the temporary Unavailable on stop.
        if (galleryNetwork != null && galleryNetwork != discoveryState.value) gallery.cancel()
        profiles.reload()
        refreshInitialSession()
    }

    private fun refreshInitialSession(legacy: Boolean? = null) {
        if (!started || !::session.isInitialized ||
            attemptState.value == LoginAttemptState.Running ||
            attemptState.value == LoginAttemptState.Cancelling ||
            galleryState.value != GalleryState.Idle) return
        if (legacy == null) session.refreshAutomatic(discoveryState.value)
        else session.refresh(discoveryState.value, legacy, legacy)
    }

    override fun onStop() {
        started = false
        attemptHttpApproved = false
        attempts.invalidate()
        profiles.clear()
        session.invalidate()
        gallery.stop()
        inputGeneration.value += 1
        discovery.stop()
        super.onStop()
    }

    override fun onDestroy() {
        resumed = false
        guidance.foreground(false)
        guidance.cancelCapture()
        syncGuidance()
        attempts.dispose()
        profiles.dispose()
        session.dispose()
        gallery.dispose()
        super.onDestroy()
    }

    companion object {
        // Serialize requests even across Activity recreation. Never interrupt an uncertain POST and retry it.
        private val loginWorker = java.util.concurrent.ThreadPoolExecutor(
            1, 1, 0L, java.util.concurrent.TimeUnit.MILLISECONDS,
            java.util.concurrent.ArrayBlockingQueue<Runnable>(1),
            java.util.concurrent.ThreadPoolExecutor.AbortPolicy())
        private val storageWorker = Executors.newSingleThreadExecutor()
        private val galleryWorker = java.util.concurrent.ThreadPoolExecutor(
            1, 1, 0L, java.util.concurrent.TimeUnit.MILLISECONDS,
            java.util.concurrent.ArrayBlockingQueue<Runnable>(1),
            java.util.concurrent.ThreadPoolExecutor.AbortPolicy())
    }
}
