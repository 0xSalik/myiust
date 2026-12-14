package com.salikkhan.portico.data

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SessionRetentionTests {
    private val url = "https://studentservice.iust.ac.in/Services/AccountDetails".toHttpUrl()

    @Test
    fun sessionCookiesAreKeptUntilTheServerRejectsThem() {
        val now = 1_700_000_000_000L
        val jar = CookieJar()
        jar.merge(
            listOf("ASP.NET_SessionId=session-value; path=/; secure; HttpOnly"),
            url,
            now,
        )
        val cookie = jar.cookie("ASP.NET_SessionId")
        assertNotNull(cookie)
        assertNull(cookie!!.expiresAt)
        assertTrue(cookie.isSessionCookie)
        // A week later the client still offers it; the portal decides validity.
        assertEquals(
            "ASP.NET_SessionId=session-value",
            jar.cookieHeader(url, now + 7L * 24 * 60 * 60 * 1000),
        )
    }

    @Test
    fun persistentCookiesStillExpire() {
        val now = 1_700_000_000_000L
        val jar = CookieJar()
        jar.merge(listOf("auth=value; path=/; Max-Age=3600; secure"), url, now)
        assertEquals("auth=value", jar.cookieHeader(url, now + 1000))
        assertNull(jar.cookieHeader(url, now + 7200_000L))
    }

    @Test
    fun importedSessionCookiesLoseTheirLegacySyntheticExpiry() {
        val now = 1_700_000_000_000L
        val legacy = StoredCookie(
            name = "auth",
            value = "value",
            domain = "studentservice.iust.ac.in",
            expiresAt = now - 1000,
            isSessionCookie = true,
        )
        val jar = CookieJar()
        jar.importCookies(listOf(legacy), now)
        assertEquals("auth=value", jar.cookieHeader(url, now))
        assertNull(jar.cookie("auth")!!.expiresAt)
    }

    @Test
    fun followedBlockPageIsStillRateLimited() {
        val response = PortalResponse(
            data = ByteArray(0),
            statusCode = 200,
            finalURL = "https://studentservice.iust.ac.in/Blocked.aspx?until=2026-11-23T14:36:37.3105124Z",
            headers = emptyMap(),
            text = "blocked",
            setCookieHeaders = emptyList(),
        )
        try {
            ResponseClassifier.classify(response)
            fail("Expected RateLimited")
        } catch (error: PortalError.RateLimited) {
            assertNotNull(error.untilMillis)
        }
    }

    @Test
    fun loginParserCapturesRememberMeValue() {
        val html = """
            <html><body><form action="./login">
              <input name="ctl00${'$'}MainContent${'$'}RegistrationNumber">
              <input name="ctl00${'$'}MainContent${'$'}Password" type="password">
              <input name="ctl00${'$'}MainContent${'$'}Capcha">
              <input type="checkbox" name="ctl00${'$'}MainContent${'$'}RememberMe" value="yes">
              <input type="submit" name="ctl00${'$'}MainContent${'$'}ctl07" value="Log in">
              <img src="../capcha.aspx">
            </form></body></html>
        """.trimIndent()
        val page = LoginParser.parse(html, "https://studentservice.iust.ac.in/Account/Login")
        assertEquals("ctl00\$MainContent\$RememberMe", page.rememberFieldName)
        assertEquals("yes", page.rememberValue)
    }
}
