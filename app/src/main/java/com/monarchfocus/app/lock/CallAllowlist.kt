package com.monarchfocus.app.lock

import android.content.Context
import android.telecom.TelecomManager
import java.util.Locale

/**
 * Defines which packages are permitted to stay in the foreground during an active focus session
 * so phone calls, emergency dialing, and core Android system flows are never blocked.
 */
object CallAllowlist {

    const val SYSTEM_UI_PACKAGE: String = "com.android.systemui"

    /**
     * Core telecom, dialer, in-call UI, contacts, emergency, and platform packages.
     *
     * Intentionally excludes [SYSTEM_UI_PACKAGE] so Recents/Overview surfaces cannot bypass
     * focus lock; transient System UI overlays are evaluated via [isAllowedWindowEvent].
     */
    val BASE_ALLOWED_PACKAGES: Set<String> = setOf(
        "com.android.incallui",
        "com.android.server.telecom",
        "com.android.phone",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.samsung.android.incallui",
        "com.samsung.android.dialer",
        "com.oplus.dialer",
        "com.coloros.dialer",
        "com.miui.phone",
        "com.android.contacts",
        "com.google.android.contacts",
        "com.android.emergency",
        "android",
    )

    private val SYSTEM_UI_BLOCKED_CLASS_MARKERS: List<String> = listOf(
        "recents",
        "overview",
        "taskswitcher",
    )

    /**
     * Pure JVM builder that merges [BASE_ALLOWED_PACKAGES] with the host app package,
     * the resolved default dialer package, and any optional extra allowlisted packages.
     */
    fun buildAllowlist(
        ownPackage: String?,
        defaultDialerPackage: String? = null,
        extraAllowed: Set<String> = emptySet(),
    ): Set<String> = buildSet {
        addAll(BASE_ALLOWED_PACKAGES)
        ownPackage?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
        defaultDialerPackage?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
        extraAllowed.forEach { pkg ->
            val trimmed = pkg.trim()
            if (trimmed.isNotEmpty()) {
                add(trimmed)
            }
        }
    }

    /**
     * Builds the runtime allowlist using [context] to include Monarch Focus itself
     * and the device's current default dialer from [TelecomManager].
     */
    fun buildAllowlist(context: Context): Set<String> {
        val defaultDialer = resolveDefaultDialerPackage(context)
        return buildAllowlist(
            ownPackage = context.packageName,
            defaultDialerPackage = defaultDialer,
        )
    }

    /**
     * Returns true when [packageName] is permitted during a locked session.
     *
     * Null or blank package names return true defensively so transient system windows
     * do not cause rapid snap-back loops.
     */
    fun isPackageAllowed(
        packageName: String?,
        allowlist: Set<String> = BASE_ALLOWED_PACKAGES,
    ): Boolean {
        val normalized = packageName?.trim()
        if (normalized.isNullOrEmpty()) {
            return true
        }
        return normalized in allowlist
    }

    /**
     * Returns true when [packageName] represents a non-allowlisted app launch that
     * should be pulled back to the focus lock screen.
     */
    fun isBlockedLaunch(
        packageName: String?,
        allowlist: Set<String> = BASE_ALLOWED_PACKAGES,
    ): Boolean = !isPackageAllowed(packageName, allowlist)

    /**
     * Evaluates a window-state-changed event using both [packageName] and optional event
     * [className] metadata (no window content is inspected).
     *
     * Transient [SYSTEM_UI_PACKAGE] overlays such as incoming call heads-up UI, keyguard,
     * power menu, and volume controls are allowed, while Recents/Overview surfaces are blocked.
     */
    fun isAllowedWindowEvent(
        packageName: String?,
        className: String?,
        allowlist: Set<String> = BASE_ALLOWED_PACKAGES,
    ): Boolean {
        if (isPackageAllowed(packageName, allowlist)) {
            return true
        }
        val normalizedPackage = packageName?.trim()
        if (normalizedPackage == SYSTEM_UI_PACKAGE) {
            val normalizedClass = className?.lowercase(Locale.ROOT)
            return normalizedClass == null ||
                SYSTEM_UI_BLOCKED_CLASS_MARKERS.none { marker -> normalizedClass.contains(marker) }
        }
        return false
    }

    private fun resolveDefaultDialerPackage(context: Context): String? = try {
        val telecomManager = context.getSystemService(TelecomManager::class.java)
        telecomManager?.defaultDialerPackage
    } catch (_: SecurityException) {
        null
    } catch (_: RuntimeException) {
        null
    }
}
