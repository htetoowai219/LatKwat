package me.htetoowai.latkwat.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.Window
import android.view.WindowManager
import androidx.annotation.RequiresApi
import java.util.function.Consumer

/**
 * Isolated Android 12+ (`API 31+`) wrapper around [WindowManager] cross-window blur APIs
 * so older OS releases never link or invoke API 31+ symbols.
 */
object CrossWindowBlurCompat {

    fun isBlurEnabled(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Api31Impl.isBlurEnabled(context)
        } else {
            false
        }

    fun registerListener(
        context: Context,
        listener: Consumer<Boolean>,
    ): Consumer<Boolean>? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        Api31Impl.registerBlurListener(context, listener)
        return listener
    }

    fun unregisterListener(
        context: Context,
        listener: Consumer<Boolean>?,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || listener == null) return
        Api31Impl.unregisterBlurListener(context, listener)
    }

    fun applyImeWindowBlur(
        window: Window,
        blurEnabled: Boolean,
        blurRadiusPx: Int,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        Api31Impl.applyImeWindowBlur(
            window = window,
            blurEnabled = blurEnabled,
            blurRadiusPx = blurRadiusPx,
        )
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private object Api31Impl {
        fun isBlurEnabled(context: Context): Boolean {
            val wm = context.getSystemService(WindowManager::class.java) ?: return false
            return wm.isCrossWindowBlurEnabled
        }

        fun registerBlurListener(
            context: Context,
            listener: Consumer<Boolean>,
        ) {
            val wm = context.getSystemService(WindowManager::class.java) ?: return
            wm.addCrossWindowBlurEnabledListener(context.mainExecutor, listener)
        }

        fun unregisterBlurListener(
            context: Context,
            listener: Consumer<Boolean>,
        ) {
            val wm = context.getSystemService(WindowManager::class.java) ?: return
            wm.removeCrossWindowBlurEnabledListener(listener)
        }

        fun applyImeWindowBlur(
            window: Window,
            blurEnabled: Boolean,
            blurRadiusPx: Int,
        ) {
            val currentBg = window.decorView.background
            if (currentBg !is ColorDrawable || currentBg.color != Color.TRANSPARENT) {
                window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            }
            if ((window.attributes.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND) != 0) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            }
            window.setBackgroundBlurRadius(if (blurEnabled) blurRadiusPx.coerceAtLeast(0) else 0)
        }
    }
}
