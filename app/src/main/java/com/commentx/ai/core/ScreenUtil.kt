package com.commentx.ai.core

import android.content.Context
import android.hardware.display.DisplayManager
import android.util.DisplayMetrics
import android.util.Size
import android.view.Display

/** Real physical display size in the current orientation (includes system bars). */
@Suppress("DEPRECATION")
fun Context.realScreenSize(): Size {
    val dm = DisplayMetrics()
    getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(dm)
    return Size(dm.widthPixels, dm.heightPixels)
}

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
