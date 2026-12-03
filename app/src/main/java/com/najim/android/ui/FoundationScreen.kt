package com.najim.android.ui

import androidx.compose.foundation.layout.*
import androidx.lifecycle.LifecycleOwner
import androidx.activity.compose.BackHandler
import com.najim.android.settings.AppearanceMode
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.najim.android.R
import com.najim.android.ocr.GalleryState
import com.najim.android.ocr.ScanMode
import com.najim.android.auth.GatewayLoginResult
import com.najim.android.auth.LoginAttemptState
import com.najim.android.auth.LoginProtocol
import com.najim.android.auth.SessionViewState
import com.najim.android.domain.VoucherInput
import com.najim.android.network.DiscoveryState
import com.najim.android.storage.ProfileState
import com.najim.android.storage.NetworkProfile
import com.najim.android.storage.SaveChoice
import com.najim.android.storage.SavedVoucher
import com.najim.android.storage.VaultRecord
import com.najim.android.storage.RetentionMode

@Composable
internal fun FoundationScreen(
    network: DiscoveryState, refreshNetwork: () -> Unit, attempt: LoginAttemptState,
    lifecycleOwner: LifecycleOwner,
    appearance: AppearanceMode, appearanceReady: Boolean, appearanceSaving: Boolean,
    appearanceFailed: Boolean, changeAppearance: (AppearanceMode) -> Unit,
    feedbackEnabled: Boolean, feedbackReady: Boolean, feedbackSaving: Boolean,
    feedbackFailed: Boolean, changeFeedback: (Boolean) -> Unit, scanAccepted: () -> Boolean,
    speechEnabled: Boolean, speechAvailable: Boolean, speechSaving: Boolean,
    speechFailed: Boolean, changeSpeech: (Boolean) -> Unit,
    readSessionAloud: (SessionViewState.Snapshot) -> Boolean, silenceAudio: () -> Unit,
    beginVoiceCapture: (() -> Unit) -> com.najim.android.feedback.GuidanceGate.Capture?,
    endVoiceCapture: (com.najim.android.feedback.GuidanceGate.Capture) -> Unit,
    profileState: ProfileState, refreshProfiles: () -> Boolean, createProfile: (String) -> Boolean,
    setRetention: (NetworkProfile, RetentionMode) -> Boolean,
    loadCard: (NetworkProfile, SavedVoucher, (VaultRecord) -> Unit) -> Boolean,
    deleteCard: (NetworkProfile, SavedVoucher) -> Boolean,
    sessionState: SessionViewState,
    sessionForeground: Boolean, pollSession: (SessionViewState.Snapshot) -> Boolean,
    statusDiagnostics: List<com.najim.android.auth.GatewayDiagnostic>,
    allowLoginDiagnosticCopy: (LoginAttemptState.Finished) -> Boolean,
    allowStatusDiagnosticCopy: (SessionViewState.Snapshot, List<com.najim.android.auth.GatewayDiagnostic>) -> Boolean,
    refreshSession: (Boolean, Boolean) -> Boolean, clearSession: () -> Unit,
    logoutSession: (SessionViewState.Snapshot, Boolean) -> Boolean,
    galleryState: GalleryState, chooseImage: (ScanMode) -> Unit, confirmImage: (GalleryState.Candidate) -> String?, cancelImage: () -> Unit,
    startLogin: (String, String?, LoginProtocol, Boolean, SaveChoice?) -> Boolean, cancelLogin: () -> Unit
) {
    // No rememberSaveable or persistent secrets. Replace form on network/profile catalog changes.
    var selectedProfile by remember(network, profileState.profiles) { mutableStateOf<NetworkProfile?>(null) }
    var form by remember(network, selectedProfile, profileState.profiles) { mutableStateOf(LoginFormState.empty()) }
    var scanMode by remember { mutableStateOf(ScanMode.OCR) }
    var voiceBusy by remember(network, selectedProfile) { mutableStateOf(false) }
    val operations = ScreenOperationState(attempt, sessionState, profileState.busy, voiceBusy, galleryState)
    val loginBusy = operations.loginBusy
    val busy = operations.busy
    val galleryActive = operations.galleryActive
    var section by remember { mutableStateOf(if (galleryActive) NajimSection.LOGIN else NajimSection.HOME) }
    LaunchedEffect(attempt) {
        if (section == NajimSection.LOGIN && attempt is LoginAttemptState.Finished &&
            attempt.result in setOf(GatewayLoginResult.MATCHING_SESSION, GatewayLoginResult.LEGACY_MATCHING_SESSION,
                GatewayLoginResult.ALREADY_CONNECTED)) {
            form = LoginFormState.empty()
            section = NajimSection.HOME
        }
    }
    val validation = form.validation
    val validPassword = form.validPassword
    fun navigate(next: NajimSection) {
        if (!operations.canNavigate || next == section) return
        silenceAudio()
        if (section == NajimSection.LOGIN) form = LoginFormState.empty()
        section = next
    }
    BackHandler(enabled = section != NajimSection.HOME && operations.canNavigate) {
        navigate(NajimSection.HOME)
    }
    Scaffold(bottomBar = {
        NajimNavigation(section, enabled = operations.canNavigate, select = ::navigate)
    }) { insets ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(insets).imePadding(), contentAlignment = Alignment.TopCenter) {
        val horizontalPadding = AdaptiveLayout.sidePadding(maxWidth.value).dp
        Column(Modifier.widthIn(max = 600.dp).fillMaxWidth().verticalScroll(key(section) { rememberScrollState() })
            .padding(horizontal = horizontalPadding, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            NajimHeader()
            Text(stringResource(section.label), Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary)
            when (section) {
                NajimSection.HOME -> {
                    HomeScreen(network, refreshNetwork, sessionState, operations.canStartNetwork, operations.canNavigate,
                        refreshSession, clearSession, logoutSession, readSessionAloud, statusDiagnostics,
                        foreground = sessionForeground,
                        allowDiagnosticCopy = { expected, reports ->
                            section == NajimSection.HOME && allowStatusDiagnosticCopy(expected, reports)
                        }, poll = { expected ->
                            if (section == NajimSection.HOME) pollSession(expected) else false
                        }, openLogin = { navigate(NajimSection.LOGIN) })
                    // Login returns here before asynchronous confirmed-save completion.
                    // Keep its storage outcome visible without exposing any credentials.
                    if (profileState.notice in setOf(com.najim.android.storage.ProfileNotice.SAVED,
                            com.najim.android.storage.ProfileNotice.FULL,
                            com.najim.android.storage.ProfileNotice.UNAVAILABLE))
                        ProfileNoticeText(profileState.notice)
                }
                NajimSection.CARDS -> {
                    CardsScreen(network, profileState, selectedProfile, operations.canNavigate,
                        select = {
                            if (selectedProfile !== it) form = LoginFormState.empty()
                            selectedProfile = it
                        }, refresh = refreshProfiles, create = createProfile, setRetention = setRetention,
                        load = loadCard, delete = deleteCard,
                        onLoaded = { record ->
                            if (section == NajimSection.CARDS && selectedProfile?.id == record.profileId) {
                                form = form.load(record)
                                section = NajimSection.LOGIN
                            }
                        }, onDeleting = {
                            form = LoginFormState.empty()
                        })
                }
                NajimSection.LOGIN -> {
            val currentProfile = selectedProfile
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.login_profile_heading), style = MaterialTheme.typography.labelLarge)
                    Text(if (currentProfile == null) stringResource(R.string.profile_none)
                        else currentProfile.name, style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = { navigate(NajimSection.CARDS) }, enabled = operations.canNavigate,
                        modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.nav_cards)) }
                }
            }
            Text(stringResource(R.string.login_mode_title), style = MaterialTheme.typography.titleMedium)
            Column(Modifier.selectableGroup()) {
                RadioChoice(stringResource(R.string.login_mode_username), !form.usePassword, operations.canEdit) {
                    form = form.changeMode(false)
                }
                RadioChoice(stringResource(R.string.login_mode_password), form.usePassword, operations.canEdit) {
                    form = form.changeMode(true)
                }
            }
            OutlinedTextField(
                value = form.username,
                onValueChange = { form = form.changeUsername(it) },
                textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.ContentOrLtr),
                modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = operations.canEdit,
                label = { Text(stringResource(R.string.voucher_label)) },
                visualTransformation = VisualTransformation.None,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
                isError = form.username.isNotEmpty() && validation.error != null
            )
            if (form.username.isNotEmpty() && validation.error != null) {
                Text(stringResource(when (validation.error) {
                    VoucherInput.Error.EMPTY -> R.string.error_empty
                    VoucherInput.Error.WHITESPACE -> R.string.error_whitespace
                    VoucherInput.Error.CONTROL_CHARACTER -> R.string.error_control
                    VoucherInput.Error.TOO_LONG -> R.string.error_length
                }))
            }
            key(network, selectedProfile) {
                VoiceInputPanel(lifecycleOwner, enabled = operations.canListen,
                    onListening = { voiceBusy = it }, beginCapture = beginVoiceCapture,
                    endCapture = endVoiceCapture,
                    onAccepted = { code ->
                        if (section == NajimSection.LOGIN && scanAccepted()) {
                            form = form.acceptScan(code)
                        }
                    })
                ScanPanel(lifecycleOwner, scanMode, { scanMode = it }, !operations.localBusy, galleryState,
                    chooseImage, confirmImage, cancelImage, onCode = { code ->
                        if (section == NajimSection.LOGIN && scanAccepted()) {
                            form = form.acceptScan(code)
                        }
                    })
            }
            if (form.usePassword) {
                OutlinedTextField(value = form.password, onValueChange = { form = form.changePassword(it) },
                    textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.ContentOrLtr),
                    modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = operations.canEdit,
                    label = { Text(stringResource(R.string.login_password)) },
                    visualTransformation = if (form.passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { form = form.togglePassword() }, enabled = operations.canEdit) {
                            Text(stringResource(if (form.passwordVisible) R.string.password_hide else R.string.password_show))
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    isError = !validPassword)
                if (!validPassword) Text(stringResource(R.string.login_invalid_input))
            }
            Text(stringResource(R.string.login_protocol), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.login_protocol_help), style = MaterialTheme.typography.bodySmall)
            Column(Modifier.selectableGroup()) {
                for (mode in LoginProtocol.entries) {
                    RadioChoice(stringResource(when (mode) {
                        LoginProtocol.HTTPS_PAP -> R.string.login_https
                        LoginProtocol.HTTP_PAP -> R.string.login_http_pap
                        LoginProtocol.HTTP_CHAP -> R.string.login_http_chap
                    }), form.protocol == mode, operations.canEdit) { form = form.changeProtocol(mode) }
                }
            }
            if (form.protocol.requiresConsent) {
                Text(stringResource(if (form.protocol == LoginProtocol.HTTP_PAP) R.string.login_pap_warning
                    else R.string.login_chap_warning), color = MaterialTheme.colorScheme.error)
                CheckChoice(stringResource(R.string.login_consent), form.consent, operations.canEdit) { form = form.approveHttp(it) }
            }
            if (selectedProfile != null) {
                CheckChoice(stringResource(R.string.profile_save_card), form.saveApproved,
                    operations.canEdit) { form = form.approveSave(it, selectedProfile) }
                if (form.saveApproved && form.protocol.requiresConsent) {
                    CheckChoice(stringResource(R.string.profile_save_legacy), form.legacySaveApproved,
                        operations.canEdit && form.consent) { form = form.approveLegacySave(it) }
                }
            }
            Button(onClick = {
                if (operations.canStartNetwork && section == NajimSection.LOGIN && network is DiscoveryState.Ready) {
                    val request = form.submission(selectedProfile)
                    if (request != null) {
                        form = form.clearApprovals()
                        if (startLogin(request.username, request.password, request.protocol,
                                request.consent, request.saveChoice)) form = form.clearCredentials()
                    }
                }
            }, modifier = Modifier.fillMaxWidth(), enabled = operations.canStartNetwork && network is DiscoveryState.Ready &&
                form.canSubmit(selectedProfile)) {
                Text(stringResource(R.string.login_submit))
            }
            if (sessionState == SessionViewState.Loading) {
                StatusNotice(stringResource(R.string.login_wait_status))
            }
            if (loginBusy) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                OutlinedButton(onClick = cancelLogin, enabled = attempt == LoginAttemptState.Running,
                    modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.login_cancel)) }
            }
            val message = when (attempt) {
                LoginAttemptState.Idle -> null
                LoginAttemptState.Running -> R.string.login_running
                LoginAttemptState.Cancelling -> R.string.login_cancelling
                LoginAttemptState.Cancelled -> R.string.login_cancelled
                is LoginAttemptState.Finished -> resultMessage(attempt.result)
            }
            if (message != null) Surface(shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant) {
                StatusNotice(stringResource(message), Modifier.fillMaxWidth().padding(12.dp))
            }
            if (attempt is LoginAttemptState.Finished) {
                LoginSupportNotice(attempt.result, allowCopy = {
                    section == NajimSection.LOGIN && allowLoginDiagnosticCopy(attempt)
                })
            }
            ProfileNoticeText(profileState.notice)
                }
                NajimSection.SETTINGS -> SettingsScreen(appearance, appearanceReady,
                    appearanceSaving, appearanceFailed, operations.canNavigate, changeAppearance,
                    feedbackEnabled, feedbackReady, feedbackSaving, feedbackFailed, changeFeedback,
                    speechEnabled, speechAvailable, speechSaving, speechFailed, changeSpeech)
            }
        }
        }
    }
}

private fun resultMessage(result: GatewayLoginResult): Int = when (result) {
    GatewayLoginResult.INVALID_INPUT -> R.string.login_invalid_input
    GatewayLoginResult.NETWORK_CHANGED -> R.string.login_network_changed
    GatewayLoginResult.INSECURE_HTTP_NOT_APPROVED -> R.string.login_consent_required
    GatewayLoginResult.ALREADY_CONNECTED -> R.string.login_existing_session
    GatewayLoginResult.BASELINE_UNKNOWN -> R.string.login_baseline_unknown
    GatewayLoginResult.UNSUPPORTED_PORTAL -> R.string.login_unsupported
    GatewayLoginResult.REQUEST_REJECTED -> R.string.login_rejected
    GatewayLoginResult.TRANSPORT_UNAVAILABLE -> R.string.login_unavailable
    GatewayLoginResult.ACCOUNT_MISMATCH -> R.string.login_account_mismatch
    GatewayLoginResult.SESSION_UNVERIFIED -> R.string.login_unverified
    GatewayLoginResult.MATCHING_SESSION -> R.string.login_matching
    GatewayLoginResult.LEGACY_MATCHING_SESSION -> R.string.login_legacy_matching
    GatewayLoginResult.ROUTER_USER_NOT_FOUND -> R.string.router_user_not_found
    GatewayLoginResult.ROUTER_INVALID_PASSWORD -> R.string.router_invalid_password
    GatewayLoginResult.ROUTER_INVALID_CREDENTIALS -> R.string.router_invalid_credentials
    GatewayLoginResult.ROUTER_DATA_LIMIT -> R.string.router_data_limit
    GatewayLoginResult.ROUTER_TIME_LIMIT -> R.string.router_time_limit
    GatewayLoginResult.ROUTER_ACCOUNT_EXPIRED -> R.string.router_account_expired
    GatewayLoginResult.ROUTER_SESSION_LIMIT -> R.string.router_session_limit
    GatewayLoginResult.ROUTER_ALREADY_LOGGED_IN -> R.string.router_already_logged_in
    GatewayLoginResult.ROUTER_DEVICE_RESTRICTED -> R.string.router_device_restricted
    GatewayLoginResult.ROUTER_RADIUS_TIMEOUT -> R.string.router_radius_timeout
    GatewayLoginResult.ROUTER_NO_VALID_PROFILE -> R.string.router_no_valid_profile
}
