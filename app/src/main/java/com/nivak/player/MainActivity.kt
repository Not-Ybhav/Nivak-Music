package com.nivak.player

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.nivak.player.data.updates.UpdatesAndAnnouncementsRepository
import com.nivak.player.ui.NivakApp
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private var openAnnouncementsRequestNonce by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.getBooleanExtra(UpdatesAndAnnouncementsRepository.EXTRA_OPEN_ANNOUNCEMENTS, false) == true) {
            openAnnouncementsRequestNonce++
        }
        enableEdgeToEdge()
        setContent {
            NivakApp(openAnnouncementsNonce = openAnnouncementsRequestNonce)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(UpdatesAndAnnouncementsRepository.EXTRA_OPEN_ANNOUNCEMENTS, false)) {
            openAnnouncementsRequestNonce++
        }
    }
}
