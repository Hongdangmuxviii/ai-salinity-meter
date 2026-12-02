package com.aisalt.meter

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.aisalt.meter.ui.biz.BizRoot
import com.aisalt.meter.ui.theme.SaltTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Draw edge to edge on purpose and let every screen pad for the status bar, the camera
        // cutout and the gesture bar (Android 15 enforces this for targetSdk 35).
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            SaltTheme {
                BizRoot()
            }
        }
    }
}
