package com.workpaylog.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.workpaylog.app.ui.AppRoot
import com.workpaylog.app.ui.MainViewModel
import com.workpaylog.app.ui.WorkLogTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels { MainViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { WorkLogTheme { AppRoot(viewModel) } }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refresh() // a new day may have started, or a note may be waiting to be written
    }
}
