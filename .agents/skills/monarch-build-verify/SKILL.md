---
name: monarch-build-verify
description: >-
  Builds, unit-tests, lints, and audits the Monarch Focus Android app and
  remote_config files. Use after modifying Kotlin, Manifest, Gradle, resource,
  or remote_config files in /home/antigravity/monarch-focus/.
---

# Monarch Focus Build & Verification Runbook

## Steps

1. **Try standard Gradle first** inside `/home/antigravity/monarch-focus/`:
   `gradle testDebugUnitTest assembleDebug lintDebug --no-daemon`
2. **If `repo.maven.apache.org` returns HTTP 429**, write a temporary scratch init script *outside* the repository (never edit `settings.gradle.kts`):
   - Keep `google()` first.
   - Add `https://maven.aliyun.com/repository/central/` before `mavenCentral()` for plugin and dependency resolution.
   - Re-run with `--init-script <scratch_path>/maven_mirror.init.gradle`.
3. **Verify APK hygiene:**
   - Run `/opt/android-sdk/build-tools/35.0.0/aapt2 dump permissions app/build/outputs/apk/debug/app-debug.apk`.
   - Confirm none of `CALL_PHONE`, `READ_PHONE_STATE`, `READ_CALL_LOG`, `READ_CONTACTS`, `QUERY_ALL_PACKAGES`, `USE_EXACT_ALARM`, or `USE_FULL_SCREEN_INTENT` appear.
   - Confirm binary manifest keeps `allowBackup=false`, `usesCleartextTraffic=false`, `isAccessibilityTool=false`, `canRetrieveWindowContent=false`, and `foregroundServiceType=specialUse`.
4. **Validate config & hygiene:**
   - Validate `remote_config/remote_config.json` against `remote_config/remote_config.schema.json` and confirm byte-equality with `app/src/main/assets/remote_config_default.json`.
   - Scan `app/src/` and `remote_config/` for copyrighted franchise/character names, `TODO`, and `FIXME`.
