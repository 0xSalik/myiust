package com.salikkhan.portico.data

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SessionVaultTest {
    @Test
    fun cookieJarSurvivesVaultRoundTrip() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val url = "https://studentservice.iust.ac.in/Services/AccountDetails".toHttpUrl()
        val now = System.currentTimeMillis()
        val jar = CookieJar()
        jar.merge(
            listOf(
                "ASP.NET_SessionId=session-value; path=/; secure; HttpOnly; SameSite=Lax",
                ".AspNet.ApplicationCookie=auth-value; path=/; expires=${java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("GMT") }.format(java.util.Date(now + 86400000L))}; secure; HttpOnly",
            ),
            url,
            now,
        )
        assertEquals(2, jar.cookies.size)
        assertTrue(jar.hasAuthCookie)

        val vault = SessionVault(context)
        vault.deleteAll()
        vault.saveCookies(jar)
        val loaded = SessionVault(context).loadCookies()
        assertNotNull(loaded)
        assertEquals(2, loaded!!.cookies.size)
        assertTrue(loaded.hasAuthCookie)
        assertEquals("session-value", loaded.cookie("ASP.NET_SessionId")?.value)
        assertEquals("auth-value", loaded.cookie(".AspNet.ApplicationCookie")?.value)
        val header = loaded.cookieHeader(url, now)
        assertTrue(header!!.contains("ASP.NET_SessionId=session-value"))
        assertTrue(header.contains(".AspNet.ApplicationCookie=auth-value"))
        vault.deleteAll()
        assertEquals(null, SessionVault(context).loadCookies())

        // Credentials use the same synchronous durable path.
        vault.saveCredentials(StoredCredentials("ID-1", "secret"))
        assertEquals("ID-1", SessionVault(context).loadCredentials()?.registrationNumber)
        vault.deleteCredentials()
        assertEquals(null, SessionVault(context).loadCredentials())
    }
}
