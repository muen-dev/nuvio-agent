package com.nuvio.tv.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Place
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.tv.livetv.news.NewsLocal
import com.nuvio.tv.livetv.news.NewsTopic
import com.nuvio.tv.livetv.news.NewsViewModel
import com.nuvio.tv.livetv.news.ZipDialog
import com.nuvio.tv.ui.theme.NuvioTheme

/** News, in Nuvio's settings (next to Sports): your ZIP for Local, and the page's rows. */
@Composable
fun NewsSettingsContent(
    initialFocusRequester: FocusRequester? = null,
    viewModel: NewsViewModel = hiltViewModel()
) {
    val zip by viewModel.zip.collectAsStateWithLifecycle()
    val hidden by viewModel.hiddenRows.collectAsStateWithLifecycle()
    val market = remember(zip) { NewsLocal.marketOf(zip) }
    var zipOpen by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)) {
        SettingsDetailHeader(title = "News", subtitle = "Your local area, and what the News page shows")
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)
        ) {
            item(key = "local") {
                SettingsGroupCard(title = "Local News") {
                    SettingsActionRow(
                        title = "ZIP Code",
                        subtitle = if (market == null) "Local shows stations from every city. Enter your ZIP to see only yours"
                        else "Local shows only this area. The ZIP stays on this TV",
                        value = if (market == null) "Not set" else "$zip  ·  ${NewsLocal.placeOf(market)}",
                        leadingIcon = Icons.Default.Place,
                        onClick = { zipOpen = true },
                        modifier = if (initialFocusRequester != null) Modifier.focusRequester(initialFocusRequester) else Modifier
                    )
                    if (market != null) {
                        SettingsActionRow(
                            title = "Clear ZIP Code",
                            subtitle = "Go back to local stations from every city",
                            onClick = { viewModel.setZip("") }
                        )
                    }
                }
            }
            item(key = "rows") {
                SettingsGroupCard(title = "Rows on the News Page") {
                    (listOf(NewsTopic.TOP) + NewsTopic.SHELVES).forEach { t ->
                        SettingsToggleRow(
                            title = t.label,
                            subtitle = when (t) {
                                NewsTopic.TOP -> "The newest stories from ABC, BBC, NBC, Reuters and others, with photos. They play inside Nuvio"
                                NewsTopic.LOCAL -> "Live stations and stories from your area"
                                else -> null
                            },
                            checked = t.id !in hidden,
                            onToggle = { viewModel.setRowHidden(t.id, t.id !in hidden) }
                        )
                    }
                }
            }
        }
    }
    if (zipOpen) {
        ZipDialog(
            initial = zip,
            onDismiss = { zipOpen = false },
            onConfirm = { viewModel.setZip(it); zipOpen = false }
        )
    }
}
