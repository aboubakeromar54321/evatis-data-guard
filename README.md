# EVATIS Data Guard

Android utility app (Kotlin, Jetpack Compose, Android API 24+) built to protect mobile users from out-of-bundle cellular balance drainage on short-term and dynamic data bundles (such as *Decouverte* packages).

## Why Not Built-In Android Data Limits?
- Android's native data limit targets fixed monthly calendar cycles rather than dynamic or short-duration packages.
- Device byte counters can differ from carrier packet-rounding rules.
- Built-in OS limits do not react to incoming carrier depletion alerts.

## Key Features Implemented
- Data Metering Engine: Tracks mobile byte consumption via NetworkStatsManager with baseline byte offsets (baselineMobileBytes) for clean per-bundle tracking.
- Carrier SMS Parser & Unit Tests: Uses NotificationListenerService with default SMS package/sender filtering, activation message exclusion, two-tier warning vs. cut-off classification (CarrierNotificationParserTest), and alerts.
- Local VPN Circuit Breaker: Uses a non-root VpnService (DataKillSwitchService) routing traffic to a dummy loopback interface to block outbound packets when triggered.
- **Reboot Recovery (BOOT_COMPLETED):** Restores persisted kill-switch state and reschedules background metering after device reboots or app updates (MY_PACKAGE_REPLACED).
- OEM Battery Optimization Guidance: Detects battery optimization status on resume (ON_RESUME) and guides users to grant unrestricted background execution with OEM fallback support.
- Manual Overrides: Provides "Topped Up / Start New Bundle" baseline reset and a temporary 5-minute emergency bypass with countdown state.