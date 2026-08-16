package com.example.fishbook.ui.screen.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.fishbook.model.MountConfig
import com.example.fishbook.model.MountPoint
import com.example.fishbook.ui.theme.OceanBlue
import com.example.fishbook.ui.theme.OceanTeal
import com.example.fishbook.ui.theme.RedError

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ConnectionPanel(
    remoteMounts: List<MountPoint>,
    ysMounts: List<MountPoint>,
    showManual: Boolean,
    connecting: Boolean,
    host: String, port: String, username: String, password: String, remoteDir: String, errorMsg: String,
    onHostChange: (String) -> Unit, onPortChange: (String) -> Unit,
    onUsernameChange: (String) -> Unit, onPasswordChange: (String) -> Unit,
    onDirChange: (String) -> Unit,
    onShowManual: (Boolean) -> Unit,
    onConnect: (host: String, port: Int, username: String, password: String, dir: String) -> Unit,
    onConnectYs: (dlmc: String, password: String) -> Unit,
) {
    Column {
        if (remoteMounts.isNotEmpty()) {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text("挂载的 FTP 服务器", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    remoteMounts.forEach { m ->
                        val cfg = m.config as? MountConfig.RemoteFtp ?: return@forEach
                        MountItem(m.name, "${cfg.host}:${cfg.port}", connecting,
                            onClick = { onConnect(cfg.host, cfg.port, cfg.username, cfg.password, cfg.remoteDir) })
                        if (m != remoteMounts.last()) HorizontalDivider()
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        if (ysMounts.isNotEmpty()) {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text("永硕E盘", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    ysMounts.forEach { m ->
                        val cfg = m.config as? MountConfig.Ys168 ?: return@forEach
                        MountItem(m.name, "ys168: ${cfg.dlmc}", connecting, onClick = { onConnectYs(cfg.dlmc, cfg.password) })
                        if (m != ysMounts.last()) HorizontalDivider()
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        if (!showManual) {
            TextButton(onClick = { onShowManual(true) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("手动输入服务器", color = OceanBlue, fontSize = 13.sp)
            }
        }

        if (showManual) {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Cloud, null, tint = OceanBlue, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp)); Text("手动连接", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedTextField(value = host, onValueChange = onHostChange, label = { Text("服务器") }, singleLine = true,
                        shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth(), colors = o())
                    Row(Modifier.fillMaxWidth()) {
                        OutlinedTextField(value = port, onValueChange = onPortChange, label = { Text("端口") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true,
                            shape = RoundedCornerShape(10.dp), modifier = Modifier.width(90.dp), colors = o())
                        Spacer(Modifier.width(8.dp))
                        OutlinedTextField(value = remoteDir, onValueChange = onDirChange, label = { Text("初始目录") },
                            singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f), colors = o())
                    }
                    Row(Modifier.fillMaxWidth()) {
                        OutlinedTextField(value = username, onValueChange = onUsernameChange, label = { Text("用户") },
                            singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f), colors = o())
                        Spacer(Modifier.width(8.dp))
                        OutlinedTextField(value = password, onValueChange = onPasswordChange, label = { Text("密码") },
                            singleLine = true, visualTransformation = PasswordVisualTransformation(),
                            shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f), colors = o())
                    }
                    if (errorMsg.isNotEmpty()) Text(errorMsg, color = RedError, style = MaterialTheme.typography.bodySmall)

                    val parsedPort = host.substringAfterLast(":").substringBefore("/").toIntOrNull()
                    val finalHost = host.removePrefix("ftp://").removePrefix("ftps://").substringBefore(":").substringBefore("/").trim()
                    Button(onClick = {
                        onConnect(finalHost, parsedPort ?: port.toIntOrNull() ?: 21, username, password, remoteDir)
                    }, enabled = host.isNotBlank() && !connecting,
                        modifier = Modifier.fillMaxWidth().height(40.dp), shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = OceanBlue,
                            disabledContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
                    ) { Text(if (connecting) "连接中..." else "连接") }
                }
            }
        }
        if (connecting && remoteMounts.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MountItem(name: String, subtitle: String, connecting: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = {})
        .padding(vertical = 10.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).padding(6.dp)) { Icon(Icons.Default.Cloud, null, tint = OceanTeal) }
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (connecting) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
    }
}

@Composable
private fun o() = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
