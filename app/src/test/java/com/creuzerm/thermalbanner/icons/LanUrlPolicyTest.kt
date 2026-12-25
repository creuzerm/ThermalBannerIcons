package com.creuzerm.thermalbanner.icons

import com.creuzerm.thermalbanner.icons.ai.LanUrlPolicy
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Plain http:// is allowed only to a vision server on the user's own network. */
class LanUrlPolicyTest {

    @Test
    fun plainHttp_toYourOwnNetwork_isAllowed() {
        listOf(
            "http://192.168.1.50:11434",
            "http://10.0.0.7:8080/",
            "http://172.20.4.2:1234",
            "http://127.0.0.1:11434",
            "http://localhost:11434",
            "http://169.254.3.3",
            "http://[::1]:11434",
            "http://[fd12:3456::1]:8080",
            "http://nas:11434",
            "http://ollama.local:11434",
            "http://server.home.arpa",
            "http://box.lan:8000"
        ).forEach { assertNull(it, LanUrlPolicy.problemWith(it)) }
    }

    @Test
    fun plainHttp_toTheInternet_isRefused() {
        listOf(
            "http://api.example.com/v1",
            "http://8.8.8.8:11434",
            "http://172.32.0.1",
            "http://192.169.1.1",
            "http://11.0.0.1",
            "http://[2001:db8::1]:8080",
            "http://local.example.com"
        ).forEach { assertNotNull(it, LanUrlPolicy.problemWith(it)) }
    }

    @Test
    fun https_isAlwaysAllowed_andOtherSchemesAreNot() {
        assertNull(LanUrlPolicy.problemWith("https://api.example.com/v1"))
        assertNull(LanUrlPolicy.problemWith("https://8.8.8.8"))
        assertNull("blank means not set up", LanUrlPolicy.problemWith("   "))
        assertNotNull(LanUrlPolicy.problemWith("ftp://192.168.1.2"))
        assertNotNull(LanUrlPolicy.problemWith("192.168.1.2:11434"))
        assertNotNull(LanUrlPolicy.problemWith("http://"))
    }
}
