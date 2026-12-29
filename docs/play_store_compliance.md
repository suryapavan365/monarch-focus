# Google Play Store Compliance Packet — Monarch Focus

**App Name:** Monarch Focus  
**Application ID:** `com.monarchfocus.app`  
**Version:** `2.1.0` (`versionCode = 3`)  
**SDK Targets:** `minSdk = 26` · `targetSdk = 35` · `compileSdk = 35`  
**Last Reviewed:** December 29, 2026  

---

## 1. `AccessibilityService` Policy Checklist

Google Play strictly regulates non-accessibility apps that declare an `AccessibilityService`. Monarch Focus uses `com.monarchfocus.app.lock.FocusGuardService` solely as an optional, user-enabled focus-session lock guard, with a non-blocking fallback to Android Screen Pinning (`startLockTask()`).

| Requirement | Implementation Status | Exact Reference |
| --- | --- | --- |
| Explicitly declares it is **not** an accessibility tool | ✅ Configured | `android:isAccessibilityTool="false"` (`tools:targetApi="31"`) in `app/src/main/res/xml/focus_guard_accessibility_config.xml` |
| Minimal event scope only | ✅ Configured | `android:accessibilityEventTypes="typeWindowStateChanged"`, `android:accessibilityFeedbackType="feedbackGeneric"`, `android:accessibilityFlags="flagDefault"`, `android:notificationTimeout="100"` |
| Cannot inspect or retrieve screen content | ✅ Configured | `android:canRetrieveWindowContent="false"` — `FocusGuardService` never calls `rootInActiveWindow` or reads view text/nodes |
| Service protected by system bind permission | ✅ Configured | `android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE"` in `app/src/main/AndroidManifest.xml` |
| Separate, prominent in-app disclosure before Android Settings | ✅ Required UX Flow | Displayed inside the **Shield** tab before launching `Settings.ACTION_ACCESSIBILITY_SETTINGS` |
| Plain-language disclosure covers data accessed, purpose, and non-sharing | ✅ Required UX Flow | States foreground package name only, transient on-device check during active focus sessions, zero collection/transmission/sharing |
| Affirmative opt-in consent required | ✅ Configured | User must tap **Agree & Open Settings** (`accessibilityDisclosureAccepted = true` stored locally in DataStore); never pre-checked or auto-enabled |
| Non-blocking decline path | ✅ Configured | Tapping **Not Now (Use Basic Pinning)** keeps the app fully functional and falls back to Android Screen Pinning (`startLockTask()`) |
| No blocking of emergency calls or incoming calls | ✅ Configured | `CallAllowlist` permits `android.intent.action.DIAL` (`tel:` / `112`), `TelecomManager.defaultDialerPackage`, OEM dialer/in-call UI packages, `com.android.emergency`, transient `null`/blank windows, and non-Recents `com.android.systemui` overlays — even in **Strict Lock** mode |
| Event debouncing prevents redirect storms | ✅ Configured | `FocusGuardService` debounces redirects (`350 ms` via `elapsedRealtime()`) and checks session state via non-blocking background-refreshed cache |
| No tampering, ad clicking, keystroke logging, or silent settings edits | ✅ Verified | `FocusGuardService` executes no gestures, performs no node actions, logs no keystrokes, and stores no navigation history |
| Revocable at any time | ✅ Verified | Users can disable **Monarch Focus** in **Android Settings → Accessibility** at any time without blocking app launch |

---

## 2. Play Console Accessibility Declaration (Ready-to-Paste)

Use the following copy in **Google Play Console → App content → Accessibility API declaration**:

### Is your app an accessibility tool?
> **No** (`android:isAccessibilityTool="false"`).

### What is the core purpose of your AccessibilityService usage?
> Monarch Focus is a user-initiated digital-wellbeing, focus timer, task planner, and self-learning app. Its optional `FocusGuardService` prevents the user from accidentally leaving the active focus timer screen to open distracting apps during a session they explicitly started. Before users are ever sent to Android Accessibility Settings, Monarch Focus displays a separate, prominent in-app disclosure modal requiring affirmative opt-in ("Agree & Open Settings"). Users who tap "Not Now (Use Basic Pinning)" can still use every focus timer, task, calendar, `.ics` sync, learning, quest, theme, and PIN feature via Android Screen Pinning (`startLockTask()`).

### What data is accessed through the AccessibilityService API, and how is it handled?
> - **Data accessed:** Only the active foreground app package name (`event.packageName`) from `TYPE_WINDOW_STATE_CHANGED` events (plus `event.className` solely to distinguish System UI Recents/overview from transient call overlays), and only while a user-initiated focus session is active. `android:canRetrieveWindowContent` is set to `false` — the app cannot read screen text, window hierarchies, passwords, keystrokes, or notifications.
> - **Purpose:** Evaluated transiently in memory on-device against a small local allowlist (Monarch Focus itself, the default dialer, OEM in-call/telecom UI, and emergency dialer `112`) so incoming calls and emergency dialing are never interrupted while non-allowlisted apps return the user to the lock screen.
> - **Collection, storage, and sharing:** **None.** Package names are never written to disk, logged, uploaded, transmitted, sold, or shared with any third party.

### How does the user revoke permission or exit an active session?
> Users can toggle the service off at any time in **Android Settings → Accessibility → Monarch Focus**. During an active session (including opt-in Strict Lock sessions), users can always open the phone dialer or emergency dialer (`112`) and receive incoming calls uninterrupted. Standard sessions also allow exiting early via a deliberate 10-second continuous press-and-hold followed by the user's locally hashed emergency exit PIN; opt-in **Strict Lock (`No Early Stop`)** sessions require an explicit pre-lock confirmation dialog before hiding early exit until the timer reaches `00:00`.

---

## 3. 60-Second Play Console Review Video Script

Record a single, uncut **60-second** MP4 (or unlisted YouTube video) on a real Android device or clean emulator with English captions or clear voiceover. Start with **Monarch Focus** AccessibilityService **disabled** in Android Settings.

| Timestamp | On-Screen Action | What the Reviewer Must Clearly See | Voiceover / Caption |
| --- | --- | --- | --- |
| **0:00 – 0:07** | Launch **Monarch Focus** from the home screen; briefly show the **Focus** tab (`v2.1.0` timer UI, `Timer \| Quests` toggle, presets, and **Enter Focus Lock** CTA). | App identity, clean dark OLED UI, no login or ads. | *"This is Monarch Focus v2.1, a local-first focus timer and planner. Here is the Focus screen."* |
| **0:07 – 0:14** | Tap the **Shield** bottom tab and tap the **Accessibility Lock Guard / Prominent Disclosure** button. | Entry point to the separate prominent disclosure inside Shield setup. | *"Accessibility Lock Guard is optional and off by default. Opening Shield shows the disclosure before Settings."* |
| **0:14 – 0:24** | Slowly scroll through the **entire prominent in-app disclosure modal** from top to bottom. Pause 2 seconds on the data-use section. | Exact wording: foreground package name only, active sessions only, zero data collected/transmitted/shared, `112`/calls allowed, non-blocking fallback. | *"The disclosure explains that only the foreground package name is checked on-device during active sessions, with zero data collected or shared."* |
| **0:24 – 0:32** | Tap **Not Now (Use Basic Pinning)**. Confirm the user returns cleanly to the Shield/Focus UI without being forced into Settings. Then re-open the disclosure. | Non-blocking decline path works seamlessly using Screen Pinning fallback. | *"Declining returns cleanly to the app using Screen Pinning. Users are never blocked."* |
| **0:32 – 0:40** | Tap **Agree & Open Settings**. Show the direct handoff to Android **Accessibility Settings → Monarch Focus**. Toggle the service **ON** and accept the system confirmation dialog. | Affirmative consent precedes the Android Settings launch; user manually grants permission. | *"Only after tapping Agree & Open Settings does the app open Accessibility Settings, where the user manually enables the guard."* |
| **0:40 – 0:51** | Return to **Monarch Focus**, start a short focus session (e.g., 15 min / demo), press Home or attempt to open another app (e.g., Chrome or a browser). | `FocusGuardService` detects the non-allowlisted foreground package and snaps cleanly back to `LockScreenActivity`. | *"During an active session, switching to another app immediately returns the user to the active focus screen."* |
| **0:51 – 1:00** | From `LockScreenActivity`, tap the **Phone / Dialer** or **112 Emergency** button (and/or receive an incoming call) to confirm calling works uninterrupted. End cleanly on the lock screen showing the emergency hold-exit button. | Emergency `112` dialer, standard dialer, and incoming calls are never blocked; deliberate exit exists. | *"Phone, incoming calls, and 112 emergency dialing remain completely unblocked during lock sessions."* |

### Video Recording Tips
- Turn on **Show taps** in Developer Options so consent taps are unmistakable.
- Keep system font size readable and avoid speeding up or trimming the disclosure scroll.
- Do **not** include personal contacts, real phone numbers, or unrelated notifications.

---

## 4. `FOREGROUND_SERVICE_SPECIAL_USE` Justifications

Monarch Focus declares **two** narrow, user-initiated `specialUse` foreground services in `app/src/main/AndroidManifest.xml`:

### 4a. `FocusTimerService` (Active Focus Session Timer)
```xml
<service
    android:name=".lock.FocusTimerService"
    android:exported="false"
    android:foregroundServiceType="specialUse">
    <property
        android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"
        android:value="User-initiated focus timer session and lock screen enforcement" />
</service>
```

**Ready-to-Paste Play Console Justification:**
> **Selected subtype:** User-initiated focus timer session and lock screen enforcement  
> **Justification:**  
> Monarch Focus runs user-initiated countdown focus sessions ranging from 1 to 240 minutes. Standard foreground service types (`mediaPlayback`, `location`, `dataSync`, `connectedDevice`, `phoneCall`, etc.) do not accurately describe a long-running local study/focus lock timer, and `shortService` is capped at 3 minutes — far shorter than typical 25- or 50-minute focus sessions.  
>
> `FocusTimerService` runs strictly while a user-initiated focus session is active, derives remaining time from wall-clock epoch timestamps (`targetEndEpochMs - System.currentTimeMillis()`) without holding a continuous wake lock, posts an ongoing countdown notification on channel `monarch_focus_timer` (`IMPORTANCE_LOW`; shows `"Strict Focus Lock · Calls & 112 only"` when Strict Lock is active) with a single-second update interval only when the displayed value changes, optionally restores Do Not Disturb (`ACCESS_NOTIFICATION_POLICY`) on finish/exit, records completion locally, sends a completion alert on `monarch_focus_complete` (`IMPORTANCE_HIGH`) plus a package-scoped broadcast, and calls `stopSelf()` immediately when the session finishes or is abandoned.

### 4b. `RingingAlertService` (User-Scheduled Ringing Task Reminder)
```xml
<service
    android:name=".lock.RingingAlertService"
    android:exported="false"
    android:foregroundServiceType="specialUse">
    <property
        android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"
        android:value="User-scheduled task reminder ringing alert" />
</service>
```

**Ready-to-Paste Play Console Justification:**
> **Selected subtype:** User-scheduled task reminder ringing alert  
> **Justification:**  
> Users can opt in to a **Ringing Alarm** toggle on individual scheduled tasks they create in Monarch Focus. When a scheduled reminder fires outside an active focus lock, `RingingAlertService` plays a looping alarm tone (`AudioAttributes.USAGE_ALARM`, falling back from `TYPE_ALARM` to `TYPE_NOTIFICATION`) with vibration and posts an `IMPORTANCE_HIGH` notification on channel `monarch_focus_ringing` with **Dismiss**, **Snooze 10m**, and **Start Focus** actions — **without** requesting `USE_FULL_SCREEN_INTENT` or `USE_EXACT_ALARM`. Playback is strictly capped by an automatic **60-second auto-stop coroutine**, releases media/vibrator resources cleanly in `onDestroy()`, and calls `stopSelf()` immediately upon dismissal, snooze, completion, or timeout.

---

## 5. `SCHEDULE_EXACT_ALARM`, SAF `.ics` Sync, Notification Suppression & Strict Lock Safety

### Exact Alarms (`SCHEDULE_EXACT_ALARM`)
- Used solely for **user-scheduled task reminders** and the optional daily **Morning Plan Digest** inside `ReminderScheduler`.
- On Android 12+ (API 31+), the app checks `AlarmManager.canScheduleExactAlarms()` first and exposes an opt-in shortcut to `Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM`.
- When exact alarm permission is **not** granted, `ReminderScheduler` gracefully falls back to `AlarmManager.setAndAllowWhileIdle(...)` — never crashing or throwing `SecurityException`.
- **`USE_EXACT_ALARM` is NOT requested**, as it is restricted by Google Play to dedicated alarm-clock, timer, and calendar apps.
- **`USE_FULL_SCREEN_INTENT` is NOT requested**, as it is restricted by Google Play to calling and alarm apps; ringing alerts use a high-priority notification with action buttons (`Dismiss`, `Snooze 10m`, `Start Focus`).
- `BootCompletedReceiver` reschedules incomplete task reminders and the morning digest after reboot only when `UserManager.isUserUnlocked` is true (Direct Boot safe).

### Google Calendar `.ics` Export / Import via SAF (`IcsCalendarCodec`)
- Uses Android's built-in **Storage Access Framework** (`ACTION_CREATE_DOCUMENT` / `ACTION_OPEN_DOCUMENT`) so the user picks the exact `.ics` file to save or import.
- **Zero storage permissions** (`READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`) and **zero calendar provider permissions** (`READ_CALENDAR`, `WRITE_CALENDAR`) are requested.
- Pure JVM RFC 5545 codec (`IcsCalendarCodec.kt`): CRLF line endings with 75-octet folding, supports `VEVENT` & `VTODO` blocks, skips malformed entries safely, caps imports at 500 tasks, and deduplicates by `(title, dateIso, startMinuteOfDay)` inside `FocusRepository.importTasks(...)`.

### Focus-Lock Notification Suppression
- When an `ACTION_TASK_REMINDER` fires while a focus session is active (`targetEndEpochMs > now`), `ReminderReceiver` **suppresses** the alert and automatically defers it to `targetEndEpochMs + 15_000L` so **only phone calls and `112` emergency access** interrupt an active focus session.
- `ACTION_MORNING_DIGEST` is likewise skipped/deferred during an active focus lock.

### Strict Lock (`No Early Stop`) Safety Confirmation
- Strict Lock is **off by default** (`strictModeDefault = false`) and requires an explicit **pre-lock confirmation dialog** before every strict session starts.
- While active, early-exit controls (10-second hold + PIN) are hidden until the countdown reaches `00:00`.
- **Emergency & telephony guarantee:** Incoming calls, standard `ACTION_DIAL` dialer access, and `112` emergency dialing remain **100% unblocked** in Strict Lock mode, matching standard sessions.

### Android 12+ Backup Exclusion & Manifest Hardening
- `android:allowBackup="false"` **and** `android:dataExtractionRules="@xml/data_extraction_rules"` are both configured in `app/src/main/AndroidManifest.xml`.
- `app/src/main/res/xml/data_extraction_rules.xml` explicitly excludes `sharedpref`, `database`, `file`, and `root` domains across both `<cloud-backup>` and `<device-transfer>` so local preferences, tasks/notes, and hashed PIN data never leave the device silently.
- Adaptive launcher icons live in `res/mipmap-anydpi/` (removing obsolete `-v26` qualifier) and include a monochrome vector layer (`res/drawable/ic_launcher_monochrome.xml`) for Android 13+ themed icons.

---

## 6. Data Safety Form Matrix (Play Console)

**Top-level answers for Monarch Focus `v2.1.0`:**
- **Does your app collect or share any of the required user data types?** → **No**
- **Is all of the user data collected by your app encrypted in transit?** → Not applicable (no user data is collected; optional static `remote_config.json` GET requests require `https://` only)
- **Do you provide a way for users to request that their data is deleted?** → Not applicable (all app data lives strictly on-device and is removed by clearing app storage or uninstalling)

| Play Console Data Category | Collected | Shared | Implementation Notes |
| --- | :---: | :---: | --- |
| Location (approximate / precise) | No | No | No location permissions or APIs used |
| Personal info (name, email, phone, IDs) | No | No | No accounts, sign-in, or profile forms |
| Financial info | No | No | Free v2.1.0; no IAP or billing SDK |
| Health and fitness | No | No | Not accessed |
| Messages (SMS / MMS / emails) | No | No | Not accessed |
| Photos and videos | No | No | Not accessed |
| Audio files | No | No | Not accessed (uses system alarm/notification ringtone URIs only) |
| Files and docs | No | No | Optional user-picked `.ics` import/export via Android Storage Access Framework only — no broad file scanning or upload |
| Calendar | No | No | Local-only in-app 14-day task calendar (`KEY_PLANNER_JSON`) + user-initiated `.ics` file export/import via SAF; never reads Android `CalendarProvider` or uploads events |
| Contacts | No | No | `READ_CONTACTS` not requested |
| App activity (interactions, installed apps) | No | No | `QUERY_ALL_PACKAGES` not requested; tasks, learning topics/notes, and session history stay strictly local on-device; `FocusGuardService` evaluates only the current foreground package name transiently in memory |
| Web browsing | No | No | Not accessed |
| App info and performance (crash logs, diagnostics) | No | No | No Firebase Crashlytics, Sentry, or analytics SDK included |
| Device or other IDs (AAID, IMEI, Android ID) | No | No | No Advertising ID or telemetry identifiers accessed |

### Note on Optional `remote_config.json` HTTPS Fetch
Monarch Focus includes a bundled offline seed (`app/src/main/assets/remote_config_default.json`, `latestVersionCode = 3`, `latestVersionName = "2.1.0"`). When a user explicitly supplies or checks an optional HTTPS `remote_config.json` feed URL, the app issues a plain, unauthenticated `HTTP GET` request over `https://` (5-second connect/read timeouts, 256 KB maximum payload, manual redirects up to 3 hops blocking HTTPS→HTTP downgrades) via `java.net.HttpURLConnection`.
- **Sent:** Zero user identifiers, zero cookies, zero tasks/calendar/learning notes, zero session history, zero PIN data, zero device telemetry.
- **Received:** Static JSON containing optional update metadata, original motivational quotes, and bonus themes validated strictly client-side.
- **Note:** As with any web request, the static hosting provider (e.g., GitHub Pages or Firebase Hosting) may process standard HTTP transport metadata (such as IP address) solely to serve the HTTPS response. Monarch Focus itself collects nothing.

---

## 7. Permission Audit Table

### Requested Permissions (`app/src/main/AndroidManifest.xml`)

| Permission / Declaration | Purpose | Play Risk Tier |
| --- | --- | --- |
| `FOREGROUND_SERVICE` | Runs `FocusTimerService` and `RingingAlertService` visibly while active | Normal |
| `FOREGROUND_SERVICE_SPECIAL_USE` | Declares API 34+ `specialUse` subtypes for active focus timer and 60s-capped ringing task reminder | Declaration required |
| `SCHEDULE_EXACT_ALARM` | Opt-in exact delivery of user-scheduled task reminders and morning digest (API 31+; falls back to `setAndAllowWhileIdle` if denied) | Special access (opt-in) |
| `POST_NOTIFICATIONS` | Displays countdown, completion, task reminder, ringing, and morning digest notifications (Android 13+) | Runtime (optional) |
| `RECEIVE_BOOT_COMPLETED` | `BootCompletedReceiver` restores active countdown, finalizes expired session, and reschedules unlocked task reminders after reboot/update | Normal |
| `INTERNET` | Optional user-triggered HTTPS `GET` fetch for `remote_config.json` themes/quotes | Normal |
| `ACCESS_NETWORK_STATE` | Safely checks connectivity before optional remote config fetch | Normal |
| `VIBRATE` | Tactile feedback on timer completion, ringing alerts, and emergency hold-to-exit interaction | Normal |
| `WAKE_LOCK` | Brief bounded completion pulse (5 s) to deliver completion alert reliably when screen is off — not held continuously during sessions | Normal |
| `ACCESS_NOTIFICATION_POLICY` | Opt-in Auto DND (Calls-Only) mode during active focus sessions; restores prior interruption filter afterwards | Special access (opt-in) |
| `<queries>` → `android.intent.action.DIAL` (`scheme="tel"`) | Allows checking/opening the system dialer for standard calls and `112` emergency dialing | Minimal scoped query |

*Component bind protections (not user permissions granted to the app):*
- `android.permission.BIND_ACCESSIBILITY_SERVICE` on `.lock.FocusGuardService` (ensures only Android OS can bind the service).
- `android.permission.BIND_DEVICE_ADMIN` on `.lock.FocusDeviceAdminReceiver` (optional uninstall protection with empty `<uses-policies />` — cannot wipe data, lock passwords, or trap users).

*Portrait lock & lint notes:* Both `.MainActivity` and `.ui.LockScreenActivity` retain `android:screenOrientation="portrait"` (product UX requirement for OLED focus ring layout) annotated with `tools:ignore="LockedOrientationActivity,DiscouragedApi"`, and API-gated attributes declare `tools:targetApi="27"` / `"31"`.

### Deliberately Excluded Sensitive Permissions

| Excluded Permission | Why It Is Deliberately NOT Requested |
| --- | --- |
| `USE_EXACT_ALARM` | Restricted to dedicated alarm-clock, timer, and calendar apps on Google Play. Monarch Focus uses opt-in `SCHEDULE_EXACT_ALARM` with graceful `setAndAllowWhileIdle` fallback instead. |
| `USE_FULL_SCREEN_INTENT` | Restricted on Android 14+/Google Play to calling and alarm apps. Ringing task reminders use an `IMPORTANCE_HIGH` notification with **Dismiss**, **Snooze 10m**, and **Start Focus** actions instead. |
| `READ_CALENDAR` / `WRITE_CALENDAR` | Google Calendar sync uses user-initiated `.ics` file export/import via Android Storage Access Framework — zero calendar provider permissions needed. |
| `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE` / `MANAGE_EXTERNAL_STORAGE` | SAF grants temporary, scoped URI access only to the single `.ics` file chosen by the user. |
| `CALL_PHONE` | Monarch Focus launches the system dialer with `Intent.ACTION_DIAL` (`tel:` / `tel:112`), so the user stays in control of placing calls; the app never initiates silent calls. |
| `READ_PHONE_STATE` | The app does not read telephony/IMEI identifiers or hook call state APIs. Incoming calls work naturally because core telecom, default dialer, and in-call UI packages are allowlisted in `CallAllowlist`. |
| `READ_CALL_LOG` | Monarch Focus has no need to access call history or caller numbers. |
| `READ_CONTACTS` | Monarch Focus never inspects user contacts. Opt-in Calls-Only DND relies on Android's native `NotificationManager.Policy` (`PRIORITY_CATEGORY_CALLS`, `PRIORITY_CATEGORY_REPEAT_CALLERS`, `PRIORITY_SENDERS_ANY` / `PRIORITY_SENDERS_STARRED`). |
| `QUERY_ALL_PACKAGES` | Monarch Focus does **not** enumerate installed apps. `<queries>` is scoped strictly to `ACTION_DIAL` (`tel:`), and `FocusGuardService` only inspects the single package name passed in `TYPE_WINDOW_STATE_CHANGED` against a fixed telecom/emergency allowlist plus `TelecomManager.defaultDialerPackage`. |

---

## 8. Brand & IP Safety Checklist

All **8 themes** (7 built-in + 1 remote feed bonus), rank ladders, colors, quotes, starter learning tracks (`Core Algorithms`, `Communication`, `Deep Craft`), task lists (`My Tasks`, `Study`, `Work`), adaptive/monochrome icons, and `landing/index.html` download page copy are **100% original** — zero copyrighted logos, character names, franchise titles, or ripped artwork.

| Theme ID | Display Name | Source | Palette (`bg` / `primary` / `secondary`) | Rank Ladder | IP Safety Verification |
| --- | --- | --- | --- | --- | --- |
| `shadow_monarch` | *Shadow Monarch* | Built-in | `#07090F` / `#38BDF8` / `#7C3AED` | `E-Rank` → `Shadow Monarch` | ✅ Original hunter-inspired ranks & quotes; no franchise logos or character names |
| `shinobi_ember` | *Shinobi Ember* | Built-in | `#0D0907` / `#FF6B1A` / `#FBBF24` | `Academy` → `Kage` | ✅ Original discipline-inspired ranks & quotes; generic historical/martial terminology only |
| `cursed_violet` | *Cursed Violet* | Built-in | `#080510` / `#A855F7` / `#EF4444` | `Grade 4` → `Domain Master` | ✅ Original focus-domain ranks & quotes; no character names or copyrighted emblems |
| `breath_of_dawn` | *Breath of Dawn* | Built-in | `#050D0D` / `#14B8A6` / `#F43F5E` | `Novice` → `Dawn Sovereign` | ✅ Original aqua/crimson-ink palette & discipline quotes; no copyrighted terms |
| `titan_emerald` | *Titan Emerald* | Built-in | `#080C0A` / `#10B981` / `#D4AF37` | `Cadet` → `Commander` | ✅ Original scout-regiment-inspired ranks & quotes; generic terminology only |
| `solar_horizon` | *Solar Horizon* | Built-in | `#090B14` / `#F59E0B` / `#3B82F6` | `Rookie` → `Solar King` | ✅ Original amber/cobalt palette & frontier quotes; no franchise names |
| `minimal_oled` | *Minimal OLED* | Built-in | `#000000` / `#E5E7EB` / `#64748B` | `Tier 1` → `Apex` | ✅ Generic geometric OLED aesthetic & minimal original copy |
| `blade_mist` | *Blade Mist* | Remote Config bonus | `#060B0E` / `#2DD4BF` / `#64748B` | `Fog Walker` → `Mist Sovereign` | ✅ Original mist/blade-inspired wording validated client-side before display |

### Additional IP & Store Listing Checks
- [x] Adaptive icon (`ic_launcher_foreground.xml` / `ic_launcher_background.xml`) and Android 13+ monochrome icon (`ic_launcher_monochrome.xml`) use an original geometric hexagonal seal vector.
- [x] Play Store title (`Monarch Focus`), `landing/index.html`, short description, and screenshots contain zero third-party trademarks or character names.
- [x] All bundled quotes (`remote_config_default.json` and `BuiltInThemes.kt`) and starter tracks are original motivational copy.
- [x] Privacy Policy URL (`docs/privacy_policy.md`) hosted publicly over HTTPS and linked in Play Console.
- [x] `android:allowBackup="false"` and `android:dataExtractionRules="@xml/data_extraction_rules"` block silent cloud backups and device transfers.
- [x] `android:usesCleartextTraffic="false"` blocks all plaintext HTTP traffic at the OS manifest level.
