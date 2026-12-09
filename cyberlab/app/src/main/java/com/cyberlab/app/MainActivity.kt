package com.cyberlab.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.cyberlab.app.ui.CyberLabTheme
import com.cyberlab.app.ui.RootScreen

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val graph = (application as CyberLabApp).graph
        setContent {
            CyberLabTheme {
                RootScreen(graph)
            }
        }
    }
}
