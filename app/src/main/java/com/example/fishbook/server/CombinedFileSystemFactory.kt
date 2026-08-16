package com.example.fishbook.server

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.fishbook.model.MountConfig
import com.example.fishbook.model.MountPoint
import com.example.fishbook.model.MountType
import com.example.fishbook.server.Ys168Menu
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.ftpserver.ftplet.FileSystemFactory
import org.apache.ftpserver.ftplet.FileSystemView
import org.apache.ftpserver.ftplet.FtpFile
import org.apache.ftpserver.ftplet.User
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.time.Duration

data class MountState(
    val mount: MountPoint,
    val inner: InnerMountState,
)

sealed class InnerMountState {
    abstract fun listFiles(path: String): List<FtpFile>
    abstract fun getFile(path: String): FtpFile
    abstract fun dispose()
}

class LocalMountState(private val context: Context, private val uri: String, private val filePath: String) : InnerMountState() {

    private fun docId(path: String): String? {
        val treeId = try { DocumentsContract.getTreeDocumentId(Uri.parse(uri)) } catch (_: Exception) { return null }
        return if (path == "/") treeId
        else treeId.trimEnd('/') + path.replace("//", "/")
    }

    override fun listFiles(path: String): List<FtpFile> {
        if (uri.isEmpty()) {
            val dir = if (path == "/") File(filePath) else File(filePath, path.trimStart('/'))
            return dir.listFiles()?.map { LocalFtpFile(filePath, it) }?.toList() ?: emptyList()
        }
        val did = docId(path) ?: return emptyList()
        val treeUri = Uri.parse(uri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, did)
        val cursor = try {
            context.contentResolver.query(childrenUri, arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                OpenableColumns.DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                OpenableColumns.SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            ), null, null, null)
        } catch (_: Exception) { null } ?: return emptyList()
        val result = mutableListOf<FtpFile>()
        try {
            while (cursor.moveToNext()) {
                val cid = cursor.getString(0)
                val cu = DocumentsContract.buildDocumentUriUsingTree(treeUri, cid)
                val name = try { cursor.getString(1) ?: cid.substringAfterLast("/").substringAfterLast(":").ifEmpty { "unknown" } } catch (_: Exception) { "unknown" }
                val mime = try { cursor.getString(2) } catch (_: Exception) { null }
                val size = try { cursor.getLong(3) } catch (_: Exception) { 0L }
                val lm = try { cursor.getLong(4) } catch (_: Exception) { System.currentTimeMillis() }
                result.add(SafFtpFile(context, treeUri, cid, cu, SafFileInfo(name, mime, if (size < 0) 0L else size, lm)))
            }
        } finally { cursor.close() }
        return result
    }

    override fun getFile(path: String): FtpFile {
        if (uri.isEmpty()) {
            val f = if (path == "/") File(filePath) else File(filePath, path.trimStart('/'))
            return LocalFtpFile(filePath, f)
        }
        val did = docId(path) ?: return LocalFtpFile(filePath, File(filePath))
        val treeUri = Uri.parse(uri)
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, did)
        val cursor = try {
            context.contentResolver.query(docUri, arrayOf(
                OpenableColumns.DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                OpenableColumns.SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            ), null, null, null)
        } catch (_: Exception) { null }
        if (cursor != null) {
            try {
                if (cursor.moveToFirst()) {
                    val name = try { cursor.getString(0) ?: did.substringAfterLast("/").substringAfterLast(":").ifEmpty { "unknown" } } catch (_: Exception) { "unknown" }
                    val mime = try { cursor.getString(1) } catch (_: Exception) { null }
                    val size = try { cursor.getLong(2) } catch (_: Exception) { 0L }
                    val lm = try { cursor.getLong(3) } catch (_: Exception) { System.currentTimeMillis() }
                    return SafFtpFile(context, treeUri, did, docUri, SafFileInfo(name, mime, if (size < 0) 0L else size, lm))
                }
            } finally { cursor.close() }
        }
        return SafFtpFile(context, treeUri, did, docUri)
    }

    override fun dispose() {}
}

class RemoteMountState(
    private val client: FTPClient,
    private val remoteRoot: String,
) : InnerMountState() {
    private fun rp(path: String) = if (path == "/") remoteRoot else "${remoteRoot}${path}".replace("//", "/")
    override fun listFiles(path: String): List<FtpFile> = try {
        client.listFiles(rp(path)).filter { it.name != "." && it.name != ".." }
            .map { RemoteFtpFile(client, remoteRoot, "${rp(path)}/${it.name}".replace("//", "/"), it) }
    } catch (_: Exception) { emptyList() }
    override fun getFile(path: String): FtpFile = RemoteFtpFile(client, remoteRoot, rp(path), null)
    override fun dispose() {
        try { if (client.isConnected) { client.logout(); client.disconnect() } } catch (_: Exception) {}
    }
}

// ── 30秒缓存 ──
private data class Ys168Cache(val data: Any, val ts: Long = System.currentTimeMillis()) {
    fun isValid(ttl: Long = 30000) = System.currentTimeMillis() - ts < ttl
}

class Ys168InnerMountState(private val dlmc: String, private val password: String, private val context: android.content.Context) : InnerMountState() {
    private val client = Ys168Client(dlmc, password, context)
    private var cacheMenus: List<Ys168Menu>? = null
    private var cacheMenusTs = 0L
    private val cacheFiles = mutableMapOf<Int, Pair<List<Ys168File>, String>>() // bh -> (files, xzpz)
    private val cacheFilesTs = mutableMapOf<Int, Long>()
    private val zmlDirs = mutableSetOf<String>() // "bh:zmlname" 用于 mkdir 创建的虚拟目录

    private fun getMenus(): List<Ys168Menu> {
        if (cacheMenus == null || System.currentTimeMillis() - cacheMenusTs > 30000) {
            cacheMenus = client.listMenus(); cacheMenusTs = System.currentTimeMillis()
        }
        return cacheMenus!!
    }

    private fun getFiles(mlbh: Int, menuKqmm: String = ""): Pair<List<Ys168File>, String> {
        val now = System.currentTimeMillis()
        if (cacheFiles.containsKey(mlbh) && now - (cacheFilesTs[mlbh] ?: 0L) < 30000) {
            return cacheFiles[mlbh]!!
        }
        val files = client.listFiles(mlbh, menuKqmm)
        cacheFiles[mlbh] = Pair(files, ""); cacheFilesTs[mlbh] = now
        return cacheFiles[mlbh]!!
    }

    fun findMenu(uid: String): Ys168Menu? {
        val m = getMenus()
        return m.find { it.bh.toString() == uid } ?: m.find { it.name == uid }
    }

    private fun getZmls(mlbh: Int): List<String> {
        val zmls = mutableSetOf<String>()
        getFiles(mlbh).first.forEach { f -> if (f.zml.isNotEmpty()) zmls.add(f.zml) }
        zmlDirs.filter { it.startsWith("$mlbh:") }.forEach { zmls.add(it.substringAfter(":")) }
        return zmls.sorted()
    }

    override fun listFiles(path: String): List<FtpFile> {
        val parts = path.trim('/').split("/").filter { it.isNotEmpty() }
        val menus = getMenus()

        // Root: list menus
        if (parts.isEmpty()) return menus.map { Ys168DirFtpFile(client, it, this) }

        // /menuname or /menubh
        val menuName = parts[0]
        val menu = findMenu(menuName) ?: return emptyList()

        // /menuname/zmlname or /menuname/file or just /menuname
        if (parts.size == 1) {
            // 列出菜单内容：ZML 目录 + 根目录文件
            val zmls = getZmls(menu.bh)
            val result = mutableListOf<FtpFile>()
            // 添加 ZML 子目录
            for (z in zmls) result.add(Ys168ZmlFtpFile(client, menu, z, this))
            // 添加根目录的文件（不含 zml）
            for (f in getFiles(menu.bh).first) {
                if (f.zml.isEmpty() && f.name.isNotEmpty())
                    result.add(Ys168FileFtpFile(client, menu, f, this))
            }
            return result
        } else {
            // /menuname/zmlname - 列出 ZML 子目录中的文件
            val zmlName = parts[1]
            val result = mutableListOf<FtpFile>()
            for (f in getFiles(menu.bh).first) {
                if (f.zml == zmlName && f.name.isNotEmpty())
                    result.add(Ys168FileFtpFile(client, menu, f, this))
            }
            return result
        }
    }

    override fun getFile(path: String): FtpFile {
        val parts = path.trim('/').split("/").filter { it.isNotEmpty() }
        if (parts.isEmpty()) return Ys168RootFtpFile(client, this)
        val menu = findMenu(parts[0])
        if (menu == null) return Ys168ProxyFtpFile(client, path, this)
        if (parts.size == 1) return Ys168DirFtpFile(client, menu, this)
        val zmls = getZmls(menu.bh)
        if (parts[1] in zmls) {
            if (parts.size == 2) return Ys168ZmlFtpFile(client, menu, parts[1], this)
            // /menu/zml-name/file-name
            val file = getFiles(menu.bh).first.find { it.name == parts[2] && it.zml == parts[1] }
            if (file != null) return Ys168FileFtpFile(client, menu, file, this)
            return Ys168ProxyFtpFile(client, path, this)
        }
        // 是文件（非ZML）
        val file = getFiles(menu.bh).first.find { it.name == parts[1] && it.zml.isEmpty() }
        if (file != null) return Ys168FileFtpFile(client, menu, file, this)
        return Ys168ProxyFtpFile(client, path, this)
    }

    override fun dispose() {}

    // mkdir: 创建 ZML 子目录或顶级菜单
    fun mkdirZml(mlbh: Int, name: String) {
        zmlDirs.add("$mlbh:$name")
        cacheFiles.remove(mlbh); cacheFilesTs.remove(mlbh)
    }

    fun rmdirZml(mlbh: Int, name: String) {
        zmlDirs.remove("$mlbh:$name")
        cacheFiles.remove(mlbh); cacheFilesTs.remove(mlbh)
    }

    fun clearCache(mlbh: Int? = null) {
        if (mlbh == null) { cacheMenus = null; cacheFiles.clear(); cacheFilesTs.clear(); zmlDirs.clear() }
        else { cacheFiles.remove(mlbh); cacheFilesTs.remove(mlbh) }
    }

    fun getClient() = client
    fun getDlmc() = dlmc
}

class Ys168RootFtpFile(private val client: Ys168Client, private val state: Ys168InnerMountState) : FtpFile {
    override fun getAbsolutePath() = "/"
    override fun getName() = "/"
    override fun isHidden() = false; override fun isDirectory() = true; override fun isFile() = false; override fun doesExist() = true
    override fun getSize() = 0L; override fun getLastModified() = System.currentTimeMillis(); override fun setLastModified(time: Long) = false
    override fun isReadable() = true; override fun isWritable() = false; override fun isRemovable() = false
    override fun getOwnerName() = state.getDlmc(); override fun getGroupName() = "ys168"; override fun getLinkCount() = 1
    override fun getPhysicalFile() = this; override fun delete() = false; override fun move(destination: FtpFile) = false
    override fun mkdir() = false
    override fun listFiles(): List<FtpFile> = state.listFiles("/")
    override fun createOutputStream(offset: Long): OutputStream? = null; override fun createInputStream(offset: Long): InputStream? = null
}

class Ys168DirFtpFile(
    private val client: Ys168Client, private val menu: Ys168Menu, private val state: Ys168InnerMountState,
) : FtpFile {
    override fun getAbsolutePath() = "/${menu.name}"; override fun getName() = menu.name
    override fun isHidden() = false; override fun isDirectory() = true; override fun isFile() = false; override fun doesExist() = true
    override fun getSize() = 0L; override fun getLastModified() = System.currentTimeMillis(); override fun setLastModified(time: Long) = false
    override fun isReadable() = true; override fun isWritable() = true; override fun isRemovable() = true
    override fun getOwnerName() = state.getDlmc(); override fun getGroupName() = "ys168"; override fun getLinkCount() = 1
    override fun getPhysicalFile() = this
    override fun delete(): Boolean {
        state.clearCache(menu.bh)
        return try {
            val kqmm = if (menu.kqfs != 0) menu.kqmm else ""
            val files = try { client.listFiles(menu.bh, kqmm) } catch (_: Exception) { emptyList() }
            if (files.isNotEmpty()) {
                val wjs = files.filter { it.fwq.lowercase() != "x" }.joinToString(",") { it.bh.toString() }
                val xwjs = files.filter { it.fwq.lowercase() == "x" }.joinToString(",") { it.bh.toString() }
                client.apiPostDel(menu.bh, kqmm, wjs, xwjs)
            }
            client.deleteMenu(menu.bh)
            state.clearCache(menu.bh)
            true
        } catch (_: Exception) { false }
    }
    override fun move(destination: FtpFile): Boolean {
        return try { client.renameMenu(menu.bh, destination.name); state.clearCache(null); true } catch (_: Exception) { false }
    }
    override fun mkdir() = false
    override fun listFiles(): List<FtpFile> = state.listFiles("/${menu.name}")
    override fun createOutputStream(offset: Long): OutputStream? = null; override fun createInputStream(offset: Long): InputStream? = null
}

class Ys168ZmlFtpFile(
    private val client: Ys168Client, private val menu: Ys168Menu, private val zmlName: String,
    private val state: Ys168InnerMountState,
) : FtpFile {
    override fun getAbsolutePath() = "/${menu.name}/$zmlName"; override fun getName() = zmlName
    override fun isHidden() = false; override fun isDirectory() = true; override fun isFile() = false; override fun doesExist() = true
    override fun getSize() = 0L; override fun getLastModified() = System.currentTimeMillis(); override fun setLastModified(time: Long) = false
    override fun isReadable() = true; override fun isWritable() = true; override fun isRemovable() = true
    override fun getOwnerName() = "ys168"; override fun getGroupName() = "ys168"; override fun getLinkCount() = 1
    override fun getPhysicalFile() = this
    override fun delete(): Boolean {
        // Delete a ZML subdirectory: delete all files with this zml
        state.clearCache(menu.bh)
        return try {
            val files = client.listFiles(menu.bh, if (menu.kqfs != 0) menu.kqmm else "")
            val kqmm = if (menu.kqfs != 0) menu.kqmm else ""
            for (f in files.filter { it.zml == zmlName }) {
                val fwq = f.fwq.lowercase()
                client.apiPostDel(menu.bh, kqmm,
                    if (fwq != "x") f.bh.toString() else "",
                    if (fwq == "x") f.bh.toString() else "")
            }
            state.clearCache(menu.bh)
            true
        } catch (_: Exception) { false }
    }
    override fun move(destination: FtpFile): Boolean {
        state.clearCache(menu.bh)
        return try {
            val newZml = destination.name
            val kqmm = if (menu.kqfs != 0) menu.kqmm else ""
            val files = client.listFiles(menu.bh, kqmm)
            for (f in files.filter { it.zml == zmlName }) {
                client.renameFile(menu.bh, f.bh, f.name, kqmm, newZml)
            }
            state.rmdirZml(menu.bh, zmlName)
            state.mkdirZml(menu.bh, newZml)
            state.clearCache(menu.bh)
            true
        } catch (_: Exception) { false }
    }
    override fun mkdir() = false
    override fun listFiles(): List<FtpFile> = state.listFiles("/${menu.name}/$zmlName")
    override fun createOutputStream(offset: Long): OutputStream? = null; override fun createInputStream(offset: Long): InputStream? = null
}

class Ys168FileFtpFile(
    private val client: Ys168Client, private val menu: Ys168Menu, private val file: Ys168File,
    private val state: Ys168InnerMountState,
) : FtpFile {
    override fun getAbsolutePath() = "/${menu.name}/${if (file.zml.isNotEmpty()) "${file.zml}/" else ""}${file.name}"
    override fun getName() = file.name
    override fun isHidden() = false; override fun isDirectory() = false; override fun isFile() = true; override fun doesExist() = true
    override fun getSize() = file.size
    override fun getLastModified(): Long {
        if (file.date.length >= 10) {
            try {
                val p = file.date.split("-", "T", " ")
                return java.util.GregorianCalendar(p[0].toInt(), p[1].toInt() - 1, p[2].toInt(), if (p.size > 3) p[3].substringBefore(":").toInt() else 0, if (p.size > 3) p[3].substringAfter(":").substringBefore(":").toInt() else 0).timeInMillis
            } catch (_: Exception) {}
        }
        return System.currentTimeMillis()
    }
    override fun setLastModified(time: Long) = false
    override fun isReadable() = true; override fun isWritable() = menu.kqfs != 1
    override fun isRemovable() = true
    override fun getOwnerName() = state.getDlmc(); override fun getGroupName() = "ys168"; override fun getLinkCount() = 1
    override fun getPhysicalFile() = this
    override fun delete(): Boolean {
        state.clearCache(menu.bh)
        return try {
            val menus = client.listMenus(); val m = menus.find { it.bh == menu.bh } ?: return false
            val kqmm = if (m.kqfs != 0) m.kqmm else ""
            val fwq = file.fwq.lowercase()
            client.apiPostDel(menu.bh, kqmm, if (fwq != "x") file.bh.toString() else "", if (fwq == "x") file.bh.toString() else "")
            true
        } catch (_: Exception) { false }
    }
    override fun move(destination: FtpFile): Boolean {
        state.clearCache(menu.bh)
        return try {
            val menus = client.listMenus(); val m = menus.find { it.bh == menu.bh } ?: return false
            val kqmm = if (m.kqfs != 0) m.kqmm else ""
            client.renameFile(menu.bh, file.bh, destination.name, kqmm, file.zml)
            true
        } catch (_: Exception) { false }
    }
    override fun mkdir() = false
    override fun listFiles(): List<FtpFile> = emptyList()
    override fun createOutputStream(offset: Long): OutputStream? {
        return try { UploadStream(client, menu.bh, file.name, file.zml, state) } catch (_: Exception) { null }
    }
    override fun createInputStream(offset: Long): InputStream? {
        return try { ByteArrayInputStream(client.downloadBytes(menu.bh, file)) } catch (_: Exception) { null }
    }
}

private class UploadStream(
    private val client: Ys168Client, private val mlbh: Int, private val name: String, private val zml: String,
    private val state: Ys168InnerMountState,
) : OutputStream() {
    private val buf = java.io.ByteArrayOutputStream()
    override fun write(b: Int) { buf.write(b) }
    override fun write(b: ByteArray, off: Int, len: Int) { buf.write(b, off, len) }
    override fun close() {
        val data = buf.toByteArray()
        if (data.isNotEmpty()) {
            client.uploadFile(mlbh, name, data, zml)
            state.clearCache(mlbh)
        }
        super.close()
    }
}

class Ys168ProxyFtpFile(
    private val client: Ys168Client, private val path: String, private val state: Ys168InnerMountState,
) : FtpFile {
    override fun getAbsolutePath() = path; override fun getName() = path.substringAfterLast("/").ifEmpty { "/" }
    override fun isHidden() = false
    override fun isDirectory() = state.listFiles(path).isNotEmpty()
    override fun isFile() = false
    override fun doesExist() = state.listFiles(path).isNotEmpty() || path == "/"
    override fun getSize() = 0L; override fun getLastModified() = System.currentTimeMillis(); override fun setLastModified(time: Long) = false
    override fun isReadable() = true; override fun isWritable() = true; override fun isRemovable() = true
    override fun getOwnerName() = state.getDlmc(); override fun getGroupName() = "ys168"; override fun getLinkCount() = 1
    override fun getPhysicalFile() = this;     override fun delete(): Boolean {
        // DELE for a file that might not be in cache yet (just uploaded)
        val parts = path.trim('/').split("/").filter { it.isNotEmpty() }
        if (parts.size in 2..3) {
            val menu = state.findMenu(parts[0]) ?: return false
            val fileName = parts.last()
            val zml = if (parts.size == 3) parts[1] else ""
            state.clearCache(menu.bh)
            // Re-fetch to get the file's bh
            val files = client.listFiles(menu.bh, if (menu.kqfs != 0) menu.kqmm else "")
            val found = files.find { it.name == fileName && it.zml == zml }
            if (found != null) {
                val kqmm = if (menu.kqfs != 0) menu.kqmm else ""
                val fwq = found.fwq.lowercase()
                client.apiPostDel(menu.bh, kqmm,
                    if (fwq != "x") found.bh.toString() else "",
                    if (fwq == "x") found.bh.toString() else "")
                state.clearCache(menu.bh)
                return true
            }
        }
        return false
    }
    override fun move(destination: FtpFile) = false
    override fun mkdir(): Boolean {
        // MKD /menuName/zmlName or MKD zmlName (relative inside menu)
        val parts = path.trim('/').split("/").filter { it.isNotEmpty() }
        if (parts.size == 2) {
            val menu = state.findMenu(parts[0])
            if (menu != null) { state.mkdirZml(menu.bh, parts[1]); return true }
        }
        return false
    }
    override fun listFiles(): List<FtpFile> = emptyList()
    override fun createOutputStream(offset: Long): OutputStream? {
        val parts = path.trim('/').split("/").filter { it.isNotEmpty() }
        // STOR /menuName/zmlName/fileName or STOR /menuName/fileName
        if (parts.size in 2..3) {
            val menu = state.findMenu(parts[0]) ?: return null
            val fileName = parts.last()
            val zml = if (parts.size == 3) parts[1] else ""
            return try { UploadStream(client, menu.bh, fileName, zml, state) } catch (_: Exception) { null }
        }
        return null
    }
    override fun createInputStream(offset: Long): InputStream? = null
}

class CombinedFileSystemFactory(
    private val context: Context,
    private val mounts: List<MountPoint>,
) : FileSystemFactory {

    override fun createFileSystemView(user: User): FileSystemView {
        val mountStates = mounts.map { m ->
            when (val cfg = m.config) {
                is MountConfig.LocalFolder -> MountState(m, LocalMountState(context, cfg.uri, cfg.path))
                is MountConfig.Ys168 -> MountState(m, Ys168InnerMountState(cfg.dlmc, cfg.password, context))
                is MountConfig.RemoteFtp -> {
                    val client = FTPClient().apply {
                        setConnectTimeout(10000)
                        setDataTimeout(Duration.ofMillis(10000))
                        connect(cfg.host, cfg.port)
                        val ok = login(cfg.username, cfg.password)
                        if (!ok) throw RuntimeException("Login failed to ${cfg.host}:${cfg.port}")
                        enterLocalPassiveMode()
                        setFileType(FTP.BINARY_FILE_TYPE)
                        setControlKeepAliveTimeout(30000L)
                    }
                    MountState(m, RemoteMountState(client, cfg.remoteDir))
                }
            }
        }
        return CombinedFileSystemView(mountStates)
    }
}

class CombinedFileSystemView(
    private val mountStates: List<MountState>,
) : FileSystemView {

    private var currentMountIdx: Int? = null
    private var innerPath: String = "/"

    override fun getHomeDirectory(): FtpFile = VirtualRootFtpFile(mountStates)
    override fun getWorkingDirectory(): FtpFile = VirtualPathFtpFile(currentVirtualPath(), mountStates)

    override fun getFile(file: String): FtpFile {
        val normalized = file.replace("//", "/")
        val parts = normalized.split("/").filter { it.isNotEmpty() }
        val idx = currentMountIdx
        // Handle . and empty path as current working directory
        if ((parts.isEmpty() || parts.all { it == "." }) && currentMountIdx != null) {
            return getFile(currentVirtualPath())
        }
        return when {
            parts.isEmpty() -> VirtualRootFtpFile(mountStates)
            !normalized.startsWith("/") && idx != null && parts.size == 1 -> {
                // Relative path inside a mount: check mount points first
                val ms = mountStates.find { it.mount.mountPath == parts[0] }
                if (ms != null) MountPointFtpFile(ms)
                    else mountStates[idx].inner.getFile("${innerPath}/${parts[0]}".replace("//", "/"))
            }
            idx == null -> {
                val ms = mountStates.find { it.mount.mountPath == parts[0] }
                if (ms != null) {
                    if (parts.size == 1) MountPointFtpFile(ms)
                    else ms.inner.getFile("/${parts.drop(1).joinToString("/")}")
                } else VirtualRootFtpFile(mountStates)
            }
            else -> {
                // Inside a mount: resolve relative to innerPath or absolute
                val virtualPrefix = "/${mountStates[idx].mount.mountPath}"
                val sub = if (normalized.startsWith("/")) {
                    val rest = normalized.removePrefix(virtualPrefix).trimStart('/')
                    if (rest.isEmpty()) "/" else "/$rest"
                } else {
                    "${innerPath}/$normalized".replace("//", "/")
                }
                if (sub == "/") MountPointFtpFile(mountStates[idx])
                else mountStates[idx].inner.getFile(sub)
            }
        }
    }

    override fun changeWorkingDirectory(dir: String): Boolean {
        if (dir == ".") return true
        if (dir == "..") {
            if (currentMountIdx == null) return false
            if (innerPath == "/") {
                currentMountIdx = null; innerPath = "/"; return true
            }
            innerPath = innerPath.substringBeforeLast("/", "").ifEmpty { "/" }
            return true
        }
        val parts = dir.replace("//", "/").split("/").filter { it.isNotEmpty() }
        return if (currentMountIdx == null) {
            if (parts.isEmpty() || dir == "/") true
            else {
                val i = mountStates.indexOfFirst { it.mount.mountPath == parts[0] }
                if (i >= 0) {
                    val inner = "/${parts.drop(1).joinToString("/")}".replace("//", "/")
                    if (inner == "/" || mountStates[i].inner.getFile(inner).doesExist()) {
                        currentMountIdx = i; innerPath = inner; true
                    } else false
                } else false
            }
        } else {
            val ms = mountStates.getOrNull(currentMountIdx!!) ?: return false
            // Check if absolute path matches a mount point (e.g. CWD /share while inside mount)
            if (dir.startsWith("/")) {
                val mp = mountStates.indexOfFirst { it.mount.mountPath == parts.getOrNull(0) }
                if (mp >= 0) {
                    val sub = if (parts.size <= 1) "/" else "/${parts.drop(1).joinToString("/")}".trimEnd('/').ifEmpty { "/" }
                    if (sub == "/" || mountStates[mp].inner.getFile(sub).doesExist()) {
                        currentMountIdx = mp; innerPath = sub; return true
                    }
                }
            }
            // Relative CWD <mountPath> from anywhere to switch mount points
            if (parts.size == 1 && !dir.startsWith("/")) {
                val i = mountStates.indexOfFirst { it.mount.mountPath == parts[0] }
                if (i >= 0) { currentMountIdx = i; innerPath = "/"; return true }
            }
            val newInner = if (dir.startsWith("/")) dir else "${innerPath}/${dir}".replace("//", "/")
            if (newInner == "/" || ms.inner.getFile(newInner).doesExist()) { innerPath = newInner; true }
            else false
        }
    }

    override fun isRandomAccessible() = false

    override fun dispose() { mountStates.forEach { it.inner.dispose() } }

    private fun currentVirtualPath(): String {
        val i = currentMountIdx ?: return "/"
        val raw = "/${mountStates[i].mount.mountPath}${innerPath}".replace("//", "/")
        return raw.trimEnd('/').ifEmpty { "/" }
    }
}

class VirtualRootFtpFile(
    private val mountStates: List<MountState>,
) : FtpFile {
    override fun getAbsolutePath() = "/"
    override fun getName() = "/"
    override fun isHidden() = false
    override fun isDirectory() = true
    override fun isFile() = false
    override fun doesExist() = true
    override fun getSize() = 0L
    override fun getLastModified() = System.currentTimeMillis()
    override fun setLastModified(time: Long) = false
    override fun isReadable() = true
    override fun isWritable() = false
    override fun isRemovable() = false
    override fun getOwnerName() = "fishbook"
    override fun getGroupName() = "fishbook"
    override fun getLinkCount() = 1
    override fun getPhysicalFile() = this
    override fun delete() = false
    override fun move(destination: FtpFile) = false
    override fun mkdir() = false
    override fun listFiles(): List<FtpFile> = mountStates.map { MountPointFtpFile(it) }
    override fun createOutputStream(offset: Long): OutputStream? = null
    override fun createInputStream(offset: Long): InputStream? = null
}

class MountPointFtpFile(
    private val ms: MountState,
) : FtpFile {
    override fun getAbsolutePath() = "/${ms.mount.mountPath}"
    override fun getName() = ms.mount.mountPath
    override fun isHidden() = false
    override fun isDirectory() = true
    override fun isFile() = false
    override fun doesExist() = true
    override fun getSize() = 0L
    override fun getLastModified() = System.currentTimeMillis()
    override fun setLastModified(time: Long) = false
    override fun isReadable() = true
    override fun isWritable() = true
    override fun isRemovable() = false
    override fun getOwnerName() = "fishbook"
    override fun getGroupName() = "fishbook"
    override fun getLinkCount() = 1
    override fun getPhysicalFile() = this
    override fun delete() = false
    override fun move(destination: FtpFile) = false
    override fun mkdir() = false
    override fun listFiles(): List<FtpFile> = ms.inner.listFiles("/")
    override fun createOutputStream(offset: Long): OutputStream? = null
    override fun createInputStream(offset: Long): InputStream? = null
}

// ── Virtual path FtpFile (for PWD) ──
class VirtualPathFtpFile(
    private val virtPath: String,
    private val mountStates: List<MountState>,
) : FtpFile {
    override fun getAbsolutePath() = virtPath
    override fun getName() = virtPath.substringAfterLast("/").ifEmpty { "/" }
    override fun isHidden() = false; override fun isDirectory() = true; override fun isFile() = false; override fun doesExist() = true
    override fun getSize() = 0L; override fun getLastModified() = System.currentTimeMillis(); override fun setLastModified(time: Long) = false
    override fun isReadable() = true; override fun isWritable() = false; override fun isRemovable() = false
    override fun getOwnerName() = "fishbook"; override fun getGroupName() = "fishbook"; override fun getLinkCount() = 1
    override fun getPhysicalFile() = this; override fun delete() = false; override fun move(destination: FtpFile) = false
    override fun mkdir() = false; override fun listFiles(): List<FtpFile> {
        val parts = virtPath.trim('/').split("/").filter { it.isNotEmpty() }
        if (parts.isEmpty()) return mountStates.map { MountPointFtpFile(it) }
        val ms = mountStates.find { it.mount.mountPath == parts[0] } ?: return emptyList()
        return if (parts.size == 1) ms.inner.listFiles("/")
        else ms.inner.listFiles("/${parts.drop(1).joinToString("/")}")
    }
    override fun createOutputStream(offset: Long): OutputStream? = null; override fun createInputStream(offset: Long): InputStream? = null
}

// ── SAF (Storage Access Framework) FtpFile ──
class SafFileInfo(
    val name: String,
    val mimeType: String?,
    val size: Long,
    val lastModified: Long,
    val exists: Boolean = true,
)

class SafFtpFile(
    private val context: Context,
    private val treeUri: Uri,
    private val docId: String,
    private val docUri: Uri,
    private val cache: SafFileInfo? = null,
) : FtpFile {
    private val treeRootId: String by lazy {
        try { DocumentsContract.getTreeDocumentId(treeUri) } catch (_: Exception) { "" }
    }
    private val info: SafFileInfo by lazy {
        cache ?: queryInfo()
    }

    private fun queryInfo(): SafFileInfo {
        val cursor = try {
            context.contentResolver.query(docUri, arrayOf(
                OpenableColumns.DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                OpenableColumns.SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            ), null, null, null)
        } catch (_: Exception) { null }
        if (cursor != null) {
            try {
                if (cursor.moveToFirst()) {
                    val name = cursor.getString(0) ?: docId.substringAfterLast("/").substringAfterLast(":").ifEmpty { "unknown" }
                    val mime = try { cursor.getString(1) } catch (_: Exception) { null }
                    val size = try { cursor.getLong(2) } catch (_: Exception) { 0L }
                    val lm = try { cursor.getLong(3) } catch (_: Exception) { System.currentTimeMillis() }
                    return SafFileInfo(name, mime, if (size < 0) 0L else size, lm, true)
                }
            } finally { cursor.close() }
        }
        val fallbackName = docId.substringAfterLast("/").substringAfterLast(":").ifEmpty { "unknown" }
        return SafFileInfo(fallbackName, null, 0L, System.currentTimeMillis(), false)
    }

    override fun getAbsolutePath(): String {
        val rel = docId.removePrefix(treeRootId).trimStart('/')
        return "/$rel".replace("//", "/")
    }
    override fun getName() = info.name
    override fun isHidden() = false
    override fun isDirectory() = info.mimeType == DocumentsContract.Document.MIME_TYPE_DIR
    override fun isFile() = info.mimeType != DocumentsContract.Document.MIME_TYPE_DIR
    override fun doesExist() = info.exists
    override fun getSize() = info.size
    override fun getLastModified() = info.lastModified
    override fun setLastModified(time: Long) = false
    override fun isReadable() = true
    override fun isWritable() = true
    override fun isRemovable() = true
    override fun getOwnerName() = "fishbook"
    override fun getGroupName() = "fishbook"
    override fun getLinkCount() = 1
    override fun getPhysicalFile(): File = File(docUri.path ?: "/")
    override fun delete() = try { DocumentsContract.deleteDocument(context.contentResolver, docUri); true } catch (_: Exception) {
        // Fallback: use java.io.File
        try {
            val treeId = DocumentsContract.getTreeDocumentId(treeUri)
            val parts = treeId.split(":")
            if (parts.size == 2 && parts[0] == "primary") {
                val f = java.io.File(android.os.Environment.getExternalStorageDirectory(), "${parts[1]}/${docId.substringAfter(":").substringAfter("/")}")
                f.delete()
            } else false
        } catch (_: Exception) { false }
    }
    override fun move(destination: FtpFile): Boolean {
        // Try SAF renameDocument
        try {
            val newUri = DocumentsContract.renameDocument(context.contentResolver, docUri, destination.name)
            if (newUri != null) return true
        } catch (_: Exception) {}
        // Fallback: java.io.File rename
        try {
            val treeId = DocumentsContract.getTreeDocumentId(treeUri)
            val parts = treeId.split(":")
            if (parts.size == 2 && parts[0] == "primary") {
                val src = java.io.File(android.os.Environment.getExternalStorageDirectory(), "${parts[1]}/${docId.substringAfter(":").substringAfter("/")}")
                val dst = java.io.File(android.os.Environment.getExternalStorageDirectory(), "${parts[1]}/${docId.substringBeforeLast("/").substringAfter(":")}/${destination.name}")
                return src.renameTo(dst)
            }
        } catch (_: Exception) {}
        return false
    }
    override fun mkdir(): Boolean {
        val parentId = docId.substringBeforeLast("/")
        val name = docId.substringAfterLast("/")
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentId)
        return try { DocumentsContract.createDocument(context.contentResolver, parentUri, DocumentsContract.Document.MIME_TYPE_DIR, name) != null } catch (_: Exception) { false }
    }
    override fun listFiles(): List<FtpFile> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val cursor = try { context.contentResolver.query(childrenUri, arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            OpenableColumns.DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            OpenableColumns.SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        ), null, null, null) } catch (_: Exception) { null } ?: return emptyList()
        val result = mutableListOf<FtpFile>()
        try {
            while (cursor.moveToNext()) {
                val cid = cursor.getString(0)
                val cu = DocumentsContract.buildDocumentUriUsingTree(treeUri, cid)
                val name = try { cursor.getString(1) ?: cid.substringAfterLast("/").substringAfterLast(":").ifEmpty { "unknown" } } catch (_: Exception) { "unknown" }
                val mime = try { cursor.getString(2) } catch (_: Exception) { null }
                val size = try { cursor.getLong(3) } catch (_: Exception) { 0L }
                val lm = try { cursor.getLong(4) } catch (_: Exception) { System.currentTimeMillis() }
                result.add(SafFtpFile(context, treeUri, cid, cu, SafFileInfo(name, mime, if (size < 0) 0L else size, lm)))
            }
        } finally { cursor.close() }
        return result
    }
    override fun createOutputStream(offset: Long): OutputStream? {
        // Try direct SAF open (works if file already exists)
        try {
            val s = context.contentResolver.openOutputStream(docUri, "wt")
            if (s != null) return s
        } catch (_: Exception) {}
        // Try creating via DocumentsContract
        try {
            val name = docId.substringAfterLast("/")
            val created = DocumentsContract.createDocument(context.contentResolver, treeUri, "application/octet-stream", name)
            if (created != null) {
                val s = context.contentResolver.openOutputStream(created, "wt")
                if (s != null) return s
            }
        } catch (_: Exception) {}
        // Fallback: try direct file write using real path
        try {
            val treeId = DocumentsContract.getTreeDocumentId(treeUri)
            val parts = treeId.split(":")
            if (parts.size == 2 && parts[0] == "primary") {
                val realFile = java.io.File(android.os.Environment.getExternalStorageDirectory(), "${parts[1]}/${docId.substringAfterLast("/")}")
                realFile.parentFile?.mkdirs()
                return java.io.FileOutputStream(realFile)
            }
        } catch (_: Exception) {}
        return null
    }
    override fun createInputStream(offset: Long): InputStream? {
        return try {
            val s = context.contentResolver.openInputStream(docUri)
            if (offset > 0) s?.skip(offset)
            s
        } catch (_: Exception) { null }
    }
}

class LocalFtpFile(
    private val rootPath: String,
    private val file: File,
) : FtpFile {
    private fun relPath(): String {
        val abs = file.absolutePath
        return if (abs.startsWith(rootPath)) abs.removePrefix(rootPath).replace("\\", "/").ifEmpty { "/" }
        else "/${file.name}"
    }
    override fun getAbsolutePath() = relPath()
    override fun getName() = file.name
    override fun isHidden() = file.isHidden
    override fun isDirectory() = file.isDirectory
    override fun isFile() = file.isFile
    override fun doesExist() = file.exists()
    override fun getSize() = file.length()
    override fun getLastModified() = file.lastModified()
    override fun setLastModified(time: Long) = file.setLastModified(time)
    override fun isReadable() = file.canRead()
    override fun isWritable() = true
    override fun isRemovable() = true
    override fun getOwnerName() = "fishbook"
    override fun getGroupName() = "fishbook"
    override fun getLinkCount() = 1
    override fun getPhysicalFile() = file
    override fun delete() = file.delete()
    override fun move(destination: FtpFile) = file.renameTo(File(file.parent, destination.name))
    override fun mkdir() = file.mkdir()
    override fun listFiles(): List<FtpFile> = file.listFiles()?.map { LocalFtpFile(rootPath, it) }?.toList() ?: emptyList()
    override fun createOutputStream(offset: Long) = file.outputStream()
    override fun createInputStream(offset: Long) = file.inputStream().also { if (offset > 0) it.skip(offset) }
}

class RemoteFtpFile(
    private val client: FTPClient,
    private val remoteRoot: String,
    private val remotePath: String,
    private val cached: org.apache.commons.net.ftp.FTPFile?,
) : FtpFile {
    private var ftpFile: org.apache.commons.net.ftp.FTPFile? = cached
    private fun resolve(): org.apache.commons.net.ftp.FTPFile {
        if (ftpFile == null) {
            ftpFile = try {
                val files = client.listFiles(remotePath)
                if (files.isNotEmpty() && files[0].name.isNotEmpty()) files[0]
                else org.apache.commons.net.ftp.FTPFile()
            } catch (_: Exception) { org.apache.commons.net.ftp.FTPFile() }
        }
        return ftpFile!!
    }
    override fun getAbsolutePath() = remotePath.removePrefix(remoteRoot).ifEmpty { "/" }
    override fun getName() = remotePath.substringAfterLast("/").ifEmpty { "/" }
    override fun isHidden() = false
    override fun isDirectory() = resolve().isDirectory
    override fun isFile() = resolve().isFile
    override fun doesExist() = try { client.listFiles(remotePath).let { it.isNotEmpty() && it[0].name.isNotEmpty() } } catch (_: Exception) { false }
    override fun getSize() = resolve().size
    override fun getLastModified() = resolve().timestamp?.timeInMillis ?: 0L
    override fun setLastModified(time: Long) = false
    override fun isReadable() = true
    override fun isWritable() = true
    override fun isRemovable() = true
    override fun getOwnerName() = "fishbook"
    override fun getGroupName() = "fishbook"
    override fun getLinkCount() = resolve().hardLinkCount
    override fun getPhysicalFile() = this
    override fun delete() = try { if (isDirectory) client.removeDirectory(remotePath) else client.deleteFile(remotePath) } catch (_: Exception) { false }
    override fun move(destination: FtpFile) = try { client.rename(remotePath, destination.absolutePath) } catch (_: Exception) { false }
    override fun mkdir() = try { client.makeDirectory(remotePath) } catch (_: Exception) { false }
    override fun listFiles(): List<FtpFile> = try {
        client.listFiles(remotePath).filter { it.name != "." && it.name != ".." }
            .map { RemoteFtpFile(client, remoteRoot, "${remotePath}/${it.name}".replace("//", "/"), it) }
    } catch (_: Exception) { emptyList() }
    override fun createOutputStream(offset: Long): OutputStream {
        val s = if (offset > 0) client.appendFileStream(remotePath) else client.storeFileStream(remotePath)
        return object : FilterOutputStream(s) { override fun close() { super.close(); client.completePendingCommand() } }
    }
    override fun createInputStream(offset: Long): InputStream {
        if (offset > 0) client.setRestartOffset(offset)
        val s = client.retrieveFileStream(remotePath)
        return object : FilterInputStream(s) { override fun close() { super.close(); client.completePendingCommand() } }
    }
}
