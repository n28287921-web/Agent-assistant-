package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.example.ai.configureAppCheck
import com.example.ui.AgentAppShell
import com.example.ui.theme.AgentTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI, ViewModel, or AI operation
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            AgentTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AgentAppShell()
                }
            }
        }
    }
}
