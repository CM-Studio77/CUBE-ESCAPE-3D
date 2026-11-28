package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.GamePreferencesRepository
import com.example.game.viewmodel.GameViewModel
import com.example.game.viewmodel.GameViewModelFactory
import com.example.ui.screens.ArrowCubeScreen
import com.example.ui.theme.ArrowCubeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val repository = GamePreferencesRepository(applicationContext)
        val factory = GameViewModelFactory(repository)

        setContent {
            val gameViewModel: GameViewModel = viewModel(factory = factory)
            val uiState by gameViewModel.uiState.collectAsStateWithLifecycle()
            val darkTheme = uiState.progress.darkTheme

            LaunchedEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                )
            }

            ArrowCubeTheme(darkTheme = darkTheme) {
                ArrowCubeScreen(viewModel = gameViewModel)
            }
        }
    }
}
