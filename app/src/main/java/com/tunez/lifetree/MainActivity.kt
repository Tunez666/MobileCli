package com.tunez.lifetree

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.tunez.lifetree.data.sync.OfflineRuntime
import com.tunez.lifetree.ui.LifeTreeApp
import com.tunez.lifetree.ui.theme.LifeTreeTheme

class MainActivity : ComponentActivity() {

    override fun onStart() {
        super.onStart()
        OfflineRuntime.get(this).requestSync()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            LifeTreeTheme {
                LifeTreeApp()
            }
        }
    }
}