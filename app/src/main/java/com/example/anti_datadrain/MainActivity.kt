package com.example.anti_datadrain

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import com.example.anti_datadrain.net.CellularNetworkMonitor
import com.example.anti_datadrain.ui.SetupScreen
import com.example.anti_datadrain.ui.theme.EVATISTheme

class MainActivity : FragmentActivity() {
    private lateinit var cellularNetworkMonitor: CellularNetworkMonitor

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        cellularNetworkMonitor = CellularNetworkMonitor(applicationContext)
        cellularNetworkMonitor.startMonitoring()

        setContent {
            EVATISTheme {
                SetupScreen()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            cellularNetworkMonitor.stopMonitoring()
        } catch (_: Throwable) {
        }
    }
}
