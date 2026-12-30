package com.kan9774.musicapp

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration

/** Detección compartida de TV para no aplicar la píldora fuera del celular. */
fun Context.isTelevisionDevice(): Boolean {
    if (packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
        packageManager.hasSystemFeature(PackageManager.FEATURE_TELEVISION)
    ) {
        return true
    }
    val uiMode = getSystemService(UiModeManager::class.java) as? UiModeManager ?: return false
    return uiMode.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
}
