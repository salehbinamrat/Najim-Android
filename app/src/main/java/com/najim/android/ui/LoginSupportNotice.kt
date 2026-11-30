package com.najim.android.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.najim.android.R
import com.najim.android.auth.GatewayLoginResult
import com.najim.android.auth.LoginSupportAction
import com.najim.android.auth.LoginSupportReport

@Composable
internal fun LoginSupportNotice(result: GatewayLoginResult, allowCopy: () -> Boolean) {
    val report = LoginSupportReport.from(result)
    if (report.action == LoginSupportAction.NO_ACTION) return
    val context = LocalContext.current
    val title = stringResource(R.string.login_support_title)
    val advice = stringResource(when (report.action) {
        LoginSupportAction.CHECK_INPUT -> R.string.login_help_input
        LoginSupportAction.RESELECT_NETWORK -> R.string.login_help_network
        LoginSupportAction.REVIEW_HTTP_CONSENT -> R.string.login_help_consent
        LoginSupportAction.CHECK_SESSION -> R.string.login_help_session
        LoginSupportAction.CHECK_PORTAL -> R.string.login_help_portal
        LoginSupportAction.CONTACT_SUPPORT -> R.string.login_help_support
        LoginSupportAction.CHECK_CONNECTION -> R.string.login_help_connection
        LoginSupportAction.CHECK_ALLOWANCE -> R.string.login_help_allowance
        LoginSupportAction.CHECK_VALIDITY -> R.string.login_help_validity
        LoginSupportAction.CHECK_OTHER_DEVICE -> R.string.login_help_other_device
        LoginSupportAction.CHECK_DEVICE_POLICY -> R.string.login_help_device_policy
        LoginSupportAction.WAIT_FOR_SERVER -> R.string.login_help_server
        LoginSupportAction.CHECK_PROFILE -> R.string.login_help_profile
        LoginSupportAction.NO_ACTION -> R.string.login_support_note
    })
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(advice)
        Text(stringResource(R.string.login_support_note), style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = {
            if (allowCopy()) context.getSystemService(ClipboardManager::class.java)
                ?.setPrimaryClip(ClipData.newPlainText(title, report.copyText()))
        }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.login_support_copy))
        }
    }
}
