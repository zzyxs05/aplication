package com.app.treasuremap

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.app.treasuremap.core.di.AppContainer
import com.app.treasuremap.core.nav.AppNavHost
import com.app.treasuremap.ui.theme.TreasureMapTheme

/**
 * 负责配置依赖和路由
 */
class MainActivity : ComponentActivity() {

    private lateinit var container: AppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        container = AppContainer(this)

        enableEdgeToEdge()
        setContent {
            TreasureMapTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    AppNavHost(deps = container, router = container.router)
                }
            }
        }
    }
}
