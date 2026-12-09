package com.cyberlab.app.i18n

import androidx.compose.runtime.staticCompositionLocalOf

/** Current language, provided once at the root and read by every screen. */
val LocalLang = staticCompositionLocalOf { Lang.EN }

/** Current string table. `LocalStrings.current[K.termStop]` — typo-proof and instant to switch. */
val LocalStrings = staticCompositionLocalOf { EnStrings }
