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
                contentColor = MaterialTheme.colorScheme.onSurface,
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
                            Text(
                                "SCORE",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Spacer(Modifier.width(18.dp))

                    Column {
                        Surface(
                            color = PrimaryGreen.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "Guardião Solar • Nível $level",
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
                            text = "Equivalente a %.1f árvores plantadas".format(vm.co2Avoided / 21.0),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Poupança ativa: %.2f EUR/mês".format(vm.savedMonthly),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SecondaryMint
                        )
                    }
                }
            }
        }

        // 2. Metas e Otimizações Sustentáveis
        item {
            Text(
                text = "Ações de Otimização Eco",
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        items(vm.ecoActions) { a ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = glassColor,
                contentColor = MaterialTheme.colorScheme.onSurface,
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
                            text = "+${a.points} Eco-Pontos • Poupança: %.2f EUR/mês".format(a.monthlySaving),
                            fontSize = 11.sp,
                            color = SecondaryMint
                        )
                    }
                }
            }
        }

        // 3. Resumo Rápido de Eficiência Smart Things
        item {
            val optimizedCount = vm.smartDevices.count { it.ecoOptimized }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = glassColor,
                border = glassBorder,
                shape = glassShape
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(PrimaryGreen.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Hub,
                            contentDescription = null,
                            tint = SecondaryMint,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Integração Smart Things Ativa",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$optimizedCount de ${vm.smartDevices.size} equipamentos em modo de eficiência solar. Usa a aba Smart IoT na barra principal para controlar cores RGB, Smart TV e Clima.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f),
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }
    }
}
