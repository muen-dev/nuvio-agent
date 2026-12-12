@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.settings

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.R
import com.nuvio.tv.core.agent.AgentAccess
import com.nuvio.tv.core.agent.AgentApiServer
import com.nuvio.tv.core.agent.AgentApiStatus
import com.nuvio.tv.core.agent.AgentPairPage
import com.nuvio.tv.core.qr.QrCodeGenerator
import com.nuvio.tv.core.server.DeviceIpAddress
import com.nuvio.tv.ui.theme.NuvioTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

@HiltViewModel
class AgentApiSettingsViewModel @Inject constructor(
    private val access: AgentAccess,
    server: AgentApiServer,
    @ApplicationContext private val context: Context
) : ViewModel() {
    val state = access.state
    val status = server.status
    fun setEnabled(enabled: Boolean) = access.setEnabled(enabled)
    fun newKey() = access.newKey()
    fun address(): String? = DeviceIpAddress.get(context)
}

@Composable
internal fun AgentApiSettingsContent(
    viewModel: AgentApiSettingsViewModel = hiltViewModel(),
    initialFocusRequester: FocusRequester? = null
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingsDetailHeader(
            title = stringResource(R.string.agent_api_title),
            subtitle = stringResource(R.string.agent_api_subtitle)
        )
        SettingsGroupCard(modifier = Modifier.fillMaxWidth().weight(1f)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = NuvioTheme.spacing.sm),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "agent_enabled") {
                    SettingsToggleRow(
                        title = stringResource(R.string.agent_api_enable_title),
                        subtitle = stringResource(R.string.agent_api_enable_subtitle),
                        checked = state.enabled,
                        onToggle = { viewModel.setEnabled(!state.enabled) },
                        modifier = Modifier
                            .padding(top = NuvioTheme.spacing.xxs)
                            .then(if (initialFocusRequester != null) Modifier.focusRequester(initialFocusRequester) else Modifier)
                    )
                }
                if (state.enabled) {
                    item(key = "agent_new_key") {
                        SettingsActionRow(
                            title = stringResource(R.string.agent_api_new_key_title),
                            subtitle = stringResource(R.string.agent_api_new_key_subtitle),
                            trailingIcon = Icons.Default.Refresh,
                            onClick = viewModel::newKey
                        )
                    }
                    item(key = "agent_pairing") { PairingDetails(status, state.key, viewModel.address()) }
                }
            }
        }
    }
}

@Composable
private fun PairingDetails(status: AgentApiStatus, key: String, host: String?) {
    val problem = when {
        status == AgentApiStatus.FAILED -> stringResource(R.string.agent_api_port_busy, BuildConfig.AGENT_API_PORT)
        host == null -> stringResource(R.string.agent_api_no_network)
        else -> null
    }
    if (problem != null || host == null) {
        Text(
            text = problem.orEmpty(),
            style = MaterialTheme.typography.bodyMedium,
            color = NuvioTheme.colors.TextSecondary,
            modifier = Modifier.padding(NuvioTheme.spacing.md)
        )
        return
    }
    val qr = remember(host, key) {
        QrCodeGenerator.generate(AgentPairPage.url(host, BuildConfig.AGENT_API_PORT, key), size = 420, margin = 2).asImageBitmap()
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(NuvioTheme.spacing.md),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(bitmap = qr, contentDescription = stringResource(R.string.agent_api_qr_description), modifier = Modifier.size(150.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                stringResource(R.string.agent_api_scan),
                style = MaterialTheme.typography.bodyMedium,
                color = NuvioTheme.colors.TextPrimary
            )
            PairingValue(stringResource(R.string.agent_api_address), "http://$host:${BuildConfig.AGENT_API_PORT}")
            PairingValue(stringResource(R.string.agent_api_key), key)
        }
    }
}

@Composable
private fun PairingValue(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.bodySmall, color = NuvioTheme.colors.TextTertiary)
        Text(
            value,
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
            color = NuvioTheme.colors.TextPrimary
        )
    }
}
