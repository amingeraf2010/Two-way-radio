package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.RadioViewModel
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WalkieTalkieScreen
import com.example.ui.theme.*

class MainActivity : ComponentActivity() {
    private var isVolumePttPressed = false
    private var radioViewModel: RadioViewModel? = null
    private var currentTabState = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                val viewModel: RadioViewModel = viewModel()
                remember { radioViewModel = viewModel }
                var currentTab by remember { mutableStateOf(0) }
                remember { currentTabState = currentTab; 0 }

                val errorMessage by viewModel.errorMessage.collectAsState()
                val snackbarHostState = remember { SnackbarHostState() }

                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { _ -> }

                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }

                LaunchedEffect(errorMessage) {
                    errorMessage?.let {
                        snackbarHostState.showSnackbar(it)
                        viewModel.clearError()
                    }
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        NavigationBar(
                            containerColor = TacticalCard,
                            tonalElevation = 8.dp
                        ) {
                            NavigationBarItem(
                                selected = currentTab == 0,
                                onClick = { currentTab = 0; currentTabState = 0 },
                                icon = { Icon(Icons.Default.Radio, contentDescription = "Walkie Talkie") },
                                label = { Text("RADIO PTT", fontFamily = FontFamily.Monospace, fontSize = 10.sp) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = TacticalGreen,
                                    unselectedIconColor = TacticalText,
                                    selectedTextColor = TacticalGreen,
                                    unselectedTextColor = TacticalText,
                                    indicatorColor = TacticalGreenDark
                                )
                            )
                            NavigationBarItem(
                                selected = currentTab == 1,
                                onClick = { currentTab = 1; currentTabState = 1 },
                                icon = { Icon(Icons.Default.Settings, contentDescription = "Settings & Info") },
                                label = { Text("SETTINGS", fontFamily = FontFamily.Monospace, fontSize = 10.sp) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = TacticalGreen,
                                    unselectedIconColor = TacticalText,
                                    selectedTextColor = TacticalGreen,
                                    unselectedTextColor = TacticalText,
                                    indicatorColor = TacticalGreenDark
                                )
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(TacticalBackground)
                            .padding(innerPadding)
                    ) {
                        when (currentTab) {
                            0 -> WalkieTalkieScreen(viewModel)
                            1 -> SettingsScreen(viewModel)
                        }
                    }
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (currentTabState == 0 && (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)) {
            if (event.repeatCount == 0) {
                when (event.action) {
                    KeyEvent.ACTION_DOWN -> {
                        if (!isVolumePttPressed) {
                            isVolumePttPressed = true
                            radioViewModel?.startPTT()
                        }
                        return true
                    }
                    KeyEvent.ACTION_UP -> {
                        if (isVolumePttPressed) {
                            isVolumePttPressed = false
                            radioViewModel?.stopPTT()
                        }
                        return true
                    }
                }
            } else {
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }
}
