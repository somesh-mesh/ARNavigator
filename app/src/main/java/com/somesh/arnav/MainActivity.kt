package com.somesh.arnav

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.somesh.arnav.nav.AppNavHost
import com.somesh.arnav.ui.theme.ArColors
import com.somesh.arnav.ui.theme.ArNavigatorTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Light status/navigation bar icons over our dark UI and the camera image.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            ArNavigatorTheme {
                // Each screen handles its own insets (the AR screen draws under the bars).
                Surface(Modifier.fillMaxSize(), color = ArColors.Night) {
                    AppNavHost(modifier = Modifier.fillMaxSize())
                }
            }
        }
    }
}
