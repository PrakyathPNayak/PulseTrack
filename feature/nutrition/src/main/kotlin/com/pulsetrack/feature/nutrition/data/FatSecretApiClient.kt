package com.pulsetrack.feature.nutrition.data

import com.pulsetrack.core.model.FoodItem
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class FatSecretHttpResponse(
    val code: Int,
    val body: String,
)

interface FatSecretHttpTransport {
    suspend fun executeGet(url: String, headers: Map<String, String>): FatSecretHttpResponse
    suspend fun executePostForm(
        url: String,
        formBody: String,
        headers: Map<String, String>,
    ): FatSecretHttpResponse
}

@Singleton
class HttpUrlConnectionTransport @Inject constructor() : FatSecretHttpTransport {

    override suspend fun executeGet(
        url: String,
        headers: Map<String, String>,
    ): FatSecretHttpResponse = withContext(Dispatchers.IO) {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doInput = true
            headers.forEach { (key, value) -> setRequestProperty(key, value) }
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
            FatSecretHttpResponse(code = code, body = body)
        } finally {
            connection.disconnect()
        }
    }

    override suspend fun executePostForm(
        url: String,
        formBody: String,
        headers: Map<String, String>,
    ): FatSecretHttpResponse = withContext(Dispatchers.IO) {
        val bytes = formBody.toByteArray(StandardCharsets.UTF_8)
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doInput = true
            doOutput = true
            setFixedLengthStreamingMode(bytes.size)
            headers.forEach { (key, value) -> setRequestProperty(key, value) }
        }
        try {
            connection.outputStream.use { it.write(bytes) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
            FatSecretHttpResponse(code = code, body = body)
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 12_000
        private const val READ_TIMEOUT_MS = 15_000
    }
}

data class FatSecretCredentials(
    val clientId: String = "",
    val clientSecret: String = "",
    val proxyBaseUrl: String = "",
) {
    val isProxyMode: Boolean
        get() = proxyBaseUrl.trim().isNotEmpty()

    val isConfigured: Boolean
        get() = isProxyMode || (clientId.trim().isNotEmpty() && clientSecret.trim().isNotEmpty())

    val normalizedBaseUrl: String
        get() = if (isProxyMode) {
            proxyBaseUrl.trim().trimEnd('/')
        } else {
            DEFAULT_API_BASE_URL
        }

    internal val cacheKey: String
        get() = "${clientId.trim()}:${clientSecret.trim()}"

    companion object {
        const val DEFAULT_API_BASE_URL = "https://platform.fatsecret.com"
        const val OAUTH_TOKEN_URL = "https://oauth.fatsecret.com/connect/token"
    }
}

sealed interface FatSecretResult<out T> {
    data class Success<out T>(val data: T) : FatSecretResult<T>
    data object NotConfigured : FatSecretResult<Nothing>
    data class IpNotAllowlisted(val detectedIp: String?, val message: String) : FatSecretResult<Nothing>
    data class InvalidCredentials(val message: String) : FatSecretResult<Nothing>
    data class RateLimited(val message: String) : FatSecretResult<Nothing>
    data class ApiError(val code: Int?, val message: String) : FatSecretResult<Nothing>
    data class NetworkError(val message: String) : FatSecretResult<Nothing>
}

class FatSecretApiClient(
    private val transport: FatSecretHttpTransport,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private data class CachedToken(
        val accessToken: String,
        val refreshAfterEpochMs: Long,
        val credentialsKey: String,
    )

    private val tokenMutex = Mutex()
    private var cachedToken: CachedToken? = null

    suspend fun getFoodById(
        foodId: String,
        credentials: FatSecretCredentials,
    ): FatSecretResult<FoodItem> {
        val cleanId = foodId.trim()
        if (cleanId.isEmpty()) {
            return FatSecretResult.ApiError(code = null, message = "Enter a valid FatSecret food ID.")
        }
        if (!credentials.isConfigured) {
            return FatSecretResult.NotConfigured
        }

        val encodedId = urlEncode(cleanId)
        val v5Url = "${credentials.normalizedBaseUrl}/rest/food/v5?food_id=$encodedId&format=json"
        val v4Url = "${credentials.normalizedBaseUrl}/rest/food/v4?food_id=$encodedId&format=json"

        return executeWithFallback(
            primaryUrl = v5Url,
            fallbackUrl = v4Url,
            credentials = credentials,
            parser = { body -> FatSecretJsonParser.parseFoodDetail(body) },
            emptyMessage = "No food found for ID $cleanId.",
        )
    }

    suspend fun searchFoods(
        query: String,
        pageNumber: Int = 0,
        maxResults: Int = 20,
        credentials: FatSecretCredentials,
    ): FatSecretResult<List<FoodItem>> {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) {
            return FatSecretResult.Success(emptyList())
        }
        if (!credentials.isConfigured) {
            return FatSecretResult.NotConfigured
        }

        val encodedQuery = urlEncode(cleanQuery)
        val safePage = pageNumber.coerceAtLeast(0)
        val safeMax = maxResults.coerceIn(1, 50)
        val v3Url = "${credentials.normalizedBaseUrl}/rest/foods/search/v3" +
            "?search_expression=$encodedQuery&page_number=$safePage&max_results=$safeMax&format=json"
        val v1Url = "${credentials.normalizedBaseUrl}/rest/foods/search/v1" +
            "?search_expression=$encodedQuery&page_number=$safePage&max_results=$safeMax&format=json"

        return executeWithFallback(
            primaryUrl = v3Url,
            fallbackUrl = v1Url,
            credentials = credentials,
            parser = { body -> FatSecretJsonParser.parseFoodSearch(body).foods },
            emptyMessage = "Unable to parse search results.",
        )
    }

    suspend fun clearTokenCache() {
        tokenMutex.withLock {
            cachedToken = null
        }
    }

    private suspend fun <T> executeWithFallback(
        primaryUrl: String,
        fallbackUrl: String,
        credentials: FatSecretCredentials,
        parser: (String) -> T?,
        emptyMessage: String,
    ): FatSecretResult<T> {
        val primaryAttempt = executeAuthorizedGetWithRetry(primaryUrl, credentials)
        return when (primaryAttempt) {
            is RawGetOutcome.Response -> {
                if (shouldFallbackEndpoint(primaryAttempt.response)) {
                    val fallbackAttempt = executeAuthorizedGetWithRetry(fallbackUrl, credentials)
                    handleFinalOutcome(fallbackAttempt, parser, emptyMessage)
                } else {
                    handleResponse(primaryAttempt.response, parser, emptyMessage)
                }
            }
            is RawGetOutcome.Failure -> primaryAttempt.result
        }
    }

    private fun <T> handleFinalOutcome(
        outcome: RawGetOutcome,
        parser: (String) -> T?,
        emptyMessage: String,
    ): FatSecretResult<T> = when (outcome) {
        is RawGetOutcome.Response -> handleResponse(outcome.response, parser, emptyMessage)
        is RawGetOutcome.Failure -> outcome.result
    }

    private suspend fun executeAuthorizedGetWithRetry(
        url: String,
        credentials: FatSecretCredentials,
    ): RawGetOutcome {
        val firstToken = if (credentials.isProxyMode) {
            null
        } else {
            when (val tokenResult = getOrFetchAccessToken(credentials, forceRefresh = false)) {
                is FatSecretResult.Success -> tokenResult.data
                is FatSecretResult.NotConfigured -> return RawGetOutcome.Failure(FatSecretResult.NotConfigured)
                is FatSecretResult.IpNotAllowlisted -> return RawGetOutcome.Failure(tokenResult)
                is FatSecretResult.InvalidCredentials -> return RawGetOutcome.Failure(tokenResult)
                is FatSecretResult.RateLimited -> return RawGetOutcome.Failure(tokenResult)
                is FatSecretResult.ApiError -> return RawGetOutcome.Failure(tokenResult)
                is FatSecretResult.NetworkError -> return RawGetOutcome.Failure(tokenResult)
            }
        }

        val firstResponse = try {
            transport.executeGet(url = url, headers = buildApiHeaders(firstToken))
        } catch (io: IOException) {
            return RawGetOutcome.Failure(
                FatSecretResult.NetworkError(io.message ?: "Network error contacting FatSecret."),
            )
        } catch (ex: Exception) {
            return RawGetOutcome.Failure(
                FatSecretResult.NetworkError(ex.message ?: "Unexpected network failure."),
            )
        }

        if (!credentials.isProxyMode && isTokenExpiredResponse(firstResponse)) {
            invalidateCachedToken()
            val refreshedToken = when (val retryToken = getOrFetchAccessToken(credentials, forceRefresh = true)) {
                is FatSecretResult.Success -> retryToken.data
                is FatSecretResult.NotConfigured -> return RawGetOutcome.Failure(FatSecretResult.NotConfigured)
                is FatSecretResult.IpNotAllowlisted -> return RawGetOutcome.Failure(retryToken)
                is FatSecretResult.InvalidCredentials -> return RawGetOutcome.Failure(retryToken)
                is FatSecretResult.RateLimited -> return RawGetOutcome.Failure(retryToken)
                is FatSecretResult.ApiError -> return RawGetOutcome.Failure(retryToken)
                is FatSecretResult.NetworkError -> return RawGetOutcome.Failure(retryToken)
            }
            val retryResponse = try {
                transport.executeGet(url = url, headers = buildApiHeaders(refreshedToken))
            } catch (io: IOException) {
                return RawGetOutcome.Failure(
                    FatSecretResult.NetworkError(io.message ?: "Network error contacting FatSecret."),
                )
            } catch (ex: Exception) {
                return RawGetOutcome.Failure(
                    FatSecretResult.NetworkError(ex.message ?: "Unexpected network failure."),
                )
            }
            return RawGetOutcome.Response(retryResponse)
        }

        return RawGetOutcome.Response(firstResponse)
    }

    private suspend fun getOrFetchAccessToken(
        credentials: FatSecretCredentials,
        forceRefresh: Boolean,
    ): FatSecretResult<String> = tokenMutex.withLock {
        val now = clockMs()
        val current = cachedToken
        if (!forceRefresh &&
            current != null &&
            current.credentialsKey == credentials.cacheKey &&
            now < current.refreshAfterEpochMs
        ) {
            return@withLock FatSecretResult.Success(current.accessToken)
        }

        val rawBasic = "${credentials.clientId.trim()}:${credentials.clientSecret.trim()}"
        val encodedBasic = Base64.getEncoder()
            .encodeToString(rawBasic.toByteArray(StandardCharsets.UTF_8))
        val headers = mapOf(
            "Authorization" to "Basic $encodedBasic",
            "Content-Type" to "application/x-www-form-urlencoded",
        )
        val response = try {
            transport.executePostForm(
                url = FatSecretCredentials.OAUTH_TOKEN_URL,
                formBody = "grant_type=client_credentials&scope=basic",
                headers = headers,
            )
        } catch (io: IOException) {
            return@withLock FatSecretResult.NetworkError(
                io.message ?: "Unable to reach FatSecret OAuth server.",
            )
        } catch (ex: Exception) {
            return@withLock FatSecretResult.NetworkError(
                ex.message ?: "Unexpected OAuth network failure.",
            )
        }

        if (response.code !in 200..299) {
            val mappedError = mapErrorResponse(response)
            return@withLock if (response.code == 400 || response.code == 401) {
                FatSecretResult.InvalidCredentials(mappedErrorMessage(mappedError))
            } else {
                mappedError
            }
        }

        val parsedError = FatSecretJsonParser.parseErrorPayload(response.body)
        if (parsedError != null) {
            return@withLock mapApiError(response.code, parsedError)
        }

        val parsedToken = FatSecretJsonParser.parseOAuthToken(response.body)
            ?: return@withLock FatSecretResult.InvalidCredentials("Invalid OAuth token response.")

        val validSeconds = (parsedToken.expiresInSeconds - TOKEN_REFRESH_BUFFER_SECONDS)
            .coerceAtLeast(0L)
        cachedToken = CachedToken(
            accessToken = parsedToken.accessToken,
            refreshAfterEpochMs = now + validSeconds * 1_000L,
            credentialsKey = credentials.cacheKey,
        )
        FatSecretResult.Success(parsedToken.accessToken)
    }

    private suspend fun invalidateCachedToken() {
        tokenMutex.withLock {
            cachedToken = null
        }
    }

    private fun buildApiHeaders(accessToken: String?): Map<String, String> = buildMap {
        put("Content-Type", "application/json")
        if (!accessToken.isNullOrBlank()) {
            put("Authorization", "Bearer $accessToken")
        }
    }

    private fun <T> handleResponse(
        response: FatSecretHttpResponse,
        parser: (String) -> T?,
        emptyMessage: String,
    ): FatSecretResult<T> {
        val errorPayload = FatSecretJsonParser.parseErrorPayload(response.body)
        if (errorPayload != null) {
            return mapApiError(response.code, errorPayload)
        }
        if (response.code !in 200..299) {
            return mapErrorResponse(response)
        }
        val parsed = parser(response.body)
            ?: return FatSecretResult.ApiError(code = null, message = emptyMessage)
        return FatSecretResult.Success(parsed)
    }

    private fun mapErrorResponse(response: FatSecretHttpResponse): FatSecretResult<Nothing> {
        val payload = FatSecretJsonParser.parseErrorPayload(response.body)
        if (payload != null) {
            return mapApiError(response.code, payload)
        }
        return when (response.code) {
            401, 403 -> FatSecretResult.InvalidCredentials("Authentication failed (HTTP ${response.code}).")
            429 -> FatSecretResult.RateLimited("FatSecret rate limit reached. Try again shortly.")
            else -> FatSecretResult.ApiError(
                code = response.code,
                message = "FatSecret request failed (HTTP ${response.code}).",
            )
        }
    }

    private fun mapApiError(httpCode: Int, payload: FatSecretApiErrorPayload): FatSecretResult<Nothing> {
        val code = payload.code
        val message = payload.message.ifBlank { "FatSecret API error." }
        return when {
            code == ERROR_CODE_INVALID_IP -> {
                val ip = FatSecretJsonParser.extractIpAddress(message)
                FatSecretResult.IpNotAllowlisted(detectedIp = ip, message = message)
            }
            code == ERROR_CODE_RATE_LIMITED || httpCode == 429 -> {
                FatSecretResult.RateLimited(message)
            }
            code == ERROR_CODE_MISSING_OAUTH ||
                code == ERROR_CODE_INVALID_OAUTH ||
                code == ERROR_CODE_INVALID_TOKEN ||
                httpCode == 401 -> {
                FatSecretResult.InvalidCredentials(message)
            }
            else -> FatSecretResult.ApiError(code = code ?: httpCode, message = message)
        }
    }

    private fun isTokenExpiredResponse(response: FatSecretHttpResponse): Boolean {
        if (response.code == 401) return true
        val payload = FatSecretJsonParser.parseErrorPayload(response.body)
        return payload?.code == ERROR_CODE_INVALID_TOKEN
    }

    private fun shouldFallbackEndpoint(response: FatSecretHttpResponse): Boolean {
        if (response.code == 404) return true
        val payload = FatSecretJsonParser.parseErrorPayload(response.body) ?: return false
        if (payload.code == ERROR_CODE_UNKNOWN_METHOD || payload.code == ERROR_CODE_MISSING_SCOPE) {
            return true
        }
        val lowerMsg = payload.message.lowercase()
        return lowerMsg.contains("unknown method") || lowerMsg.contains("method not found")
    }

    private fun mappedErrorMessage(result: FatSecretResult<*>): String = when (result) {
        is FatSecretResult.Success -> ""
        is FatSecretResult.InvalidCredentials -> result.message
        is FatSecretResult.IpNotAllowlisted -> result.message
        is FatSecretResult.RateLimited -> result.message
        is FatSecretResult.ApiError -> result.message
        is FatSecretResult.NetworkError -> result.message
        FatSecretResult.NotConfigured -> "FatSecret credentials are not configured."
    }

    private fun urlEncode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    private sealed interface RawGetOutcome {
        data class Response(val response: FatSecretHttpResponse) : RawGetOutcome
        data class Failure(val result: FatSecretResult<Nothing>) : RawGetOutcome
    }

    companion object {
        private const val TOKEN_REFRESH_BUFFER_SECONDS = 60L
        private const val ERROR_CODE_MISSING_OAUTH = 2
        private const val ERROR_CODE_INVALID_OAUTH = 3
        private const val ERROR_CODE_UNKNOWN_METHOD = 10
        private const val ERROR_CODE_RATE_LIMITED = 12
        private const val ERROR_CODE_INVALID_TOKEN = 13
        private const val ERROR_CODE_MISSING_SCOPE = 14
        private const val ERROR_CODE_INVALID_IP = 21
    }
}
