package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.RadioViewModel
import com.example.ui.theme.*

@Composable
fun SettingsScreen(viewModel: RadioViewModel) {
    var agentNameInput by remember { mutableStateOf(viewModel.agentName) }
    var passphraseInput by remember { mutableStateOf(viewModel.currentPassphrase) }
    var savedMessage by remember { mutableStateOf(false) }

    val activeChannel by viewModel.activeChannel.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TacticalBackground)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = TacticalCard),
            shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, TacticalBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "OPERATIVE CONFIGURATION",
                    color = TacticalGreen,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 15.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Configure your call sign and per-channel encryption passphrase.",
                    color = TacticalText,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            }
        }

        // Agent Name
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = TacticalSurface),
            shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, TacticalBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "CALL SIGN (DISPLAY NAME)",
                    color = TacticalAmber,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = agentNameInput,
                    onValueChange = { agentNameInput = it },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TacticalGreen,
                        unfocusedBorderColor = TacticalBorder,
                        focusedTextColor = TacticalText,
                        unfocusedTextColor = TacticalText
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        viewModel.agentName = agentNameInput
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TacticalGreenDark),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("SAVE CALL SIGN", color = TacticalGreen, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Passphrase for current channel (applied on Save)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = TacticalSurface),
            shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, TacticalBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "CHANNEL PASSPHRASE (${activeChannel.name})",
                    color = TacticalAmber,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Enter passphrase to encrypt/decrypt messages on this channel (applied when you press Save).",
                    color = TacticalText,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = passphraseInput,
                    onValueChange = {
                        passphraseInput = it
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    placeholder = { Text("Enter secret passphrase...", color = TacticalGreenDim, fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TacticalGreen,
                        unfocusedBorderColor = TacticalBorder,
                        focusedTextColor = TacticalText,
                        unfocusedTextColor = TacticalText
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        viewModel.applyPassphrase(passphraseInput)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TacticalGreenDark),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("SAVE PASSPHRASE", color = TacticalGreen, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Notice about Internet and SOS
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = TacticalCard),
            shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, TacticalBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "SYSTEM NOTICES",
                    color = TacticalAmber,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "• INTERNET REQUIREMENT: This application requires active internet connection to sync messages and voice packets via Cloud Firestore.\n• SOS DISCLAIMER: The Emergency S.O.S beacon only posts an emergency broadcast message to the active channel. It does NOT contact emergency services or authorities.",
                    color = TacticalText,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            }
        }
    }
}
