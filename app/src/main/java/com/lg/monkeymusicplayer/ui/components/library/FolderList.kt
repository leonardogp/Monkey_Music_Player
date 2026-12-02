package com.lg.monkeymusicplayer.ui.components.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lg.monkeymusicplayer.R
import com.lg.monkeymusicplayer.data.model.Song

@Composable
fun FolderList(
    folders: Map<String, List<Song>>,
    onFolderClick: (String) -> Unit,
    onScan: (() -> Unit)? = null,
    onAddFolderToQueue: ((String) -> Unit)? = null,
    onAddFolderToPlaylist: ((String) -> Unit)? = null
) {
    if (folders.isEmpty()) {
        EmptyStateView(
            icon = Icons.Default.FolderOff,
            title = stringResource(R.string.empty_folders_title),
            description = stringResource(R.string.empty_folders_desc),
            actionText = if (onScan != null) stringResource(R.string.scan_now) else null,
            onAction = onScan
        )
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            items(folders.keys.sorted()) { path ->
                val folderName = path.substringAfterLast("/")
                ListItem(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp)
                        .clickable { onFolderClick(path) },
                    headlineContent = { Text(folderName) },
                    supportingContent = { Text(path) },
                    leadingContent = {
                        Box(
                            modifier = Modifier.size(48.dp)
                                .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Folder, contentDescription = null)
                        }
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${folders[path]?.size ?: 0}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (onAddFolderToQueue != null || onAddFolderToPlaylist != null) {
                                var showMenu by remember { mutableStateOf(false) }
                                Box {
                                    IconButton(onClick = { showMenu = true }) {
                                        Icon(
                                            imageVector = Icons.Default.MoreVert,
                                            contentDescription = stringResource(R.string.options)
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showMenu,
                                        onDismissRequest = { showMenu = false }
                                    ) {
                                        if (onAddFolderToQueue != null) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.add_folder_to_queue)) },
                                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null) },
                                                onClick = {
                                                    showMenu = false
                                                    onAddFolderToQueue(path)
                                                }
                                            )
                                        }
                                        if (onAddFolderToPlaylist != null) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.add_folder_to_playlist)) },
                                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null) },
                                                onClick = {
                                                    showMenu = false
                                                    onAddFolderToPlaylist(path)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            }
        }
    }
}
