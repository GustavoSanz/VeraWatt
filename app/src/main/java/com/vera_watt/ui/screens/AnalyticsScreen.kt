package com.vera_watt.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vera_watt.ui.theme.*
import com.vera_watt.viewmodel.VeraWattViewModel

@Composable
fun AnalyticsScreen(vm: VeraWattViewModel) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val price = 0.148f
    val k = if (vm.showCost) price else 1f
    val unit = if (vm.showCost) "EUR" else "kWh"
    val bars = vm.bars()
    var selected by remember(vm.period) { mutableIntStateOf(-1) }
    val maxV = (bars.maxOf { maxOf(it.consumption, it.solar) } * k).coerceAtLeast(1f)
    val selfSuff = bars.sumOf { minOf(it.solar, it.consumption).toDouble() } /
            bars.sumOf { it.consumption.toDouble() } * 100.0

    val glassColor = if (isDark) Color.White.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.85f)
    val glassBorder = BorderStroke(
        1.dp,
        if (isDark) SecondaryMint.copy(alpha = 0.22f) else PrimaryGreen.copy(alpha = 0.25f)
    )
    val glassShape = RoundedCornerShape(22.dp)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Analise Energetica",
            fontSize = 26.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 4.dp)
        )

        // Barra de Filtro de Período e Unidade em Cápsula Glassmorphic
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = glassColor,
            border = glassBorder,
            shape = glassShape
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Semanal", "Mensal", "Anual").forEachIndexed { i, label ->
                        val active = vm.period == i
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (active) PrimaryGreen else Color.Transparent,
                            border = BorderStroke(
                                1.dp,
                                if (active) SecondaryMint else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { vm.period = i }
                        ) {
                            Text(
                                text = label,
                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("kWh", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Switch(
                        checked = vm.showCost,
                        onCheckedChange = { vm.showCost = it },
                        modifier = Modifier.padding(horizontal = 6.dp),
                        colors = SwitchDefaults.colors(checkedTrackColor = PrimaryGreen)
                    )
                    Text("EUR", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Cartão Principal do Gráfico
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = glassColor,
            border = glassBorder,
            shape = glassShape
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Consumo vs Producao Solar",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(8.dp)
                                    .background(CyanAccent, CircleShape)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Rede", fontSize = 11.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(8.dp)
                                    .background(PrimaryGreen, CircleShape)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Solar", fontSize = 11.sp)
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .pointerInput(bars.size) {
                            detectTapGestures { o ->
                                selected = (o.x / (size.width / bars.size))
                                    .toInt()
                                    .coerceIn(0, bars.size - 1)
                            }
                        }
                ) {
                    val gw = size.width / bars.size
                    bars.forEachIndexed { i, b ->
                        val hc = size.height * (b.consumption * k) / maxV
                        val hs = size.height * (b.solar * k) / maxV
                        drawRoundRect(
                            color = if (selected == i) CyanAccent else CyanAccent.copy(alpha = 0.78f),
                            topLeft = Offset(i * gw + gw * 0.12f, size.height - hc),
                            size = Size(gw * 0.34f, hc),
                            cornerRadius = CornerRadius(8f, 8f)
                        )
                        drawRoundRect(
                            color = if (selected == i) SecondaryMint else PrimaryGreen,
                            topLeft = Offset(i * gw + gw * 0.52f, size.height - hs),
                            size = Size(gw * 0.34f, hs),
                            cornerRadius = CornerRadius(8f, 8f)
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                Row(Modifier.fillMaxWidth()) {
                    bars.forEach {
                        Text(
                            text = it.label,
                            modifier = Modifier.weight(1f),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        if (selected in bars.indices) {
            val b = bars[selected]
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = PrimaryGreen.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, SecondaryMint.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Periodo: ${b.label}",
                        fontWeight = FontWeight.Bold,
                        color = SecondaryMint
                    )
                    Text(
                        text = "Rede: %.1f $unit  |  Solar: %.1f $unit".format(b.consumption * k, b.solar * k),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Cartão de Taxa de Autossuficiência
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = glassColor,
            border = glassBorder,
            shape = glassShape
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Taxa de Autossuficiencia Solar",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "%.0f%%".format(selfSuff),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 20.sp,
                        color = SecondaryMint
                    )
                }
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { (selfSuff.toFloat() / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = PrimaryGreen,
                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                )
            }
        }

        Spacer(Modifier.height(110.dp))
    }
}
