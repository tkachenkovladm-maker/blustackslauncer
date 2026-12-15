package com.bluelauncher

import android.content.ComponentName
import android.graphics.Bitmap

data class AppInfo(val label: String, val cn: ComponentName, val icon: Bitmap) {
    val key: String get() = cn.flattenToString()
}
