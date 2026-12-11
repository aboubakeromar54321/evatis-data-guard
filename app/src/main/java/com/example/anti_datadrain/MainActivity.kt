package com.example.anti_datadrain

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.anti_datadrain.ui.SetupScreen
import com.example.anti_datadrain.ui.theme.EVATISTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            EVATISTheme {
                SetupScreen()
            }
        }
    }
}
