package com.mani.envelopex

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.fragment.app.FragmentActivity
import com.mani.envelopex.ui.LocalAppContainer
import com.mani.envelopex.ui.EnvelopeXRoot

class MainActivity : FragmentActivity() {

    private val container by lazy { (application as EnvelopeXApp).container }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                EnvelopeXRoot()
            }
        }
    }
}
