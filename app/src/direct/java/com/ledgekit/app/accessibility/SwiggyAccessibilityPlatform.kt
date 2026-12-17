package com.ledgekit.app.accessibility

import android.content.ComponentName
import android.content.Context

internal object SwiggyAccessibilityPlatform {
    fun serviceComponentName(context: Context): ComponentName =
        ComponentName(context.applicationContext, SwiggyAccessibilityService::class.java)
}
