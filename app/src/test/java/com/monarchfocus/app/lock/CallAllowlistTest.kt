package com.monarchfocus.app.lock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallAllowlistTest {

    private val ownPackage = "com.monarchfocus.app"
    private val defaultAllowlist = CallAllowlist.buildAllowlist(
        ownPackage = ownPackage,
        defaultDialerPackage = "com.example.customdialer",
    )

    @Test
    fun baseTelecomInCallEmergencyAndOwnAppAreAllowed() {
        val expectedAllowed = listOf(
            ownPackage,
            "com.example.customdialer",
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

        expectedAllowed.forEach { pkg ->
            assertTrue("Expected $pkg to be allowed", CallAllowlist.isPackageAllowed(pkg, defaultAllowlist))
            assertFalse("Expected $pkg not to be blocked", CallAllowlist.isBlockedLaunch(pkg, defaultAllowlist))
        }
    }

    @Test
    fun distractingAndBrowserAppsAreBlocked() {
        val expectedBlocked = listOf(
            "com.instagram.android",
            "com.google.android.youtube",
            "com.android.chrome",
            "com.android.settings",
            "com.zhiliaoapp.musically",
        )

        expectedBlocked.forEach { pkg ->
            assertFalse("Expected $pkg to be blocked", CallAllowlist.isPackageAllowed(pkg, defaultAllowlist))
            assertTrue("Expected $pkg to report blocked launch", CallAllowlist.isBlockedLaunch(pkg, defaultAllowlist))
        }
    }

    @Test
    fun nullAndBlankPackagesAreHandledDefensively() {
        assertTrue(CallAllowlist.isPackageAllowed(null, defaultAllowlist))
        assertTrue(CallAllowlist.isPackageAllowed("", defaultAllowlist))
        assertTrue(CallAllowlist.isPackageAllowed("   ", defaultAllowlist))

        assertFalse(CallAllowlist.isBlockedLaunch(null, defaultAllowlist))
        assertFalse(CallAllowlist.isBlockedLaunch("", defaultAllowlist))
        assertFalse(CallAllowlist.isBlockedLaunch("   ", defaultAllowlist))
    }

    @Test
    fun systemUiDistinguishesTransientOverlaysFromRecents() {
        assertFalse(CallAllowlist.isPackageAllowed(CallAllowlist.SYSTEM_UI_PACKAGE, defaultAllowlist))
        assertTrue(
            CallAllowlist.isAllowedWindowEvent(
                packageName = CallAllowlist.SYSTEM_UI_PACKAGE,
                className = "com.android.systemui.volume.VolumeDialogImpl",
                allowlist = defaultAllowlist,
            ),
        )
        assertTrue(
            CallAllowlist.isAllowedWindowEvent(
                packageName = CallAllowlist.SYSTEM_UI_PACKAGE,
                className = null,
                allowlist = defaultAllowlist,
            ),
        )
        assertFalse(
            CallAllowlist.isAllowedWindowEvent(
                packageName = CallAllowlist.SYSTEM_UI_PACKAGE,
                className = "com.android.systemui.recents.RecentsActivity",
                allowlist = defaultAllowlist,
            ),
        )
        assertFalse(
            CallAllowlist.isAllowedWindowEvent(
                packageName = CallAllowlist.SYSTEM_UI_PACKAGE,
                className = "com.android.systemui.overview.OverviewActivity",
                allowlist = defaultAllowlist,
            ),
        )
        assertFalse(
            CallAllowlist.isAllowedWindowEvent(
                packageName = "com.instagram.android",
                className = "com.instagram.mainactivity.InstagramMainActivity",
                allowlist = defaultAllowlist,
            ),
        )
    }

    @Test
    fun formatRemainingCoversZeroSubSecondMinutesAndHours() {
        assertEquals("00:00", LockHelper.formatRemaining(-5_000L))
        assertEquals("00:00", LockHelper.formatRemaining(0L))
        assertEquals("00:01", LockHelper.formatRemaining(1L))
        assertEquals("00:01", LockHelper.formatRemaining(500L))
        assertEquals("00:01", LockHelper.formatRemaining(1_000L))
        assertEquals("00:59", LockHelper.formatRemaining(59_000L))
        assertEquals("01:00", LockHelper.formatRemaining(60_000L))
        assertEquals("01:05", LockHelper.formatRemaining(65_000L))
        assertEquals("59:59", LockHelper.formatRemaining(3_599_000L))
        assertEquals("01:00:00", LockHelper.formatRemaining(3_599_500L))
        assertEquals("01:00:00", LockHelper.formatRemaining(3_600_000L))
        assertEquals("01:01:01", LockHelper.formatRemaining(3_661_000L))
        assertEquals("10:00:00", LockHelper.formatRemaining(36_000_000L))
    }
}
