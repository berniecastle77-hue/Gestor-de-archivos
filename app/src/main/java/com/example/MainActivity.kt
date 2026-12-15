package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.FileManagerApp
import com.example.ui.theme.GestorArchivosTheme
import com.example.ui.viewmodel.FileManagerViewModel

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val viewModel: FileManagerViewModel = viewModel()
      val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()

      GestorArchivosTheme(themeMode = themeMode) {
        FileManagerApp(viewModel = viewModel)
      }
    }
  }
}
