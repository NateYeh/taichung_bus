package com.nate.taichungbus

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.nate.taichungbus.ui.BusApp
import com.nate.taichungbus.ui.TaichungBusTheme

/** 單一 Activity，介面全部由 Compose 繪製。 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TaichungBusTheme {
                BusApp()
            }
        }
    }
}
