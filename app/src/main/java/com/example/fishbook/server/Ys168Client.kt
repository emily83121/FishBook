package com.example.fishbook.server

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection

data class Ys168Session(val dlmc: String, val jwt: String, val baseUrl: String, val ip1: String, val ym: String)
data class Ys168Menu(val bh: Int, val name: String, val kqfs: Int, val kqmm: String)
data class Ys168File(val bh: Int, val name: String, val size: Long, val date: String, val fwq: String, val pz: String, val zml: String = "")

class Ys168Client(private val dlmc: String, private val password: String, private val context: android.content.Context) {

    private var session: Ys168Session? = null
    private var cookie = ""

    fun login(): Ys168Session {
        val base = "https://$dlmc.ysepan.com"
        var page = httpGet(base)
        val token = Regex("'RequestVerificationToken'\\s*:\\s*'([^']+)'").find(page)
            ?.groupValues?.getOrNull(1) ?: throw RuntimeException("Token not found")

        val loginResp = httpPost("$base/?handler=VerifyAdminPassword",
            """{"password":"${esc(password)}","dlmc":"${esc(dlmc)}"}""", token)
        if (!loginResp.contains("\"success\":true")) throw RuntimeException("Login failed")

        page = httpGet(base)
        val htxxStr = if (page.length < 500) throw RuntimeException("Page too small: ${page.length}")
        else {
            val idx = page.indexOf("window.htxx=")
            if (idx >= 0) {
                val s = idx + "window.htxx=".length
                val e = page.indexOf("};", s)
                if (e > s) page.substring(s, e + 1) else null
            } else null
        } ?: run {
            // Try regex fallback
            val m = try { Regex("window\\.htxx\\s*=\\s*\\{").find(page) } catch (_: Exception) { null }
            if (m != null) {
                val s = m.range.first + m.value.length - 1
                val e = page.indexOf("};", s)
                if (e > s) page.substring(s, e + 1) else null
            } else null
        } ?: throw RuntimeException("htxx not found. Page: ${page.take(500)}")

        val htxx = JSONObject(htxxStr)
        val csData = htxx.optString("cs", "").let { if (it.isNotEmpty()) decryptCs(it) else JSONObject() }
        val apiUrl = htxx.optString("qqdz", "https://c6.ysepan.com/api").trimEnd('/')
        val ym = htxx.optString("ym", "ysepan.com")
        val ip1 = csData.optString("ip1", "")
        val jwt = Regex("jwttk_$dlmc=([^;]+)").find(cookie)?.groupValues?.getOrNull(1) ?: ""

        return Ys168Session(dlmc, jwt, apiUrl, ip1, ym).also { session = it }
    }

    private fun ensureSession() = session ?: login()

    fun listMenus(): List<Ys168Menu> {
        val s = ensureSession()
        val data = apiPost(s, "ml/mldq", "{}")
        val arr = data.optJSONArray("lb") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val m = arr.optJSONObject(i) ?: return@mapNotNull null
            Ys168Menu(m.optInt("bh"), m.optString("bt"), m.optInt("kqfs"), m.optString("kqmm"))
        }
    }

    fun listFiles(mlbh: Int, kqmm: String = ""): List<Ys168File> {
        val s = ensureSession()
        val effectiveIp1 = s.ip1.ifEmpty {
            try {
                val wifi = context.getSystemService(android.content.Context.WIFI_SERVICE) as? android.net.wifi.WifiManager
                val info = wifi?.connectionInfo
                if (info != null) {
                    val ip = info.ipAddress
                    "${ip and 0xFF}.${ip shr 8 and 0xFF}.${ip shr 16 and 0xFF}.${ip shr 24 and 0xFF}"
                } else ""
            } catch (_: Exception) { "" }
        }
        val data = apiPost(s, "wj/wjdq", """{"mlbh":$mlbh,"kqmm":"${esc(kqmm)}","wjbh":0,"ip1":"$effectiveIp1"}""")
        val arr = data.optJSONArray("lb") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val f = arr.optJSONObject(i) ?: return@mapNotNull null
            Ys168File(f.optInt("bh"), f.optString("wjm"), f.optLong("dx"), f.optString("sj"), f.optString("fwq"), f.optString("pz"), f.optString("zml", ""))
        }
    }

    fun downloadBytes(mlbh: Int, file: Ys168File): ByteArray {
        val s = ensureSession()
        val menus = listMenus()
        val menu = menus.find { it.bh == mlbh } ?: throw RuntimeException("Menu not found")
        // Build JSON without ip1 if empty (some accounts don't require it)
        val body = if (s.ip1.isNotEmpty()) {
            """{"mlbh":$mlbh,"kqmm":"${esc(menu.kqmm)}","wjbh":0,"ip1":"${s.ip1}"}"""
        } else {
            """{"mlbh":$mlbh,"kqmm":"${esc(menu.kqmm)}","wjbh":0}"""
        }
        android.util.Log.i("YS168-DBG", "wj/wjdq body=$body")
        val data = apiPost(s, "wj/wjdq", body)
        val xzpz = data.optJSONObject("ml")?.optString("xzpz", "") ?: ""
        val baseDl = when (file.fwq.lowercase()) {
            "x" -> "https://y.ys168.com:8100/"
            "y" -> "https://ys-y.${s.ym}/"
            else -> "https://ys-${file.fwq}.${s.ym}/"
        }
        return httpGetBytes("${baseDl}wap/${s.dlmc}/$xzpz/${file.pz}/${URLEncoder.encode(file.name, "UTF-8")}")
    }

    fun apiPostDel(mlbh: Int, kqmm: String, wjs: String, xwjs: String) {
        val s = ensureSession()
        apiPost(s, "wj/delwj", """{"mlbh":$mlbh,"kqmm":"${esc(kqmm)}","wjs":"${esc(wjs)}","xwjs":"${esc(xwjs)}","links":"","zmls":""}""")
    }

    fun renameFile(mlbh: Int, fileBh: Int, newName: String, kqmm: String = "", zml: String = "") {
        val s = ensureSession()
        apiPost(s, "wj/xgwj", """{"lx":"w","ymlbh":$mlbh,"xmlbh":$mlbh,"wjbh":$fileBh,"wjm":"${esc(newName)}","bt":"${esc(newName)}","zml":"${esc(zml)}","pdgk":1,"kqmm":"${esc(kqmm)}"}""")
    }

    fun renameMenu(mlbh: Int, newName: String) {
        val s = ensureSession()
        apiPost(s, "ml/xgml", """{"mlbh":$mlbh,"mlmc":"${esc(newName)}","ms":"","fxjb":2,"kqfs":0,"kqmm":"","ckmm":"","pz":""}""")
    }

    fun deleteMenu(mlbh: Int) {
        val s = ensureSession()
        apiPost(s, "ml/delml", """{"mlbh":$mlbh}""")
    }

    fun uploadFile(mlbh: Int, filename: String, data: ByteArray, zml: String = ""): Boolean {
        val s = ensureSession()
        val menus = listMenus(); val menu = menus.find { it.bh == mlbh } ?: return false
        val kqmm = if (menu.kqfs != 0) menu.kqmm else ""
        val hq = apiPost(s, "ml/hqpz", """{"mlbh":$mlbh,"kqmm":"${esc(kqmm)}","lx":"sc","ymzd":0,"fmax":30}""")
        val scpz = hq.optJSONObject("ml")?.optString("scpz", "") ?: return false
        val scdz = hq.optJSONObject("kj")?.optString("scdz", "") ?: return false

        val chunkSize = 2 * 1024 * 1024
        val chunks = (data.size + chunkSize - 1) / chunkSize
        var gid = ""
        val encName = android.util.Base64.encodeToString(filename.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)
        val boundary = "----${System.currentTimeMillis()}"

        for (ci in 0 until chunks) {
            val start = ci * chunkSize; val end = minOf(start + chunkSize, data.size)
            val chunkData = data.copyOfRange(start, end)
            val sb = StringBuilder()

            if (ci == 0) {
                sb.append("--$boundary\r\nContent-Disposition: form-data; name=\"dlmc\"\r\n\r\n${s.dlmc}\r\n")
                sb.append("--$boundary\r\nContent-Disposition: form-data; name=\"scpz\"\r\n\r\n$scpz\r\n")
                sb.append("--$boundary\r\nContent-Disposition: form-data; name=\"zmlmc\"\r\n\r\n$zml\r\n")
                sb.append("--$boundary\r\nContent-Disposition: form-data; name=\"jsq\"\r\n\r\n0\r\n")
                sb.append("--$boundary\r\nContent-Disposition: form-data; name=\"pdgk\"\r\n\r\n1\r\n")
                sb.append("--$boundary\r\nContent-Disposition: form-data; name=\"bz\"\r\n\r\n\r\n")
                sb.append("--$boundary\r\nContent-Disposition: form-data; name=\"fsize\"\r\n\r\n${data.size}\r\n")
                sb.append("--$boundary\r\nContent-Disposition: form-data; name=\"isbm\"\r\n\r\n1\r\n")
            }
            sb.append("--$boundary\r\nContent-Disposition: form-data; name=\"gid\"\r\n\r\n$gid\r\n")
            sb.append("--$boundary\r\nContent-Disposition: form-data; name=\"chunkIndex\"\r\n\r\n$ci\r\n")
            sb.append("--$boundary\r\nContent-Disposition: form-data; name=\"totalfps\"\r\n\r\n$chunks\r\n")
            sb.append("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"$encName\"\r\nContent-Type: application/octet-stream\r\n\r\n")
            val closing = if (ci < chunks - 1) "\r\n" else "\r\n--$boundary--\r\n"
            val body = sb.toString().toByteArray(Charsets.UTF_8) + chunkData + closing.toByteArray(Charsets.UTF_8)

            val c = URL(scdz).openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            c.setRequestProperty("User-Agent", "Mozilla/5.0")
            if (cookie.isNotEmpty()) c.setRequestProperty("Cookie", cookie)
            c.connectTimeout = 60000; c.doOutput = true
            c.outputStream.use { it.write(body) }
            val resp = c.inputStream.bufferedReader().readText()
            if (ci == 0) {
                try { gid = JSONObject(resp).optString("gid", "") } catch (_: Exception) {}
            }
        }
        return true
    }

    private fun getCsData(): JSONObject {
        return try {
            val p = httpGet("https://${dlmc}.ysepan.com/")
            val idx = p.indexOf("window.htxx=")
            if (idx < 0) return JSONObject()
            val s = idx + "window.htxx=".length; val e = p.indexOf("};", s)
            if (e < 0) return JSONObject()
            val csB64 = JSONObject(p.substring(s, e + 1)).optString("cs", "")
            if (csB64.isNotEmpty()) decryptCs(csB64) else JSONObject()
        } catch (_: Exception) { JSONObject() }
    }

    private fun conn(url: String): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 30000
        if (cookie.isNotEmpty()) c.setRequestProperty("Cookie", cookie)
        return c
    }

    private fun saveCookie(c: HttpURLConnection) {
        c.headerFields?.forEach { (k, vals) ->
            if (k != null && k.equals("Set-Cookie", true)) vals.forEach { raw ->
                val parts = raw.split(";")[0].split("=", limit = 2)
                if (parts.size == 2) {
                    val key = parts[0].trim()
                    val value = parts[1].trim()
                    // Remove old cookie with same key to prevent stale session
                    cookie = cookie.split(";").filter { !it.trim().startsWith("$key=") }.joinToString("; ")
                    // Add new cookie
                    val entry = "$key=$value"
                    cookie = if (cookie.isEmpty()) entry else "$cookie; $entry"
                }
            }
        }
    }

    private fun read(c: HttpURLConnection): String = try {
        BufferedReader(InputStreamReader(c.inputStream, "UTF-8")).readText()
    } catch (_: Exception) { BufferedReader(InputStreamReader(c.errorStream, "UTF-8")).readText() }

    private fun httpGet(url: String): String {
        val c = conn(url); c.setRequestProperty("User-Agent", "Mozilla/5.0"); val r = read(c); saveCookie(c); return r
    }

    private fun httpGetBytes(url: String): ByteArray {
        val c = conn(url); c.connectTimeout = 30000; c.setRequestProperty("User-Agent", "Mozilla/5.0"); return c.inputStream.readBytes()
    }

    private fun httpPost(url: String, json: String, token: String? = null): String {
        val c = conn(url).apply {
            requestMethod = "POST"
            setRequestProperty("User-Agent", "Mozilla/5.0")
            setRequestProperty("Content-Type", "application/json")
            if (token != null) setRequestProperty("RequestVerificationToken", token)
            doOutput = true
        }
        OutputStreamWriter(c.outputStream, "UTF-8").use { it.write(json) }
        val r = read(c); saveCookie(c); return r
    }

    private fun apiPost(s: Ys168Session, path: String, json: String): JSONObject {
        val url = "${s.baseUrl}/${path.trimStart('/')}"
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 30000
        // Copy python-requests default headers
        c.setRequestProperty("Content-Type", "application/json")
        c.setRequestProperty("Authorization", "Bearer ${s.jwt}")
        c.setRequestProperty("Accept", "*/*")
        c.setRequestProperty("Accept-Encoding", "gzip, deflate")
        c.setRequestProperty("User-Agent", "python-requests/2.28.0")
        c.setRequestProperty("Connection", "keep-alive")
        if (cookie.isNotEmpty()) c.setRequestProperty("Cookie", cookie)
        c.requestMethod = "POST"; c.doOutput = true
        OutputStreamWriter(c.outputStream, "UTF-8").use { it.write(json) }
        val resp = try {
            val reader = BufferedReader(InputStreamReader(c.inputStream, "UTF-8"))
            reader.readText()
        } catch (_: Exception) {
            BufferedReader(InputStreamReader(c.errorStream, "UTF-8")).readText()
        }
        if (c.responseCode == 401) throw RuntimeException("Session expired")
        if (c.responseCode != 200) throw RuntimeException("API error: ${c.responseCode}: ${resp.take(200)}")
        saveCookie(c)
        return JSONObject(resp)
    }

    private fun esc(s: String) = s.replace("\\", "\\\\").replace("\"", "\\\"")

    private fun decryptCs(b64: String): JSONObject {
        val key = "ys2026_simple_key"
        val raw = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
        val r = ByteArray(raw.size)
        for (i in raw.indices) r[i] = (raw[i].toInt() xor key[i % key.length].code).toByte()
        return JSONObject(String(r, Charsets.UTF_8))
    }
}
