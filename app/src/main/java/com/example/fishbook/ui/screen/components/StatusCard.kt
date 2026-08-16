package com.example.fishbook.ui.screen.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.fishbook.server.ServerInfo
import com.example.fishbook.server.ServerState
import com.example.fishbook.ui.theme.GreenSuccess
import com.example.fishbook.ui.theme.OceanBlue
import com.example.fishbook.ui.theme.RedError

@Composable
fun StatusCard(
    state: ServerState, info: ServerInfo?,
    lastError: String?, port: String, onPortChange: (String) -> Unit,
    serverRunning: Boolean, canStart: Boolean,
    onStart: () -> Unit, onStop: () -> Unit,
) {
    var showPortConfig by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        colors = CardDefaults.cardColors(
            containerColor = when (state) {
                ServerState.RUNNING -> GreenSuccess.copy(alpha = 0.08f)
                ServerState.ERROR -> RedError.copy(alpha = 0.08f)
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
        ),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Status indicator dot
                Box(
                    modifier = Modifier.size(10.dp).clip(CircleShape)
                        .background(when (state) {
                            ServerState.RUNNING -> GreenSuccess
                            ServerState.ERROR -> RedError
                            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                        })
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    when (state) {
                        ServerState.STOPPED -> "已停止"
                        ServerState.STARTING -> "启动中..."
                        ServerState.RUNNING -> "运行中"
                        ServerState.ERROR -> "错误"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = when (state) {
                        ServerState.RUNNING -> GreenSuccess
                        ServerState.ERROR -> RedError
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )

                // Address display when running
                if (state == ServerState.RUNNING && info != null) {
                    Spacer(Modifier.width(12.dp))
                    Text("ftp://${info.address}:${info.port}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }

                Spacer(Modifier.weight(1f))

                // Port config toggle (only when not running)
                if (state != ServerState.RUNNING) {
                    IconButton(
                        onClick = { showPortConfig = !showPortConfig },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = "端口设置",
                            modifier = Modifier.size(18.dp),
                            tint = if (showPortConfig) OceanBlue else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        )
                    }
                }

                // Start/Stop button
                if (serverRunning) {
                    Button(onClick = onStop, shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RedError, contentColor = Color.White),
                        modifier = Modifier.height(34.dp)) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("停止", fontSize = 13.sp)
                    }
                } else {
                    Button(onClick = onStart, enabled = canStart, shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = OceanBlue, contentColor = Color.White,
                            disabledContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
                        modifier = Modifier.height(34.dp)) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("启动", fontSize = 13.sp)
                    }
                }
            }

            // Port config (collapsible)
            if (showPortConfig && state != ServerState.RUNNING) {
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("服务器端口", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(value = port, onValueChange = onPortChange,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.width(90.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                        ),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                }
            }

            // Error message
            if (state == ServerState.ERROR && lastError != null) {
                Spacer(Modifier.height(6.dp))
                Text(lastError, style = MaterialTheme.typography.bodySmall, color = RedError,
                    modifier = Modifier.padding(start = 2.dp))
            }
        }
    }
}

@Composable
private fun IconButton(onClick: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) {
    androidx.compose.material3.IconButton(onClick = onClick, modifier = modifier) { content() }
}
