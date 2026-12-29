# Privacy Policy — Monarch Focus

**App:** Monarch Focus (`com.monarchfocus.app`, `v2.1.0`)  
**Effective Date:** December 28, 2026  
**Last Updated:** December 29, 2026  
**Contact:** `[your-email@example.com]`  

Monarch Focus is built to be **local-first, private by design, and free of ads, analytics, and user accounts**. This Privacy Policy explains in plain English what information the app stores on your device, what optional Android permissions do, and what happens when you choose to export/import `.ics` calendar files or check for optional theme/quote updates.

---

## 1. Summary at a Glance

- **No account required.** We do not collect your name, email address, phone number, or login credentials.
- **No tracking or ads.** Monarch Focus contains zero advertising SDKs, analytics trackers, or crash-reporting services.
- **No data collection or sale.** Your focus sessions, tasks, 14-day calendar schedule, self-learning notes, reminder alarms, streaks, XP, quests, and settings stay strictly on your device.
- **Cloud backups & transfers disabled.** Both `allowBackup="false"` and `data_extraction_rules.xml` are configured to exclude all `sharedpref`, `database`, `file`, and `root` paths from automatic cloud backups and device-to-device transfers.

---

## 2. Information Stored Locally on Your Device

To power Monarch Focus, the app stores the following data solely inside Android Preferences DataStore (`monarch_focus_prefs`) on your device:

- **Focus sessions & progression:** Active session state (session ID, start/end timestamps, duration, label, theme ID, Strict Lock flag, optional linked task/topic IDs, and DND state), total XP, current/best streak, daily quest claim keys, completion counts, and up to your 100 most recent session records.
- **Tasks & 14-day calendar:** Task titles, notes, lists (such as `My Tasks`, `Study`, `Work`, or custom lists), due dates, hourly calendar slots, durations, priorities, repeat rules (`NONE`/`DAILY`/`WEEKLY`), subtasks, completion status, and reminder/ringing preferences.
- **Self-learning & spaced repetition:** Learning topics (such as `Core Algorithms`, `Communication`, `Deep Craft`, or custom tracks), daily minute goals, total logged minutes, and takeaway notes with review stages (`DAY_1`, `DAY_3`, `DAY_7`, `MASTERED`).
- **App preferences:** Selected theme (across 7 built-in palettes plus optional remote *Blade Mist*), onboarding status, disclosure consent flag, Auto DND toggle, morning digest schedule, motion animation preference, strict-mode default, and any optional remote feed URL you enter.
- **Cached remote config:** Optional cached `remote_config.json` themes/quotes if fetched.

None of this data is uploaded to the developer or any third party.

---

## 3. Google Calendar `.ics` Export & Import (Storage Access Framework)

If you choose to export or import tasks as a standard `.ics` calendar file (compatible with Google Calendar and other RFC 5545 calendar apps):

- Monarch Focus uses Android's built-in **Storage Access Framework** (the system file picker) so you explicitly choose the exact destination or input file.
- The app never requests broad storage permissions (`READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`) or direct Android calendar access (`READ_CALENDAR`, `WRITE_CALENDAR`).
- Exported/imported `.ics` files are processed strictly locally on your device (`IcsCalendarCodec`); imported files are capped at 500 tasks and deduplicated locally. Nothing is transmitted to any developer server.

---

## 4. Emergency Exit PIN

If you configure an emergency exit PIN for early exit during standard (non-strict) focus sessions:

- Your PIN is **never stored in plain text**.
- It is hashed locally on your device using **SHA-256** combined with a randomly generated **16-byte cryptographic salt** (`java.security.SecureRandom`), and verified using constant-time comparison.
- Neither the plaintext PIN nor the hash ever leaves your device.

If you opt in to **Strict Lock (`No Early Stop`)** after confirming the pre-lock prompt, early exit controls remain hidden until the timer hits `00:00`, while phone calls and `112` emergency dialing always remain unblocked.

---

## 5. Optional Android `AccessibilityService` (`FocusGuardService`)

Monarch Focus offers an optional Lock Guard powered by Android's `AccessibilityService` API (`android:isAccessibilityTool="false"`). It is **off by default** and is only requested after you read a separate prominent in-app disclosure and tap **Agree & Open Settings**.

- **What it accesses:** Only the active foreground app package name (`event.packageName`) from `TYPE_WINDOW_STATE_CHANGED` events (plus `event.className` solely to distinguish System UI Recents/overview from transient overlays) while a focus session you started is actively running.
- **What it cannot access:** `android:canRetrieveWindowContent="false"` is enforced in the app's system configuration. Monarch Focus **cannot** read screen text, messages, passwords, keystrokes, view contents, or notifications.
- **How it is used:** Checked strictly in memory on your device against a small local allowlist (Monarch Focus itself, your default phone dialer, OEM in-call/telecom screens, and emergency dialer `112`) so non-allowlisted apps return you to the active focus screen while incoming calls and emergency dialing stay unblocked.
- **Storage & sharing:** Package names are **never stored, logged, transmitted, collected, or shared**.
- **Declining or turning it off:** If you decline the disclosure (**Not Now (Use Basic Pinning)**), Monarch Focus still works using Android Screen Pinning. You can disable the service anytime in **Android Settings → Accessibility → Monarch Focus**.

---

## 6. Local Task Reminders, Ringing Alerts & Optional Exact Alarms (`SCHEDULE_EXACT_ALARM`)

Task reminders, optional ringing alerts, and the optional daily **Morning Plan Digest** are scheduled entirely on your device using Android's `AlarmManager`:

- **Zero server involvement:** Your reminder times, task titles, and schedules never leave your device.
- **Exact alarms are optional:** On Android 12+ (API 31+), `SCHEDULE_EXACT_ALARM` is used only if granted; otherwise Monarch Focus automatically falls back to `setAndAllowWhileIdle` without crashing.
- **Ringing alerts are bounded:** User-enabled ringing alerts (`RingingAlertService`) use your device's default alarm/notification sound URI, post an `IMPORTANCE_HIGH` notification with **Dismiss**, **Snooze 10m**, and **Start Focus** actions, and auto-stop after **60 seconds**.
- **Focus-lock suppression:** If a task reminder or morning digest triggers while a focus session is active, Monarch Focus suppresses it and automatically defers delivery until 15 seconds after the session ends so only phone calls interrupt.
- **Direct Boot safety:** On device restart, reminders are rescheduled only after your device is unlocked.

---

## 7. Optional Do Not Disturb (DND) Policy Access

If you enable **Auto DND (Calls-Only)**, Monarch Focus requests Android's `ACCESS_NOTIFICATION_POLICY` special access:

- While a focus session is active, the app switches Do Not Disturb to Priority mode allowing calls (including repeat callers) through.
- When the session finishes, is abandoned, or expires after reboot, Monarch Focus restores your previous interruption filter.
- This permission does **not** grant access to your contacts, call logs, or message contents.

---

## 8. Optional Device Administrator (Uninstall Protection)

If you opt in to **Uninstall Protection** in the Shield tab, Monarch Focus asks to activate a minimal Android Device Administrator receiver (`FocusDeviceAdminReceiver`) declaring **zero** administrative policies (`<uses-policies />`):

- It exists solely to display a confirmation prompt and reminder before accidental uninstallation.
- It **cannot** wipe your device, lock your screen password, read device data, or prevent you from disabling it.
- You can turn it off at any time in **Android Settings → Security → Device admin apps** (or via **Shield**).

---

## 9. Optional Remote Theme & Quote Feed (`remote_config.json`)

Monarch Focus ships with a built-in offline config (`remote_config_default.json`). Checking for bonus themes (such as *Blade Mist*) or updated focus quotes is completely optional and uses a plain HTTPS `GET` request to a static `remote_config.json` file:

- **What Monarch Focus sends:** No account ID, no advertising ID, no cookies, no tasks/calendar/learning notes, no focus history, no PIN, and no analytics payload.
- **Validation:** Only `https://` URLs are accepted (with manual redirects blocking HTTPS→HTTP downgrades), responses are capped at 256 KB with 5-second timeouts, and all theme colors/fields are validated on-device before being applied.
- **Host transport metadata:** When your device fetches a file over the internet, the static hosting provider serving that URL (for example, GitHub Pages or Firebase Hosting) may temporarily process standard network metadata such as your IP address or user-agent in order to deliver the HTTPS response, under that provider's own privacy policy.

---

## 10. Permissions We Deliberately Do Not Use

Monarch Focus does **not** request `USE_EXACT_ALARM`, `USE_FULL_SCREEN_INTENT`, `READ_CALENDAR`, `WRITE_CALENDAR`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`, `READ_CONTACTS`, `READ_CALL_LOG`, `READ_PHONE_STATE`, `CALL_PHONE`, `QUERY_ALL_PACKAGES`, location, camera, microphone, or SMS.

---

## 11. Data Retention and Deletion

Because all app data is stored locally on your device, you remain in full control at all times:

- **Delete all data:** Clear Monarch Focus storage in **Android Settings → Apps → Monarch Focus → Storage → Clear storage**, or simply uninstall the app.
- **Revoke optional access:** Turn off Accessibility Lock Guard, Alarms & reminders, Do Not Disturb access, Notifications, or Device Admin anytime in Android Settings.

---

## 12. Children's Privacy

Monarch Focus is not directed to children under 13 (or the applicable minimum digital consent age in your jurisdiction). Because the app does not collect personal information or maintain external servers/accounts, we do not knowingly collect personal information from children or anyone else.

---

## 13. Security & Changes to This Policy

We follow data-minimization practices including disabling automatic cloud backups and device transfers (`allowBackup="false"` + `data_extraction_rules.xml`), blocking unencrypted HTTP traffic at the manifest level (`usesCleartextTraffic="false"`), using salted SHA-256 hashing for local PINs, enforcing HTTPS-only remote config fetches, and avoiding third-party tracking SDKs.

If this Privacy Policy is updated in a future release (for example, if cloud sync or optional accounts are ever introduced), we will post the revised version at this URL and update the **Last Updated** date above.

---

## 14. Contact

If you have questions, privacy requests, or compliance inquiries regarding Monarch Focus, contact:

- **Publisher:** `[Developer or Organization Name]`
- **Email:** `[your-email@example.com]`
- **Package Name:** `com.monarchfocus.app`
