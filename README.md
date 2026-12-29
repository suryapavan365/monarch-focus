# Monarch Focus

**Local-first, OLED-first Android focus lock timer, task & 14-day calendar planner, Google Calendar `.ics` sync, and spaced-repetition self-learning app with RPG progression and Play-Store-safe guardrails.**

- **Application ID:** `com.monarchfocus.app`
- **Version:** `2.1.0` (`versionCode = 3`)
- **Platform:** Native Android (Kotlin, Jetpack Compose, Material 3, Preferences DataStore)
- **SDK Targets:** `minSdk = 26` · `targetSdk = 35` · `compileSdk = 35`
- **Privacy:** Local-only storage · Zero ads · Zero analytics · Zero accounts

---

## Key Features (`v2.1.0`)

### Focus Lock & RPG Progression
- **Drift-Free Focus Timer:** `FocusTimerService` runs as a `specialUse` foreground service deriving remaining time from wall-clock epoch timestamps (`targetEndEpochMs - System.currentTimeMillis()`) with no continuous wake lock battery drain.
- **AuraTimerRing & OLED Lock Screen:** Fullscreen dark OLED lock screen (`LockScreenActivity`) with tabular countdowns, rotating original motivational quotes, animated radial AuraTimerRing, and 60fps transitions (with `Motion Animations` toggle in Shield).
- **Strict Lock (`No Early Stop`) Mode:** Optional toggle with an explicit pre-lock confirmation dialog. Hides emergency exit controls until `00:00` while **never** blocking incoming calls, standard dialer, or `112` emergency access.
- **Deliberate Standard Exit:** Non-strict sessions require a continuous **10-second press-and-hold** followed by your locally verified **salted SHA-256 PIN** (resets active streak and logs `ABANDONED`).
- **RPG Progression & Daily Quests:** Earn XP per completed focus session (duration bonuses + streak multiplier), `+20 XP` per completed task, and `+25 XP` per spaced-repetition review. Climb 7 theme-specific ranks and complete 3 daily quests (**First Trial**, **Iron Will**, **Unbroken Seal**).

### Tasks, 14-Day Calendar, Google Calendar `.ics` Sync & Self-Learning
- **Tasks List & 14-Day Calendar:** Organize lists (`My Tasks`, `Study`, `Work` + custom), priorities (`LOW`–`CRITICAL`), subtasks, recurring rules (`NONE` / `DAILY` / `WEEKLY`), and an interactive day-by-day hourly schedule (`06:00`–`23:00`). Tap **Focus ▶** on any task or slot to jump straight into a linked Focus Lock session.
- **Google Calendar `.ics` Export & Import (Zero Storage Permissions):** Export/import RFC 5545 `.ics` files (`VEVENT` & `VTODO`, CRLF + 75-octet folding, max 500 imported tasks, deduplicated by `(title, dateIso, startMinuteOfDay)`) via Android's **Storage Access Framework (SAF)** — requiring **zero** storage or `CalendarProvider` permissions.
- **Learn (Spaced-Repetition Tracker):** Starter and custom tracks (**Core Algorithms**, **Communication**, **Deep Craft**) with daily minute goals, session-linked takeaway notes, and an automatic `1d` → `3d` → `7d` → `Mastered` review queue.
- **Scheduled Reminders, Ringing Alerts & Morning Digest:** Opt-in `SCHEDULE_EXACT_ALARM` delivery (`setAndAllowWhileIdle` fallback if not granted — no `USE_EXACT_ALARM` or `USE_FULL_SCREEN_INTENT`), Play-safe `RingingAlertService` (looping alarm audio + vibration, **60s auto-stop**, **Dismiss** / **Snooze 10m** / **Start Focus**), and optional daily Morning Plan Digest.
- **Focus-Lock Notification Suppression:** Scheduled task reminders and morning digests automatically defer until `targetEndEpochMs + 15_000 ms` during an active focus lock so **only phone calls interrupt**.

### Safety, Privacy & Customization
- **Uninterrupted Calls & `112` Emergency Access:** Quick **Phone / Dialer** (`ACTION_DIAL`) and **112 Emergency** buttons stay accessible on the lock screen; incoming calls and default dialer/in-call UI packages are always allowlisted.
- **Opt-In Auto DND (Calls-Only):** Automatically switches Do Not Disturb to Priority calls-only mode during focus sessions and restores the previous interruption filter on finish/exit.
- **Play-Store-Compliant Lock Guard:** Optional `FocusGuardService` (`isAccessibilityTool="false"`, `canRetrieveWindowContent="false"`) gated behind a separate prominent in-app disclosure with affirmative consent. Declining gracefully falls back to Android Screen Pinning (`startLockTask()`).
- **Backup & Transfer Protection + Themed Icon:** `android:allowBackup="false"` paired with `res/xml/data_extraction_rules.xml` blocks automatic cloud backups and device transfers; Android 13+ monochrome adaptive icon (`res/drawable/ic_launcher_monochrome.xml`) lives in `res/mipmap-anydpi/`.
- **Optional Uninstall Protection & Reboot Recovery:** Minimal `FocusDeviceAdminReceiver` (`<uses-policies />` only) prevents accidental uninstalls; `BootCompletedReceiver` restores active sessions, finalizes expired ones, and reschedules unlocked task reminders after restarts.
- **Optional Remote Theme & Quote Feed:** Bundled offline `remote_config_default.json` plus optional HTTPS `remote_config.json` fetching with strict client-side schema, size (256 KB), timeout (5 s), redirect-downgrade, and `#RRGGBB` hex validation.

---

## 5-Tab Navigation Layout

| Tab | Sub-Views / Contents |
| --- | --- |
| **Focus** | `Timer \| Quests` toggle — Rank/XP bar, live AuraTimerRing, presets (`15m`/`25m`/`50m`/`Custom 1–240m`), Strict Lock toggle, **Enter Focus Lock**, plus Daily Quests, stats & session history |
| **Tasks** | `List \| Calendar` toggle — List chips, **Export `.ics` / Import `.ics`** (SAF), Quick-Add composer, priority/repeat/reminder/ringing toggles, subtasks, 14-day horizontal date strip, `06:00`–`23:00` hourly slots, **Focus ▶** links |
| **Learn** | Topic cards with daily goal rings/bars, Add Topic, Takeaway Notes, and `1d`/`3d`/`7d`/`Mastered` spaced-repetition review queue (`+25 XP`) |
| **Themes** | **7 built-in themes** + remote feed **Check for Theme Updates** (unlocks bonus *Blade Mist* theme — **8 total**) |
| **Shield** | Emergency PIN setup, Prominent Accessibility Disclosure, Notifications, Exact Alarms (`SCHEDULE_EXACT_ALARM`), Auto DND (Calls-Only), Morning Plan Digest, Motion Animations, Uninstall Protection, Remote Feed URL (`v2.1.0`) |

---

## Themes & Remote Feed (8 Total)

All **7 built-in themes** and the remote *Blade Mist* bonus pack are **100% original** with zero copyrighted logos, character names, or franchise trademarks.

| Theme ID | Name | Source | Background | Primary | Secondary | Rank Ladder |
| --- | --- | --- | --- | --- | --- | --- |
| `shadow_monarch` | Shadow Monarch | Built-in | `#07090F` | `#38BDF8` | `#7C3AED` | `E-Rank` → `Shadow Monarch` |
| `shinobi_ember` | Shinobi Ember | Built-in | `#0D0907` | `#FF6B1A` | `#FBBF24` | `Academy` → `Kage` |
| `cursed_violet` | Cursed Violet | Built-in | `#080510` | `#A855F7` | `#EF4444` | `Grade 4` → `Domain Master` |
| `breath_of_dawn` | Breath of Dawn | Built-in | `#050D0D` | `#14B8A6` | `#F43F5E` | `Novice` → `Dawn Sovereign` |
| `titan_emerald` | Titan Emerald | Built-in | `#080C0A` | `#10B981` | `#D4AF37` | `Cadet` → `Commander` |
| `solar_horizon` | Solar Horizon | Built-in | `#090B14` | `#F59E0B` | `#3B82F6` | `Rookie` → `Solar King` |
| `minimal_oled` | Minimal OLED | Built-in | `#000000` | `#E5E7EB` | `#64748B` | `Tier 1` → `Apex` |
| `blade_mist` | Blade Mist | Remote Feed | `#060B0E` | `#2DD4BF` | `#64748B` | `Fog Walker` → `Mist Sovereign` |

---

## Architecture

```mermaid
flowchart TD
    UI["Compose UI Layer\nMainActivity · LockScreenActivity\n(Focus · Tasks · Learn · Themes · Shield)"]
    CORE["Core Layer (com.monarchfocus.app.core)\nThemeSpec · BuiltInThemes (7) · ProgressionEngine\nPlannerEngine · IcsCalendarCodec · PlannerModels\nPinHasher · RemoteConfigRepository · FocusRepository"]
    STORE["Preferences DataStore\n(monarch_focus_prefs · allowBackup=false\ndata_extraction_rules.xml)"]
    LOCK["Lock & Alarm Engine (com.monarchfocus.app.lock)\nFocusTimerService · FocusGuardService\nReminderScheduler · ReminderReceiver · RingingAlertService\nDndController · LockHelper · CallAllowlist\nBootCompletedReceiver · FocusDeviceAdminReceiver"]
    OS["Android OS\nScreen Pinning · Accessibility · DND · SAF (.ics)\nAlarmManager · Telecom / Dialer (ACTION_DIAL tel: / 112)"]
    FEED["Optional Static HTTPS Host\nremote_config.json (GET, <=256 KB)"]

    UI --> CORE
    UI --> LOCK
    CORE --> STORE
    LOCK --> CORE
    LOCK --> OS
    CORE -. "Optional HTTPS GET\n(fallback: assets/remote_config_default.json)" .-> FEED
```

---

## Project Structure

```text
monarch-focus/
├── .gitignore
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── assets/
│       │   │   └── remote_config_default.json
│       │   ├── java/com/monarchfocus/app/
│       │   │   ├── MainActivity.kt
│       │   │   ├── core/
│       │   │   │   ├── data/FocusRepository.kt
│       │   │   │   ├── model/{FocusModels,PlannerModels}.kt
│       │   │   │   ├── planner/{PlannerEngine,IcsCalendarCodec}.kt
│       │   │   │   ├── progression/ProgressionEngine.kt
│       │   │   │   ├── remote/{RemoteConfigModels,RemoteConfigRepository}.kt
│       │   │   │   ├── security/PinHasher.kt
│       │   │   │   └── theme/{ThemeSpec,BuiltInThemes}.kt
│       │   │   ├── lock/
│       │   │   │   ├── BootCompletedReceiver.kt
│       │   │   │   ├── CallAllowlist.kt
│       │   │   │   ├── DndController.kt
│       │   │   │   ├── FocusDeviceAdminReceiver.kt
│       │   │   │   ├── FocusGuardService.kt
│       │   │   │   ├── FocusTimerService.kt
│       │   │   │   ├── LockHelper.kt
│       │   │   │   ├── ReminderReceiver.kt
│       │   │   │   ├── ReminderScheduler.kt
│       │   │   │   └── RingingAlertService.kt
│       │   │   └── ui/
│       │   │       ├── LockScreenActivity.kt
│       │   │       ├── MonarchApp.kt
│       │   │       ├── MonarchViewModel.kt
│       │   │       ├── components/HudComponents.kt
│       │   │       ├── screens/ (Home, Tasks, Learn, Themes, Stats, LockSetup, LockScreenUi)
│       │   │       └── theme/MonarchTheme.kt
│       │   └── res/
│       │       ├── drawable/ (ic_launcher_background, ic_launcher_foreground, ic_launcher_monochrome)
│       │       ├── mipmap-anydpi/ (ic_launcher, ic_launcher_round)
│       │       ├── values/ (strings.xml, colors.xml, themes.xml)
│       │       └── xml/ (focus_guard_accessibility_config, device_admin_policies, data_extraction_rules)
│       └── test/java/com/monarchfocus/app/
│           ├── core/ (ProgressionEngineTest, PlannerEngineTest, IcsCalendarCodecTest, PinHasherTest, RemoteConfigValidatorTest)
│           └── lock/ (CallAllowlistTest, ReminderSchedulerTest)
├── landing/
│   └── index.html
├── preview/
│   └── monarch_focus_preview.html
├── remote_config/
│   ├── remote_config.json
│   └── remote_config.schema.json
├── docs/
│   ├── play_store_compliance.md
│   └── privacy_policy.md
└── README.md
```

---

## Prerequisites

- **JDK:** 17 or 21 (project compiles to Java 17 bytecode)
- **Android SDK:** API 35 (`compileSdk = 35`, `targetSdk = 35`, Build-Tools 35.x)
- **Gradle:** 8.8 on `PATH` (no `gradlew` wrapper binary is checked into this workspace; run `gradle` directly)
- **ADB:** Android Platform-Tools (`adb`) for physical device installation

---

## Build, Test & Lint Commands

Run from `/home/antigravity/monarch-focus`:

```bash
# Run pure JVM unit tests (core + planner + .ics codec + lock engines)
gradle testDebugUnitTest

# Build debug APK
gradle assembleDebug

# Run Android lint checks
gradle lintDebug
```

Debug APK output path:

```text
app/build/outputs/apk/debug/app-debug.apk
```

---

## Physical Phone Install & Testing Guide

1. Enable **Developer Options** and **USB Debugging** on your Android phone (Android 8.0 / API 26+).
2. Connect via USB and confirm visibility:
   ```bash
   adb devices
   ```
3. Install (or reinstall preserving local data):
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
4. Manual verification checklist:
   - **Emergency PIN:** Open **Shield** and set a 4–24 character PIN. Verify wrong PIN rejects cleanly during emergency exit.
   - **Disclosure Decline Path:** Open **Prominent Accessibility Disclosure**, scroll fully, and tap **Not Now (Use Basic Pinning)**. Confirm focus sessions launch with Screen Pinning.
   - **Disclosure Agree Path:** Re-open disclosure, tap **Agree & Open Settings**, toggle **Monarch Focus** ON in Android Accessibility Settings, start a focus session, and verify switching to another app returns to `LockScreenActivity`.
   - **Calling & `112` Safety:** From `LockScreenActivity`, tap **Phone / Dialer** and **112 Emergency**, and test receiving an incoming call during an active session (both standard and Strict Lock).
   - **Strict Lock Mode:** Enable **Strict Lock · Calls Only**, confirm the pre-lock warning dialog, verify early-exit controls stay hidden until `00:00`, and verify calling/`112` still work.
   - **Tasks, Calendar & `.ics` Sync:** Create a timed task, export via **Export `.ics`**, import it into Google Calendar (or re-import via **Import `.ics`**) to verify SAF picker flow and deduplication.
   - **Reminders & Focus Deferral:** Enable **Reminder** + **Ringing Alarm** on a task; test outside Focus Lock (**Dismiss** / **Snooze 10m** / **Start Focus** / 60s auto-stop) and verify it defers until `targetEndEpochMs + 15 s` when a Focus Lock is running.
   - **Learn Spaced Repetition:** Add a takeaway note under a topic, mark it reviewed (`+25 XP`), and confirm the interval advances (`1d` → `3d` → `7d` → `Mastered`).
   - **Auto DND Restore:** Enable **Auto DND (Calls-Only)**, grant policy access, run a session, and confirm your original DND filter is restored on completion/abandonment.
   - **10-Second Hold Exit:** In a standard session, confirm releasing early snaps progress back, holding the full 10 seconds opens the PIN prompt, and entering the right PIN logs `ABANDONED` and resets your streak.
   - **Reboot Recovery:** Reboot mid-session and confirm `BootCompletedReceiver` restores the running countdown (or finalizes an expired session) and reschedules reminders after unlock.

---

## Optional: Device Owner True Kiosk Lockdown (`adb`)

> [!CAUTION]
> **Power-user / spare-device option only — NOT required for normal use or Google Play Store installation.**  
> Activating Device Owner grants Android enterprise-level lock-task authority (`dpm`). On modern Android releases, **uninstalling the app is blocked** and `dpm remove-active-admin` may be **refused on non-`testOnly` release builds**, meaning **removing Device Owner can require a full factory reset**. Always back up your data first and never enable this on your primary daily phone unless you are certain you want managed kiosk lockdown.

### Prerequisites
- USB Debugging enabled and `adb devices` authorized.
- **No Google, work, or other user accounts** currently signed in on the device (Android blocks `set-device-owner` if accounts exist; remove accounts temporarily in Settings or use a freshly reset spare device).

### Enable Device Owner
```bash
adb shell dpm set-device-owner com.monarchfocus.app/.lock.FocusDeviceAdminReceiver
```

Verify active owners:
```bash
adb shell dpm list-owners
```

### Remove Device Owner
On debug/`testOnly` builds, you may be able to clear the admin via:
```bash
adb shell dpm remove-active-admin com.monarchfocus.app/.lock.FocusDeviceAdminReceiver
```

If Android rejects `remove-active-admin` (standard behavior for non-`testOnly` production builds), the **only** way to remove Device Owner without an in-app `clearDeviceOwnerApp()` escape hatch is **Settings → System → Reset options → Erase all data (factory reset)**.

---

## Download Landing Page (`landing/index.html`)

Monarch Focus includes a standalone, zero-build-step dark OLED download page at:

```text
landing/index.html
```

It features a live interactive **8-theme tint switcher** (all 7 built-in palettes + *Blade Mist*), hexagonal crystal hero emblem, 6-card feature grid, theme gallery, 3-step Android install guide, and direct links to `preview/monarch_focus_preview.html`, `docs/privacy_policy.md`, and `docs/play_store_compliance.md`.

### Swapping in a GitHub Release APK URL
By default, the **Download Android APK (v2.1.0)** button (`id="apk-download-btn"`) points to the local build output (`../app/build/outputs/apk/debug/app-debug.apk`). When publishing a signed release on GitHub Releases:

1. Upload your signed release APK (e.g., `monarch-focus-v2.1.0.apk`) to a GitHub Release tag (e.g., `v2.1.0`).
2. Update `href` on `<a id="apk-download-btn" ...>` inside `landing/index.html`:
   ```html
   href="https://github.com/<owner>/<repo>/releases/latest/download/monarch-focus-v2.1.0.apk"
   ```
3. Publish the repository via **GitHub Pages** (or Firebase Hosting) so `landing/index.html` and `docs/privacy_policy.md` are served over HTTPS.

---

## Live `remote_config.json` Hosting Guide

Monarch Focus works fully offline using `app/src/main/assets/remote_config_default.json`. To serve live theme packs, motivational quotes, or update notices:

1. Edit `remote_config/remote_config.json` and validate it against `remote_config/remote_config.schema.json`:
   ```bash
   python3 -c 'import json; json.load(open("remote_config/remote_config.json")); print("Valid JSON")'
   ```
2. Host `remote_config/remote_config.json` over **HTTPS** on a static host:
   - **GitHub Pages:** Publish the file in a repository with Pages enabled (e.g., `https://<user>.github.io/<repo>/remote_config.json`).
   - **Firebase Hosting:** Place the file under `public/remote_config.json` and run `firebase deploy --only hosting`.
3. Paste the exact `https://` URL into the app's remote feed setting (**Themes → Check for Theme Updates**).

Client validation guardrails (`RemoteConfigValidator` / `RemoteConfigRepository`):
- Rejects non-`https://` `updateUrl` values (`android:usesCleartextTraffic="false"` is also enforced in the manifest).
- Enforces `5 s` connect/read timeouts, a `256 KB` payload ceiling, and manual redirect handling (up to 3 hops) that blocks HTTPS→HTTP downgrades.
- Validates `#RRGGBB` hex colors, trims/caps strings, and requires `>= 7` non-blank rank titles per theme.
- Safely skips invalid or built-in-colliding individual themes without crashing or disrupting built-in themes.

---

## Google Play Release Signing Guide

Never commit keystores, passwords, or `keystore.properties` into Git.

1. Generate an upload keystore **outside** the repository directory:
   ```bash
   mkdir -p ~/.android-keys
   keytool -genkeypair -v \
     -keystore ~/.android-keys/monarch-focus-upload.jks \
     -keyalg RSA -keysize 4096 -validity 10000 \
     -alias monarch_focus_upload
   ```
2. Back up the `.jks` file and passwords in a secure password manager.
3. Add untracked signing configuration (either via environment variables or an untracked `keystore.properties` ignored in `.gitignore`):
   ```properties
   storeFile=/absolute/path/to/monarch-focus-upload.jks
   storePassword=YOUR_STORE_PASSWORD
   keyAlias=monarch_focus_upload
   keyPassword=YOUR_KEY_PASSWORD
   ```
4. Wire `signingConfigs.release` in `app/build.gradle.kts` to read from `keystore.properties` or environment variables (leaving release unsigned when absent), then build the Play Store App Bundle:
   ```bash
   gradle bundleRelease
   ```
5. Verify the release bundle signature before uploading to Google Play Console (with Play App Signing enabled):
   ```bash
   jarsigner -verify -verbose -certs app/build/outputs/bundle/release/app-release.aab
   ```

---

## Interactive Browser Preview

Open the self-contained HTML preview directly in any desktop or mobile browser (zero build step, works offline):

```text
preview/monarch_focus_preview.html
```

It showcases the 5-tab `v2.1.0` layout (`Focus` with `Timer | Quests`, `Tasks` with `List | Calendar` + `.ics` Export/Import, `Learn` spaced-repetition queue, `Themes` with **7 built-in + remote *Blade Mist* unlock = 8 total**, and `Shield`), simulated Ringing Task Reminder (**Test Alarm**) with Lock-screen deferral, **Strict Lock · Calls Only** toggle & confirmation modal, simulated dialer / `112` / incoming call flow, 10-second continuous hold-to-exit + PIN verification (demo default PIN: `1234`), and 60fps transitions/celebrations.

---

## Play Store Compliance & Privacy

- [Google Play Store Compliance Packet](docs/play_store_compliance.md) — `AccessibilityService` checklist, ready-to-paste Console declarations, 60-second review video script, `FOREGROUND_SERVICE_SPECIAL_USE` justifications (`FocusTimerService` & `RingingAlertService`), `SCHEDULE_EXACT_ALARM` / SAF `.ics` / suppression / Strict Lock / `data_extraction_rules.xml`, Data Safety matrix, permission audit, and brand/IP checklist.
- [Privacy Policy](docs/privacy_policy.md) — Plain-English privacy policy ready to publish on GitHub Pages, Firebase Hosting, or your website.
