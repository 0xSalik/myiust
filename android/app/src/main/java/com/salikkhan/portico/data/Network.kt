package com.salikkhan.portico.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.SocketTimeoutException
import java.nio.charset.Charset
import java.util.concurrent.TimeUnit
import kotlin.math.min
import kotlin.random.Random

enum class HttpMethod { GET, POST }

data class PortalRequest(
    val url: HttpUrl,
    val method: HttpMethod = HttpMethod.GET,
    val headers: Map<String, String> = emptyMap(),
    val body: ByteArray? = null,
    val isLoginRequest: Boolean = false,
    val allowsRetry: Boolean = method == HttpMethod.GET,
) {
    companion object {
        fun get(url: HttpUrl, headers: Map<String, String> = emptyMap()) =
            PortalRequest(url, HttpMethod.GET, headers)

        fun postForm(
            url: HttpUrl,
            fields: Map<String, String>,
            headers: Map<String, String> = emptyMap(),
            isLoginRequest: Boolean = false,
        ): PortalRequest {
            val merged = headers.toMutableMap()
            merged["Content-Type"] = "application/x-www-form-urlencoded; charset=utf-8"
            return PortalRequest(
                url = url,
                method = HttpMethod.POST,
                headers = merged,
                body = PostBack.encode(fields).toByteArray(Charsets.UTF_8),
                isLoginRequest = isLoginRequest,
                allowsRetry = false,
            )
        }
    }
}

class PortalResponse(
    val data: ByteArray,
    val statusCode: Int,
    val finalURL: String,
    val headers: Map<String, String>,
    val text: String,
    val setCookieHeaders: List<String>,
    val redirects: List<String> = emptyList(),
) {
    val contentType: String? get() = header("Content-Type")

    fun header(name: String): String? = headers.entries.firstOrNull {
        it.key.equals(name, ignoreCase = true)
    }?.value
}

object ResponseClassifier {
    private val loginPathMarkers = listOf("/account/login", "/services/login")

    fun classify(
        response: PortalResponse,
        isLoginRequest: Boolean = false,
        portalHost: String = PortalSession.PORTAL_HOST,
    ) {
        if (isLoginRequest) return

        if (response.statusCode in 300..399) {
            val rawLocation = response.header("Location").orEmpty()
            val location = rawLocation.lowercase()
            if (location.contains("blocked")) {
                throw PortalError.RateLimited(blockedUntil(rawLocation))
            }
            if (loginPathMarkers.any { location.contains(it) } || location.contains("returnurl")) {
                throw PortalError.SessionExpired
            }
            throw PortalError.Http(response.statusCode)
        }

        val finalUrl = response.finalURL.toHttpUrlOrNull()
        val finalPath = finalUrl?.encodedPath?.lowercase().orEmpty()
        if (finalPath.contains("blocked")) {
            throw PortalError.RateLimited(blockedUntil(response.finalURL))
        }
        if (loginPathMarkers.any { finalPath.contains(it) }) throw PortalError.SessionExpired

        if (response.statusCode == 401 || response.statusCode == 403) {
            if (looksLikeLogin(response.text)) throw PortalError.SessionExpired
            throw PortalError.Http(response.statusCode)
        }
        if (response.statusCode >= 500) {
            throw PortalError.PortalUnavailable("The portal is busy. Try again in a moment.")
        }
        if (looksLikeAjaxLoginRedirect(response.text)) throw PortalError.SessionExpired
        if (looksLikeLogin(response.text)) throw PortalError.SessionExpired
    }

    /** The portal's block page carries the moment the block lifts. */
    fun blockedUntil(location: String): Long? {
        val index = location.lowercase().indexOf("until=")
        if (index < 0) return null
        var value = location.substring(index + 6)
        value = value.takeWhile { it != '&' && it != ' ' }
        value = try {
            java.net.URLDecoder.decode(value, "UTF-8")
        } catch (_: Exception) {
            value
        }
        // The portal prints more fractional digits than ISO 8601 accepts.
        val dot = value.indexOf('.')
        if (dot >= 0) {
            val tail = value.substring(dot + 1)
            val digits = tail.takeWhile { it.isDigit() }
            val zone = tail.drop(digits.length)
            value = value.substring(0, dot) +
                (if (digits.isEmpty()) "" else "." + digits.take(3)) + zone
        }
        return try {
            java.time.Instant.parse(value).toEpochMilli()
        } catch (_: Exception) {
            try {
                java.time.OffsetDateTime.parse(value).toInstant().toEpochMilli()
            } catch (_: Exception) {
                null
            }
        }
    }

    fun looksLikeLogin(body: String): Boolean {
        val lower = body.lowercase()
        val markers = listOf(
            "maincontent_password",
            "maincontent_registrationnumber",
            "log in - studentservice",
            "name=\"ctl00\$maincontent\$capcha\"",
            "name=\"ctl00\$maincontent\$password\"",
        )
        return markers.any { lower.contains(it) }
    }

    fun looksLikeAjaxLoginRedirect(body: String): Boolean {
        if (!body.startsWith("0|") && !body.contains("|pageRedirect|")) return false
        val lower = body.lowercase()
        return lower.contains("/account/login") || lower.contains("/services/login") || lower.contains("returnurl")
    }
}

private val HTTP_MEDIA_TYPE = "application/x-www-form-urlencoded; charset=utf-8".toMediaType()

class PortalSession(
    jar: CookieJar = CookieJar(),
    private val vault: SessionVault? = null,
    private val syntheticLifetimeSeconds: Long = 30 * 60,
) {
    companion object {
        const val PORTAL_HOST = "studentservice.iust.ac.in"
        const val PORTAL_BASE_URL = "https://studentservice.iust.ac.in/"

        /**
         * The IIS front end rejects unknown user agents before the app sees
         * the request. Use the same desktop-class identifier for native HTTP
         * and the fallback WebView.
         */
        const val USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/156.0.0.0 Safari/537.36"
    }

    private val mutex = Mutex()
    private var lastRequestAt = 0L

    /**
     * The portal blocks clients that read too quickly, so requests are paced
     * like a person moving through pages, with a hard per-minute ceiling.
     */
    private val minimumSpacingMillis = 1200L
    private val requestsPerMinute = 24
    private val recentRequests = ArrayDeque<Long>()
    private var blockedUntilMillis = 0L
    private var jar: CookieJar = jar
    private val syntheticLifetime = syntheticLifetimeSeconds

    private val client = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    init {
        this.jar.syntheticLifetimeSeconds = syntheticLifetime
    }

    fun currentJar(): CookieJar = jar

    suspend fun loadPersistedCookies() = withContext(Dispatchers.IO) {
        val persisted = vault?.loadCookies() ?: return@withContext
        jar = persisted
        jar.syntheticLifetimeSeconds = syntheticLifetime
    }

    suspend fun adopt(input: CookieJar) = withContext(Dispatchers.IO) {
        jar.importCookies(input.allCookies())
        vault?.saveCookies(jar)
    }

    suspend fun replace(input: CookieJar) = withContext(Dispatchers.IO) {
        jar = input
        jar.syntheticLifetimeSeconds = syntheticLifetime
        vault?.saveCookies(jar)
    }

    suspend fun wipe() = withContext(Dispatchers.IO) {
        jar = CookieJar(syntheticLifetimeSeconds = syntheticLifetime)
        vault?.deleteAll()
    }

    /** When the portal's request block lifts, if one is standing. */
    fun requestBlockEnd(): Long? =
        if (blockedUntilMillis > System.currentTimeMillis()) blockedUntilMillis else null

    suspend fun request(request: PortalRequest): PortalResponse = mutex.withLock {
        // While the block stands, asking again only extends it.
        if (blockedUntilMillis > System.currentTimeMillis()) {
            throw PortalError.RateLimited(blockedUntilMillis)
        }
        var attempt = 0
        val maxAttempts = if (request.allowsRetry) 3 else 1
        while (true) {
            attempt++
            try {
                val response = performOnce(request)
                ResponseClassifier.classify(response, request.isLoginRequest)
                return@withLock response
            } catch (error: PortalError) {
                if (error is PortalError.RateLimited) {
                    blockedUntilMillis = error.untilMillis ?: (System.currentTimeMillis() + 180_000L)
                    throw error
                }
                if ((error is PortalError.PortalUnavailable || error is PortalError.Network) &&
                    request.allowsRetry && attempt < maxAttempts
                ) {
                    backoff(attempt)
                    continue
                }
                throw error
            } catch (error: IOException) {
                if (request.allowsRetry && attempt < maxAttempts) {
                    backoff(attempt)
                    continue
                }
                throw PortalError.Network()
            }
        }
        @Suppress("UNREACHABLE_CODE")
        throw PortalError.Network()
    }

    private suspend fun performOnce(request: PortalRequest): PortalResponse = withContext(Dispatchers.IO) {
        val spacing = minimumSpacingMillis - (System.currentTimeMillis() - lastRequestAt)
        if (spacing > 0) delay(spacing)
        waitForRequestBudget()
        lastRequestAt = System.currentTimeMillis()
        recentRequests.addLast(lastRequestAt)

        var currentUrl = request.url
        var currentMethod = request.method
        var currentBody = request.body
        var currentHeaders = request.headers
        val redirects = mutableListOf<String>()
        var finalResponse: PortalResponse? = null

        for (hop in 0..10) {
            val requestBuilder = Request.Builder()
                .url(currentUrl)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-IN,en;q=0.9")
                .header("User-Agent", USER_AGENT)

            for ((key, value) in currentHeaders) {
                if (key.equals("Content-Type", ignoreCase = true)) continue
                requestBuilder.header(key, value)
            }

            jar.cookieHeader(currentUrl)?.let { requestBuilder.header("Cookie", it) }

            val mediaType = currentHeaders.entries.firstOrNull {
                it.key.equals("Content-Type", ignoreCase = true)
            }?.value?.let { runCatching { it.toMediaType() }.getOrNull() } ?: HTTP_MEDIA_TYPE

            if (currentMethod == HttpMethod.POST && currentBody != null) {
                requestBuilder.method("POST", currentBody.toRequestBody(mediaType))
            } else {
                requestBuilder.method(currentMethod.name, null)
            }

            val httpResponse = client.newCall(requestBuilder.build()).execute()
            httpResponse.use { response ->
                val setCookieHeaders = response.headers.values("Set-Cookie")
                val responseUrl = response.request.url
                jar.merge(setCookieHeaders, responseUrl)
                jar.removeExpired()
                vault?.saveCookies(jar)

                val status = response.code
                val location = response.header("Location")
                if (status in 300..399 && location != null) {
                    val next = responseUrl.resolve(location)
                    if (next == null || !next.host.equals(PORTAL_HOST, ignoreCase = true)) {
                        throw PortalError.Network("The portal redirected to an unexpected host.")
                    }
                    redirects.add(next.toString())
                    currentUrl = next
                    if (status == 301 || status == 302 || status == 303) {
                        currentMethod = HttpMethod.GET
                        currentBody = null
                        currentHeaders = currentHeaders.filterKeys {
                            !it.equals("Content-Type", ignoreCase = true) &&
                                !it.equals("Origin", ignoreCase = true)
                        }
                    }
                    return@use
                }

                val bytes = response.body?.bytes() ?: ByteArray(0)
                val contentType = response.header("Content-Type")
                val text = decode(bytes, contentType)
                val headers = response.headers.toMultimap().mapValues { (_, values) ->
                    values.joinToString(", ")
                }
                finalResponse = PortalResponse(
                    data = bytes,
                    statusCode = status,
                    finalURL = responseUrl.toString(),
                    headers = headers,
                    text = text,
                    setCookieHeaders = setCookieHeaders,
                    redirects = redirects.toList(),
                )
            }

            if (finalResponse != null) break
        }

        finalResponse ?: throw PortalError.Network("The portal redirected too many times.")
    }

    /** Keeps a screen that reads many pages inside a rolling per-minute budget. */
    private suspend fun waitForRequestBudget() {
        while (true) {
            val cutoff = System.currentTimeMillis() - 60_000L
            while (recentRequests.isNotEmpty() && recentRequests.first() < cutoff) {
                recentRequests.removeFirst()
            }
            if (recentRequests.size < requestsPerMinute) return
            val wait = 60_000L - (System.currentTimeMillis() - recentRequests.first()) + 250L
            if (wait <= 0) continue
            delay(minOf(wait, 65_000L))
        }
    }

    private suspend fun backoff(attempt: Int) {
        val base = Math.pow(2.0, (attempt - 1).toDouble()) * 0.8
        val jitter = Random.nextDouble(0.0, 0.4)
        delay(min(base + jitter, 8.0).toLong() * 1000)
    }

    private fun decode(data: ByteArray, contentType: String?): String {
        if (contentType != null) {
            val charsetName = Regex("charset=([^;]+)", RegexOption.IGNORE_CASE)
                .find(contentType)?.groupValues?.get(1)?.trim('"', '\'', ' ')
            if (charsetName != null) {
                runCatching { Charset.forName(charsetName) }.getOrNull()?.let { charset ->
                    return String(data, charset)
                }
            }
        }
        return String(data, Charsets.UTF_8)
    }
}
