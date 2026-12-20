package com.torch.launcher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.torch.launcher.core.AppGraph
import com.torch.launcher.ui.MainScreen
import com.torch.launcher.ui.theme.SfTheme

class MainActivity : ComponentActivity() {

    private var resumeAtMs: Long = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppGraph.profile.recordLaunch()
        setContent {
            SfTheme(dark = false) {
                MainScreen()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeAtMs = System.currentTimeMillis()
    }

    override fun onPause() {
        super.onPause()
        if (resumeAtMs > 0L) {
            val minutes = (System.currentTimeMillis() - resumeAtMs) / 60000L
            if (minutes > 0) AppGraph.profile.addPlayMinutes(minutes)
            resumeAtMs = 0L
        }
    }
}
