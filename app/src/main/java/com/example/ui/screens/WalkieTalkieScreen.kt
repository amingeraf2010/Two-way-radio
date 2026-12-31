package com.example.ui.screens

import android.Manifest
import android.os.Vibrator
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.RadioViewModel
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalkieTalkieScreen(viewModel: RadioViewModel) {
    val context = LocalContext.current
    val activeChannel by viewModel.activeChannel.collectAsState()
    val channels by viewModel.channels.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val isTransmitting by viewModel.isTransmitting.collectAsState()
    val encryptionEnabled by viewModel.encryptionEnabled.collectAsState()
    val squelchLevel by viewModel.squelchLevel.collectAsState()
    val voxEnabled by viewModel.voxEnabled.collectAsState()
    val fhssEnabled by viewModel.fhssEnabled.collectAsState()
    val scramblerEnabled by viewModel.scramblerEnabled.collectAsState()

    var showChannelDialog by remember { mutableStateOf(false) }
    var textInput by remember { mutableStateOf("") }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startPTT()
        }
    }

    val vibrator = remember { context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(TacticalBackground, TacticalSurface)
                )
            )
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Military Tactical Header Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = TacticalCard),
            shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, TacticalBorder)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (encryptionEnabled) TacticalGreen else TacticalAmber)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = activeChannel.name,
                                color = TacticalGreen,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 14.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "BAND: ${activeChannel.band} | FREQ: ${activeChannel.frequency}",
                            color = TacticalText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        )
                    }

                    Button(
                        onClick = { showChannelDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = TacticalGreenDark),
                        shape = RoundedCornerShape(6.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = "Channels", tint = TacticalGreen, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("CH", color = TacticalGreen, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Military Feature Toggles Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssistChip(
                        onClick = { viewModel.toggleFhss() },
                        label = { Text("FHSS: ${if (fhssEnabled) "ON" else "OFF"}", fontFamily = FontFamily.Monospace, fontSize = 10.sp) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (fhssEnabled) TacticalGreenDark else TacticalSurface,
                            labelColor = if (fhssEnabled) TacticalGreen else TacticalText
                        )
                    )
                    AssistChip(
                        onClick = { viewModel.toggleScrambler() },
                        label = { Text("SCRAMBLE: ${if (scramblerEnabled) "ON" else "OFF"}", fontFamily = FontFamily.Monospace, fontSize = 10.sp) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (scramblerEnabled) TacticalGreenDark else TacticalSurface,
                            labelColor = if (scramblerEnabled) TacticalGreen else TacticalText
                        )
                    )
                    AssistChip(
                        onClick = { viewModel.toggleVox() },
                        label = { Text("VOX: ${if (voxEnabled) "ON" else "OFF"}", fontFamily = FontFamily.Monospace, fontSize = 10.sp) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (voxEnabled) TacticalGreenDark else TacticalSurface,
                            labelColor = if (voxEnabled) TacticalGreen else TacticalText
                        )
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Center Stage: Circular PTT Button
        val infiniteTransition = rememberInfiniteTransition(label = "ptt_ring")
        val ringScale by infiniteTransition.animateFloat(
            initialValue = 1f,
            targetValue = if (isTransmitting) 1.2f else 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "ring"
        )

        Box(
            modifier = Modifier
                .size(150.dp)
                .padding(4.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isTransmitting) {
                Box(
                    modifier = Modifier
                        .size(150.dp)
                        .scale(ringScale)
                        .clip(CircleShape)
                        .background(TacticalRed.copy(alpha = 0.25f))
                )
            }

            val interactionSource = remember { MutableInteractionSource() }
            val isPressed by interactionSource.collectIsPressedAsState()

            LaunchedEffect(isPressed) {
                if (isPressed) {
                    vibrator?.vibrate(60)
                    if (viewModel.hasRecordPermission()) {
                        viewModel.startPTT()
                    } else {
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                } else {
                    if (isTransmitting) {
                        viewModel.stopPTT()
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(125.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = if (isTransmitting) listOf(TacticalRed, Color(0xFF880000))
                            else listOf(TacticalGreenDark, TacticalCard)
                        )
                    )
                    .border(
                        width = 3.dp,
                        color = if (isTransmitting) TacticalRed else TacticalGreen,
                        shape = CircleShape
                    )
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = {}
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = if (isTransmitting) Icons.Default.Mic else Icons.Default.MicNone,
                        contentDescription = "PTT Button",
                        tint = if (isTransmitting) Color.White else TacticalGreen,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isTransmitting) "TRANSMITTING" else "HOLD PTT",
                        color = if (isTransmitting) Color.White else TacticalGreen,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // Emergency SOS Beacon Button
        Button(
            onClick = { viewModel.triggerSOS() },
            colors = ButtonDefaults.buttonColors(containerColor = TacticalRed),
            shape = RoundedCornerShape(6.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
            modifier = Modifier.height(32.dp).minimumInteractiveComponentSize()
        ) {
            Icon(Icons.Default.Warning, contentDescription = "SOS", tint = Color.White, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("EMERGENCY S.O.S BEACON", color = Color.White, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp)
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Transmission Feed
        Card(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = TacticalCard),
            shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, TacticalBorder)
        ) {
            Box(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                if (messages.isEmpty()) {
                    Text(
                        text = ">> ACTIVE FREQ SCANNING...\n>> PTT OR VOLUME KEYS READY.",
                        color = TacticalGreenDim,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(messages) { msg ->
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (msg.type == "SOS") Color(0xFF330A0A) else TacticalSurface
                                ),
                                shape = RoundedCornerShape(6.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, if (msg.type == "SOS") TacticalRed else TacticalBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "[${msg.senderName}]",
                                                color = if (msg.type == "SOS") TacticalRed else TacticalAmber,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 11.sp
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (msg.type == "SOS") "EMERGENCY" else "SECURE",
                                                color = if (msg.type == "SOS") TacticalRed else TacticalGreen,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 9.sp
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = msg.text,
                                            color = TacticalText,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 12.sp
                                        )
                                    }

                                    if (msg.audioBase64.isNotEmpty()) {
                                        IconButton(
                                            onClick = { viewModel.playMessageAudio(msg) },
                                            modifier = Modifier.size(36.dp).minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                Icons.Default.PlayArrow,
                                                contentDescription = "Play Voice",
                                                tint = TacticalGreen
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Quick Text Command Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = textInput,
                onValueChange = { textInput = it },
                placeholder = { Text("Quick tactical text...", color = TacticalGreenDim, fontFamily = FontFamily.Monospace, fontSize = 11.sp) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = TacticalGreen,
                    unfocusedBorderColor = TacticalBorder,
                    focusedTextColor = TacticalText,
                    unfocusedTextColor = TacticalText
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                singleLine = true
            )
            Spacer(modifier = Modifier.width(6.dp))
            Button(
                onClick = {
                    if (textInput.isNotBlank()) {
                        viewModel.sendTextCommand(textInput)
                        textInput = ""
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = TacticalGreenDark),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.height(48.dp).minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Default.Send, contentDescription = "Send", tint = TacticalGreen)
            }
        }
    }

    // Channel Selection Dialog with Military Bands
    if (showChannelDialog) {
        AlertDialog(
            onDismissRequest = { showChannelDialog = false },
            containerColor = TacticalCard,
            title = {
                Text("SELECT TACTICAL CHANNEL & BAND", color = TacticalGreen, fontFamily = FontFamily.Monospace, fontSize = 14.sp)
            },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(channels) { ch ->
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (ch.id == activeChannel.id) TacticalGreenDark else TacticalSurface
                            ),
                            border = androidx.compose.foundation.BorderStroke(1.dp, TacticalBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.selectChannel(ch)
                                    showChannelDialog = false
                                }
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(ch.name, color = TacticalGreen, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                                Text("BAND: ${ch.band} | FREQ: ${ch.frequency}", color = TacticalText, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                                Text(ch.description, color = TacticalText, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showChannelDialog = false }) {
                    Text("CLOSE", color = TacticalGreen, fontFamily = FontFamily.Monospace)
                }
            }
        )
    }
}
