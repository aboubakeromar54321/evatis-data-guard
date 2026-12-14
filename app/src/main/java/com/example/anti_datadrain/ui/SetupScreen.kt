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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.anti_datadrain.data.DataUsagePreferences
import com.example.anti_datadrain.service.CarrierNotificationService
import com.example.anti_datadrain.service.DataKillSwitchService
import com.example.anti_datadrain.util.BatteryOptimizationHelper
import com.example.anti_datadrain.viewmodel.DataUsageViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(viewModel: DataUsageViewModel = remember { DataUsageViewModel() }) {
    val context = LocalContext.current
    val isInspection = androidx.compose.ui.platform.LocalInspectionMode.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isVpnGranted by remember { mutableStateOf(if (isInspection) true else checkVpnPermission(context)) }
    var isNotificationListenerGranted by remember { mutableStateOf(if (isInspection) true else checkNotificationListenerPermission(context)) }
    var isPostNotificationsGranted by remember { mutableStateOf(if (isInspection) true else checkNotificationPermission(context)) }
    var isIgnoringBattery by remember { mutableStateOf(if (isInspection) true else BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context)) }
    var isKillSwitchActive by remember {
        mutableStateOf(
            if (isInspection) {
                false
            } else {
                DataKillSwitchService.isActive || DataUsagePreferences(context).isKillSwitchPersistedActive
            },
        )
    }
    var lastDetectedAlert by remember { mutableStateOf<String?>(null) }

    // Re-check permissions and battery optimizations on resume
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isVpnGranted = checkVpnPermission(context)
                isNotificationListenerGranted = checkNotificationListenerPermission(context)
                isPostNotificationsGranted = checkNotificationPermission(context)
                isIgnoringBattery = BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context)
                isKillSwitchActive = DataKillSwitchService.isActive || DataUsagePreferences(context).isKillSwitchPersistedActive
                viewModel.refreshUsage(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Initialize View Model & Metering periodic work
    LaunchedEffect(Unit) {
        if (!isInspection) {
            viewModel.initialize(context)
        }
    }

    // Register receiver for kill switch status & notification alerts
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    DataKillSwitchService.ACTION_STATUS_CHANGED -> {
                        isKillSwitchActive = intent.getBooleanExtra(DataKillSwitchService.EXTRA_IS_ACTIVE, false) ||
                            DataUsagePreferences(context).isKillSwitchPersistedActive
                    }
                    CarrierNotificationService.ACTION_CARRIER_WARNING_DETECTED -> {
                        val keyword = intent.getStringExtra(CarrierNotificationService.EXTRA_MATCHED_KEYWORD) ?: "depletion"
                        val content = intent.getStringExtra(CarrierNotificationService.EXTRA_CONTENT) ?: ""
                        val isHardCutOff = intent.getBooleanExtra(CarrierNotificationService.EXTRA_IS_HARD_CUTOFF, false)
                        lastDetectedAlert = "Triggered by keyword '$keyword': \"$content\""
                        // CRITICAL: Warning events / Tier 1 notifications NEVER update the kill-switch toggle state.
                        // Only hard cut-off events drive the kill-switch state.
                        if (isHardCutOff) {
                            isKillSwitchActive = true
                        }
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

    val summary = viewModel.usageSummary

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "EVATIS Data Guard Dashboard",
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
            // Battery Optimization Warning Banner (if enabled)
            if (!isIgnoringBattery) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "⚠️ Battery Optimization Enabled",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Text(
                            text = "OEM background killers may terminate EVATIS Data Guard, risking out-of-bundle charges. Grant unrestricted battery access to ensure 24/7 protection.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Button(
                            onClick = {
                                BatteryOptimizationHelper.requestBatteryOptimizationExemption(context)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                            ),
                        ) {
                            Text("Grant Unrestricted Battery Access", fontSize = 12.sp)
                        }
                    }
                }
            }

            // Section 1: Live Data Metering Dashboard
            Text(
                text = "Cellular Package Metering",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (summary.isThresholdBreached) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Bundle Usage",
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = String.format(java.util.Locale.US, "%.1f MB / %.0f MB", summary.usedMb, summary.packageSizeMb),
                            fontWeight = FontWeight.Medium,
                        )
                    }

                    LinearProgressIndicator(
                        progress = { (summary.usedPercentage / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp),
                        color = if (summary.isThresholdBreached) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = String.format(java.util.Locale.US, "%.0f%% used (Alert at %d%%)", summary.usedPercentage, summary.warningThresholdPercent),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        OutlinedButton(
                            onClick = { viewModel.refreshUsage(context) },
                        ) {
                            Text("Refresh", fontSize = 11.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Package Size Slider Configuration
                    Text(
                        text = "Package Size: ${summary.packageSizeMb.toInt()} MB",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Slider(
                        value = summary.packageSizeMb,
                        onValueChange = { viewModel.updatePackageSize(it, context) },
                        valueRange = 100f..5000f,
                        steps = 48,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(onClick = { viewModel.resetCycle(context) }) {
                            Text("Reset Billing Cycle", fontSize = 11.sp)
                        }
                        Button(
                            onClick = {
                                viewModel.toggleAutoKillSwitch(!viewModel.autoKillSwitchEnabled, context)
                            },
                        ) {
                            Text(
                                text = if (viewModel.autoKillSwitchEnabled) "Auto-Kill: ON" else "Auto-Kill: OFF",
                                fontSize = 11.sp,
                            )
                        }
                    }
                }
            }

            // Section 2: Kill-Switch Live Status & Control
            Text(
                text = "Kill-Switch Circuit Breaker",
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
                                text = if (isKillSwitchActive) "KILL-SWITCH ACTIVE (BLOCKED)" else "KILL-SWITCH INACTIVE",
                                fontWeight = FontWeight.Bold,
                                color = if (isKillSwitchActive) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            Text(
                                text = if (isKillSwitchActive) {
                                    "Out-of-bundle protection is actively dropping packets."
                                } else {
                                    "Cellular data traffic is allowed."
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

            // Section 3: Manual Overrides & Emergency Bypass
            Text(
                text = "Manual Overrides & Emergency Bypass",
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
                    if (summary.isBypassActive) {
                        Text(
                            text = "⏱️ Temporary 5-Minute Bypass Active",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Data protection is temporarily paused. It will automatically re-engage when the timer expires.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    } else {
                        Button(
                            onClick = { viewModel.startTemporaryBypass(context) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                            ),
                        ) {
                            Text("Allow 5 Minutes (Emergency Bypass)")
                        }
                    }

                    Button(
                        onClick = { viewModel.resetBundleBaseline(null, context) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                        ),
                    ) {
                        Text("Topped Up / Start New Bundle (Reset Baseline)")
                    }
                }
            }

            // Section 4: Required Setup Permissions
            Text(
                text = "Required Setup Permissions",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )

            PermissionCard(
                title = "Local VPN Circuit Breaker",
                description = "Required to drop cellular packets upon depletion.",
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

            PermissionCard(
                title = "Notification Listener",
                description = "Required to read incoming carrier SMS warning notifications.",
                isGranted = isNotificationListenerGranted,
                onGrantClick = {
                    notificationSettingsLauncher.launch(
                        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                    )
                },
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                PermissionCard(
                    title = "System Notifications & SMS",
                    description = "Required for system alerts and reading carrier warnings.",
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

            // Section 5: Simulation & Testing
            Text(
                text = "Simulation & Testing",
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
                    Button(
                        onClick = {
                            CarrierNotificationService.handleSimulatedMessage(
                                context,
                                "EVATIS",
                                "Vous avez consommé 75% de votre forfait Decouverte",
                            )
                            lastDetectedAlert = "Simulated 75% Warning received (VPN not triggered, notification posted)."
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                        ),
                    ) {
                        Text(text = "Simulate Carrier '75% Data Depleted' SMS")
                    }

                    Button(
                        onClick = {
                            CarrierNotificationService.handleSimulatedMessage(
                                context,
                                "EVATIS",
                                "Votre forfait Decouverte est 100% épuisé",
                            )
                            lastDetectedAlert = "Simulated 100% Exhaustion received (VPN Kill-Switch triggered)."
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Text(text = "Simulate Carrier '100% Exhausted' SMS")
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

@androidx.compose.ui.tooling.preview.Preview(showBackground = true)
@Composable
fun SetupScreenPreview() {
    com.example.anti_datadrain.ui.theme.EVATISTheme {
        SetupScreen()
    }
}
