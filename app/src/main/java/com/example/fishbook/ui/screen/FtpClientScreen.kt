package com.example.fishbook.ui.screen

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.fishbook.model.MountConfig
import com.example.fishbook.model.MountPoint
import com.example.fishbook.model.MountType
import com.example.fishbook.server.Ys168InnerMountState
import com.example.fishbook.ui.screen.components.*
import com.example.fishbook.ui.theme.*
import com.example.fishbook.util.FtpHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPFile
import java.io.File
import java.net.InetAddress
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun FtpClientScreen(
    modifier: Modifier = Modifier,
    mounts: List<MountPoint> = emptyList(),
    initial: FtpHistory = FtpHistory(),
    onConnected: (FtpHistory) -> Unit = {},
    onLog: (String) -> Unit,
) {
    var host by remember { mutableStateOf(initial.host) }
    var port by remember { mutableStateOf(initial.port) }
    var username by remember { mutableStateOf(initial.username) }
    var password by remember { mutableStateOf("") }
    var remoteDir by remember { mutableStateOf(initial.remoteDir) }

    var connected by remember { mutableStateOf(false) }
    var connecting by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf("") }
    var currentPath by remember { mutableStateOf("/") }
    var fileList by remember { mutableStateOf<List<FTPFile>>(emptyList()) }
    var ftpClient by remember { mutableStateOf<FTPClient?>(null) }
    var showManual by remember { mutableStateOf(false) }
    val androidContext = LocalContext.current

    // YS168 internal state
    var ysMountState by remember { mutableStateOf<Ys168InnerMountState?>(null) }
    var ysPassword by remember { mutableStateOf("") }
    var ysMode by remember { mutableStateOf(false) }
    var ysDlmc by remember { mutableStateOf("") }
    var savedYsMode by rememberSaveable { mutableStateOf(false) }
    var savedYsDlmc by rememberSaveable { mutableStateOf("") }
    var savedYsPwd by rememberSaveable { mutableStateOf("") }
    var savedPath by rememberSaveable { mutableStateOf("") }

    var showNewFolder by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var contextFileName by remember { mutableStateOf("") }

    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val dateFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
    val remoteMounts = remember(mounts) { mounts.filter { it.type == MountType.REMOTE_FTP } }
    val ysMounts = remember(mounts) { mounts.filter { it.type == MountType.YS168 } }

    fun download(name: String, client: FTPClient) {
        onLog("下载 $name ...")
        scope.launch {
            try {
                val full = "${currentPath}/${name}".replace("//", "/")
                val dest = File(ctx.cacheDir, name)
                withContext(Dispatchers.IO) { client.retrieveFile(full, dest.outputStream()) }
                onLog("已下载: ${dest.absolutePath}")
                val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", dest)
                ctx.startActivity(android.content.Intent.createChooser(
                    android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, ctx.contentResolver.getType(uri) ?: "*/*")
                        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    }, "打开: $name"))
            } catch (e: Exception) { onLog("下载失败: ${e.message}") }
        }
    }

    fun refresh(cl: FTPClient?, path: String) {
        val c = cl ?: return
        if (refreshing) return
        refreshing = true
        scope.launch {
            var files = withContext(Dispatchers.IO) {
                try {
                    if (!c.changeWorkingDirectory(path)) { onLog("警告: 目录不存在: $path"); return@withContext null }
                    c.listFiles()?.filter { it.name != "." && it.name != ".." }?.toList() ?: emptyList()
                } catch (e: Exception) { onLog("列表失败: ${e.message}"); null }
            }
            if (files.isNullOrEmpty()) {
                files = withContext(Dispatchers.IO) {
                    try {
                        c.listNames(path)?.filter { it != "." && it != ".." }?.map { name ->
                            FTPFile().apply { this.name = name.removeSuffix("/"); setType(if (name.endsWith("/")) FTPFile.DIRECTORY_TYPE else FTPFile.FILE_TYPE) }
                        } ?: emptyList()
                    } catch (e: Exception) { onLog("列表也失败: ${e.message}"); emptyList() }
                }
            }
            fileList = files; refreshing = false
        }
    }

    fun refreshYs(ms: Ys168InnerMountState, path: String) {
        if (refreshing) return; refreshing = true
        scope.launch {
            fileList = withContext(Dispatchers.IO) {
                try { ms.listFiles(path).map { it.toFTPFile() } } catch (e: Exception) { onLog("列表失败: ${e.message}"); emptyList() }
            }
            refreshing = false
        }
    }

    val uploadPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val cl = ftpClient
        scope.launch {
            val isYsActive = ysMode || savedYsMode
            var ms = ysMountState
            if (ms == null && isYsActive && savedYsPwd.isNotBlank()) {
                val tempMs = try {
                    Ys168InnerMountState(savedYsDlmc, savedYsPwd, androidContext).also { withContext(Dispatchers.IO) { it.listFiles("/") } }
                } catch (_: Exception) { null }
                if (tempMs != null) { ms = tempMs; ysMountState = tempMs; ysMode = true; connected = true; currentPath = savedPath.ifEmpty { "/" } }
            }
            val finalMs = ms
            val name = withContext(Dispatchers.IO) {
                ctx.contentResolver.query(uri, null, null, null, null)?.use {
                    if (it.moveToFirst()) it.getString(it.getColumnIndexOrThrow(android.provider.OpenableColumns.DISPLAY_NAME)) else null
                }
            } ?: run {
                val last = uri.toString().substringAfterLast("/")
                if (last.contains(".")) last else "file"
            }
            onLog("上传 $name ...")
            try {
                if (isYsActive && finalMs != null) {
                    val path = savedPath.ifEmpty { if (currentPath == "/") "" else currentPath }
                    if (path.isEmpty()) { onLog("上传失败: 请在菜单目录内上传"); return@launch }
                    val file = withContext(Dispatchers.IO) { finalMs.getFile("${path}/${name}".replace("//", "/")) }
                    val os = withContext(Dispatchers.IO) { file.createOutputStream(0) }
                    if (os != null) {
                        withContext(Dispatchers.IO) {
                            ctx.contentResolver.openInputStream(uri)?.use { input -> input.copyTo(os) }; os.close()
                        }
                        onLog("上传完成: $name"); finalMs.clearCache(); refreshYs(finalMs, path)
                    } else onLog("上传失败: 无法创建文件")
                } else if (cl != null) {
                    val ok = withContext(Dispatchers.IO) {
                        ctx.contentResolver.openInputStream(uri)?.use { input -> cl.storeFile("${currentPath}/${name}".replace("//", "/"), input) } ?: false
                    }
                    if (ok) onLog("上传完成: $name") else onLog("上传失败: 服务器拒绝")
                    refresh(cl, currentPath)
                } else onLog("上传失败: 未连接到服务器或YS168")
            } catch (e: Exception) { onLog("上传失败: ${e.message}") }
        }
    }

    fun connect(rawHost: String, port: Int, u: String, pw: String, dir: String) {
        if (connecting) return
        var h = rawHost.trim().removePrefix("ftp://").removePrefix("ftps://").removePrefix("http://").removePrefix("https://")
        h = h.substringBefore("/").substringBefore(":").trim()
        if (h.isBlank()) { errorMsg = "无效的服务器地址"; return }
        connecting = true; errorMsg = ""
        onLog("连接 ${h}:${port} ...")
        scope.launch {
            try {
                val (fc, msgs, cwd) = withContext(Dispatchers.IO) {
                    val cl = FTPClient().apply {
                        setControlEncoding("UTF-8"); setControlKeepAliveTimeout(30000L)
                        setDefaultTimeout(15000); setConnectTimeout(15000)
                        connect(InetAddress.getByName(h), port)
                    }
                    val banner = cl.getReplyString()?.trim() ?: ""
                    val ok = cl.login(u.ifEmpty { "anonymous" }, pw.ifEmpty { "android@fishbook" })
                    val lr = cl.getReplyString()?.trim() ?: ""
                    if (!ok) { cl.disconnect(); throw RuntimeException("登录失败: $lr") }
                    try { cl.sendCommand("OPTS", "UTF8 ON") } catch (_: Exception) {}
                    cl.enterLocalPassiveMode(); cl.setFileType(FTP.BINARY_FILE_TYPE)
                    val wd = try { cl.printWorkingDirectory() ?: "/" } catch (_: Exception) { "/" }
                    Triple(cl, listOf("欢迎: ${banner.take(50)}", "登录成功", "系统: ${try { cl.getSystemType() } catch (_: Exception) { "?" }}  目录: $wd"), wd)
                }
                msgs.forEach { onLog(it) }
                ftpClient = fc; connected = true; connecting = false; currentPath = dir.ifEmpty { cwd }
                onLog("已连接"); onConnected(FtpHistory(h, port.toString(), u, dir)); refresh(fc, currentPath)
            } catch (e: Exception) { connecting = false; errorMsg = e.message ?: "连接失败"; onLog("失败: ${e.message}") }
        }
    }

    fun disconnect() {
        scope.launch {
            withContext(Dispatchers.IO) { ftpClient?.let { try { it.logout(); it.disconnect() } catch (_: Exception) {} } }
            ftpClient = null; connected = false; connecting = false; fileList = emptyList(); currentPath = "/"; showManual = false; onLog("已断开")
        }
    }

    fun cd(path: String) {
        val c = ftpClient ?: return
        scope.launch {
            val ok = withContext(Dispatchers.IO) { try { c.changeWorkingDirectory(path); true } catch (_: Exception) { false } }
            if (ok) { currentPath = path; refresh(c, path) } else onLog("无法进入目录: $path")
        }
    }

    fun cdYs(path: String) { val ms = ysMountState ?: return; currentPath = path; savedPath = path; refreshYs(ms, path) }

    fun connectYs(dlmc: String, password: String, restorePath: String = "") {
        if (connecting) return; connecting = true; ysDlmc = dlmc; ysPassword = password; savedYsDlmc = dlmc; savedYsPwd = password; savedYsMode = true
        onLog("连接永硕E盘 $dlmc ...")
        scope.launch {
            try {
                val ms = Ys168InnerMountState(dlmc, password, androidContext)
                withContext(Dispatchers.IO) { ms.listFiles("/") }
                ysMountState = ms; ysMode = true; connected = true; connecting = false
                val startPath = restorePath.ifEmpty { "/" }; currentPath = startPath; savedPath = startPath
                refreshYs(ms, startPath); onLog("已连接: $dlmc")
            } catch (e: Exception) { connecting = false; onLog("连接失败: ${e.message}") }
        }
    }

    // Reconnect YS168 after Activity recreation
    LaunchedEffect(Unit) {
        if (savedYsMode && savedYsDlmc.isNotBlank() && savedYsPwd.isNotBlank() && ysMountState == null) {
            connectYs(savedYsDlmc, savedYsPwd, savedPath)
        }
    }

    Column(modifier.fillMaxSize()) {
        if (!connected) {
            // Connection panel
            ConnectionPanel(
                remoteMounts = remoteMounts,
                ysMounts = ysMounts,
                showManual = showManual,
                connecting = connecting,
                host = host, port = port, username = username, password = password, remoteDir = remoteDir, errorMsg = errorMsg,
                onHostChange = { host = it }, onPortChange = { port = it },
                onUsernameChange = { username = it }, onPasswordChange = { password = it },
                onDirChange = { remoteDir = it },
                onShowManual = { showManual = it },
                onConnect = { host, p, user, pw, dir -> connect(host, p, user, pw, dir) },
                onConnectYs = { dlmc, pw -> connectYs(dlmc, pw) },
            )
        }

        if (connected && ysMode) {
            val ms = ysMountState ?: return
            // YS168 file browser
            Ys168FileBrowser(
                ysDlmc = ysDlmc, currentPath = currentPath, refreshing = refreshing,
                fileList = fileList, dateFmt = dateFmt,
                onBack = { cdYs("/") },
                onRefresh = { refreshYs(ms, currentPath) },
                onDisconnect = {
                    ysMountState = null; ysMode = false; connected = false
                    savedYsMode = false; savedYsDlmc = ""; savedYsPwd = ""; savedPath = ""
                    fileList = emptyList(); currentPath = "/"; onLog("已断开")
                },
                onEnterDir = { cdYs(it) },
                onDownload = { name ->
                    val mms = ysMountState ?: return@Ys168FileBrowser
                    onLog("下载 $name ...")
                    scope.launch {
                        try {
                            val file = withContext(Dispatchers.IO) { mms.getFile("${currentPath}/${name}".replace("//", "/")) }
                            val stream = withContext(Dispatchers.IO) { file.createInputStream(0) }
                            if (stream != null) {
                                val dest = File(ctx.cacheDir, name)
                                dest.outputStream().use { out -> stream.use { it.copyTo(out) } }
                                onLog("已下载: ${dest.absolutePath}")
                                val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", dest)
                                ctx.startActivity(android.content.Intent.createChooser(
                                    android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                                        setDataAndType(uri, ctx.contentResolver.getType(uri) ?: "*/*")
                                        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }, "打开: $name"))
                            } else onLog("下载失败: 无法读取文件")
                        } catch (e: Exception) { onLog("下载失败: ${e.message}") }
                    }
                },
                onRename = { name -> contextFileName = name; showRename = true },
                onDelete = { name -> contextFileName = name; showDelete = true },
                onNewFolderClick = { showNewFolder = true },
                onUploadClick = { uploadPicker.launch("*/*") },
            )
        }

        if (connected && !ysMode) {
            val c = ftpClient ?: return
            // Standard FTP file browser
            FtpFileBrowser(
                host = host, port = port, currentPath = currentPath, refreshing = refreshing,
                fileList = fileList, dateFmt = dateFmt,
                onBack = { cd("/") },
                onRefresh = { refresh(c, currentPath) },
                onDisconnect = { disconnect() },
                onEnterDir = { cd(it) },
                onDownload = { name -> download(name, c) },
                onRename = { name -> contextFileName = name; showRename = true },
                onDelete = { name -> contextFileName = name; showDelete = true },
                onNewFolderClick = { showNewFolder = true },
                onUploadClick = { uploadPicker.launch("*/*") },
            )
        }
    }

    NewFolderDialog(show = showNewFolder, ysMode = ysMode, onDismiss = { showNewFolder = false },
        onCreate = { name ->
            onLog("创建目录 $name ...")
            scope.launch {
                try {
                    if (ysMode) {
                        val ms = ysMountState ?: return@launch
                        val parts = currentPath.trim('/').split("/").filter { it.isNotEmpty() }
                        if (parts.isEmpty()) { onLog("创建失败: 无法确定当前目录"); return@launch }
                        val menu = kotlin.runCatching { ms.findMenu(parts.last()) }.getOrNull()
                        if (menu == null) { onLog("创建失败: 未找到菜单"); return@launch }
                        ms.mkdirZml(menu.bh, name); ms.clearCache(menu.bh); refreshYs(ms, currentPath); onLog("已创建 ZML 目录: $name")
                    } else {
                        val ok = withContext(Dispatchers.IO) { ftpClient?.makeDirectory(name) }
                        if (ok == true) { onLog("已创建"); refresh(ftpClient, currentPath) } else onLog("创建失败")
                    }
                } catch (e: Exception) { onLog("${e.message}") }
            }
        })

    RenameDialog(show = showRename, currentName = contextFileName, onDismiss = { showRename = false },
        onRename = { newName ->
            onLog("重命名 $contextFileName -> $newName")
            scope.launch {
                try {
                    if (ysMode) {
                        val ms = ysMountState ?: return@launch
                        val oldPath = "${currentPath}/${contextFileName}".replace("//", "/")
                        val newPath2 = "${currentPath}/${newName}".replace("//", "/")
                        val file = withContext(Dispatchers.IO) { ms.getFile(oldPath) }
                        val dest = withContext(Dispatchers.IO) { ms.getFile(newPath2) }
                        if (withContext(Dispatchers.IO) { file.move(dest) }) { onLog("重命名成功"); ms.clearCache(); refreshYs(ms, currentPath) }
                        else onLog("重命名失败")
                    } else {
                        val old = "${currentPath}/${contextFileName}".replace("//", "/")
                        val nu = "${currentPath}/${newName}".replace("//", "/")
                        withContext(Dispatchers.IO) { ftpClient?.rename(old, nu) }
                        onLog("成功"); refresh(ftpClient, currentPath)
                    }
                } catch (e: Exception) { onLog("${e.message}") }
            }
        })

    DeleteConfirmDialog(show = showDelete, fileName = contextFileName, onDismiss = { showDelete = false },
        onConfirm = {
            onLog("删除 $contextFileName ...")
            scope.launch {
                try {
                    if (ysMode) {
                        val ms = ysMountState ?: return@launch
                        val file = withContext(Dispatchers.IO) { ms.getFile("${currentPath}/${contextFileName}".replace("//", "/")) }
                        if (withContext(Dispatchers.IO) { file.delete() }) { onLog("已删除: $contextFileName"); ms.clearCache(); refreshYs(ms, currentPath) }
                        else onLog("删除失败")
                    } else {
                        val full = "${currentPath}/${contextFileName}".replace("//", "/")
                        withContext(Dispatchers.IO) {
                            val f = ftpClient?.listFiles(currentPath)?.find { it.name == contextFileName }
                            if (f?.isDirectory == true) ftpClient?.removeDirectory(full) else ftpClient?.deleteFile(full)
                        }
                        onLog("已删除"); refresh(ftpClient, currentPath)
                    }
                } catch (e: Exception) { onLog("${e.message}") }
            }
        })
}

fun org.apache.ftpserver.ftplet.FtpFile.toFTPFile(): FTPFile = FTPFile().apply {
    name = this@toFTPFile.name
    setType(if (this@toFTPFile.isDirectory) FTPFile.DIRECTORY_TYPE else FTPFile.FILE_TYPE)
    size = this@toFTPFile.size
    timestamp = java.util.GregorianCalendar().apply { timeInMillis = this@toFTPFile.lastModified }
}
