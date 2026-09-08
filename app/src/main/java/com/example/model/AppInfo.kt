package com.example.model

import android.graphics.drawable.Drawable

data class AppInfo(
    val packageName: String,
    val appName: String,
    val isLocked: Boolean,
    val isSystemApp: Boolean,
    val icon: Drawable? = null
)

enum class FilterType {
    ALL,
    LOCKED,
    UNLOCKED
}
