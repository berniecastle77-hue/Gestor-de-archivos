package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.FileManagerApp
import com.example.ui.theme.GestorArchivosTheme
import com.example.ui.viewmodel.FileManagerViewModel

class MainActivity : ComponentActivity() {
  private var latestIntent by mutableStateOf<Intent?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    latestIntent = intent
    enableEdgeToEdge()
    setContent {
      val viewModel: FileManagerViewModel = viewModel()
      val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()

      LaunchedEffect(latestIntent) {
        viewModel.handleIncomingIntent(latestIntent)
      }

      GestorArchivosTheme(themeMode = themeMode) {
        FileManagerApp(viewModel = viewModel)
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    latestIntent = intent
  }
}
