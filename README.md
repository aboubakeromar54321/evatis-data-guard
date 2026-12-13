# EVATIS Data Guard

Android utility app (Kotlin, Jetpack Compose, Android API 24+) built to protect mobile users from out-of-bundle cellular balance drainage on short-term and dynamic data bundles (such as *Decouverte* packages).

## Why Not Built-In Android Data Limits?
- Android's native data limit targets fixed monthly calendar cycles rather than dynamic or short-duration packages.
- Device byte counters can differ from carrier packet-rounding rules.
- Built-in OS limits do not react to incoming carrier depletion alerts.

## Architecture & Current Status
- Core MVP (Completed):
  - AndroidManifest.xml with network, foreground service, and service permission declarations.
  - CarrierNotificationService (NotificationListenerService) to detect carrier depletion warnings.
  - DataKillSwitchService (VpnService) acting as a non-root local circuit breaker to drop outbound packets when triggered.
  - Data Metering Engine (NetworkStatsManager / TrafficStats), permission setup flow, and live dashboard tracking.
- Next Hardening Milestones (In Progress):
  1. Reboot recovery (BOOT_COMPLETED) and persisted kill-switch/baseline state.
  2. OEM battery optimization check and exemption flow.
  3. Carrier SMS parser hardening (separating warnings vs. hard cut-offs, filtering non-carrier notifications).
  4. Manual override ("Topped Up" baseline reset and temporary 5-minute bypass).
