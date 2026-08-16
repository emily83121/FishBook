package com.example.fishbook.ui.screen.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.fishbook.ui.theme.OceanTeal
import com.example.fishbook.ui.theme.RedError
import org.apache.commons.net.ftp.FTPFile
import java.text.SimpleDateFormat
import java.util.Date

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ParentDirRow(onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = {})
            .padding(vertical = 8.dp, horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Folder, null, modifier = Modifier.size(22.dp), tint = OceanTeal.copy(alpha = 0.6f))
        Spacer(Modifier.width(10.dp))
        Text(".. (上级目录)", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileRow(
    file: FTPFile, currentPath: String, dateFmt: SimpleDateFormat,
    isDirectory: Boolean = file.isDirectory,
    onEnterDir: (String) -> Unit,
    onDownload: (String) -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val fullPath = "${currentPath}/${file.name}".replace("//", "/")
    var showMenu by remember { mutableStateOf(false) }

    Row(
        Modifier.fillMaxWidth()
            .combinedClickable(
                onClick = { if (isDirectory) onEnterDir(fullPath) },
                onLongClick = { showMenu = true }
            )
            .padding(vertical = 8.dp, horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isDirectory) Icons.Default.Folder else Icons.Default.Description,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = if (isDirectory) OceanTeal else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(10.dp))
        Text(file.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            fontWeight = if (isDirectory) FontWeight.Medium else FontWeight.Normal,
            modifier = Modifier.weight(1f))

        if (!isDirectory) {
            Text(formatSize(file.size), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 8.dp))
        }
        val ts = file.timestamp?.timeInMillis
        if (ts != null) {
            if (!isDirectory) {
                Text(" · ", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f))
            }
            Text(dateFmt.format(Date(ts)), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
        }
        Box {
            IconButton(onClick = { showMenu = true }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.MoreVert, "操作", modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(if (isDirectory) 0.4f else 1f))
            }
            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                if (!isDirectory) {
                    DropdownMenuItem(
                        text = { Text("下载") },
                        onClick = { showMenu = false; onDownload(file.name) },
                        leadingIcon = { Icon(Icons.Default.Download, null, modifier = Modifier.size(18.dp)) })
                }
                DropdownMenuItem(
                    text = { Text("重命名") },
                    onClick = { showMenu = false; onRename() },
                    leadingIcon = { Icon(Icons.Default.DriveFileRenameOutline, null, modifier = Modifier.size(18.dp)) })
                DropdownMenuItem(
                    text = { Text("删除", color = RedError) },
                    onClick = { showMenu = false; onDelete() },
                    leadingIcon = { Icon(Icons.Default.Delete, null, modifier = Modifier.size(18.dp), tint = RedError) })
            }
        }
    }
}

fun formatSize(bytes: Long): String = when {
    bytes < 1024 -> "${bytes}B"
    bytes < 1024 * 1024 -> "${bytes / 1024}KB"
    bytes < 1024 * 1024 * 1024 -> String.format("%.1fMB", bytes / (1024.0 * 1024.0))
    else -> String.format("%.1fGB", bytes / (1024.0 * 1024.0 * 1024.0))
}
