package com.example.anti_datadrain.ui

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.anti_datadrain.service.CarrierNotificationService
import com.example.anti_datadrain.service.DataKillSwitchService

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen() {
    val context = LocalContext.current
    val isInspection = androidx.compose.ui.platform.LocalInspectionMode.current

    var isVpnGranted by remember { mutableStateOf(if (isInspection) true else checkVpnPermission(context)) }
    var isNotificationListenerGranted by remember { mutableStateOf(if (isInspection) true else checkNotificationListenerPermission(context)) }
    var isPostNotificationsGranted by remember { mutableStateOf(if (isInspection) true else checkNotificationPermission(context)) }
    var isKillSwitchActive by remember { mutableStateOf(if (isInspection) false else DataKillSwitchService.isActive) }
    var lastDetectedAlert by remember { mutableStateOf<String?>(null) }

    // Re-check permissions when returning to app
    LaunchedEffect(Unit) {
        isVpnGranted = checkVpnPermission(context)
        isNotificationListenerGranted = checkNotificationListenerPermission(context)
        isPostNotificationsGranted = checkNotificationPermission(context)
        isKillSwitchActive = DataKillSwitchService.isActive
    }

    // Register receiver for kill switch status & notification alerts
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    DataKillSwitchService.ACTION_STATUS_CHANGED -> {
                        isKillSwitchActive = intent.getBooleanExtra(DataKillSwitchService.EXTRA_IS_ACTIVE, false)
                    }
                    CarrierNotificationService.ACTION_CARRIER_WARNING_DETECTED -> {
                        val keyword = intent.getStringExtra(CarrierNotificationService.EXTRA_MATCHED_KEYWORD) ?: "depletion"
                        val content = intent.getStringExtra(CarrierNotificationService.EXTRA_CONTENT) ?: ""
                        lastDetectedAlert = "Triggered by keyword '$keyword': \"$content\""
                        isKillSwitchActive = true
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(DataKillSwitchService.ACTION_STATUS_CHANGED)
            addAction(CarrierNotificationService.ACTION_CARRIER_WARNING_DETECTED)
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        onDispose {
            context.unregisterReceiver(receiver)
        }
    }

    // Permission launchers
    val vpnLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        isVpnGranted = checkVpnPermission(context)
    }

    val notificationSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        isNotificationListenerGranted = checkNotificationListenerPermission(context)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        isPostNotificationsGranted = checkNotificationPermission(context)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "EVATIS Data Guard Setup",
                        fontWeight = FontWeight.Bold,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header Description
            Text(
                text = "Configure permissions and test the automated Local VPN Kill-Switch system to protect your cellular balance from out-of-bundle charges.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Section 1: System Permissions Status
            Text(
                text = "Required Setup Permissions",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )

            // VPN Service Permission Card
            PermissionCard(
                title = "Local VPN Circuit Breaker",
                description = "Required to intercept and drop cellular data traffic when package limit is reached.",
                isGranted = isVpnGranted,
                onGrantClick = {
                    val intent = VpnService.prepare(context)
                    if (intent != null) {
                        vpnLauncher.launch(intent)
                    } else {
                        isVpnGranted = true
                    }
                },
            )

            // Notification Listener Permission Card
            PermissionCard(
                title = "Notification Listener",
                description = "Required to read incoming carrier SMS warning notifications (e.g. 75% or 100% depleted).",
                isGranted = isNotificationListenerGranted,
                onGrantClick = {
                    notificationSettingsLauncher.launch(
                        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                    )
                },
            )

            // SMS & Post Notification Permissions
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                PermissionCard(
                    title = "System Notifications & SMS",
                    description = "Required for system alerts and reading carrier warnings directly.",
                    isGranted = isPostNotificationsGranted,
                    onGrantClick = {
                        notificationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.POST_NOTIFICATIONS,
                                Manifest.permission.RECEIVE_SMS,
                            ),
                        )
                    },
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Section 2: Kill-Switch Live Status & Control
            Text(
                text = "Kill-Switch Live Control",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (isKillSwitchActive) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isKillSwitchActive) "KILL-SWITCH ACTIVE" else "KILL-SWITCH INACTIVE",
                                fontWeight = FontWeight.Bold,
                                color = if (isKillSwitchActive) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            Text(
                                text = if (isKillSwitchActive) {
                                    "Cellular data traffic is currently blocked."
                                } else {
                                    "Mobile data is unblocked."
                                },
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Switch(
                            checked = isKillSwitchActive,
                            onCheckedChange = { active ->
                                if (active) {
                                    if (!isVpnGranted) {
                                        val intent = VpnService.prepare(context)
                                        if (intent != null) {
                                            vpnLauncher.launch(intent)
                                            return@Switch
                                        }
                                    }
                                    DataKillSwitchService.startKillSwitch(context)
                                } else {
                                    DataKillSwitchService.stopKillSwitch(context)
                                }
                            },
                        )
                    }
                }
            }

            // Section 3: Simulation & Testing
            Text(
                text = "Carrier SMS Simulation Test",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Simulate an incoming carrier warning notification to test automatic kill-switch triggering:",
                        style = MaterialTheme.typography.bodySmall,
                    )

                    Button(
                        onClick = {
                            simulateCarrierNotification(context)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                        ),
                    ) {
                        Text(text = "Simulate Carrier '75% Data Depleted' SMS")
                    }

                    AnimatedVisibility(visible = lastDetectedAlert != null) {
                        Text(
                            text = lastDetectedAlert ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PermissionCard(
    title: String,
    description: String,
    isGranted: Boolean,
    onGrantClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isGranted) "✓ Granted" else "Action Required",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isGranted) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (!isGranted) {
                Button(
                    onClick = onGrantClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                    ),
                ) {
                    Text("Grant", fontSize = 12.sp)
                }
            } else {
                OutlinedButton(
                    onClick = onGrantClick,
                    enabled = true,
                ) {
                    Text("Re-check", fontSize = 12.sp)
                }
            }
        }
    }
}

private fun checkVpnPermission(context: Context): Boolean {
    return try {
        VpnService.prepare(context) == null
    } catch (e: Throwable) {
        false
    }
}

private fun checkNotificationListenerPermission(context: Context): Boolean {
    return try {
        val enabledListeners = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners",
        ) ?: ""
        enabledListeners.contains(context.packageName)
    } catch (e: Throwable) {
        false
    }
}

private fun checkNotificationPermission(context: Context): Boolean {
    return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
}

private fun simulateCarrierNotification(context: Context) {
    val testIntent = Intent(CarrierNotificationService.ACTION_CARRIER_WARNING_DETECTED).apply {
        setPackage(context.packageName)
        putExtra(CarrierNotificationService.EXTRA_PACKAGE_NAME, "com.android.mms")
        putExtra(CarrierNotificationService.EXTRA_CONTENT, "Info: You have consumed 75% of your Decouverte mobile data bundle.")
        putExtra(CarrierNotificationService.EXTRA_MATCHED_KEYWORD, "75%")
        putExtra(CarrierNotificationService.EXTRA_TIMESTAMP, System.currentTimeMillis())
    }
    context.sendBroadcast(testIntent)
    DataKillSwitchService.startKillSwitch(context)
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true)
@Composable
fun SetupScreenPreview() {
    com.example.anti_datadrain.ui.theme.EVATISTheme {
        SetupScreen()
    }
}

