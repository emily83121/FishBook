package com.example.fishbook.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.fishbook.ui.theme.OceanBlue
import com.example.fishbook.ui.theme.OceanTeal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

private val BgBlack = Color(0xFF1E1E2E)
private val TextGreen = Color(0xFF4AF626)
private val TextGray = Color(0xFF888888)
private val PromptColor = OceanTeal

@Composable
fun TerminalScreen(modifier: Modifier = Modifier) {
    var input by remember { mutableStateOf("") }
    val lines = remember { mutableStateListOf<String>() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    Column(modifier = modifier.background(BgBlack)) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(8.dp),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.PhoneAndroid, null, tint = OceanBlue, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Shell Terminal", color = TextGray, fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace)
                }
                Spacer(Modifier.height(4.dp))
            }
            items(lines.size) { i ->
                val line = lines[i]
                val isPrompt = line.startsWith("$ ")
                Text(line, color = if (isPrompt) PromptColor else TextGreen,
                    fontSize = 13.sp, fontFamily = FontFamily.Monospace,
                    modifier = Modifier.horizontalScroll(rememberScrollState()))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("$ ", color = PromptColor, fontSize = 14.sp, fontFamily = FontFamily.Monospace)
            Spacer(Modifier.width(4.dp))
            OutlinedTextField(
                value = input, onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                textStyle = TextStyle(color = TextGreen, fontSize = 14.sp, fontFamily = FontFamily.Monospace),
                placeholder = { Text("pm, am, dumpsys, input, logcat ...", color = TextGray, fontSize = 12.sp) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = OceanTeal, unfocusedBorderColor = TextGray,
                    cursorColor = TextGreen,
                ),
                shape = RoundedCornerShape(8.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    if (input.isNotBlank()) exec(input.trim(), lines, scope)
                    input = ""
                }),
            )
            Spacer(Modifier.width(6.dp))
            IconButton(
                onClick = {
                    if (input.isNotBlank()) {
                        exec(input.trim(), lines, scope)
                        input = ""
                    }
                },
                colors = IconButtonDefaults.iconButtonColors(containerColor = OceanTeal),
                modifier = Modifier.size(40.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, "send", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
    }
}

private fun exec(cmd: String, lines: MutableList<String>, scope: kotlinx.coroutines.CoroutineScope) {
    lines.add("$ $cmd")
    scope.launch {
        val output = withContext(Dispatchers.IO) { runShell(cmd) }
        if (output.isNotEmpty()) {
            output.split("\n").forEach { lines.add(it) }
        }
    }
}

private fun runShell(cmd: String): String {
    return try {
        val parts = if (cmd.startsWith("su")) {
            listOf("su", "-c") + cmd.removePrefix("su").trim().split(" ")
        } else {
            listOf("sh", "-c", cmd)
        }
        val pb = ProcessBuilder(parts)
        pb.redirectErrorStream(true)
        val proc = pb.start()
        val reader = BufferedReader(InputStreamReader(proc.inputStream, "UTF-8"))
        val out = reader.readText()
        proc.waitFor()
        out
    } catch (e: Exception) {
        "Error: ${e.message}"
    }
}
