package com.nuvio.tv.core.tmdb

import com.nuvio.tv.data.remote.api.TmdbApi
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.Response

class TmdbKeyCheckTest {
    private val api = mockk<TmdbApi>()
    private val key = "0123456789abcdef0123456789abcdef"

    @Test fun `a key TMDB accepts is saved`() = runTest {
        coEvery { api.getConfiguration(key) } returns Response.success("{}".toResponseBody())
        assertEquals(TmdbKeyResult.SAVED, TmdbKeyManager.check(key, api))
    }

    @Test fun `a key TMDB refuses is rejected`() = runTest {
        coEvery { api.getConfiguration(key) } returns Response.error(401, "{}".toResponseBody())
        assertEquals(TmdbKeyResult.REJECTED, TmdbKeyManager.check(key, api))
    }

    @Test fun `no connection is not reported as a wrong key`() = runTest {
        coEvery { api.getConfiguration(key) } throws IOException("offline")
        assertEquals(TmdbKeyResult.UNREACHABLE, TmdbKeyManager.check(key, api))
        coEvery { api.getConfiguration(key) } returns Response.error(503, "{}".toResponseBody())
        assertEquals(TmdbKeyResult.UNREACHABLE, TmdbKeyManager.check(key, api))
    }

    @Test fun `the read token and malformed keys are caught without asking TMDB`() = runTest {
        assertEquals(TmdbKeyResult.READ_TOKEN, TmdbKeyManager.check("eyJhbGciOiJIUzI1NiJ9.e30.x", api))
        assertEquals(TmdbKeyResult.REJECTED, TmdbKeyManager.check("not a key", api))
        coVerify(exactly = 0) { api.getConfiguration(any()) }
    }
}
