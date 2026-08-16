package com.example.fishbook.ui.screen

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.fishbook.model.MountConfig
import com.example.fishbook.model.MountPoint
import com.example.fishbook.model.MountType
import com.example.fishbook.server.FtpServerManager
import com.example.fishbook.server.ServerState
import com.example.fishbook.ui.screen.components.AddLocalDialog
import com.example.fishbook.ui.screen.components.AddRemoteDialog
import com.example.fishbook.ui.screen.components.AddYs168Dialog
import com.example.fishbook.ui.screen.components.EditLocalDialog
import com.example.fishbook.ui.screen.components.EditRemoteDialog
import com.example.fishbook.ui.screen.components.EditYs168Dialog
import com.example.fishbook.ui.screen.components.EmptyState
import com.example.fishbook.ui.screen.components.LogCard
import com.example.fishbook.ui.screen.components.ModeToggle
import com.example.fishbook.ui.screen.components.MountItemCard
import com.example.fishbook.ui.screen.components.SheetOptionButton
import com.example.fishbook.ui.screen.components.StatusCard
import com.example.fishbook.ui.theme.OceanBlue
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(serverManager: FtpServerManager) {
    var mode by remember { mutableStateOf(0) }
    var port by remember { mutableStateOf("2121") }
    var log by remember { mutableStateOf("") }
    var showAddSheet by remember { mutableStateOf(false) }
    var showLocalDialog by remember { mutableStateOf(false) }
    var showRemoteDialog by remember { mutableStateOf(false) }
    var showEditLocalDialog by remember { mutableStateOf(false) }
    var showEditRemoteDialog by remember { mutableStateOf(false) }
    var showYsDialog by remember { mutableStateOf(false) }
    var showEditYsDialog by remember { mutableStateOf(false) }
    var editingMount by remember { mutableStateOf<MountPoint?>(null) }
    var folderUri by remember { mutableStateOf<Uri?>(null) }

    val context = LocalContext.current
    val state = serverManager.state

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            folderUri = uri
            context.contentResolver.takePersistableUriPermission(uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
    }

    fun addLog(msg: String) {
        log += "[${SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())}] $msg\n"
    }

    val storagePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) addLog("✓ 已获取存储权限，文件路径方式可用")
        else addLog("✗ 未获取存储权限，请用 SAF 选择文件夹重新添加挂载")
    }

    LaunchedEffect(Unit) {
        val needsPerm = serverManager.mounts.any { m ->
            val cfg = m.config
            cfg is MountConfig.LocalFolder && cfg.uri.isEmpty() && cfg.path.isNotEmpty()
        }
        if (needsPerm) {
            addLog("! 检测到旧版本地挂载（无 SAF URI），尝试获取存储权限...")
            if (Build.VERSION.SDK_INT <= 32) {
                storagePermLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
            } else {
                addLog("! Android 13+ 不支持 READ_EXTERNAL_STORAGE")
                addLog("! 请删除挂载点后重新用「选择文件夹」添加")
            }
        }
    }

    Scaffold(
        floatingActionButton = {
            if (mode == 0 && state != ServerState.RUNNING) {
                FloatingActionButton(
                    onClick = { showAddSheet = true },
                    containerColor = OceanBlue,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp),
                ) { Icon(Icons.Default.Add, contentDescription = "添加挂载") }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            ModeToggle(mode = mode, onModeChange = { mode = it })
            Spacer(Modifier.height(10.dp))

            if (mode == 0) {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 80.dp),
                ) {
                    item {
                        StatusCard(state = state, info = serverManager.info,
                            lastError = serverManager.lastError,
                            port = port, onPortChange = { port = it },
                            serverRunning = state == ServerState.RUNNING,
                            canStart = state != ServerState.RUNNING && state != ServerState.STARTING && serverManager.mounts.isNotEmpty(),
                            onStart = {
                                val p = port.toIntOrNull() ?: 2121
                                addLog("启动服务器 :${p} ...")
                                if (serverManager.startServer(p)) {
                                    val info = serverManager.info!!
                                    addLog("✓ ftp://${info.address}:${info.port}")
                                    serverManager.mounts.forEach { m ->
                                        addLog("  └ /${m.mountPath} (${m.name})")
                                    }
                                } else addLog("✗ ${serverManager.lastError}")
                            },
                            onStop = { serverManager.stop(); addLog("○ 服务器已停止") })
                    }

                    if (serverManager.mounts.isEmpty()) {
                        item { EmptyState() }
                    } else {
                        item {
                            Text("挂载点 (${serverManager.mounts.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface)
                        }
                        items(serverManager.mounts, key = { it.id }) { mount ->
                            MountItemCard(
                                mount = mount,
                                onEdit = {
                                    editingMount = mount
                                    when (mount.type) {
                                        MountType.LOCAL_FOLDER -> showEditLocalDialog = true
                                        MountType.REMOTE_FTP -> showEditRemoteDialog = true
                                        MountType.YS168 -> showEditYsDialog = true
                                    }
                                },
                                onDelete = {
                                    serverManager.removeMount(mount.id)
                                    addLog("已移除: ${mount.name}")
                                },
                            )
                        }
                    }
                }
            } else if (mode == 1) {
                val ftpHistory = remember { serverManager.storage.loadFtpHistory() }
                FtpClientScreen(
                    modifier = Modifier.weight(1f),
                    mounts = serverManager.mounts,
                    initial = ftpHistory,
                    onConnected = { serverManager.storage.saveFtpHistory(it) },
                    onLog = { addLog(it) },
                )
            } else {
                TerminalScreen(modifier = Modifier.weight(1f))
            }

            // hidden log area — only shown in client mode
            if (mode == 1 && log.isNotEmpty()) {
                Box(Modifier.height(100.dp)) {
                    LogCard(log = log, onClear = { log = "" })
                }
            }
        }
    }

    if (showAddSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAddSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        ) {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("添加挂载", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 4.dp))
                SheetOptionButton(icon = Icons.Default.Folder, title = "挂载本地文件夹", desc = "将手机上的文件夹共享到局域网") {
                    showAddSheet = false; showLocalDialog = true
                }
                SheetOptionButton(icon = Icons.Default.Cloud, title = "挂载远程 FTP", desc = "将远程 FTP 服务器代理到局域网") {
                    showAddSheet = false; showRemoteDialog = true
                }
                SheetOptionButton(icon = Icons.Default.Cloud, title = "挂载永硕E盘", desc = "将 ys168 网盘挂载为 FTP 目录") {
                    showAddSheet = false; showYsDialog = true
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showLocalDialog) {
        AddLocalDialog(folderUri = folderUri, onPickFolder = { folderPicker.launch(null) },
            onConfirm = { name, mountPath, path, uri ->
                val mp = mountPath.ifBlank { name.replace(" ", "_").lowercase().ifEmpty { "share" } }
                serverManager.addMount(MountPoint(name = name.ifBlank { "本地文件夹" }, mountPath = mp.trimStart('/'),
                    type = MountType.LOCAL_FOLDER, config = MountConfig.LocalFolder(path = path, uri = uri)))
                addLog("+ 添加本地挂载: /$mp"); showLocalDialog = false
            }, onDismiss = { showLocalDialog = false })
    }

    if (showRemoteDialog) {
        AddRemoteDialog(onConfirm = { name, mountPath, host, port, user, pw, dir ->
            val mp = mountPath.ifBlank { name.replace(" ", "_").lowercase().ifEmpty { "remote" } }
            serverManager.addMount(MountPoint(name = name.ifBlank { host }, mountPath = mp.trimStart('/'), type = MountType.REMOTE_FTP,
                config = MountConfig.RemoteFtp(host = host.trim(), port = port, username = user.trim(), password = pw, remoteDir = dir.ifEmpty { "/" })))
            addLog("+ 添加远程挂载: /$mp -> ${host}:${port}"); showRemoteDialog = false
        }, onDismiss = { showRemoteDialog = false })
    }

    if (showEditLocalDialog && editingMount != null) {
        val m = editingMount!!; val cfg = m.config as? MountConfig.LocalFolder
        EditLocalDialog(initialName = m.name, initialMountPath = m.mountPath, initialPath = cfg?.path ?: "", initialUri = cfg?.uri ?: "",
            onPickFolder = { folderPicker.launch(null) },
            onConfirm = { name, mountPath, path, uri ->
                serverManager.addMount(m.copy(name = name, mountPath = mountPath.trimStart('/'), config = MountConfig.LocalFolder(path = path, uri = uri)))
                addLog("✎ 已更新: $name"); showEditLocalDialog = false; editingMount = null
            }, onDismiss = { showEditLocalDialog = false; editingMount = null })
    }

    if (showEditRemoteDialog && editingMount != null) {
        val m = editingMount!!; val cfg = m.config as? MountConfig.RemoteFtp
        if (cfg != null) {
            EditRemoteDialog(initialName = m.name, initialMountPath = m.mountPath, initialHost = cfg.host,
                initialPort = cfg.port.toString(), initialUsername = cfg.username, initialPassword = cfg.password, initialDir = cfg.remoteDir,
                onConfirm = { name, mountPath, host, port, user, pw, dir ->
                    serverManager.addMount(m.copy(name = name, mountPath = mountPath.trimStart('/'),
                        config = MountConfig.RemoteFtp(host = host, port = port, username = user, password = pw, remoteDir = dir)))
                    addLog("✎ 已更新: $name"); showEditRemoteDialog = false; editingMount = null
                }, onDismiss = { showEditRemoteDialog = false; editingMount = null })
        }
    }

    if (showYsDialog) {
        AddYs168Dialog(onConfirm = { dlmc, mountPath, _, password ->
            val mp = mountPath.ifBlank { dlmc }
            serverManager.addMount(MountPoint(name = dlmc, mountPath = mp.trimStart('/'), type = MountType.YS168,
                config = MountConfig.Ys168(dlmc = dlmc.trim(), password = password, remoteDir = "/")))
            addLog("+ 添加永硕E盘: /$mp ($dlmc)"); showYsDialog = false
        }, onDismiss = { showYsDialog = false })
    }

    if (showEditYsDialog && editingMount != null) {
        val m = editingMount!!; val cfg = m.config as? MountConfig.Ys168
        if (cfg != null) {
            EditYs168Dialog(initialName = m.name, initialMountPath = m.mountPath, initialDlmc = cfg.dlmc, initialPassword = cfg.password,
                onConfirm = { _, mountPath, dlmc, password ->
                    serverManager.addMount(m.copy(name = dlmc, mountPath = mountPath.trimStart('/'),
                        config = MountConfig.Ys168(dlmc = dlmc.trim(), password = password, remoteDir = "/")))
                    addLog("✎ 已更新: $dlmc"); showEditYsDialog = false; editingMount = null
                }, onDismiss = { showEditYsDialog = false; editingMount = null })
        }
    }
}
