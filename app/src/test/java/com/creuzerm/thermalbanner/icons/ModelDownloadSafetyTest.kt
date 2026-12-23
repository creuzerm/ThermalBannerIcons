package com.creuzerm.thermalbanner.icons

import com.creuzerm.thermalbanner.icons.ai.ModelDownloadManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Model downloads stay on HTTPS, and model file names cannot leave the models folder. */
class ModelDownloadSafetyTest {

    private val start = "https://huggingface.co/org/repo/resolve/main/model.litertlm"

    @Test
    fun httpsRedirects_areFollowed_includingRelativeOnes() {
        assertEquals(
            "https://cdn-lfs.example.org/abc?x=1",
            ModelDownloadManager.resolveRedirectUrl(start, "https://cdn-lfs.example.org/abc?x=1")
        )
        assertEquals(
            "https://huggingface.co/org/repo/resolve/v2/model.litertlm",
            ModelDownloadManager.resolveRedirectUrl(start, "/org/repo/resolve/v2/model.litertlm")
        )
    }

    @Test
    fun redirectsOffHttps_areRefused() {
        assertThrows(IllegalArgumentException::class.java) {
            ModelDownloadManager.resolveRedirectUrl(start, "http://cdn.example.org/model.litertlm")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ModelDownloadManager.resolveRedirectUrl(start, "ftp://cdn.example.org/model.litertlm")
        }
    }

    @Test
    fun modelFileNames_mustBePlainNames() {
        assertTrue(ModelDownloadManager.isSafeModelFileName("gemma-4-E2B-it.litertlm"))
        assertTrue(ModelDownloadManager.isSafeModelFileName("custom_model.litertlm"))
        assertFalse(ModelDownloadManager.isSafeModelFileName(null))
        assertFalse(ModelDownloadManager.isSafeModelFileName(""))
        assertFalse(ModelDownloadManager.isSafeModelFileName("."))
        assertFalse(ModelDownloadManager.isSafeModelFileName(".."))
        assertFalse(ModelDownloadManager.isSafeModelFileName("../shared_prefs/companion_ai_prefs.xml"))
        assertFalse(ModelDownloadManager.isSafeModelFileName("sub/model.litertlm"))
    }
}
