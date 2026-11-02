package com.lg.monkeymusicplayer.ui.components.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
    onScan: (() -> Unit)? = null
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
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            items(folders.keys.sorted()) { path ->
                val folderName = path.substringAfterLast("/")
                ListItem(
                    modifier = Modifier.clickable { onFolderClick(path) },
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
                        Text(
                            "${folders[path]?.size ?: 0}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            }
        }
    }
}
