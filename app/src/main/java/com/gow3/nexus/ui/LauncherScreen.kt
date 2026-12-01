package com.gow3.nexus.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.gow3.nexus.BuildConfig
import com.gow3.nexus.R
import com.gow3.nexus.ui.components.EmberDivider
import com.gow3.nexus.ui.components.HeroHeader
import com.gow3.nexus.ui.components.MetaItem
import com.gow3.nexus.ui.components.NexusBackground
import com.gow3.nexus.ui.components.NexusPanel
import com.gow3.nexus.ui.components.StatusChip
import com.gow3.nexus.ui.theme.Bronze
import com.gow3.nexus.ui.theme.Danger
import com.gow3.nexus.ui.theme.Success

/** UI state for the home screen. Owned by MainActivity, rendered here. */
internal data class HomeUiState(
    val gameReady: Boolean = false,
    val statusLabel: String = "",
    val statusDetail: String? = null,
    val title: String? = null,
    val titleId: String? = null,
    val coreAvailable: Boolean = false,
)

@Composable
internal fun LauncherScreen(
    state: HomeUiState,
    onSelectFolder: () -> Unit,
    onLaunch: () -> Unit,
    onSettings: () -> Unit,
    onAbout: () -> Unit,
) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { insets ->
        Box(Modifier.fillMaxSize()) {
            NexusBackground()
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(insets)
                    .verticalScroll(rememberScrollState()),
            ) {
                HeroHeader(
                    title = stringResource(R.string.home_title),
                    subtitle = stringResource(R.string.app_subtitle),
                )

                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    NexusPanel(Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatusChip(
                                label = state.statusLabel,
                                detail = state.statusDetail,
                                accent = if (state.gameReady) Success else Danger,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            AnimatedVisibility(
                                visible = state.title != null,
                                enter = fadeIn() + slideInVertically { it / 3 },
                                exit = fadeOut(),
                            ) {
                                Column {
                                    Text(
                                        text = state.title.orEmpty(),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = state.titleId.orEmpty(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Bronze,
                                    )
                                }
                            }

                            EmberDivider()

                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                MetaItem(
                                    icon = Icons.Filled.Memory,
                                    text = stringResource(
                                        if (state.coreAvailable) R.string.about_core
                                        else R.string.about_core_missing,
                                    ),
                                )
                                MetaItem(
                                    icon = Icons.Filled.Info,
                                    text = "v${BuildConfig.VERSION_NAME}",
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onLaunch,
                        enabled = state.gameReady,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp),
                        shape = RoundedCornerShape(4.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        ),
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(Modifier.size(10.dp))
                        Text(
                            text = stringResource(R.string.home_launch),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }

                    OutlinedButton(
                        onClick = onSelectFolder,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(4.dp),
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, Modifier.size(18.dp))
                        Spacer(Modifier.size(10.dp))
                        Text(
                            text = stringResource(R.string.home_select_folder),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedButton(
                            onClick = onSettings,
                            enabled = state.gameReady,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(4.dp),
                        ) {
                            Icon(Icons.Filled.Settings, contentDescription = null, Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text(stringResource(R.string.home_settings))
                        }
                        OutlinedButton(
                            onClick = onAbout,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(4.dp),
                        ) {
                            Icon(Icons.Filled.Info, contentDescription = null, Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text(stringResource(R.string.home_about))
                        }
                    }

                    Text(
                        text = stringResource(R.string.about_license),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .background(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(4.dp),
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}
