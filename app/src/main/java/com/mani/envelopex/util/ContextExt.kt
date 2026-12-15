package com.mani.envelopex.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper

/** Finds the hosting Activity from a Compose LocalContext (which may be a ContextWrapper). */
tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
