package com.vera_watt.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vera_watt.model.Tariff
import com.vera_watt.ui.theme.*
import com.vera_watt.viewmodel.VeraWattViewModel

@Composable
fun RealtimeScreen(vm: VeraWattViewModel) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val frac by animateFloatAsState((vm.watts / 3500f).coerceIn(0f, 1f), label = "gauge")
    val gaugeColor = if (frac < 0.5f) {
        lerp(PrimaryGreen, SolarYellow, frac * 2f)
    } else {
        lerp(SolarYellow, DangerRed, (frac - 0.5f) * 2f)
    }
    val net = vm.watts - vm.solarWatts

    val glassColor = if (isDark) Color.White.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.85f)
    val glassBorder = BorderStroke(
        1.dp,
        if (isDark) SecondaryMint.copy(alpha = 0.22f) else PrimaryGreen.copy(alpha = 0.25f)
    )
    val glassShape = RoundedCornerShape(22.dp)

    val tariffColor = when (vm.tariff) {
        Tariff.PONTA -> DangerRed
        Tariff.CHEIAS -> SolarYellow
        Tariff.VAZIO -> PrimaryGreen
    }
    val tariffAdvice = when (vm.tariff) {
        Tariff.PONTA -> "Hora de Ponta! Evita ligar máquinas pesadas."
        Tariff.CHEIAS -> "Tarifa Normal. Aproveita a geração solar direta."
        Tariff.VAZIO -> "Energia Económica! Altura ideal para consumos."
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Saudação e Semáforo Tarifário em Tempo Real (Alinhado com dashboard.php)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = glassColor,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, tariffColor.copy(alpha = 0.45f)),
            shape = glassShape
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(tariffColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (vm.tariff == Tariff.PONTA) Icons.Default.WarningAmber else Icons.Default.Bolt,
                        contentDescription = null,
                        tint = tariffColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = vm.tariff.label,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            color = tariffColor.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "%.3f EUR/kWh".format(vm.tariff.price),
                                color = tariffColor,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = tariffAdvice,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
            }
        }

        // 2. Medidor Principal Glassmorphic com Balanço Energético
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = glassColor,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = glassBorder,
            shape = glassShape
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp, horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier.size(225.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        val stroke = Stroke(width = 26f, cap = StrokeCap.Round)
                        val tl = Offset(14f, 14f)
                        val sz = Size(size.width - 28f, size.height - 28f)
                        drawArc(
                            color = Color.Gray.copy(alpha = 0.18f),
                            startAngle = 135f,
                            sweepAngle = 270f,
                            useCenter = false,
                            topLeft = tl,
                            size = sz,
                            style = stroke
                        )
                        drawArc(
                            color = gaugeColor,
                            startAngle = 135f,
                            sweepAngle = 270f * frac,
                            useCenter = false,
                            topLeft = tl,
                            size = sz,
                            style = stroke
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "POTÊNCIA ATUAL",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${vm.watts} W",
                            fontSize = 36.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "%.2f kW".format(vm.watts / 1000.0),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SecondaryMint
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Pill de Estado de Injeção / Importação
                val isInjecting = net < 0
                Surface(
                    color = (if (isInjecting) PrimaryGreen else CyanAccent).copy(alpha = 0.15f),
                    border = BorderStroke(
                        1.dp,
                        (if (isInjecting) SecondaryMint else CyanAccent).copy(alpha = 0.35f)
                    ),
                    shape = RoundedCornerShape(50)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isInjecting) Icons.Default.SolarPower else Icons.Default.ElectricMeter,
                            contentDescription = null,
                            tint = if (isInjecting) SecondaryMint else CyanAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (vm.isLiveSyncedWithServer) {
                                "Hoje: %.2f kWh  |  %.2f EUR  (${vm.liveSyncLabel})".format(
                                    vm.todayKwhConsumed,
                                    vm.todayCostEur
                                )
                            } else if (isInjecting) {
                                "Excedente Solar: A injetar ${-net} W na rede"
                            } else {
                                "Balanço Rede: A importar $net W da rede"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isDark) Color.White else Color(0xFF0D221C)
                        )
                    }
                }
            }
        }

        // 3. Grelha 2x2 de Métricas Rápidas (Produção Solar, Consumo, Eco-Pontos, Smart Things)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricGlassCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.WbSunny,
                iconTint = SolarYellow,
                label = "Produção Solar",
                value = "${vm.solarWatts} W",
                sub = vm.solarSourceLabel,
                glassColor = glassColor,
                glassBorder = glassBorder
            )
            MetricGlassCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.FlashOn,
                iconTint = CyanAccent,
                label = "Consumo Casa",
                value = "${vm.watts} W",
                sub = "Leitura Instantânea",
                glassColor = glassColor,
                glassBorder = glassBorder
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricGlassCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.Eco,
                iconTint = SecondaryMint,
                label = "Eco-Pontos",
                value = "${vm.ecoPontos} pts",
                sub = "Recompensas Verdes",
                glassColor = glassColor,
                glassBorder = glassBorder
            )
            val activeDevices = vm.smartDevices.count { it.isOn }
            MetricGlassCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.DevicesOther,
                iconTint = PrimaryGreen,
                label = "Smart Things",
                value = "$activeDevices / ${vm.smartDevices.size} ativos",
                sub = "Hub Multi-Marca",
                glassColor = glassColor,
                glassBorder = glassBorder
            )
        }

        Spacer(Modifier.height(110.dp))
    }
}

@Composable
private fun MetricGlassCard(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    sub: String,
    glassColor: Color,
    glassBorder: BorderStroke
) {
    Surface(
        modifier = modifier,
        color = glassColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = glassBorder,
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(iconTint.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = value,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = sub,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.52f)
            )
        }
    }
}
