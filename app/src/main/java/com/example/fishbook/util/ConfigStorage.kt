package com.example.fishbook.util

import android.content.Context
import com.example.fishbook.model.MountConfig
import com.example.fishbook.model.MountPoint
import com.example.fishbook.model.MountType
import org.json.JSONArray
import org.json.JSONObject

class ConfigStorage(context: Context) {

    private val prefs = context.getSharedPreferences("fishbook_config", Context.MODE_PRIVATE)

    fun loadMounts(): List<MountPoint> {
        val json = prefs.getString("mounts", "[]") ?: "[]"
        val arr = JSONArray(json)
        return (0 until arr.length()).mapNotNull { i -> parseMount(arr.getJSONObject(i)) }
    }

    fun saveMounts(mounts: List<MountPoint>) {
        val arr = JSONArray()
        mounts.forEach { arr.put(toJson(it)) }
        prefs.edit().putString("mounts", arr.toString()).apply()
    }

    fun loadFtpHistory(): FtpHistory {
        val json = prefs.getString("ftp_history", "{}") ?: "{}"
        val obj = JSONObject(json)
        return FtpHistory(
            host = obj.optString("host", ""),
            port = obj.optString("port", "21"),
            username = obj.optString("username", "anonymous"),
            remoteDir = obj.optString("remoteDir", "/"),
        )
    }

    fun saveFtpHistory(history: FtpHistory) {
        val obj = JSONObject()
        obj.put("host", history.host)
        obj.put("port", history.port)
        obj.put("username", history.username)
        obj.put("remoteDir", history.remoteDir)
        prefs.edit().putString("ftp_history", obj.toString()).apply()
    }

    private fun toJson(m: MountPoint): JSONObject {
        val obj = JSONObject()
        obj.put("id", m.id)
        obj.put("name", m.name)
        obj.put("mountPath", m.mountPath)
        obj.put("type", m.type.name)
        when (val c = m.config) {
            is MountConfig.LocalFolder -> {
                obj.put("configType", "LOCAL")
                obj.put("path", c.path)
                if (c.uri.isNotEmpty()) obj.put("uri", c.uri)
            }
            is MountConfig.RemoteFtp -> {
                obj.put("configType", "REMOTE")
                obj.put("host", c.host)
                obj.put("port", c.port)
                obj.put("username", c.username)
                obj.put("password", c.password)
                obj.put("remoteDir", c.remoteDir)
            }
            is MountConfig.Ys168 -> {
                obj.put("configType", "YS168")
                obj.put("dlmc", c.dlmc)
                obj.put("ysPassword", c.password)
                obj.put("remoteDir", c.remoteDir)
            }
        }
        return obj
    }

    private fun parseMount(obj: JSONObject): MountPoint? {
        val type = try { MountType.valueOf(obj.getString("type")) } catch (_: Exception) { return null }
        val config = when (obj.optString("configType")) {
            "LOCAL" -> MountConfig.LocalFolder(path = obj.optString("path", ""), uri = obj.optString("uri", ""))
                    "REMOTE" -> MountConfig.RemoteFtp(
                        host = obj.optString("host", ""),
                        port = obj.optInt("port", 21),
                        username = obj.optString("username", ""),
                        password = obj.optString("password", ""),
                        remoteDir = obj.optString("remoteDir", "/"),
                    )
            "YS168" -> MountConfig.Ys168(
                        dlmc = obj.optString("dlmc", ""),
                        password = obj.optString("ysPassword", ""),
                        remoteDir = obj.optString("remoteDir", "/"),
                    )
                    else -> MountConfig.LocalFolder(path = "")
        }
        return MountPoint(
            id = obj.optString("id", ""),
            name = obj.optString("name", ""),
            mountPath = obj.optString("mountPath", ""),
            type = type,
            config = config,
        )
    }
}

data class FtpHistory(
    val host: String = "",
    val port: String = "21",
    val username: String = "anonymous",
    val remoteDir: String = "/",
)
