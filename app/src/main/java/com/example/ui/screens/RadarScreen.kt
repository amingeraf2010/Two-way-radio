package com.example.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.RadioViewModel
import com.example.ui.theme.*

@Composable
fun RadarScreen(viewModel: RadioViewModel) {
    val peers by viewModel.peers.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()

    val infiniteTransition = rememberInfiniteTransition(label = "radar")
    val sweepAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(2500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweep"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TacticalBackground)
            .padding(12.dp)
    ) {
        // Header Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = TacticalCard),
            shape = RoundedCornerShape(8.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, TacticalBorder)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "WI-FI & BLUETOOTH TACTICAL RADAR",
                    color = TacticalGreen,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "SCANNING LOCAL NODES, BLE BEACONS & FREQUENCY RELAYS",
                    color = TacticalText,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Radar Sweep Visualizer
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .background(TacticalSurface, RoundedCornerShape(12.dp))
                .border(1.dp, TacticalBorder, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(180.dp)) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = size.minDimension / 2f

                // Concentric circles
                drawCircle(color = TacticalGreenDim, radius = radius, center = center, style = Stroke(1.dp.toPx()))
                drawCircle(color = TacticalGreenDim, radius = radius * 0.66f, center = center, style = Stroke(1.dp.toPx()))
                drawCircle(color = TacticalGreenDim, radius = radius * 0.33f, center = center, style = Stroke(1.dp.toPx()))

                // Crosshairs
                drawLine(color = TacticalGreenDim, start = Offset(center.x, 0f), end = Offset(center.x, size.height), strokeWidth = 1.dp.toPx())
                drawLine(color = TacticalGreenDim, start = Offset(0f, center.y), end = Offset(size.width, center.y), strokeWidth = 1.dp.toPx())

                // Sweep line
                val rad = Math.toRadians(sweepAngle.toDouble())
                val endX = center.x + radius * kotlin.math.cos(rad).toFloat()
                val endY = center.y + radius * kotlin.math.sin(rad).toFloat()
                drawLine(color = TacticalGreen, start = center, end = Offset(endX, endY), strokeWidth = 2.dp.toPx())
            }

            if (isScanning) {
                Text(
                    text = "ACQUIRING SIGNALS...",
                    color = TacticalAmber,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Scan Action Button
        Button(
            onClick = { viewModel.scanRadar() },
            colors = ButtonDefaults.buttonColors(containerColor = TacticalGreenDark),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Icon(Icons.Default.Explore, contentDescription = "Scan", tint = TacticalGreen)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isScanning) "SCANNING RADAR..." else "INITIATE FULL FREQUENCY SCAN",
                color = TacticalGreen,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Detected Peers List
        Text(
            text = "DETECTED SECURE NODES (${peers.size}):",
            color = TacticalAmber,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(6.dp))

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(peers) { peer ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = TacticalCard),
                    shape = RoundedCornerShape(6.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, TacticalBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = peer.name,
                                color = TacticalGreen,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "PROTOCOL: ${peer.type} | RSSI: ${peer.rssi} dBm",
                                color = TacticalText,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp
                            )
                        }
                        Text(
                            text = peer.status,
                            color = if (peer.status == "SECURE" || peer.status == "PAIRED" || peer.status == "ACTIVE") TacticalGreen else TacticalAmber,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}
