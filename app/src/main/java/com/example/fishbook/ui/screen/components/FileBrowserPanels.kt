package com.example.fishbook.ui.screen.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.fishbook.ui.theme.OceanBlue
import com.example.fishbook.ui.theme.OceanTeal
import com.example.fishbook.ui.theme.RedError
import org.apache.commons.net.ftp.FTPFile
import java.text.SimpleDateFormat

@Composable
fun FtpFileBrowser(
    host: String, port: String, currentPath: String, refreshing: Boolean,
    fileList: List<FTPFile>, dateFmt: SimpleDateFormat,
    onBack: () -> Unit, onRefresh: () -> Unit, onDisconnect: () -> Unit,
    onEnterDir: (String) -> Unit, onDownload: (String) -> Unit,
    onRename: (String) -> Unit, onDelete: (String) -> Unit,
    onNewFolderClick: () -> Unit, onUploadClick: () -> Unit,
) {
    Column {
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Cloud, null, modifier = Modifier.size(16.dp), tint = OceanBlue)
            Spacer(Modifier.width(6.dp))
            Text("${host}:${port}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            IconButton(onClick = onDisconnect, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Logout, "断开", modifier = Modifier.size(18.dp), tint = RedError)
            }
        }

        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)) {
            Column {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(currentPath, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        fontWeight = FontWeight.Medium, color = OceanTeal, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (!refreshing && fileList.isNotEmpty()) {
                        val dirs = fileList.count { it.isDirectory }
                        Text("$dirs 目录·${fileList.size - dirs} 文件", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                    }
                    if (refreshing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else IconButton(onClick = onRefresh, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Default.Refresh, "刷新", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    TextButton(onClick = onNewFolderClick, modifier = Modifier.height(32.dp)) {
                        Icon(Icons.Default.CreateNewFolder, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("新建文件夹", fontSize = 12.sp)
                    }
                    TextButton(onClick = onUploadClick, modifier = Modifier.height(32.dp)) {
                        Icon(Icons.Default.Upload, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("上传文件", fontSize = 12.sp)
                    }
                }
            }
        }

        Box(Modifier.weight(1f).padding(top = 6.dp)) {
            Card(Modifier.fillMaxWidth().fillMaxHeight(), shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
                if (fileList.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("此目录为空", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
                } else {
                    LazyColumn(Modifier.fillMaxSize()) {
                        if (currentPath != "/") { item { ParentDirRow { onEnterDir(currentPath.substringBeforeLast("/").ifEmpty { "/" }) } } }
                        items(fileList, key = { currentPath + "/" + it.name + "_" + it.size }) { file ->
                            FileRow(file, currentPath, dateFmt, file.isDirectory,
                                onEnterDir = { onEnterDir(it) }, onDownload = { onDownload(it) },
                                onRename = { onRename(file.name) }, onDelete = { onDelete(file.name) })
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Ys168FileBrowser(
    ysDlmc: String, currentPath: String, refreshing: Boolean,
    fileList: List<FTPFile>, dateFmt: SimpleDateFormat,
    onBack: () -> Unit, onRefresh: () -> Unit, onDisconnect: () -> Unit,
    onEnterDir: (String) -> Unit, onDownload: (String) -> Unit,
    onRename: (String) -> Unit, onDelete: (String) -> Unit,
    onNewFolderClick: () -> Unit, onUploadClick: () -> Unit,
) {
    Column {
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Cloud, null, modifier = Modifier.size(16.dp), tint = OceanTeal)
            Spacer(Modifier.width(6.dp))
            Text("ys168: $ysDlmc", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            IconButton(onClick = onDisconnect, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Logout, "断开", modifier = Modifier.size(18.dp), tint = RedError)
            }
        }

        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(currentPath, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    fontWeight = FontWeight.Medium, color = OceanTeal, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (refreshing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else IconButton(onClick = onRefresh, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Default.Refresh, "刷新", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                TextButton(onClick = onNewFolderClick, modifier = Modifier.height(32.dp)) {
                    Icon(Icons.Default.CreateNewFolder, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("新建文件夹", fontSize = 12.sp)
                }
                TextButton(onClick = onUploadClick, modifier = Modifier.height(32.dp)) {
                    Icon(Icons.Default.Upload, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("上传文件", fontSize = 12.sp)
                }
            }
        }

        Box(Modifier.weight(1f).padding(top = 6.dp)) {
            Card(Modifier.fillMaxWidth().fillMaxHeight(), shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
                if (fileList.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("此目录为空", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
                } else {
                    LazyColumn(Modifier.fillMaxSize()) {
                        if (currentPath != "/") { item { ParentDirRow { onEnterDir(currentPath.substringBeforeLast("/").ifEmpty { "/" }) } } }
                        items(fileList, key = { currentPath + "/" + it.name }) { file ->
                            FileRow(file, currentPath, dateFmt, file.isDirectory,
                                onEnterDir = { onEnterDir(it) }, onDownload = { onDownload(it) },
                                onRename = { onRename(file.name) }, onDelete = { onDelete(file.name) })
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}
