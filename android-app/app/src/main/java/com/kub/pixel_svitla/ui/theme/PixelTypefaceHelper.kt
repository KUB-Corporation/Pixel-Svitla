package com.kub.pixel_svitla.ui.theme

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.os.Build
import androidx.core.content.res.ResourcesCompat
import com.kub.pixel_svitla.R

object PixelTypefaceHelper {
    fun uiPixelTypeface(context: Context, weight: Int = 550): Typeface {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val res = context.resources
                val jerseyFamily = FontFamily.Builder(
                    Font.Builder(res, R.font.jersey10_400).build()
                ).build()
                val handjetFamily = FontFamily.Builder(
                    Font.Builder(res, R.font.handjet)
                        .setFontVariationSettings("'wght' $weight")
                        .build()
                ).build()
                val pressFamily = FontFamily.Builder(
                    Font.Builder(res, R.font.press_start_2p).build()
                ).build()
                return Typeface.CustomFallbackBuilder(jerseyFamily)
                    .addCustomFallback(handjetFamily)
                    .addCustomFallback(pressFamily)
                    .build()
            }
        }
        return runCatching { ResourcesCompat.getFont(context, R.font.handjet) }.getOrNull()
            ?: Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }

    fun dotoTypeface(context: Context, extraBold: Boolean = true): Typeface {
        val dotoRes = if (extraBold) R.font.doto_800 else R.font.doto_700
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val res = context.resources
                val dotoFamily = FontFamily.Builder(
                    Font.Builder(res, dotoRes).build()
                ).build()
                val handjetFamily = FontFamily.Builder(
                    Font.Builder(res, R.font.handjet)
                        .setFontVariationSettings("'wght' ${if (extraBold) 750 else 650}")
                        .build()
                ).build()
                val pressFamily = FontFamily.Builder(
                    Font.Builder(res, R.font.press_start_2p).build()
                ).build()
                return Typeface.CustomFallbackBuilder(dotoFamily)
                    .addCustomFallback(handjetFamily)
                    .addCustomFallback(pressFamily)
                    .build()
            }
        }
        return runCatching { ResourcesCompat.getFont(context, dotoRes) }.getOrNull()
            ?: Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
}
