package com.example.fishbook.model

import java.util.UUID

enum class MountType { LOCAL_FOLDER, REMOTE_FTP, YS168 }

data class MountPoint(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String,
    val mountPath: String,
    val type: MountType,
    val config: MountConfig,
)

sealed class MountConfig {
    data class LocalFolder(val path: String = "", val uri: String = "") : MountConfig()
    data class RemoteFtp(
        val host: String,
        val port: Int,
        val username: String,
        val password: String,
        val remoteDir: String,
    ) : MountConfig()
    data class Ys168(
        val dlmc: String,
        val password: String,
        val remoteDir: String = "/",
    ) : MountConfig()
}

data class ServerConfig(
    val port: Int = 2121,
)
