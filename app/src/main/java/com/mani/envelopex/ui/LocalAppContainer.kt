package com.mani.envelopex.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.mani.envelopex.di.AppContainer

val LocalAppContainer = staticCompositionLocalOf<AppContainer> {
    error("AppContainer was not provided")
}
