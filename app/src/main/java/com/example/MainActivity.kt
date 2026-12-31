package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.data.AiRepository
import com.example.data.AuthRepository
import com.example.data.PartyRepository
import com.example.ui.MainAppContent
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
    private val authRepository = AuthRepository()
    private val partyRepository by lazy { PartyRepository(this) }
    private val aiRepository = AiRepository()
    private var pendingInviteCode by mutableStateOf<String?>(null)

    private fun extractJoinCode(intent: Intent?): String? {
        val uri = intent?.data ?: return null
        val fromParam = uri.getQueryParameter("join")
            ?: uri.getQueryParameter("code")
            ?: uri.lastPathSegment?.takeIf { uri.scheme == "partybingo" && it != "join" }
        return fromParam
            ?.trim()
            ?.removePrefix("#")
            ?.uppercase()
            ?.takeIf { it.length in 4..12 }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with intent before UI or Firebase operations
        configureAppCheck(this, intent)
        extractJoinCode(intent)?.let { pendingInviteCode = it }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            MyApplicationTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    MainAppContent(
                        activity = this,
                        authRepository = authRepository,
                        partyRepository = partyRepository,
                        aiRepository = aiRepository,
                        pendingInviteCode = pendingInviteCode,
                        onConsumeInviteCode = { pendingInviteCode = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractJoinCode(intent)?.let { pendingInviteCode = it }
    }
}
