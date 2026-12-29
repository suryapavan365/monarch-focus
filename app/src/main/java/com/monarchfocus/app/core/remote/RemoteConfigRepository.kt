package com.monarchfocus.app.core.remote

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/**
 * Loads bundled default remote config assets and optionally fetches validated
 * HTTPS updates via [HttpURLConnection] with strict timeout and size limits.
 */
class RemoteConfigRepository(
    private val currentVersionCode: Int = 1
) {
    companion object {
        const val DEFAULT_ASSET_PATH = "remote_config_default.json"
        const val CONNECT_TIMEOUT_MS = 5_000
        const val READ_TIMEOUT_MS = 5_000
        const val MAX_RESPONSE_BYTES = RemoteConfigValidator.MAX_CONFIG_BYTES
        private const val MAX_REDIRECTS = 3
        private const val READ_BUFFER_BYTES = 4096
    }

    /**
     * Reads and validates the bundled offline seed config at `assets/remote_config_default.json`.
     */
    fun loadBundledDefault(context: Context): Result<ValidatedRemoteConfig> {
        return loadBundledDefaultJson(context).mapCatching { rawJson ->
            RemoteConfigValidator.parseAndValidate(rawJson, currentVersionCode).getOrThrow()
        }
    }

    /**
     * Reads the raw JSON string from `assets/remote_config_default.json`.
     */
    fun loadBundledDefaultJson(context: Context): Result<String> {
        return runCatching {
            context.applicationContext.assets.open(DEFAULT_ASSET_PATH).use { input ->
                readBoundedUtf8(input)
            }
        }
    }

    /**
     * Parses and validates a previously cached JSON string if present.
     */
    fun parseCached(rawJson: String?): Result<ValidatedRemoteConfig> {
        if (rawJson.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("No cached remote config available."))
        }
        return RemoteConfigValidator.parseAndValidate(rawJson, currentVersionCode)
    }

    /**
     * Fetches and validates a remote HTTPS JSON feed on [Dispatchers.IO].
     */
    suspend fun fetchRemoteConfig(url: String): Result<ValidatedRemoteConfig> {
        return fetchRemoteConfigWithRaw(url).map { it.second }
    }

    /**
     * Fetches a remote HTTPS JSON feed on [Dispatchers.IO] and returns both the raw JSON
     * (suitable for caching) and its validated representation.
     */
    suspend fun fetchRemoteConfigWithRaw(url: String): Result<Pair<String, ValidatedRemoteConfig>> {
        return withContext(Dispatchers.IO) {
            runCatching {
                val rawJson = downloadHttpsJson(url)
                val validated = RemoteConfigValidator
                    .parseAndValidate(rawJson, currentVersionCode)
                    .getOrThrow()
                rawJson to validated
            }
        }
    }

    private fun downloadHttpsJson(initialUrl: String): String {
        var currentUrl = initialUrl.trim()
        require(RemoteConfigValidator.isValidHttpsUrl(currentUrl)) {
            "Remote config URL must be a valid https:// URL."
        }

        var redirectsFollowed = 0
        while (true) {
            val connection = (URL(currentUrl).openConnection() as? HttpURLConnection)
                ?: throw IOException("Unsupported connection type for remote config URL.")
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = CONNECT_TIMEOUT_MS
                connection.readTimeout = READ_TIMEOUT_MS
                connection.requestMethod = "GET"
                connection.useCaches = false
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("User-Agent", "MonarchFocus/$currentVersionCode")

                val responseCode = connection.responseCode
                if (responseCode in REDIRECT_CODES) {
                    if (redirectsFollowed >= MAX_REDIRECTS) {
                        throw IOException("Too many redirects while fetching remote config.")
                    }
                    val location = connection.getHeaderField("Location")
                        ?: throw IOException("Redirect response missing Location header.")
                    val resolvedUrl = URI(currentUrl).resolve(location).toString()
                    require(RemoteConfigValidator.isValidHttpsUrl(resolvedUrl)) {
                        "Redirect target must be a valid https:// URL."
                    }
                    currentUrl = resolvedUrl
                    redirectsFollowed += 1
                    continue
                }

                if (responseCode != HttpURLConnection.HTTP_OK) {
                    throw IOException("Remote config server returned HTTP $responseCode.")
                }

                val declaredLength = connection.contentLengthLong
                if (declaredLength > MAX_RESPONSE_BYTES) {
                    throw IllegalStateException(
                        "Remote config response exceeds $MAX_RESPONSE_BYTES bytes."
                    )
                }

                return connection.inputStream.use { input ->
                    readBoundedUtf8(input)
                }
            } finally {
                connection.disconnect()
            }
        }
    }

    private fun readBoundedUtf8(input: java.io.InputStream): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(READ_BUFFER_BYTES)
        var totalBytes = 0
        while (true) {
            val read = input.read(buffer)
            if (read == -1) {
                break
            }
            totalBytes += read
            if (totalBytes > MAX_RESPONSE_BYTES) {
                throw IllegalStateException(
                    "Remote config payload exceeds maximum size of $MAX_RESPONSE_BYTES bytes."
                )
            }
            output.write(buffer, 0, read)
        }
        return output.toString(Charsets.UTF_8.name())
    }
}

private val REDIRECT_CODES = setOf(
    HttpURLConnection.HTTP_MOVED_PERM,
    HttpURLConnection.HTTP_MOVED_TEMP,
    HttpURLConnection.HTTP_SEE_OTHER,
    307,
    308
)
