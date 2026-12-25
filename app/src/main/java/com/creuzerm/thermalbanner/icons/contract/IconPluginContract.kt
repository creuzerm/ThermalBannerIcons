package com.creuzerm.thermalbanner.icons.contract

import com.creuzerm.thermalbanner.icons.BuildConfig

object IconPluginContract {
    const val ACTION_ICON_PACK = "com.creuzerm.thermalbanner.ACTION_ICON_PACK"
    const val ACTION_PICK_ICON = "com.creuzerm.thermalbanner.ACTION_PICK_ICON"
    /**
     * Same value as in the manifest: `com.creuzerm.thermalbanner.icons.provider` in a release.
     * Debug builds have their own, because Android refuses two apps with the same authority.
     */
    const val AUTHORITY = BuildConfig.APPLICATION_ID + ".provider"
    const val PACK_ID = "com.creuzerm.thermalbanner.icons"

    const val EXTRA_TARGET_SURFACE = "com.creuzerm.thermalbanner.extra.TARGET_SURFACE"
    const val EXTRA_TARGET_DPI = "com.creuzerm.thermalbanner.extra.TARGET_DPI"
    const val EXTRA_PREFERRED_FORMAT = "com.creuzerm.thermalbanner.extra.PREFERRED_FORMAT"
    const val EXTRA_CONTEXT_TEXT = "com.creuzerm.thermalbanner.extra.CONTEXT_TEXT"

    const val EXTRA_ICON_ID = "com.creuzerm.thermalbanner.extra.ICON_ID"
    const val EXTRA_DISPLAY_NAME = "com.creuzerm.thermalbanner.extra.DISPLAY_NAME"
    const val EXTRA_SOURCE_LIBRARY = "com.creuzerm.thermalbanner.extra.SOURCE_LIBRARY"
    const val EXTRA_AUTHOR = "com.creuzerm.thermalbanner.extra.AUTHOR"
    const val EXTRA_LICENSE = "com.creuzerm.thermalbanner.extra.LICENSE"
    const val EXTRA_SOURCE_URL = "com.creuzerm.thermalbanner.extra.SOURCE_URL"
    const val EXTRA_RECOMMENDED_INVERT = "com.creuzerm.thermalbanner.extra.RECOMMENDED_INVERT"
    const val EXTRA_RECOMMENDED_STYLE = "com.creuzerm.thermalbanner.extra.RECOMMENDED_STYLE"
}
