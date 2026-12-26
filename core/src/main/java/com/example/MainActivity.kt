package com.example

import android.content.Intent
import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.ui.AmanApp
import com.example.viewmodel.AmanViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: AmanViewModel by viewModels()

    override fun onStart() {
        super.onStart()
        com.example.service.AppVisibility.visibleActivities++
    }

    override fun onResume() {
        super.onResume()
        // Covers phones that kill background wake-ups: opening the app reconnects too.
        lifecycleScope.launch(Dispatchers.IO) { com.example.adb.AdbWirelessManager.reconnect(applicationContext) }
    }

    override fun onStop() {
        super.onStop()
        com.example.service.AppVisibility.visibleActivities =
            (com.example.service.AppVisibility.visibleActivities - 1).coerceAtLeast(0)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.example.adb.AdbWirelessManager.init(applicationContext)
        com.example.adb.WifiReconnectReceiver.watch(applicationContext)


        enableEdgeToEdge()

        val initialOpenActiveCall = intent?.getBooleanExtra("extra_open_active_call", false) == true
        val initialDialNumber = extractDialNumber(intent)

        setContent {
            AmanApp(
                viewModel = viewModel,
                initialOpenActiveCall = initialOpenActiveCall,
                initialDialNumber = initialDialNumber
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDialNumber(intent)?.let { viewModel.setDialpadNumber(it) }
    }

    private fun extractDialNumber(intent: Intent?): String? {
        if (intent == null) return null
        val fromExtra = intent.getStringExtra("extra_call_number")
        if (!fromExtra.isNullOrBlank()) return fromExtra
        val data = intent.data
        return if (data?.scheme == "tel") data.schemeSpecificPart else null
    }
}
