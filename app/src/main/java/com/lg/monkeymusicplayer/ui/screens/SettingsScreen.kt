package com.lg.monkeymusicplayer.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.lg.monkeymusicplayer.R
import com.lg.monkeymusicplayer.ui.LibraryUiState
import com.lg.monkeymusicplayer.ui.MusicViewModel
import com.lg.monkeymusicplayer.ui.components.dialogs.LanguageDialog
import com.lg.monkeymusicplayer.ui.components.dialogs.SleepTimerDialog
import com.lg.monkeymusicplayer.ui.theme.PrimaryOrange

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: LibraryUiState,
    viewModel: MusicViewModel,
    navController: NavController,
    onBack: () -> Unit,
    onScanMusic: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onSetSleepTimer: (Int) -> Unit,
    onChangeLanguage: (String) -> Unit
) {
    var showSleepTimer by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }

    if (showSleepTimer) {
        SleepTimerDialog(
            currentMinutes = uiState.playerState.sleepTimerMinutes,
            onDismiss = { showSleepTimer = false },
            onConfirm = { 
                onSetSleepTimer(it)
                showSleepTimer = false 
            }
        )
    }

    if (showLanguageDialog) {
        LanguageDialog(
            onDismiss = { showLanguageDialog = false },
            onLanguageSelected = { 
                onChangeLanguage(it)
                showLanguageDialog = false
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // PRO Upgrade Banner Card
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = PrimaryOrange.copy(alpha = 0.15f),
                    tonalElevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { navController.navigate("paywall") }
                ) {
                    ListItem(
                        headlineContent = { 
                            Text(
                                stringResource(R.string.pro_menu_item),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryOrange
                            ) 
                        },
                        supportingContent = { 
                            Text(
                                stringResource(R.string.pro_upgrade_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            ) 
                        },
                        leadingContent = { 
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(PrimaryOrange.copy(0.2f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.WorkspacePremium, null, tint = PrimaryOrange)
                            }
                        },
                        trailingContent = {
                            Icon(Icons.Default.ChevronRight, null, tint = PrimaryOrange)
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                }
            }

            // Grupo 1: Audio y Biblioteca
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.settings_section_audio),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryOrange,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            ListItem(
                                headlineContent = { Text(stringResource(R.string.scan_music)) },
                                leadingContent = { Icon(Icons.Default.Refresh, null, tint = PrimaryOrange) },
                                modifier = Modifier.clickable { onScanMusic() }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                            )
                            ListItem(
                                headlineContent = { Text(stringResource(R.string.equalizer)) },
                                leadingContent = { Icon(Icons.Default.GraphicEq, null, tint = PrimaryOrange) },
                                modifier = Modifier.clickable { onOpenEqualizer() }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                            )
                            ListItem(
                                headlineContent = { Text(stringResource(R.string.excluded_folders)) },
                                leadingContent = { Icon(Icons.Default.FolderOff, null, tint = PrimaryOrange) },
                                modifier = Modifier.clickable { navController.navigate("excluded_folders") }
                            )
                        }
                    }
                }
            }

            // Grupo 2: Reproducción y General
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.settings_section_playback),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryOrange,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            ListItem(
                                headlineContent = { Text(stringResource(R.string.sleep_timer)) },
                                supportingContent = { 
                                    if (uiState.playerState.sleepTimerMinutes > 0) {
                                        Text(stringResource(R.string.timer_active, "${uiState.playerState.sleepTimerMinutes}m"))
                                    }
                                },
                                leadingContent = { Icon(Icons.Default.Timer, null, tint = PrimaryOrange) },
                                modifier = Modifier.clickable { showSleepTimer = true }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                            )
                            ListItem(
                                headlineContent = { Text(stringResource(R.string.language)) },
                                leadingContent = { Icon(Icons.Default.Language, null, tint = PrimaryOrange) },
                                modifier = Modifier.clickable { showLanguageDialog = true }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                            )
                            ListItem(
                                headlineContent = { Text(stringResource(R.string.stats_title)) },
                                leadingContent = { Icon(Icons.Default.BarChart, null, tint = PrimaryOrange) },
                                modifier = Modifier.clickable { navController.navigate("stats") }
                            )
                        }
                    }
                }
            }
        }
    }
}
