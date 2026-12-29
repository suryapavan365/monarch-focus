package com.monarchfocus.app.lock

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

/**
 * Optional Device Administrator receiver providing lightweight uninstall protection
 * while users keep the shield enabled.
 */
class FocusDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        return "Monarch Focus uninstall protection is being turned off. " +
            "You can re-enable it anytime in Shield Setup."
    }
}
