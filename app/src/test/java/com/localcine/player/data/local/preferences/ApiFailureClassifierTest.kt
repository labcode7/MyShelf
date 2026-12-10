package com.localcine.player.data.local.preferences

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class ApiFailureClassifierTest {

    @Test
    fun `classifies 401 402 403 and 429 as renewal-worthy errors`() {
        assertNotNull(ApiFailureClassifier.classifyHttpCode(401))
        assertNotNull(ApiFailureClassifier.classifyHttpCode(402))
        assertNotNull(ApiFailureClassifier.classifyHttpCode(403))
        assertNotNull(ApiFailureClassifier.classifyHttpCode(429))
        assertNull(ApiFailureClassifier.classifyHttpCode(500))
        assertNull(ApiFailureClassifier.classifyHttpCode(404))
    }

    @Test
    fun `ignores offline IOException so offline playback never triggers false key alerts`() {
        assertFalse(ApiFailureClassifier.isAuthOrQuotaError(IOException("Unable to resolve host")))
    }

    @Test
    fun `detects HttpException 429 and 401`() {
        val body = "{}".toResponseBody("application/json".toMediaType())
        val http429 = HttpException(Response.error<String>(429, body))
        val http401 = HttpException(Response.error<String>(401, body))
        val http503 = HttpException(Response.error<String>(503, body))

        assertTrue(ApiFailureClassifier.isAuthOrQuotaError(http429))
        assertTrue(ApiFailureClassifier.isAuthOrQuotaError(http401))
        assertFalse(ApiFailureClassifier.isAuthOrQuotaError(http503))
    }
}
