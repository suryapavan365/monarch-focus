package com.monarchfocus.app.core.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteConfigValidatorTest {

    @Test
    fun parseAndValidate_acceptsValidPayloadAndTriggersUpdateNotice() {
        val rawJson = """
            {
              "schemaVersion": 1,
              "latestVersionCode": 2,
              "latestVersionName": "1.1.0",
              "updateMessage": "  New Blade Mist theme is ready.  ",
              "updateUrl": "https://example.com/monarch-focus/releases/1.1.0",
              "unknownFutureField": true,
              "quotes": [
                "  Sharpen your attention before dawn.  ",
                "",
                "Sharpen your attention before dawn."
              ],
              "extraThemes": [
                {
                  "id": "blade_mist",
                  "name": "  Blade Mist  ",
                  "subtitle": "Slate and aqua calm for precision work.",
                  "vibeTag": "Mist",
                  "bgHex": "#060c10",
                  "surfaceHex": "#0d171f",
                  "surfaceElevatedHex": "#14232e",
                  "primaryHex": "#2dd4bf",
                  "secondaryHex": "#64748b",
                  "accentHex": "#67e8f9",
                  "textPrimaryHex": "#ecfeff",
                  "textMutedHex": "#94a3b8",
                  "rankTitles": ["Novice", "Initiate", "Adept", "Warden", "Master", "Hashira", "Legend"],
                  "quotes": ["Move quietly through hard problems."],
                  "isRemote": false
                }
              ]
            }
        """.trimIndent()

        val result = RemoteConfigValidator.parseAndValidate(rawJson, currentVersionCode = 1)
        assertTrue(result.isSuccess)
        val validated = result.getOrThrow()

        assertEquals(1, validated.validQuotes.size)
        assertEquals("Sharpen your attention before dawn.", validated.validQuotes.first())

        assertEquals(1, validated.validThemes.size)
        val theme = validated.validThemes.first()
        assertEquals("blade_mist", theme.id)
        assertEquals("Blade Mist", theme.name)
        assertEquals("#060C10", theme.bgHex)
        assertEquals("#2DD4BF", theme.primaryHex)
        assertTrue(theme.isRemote)

        val notice = validated.updateNotice
        assertNotNull(notice)
        assertEquals(2, notice?.latestVersionCode)
        assertEquals("1.1.0", notice?.latestVersionName)
        assertEquals("New Blade Mist theme is ready.", notice?.message)
        assertEquals("https://example.com/monarch-focus/releases/1.1.0", notice?.updateUrl)
    }

    @Test
    fun parseAndValidate_filtersInvalidThemesWithoutCrashing() {
        val rawJson = """
            {
              "latestVersionCode": 1,
              "extraThemes": [
                {
                  "id": "bad_hex",
                  "name": "Bad Hex",
                  "subtitle": "Invalid primary color",
                  "vibeTag": "Invalid",
                  "bgHex": "#000000",
                  "surfaceHex": "#111111",
                  "surfaceElevatedHex": "#222222",
                  "primaryHex": "#123",
                  "secondaryHex": "#333333",
                  "accentHex": "#444444",
                  "textPrimaryHex": "#FFFFFF",
                  "textMutedHex": "#999999",
                  "rankTitles": ["R1", "R2", "R3", "R4", "R5", "R6", "R7"],
                  "quotes": []
                },
                {
                  "id": "short_ranks",
                  "name": "Short Ranks",
                  "subtitle": "Too few ranks",
                  "vibeTag": "Invalid",
                  "bgHex": "#000000",
                  "surfaceHex": "#111111",
                  "surfaceElevatedHex": "#222222",
                  "primaryHex": "#38BDF8",
                  "secondaryHex": "#7C3AED",
                  "accentHex": "#22D3EE",
                  "textPrimaryHex": "#FFFFFF",
                  "textMutedHex": "#999999",
                  "rankTitles": ["R1", "R2", "R3", "R4", "R5", "R6", "   "],
                  "quotes": []
                },
                {
                  "id": "shadow_monarch",
                  "name": "Spoof Attempt",
                  "subtitle": "Collides with built-in",
                  "vibeTag": "Spoof",
                  "bgHex": "#000000",
                  "surfaceHex": "#111111",
                  "surfaceElevatedHex": "#222222",
                  "primaryHex": "#38BDF8",
                  "secondaryHex": "#7C3AED",
                  "accentHex": "#22D3EE",
                  "textPrimaryHex": "#FFFFFF",
                  "textMutedHex": "#999999",
                  "rankTitles": ["R1", "R2", "R3", "R4", "R5", "R6", "R7"],
                  "quotes": []
                },
                {
                  "id": "good_theme",
                  "name": "Good Theme",
                  "subtitle": "Valid remote theme",
                  "vibeTag": "Valid",
                  "bgHex": "#05070A",
                  "surfaceHex": "#0C1219",
                  "surfaceElevatedHex": "#131C26",
                  "primaryHex": "#38BDF8",
                  "secondaryHex": "#7C3AED",
                  "accentHex": "#22D3EE",
                  "textPrimaryHex": "#F1F5F9",
                  "textMutedHex": "#94A3B8",
                  "rankTitles": ["R1", "R2", "R3", "R4", "R5", "R6", "R7"],
                  "quotes": ["Stay locked in."]
                }
              ]
            }
        """.trimIndent()

        val validated = RemoteConfigValidator.parseAndValidate(rawJson, currentVersionCode = 1).getOrThrow()
        assertEquals(1, validated.validThemes.size)
        assertEquals("good_theme", validated.validThemes.first().id)
        assertNull(validated.updateNotice)
    }

    @Test
    fun parseAndValidate_rejectsHttpUpdateUrl() {
        val rawJson = """
            {
              "latestVersionCode": 5,
              "latestVersionName": "2.0.0",
              "updateMessage": "Upgrade available",
              "updateUrl": "http://insecure.example.com/app.apk"
            }
        """.trimIndent()

        val validated = RemoteConfigValidator.parseAndValidate(rawJson, currentVersionCode = 1).getOrThrow()
        assertNull(validated.updateNotice)
        assertEquals("", validated.payload.updateUrl)
    }

    @Test
    fun parseAndValidate_handlesMalformedAndBlankAndOversizedJsonGracefully() {
        assertTrue(RemoteConfigValidator.parseAndValidate("{not valid json", 1).isFailure)
        assertTrue(RemoteConfigValidator.parseAndValidate("   ", 1).isFailure)
        val oversized = "{\"quotes\":[\"" + "a".repeat(RemoteConfigValidator.MAX_CONFIG_BYTES + 10) + "\"]}"
        assertTrue(RemoteConfigValidator.parseAndValidate(oversized, 1).isFailure)
    }

    @Test
    fun isValidHttpsUrl_enforcesStrictSchemeAndHost() {
        assertTrue(RemoteConfigValidator.isValidHttpsUrl("https://example.com/config.json"))
        assertFalse(RemoteConfigValidator.isValidHttpsUrl("http://example.com/config.json"))
        assertFalse(RemoteConfigValidator.isValidHttpsUrl("javascript:alert(1)"))
        assertFalse(RemoteConfigValidator.isValidHttpsUrl("https://"))
        assertFalse(RemoteConfigValidator.isValidHttpsUrl("https://example.com/bad path"))
    }
}
