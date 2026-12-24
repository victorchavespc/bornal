package io.github.victorchavespc.bornal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.victorchavespc.bornal.ui.AppBornal
import io.github.victorchavespc.bornal.ui.TemaBornal

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { TemaBornal { AppBornal() } }
    }
}
