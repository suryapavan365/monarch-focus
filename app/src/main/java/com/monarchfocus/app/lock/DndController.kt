package com.monarchfocus.app.lock

import android.app.Activity
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/**
 * Manages optional Do Not Disturb ("calls only") policy changes during focus sessions.
 * All operations degrade safely when Notification Policy access is not granted.
 */
object DndController {

    private val VALID_INTERRUPTION_FILTERS: Set<Int> = setOf(
        NotificationManager.INTERRUPTION_FILTER_ALL,
        NotificationManager.INTERRUPTION_FILTER_PRIORITY,
        NotificationManager.INTERRUPTION_FILTER_NONE,
        NotificationManager.INTERRUPTION_FILTER_ALARMS,
    )

    /**
     * Returns true if the user has granted Notification Policy access to Monarch Focus.
     */
    fun hasPolicyAccess(context: Context): Boolean {
        val notificationManager = context.getSystemService(NotificationManager::class.java)
            ?: return false
        return try {
            notificationManager.isNotificationPolicyAccessGranted
        } catch (_: SecurityException) {
            false
        }
    }

    /**
     * Opens system Notification Policy Access settings, falling back to app details if needed.
     */
    fun openPolicySettings(context: Context) {
        val primaryIntent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        try {
            context.startActivity(primaryIntent)
        } catch (_: ActivityNotFoundException) {
            openAppDetailsFallback(context)
        } catch (_: SecurityException) {
            openAppDetailsFallback(context)
        }
    }

    /**
     * Switches the device into Priority DND allowing phone calls from anyone and repeat callers,
     * while silencing non-call interruptions.
     *
     * @return the prior interruption filter to pass to [restoreFilter], or null if access is
     * missing or the system rejected the change.
     */
    fun enableCallsOnlyMode(context: Context): Int? {
        if (!hasPolicyAccess(context)) {
            return null
        }
        val notificationManager = context.getSystemService(NotificationManager::class.java)
            ?: return null

        return try {
            val previousFilter = notificationManager.currentInterruptionFilter
            val callsOnlyPolicy = NotificationManager.Policy(
                NotificationManager.Policy.PRIORITY_CATEGORY_CALLS or
                    NotificationManager.Policy.PRIORITY_CATEGORY_REPEAT_CALLERS,
                NotificationManager.Policy.PRIORITY_SENDERS_ANY,
                NotificationManager.Policy.PRIORITY_SENDERS_STARRED,
            )
            notificationManager.setNotificationPolicy(callsOnlyPolicy)
            notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)

            if (previousFilter in VALID_INTERRUPTION_FILTERS) {
                previousFilter
            } else {
                NotificationManager.INTERRUPTION_FILTER_ALL
            }
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /**
     * Restores a previously saved interruption filter if Notification Policy access is granted.
     */
    fun restoreFilter(context: Context, previousFilter: Int?) {
        if (previousFilter == null || previousFilter !in VALID_INTERRUPTION_FILTERS) {
            return
        }
        if (!hasPolicyAccess(context)) {
            return
        }
        val notificationManager = context.getSystemService(NotificationManager::class.java)
            ?: return
        try {
            notificationManager.setInterruptionFilter(previousFilter)
        } catch (_: SecurityException) {
            // Policy access may have been revoked mid-session; ignore safely.
        } catch (_: IllegalArgumentException) {
            // Ignore unexpected OEM filter values.
        }
    }

    private fun openAppDetailsFallback(context: Context) {
        val fallback = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        try {
            context.startActivity(fallback)
        } catch (_: ActivityNotFoundException) {
            // Nothing more we can safely open.
        } catch (_: SecurityException) {
            // Ignore safely.
        }
    }
}
