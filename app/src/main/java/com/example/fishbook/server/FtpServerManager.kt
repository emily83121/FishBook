package com.example.fishbook.server

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import com.example.fishbook.model.MountPoint
import com.example.fishbook.util.ConfigStorage
import org.apache.ftpserver.FtpServer
import org.apache.ftpserver.FtpServerFactory
import org.apache.ftpserver.ftplet.Authentication
import org.apache.ftpserver.ftplet.AuthenticationFailedException
import org.apache.ftpserver.ftplet.User
import org.apache.ftpserver.ftplet.UserManager
import org.apache.ftpserver.listener.ListenerFactory
import org.apache.ftpserver.usermanager.UsernamePasswordAuthentication
import org.apache.ftpserver.usermanager.impl.BaseUser
import org.apache.ftpserver.usermanager.impl.ConcurrentLoginPermission
import org.apache.ftpserver.usermanager.impl.WritePermission

enum class ServerState { STOPPED, STARTING, RUNNING, ERROR }

data class ServerInfo(
    val port: Int,
    val address: String,
)

class FtpServerManager(private val appContext: Context) {

    private var server: FtpServer? = null
    var state: ServerState = ServerState.STOPPED
        private set
    var info: ServerInfo? = null
        private set
    var lastError: String? = null
        private set
    val mounts = mutableStateListOf<MountPoint>()
    val storage = ConfigStorage(appContext)

    init {
        mounts.addAll(storage.loadMounts())
        android.util.Log.i("FishBook-SRV", "Loaded ${mounts.size} mounts: ${mounts.map { "${it.name}@/${it.mountPath}" }}")
    }

    fun addMount(mount: MountPoint) {
        mounts.removeAll { it.mountPath == mount.mountPath }
        mounts.add(mount)
        storage.saveMounts(mounts.toList())
    }

    fun removeMount(id: String) {
        mounts.removeAll { it.id == id }
        storage.saveMounts(mounts.toList())
    }

    fun startServer(port: Int): Boolean {
        if (state == ServerState.RUNNING) stop()
        if (mounts.isEmpty()) {
            lastError = "没有挂载点，请先添加"
            state = ServerState.ERROR
            return false
        }

        try {
            state = ServerState.STARTING
            val serverFactory = FtpServerFactory()
            val listenerFactory = ListenerFactory()
            listenerFactory.port = port
            val dcc = org.apache.ftpserver.DataConnectionConfigurationFactory()
            dcc.setPassivePorts("60000-60009")
            dcc.setPassiveAddress(getLocalAddress())
            listenerFactory.setDataConnectionConfiguration(dcc.createDataConnectionConfiguration())
            serverFactory.addListener("default", listenerFactory.createListener())

            serverFactory.userManager = AnyUserManager()
            serverFactory.setFileSystem(CombinedFileSystemFactory(appContext, mounts.toList()))
            val cc = org.apache.ftpserver.ConnectionConfigFactory()
            cc.setMaxLogins(0)
            cc.setMaxAnonymousLogins(99999)  // 0 不代表无限制，需设大值
            cc.setMaxLoginFailures(0)
            cc.setLoginFailureDelay(0)
            cc.setMaxThreads(50)
            cc.setAnonymousLoginEnabled(true)
            serverFactory.setConnectionConfig(cc.createConnectionConfig())

            server = serverFactory.createServer()
            server?.start()

            state = ServerState.RUNNING
            info = ServerInfo(port = port, address = getLocalAddress())
            return true
        } catch (e: Exception) {
            state = ServerState.ERROR
            lastError = e.message ?: "Unknown error"
            return false
        }
    }

    fun stop() {
        try { server?.stop() } catch (_: Exception) {}
        server = null
        state = ServerState.STOPPED
        info = null
        lastError = null
    }

    private fun getLocalAddress(): String =
        com.example.fishbook.util.getLocalIpAddress(appContext)
}

private class AnyUserManager : UserManager {
    private val auths = listOf<org.apache.ftpserver.ftplet.Authority>(WritePermission(), ConcurrentLoginPermission(0, 0))

    override fun authenticate(authentication: Authentication): User {
        android.util.Log.i("FishBook-SRV", "AUTH: ${authentication.javaClass.simpleName}")
        val name = when (authentication) {
            is UsernamePasswordAuthentication -> {
                android.util.Log.i("FishBook-SRV", "USER/PASS: ${authentication.username}")
                authentication.username
            }
            is org.apache.ftpserver.usermanager.AnonymousAuthentication -> {
                android.util.Log.i("FishBook-SRV", "ANONYMOUS login")
                "anonymous"
            }
            else -> throw AuthenticationFailedException("Type: ${authentication.javaClass.name}")
        }
        return BaseUser().apply {
            this.name = name
            homeDirectory = "/"
            authorities = auths
        }
    }
    override fun getAdminName() = "admin"
    override fun isAdmin(login: String) = true
    override fun delete(name: String) {}
    override fun doesExist(name: String) = true
    override fun getUserByName(name: String): User? {
        android.util.Log.i("FishBook-SRV", "getUserByName: $name")
        val u = BaseUser().apply {
            this.name = name; this.homeDirectory = "/"
            authorities = auths
        }
        android.util.Log.i("FishBook-SRV", "  authorities=${u.authorities?.size} write=${u.authorities?.any { it is WritePermission }} concurrent=${u.authorities?.any { it is ConcurrentLoginPermission }}")
        return u
    }
    override fun getAllUserNames() = arrayOf("anonymous")
    override fun save(user: User) {}
}
