package com.workpaylog.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.workpaylog.app.ui.AppRoot
import com.workpaylog.app.ui.MainViewModel
import com.workpaylog.app.ui.SevaPayTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels { MainViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        val bars = SystemBarStyle.dark(Color.TRANSPARENT) // light icons on the dark green, always
        enableEdgeToEdge(bars, bars)
        super.onCreate(savedInstanceState)
        setContent { SevaPayTheme { AppRoot(viewModel) } }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onForeground() // a new day may have started, or a note may be waiting to be written
    }

    override fun onStop() {
        viewModel.onBackground()
        super.onStop()
    }
}
