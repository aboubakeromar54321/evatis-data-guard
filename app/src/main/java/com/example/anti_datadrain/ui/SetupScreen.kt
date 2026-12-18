package com.example.anti_datadrain.ui

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.anti_datadrain.data.DataUsagePreferences
import com.example.anti_datadrain.data.DataUsageSummary
import com.example.anti_datadrain.data.FirewallState
import com.example.anti_datadrain.data.GuardMode
import com.example.anti_datadrain.security.SecurityGateManager
import com.example.anti_datadrain.service.CarrierNotificationService
import com.example.anti_datadrain.service.DataKillSwitchService
import com.example.anti_datadrain.util.BatteryOptimizationHelper
import com.example.anti_datadrain.viewmodel.DataUsageViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(viewModel: DataUsageViewModel = remember { DataUsageViewModel() }) {
    val context = LocalContext.current
    val activity = context.findFragmentActivity()
    val isInspection = androidx.compose.ui.platform.LocalInspectionMode.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val summary = viewModel.usageSummary
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var isVpnGranted by remember { mutableStateOf(if (isInspection) true else checkVpnPermission(context)) }
    var isNotificationListenerGranted by remember { mutableStateOf(if (isInspection) true else checkNotificationListenerPermission(context)) }
    var isPostNotificationsGranted by remember { mutableStateOf(if (isInspection) true else checkNotificationPermission(context)) }
    var isIgnoringBattery by remember { mutableStateOf(if (isInspection) true else BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context)) }
    var isKillSwitchActive by remember {
        mutableStateOf(
            if (isInspection) {
                false
            } else {
                summary.isKillSwitchActive || DataKillSwitchService.isActive || DataUsagePreferences(context).isKillSwitchPersistedActive
            },
        )
    }
    var lastDetectedAlert by remember { mutableStateOf<String?>(null) }
    var securityMessage by remember { mutableStateOf<String?>(null) }

    val showSnackbar: (String) -> Unit = { message ->
        coroutineScope.launch {
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(securityMessage) {
        val msg = securityMessage
        if (!msg.isNullOrEmpty()) {
            snackbarHostState.showSnackbar(msg)
            securityMessage = null
        }
    }

    LaunchedEffect(summary.firewallState, summary.isKillSwitchActive) {
        if (!isInspection) {
            if (summary.firewallState == FirewallState.PIN_OVERRIDE) {
                securityMessage = null
            }
            isKillSwitchActive = summary.isKillSwitchActive || DataKillSwitchService.isActive || DataUsagePreferences(context).isKillSwitchPersistedActive
        }
    }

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

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "EVATIS Data Guard",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.refreshUsage(context) }) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh",
                        )
                    }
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BatteryAlert,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                text = "Battery Optimization Enabled",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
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

            // Card 1: Unified Hero Firewall Card (Top)
            FirewallHeroCard(
                summary = summary,
                viewModel = viewModel,
                context = context,
                activity = activity,
                onSecurityMessage = showSnackbar,
            )

            // Card 2: Combined Bundle Metering & Quick-Activate Card
            BundleMeteringAndQuickActivateCard(
                summary = summary,
                viewModel = viewModel,
                context = context,
            )

            // Card 3: Compact Guard Security & Always-On VPN Card
            CompactSecurityAndVpnCard(
                summary = summary,
                viewModel = viewModel,
                context = context,
                activity = activity,
                onSecurityMessage = showSnackbar,
            )

            // Card 4 / Footer: Collapsible Status & Developer Tools Footer
            CollapsibleFooterCard(
                context = context,
                isVpnGranted = isVpnGranted,
                isNotificationListenerGranted = isNotificationListenerGranted,
                isPostNotificationsGranted = isPostNotificationsGranted,
                vpnLauncher = vpnLauncher,
                notificationSettingsLauncher = notificationSettingsLauncher,
                notificationPermissionLauncher = notificationPermissionLauncher,
                viewModel = viewModel,
                lastDetectedAlert = lastDetectedAlert,
                onAlertChanged = { lastDetectedAlert = it },
            )
        }
    }
}

@Composable
fun FirewallHeroCard(
    summary: DataUsageSummary,
    viewModel: DataUsageViewModel,
    context: Context,
    activity: FragmentActivity?,
    onSecurityMessage: (String) -> Unit,
) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1000L)
            now = System.currentTimeMillis()
        }
    }

    val isWifi = remember(now) {
        com.example.anti_datadrain.data.DataMeteringEngine.isWifiConnectedAndValidated(context)
    }

    val firewallState = summary.firewallState
    val guardMode = summary.guardMode

    val statusChipText = when {
        isWifi -> "WIFI PAUSED"
        firewallState == FirewallState.LOCKED_NO_PACKAGE -> "LOCKED"
        firewallState == FirewallState.PIN_OVERRIDE -> "OVERRIDDEN"
        guardMode == GuardMode.REACTIVE_MONITOR -> "MONITORING"
        else -> "PROTECTED"
    }

    val (title, subtitle, brush) = when (firewallState) {
        FirewallState.LOCKED_NO_PACKAGE -> {
            if (guardMode == GuardMode.REACTIVE_MONITOR) {
                Triple(
                    "Reactive Monitor: Limit Reached",
                    "100% of reactive allowance consumed or exhaustion SMS received",
                    Brush.horizontalGradient(listOf(Color(0xFF991B1B), Color(0xFFDC2626))),
                )
            } else {
                Triple(
                    "Default-Deny: Firewall Locked",
                    "Main Balance Protected — Outbound cellular traffic blocked",
                    Brush.horizontalGradient(listOf(Color(0xFF991B1B), Color(0xFFDC2626))),
                )
            }
        }
        FirewallState.ACTIVE_BUNDLE -> {
            if (guardMode == GuardMode.REACTIVE_MONITOR) {
                Triple(
                    "Reactive Monitor Active",
                    "Data allowed • Auto-locks at 100% or carrier alert",
                    Brush.horizontalGradient(listOf(Color(0xFF065F46), Color(0xFF059669))),
                )
            } else {
                Triple(
                    "Default-Deny: Bundle Active",
                    "Protected by bundle quota & expiry countdown",
                    Brush.horizontalGradient(listOf(Color(0xFF065F46), Color(0xFF059669))),
                )
            }
        }
        FirewallState.PIN_OVERRIDE -> {
            val lockText = formatMmSs(summary.overrideExpiresAtMillis, now)
            Triple(
                "Temporary PIN Override Active",
                "Auto-locks in $lockText",
                Brush.horizontalGradient(listOf(Color(0xFF1E3A8A), Color(0xFF2563EB))),
            )
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(brush)
                .padding(16.dp),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = when (firewallState) {
                                FirewallState.LOCKED_NO_PACKAGE -> Icons.Rounded.Lock
                                FirewallState.PIN_OVERRIDE -> Icons.Rounded.LockOpen
                                FirewallState.ACTIVE_BUNDLE -> Icons.Rounded.Shield
                            },
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                        Text(
                            text = title,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontSize = 16.sp,
                        )
                    }

                    Surface(
                        color = Color.White.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(50),
                    ) {
                        Text(
                            text = statusChipText,
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }

                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.9f),
                )

                // Primary action button inside the bottom of the Hero Card
                when (firewallState) {
                    FirewallState.ACTIVE_BUNDLE, FirewallState.PIN_OVERRIDE -> {
                        Button(
                            onClick = { viewModel.lockNow(context) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color(0xFF991B1B),
                            ),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text("Lock Now (Enforce Default-Deny)", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    FirewallState.LOCKED_NO_PACKAGE -> {
                        Button(
                            onClick = {
                                if (activity != null) {
                                    SecurityGateManager.authenticateOverride(
                                        activity,
                                        onSuccess = {
                                            viewModel.grantPinOverride(context, 5 * 60 * 1000L)
                                            onSecurityMessage("PIN Override granted for 5 minutes.")
                                        },
                                        onError = { err ->
                                            onSecurityMessage(err)
                                        },
                                    )
                                } else {
                                    onSecurityMessage("FragmentActivity required for BiometricPrompt.")
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color(0xFF1E3A8A),
                            ),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LockOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text("Authenticate & Unlock (5-Min Override)", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BundleMeteringAndQuickActivateCard(
    summary: DataUsageSummary,
    viewModel: DataUsageViewModel,
    context: Context,
) {
    val progressColor = when {
        summary.usedPercentage >= 90f -> Color(0xFFDC2626)
        summary.usedPercentage >= 75f -> Color(0xFFD97706)
        else -> Color(0xFF059669)
    }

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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Top row: "Bundle Usage" + formatted data + Refresh button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DataUsage,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Bundle Usage",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleSmall,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${formatDataSize(summary.usedMb.toDouble())} / ${formatDataLimit(summary.packageSizeMb)}",
                        fontWeight = FontWeight.Medium,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    IconButton(
                        onClick = { viewModel.refreshUsage(context) },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            // Middle: Upgraded Linear progress bar with percentage & threshold note
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LinearProgressIndicator(
                    progress = { (summary.usedPercentage / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(50)),
                    color = progressColor,
                    trackColor = progressColor.copy(alpha = 0.2f),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = String.format(java.util.Locale.US, "%.0f%% used (Alert at %d%%)", summary.usedPercentage, summary.warningThresholdPercent),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Bottom: "Quick Activate Bundle" 2x2 Grid of Two-Line Cards with Vector Icons
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Quick Activate Bundle",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )

                // Row 1: Express (Star) & Découverte (Explore)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BundleTile(
                        title = "Express",
                        subtitle = "1 GB • 1d",
                        icon = Icons.Rounded.Star,
                        isSelected = kotlin.math.abs(summary.packageSizeMb - 1024f) < 0.1f,
                        onClick = {
                            viewModel.activateManualBundle(
                                1024L * 1024L * 1024L,
                                24L * 60L * 60L * 1000L,
                                context,
                            )
                        },
                        modifier = Modifier.weight(1f),
                    )
                    BundleTile(
                        title = "Découverte",
                        subtitle = "5 GB • 3d",
                        icon = Icons.Rounded.Explore,
                        isSelected = kotlin.math.abs(summary.packageSizeMb - 5120f) < 0.1f,
                        onClick = {
                            viewModel.activateManualBundle(
                                5120L * 1024L * 1024L,
                                3L * 24L * 60L * 60L * 1000L,
                                context,
                            )
                        },
                        modifier = Modifier.weight(1f),
                    )
                }

                // Row 2: Évasion (Place) & Confort (Shield)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BundleTile(
                        title = "Évasion",
                        subtitle = "12 GB • 7d",
                        icon = Icons.Rounded.Place,
                        isSelected = kotlin.math.abs(summary.packageSizeMb - 12288f) < 0.1f,
                        onClick = {
                            viewModel.activateManualBundle(
                                12288L * 1024L * 1024L,
                                7L * 24L * 60L * 60L * 1000L,
                                context,
                            )
                        },
                        modifier = Modifier.weight(1f),
                    )
                    BundleTile(
                        title = "Confort",
                        subtitle = "20 GB • 30d",
                        icon = Icons.Rounded.Shield,
                        isSelected = kotlin.math.abs(summary.packageSizeMb - 20480f) < 0.1f,
                        onClick = {
                            viewModel.activateManualBundle(
                                20480L * 1024L * 1024L,
                                30L * 24L * 60L * 60L * 1000L,
                                context,
                            )
                        },
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    OutlinedButton(
                        onClick = { viewModel.resetCycle(context) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(28.dp),
                    ) {
                        Text("Reset Cycle", fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun BundleTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = if (isSelected) {
            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        },
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = subtitle,
                fontSize = 10.sp,
                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
fun CompactSecurityAndVpnCard(
    summary: DataUsageSummary,
    viewModel: DataUsageViewModel,
    context: Context,
    activity: FragmentActivity?,
    onSecurityMessage: (String) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Guard Security & Firewall Configuration",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall,
                )
            }

            Text(
                text = "Choose protection mode, configure Guard PIN, and control the kill-switch.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Unified Mode Toggle Track
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Surface(
                        onClick = {
                            if (summary.guardMode != GuardMode.DEFAULT_DENY) {
                                viewModel.setGuardMode(GuardMode.DEFAULT_DENY, context)
                                onSecurityMessage("Switched to Default-Deny mode.")
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(50),
                        color = if (summary.guardMode == GuardMode.DEFAULT_DENY) MaterialTheme.colorScheme.primary else Color.Transparent,
                        contentColor = if (summary.guardMode == GuardMode.DEFAULT_DENY) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "Default-Deny",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = {
                            if (summary.guardMode != GuardMode.REACTIVE_MONITOR) {
                                viewModel.setGuardMode(GuardMode.REACTIVE_MONITOR, context)
                                onSecurityMessage("Switched to Reactive Monitor mode.")
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(50),
                        color = if (summary.guardMode == GuardMode.REACTIVE_MONITOR) MaterialTheme.colorScheme.primary else Color.Transparent,
                        contentColor = if (summary.guardMode == GuardMode.REACTIVE_MONITOR) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Security,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "Reactive Monitor",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }

            // Explicit Kill-Switch ON / OFF Toggle Control Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Firewall Kill-Switch",
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = if (summary.firewallState == FirewallState.LOCKED_NO_PACKAGE) "Blocked (Default-Deny Enforced)" else "Traffic Allowed / Overridden",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = summary.firewallState == FirewallState.LOCKED_NO_PACKAGE,
                    onCheckedChange = { active ->
                        if (active) {
                            viewModel.lockNow(context)
                            onSecurityMessage("Firewall locked (Default-Deny).")
                        } else {
                            if (summary.firewallState == FirewallState.LOCKED_NO_PACKAGE) {
                                val act = activity ?: context.findFragmentActivity()
                                if (act != null) {
                                    SecurityGateManager.authenticateOverride(
                                        act,
                                        onSuccess = {
                                            viewModel.grantPinOverride(context, 5 * 60 * 1000L)
                                            onSecurityMessage("Guard PIN verified. Override active.")
                                        },
                                        onError = { err ->
                                            onSecurityMessage(err)
                                        },
                                    )
                                } else {
                                    onSecurityMessage("FragmentActivity required.")
                                }
                            } else {
                                DataKillSwitchService.stopKillSwitch(context)
                                viewModel.refreshUsage(context)
                            }
                        }
                    },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val act = activity ?: context.findFragmentActivity()
                        if (act != null) {
                            SecurityGateManager.showSetPinDialog(act, onSuccess = {
                                onSecurityMessage("Guard PIN successfully updated.")
                            })
                        } else {
                            onSecurityMessage("FragmentActivity required.")
                        }
                    },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VpnKey,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text("Set / Change PIN", fontSize = 11.sp, maxLines = 1, softWrap = false)
                    }
                }
                OutlinedButton(
                    onClick = {
                        try {
                            val intent = Intent(Settings.ACTION_VPN_SETTINGS).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        } catch (e: Throwable) {
                            // Fallback
                        }
                    },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text("Open VPN Settings", fontSize = 11.sp, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
fun CollapsibleFooterCard(
    context: Context,
    isVpnGranted: Boolean,
    isNotificationListenerGranted: Boolean,
    isPostNotificationsGranted: Boolean,
    vpnLauncher: androidx.activity.result.ActivityResultLauncher<Intent>,
    notificationSettingsLauncher: androidx.activity.result.ActivityResultLauncher<Intent>,
    notificationPermissionLauncher: androidx.activity.result.ActivityResultLauncher<Array<String>>,
    viewModel: DataUsageViewModel,
    lastDetectedAlert: String?,
    onAlertChanged: (String?) -> Unit,
) {
    val allGranted = isVpnGranted && isNotificationListenerGranted && (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || isPostNotificationsGranted)
    var permissionsExpanded by remember { mutableStateOf(!allGranted) }
    var devToolsExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Permissions Header / Pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { permissionsExpanded = !permissionsExpanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (allGranted) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = if (allGranted) Color(0xFF059669) else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (allGranted) "Guard Permissions Active" else "Guard Permissions Action Required",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (allGranted) Color(0xFF059669) else MaterialTheme.colorScheme.error,
                    )
                }
                Icon(
                    imageVector = if (permissionsExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }

            AnimatedVisibility(visible = permissionsExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PermissionCard(
                        title = "Local VPN Circuit Breaker",
                        description = "Required to drop cellular packets upon depletion.",
                        isGranted = isVpnGranted,
                        onGrantClick = {
                            val intent = VpnService.prepare(context)
                            if (intent != null) {
                                vpnLauncher.launch(intent)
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
                }
            }

            // Developer / Test Simulation Section (Collapsible)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { devToolsExpanded = !devToolsExpanded },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Developer & Simulation Tools",
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Icon(
                        imageVector = if (devToolsExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }

                AnimatedVisibility(visible = devToolsExpanded) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                CarrierNotificationService.handleSimulatedMessage(
                                    context,
                                    "EVATIS",
                                    "Vous avez consommé 75% de votre forfait Decouverte",
                                )
                                onAlertChanged("Simulated 75% Warning received.")
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                            ),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Warning,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text("Simulate Carrier '75% Warning' SMS")
                            }
                        }

                        Button(
                            onClick = {
                                CarrierNotificationService.handleSimulatedMessage(
                                    context,
                                    "EVATIS",
                                    "Votre forfait Decouverte est 100% épuisé",
                                )
                                onAlertChanged("Simulated 100% Exhaustion received (Locked).")
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                            ),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text("Simulate Carrier '100% Exhausted' SMS")
                            }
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
                .padding(12.dp),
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
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isGranted) Color(0xFF059669) else MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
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
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp),
                ) {
                    Text("Grant", fontSize = 11.sp)
                }
            } else {
                OutlinedButton(
                    onClick = onGrantClick,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp),
                ) {
                    Text("Re-check", fontSize = 11.sp)
                }
            }
        }
    }
}

fun formatDataSize(mb: Double): String {
    return if (mb >= 1024.0) {
        String.format(java.util.Locale.US, "%.1f GB", mb / 1024.0)
    } else {
        String.format(java.util.Locale.US, "%.1f MB", mb)
    }
}

fun formatDataLimit(mb: Float): String {
    return if (mb >= 1024f) {
        val gb = mb / 1024f
        if (gb % 1f == 0f) {
            String.format(java.util.Locale.US, "%.0f GB", gb)
        } else {
            String.format(java.util.Locale.US, "%.1f GB", gb)
        }
    } else {
        String.format(java.util.Locale.US, "%.0f MB", mb)
    }
}

private fun formatRemainingTime(expiresAt: Long, now: Long): String {
    val remaining = (expiresAt - now).coerceAtLeast(0L)
    val seconds = remaining / 1000
    val minutes = seconds / 60
    val hours = minutes / 60
    val days = hours / 24
    val remHours = hours % 24
    val remMins = minutes % 60
    return when {
        days > 0 -> "${days}d ${remHours}h"
        hours > 0 -> "${hours}h ${remMins}m"
        else -> "${remMins}m"
    }
}

private fun formatMmSs(expiresAt: Long, now: Long): String {
    val remaining = (expiresAt - now).coerceAtLeast(0L)
    val totalSeconds = remaining / 1000
    val mins = totalSeconds / 60
    val secs = totalSeconds % 60
    return String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
}

private fun Context.findFragmentActivity(): FragmentActivity? {
    var ctx: Context? = this
    while (ctx != null) {
        if (ctx is FragmentActivity) return ctx
        ctx = if (ctx is ContextWrapper) ctx.baseContext else null
    }
    return null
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
