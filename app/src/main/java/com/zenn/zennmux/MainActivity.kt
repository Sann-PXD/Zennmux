package com.zenn.zennmux

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import com.zenn.zennmux.ui.ZennmuxScreen
import com.zenn.zennmux.ui.ZennmuxTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.rgb(10, 10, 15)
        window.navigationBarColor = android.graphics.Color.rgb(10, 10, 15)
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false
        setContent {
            ZennmuxTheme {
                ZennmuxScreen()
            }
        }
    }
}
