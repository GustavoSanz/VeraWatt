package com.vera_watt.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.SolarPower
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vera_watt.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    val pagerState = rememberPagerState(pageCount = { 3 })
    val coroutineScope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(BackgroundDark, BackgroundDarkMid, BackgroundDarkDeep)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = PrimaryGreen.copy(alpha = 0.18f),
                border = BorderStroke(1.dp, SecondaryMint.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(50)
            ) {
                Text(
                    text = "BOAS-VINDAS VERAWATT",
                    color = SecondaryMint,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 10.sp,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
            TextButton(onClick = onFinish) {
                Text("Saltar", color = SecondaryMint, fontWeight = FontWeight.Bold)
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f)
        ) { page ->
            when (page) {
                0 -> OnboardingPage(
                    title = "Bem-vindo à VeraWatt",
                    description = "Plataforma de gestão energética que ajuda a poupar em casa hoje e liga o teu projeto solar a instaladores parceiros certificados.",
                    icon = Icons.Default.ElectricBolt,
                    accentColor = SecondaryMint
                )
                1 -> OnboardingPage(
                    title = "Simulação & Autoconsumo",
                    description = "Analisa consumos de 7 dias, calcula o retorno do investimento (ROI) sem pressões comerciais e pede propostas a parceiros certificados.",
                    icon = Icons.Default.SolarPower,
                    accentColor = Color(0xFFFBBF24)
                )
                else -> OnboardingPage(
                    title = "Hub Smart Things RGB & TV",
                    description = "Muda a cor das luzes da casa, controla a tua Smart TV (Netflix, HDMI, Volume, Ambilight) e otimiza o Ar Condicionado.",
                    icon = Icons.Default.Hub,
                    accentColor = CyanAccent
                )
            }
        }

        Row(
            modifier = Modifier.padding(vertical = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            repeat(3) { i ->
                val active = pagerState.currentPage == i
                Box(
                    modifier = Modifier
                        .height(10.dp)
                        .width(if (active) 28.dp else 10.dp)
                        .clip(CircleShape)
                        .background(if (active) SecondaryMint else Color.White.copy(alpha = 0.2f))
                )
            }
        }

        Button(
            onClick = {
                if (pagerState.currentPage < 2) {
                    coroutineScope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                } else {
                    onFinish()
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
        ) {
            Text(
                text = if (pagerState.currentPage < 2) "Seguinte" else "Entrar no Ecossistema",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

@Composable
fun OnboardingPage(
    title: String,
    description: String,
    icon: ImageVector,
    accentColor: Color = SecondaryMint
) {
    val infiniteTransition = rememberInfiniteTransition(label = "onboarding_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    val ringWave by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_wave"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(180.dp)
                .padding(bottom = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val r = size.minDimension / 2f
                drawCircle(
                    color = accentColor.copy(alpha = (1.15f - ringWave).coerceIn(0f, 0.45f)),
                    radius = r * ringWave,
                    center = c,
                    style = Stroke(width = 4f)
                )
                drawCircle(
                    color = accentColor.copy(alpha = 0.16f),
                    radius = r * 0.78f,
                    center = c,
                    style = Stroke(width = 2f)
                )
            }

            Surface(
                modifier = Modifier
                    .size(116.dp)
                    .scale(pulseScale),
                shape = CircleShape,
                color = accentColor.copy(alpha = 0.18f),
                border = BorderStroke(1.8.dp, accentColor.copy(alpha = 0.65f))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(56.dp)
                    )
                }
            }
        }

        Text(
            text = title,
            fontSize = 26.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = description,
            fontSize = 15.sp,
            color = Color.White.copy(alpha = 0.76f),
            textAlign = TextAlign.Center,
            lineHeight = 22.sp
        )
    }
}
