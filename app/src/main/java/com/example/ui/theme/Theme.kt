package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme =
  darkColorScheme(
    primary = CreamEspresso,
    secondary = TaupeGray,
    tertiary = SoftTerracotta,
    background = DeepEspressoBg,
    surface = DarkWoodCard,
    onPrimary = DeepEspressoBg,
    onSecondary = DeepEspressoBg,
    onTertiary = DeepEspressoBg,
    onBackground = TextLight,
    onSurface = TextLight
  )

private val LightColorScheme =
  lightColorScheme(
    primary = WarmEspresso,
    secondary = WarmTaupe,
    tertiary = WarmClay,
    background = SoftPaperBg,
    surface = SoftSandCard,
    onPrimary = SoftPaperBg,
    onSecondary = SoftPaperBg,
    onTertiary = SoftPaperBg,
    onBackground = TextDark,
    onSurface = TextDark
  )

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  // Force our gorgeous custom theme instead of generic Android dynamic system colors for a cohesive brand experience
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit,
) {
  val colorScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }

      darkTheme -> DarkColorScheme
      else -> LightColorScheme
    }

  MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
