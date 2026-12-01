package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.ui.MagnetPulseApp

class MainActivity : ComponentActivity() {

    private var pendingIncomingUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)

        pendingIncomingUri = extractTorrentOrMagnetUri(intent)

        enableEdgeToEdge()
        setContent {
            MagnetPulseApp(
                incomingUri = pendingIncomingUri,
                onConsumeIncomingUri = { pendingIncomingUri = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractTorrentOrMagnetUri(intent)?.let { uri ->
            pendingIncomingUri = uri
        }
    }

    private fun extractTorrentOrMagnetUri(intent: Intent?): Uri? {
        if (intent == null) return null
        if (intent.action == Intent.ACTION_VIEW) {
            val data = intent.data ?: return null
            val scheme = data.scheme?.lowercase()
            if (scheme == "magnet" || scheme == "content" || scheme == "file") {
                return data
            }
        }
        return null
    }
}
