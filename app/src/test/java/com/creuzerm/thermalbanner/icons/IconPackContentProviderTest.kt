package com.creuzerm.thermalbanner.icons

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.creuzerm.thermalbanner.icons.contract.IconPluginContract
import com.creuzerm.thermalbanner.icons.provider.IconPackContentProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric

/** The provider other apps read icons from must stay read-only and answer only its own paths. */
@RunWith(AndroidJUnit4::class)
class IconPackContentProviderTest {

    private lateinit var provider: IconPackContentProvider
    private fun uri(path: String) = Uri.parse("content://${IconPluginContract.AUTHORITY}/$path")

    @Before
    fun setUp() {
        provider = Robolectric.buildContentProvider(IconPackContentProvider::class.java).create().get()
    }

    @Test
    fun typesMatchTheContract() {
        assertEquals("image/svg+xml", provider.getType(uri("icon/tabler%3Astar")))
        assertEquals("image/svg+xml", provider.getType(uri("icon/tabler%3Astar?format=svg")))
        assertEquals("image/png", provider.getType(uri("icon/tabler%3Astar?format=png&size=128")))
        assertEquals("vnd.android.cursor.dir/vnd.${IconPluginContract.AUTHORITY}.icons", provider.getType(uri("icons")))
        assertEquals("vnd.android.cursor.item/vnd.${IconPluginContract.AUTHORITY}.pack", provider.getType(uri("pack")))
        assertNull(provider.getType(uri("somewhere/else")))
    }

    @Test
    fun anyModeButRead_isRefused() {
        for (mode in listOf("w", "rw", "rwt", "wa")) {
            assertThrows("mode $mode", IllegalArgumentException::class.java) {
                provider.openFile(uri("icon/tabler%3Astar"), mode)
            }
        }
    }

    @Test
    fun pathsOutsideTheContract_openNothing() {
        assertNull(provider.openFile(uri("pack"), "r"))
        assertNull(provider.openFile(uri("../../databases/icons.db"), "r"))
        assertNull(provider.query(uri("somewhere/else"), null, null, null, null))
    }

    @Test
    fun writes_areRefused() {
        assertThrows(UnsupportedOperationException::class.java) { provider.insert(uri("icons"), null) }
        assertThrows(UnsupportedOperationException::class.java) { provider.update(uri("icons"), null, null, null) }
        assertThrows(UnsupportedOperationException::class.java) { provider.delete(uri("icons"), null, null) }
    }
}
