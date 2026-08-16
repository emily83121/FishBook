package com.example.fishbook

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.fishbook.server.FtpServerManager
import com.example.fishbook.ui.screen.HomeScreen
import com.example.fishbook.ui.theme.FishBookTheme

class MainActivity : ComponentActivity() {

    private lateinit var serverManager: FtpServerManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        serverManager = FtpServerManager(applicationContext)
        enableEdgeToEdge()
        setContent {
            FishBookTheme {
                HomeScreen(serverManager)
            }
        }
    }

    override fun onDestroy() {
        serverManager.stop()
        super.onDestroy()
    }
}
