# EVATIS Data Guard

![Platform](https://img.shields.io/badge/Platform-Android%20(API%2024%2B)-3DDC84?logo=android&logoColor=white)
![Language](https://img.shields.io/badge/Language-Kotlin-7F52FF?logo=kotlin&logoColor=white)
![UI](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white)
![Release](https://img.shields.io/badge/Release-v1.0.1-blue)

An Android utility built with Kotlin and Jetpack Compose to protect mobile users from out-of-bundle cellular balance drainage on short-term and dynamic data packages (such as *Decouverte* bundles).

## Problem Statement
- Android's native data limit targets fixed monthly calendar cycles rather than short-duration or dynamic bundles.
- Device byte counters can diverge from carrier packet-rounding rules.
- Standard OS limits do not react to incoming carrier SMS depletion alerts.

## System Architecture
- **Metering Layer (NetworkStatsManager + WorkManager):** Tracks mobile data consumption relative to a persisted baselineMobileBytes offset so new bundles start cleanly at 0 MB.
- **Two-Tier SMS Classifier (NotificationListenerService):** Filters by default SMS package (Telephony.Sms.getDefaultSmsPackage) and carrier identifiers, excludes activation/top-up confirmations, triggers high-priority alerts on Tier 1 threshold warnings (75%â€“90%), and triggers cut-off only on Tier 2 exhaustion phrases (100%, Ã©puisÃ©, hors forfait).
- **Non-Root Circuit Breaker (VpnService):** DataKillSwitchService establishes a local dummy TUN interface to drop outbound cellular packets immediately upon depletion without requiring root access.
- Resilience & Manual Overrides:
    - BOOT_COMPLETED & MY_PACKAGE_REPLACED receiver restores persisted protection state across reboots.
    - Lifecycle-aware (ON_RESUME) OEM battery optimization detection and exemption flow.
    - Allow 5 Minutes (Emergency Bypass) timer and Topped Up / Start New Bundle baseline reset.

## Screenshots
| Dashboard & Metering | Overrides & Simulation |
| :---: | :---: |
| ![Dashboard](docs/screenshots/dashboard-active.jpg) | ![Overrides](docs/screenshots/dashboard-active2.jpg) |

## Testing & Verification
- **Unit Tests (CarrierNotificationParserTest):** JUnit test suite verifying Tier 1 warnings, Tier 2 cut-offs, activation message exclusions, and non-SMS package filtering.
- On-Device Verification: Tested on physical Android hardware across battery exemption lifecycle, two-tier SMS simulation, 5-minute emergency bypass, baseline reset, and full device reboot recovery.

