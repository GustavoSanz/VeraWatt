package com.vera_watt.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vera_watt.ui.theme.*
import com.vera_watt.viewmodel.VeraWattViewModel

@Composable
fun EcoFootprintScreen(vm: VeraWattViewModel) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val score = vm.ecoScore
    val level = score / 25 + 1

    val glassColor = if (isDark) Color.White.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.85f)
    val glassBorder = BorderStroke(
        1.dp,
        if (isDark) SecondaryMint.copy(alpha = 0.22f) else PrimaryGreen.copy(alpha = 0.25f)
    )
    val glassShape = RoundedCornerShape(20.dp)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Cabeçalho Guardião Solar + Eco-Pontos
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = glassColor,
                border = glassBorder,
                shape = RoundedCornerShape(24.dp)
            ) {
                Row(
                    modifier = Modifier.padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(110.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) {
                            val st = Stroke(18f, cap = StrokeCap.Round)
                            val tl = Offset(10f, 10f)
                            val sz = Size(size.width - 20f, size.height - 20f)
                            drawArc(
                                Color.Gray.copy(alpha = 0.2f),
                                0f,
                                360f,
                                false,
                                topLeft = tl,
                                size = sz,
                                style = st
                            )
                            drawArc(
                                PrimaryGreen,
                                -90f,
                                360f * score / 100f,
                                false,
                                topLeft = tl,
                                size = sz,
                                style = st
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$score",
                                fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = SecondaryMint
                            )
                            Text("SCORE", fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(Modifier.width(18.dp))

                    Column {
                        Surface(
                            color = PrimaryGreen.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "Guardiao Solar • Nivel $level",
                                color = SecondaryMint,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "%.1f kg CO2 evitados".format(vm.co2Avoided),
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Equivalente a %.1f arvores plantadas".format(vm.co2Avoided / 21.0),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Poupanca ativa: %.2f EUR/mes".format(vm.savedMonthly),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SecondaryMint
                        )
                    }
                }
            }
        }

        // 2. Hub Smart Things Multi-Marca (Fase 3 do Roadmap VeraWatt)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Smart Things Multi-Marca",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Controla dispositivos de varias marcas num so ecossistema",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                    )
                }
                Surface(
                    color = CyanAccent.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = "IoT Sync",
                        color = CyanAccent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        items(vm.smartDevices) { dev ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = glassColor,
                border = if (dev.isOn) BorderStroke(1.dp, SecondaryMint.copy(alpha = 0.4f)) else glassBorder,
                shape = glassShape
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (dev.isOn) PrimaryGreen.copy(alpha = 0.18f)
                                    else Color.Gray.copy(alpha = 0.15f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Devices,
                                contentDescription = null,
                                tint = if (dev.isOn) SecondaryMint else Color.Gray,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = dev.name,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${dev.brand} • ${dev.room}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                            Text(
                                text = if (dev.isOn) "Consumo ativo: ${dev.wattsUsage} W" else "Em Standby (0 W)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (dev.isOn) SecondaryMint else Color.Gray
                            )
                        }
                    }

                    Switch(
                        checked = dev.isOn,
                        onCheckedChange = { vm.toggleSmartDevice(dev.id) },
                        colors = SwitchDefaults.colors(checkedTrackColor = PrimaryGreen)
                    )
                }
            }
        }

        // 3. Metas e Otimizações Sustentáveis
        item {
            Text(
                text = "Acoes de Otimizacao Eco",
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        items(vm.ecoActions) { a ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = glassColor,
                border = glassBorder,
                shape = glassShape
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = a.done,
                        onCheckedChange = { vm.toggleAction(a.id) },
                        colors = CheckboxDefaults.colors(checkedColor = PrimaryGreen)
                    )
                    Column {
                        Text(
                            text = a.title,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "+${a.points} Eco-Pontos • Poupanca: %.2f EUR/mes".format(a.monthlySaving),
                            fontSize = 11.sp,
                            color = SecondaryMint
                        )
                    }
                }
            }
        }
    }
}
