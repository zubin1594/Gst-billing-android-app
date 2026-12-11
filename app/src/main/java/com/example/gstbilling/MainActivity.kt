package com.example.gstbilling

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.gstbilling.ui.BillingViewModel
import com.example.gstbilling.ui.GstBillingAppShell
import com.example.gstbilling.ui.theme.GstBillingTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as GstBillingApp
        setContent {
            val viewModel: BillingViewModel = viewModel(factory = BillingViewModel.Factory(app.repository))
            val darkMode by viewModel.darkMode.collectAsStateWithLifecycle()
            GstBillingTheme(darkTheme = darkMode) {
                GstBillingAppShell(viewModel = viewModel)
            }
        }
    }
}
