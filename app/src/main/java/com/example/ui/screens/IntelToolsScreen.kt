package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.RadioViewModel
import com.example.ui.theme.*

@Composable
fun IntelToolsScreen(viewModel: RadioViewModel) {
    var plainText by remember { mutableStateOf("") }
    var morseResult by remember { mutableStateOf("") }
    var jammerActive by remember { mutableStateOf(false) }

    val owner by viewModel.repoOwnerState.collectAsState()
    val repo by viewModel.repoNameState.collectAsState()
    val token by viewModel.tokenState.collectAsState()
    val useGitHub by viewModel.useGitHubComms.collectAsState()

    var ownerInput by remember { mutableStateOf(owner) }
    var repoInput by remember { mutableStateOf(repo) }
    var tokenInput by remember { mutableStateOf(token) }

    val morseMap = mapOf(
        'A' to ".-", 'B' to "-...", 'C' to "-.-.", 'D' to "-..", 'E' to ".", 'F' to "..-.",
        'G' to "--.", 'H' to "....", 'I' to "..", 'J' to ".---", 'K' to "-.-", 'L' to ".-..",
        'M' to "--", 'N' to "-.", 'O' to "---", 'P' to ".--.", 'Q' to "--.-", 'R' to ".-.",
        'S' to "...", 'T' to "-", 'U' to "..-", 'V' to "...-", 'W' to ".--", 'X' to "-..-",
        'Y' to "-.--", 'Z' to "--..", ' ' to "/"
    )

    fun encodeMorse(text: String): String {
        return text.uppercase().map { morseMap[it] ?: it.toString() }.joinToString(" ")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TacticalBackground)
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = TacticalCard),
            shape = RoundedCornerShape(8.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, TacticalBorder)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "GITHUB MESH & INTEL UTILITIES",
                    color = TacticalGreen,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "DECENTRALIZED SERVERLESS GITHUB PACKET SYNC",
                    color = TacticalText,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            }
        }

        // GitHub Repository Comms Configuration Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = TacticalSurface),
            shape = RoundedCornerShape(8.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, TacticalBorder)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "GITHUB SERVER MESH SYNC",
                        color = TacticalAmber,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                    Switch(
                        checked = useGitHub,
                        onCheckedChange = { viewModel.toggleGitHubMode(it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = TacticalGreen)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = ownerInput,
                    onValueChange = { ownerInput = it },
                    placeholder = { Text("GitHub Username / Org", color = TacticalGreenDim, fontFamily = FontFamily.Monospace, fontSize = 11.sp) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TacticalGreen,
                        unfocusedBorderColor = TacticalBorder,
                        focusedTextColor = TacticalText,
                        unfocusedTextColor = TacticalText
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = repoInput,
                    onValueChange = { repoInput = it },
                    placeholder = { Text("Repository Name (e.g. shadow-comms)", color = TacticalGreenDim, fontFamily = FontFamily.Monospace, fontSize = 11.sp) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TacticalGreen,
                        unfocusedBorderColor = TacticalBorder,
                        focusedTextColor = TacticalText,
                        unfocusedTextColor = TacticalText
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    placeholder = { Text("GitHub Personal Access Token (PAT)", color = TacticalGreenDim, fontFamily = FontFamily.Monospace, fontSize = 11.sp) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TacticalGreen,
                        unfocusedBorderColor = TacticalBorder,
                        focusedTextColor = TacticalText,
                        unfocusedTextColor = TacticalText
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = {
                        viewModel.configureGitHub(ownerInput, repoInput, "main", tokenInput)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TacticalGreenDark),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("APPLY GITHUB REPO MESH CONFIG", color = TacticalGreen, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        // Morse Code Encoder Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = TacticalSurface),
            shape = RoundedCornerShape(8.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, TacticalBorder)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "MORSE CODE TRANSMITTER",
                    color = TacticalAmber,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = plainText,
                    onValueChange = {
                        plainText = it
                        morseResult = encodeMorse(it)
                    },
                    placeholder = { Text("Type tactical message...", color = TacticalGreenDim, fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TacticalGreen,
                        unfocusedBorderColor = TacticalBorder,
                        focusedTextColor = TacticalText,
                        unfocusedTextColor = TacticalText
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "OUTPUT: ${if (morseResult.isEmpty()) "---" else morseResult}",
                    color = TacticalGreen,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp
                )
            }
        }

        // Signal Jammer / Freq Analyzer Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = TacticalSurface),
            shape = RoundedCornerShape(8.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, TacticalBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "FREQUENCY JAMMER & MASK",
                        color = if (jammerActive) TacticalRed else TacticalGreen,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (jammerActive) "STATUS: ACTIVE MASKING FREQS" else "STATUS: STANDBY",
                        color = TacticalText,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp
                    )
                }

                Button(
                    onClick = { jammerActive = !jammerActive },
                    colors = ButtonDefaults.buttonColors(containerColor = if (jammerActive) TacticalRed else TacticalGreenDark),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = if (jammerActive) "DEACTIVATE" else "ACTIVATE",
                        color = Color.White,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}
