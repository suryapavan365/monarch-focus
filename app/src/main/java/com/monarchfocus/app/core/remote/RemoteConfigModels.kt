package com.monarchfocus.app.core.remote

import com.monarchfocus.app.core.theme.BuiltInThemes
import com.monarchfocus.app.core.theme.ThemeSpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.net.URI
import java.util.Locale

/**
 * Serializable payload schema for remote theme, quote, and update metadata feeds.
 */
@Serializable
data class RemoteConfigPayload(
    val schemaVersion: Int = 1,
    val latestVersionCode: Int = 1,
    val latestVersionName: String = "1.0.0",
    val updateMessage: String = "",
    val updateUrl: String = "",
    val quotes: List<String> = emptyList(),
    val extraThemes: List<ThemeSpec> = emptyList()
)

/**
 * Validated app update prompt surfaced only when `latestVersionCode` exceeds
 * the installed version code and `updateUrl` uses HTTPS.
 */
data class UpdateNotice(
    val latestVersionCode: Int,
    val latestVersionName: String,
    val message: String,
    val updateUrl: String
)

/**
 * Sanitized result produced by [RemoteConfigValidator].
 */
data class ValidatedRemoteConfig(
    val payload: RemoteConfigPayload,
    val validThemes: List<ThemeSpec>,
    val validQuotes: List<String>,
    val updateNotice: UpdateNotice?
)

/**
 * Strictly validates untrusted remote configuration JSON before any field reaches the UI.
 */
object RemoteConfigValidator {
    const val MAX_CONFIG_BYTES = 256 * 1024
    const val MIN_RANK_TITLES = 7

    private const val MAX_THEME_NAME_LENGTH = 40
    private const val MAX_THEME_SUBTITLE_LENGTH = 120
    private const val MAX_VIBE_TAG_LENGTH = 32
    private const val MAX_RANK_TITLE_LENGTH = 32
    private const val MAX_QUOTE_LENGTH = 180
    private const val MAX_UPDATE_MESSAGE_LENGTH = 240
    private const val MAX_VERSION_NAME_LENGTH = 32
    private const val MAX_URL_LENGTH = 300
    private const val MAX_QUOTES = 50
    private const val MAX_THEMES = 20

    private val HEX_COLOR_REGEX = Regex("^#[0-9A-Fa-f]{6}$")
    private val THEME_ID_REGEX = Regex("^[a-z0-9][a-z0-9_-]{1,39}$")
    private val BUILT_IN_IDS: Set<String> = BuiltInThemes.ALL.map { it.id }.toSet()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    /**
     * Parses [rawJson] strictly and returns a [ValidatedRemoteConfig] or failure.
     */
    fun parseAndValidate(rawJson: String, currentVersionCode: Int): Result<ValidatedRemoteConfig> {
        return runCatching {
            require(rawJson.isNotBlank()) { "Remote config JSON is blank." }
            val byteSize = rawJson.toByteArray(Charsets.UTF_8).size
            require(byteSize <= MAX_CONFIG_BYTES) {
                "Remote config exceeds maximum allowed size of $MAX_CONFIG_BYTES bytes."
            }
            val payload = json.decodeFromString<RemoteConfigPayload>(rawJson)
            validate(payload, currentVersionCode)
        }
    }

    /**
     * Validates an already-decoded [RemoteConfigPayload], filtering out invalid themes
     * individually without failing the entire payload.
     */
    fun validate(payload: RemoteConfigPayload, currentVersionCode: Int): ValidatedRemoteConfig {
        val cleanQuotes = sanitizeQuotes(payload.quotes)

        val seenThemeIds = mutableSetOf<String>()
        val validThemes = mutableListOf<ThemeSpec>()
        for (candidate in payload.extraThemes) {
            if (validThemes.size >= MAX_THEMES) {
                break
            }
            val validated = validateTheme(candidate) ?: continue
            if (validated.id in BUILT_IN_IDS) {
                continue
            }
            if (seenThemeIds.add(validated.id)) {
                validThemes.add(validated)
            }
        }

        val trimmedUrl = payload.updateUrl.trim()
        val safeUrl = if (isValidHttpsUrl(trimmedUrl)) trimmedUrl else ""
        val safeVersionName = payload.latestVersionName
            .trim()
            .take(MAX_VERSION_NAME_LENGTH)
            .ifBlank { payload.latestVersionCode.coerceAtLeast(1).toString() }
        val safeMessage = payload.updateMessage.trim().take(MAX_UPDATE_MESSAGE_LENGTH)

        val updateNotice = if (payload.latestVersionCode > currentVersionCode && safeUrl.isNotEmpty()) {
            UpdateNotice(
                latestVersionCode = payload.latestVersionCode,
                latestVersionName = safeVersionName,
                message = safeMessage,
                updateUrl = safeUrl
            )
        } else {
            null
        }

        val sanitizedPayload = payload.copy(
            latestVersionName = safeVersionName,
            updateMessage = safeMessage,
            updateUrl = safeUrl,
            quotes = cleanQuotes,
            extraThemes = validThemes
        )

        return ValidatedRemoteConfig(
            payload = sanitizedPayload,
            validThemes = validThemes,
            validQuotes = cleanQuotes,
            updateNotice = updateNotice
        )
    }

    /**
     * Returns true only when [rawUrl] is a well-formed HTTPS URL with a non-blank host
     * and fits within [MAX_URL_LENGTH].
     */
    fun isValidHttpsUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_URL_LENGTH) {
            return false
        }
        if (trimmed.any { it.isWhitespace() || it.isISOControl() }) {
            return false
        }
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return false
        }
        return uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
    }

    /**
     * Returns normalized uppercase `#RRGGBB` string if valid, or null otherwise.
     */
    fun normalizeHexColor(rawHex: String): String? {
        val trimmed = rawHex.trim()
        if (!HEX_COLOR_REGEX.matches(trimmed)) {
            return null
        }
        return trimmed.uppercase(Locale.ROOT)
    }

    private fun validateTheme(theme: ThemeSpec): ThemeSpec? {
        val id = theme.id.trim().lowercase(Locale.ROOT)
        if (!THEME_ID_REGEX.matches(id)) {
            return null
        }

        val name = theme.name.trim().take(MAX_THEME_NAME_LENGTH)
        if (name.isBlank()) {
            return null
        }

        val bgHex = normalizeHexColor(theme.bgHex) ?: return null
        val surfaceHex = normalizeHexColor(theme.surfaceHex) ?: return null
        val surfaceElevatedHex = normalizeHexColor(theme.surfaceElevatedHex) ?: return null
        val primaryHex = normalizeHexColor(theme.primaryHex) ?: return null
        val secondaryHex = normalizeHexColor(theme.secondaryHex) ?: return null
        val accentHex = normalizeHexColor(theme.accentHex) ?: return null
        val textPrimaryHex = normalizeHexColor(theme.textPrimaryHex) ?: return null
        val textMutedHex = normalizeHexColor(theme.textMutedHex) ?: return null

        val rankTitles = theme.rankTitles
            .map { it.trim().take(MAX_RANK_TITLE_LENGTH) }
            .filter { it.isNotEmpty() }
        if (rankTitles.size < MIN_RANK_TITLES) {
            return null
        }

        return ThemeSpec(
            id = id,
            name = name,
            subtitle = theme.subtitle.trim().take(MAX_THEME_SUBTITLE_LENGTH),
            vibeTag = theme.vibeTag.trim().take(MAX_VIBE_TAG_LENGTH),
            bgHex = bgHex,
            surfaceHex = surfaceHex,
            surfaceElevatedHex = surfaceElevatedHex,
            primaryHex = primaryHex,
            secondaryHex = secondaryHex,
            accentHex = accentHex,
            textPrimaryHex = textPrimaryHex,
            textMutedHex = textMutedHex,
            rankTitles = rankTitles,
            quotes = sanitizeQuotes(theme.quotes),
            isRemote = true
        )
    }

    private fun sanitizeQuotes(rawQuotes: List<String>): List<String> {
        val seen = linkedSetOf<String>()
        for (quote in rawQuotes) {
            if (seen.size >= MAX_QUOTES) {
                break
            }
            val cleaned = quote.trim().take(MAX_QUOTE_LENGTH)
            if (cleaned.isNotEmpty()) {
                seen.add(cleaned)
            }
        }
        return seen.toList()
    }
}
