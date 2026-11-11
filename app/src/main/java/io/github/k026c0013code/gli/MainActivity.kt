package io.github.k026c0013code.gli

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.k026c0013code.gli.presentation.GliNavHost
import io.github.k026c0013code.gli.presentation.theme.GliTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // targetSdk 36 enforces edge-to-edge; insets are handled by Scaffold (R-019).
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            GliTheme {
                GliNavHost()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        (application as GliApplication).container.standardRestriction.onOwnUiResumed()
    }

    override fun onPause() {
        (application as GliApplication).container.standardRestriction.onOwnUiPaused()
        super.onPause()
    }
}
