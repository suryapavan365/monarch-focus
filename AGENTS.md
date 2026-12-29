---
description: Play Store compliance, brand safety, SDK 35 API, and build hygiene rules for Monarch Focus.
---

# Monarch Focus Project Rules

- **Restricted permissions (forbidden):** Never add `CALL_PHONE`, `READ_PHONE_STATE`, `READ_CALL_LOG`, `READ_CONTACTS`, `QUERY_ALL_PACKAGES`, `USE_EXACT_ALARM`, or `USE_FULL_SCREEN_INTENT` to `AndroidManifest.xml`. Outgoing calls and `112` emergency access must use `Intent.ACTION_DIAL`. Task/calendar reminders must use `SCHEDULE_EXACT_ALARM` with graceful `setAndAllowWhileIdle` fallback.
- **Accessibility & manifest hygiene:** Keep `android:isAccessibilityTool="false"`, `android:canRetrieveWindowContent="false"`, `android:allowBackup="false"`, and `android:usesCleartextTraffic="false"`. Any new `AccessibilityService` usage requires a separate prominent in-app disclosure with affirmative consent and a working non-blocking fallback.
- **Calls-only DND API (SDK 35 verified):** Use `NotificationManager.Policy.PRIORITY_SENDERS_ANY` and `PRIORITY_SENDERS_STARRED` (not `PRIORITY_CALL_SENDERS_ANYONE`).
- **Brand / IP safety:** Use original anime-inspired names, palettes, quotes, and vector art only. Do not include copyrighted franchise names, logos, or character names inside `app/src/`, `remote_config/`, or `preview/`.
- **Build config cleanliness:** Keep `settings.gradle.kts` pointing only to `google()` and `mavenCentral()`. Never hardcode third-party Maven mirrors inside committed Gradle files.
- **Strict lock safety:** Never lock out incoming calls or `112` emergency access in any focus enforcement mode, and suppress non-call reminders while a focus session is active.
