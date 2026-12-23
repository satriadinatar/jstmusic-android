package com.satriadinatar.jstmusic

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.satriadinatar.jstmusic.core.ui.JstMusicTheme

class MainActivity : ComponentActivity() {
    private val app get() = application as JstMusicApplication

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            JstMusicTheme { JstMusicApp(app.catalog, app.lyrics, app.player) }
        }
    }

    override fun onStart() {
        super.onStart()
        app.player.connect()
    }

    override fun onStop() {
        app.player.disconnect()
        super.onStop()
    }
}
