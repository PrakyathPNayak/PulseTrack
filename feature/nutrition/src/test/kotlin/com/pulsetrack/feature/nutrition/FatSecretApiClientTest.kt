package com.pulsetrack.feature.nutrition

import com.pulsetrack.feature.nutrition.data.FatSecretApiClient
import com.pulsetrack.feature.nutrition.data.FatSecretCredentials
import com.pulsetrack.feature.nutrition.data.FatSecretHttpResponse
import com.pulsetrack.feature.nutrition.data.FatSecretHttpTransport
import com.pulsetrack.feature.nutrition.data.FatSecretResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeTransport(
    private val getHandler: (url: String, headers: Map<String, String>) -> FatSecretHttpResponse,
    private val postHandler: (url: String, formBody: String, headers: Map<String, String>) -> FatSecretHttpResponse = { _, _, _ ->
        FatSecretHttpResponse(200, """{"access_token":"tok_1","expires_in":3600,"token_type":"Bearer"}""")
    },
) : FatSecretHttpTransport {
    val getRequests = mutableListOf<Pair<String, Map<String, String>>>()
    val postRequests = mutableListOf<Triple<String, String, Map<String, String>>>()

    override suspend fun executeGet(url: String, headers: Map<String, String>): FatSecretHttpResponse {
        getRequests.add(url to headers)
        return getHandler(url, headers)
    }

    override suspend fun executePostForm(
        url: String,
        formBody: String,
        headers: Map<String, String>,
    ): FatSecretHttpResponse {
        postRequests.add(Triple(url, formBody, headers))
        return postHandler(url, formBody, headers)
    }
}

class FatSecretApiClientTest {

    private val testCreds = FatSecretCredentials(
        clientId = "test_client_id",
        clientSecret = "test_client_secret",
    )

    private val bananaV5Json = """
        {
          "food": {
            "food_id": "33691",
            "food_name": "Banana",
            "servings": {
              "serving": {
                "serving_id": "s1",
                "serving_description": "1 medium (118g)",
                "calories": "105",
                "protein": "1.29",
                "carbohydrate": "26.95",
                "fat": "0.39",
                "is_default": "1"
              }
            }
          }
        }
    """.trimIndent()

    @Test
    fun getFoodById_usesExactV5UrlAndCachesOAuthToken() = runTest {
        var nowMs = 1_000_000L
        val transport = FakeTransport(
            getHandler = { _, _ -> FatSecretHttpResponse(200, bananaV5Json) },
        )
        val client = FatSecretApiClient(transport = transport, clockMs = { nowMs })

        val first = client.getFoodById("33691", testCreds)
        assertTrue(first is FatSecretResult.Success)
        assertEquals("Banana", (first as FatSecretResult.Success).data.name)

        // Advance 30 minutes (still before 3600s - 60s buffer) -> token MUST be reused.
        nowMs += 1_800_000L
        val second = client.getFoodById("33691", testCreds)
        assertTrue(second is FatSecretResult.Success)

        assertEquals(1, transport.postRequests.size)
        assertEquals("https://oauth.fatsecret.com/connect/token", transport.postRequests[0].first)
        assertEquals("grant_type=client_credentials&scope=basic", transport.postRequests[0].second)
        assertTrue(transport.postRequests[0].third["Authorization"]!!.startsWith("Basic "))

        assertEquals(
            "https://platform.fatsecret.com/rest/food/v5?food_id=33691&format=json",
            transport.getRequests[0].first,
        )
        assertEquals("Bearer tok_1", transport.getRequests[0].second["Authorization"])
        assertEquals("application/json", transport.getRequests[0].second["Content-Type"])

        // Advance past expiry buffer (3540s) -> token refreshes automatically.
        nowMs += 1_800_000L
        client.getFoodById("33691", testCreds)
        assertEquals(2, transport.postRequests.size)
    }

    @Test
    fun getFoodById_refreshesTokenOnceOnErrorCode13() = runTest {
        var tokenSeq = 0
        var getSeq = 0
        val transport = FakeTransport(
            getHandler = { _, _ ->
                getSeq++
                if (getSeq == 1) {
                    FatSecretHttpResponse(200, """{"error":{"code":13,"message":"Invalid token"}}""")
                } else {
                    FatSecretHttpResponse(200, bananaV5Json)
                }
            },
            postHandler = { _, _, _ ->
                tokenSeq++
                FatSecretHttpResponse(200, """{"access_token":"tok_$tokenSeq","expires_in":3600}""")
            },
        )
        val client = FatSecretApiClient(transport = transport)

        val result = client.getFoodById("33691", testCreds)
        assertTrue(result is FatSecretResult.Success)
        assertEquals(2, tokenSeq)
        assertEquals(2, getSeq)
        assertEquals("Bearer tok_2", transport.getRequests[1].second["Authorization"])
    }

    @Test
    fun getFoodById_parsesHttp200Code21IpAllowlistError() = runTest {
        val transport = FakeTransport(
            getHandler = { _, _ ->
                FatSecretHttpResponse(
                    200,
                    """{"error": {"code": 21, "message": "Invalid IP address detected: '152.57.65.186'"}}""",
                )
            },
        )
        val client = FatSecretApiClient(transport = transport)

        val result = client.getFoodById("33691", testCreds)
        assertTrue(result is FatSecretResult.IpNotAllowlisted)
        val ipError = result as FatSecretResult.IpNotAllowlisted
        assertEquals("152.57.65.186", ipError.detectedIp)
        // Must NOT fall back to v4 on IP allowlist error.
        assertEquals(1, transport.getRequests.size)
    }

    @Test
    fun getFoodById_fallsBackToV4WhenV5Returns404() = runTest {
        val transport = FakeTransport(
            getHandler = { url, _ ->
                if (url.contains("/rest/food/v5")) {
                    FatSecretHttpResponse(404, "Not Found")
                } else {
                    FatSecretHttpResponse(200, bananaV5Json)
                }
            },
        )
        val client = FatSecretApiClient(transport = transport)

        val result = client.getFoodById("33691", testCreds)
        assertTrue(result is FatSecretResult.Success)
        assertEquals(2, transport.getRequests.size)
        assertTrue(transport.getRequests[0].first.contains("/rest/food/v5"))
        assertTrue(transport.getRequests[1].first.contains("/rest/food/v4"))
    }

    @Test
    fun searchFoods_fallsBackToV1OnUnknownMethod() = runTest {
        val v1Json = """
            {
              "foods": {
                "total_results": "1",
                "food": {
                  "food_id": "33691",
                  "food_name": "Banana",
                  "food_description": "Per 100g - Calories: 89kcal | Fat: 0.33g | Carbs: 22.84g | Protein: 1.09g"
                }
              }
            }
        """.trimIndent()
        val transport = FakeTransport(
            getHandler = { url, _ ->
                if (url.contains("/rest/foods/search/v3")) {
                    FatSecretHttpResponse(200, """{"error":{"code":10,"message":"Unknown method"}}""")
                } else {
                    FatSecretHttpResponse(200, v1Json)
                }
            },
        )
        val client = FatSecretApiClient(transport = transport)

        val result = client.searchFoods("banana", credentials = testCreds)
        assertTrue(result is FatSecretResult.Success)
        val foods = (result as FatSecretResult.Success).data
        assertEquals(1, foods.size)
        assertEquals(89.0, foods[0].servings[0].nutrition.caloriesKcal, 0.001)
        assertTrue(transport.getRequests[0].first.contains("/rest/foods/search/v3"))
        assertTrue(transport.getRequests[1].first.contains("/rest/foods/search/v1"))
    }

    @Test
    fun proxyMode_skipsOAuthAndUsesTrimmedProxyBaseUrl() = runTest {
        val proxyCreds = FatSecretCredentials(
            clientId = "",
            clientSecret = "",
            proxyBaseUrl = "https://proxy.pulsetrack.dev///",
        )
        val transport = FakeTransport(
            getHandler = { _, _ -> FatSecretHttpResponse(200, bananaV5Json) },
        )
        val client = FatSecretApiClient(transport = transport)

        val result = client.getFoodById("33691", proxyCreds)
        assertTrue(result is FatSecretResult.Success)
        assertEquals(0, transport.postRequests.size)
        assertEquals(
            "https://proxy.pulsetrack.dev/rest/food/v5?food_id=33691&format=json",
            transport.getRequests[0].first,
        )
        assertFalse(transport.getRequests[0].second.containsKey("Authorization"))
    }

    @Test
    fun unconfiguredCredentials_returnsNotConfiguredWithoutNetworkCalls() = runTest {
        val transport = FakeTransport(
            getHandler = { _, _ -> error("Should not be called") },
        )
        val client = FatSecretApiClient(transport = transport)

        val result = client.getFoodById("33691", FatSecretCredentials())
        assertEquals(FatSecretResult.NotConfigured, result)
        assertTrue(transport.postRequests.isEmpty())
        assertTrue(transport.getRequests.isEmpty())
    }
}
