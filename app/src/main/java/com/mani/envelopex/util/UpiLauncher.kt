package com.mani.envelopex.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat

/** Opens a UPI deep link in the user's chosen UPI app. Never sends data anywhere else. */
object UpiLauncher {

    fun canHandle(context: Context, uri: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri))
        return context.packageManager.queryIntentActivities(intent, 0).isNotEmpty()
    }

    /**
     * Returns true when a UPI activity was found and launched. The chooser is used so
     * the user keeps control over which UPI app receives the request.
     */
    fun launch(context: Context, uri: String, chooserTitle: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        if (context.packageManager.queryIntentActivities(intent, 0).isEmpty()) return false
        val chooser = Intent.createChooser(intent, chooserTitle)
            .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        ContextCompat.startActivity(context, chooser, null)
        return true
    }
}
