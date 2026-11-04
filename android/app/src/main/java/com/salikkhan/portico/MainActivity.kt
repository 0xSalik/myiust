package com.salikkhan.portico

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.salikkhan.portico.ui.PorticoApp
import com.salikkhan.portico.ui.theme.PorticoTheme

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PorticoTheme {
                PorticoApp(model)
            }
        }
    }
}
