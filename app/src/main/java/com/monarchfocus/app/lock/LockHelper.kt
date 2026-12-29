package com.monarchfocus.app.lock

import android.app.Activity
import android.app.ActivityManager
import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import java.util.Locale

/**
 * Shared utilities for screen pinning, emergency/phone dialing, optional system shield checks,
 * lock screen navigation, and tabular countdown formatting.
 */
object LockHelper {

    const val EMERGENCY_NUMBER: String = "112"
    const val LOCK_SCREEN_ACTIVITY_CLASS: String = "com.monarchfocus.app.ui.LockScreenActivity"

    private const val DEVICE_ADMIN_EXPLANATION: String =
        "Helps prevent accidental uninstallation during an active focus session. " +
            "You can disable this anytime in Shield Setup or Android Settings."

    /**
     * Attempts to enter Android screen pinning (Lock Task mode) for [activity].
     * Skips pinning if the keyguard is currently locked or the activity is finishing/destroyed.
     */
    fun startPinning(activity: Activity): Boolean {
        if (activity.isFinishing || activity.isDestroyed) {
            return false
        }
        if (isDeviceKeyguardLocked(activity)) {
            return false
        }
        if (isInLockTaskMode(activity)) {
            return true
        }
        return try {
            activity.startLockTask()
            true
        } catch (_: IllegalArgumentException) {
            false
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalStateException) {
            false
        }
    }

    /**
     * Safely exits Android screen pinning (Lock Task mode) if currently active.
     */
    fun stopPinning(activity: Activity) {
        if (!isInLockTaskMode(activity)) {
            return
        }
        try {
            activity.stopLockTask()
        } catch (_: IllegalArgumentException) {
            // Activity was not in lock task mode.
        } catch (_: SecurityException) {
            // Caller no longer permitted to stop lock task mode.
        } catch (_: IllegalStateException) {
            // Activity window state transitioned concurrently.
        }
    }

    /**
     * Returns true if the task is currently in pinned or lock-task mode.
     */
    fun isInLockTaskMode(context: Context): Boolean {
        val activityManager = context.getSystemService(ActivityManager::class.java) ?: return false
        return try {
            activityManager.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
        } catch (_: RuntimeException) {
            false
        }
    }

    /**
     * Returns true when the device keyguard is actively locked.
     */
    fun isDeviceKeyguardLocked(context: Context): Boolean {
        val keyguardManager = context.getSystemService(KeyguardManager::class.java) ?: return false
        return try {
            keyguardManager.isDeviceLocked
        } catch (_: RuntimeException) {
            false
        }
    }

    /**
     * Opens the system phone dialer with an empty number using [Intent.ACTION_DIAL]
     * (does not require CALL_PHONE permission).
     */
    fun launchPhoneDialer(context: Context) {
        launchDialIntent(context, Uri.parse("tel:"))
    }

    /**
     * Opens the system phone dialer pre-filled with [EMERGENCY_NUMBER] using [Intent.ACTION_DIAL].
     */
    fun launchEmergencyDialer(context: Context) {
        launchDialIntent(context, Uri.parse("tel:$EMERGENCY_NUMBER"))
    }

    /**
     * Checks whether [FocusGuardService] is currently enabled in Android Accessibility settings.
     */
    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val contentResolver = context.contentResolver ?: return false
        val accessibilityEnabled = try {
            Settings.Secure.getInt(contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0)
        } catch (_: SecurityException) {
            0
        }
        if (accessibilityEnabled != 1) {
            return false
        }

        val enabledServices = try {
            Settings.Secure.getString(
                contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            )
        } catch (_: SecurityException) {
            null
        } ?: return false

        val expectedComponent = ComponentName(context, FocusGuardService::class.java)
        val expectedFull = expectedComponent.flattenToString()
        val expectedShort = expectedComponent.flattenToShortString()

        return enabledServices
            .split(':')
            .any { entry ->
                val trimmed = entry.trim()
                if (trimmed.isEmpty()) {
                    false
                } else {
                    val parsed = ComponentName.unflattenFromString(trimmed)
                    parsed == expectedComponent ||
                        trimmed.equals(expectedFull, ignoreCase = true) ||
                        trimmed.equals(expectedShort, ignoreCase = true)
                }
            }
    }

    /**
     * Opens Android Accessibility settings so the user can opt into Focus Guard after disclosure.
     */
    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        startActivitySafely(context, intent)
    }

    /**
     * Returns true if [FocusDeviceAdminReceiver] is currently enabled as a device admin.
     */
    fun isDeviceAdminActive(context: Context): Boolean {
        val dpm = context.getSystemService(DevicePolicyManager::class.java) ?: return false
        val adminComponent = ComponentName(context, FocusDeviceAdminReceiver::class.java)
        return try {
            dpm.isAdminActive(adminComponent)
        } catch (_: RuntimeException) {
            false
        }
    }

    /**
     * Opens the system confirmation screen to enable optional uninstall protection.
     */
    fun requestEnableDeviceAdmin(context: Context) {
        val adminComponent = ComponentName(context, FocusDeviceAdminReceiver::class.java)
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
            putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, DEVICE_ADMIN_EXPLANATION)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        startActivitySafely(context, intent)
    }

    /**
     * Brings `com.monarchfocus.app.ui.LockScreenActivity` to the front without clearing its stack.
     * Resolved by class name so the `lock` package stays decoupled from `ui`.
     */
    fun openLockScreen(context: Context) {
        val intent = Intent()
            .setClassName(context.packageName, LOCK_SCREEN_ACTIVITY_CLASS)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT,
            )
        startActivitySafely(context, intent)
    }

    /**
     * Pure Kotlin formatter returning tabular `HH:MM:SS` when 1 hour or more remains,
     * and `MM:SS` otherwise. Sub-second remainders round up so `00:00` appears only at completion.
     */
    fun formatRemaining(remainingMs: Long): String {
        val clampedMs = remainingMs.coerceAtLeast(0L)
        val totalSeconds = if (clampedMs == 0L) 0L else (clampedMs + 999L) / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L

        return if (hours > 0L) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    private fun launchDialIntent(context: Context, uri: Uri) {
        val intent = Intent(Intent.ACTION_DIAL, uri).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        startActivitySafely(context, intent)
    }

    private fun startActivitySafely(context: Context, intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // No handler available on this device/profile.
        } catch (_: SecurityException) {
            // System denied activity start (e.g., background restriction).
        } catch (_: IllegalStateException) {
            // Context cannot launch activities in its current state.
        }
    }
}
