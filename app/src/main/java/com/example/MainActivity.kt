package com.example

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.RadioViewModel
import com.example.ui.screens.IntelToolsScreen
import com.example.ui.screens.RadarScreen
import com.example.ui.screens.WalkieTalkieScreen
import com.example.ui.theme.*

class MainActivity : ComponentActivity() {
    private var isVolumePttPressed = false
    private var radioViewModel: RadioViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                val viewModel: RadioViewModel = viewModel()
                remember { radioViewModel = viewModel }
                var currentTab by remember { mutableStateOf(0) }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    bottomBar = {
                        NavigationBar(
                            containerColor = TacticalCard,
                            tonalElevation = 8.dp
                        ) {
                            NavigationBarItem(
                                selected = currentTab == 0,
                                onClick = { currentTab = 0 },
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
                                onClick = { currentTab = 1 },
                                icon = { Icon(Icons.Default.Radar, contentDescription = "Radar") },
                                label = { Text("RADAR & MESH", fontFamily = FontFamily.Monospace, fontSize = 10.sp) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = TacticalGreen,
                                    unselectedIconColor = TacticalText,
                                    selectedTextColor = TacticalGreen,
                                    unselectedTextColor = TacticalText,
                                    indicatorColor = TacticalGreenDark
                                )
                            )
                            NavigationBarItem(
                                selected = currentTab == 2,
                                onClick = { currentTab = 2 },
                                icon = { Icon(Icons.Default.Lock, contentDescription = "Intel Tools") },
                                label = { Text("INTEL TOOLS", fontFamily = FontFamily.Monospace, fontSize = 10.sp) },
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
                            1 -> RadarScreen(viewModel)
                            2 -> IntelToolsScreen(viewModel)
                        }
                    }
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            when (event.action) {
                KeyEvent.ACTION_DOWN -> {
                    if (!isVolumePttPressed) {
                        isVolumePttPressed = true
                        radioViewModel?.startPTT()
                    }
                    return true // Consume event so volume doesn't change
                }
                KeyEvent.ACTION_UP -> {
                    if (isVolumePttPressed) {
                        isVolumePttPressed = false
                        radioViewModel?.stopPTT()
                    }
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }
}
