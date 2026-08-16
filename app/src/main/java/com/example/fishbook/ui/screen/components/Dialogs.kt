package com.example.fishbook.ui.screen.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.fishbook.ui.theme.OceanBlue
import com.example.fishbook.ui.theme.OceanTeal
import com.example.fishbook.ui.theme.RedError
import com.example.fishbook.ui.theme.SkyBlue
import java.io.File

// ── Add dialogs ──

@Composable
fun AddLocalDialog(
    folderUri: android.net.Uri?,
    onPickFolder: () -> Unit,
    onConfirm: (name: String, mountPath: String, path: String, uri: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var mountPath by remember { mutableStateOf("") }
    val context = LocalContext.current

    AlertDialog(onDismissRequest = onDismiss, shape = RoundedCornerShape(20.dp),
        title = { Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.FolderOpen, null, tint = OceanBlue, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp)); Text("挂载本地文件夹", style = MaterialTheme.typography.titleMedium)
        } },
        text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = mountPath, onValueChange = { mountPath = it }, label = { Text("FTP 访问路径") }, placeholder = { Text("如: share") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = folderUri?.path?.substringAfterLast(":") ?: "", onValueChange = {},
                    label = { Text("文件夹") }, readOnly = true, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Button(onClick = onPickFolder, shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = OceanTeal)) { Text("选择") }
            }
        } },
        confirmButton = { TextButton(onClick = {
            val uriStr = folderUri?.toString() ?: ""
            val path = uriStr.ifEmpty { File(context.filesDir, "ftp_share").also { it.mkdirs() }.absolutePath }
            onConfirm(name, mountPath, path, uriStr)
        }) { Text("确认", color = OceanBlue) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}

@Composable
fun AddRemoteDialog(
    onConfirm: (name: String, mountPath: String, host: String, port: Int, username: String, password: String, dir: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var mountPath by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("21") }
    var username by remember { mutableStateOf("anonymous") }
    var password by remember { mutableStateOf("") }
    var dir by remember { mutableStateOf("/") }

    AlertDialog(onDismissRequest = onDismiss, shape = RoundedCornerShape(20.dp),
        title = { Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Cloud, null, tint = SkyBlue, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp)); Text("挂载远程 FTP", style = MaterialTheme.typography.titleMedium)
        } },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = mountPath, onValueChange = { mountPath = it }, label = { Text("FTP 访问路径") }, placeholder = { Text("如: remote") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("服务器地址") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth()) {
                OutlinedTextField(value = port, onValueChange = { port = it }, label = { Text("端口") },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.width(90.dp))
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(value = dir, onValueChange = { dir = it }, label = { Text("远程目录") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f))
            }
            OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("用户名") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("密码") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
        } },
        confirmButton = { TextButton(onClick = { onConfirm(name, mountPath, host, port.toIntOrNull() ?: 21, username, password, dir) }) { Text("确认", color = OceanBlue) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}

@Composable
fun AddYs168Dialog(
    onConfirm: (name: String, mountPath: String, dlmc: String, password: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var dlmc by remember { mutableStateOf("") }
    var ysPassword by remember { mutableStateOf("") }
    var mountPath by remember { mutableStateOf("") }

    AlertDialog(onDismissRequest = onDismiss, shape = RoundedCornerShape(20.dp),
        title = { Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Cloud, null, tint = OceanBlue, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp)); Text("挂载永硕E盘", style = MaterialTheme.typography.titleMedium)
        } },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = dlmc, onValueChange = { dlmc = it }, label = { Text("空间名 (dlmc)") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = mountPath, onValueChange = { mountPath = it }, label = { Text("FTP 访问路径") }, placeholder = { Text("如: ys168") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = ysPassword, onValueChange = { ysPassword = it }, label = { Text("管理员密码") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
        } },
        confirmButton = { TextButton(onClick = { onConfirm(dlmc, mountPath, dlmc, ysPassword) }) { Text("确认", color = OceanBlue) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}

// ── Edit dialogs ──

@Composable
fun EditLocalDialog(
    initialName: String, initialMountPath: String, initialPath: String, initialUri: String,
    onPickFolder: () -> Unit,
    onConfirm: (name: String, mountPath: String, path: String, uri: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var mountPath by remember { mutableStateOf(initialMountPath) }

    AlertDialog(onDismissRequest = onDismiss, shape = RoundedCornerShape(20.dp),
        title = { Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Edit, null, tint = OceanBlue, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp)); Text("编辑本地挂载", style = MaterialTheme.typography.titleMedium)
        } },
        text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = mountPath, onValueChange = { mountPath = it }, label = { Text("FTP 访问路径") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = if (initialUri.isNotEmpty()) "SAF URI: ${initialUri.take(60)}..." else initialPath, onValueChange = {},
                label = { Text("文件夹") }, readOnly = true, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
        } },
        confirmButton = { TextButton(onClick = { onConfirm(name, mountPath, initialPath, initialUri) }) { Text("保存", color = OceanBlue) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}

@Composable
fun EditRemoteDialog(
    initialName: String, initialMountPath: String, initialHost: String, initialPort: String,
    initialUsername: String, initialPassword: String, initialDir: String,
    onConfirm: (name: String, mountPath: String, host: String, port: Int, username: String, password: String, dir: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var mountPath by remember { mutableStateOf(initialMountPath) }
    var host by remember { mutableStateOf(initialHost) }
    var port by remember { mutableStateOf(initialPort) }
    var username by remember { mutableStateOf(initialUsername) }
    var password by remember { mutableStateOf(initialPassword) }
    var dir by remember { mutableStateOf(initialDir) }

    AlertDialog(onDismissRequest = onDismiss, shape = RoundedCornerShape(20.dp),
        title = { Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Edit, null, tint = OceanBlue, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp)); Text("编辑远程挂载", style = MaterialTheme.typography.titleMedium)
        } },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = mountPath, onValueChange = { mountPath = it }, label = { Text("FTP 访问路径") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("服务器地址") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth()) {
                OutlinedTextField(value = port, onValueChange = { port = it }, label = { Text("端口") }, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.width(90.dp))
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(value = dir, onValueChange = { dir = it }, label = { Text("远程目录") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f))
            }
            OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("用户名") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("密码") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
        } },
        confirmButton = { TextButton(onClick = { onConfirm(name, mountPath, host, port.toIntOrNull() ?: 21, username, password, dir) }) { Text("保存", color = OceanBlue) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}

// ── File action dialogs ──

@Composable
fun NewFolderDialog(show: Boolean, ysMode: Boolean, onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    if (!show) return
    var name by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, shape = RoundedCornerShape(20.dp),
        title = { Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.CreateNewFolder, null, tint = OceanBlue, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp)); Text("新建文件夹")
        } },
        text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("文件夹名称") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { if (name.isNotBlank()) { onCreate(name); onDismiss() } }) { Text("创建", color = OceanBlue) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}

@Composable
fun RenameDialog(show: Boolean, currentName: String, onDismiss: () -> Unit, onRename: (String) -> Unit) {
    if (!show) return
    var newName by remember { mutableStateOf(currentName) }
    AlertDialog(onDismissRequest = onDismiss, shape = RoundedCornerShape(20.dp),
        title = { Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.DriveFileRenameOutline, null, tint = OceanBlue, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp)); Text("重命名")
        } },
        text = { OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("新名称") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { if (newName.isNotBlank() && newName != currentName) { onRename(newName); onDismiss() } }) { Text("确认", color = OceanBlue) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}

@Composable
fun DeleteConfirmDialog(show: Boolean, fileName: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    if (!show) return
    AlertDialog(onDismissRequest = onDismiss, shape = RoundedCornerShape(20.dp),
        title = { Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Delete, null, tint = RedError, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp)); Text("确认删除")
        } },
        text = { Text("确定删除 $fileName？此操作不可恢复。") },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text("删除", color = RedError) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}

@Composable
fun EditYs168Dialog(
    initialName: String, initialMountPath: String, initialDlmc: String, initialPassword: String,
    onConfirm: (name: String, mountPath: String, dlmc: String, password: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var edDlmc by remember { mutableStateOf(initialDlmc) }
    var edMp by remember { mutableStateOf(initialMountPath) }
    var edPw by remember { mutableStateOf(initialPassword) }

    AlertDialog(onDismissRequest = onDismiss, shape = RoundedCornerShape(20.dp),
        title = { Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Edit, null, tint = OceanBlue, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp)); Text("编辑永硕E盘", style = MaterialTheme.typography.titleMedium)
        } },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = edDlmc, onValueChange = { edDlmc = it }, label = { Text("空间名 (dlmc)") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = edMp, onValueChange = { edMp = it }, label = { Text("FTP 访问路径") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = edPw, onValueChange = { edPw = it }, label = { Text("管理员密码") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
        } },
        confirmButton = { TextButton(onClick = { onConfirm(edDlmc, edMp, edDlmc, edPw) }) { Text("保存", color = OceanBlue) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}
