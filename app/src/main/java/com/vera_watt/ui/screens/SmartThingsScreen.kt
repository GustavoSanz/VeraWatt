package com.vera_watt.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.vera_watt.model.SmartDevice
import com.vera_watt.model.SmartDeviceType
import com.vera_watt.ui.theme.*
import com.vera_watt.viewmodel.VeraWattViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

private data class RgbColorPreset(
    val name: String,
    val hex: Long
)

private val rgbPresets = listOf(
    RgbColorPreset("Verde VeraWatt", 0xFF10B981),
    RgbColorPreset("Ciano Glaciar", 0xFF06B6D4),
    RgbColorPreset("Roxo Cinema", 0xFFA855F7),
    RgbColorPreset("Rosa Néon", 0xFFEC4899),
    RgbColorPreset("Branco Quente", 0xFFFDE68A),
    RgbColorPreset("Branco Frio", 0xFFE0F2FE),
    RgbColorPreset("Laranja Solar", 0xFFF97316),
    RgbColorPreset("Vermelho Rubi", 0xFFEF4444)
)

@Composable
fun SmartThingsScreen(vm: VeraWattViewModel) {
    AnimatedContent(
        targetState = vm.hasCompletedSmartThingsIntro,
        transitionSpec = {
            (fadeIn(tween(420)) + scaleIn(initialScale = 0.94f, animationSpec = tween(420)))
                .togetherWith(fadeOut(tween(280)))
        },
        label = "smart_things_root_transition"
    ) { completedIntro ->
        if (!completedIntro) {
            SmartThingsFirstTimeScreen(
                onComplete = { vm.completeSmartThingsIntro() }
            )
        } else {
            SmartThingsMainHub(vm = vm)
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun SmartThingsFirstTimeScreen(onComplete: () -> Unit) {
    val pagerState = rememberPagerState(pageCount = { 3 })
    val coroutineScope = rememberCoroutineScope()

    var isPairingAnimationActive by remember { mutableStateOf(false) }
    var pairingStep by remember { mutableIntStateOf(0) }
    val pairingProgress by animateFloatAsState(
        targetValue = if (isPairingAnimationActive) (pairingStep / 6f).coerceIn(0f, 1f) else 0f,
        animationSpec = tween(320),
        label = "pairing_progress"
    )

    val discoveredDevices = remember {
        listOf(
            "Protocolo Matter 1.4 & mDNS" to "Descoberta Multi-Marca",
            "Iluminação Inteligente LAN" to "Hue, WiZ, Yeelight & Tuya",
            "Multicast SSDP / UPnP :1900" to "Smart TVs Samsung, LG & Cast",
            "Medidores & Tomadas Smart" to "Shelly, Sonoff & TP-Link",
            "Tabela ARP & Sub-rede Local" to "Eletrodomésticos & Gateways",
            "Sincronização Hardware Real" to "Deteção Real nas Proximidades"
        )
    }

    LaunchedEffect(isPairingAnimationActive) {
        if (isPairingAnimationActive) {
            for (step in 1..6) {
                delay(280)
                pairingStep = step
            }
            delay(420)
            onComplete()
        }
    }

    // Animação contínua 100% fluida em loop infinito (Zero saltos na reposição 360 -> 0)
    val infiniteTransition = rememberInfiniteTransition(label = "iot_radar")
    val radarAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(4000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "radar_angle"
    )
    val orbitAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbit_angle"
    )
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )
    val hubScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hub_scale"
    )
    val floatPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "float_phase"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp)
            .padding(top = 6.dp, bottom = 112.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Barra de Topo do Ecrã de Primeira Vez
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
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = SecondaryMint,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "PRIMEIRA VEZ • SMART THINGS",
                        color = SecondaryMint,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 10.sp,
                        letterSpacing = 0.7.sp
                    )
                }
            }

            TextButton(onClick = onComplete) {
                Text(
                    text = "Saltar Intro",
                    color = SecondaryMint,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }
        }

        // Visualizador Animado Central (Radar Orbital IoT)
        Box(
            modifier = Modifier
                .size(220.dp)
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            val orbitColor = when (pagerState.currentPage) {
                0 -> SecondaryMint
                1 -> Color(0xFFA855F7)
                else -> CyanAccent
            }

            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxR = size.minDimension / 2f - 12f

                // Anéis estáticos de radar
                listOf(0.38f, 0.68f, 0.96f).forEach { ratio ->
                    drawCircle(
                        color = orbitColor.copy(alpha = 0.16f),
                        radius = maxR * ratio,
                        center = center,
                        style = Stroke(width = 2f)
                    )
                }

                // Duas ondas expansivas desfasadas com fade-in e fade-out sinusoidal contínuo (sem salto)
                listOf(wavePhase, (wavePhase + 0.5f) % 1f).forEach { phase ->
                    val currentRadius = maxR * (0.28f + phase * 0.70f)
                    val smoothAlpha = (sin(phase * Math.PI).toFloat() * 0.42f).coerceIn(0f, 1f)
                    drawCircle(
                        color = orbitColor.copy(alpha = smoothAlpha),
                        radius = currentRadius,
                        center = center,
                        style = Stroke(width = 3.5f)
                    )
                }

                // Feixe rotativo contínuo de varrimento Smart Things
                val rad = Math.toRadians(radarAngle.toDouble())
                val beamEnd = Offset(
                    x = center.x + (maxR * 0.95f * cos(rad)).toFloat(),
                    y = center.y + (maxR * 0.95f * sin(rad)).toFloat()
                )
                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(orbitColor.copy(alpha = 0.65f), Color.Transparent),
                        start = center,
                        end = beamEnd
                    ),
                    start = center,
                    end = beamEnd,
                    strokeWidth = 5f,
                    cap = StrokeCap.Round
                )
            }

            // Ícones orbitais flutuantes (Ciclo de 360 graus completos sem salto!)
            val orbitNodes = remember {
                listOf(
                    Triple(0f, Icons.Default.Lightbulb, Color(0xFFA855F7)),
                    Triple(60f, Icons.Default.Tv, Color(0xFF06B6D4)),
                    Triple(120f, Icons.Default.AcUnit, Color(0xFF38BDF8)),
                    Triple(180f, Icons.Default.Palette, Color(0xFFEC4899)),
                    Triple(240f, Icons.Default.LocalLaundryService, Color(0xFF34D399)),
                    Triple(300f, Icons.Default.Bolt, Color(0xFFFBBF24))
                )
            }

            orbitNodes.forEachIndexed { idx, (baseDeg, icon, tintColor) ->
                val dynamicDeg = (baseDeg + orbitAngle) % 360f
                val rad = Math.toRadians(dynamicDeg.toDouble())
                val radiusDp = 82.dp
                val nodeWave = sin(floatPhase.toDouble() + idx * (Math.PI / 3.0)).toFloat() * 4f
                val xOff = (radiusDp.value * cos(rad)).dp
                val yOff = (radiusDp.value * sin(rad) + nodeWave).dp

                Surface(
                    modifier = Modifier
                        .offset(x = xOff, y = yOff)
                        .size(34.dp),
                    shape = CircleShape,
                    color = Color(0xFF0C221B).copy(alpha = 0.95f),
                    border = BorderStroke(1.2.dp, tintColor.copy(alpha = 0.75f)),
                    shadowElevation = 8.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = tintColor,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            // Núcleo Central do Hub Smart Things (Respiração contínua suave)
            Surface(
                modifier = Modifier
                    .size(72.dp)
                    .scale(hubScale),
                shape = CircleShape,
                color = PrimaryGreen.copy(alpha = 0.26f),
                border = BorderStroke(2.dp, orbitColor),
                shadowElevation = 18.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = when (pagerState.currentPage) {
                            0 -> Icons.Default.Hub
                            1 -> Icons.Default.Lightbulb
                            else -> Icons.Default.Tv
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
        }

        // Se estiver a emparelhar dispositivos, mostra a animação de descoberta em tempo real
        if (isPairingAnimationActive) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = Color.White.copy(alpha = 0.06f),
                border = BorderStroke(1.dp, SecondaryMint.copy(alpha = 0.38f))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "A Sincronizar Dispositivos via Matter 1.4...",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        color = Color.White
                    )
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { pairingProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(99.dp)),
                        color = SecondaryMint,
                        trackColor = Color.White.copy(alpha = 0.12f)
                    )
                    Spacer(Modifier.height(10.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        discoveredDevices.take(pairingStep).forEach { (devName, devSub) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = SecondaryMint,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = devName,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                                Text(
                                    text = devSub,
                                    fontSize = 10.sp,
                                    color = SecondaryMint
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Pager de 3 Slides Explicativos da Primeira Vez
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) { page ->
                val (badge, title, desc) = when (page) {
                    0 -> Triple(
                        "HUB MULTI-MARCA MATTER 1.4",
                        "Bem-vindo ao Novo Smart Things",
                        "Controla lâmpadas Philips Hue, Smart TVs Samsung e LG, Ar Condicionado WindFree e medidores Shelly numa única aba inteligente ligada à tua produção solar."
                    )
                    1 -> Triple(
                        "ILUMINAÇÃO RGB & EFEITOS VIVOS",
                        "Muda a Cor e o Brilho das Luzes",
                        "Escolhe entre 8 cores néon e ambientes quentes ou frios para cada divisão, ajusta a intensidade de 10% a 100% e ativa efeitos de respiração ou sincronização com a TV."
                    )
                    else -> Triple(
                        "COMANDO DE SMART TV & CLIMA",
                        "Controla a TV, Apps, Volume e AC",
                        "Muda a TV para Netflix, YouTube ou HDMI (PS5), ajusta o volume, ativa o Ambilight traseiro e programa o modo Eco Solar para reduzir até 45% do consumo."
                    )
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = Color.White.copy(alpha = 0.055f),
                    border = BorderStroke(1.dp, SecondaryMint.copy(alpha = 0.26f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = badge,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.9.sp,
                            color = SecondaryMint
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = title,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = desc,
                            fontSize = 13.sp,
                            color = Color.White.copy(alpha = 0.78f),
                            textAlign = TextAlign.Center,
                            lineHeight = 19.sp
                        )
                    }
                }
            }

            // Indicadores de página + Botão de Ação com Animação
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    repeat(3) { i ->
                        val active = pagerState.currentPage == i
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(if (active) 26.dp else 8.dp)
                                .clip(CircleShape)
                                .background(if (active) SecondaryMint else Color.White.copy(alpha = 0.22f))
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (pagerState.currentPage < 2) {
                        OutlinedButton(
                            onClick = { isPairingAnimationActive = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, SecondaryMint.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "Sincronizar Já",
                                color = SecondaryMint,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                        Button(
                            onClick = {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                }
                            },
                            modifier = Modifier
                                .weight(1.2f)
                                .height(50.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
                        ) {
                            Text(
                                text = "Seguinte",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else {
                        Button(
                            onClick = { isPairingAnimationActive = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bolt,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Sincronizar & Abrir Smart Things",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SmartThingsMainHub(vm: VeraWattViewModel) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val glassColor = if (isDark) Color.White.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.88f)
    val glassBorder = BorderStroke(
        1.dp,
        if (isDark) SecondaryMint.copy(alpha = 0.22f) else PrimaryGreen.copy(alpha = 0.25f)
    )

    var selectedRoom by remember { mutableStateOf("Todas") }
    val rooms = remember {
        listOf("Todas", "Iluminação", "Smart TV & Media", "Clima & Energia", "Rede & Hub")
    }

    var selectedDeviceKey by remember { mutableStateOf<String?>(null) }
    var showAddDeviceDialog by remember { mutableStateOf(false) }

    val selectedDevice = remember(vm.smartDevices.toList(), selectedDeviceKey) {
        selectedDeviceKey?.let { key ->
            vm.smartDevices.firstOrNull { (it.wizIp.ifBlank { it.id.toString() }) == key }
        }
    }

    BackHandler(enabled = selectedDevice != null) {
        selectedDeviceKey = null
    }

    val filteredDevices = remember(vm.smartDevices.toList(), selectedRoom) {
        if (selectedRoom == "Todas") vm.smartDevices.toList()
        else vm.smartDevices.filter { it.room == selectedRoom }
    }

    val activeCount = vm.smartDevices.count { it.isOn }
    val totalSmartWatts = vm.smartDevices.filter { it.isOn }.sumOf { it.wattsUsage }

    AnimatedContent(
        targetState = selectedDeviceKey,
        transitionSpec = {
            if (targetState != null) {
                (slideInHorizontally(tween(240)) { it / 3 } + fadeIn(tween(200)))
                    .togetherWith(slideOutHorizontally(tween(200)) { -it / 4 } + fadeOut(tween(160)))
            } else {
                (slideInHorizontally(tween(240)) { -it / 3 } + fadeIn(tween(200)))
                    .togetherWith(slideOutHorizontally(tween(200)) { it / 4 } + fadeOut(tween(160)))
            }
        },
        label = "smart_device_detail_nav"
    ) { activeKey ->
        val devDetail = activeKey?.let { key ->
            vm.smartDevices.firstOrNull { (it.wizIp.ifBlank { it.id.toString() }) == key }
        }
        if (devDetail != null) {
            SmartDeviceDetailScreen(
                dev = devDetail,
                vm = vm,
                isDark = isDark,
                glassColor = glassColor,
                glassBorder = glassBorder,
                onBack = { selectedDeviceKey = null }
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 10.dp, bottom = 128.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
        // 1. Cabeçalho Smart Things + Resumo de Consumo IoT + Botões de Ação
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = glassColor,
                border = glassBorder,
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Hub,
                                    contentDescription = null,
                                    tint = SecondaryMint,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Smart Things Multi-Marca",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "Controlo de Luzes RGB, Smart TV, Clima e Eletrodomésticos",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { vm.replaySmartThingsIntro() },
                                color = PrimaryGreen.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, SecondaryMint.copy(alpha = 0.4f)),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayCircle,
                                        contentDescription = "Ver Intro",
                                        tint = SecondaryMint,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Intro",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = SecondaryMint
                                    )
                                }
                            }

                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { showAddDeviceDialog = true },
                                color = CyanAccent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.45f)),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "Adicionar",
                                        tint = CyanAccent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Novo",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = CyanAccent
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // Métricas Rápidas do Ecossistema IoT
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SmartMetricPill(
                            modifier = Modifier.weight(1f),
                            label = "Dispositivos",
                            value = "$activeCount/${vm.smartDevices.size} ON",
                            accent = SecondaryMint
                        )
                        SmartMetricPill(
                            modifier = Modifier.weight(1f),
                            label = "Carga Smart IoT",
                            value = "$totalSmartWatts W",
                            accent = CyanAccent
                        )
                        SmartMetricPill(
                            modifier = Modifier.weight(1f),
                            label = "Protocolo",
                            value = "Matter & LAN",
                            accent = Color(0xFFA855F7)
                        )
                    }
                }
            }
        }

        // 1B. Painel Dedicado de Ligação Real WiZ v2 (Wi-Fi UDP :38899)
        item {
            WizRealConnectionBanner(vm = vm, glassColor = glassColor)
        }

        // 2. Cenas Rápidas de Ambiente (Cinema, Eco Solar, Gaming, Sair de Casa)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "CENAS DE AMBIENTE INTELIGENTES",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                    color = SecondaryMint
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val scenes = listOf(
                        Triple("SolarEco", "Eco Solar", Icons.Default.WbSunny to PrimaryGreen),
                        Triple("Cinema", "Modo Cinema", Icons.Default.Movie to Color(0xFFA855F7)),
                        Triple("Gaming", "Gaming RGB", Icons.Default.SportsEsports to Color(0xFFEC4899)),
                        Triple("Ausente", "Sair (0 Standby)", Icons.Default.PowerSettingsNew to Color(0xFFF59E0B))
                    )
                    scenes.forEach { (sceneId, label, iconAndColor) ->
                        val isSelected = vm.activeSmartScene == sceneId
                        val (icon, accentColor) = iconAndColor
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { vm.applySmartScene(sceneId) },
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSelected) accentColor.copy(alpha = 0.24f) else glassColor,
                            border = BorderStroke(
                                1.2.dp,
                                if (isSelected) accentColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = label,
                                    tint = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Filtro por Divisão da Casa
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rooms.forEach { room ->
                    val active = selectedRoom == room
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { selectedRoom = room },
                        shape = RoundedCornerShape(50),
                        color = if (active) PrimaryGreen else glassColor,
                        border = BorderStroke(
                            1.dp,
                            if (active) SecondaryMint else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
                        )
                    ) {
                        Text(
                            text = room,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                            color = if (active) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }

        // 4. Lista de Dispositivos Reais Detetados na Rede Local (Zero Dispositivos Inventados)
        if (filteredDevices.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = glassColor,
                    border = glassBorder,
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Radar,
                            contentDescription = null,
                            tint = SecondaryMint,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = when {
                                vm.isScanningWiz -> "A Procurar na Rede Wi-Fi Local..."
                                vm.smartDevices.isEmpty() -> "Ainda Sem Dispositivos Guardados"
                                else -> "Nenhum Dispositivo nesta Categoria"
                            },
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (vm.smartDevices.isEmpty() && !vm.isScanningWiz) {
                                "Quando entras pela primeira vez não existem dispositivos pré-carregados. Toca em 'Procurar na Rede' no teu Wi-Fi ou adiciona manualmente em '+ Novo'."
                            } else {
                                vm.wizStatusMessage
                            },
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                            textAlign = TextAlign.Center
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { vm.scanForRealWizBulbs() },
                                enabled = !vm.isScanningWiz,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
                            ) {
                                Icon(Icons.Default.WifiFind, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Procurar na Rede", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            if (vm.smartDevices.isEmpty()) {
                                OutlinedButton(
                                    onClick = { showAddDeviceDialog = true },
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.6f))
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Novo", color = CyanAccent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            items(filteredDevices, key = { it.wizIp.ifBlank { it.id.toString() } }) { dev ->
                SmartDeviceInteractiveCard(
                    dev = dev,
                    vm = vm,
                    isDark = isDark,
                    onOpenControl = {
                        selectedDeviceKey = dev.wizIp.ifBlank { dev.id.toString() }
                    }
                )
            }
        }
            }
        }
    }

    if (showAddDeviceDialog) {
        AddSmartDeviceDialog(
            onDismiss = { showAddDeviceDialog = false },
            onAdd = { name, brand, room, type, protoMode, ipOrHost, wattsVal, ex1, ex2 ->
                vm.addCustomSmartDevice(name, brand, room, type, protoMode, ipOrHost, wattsVal, ex1, ex2)
                showAddDeviceDialog = false
            }
        )
    }

    vm.tvPairPromptIp?.let { pairIp ->
        AtvPinPairingDialog(
            ip = pairIp,
            driver = vm.tvPairPromptDriver,
            pinLength = vm.tvPairPinLength,
            hasSession = !vm.tvPairSessionId.isNullOrEmpty(),
            isBusy = vm.tvPairBusy,
            statusMessage = vm.tvPairStatusMessage,
            onRetry = { vm.startTvPairing(pairIp, vm.tvPairPromptDriver) },
            onSubmitPin = { pin -> vm.submitTvPairingPin(pin) },
            onDismiss = { vm.cancelTvPairing() }
        )
    }

    vm.vidaaCertPromptIp?.let { vidIp ->
        val curDev = vm.smartDevices.firstOrNull { it.wizIp == vidIp }
        VidaaCertImportDialog(
            ip = vidIp,
            initialMac = curDev?.wizMac ?: "",
            isBusy = vm.vidaaCertBusy,
            statusMessage = vm.vidaaCertMessage,
            onSave = { certBytes, pwd, macTxt -> vm.uploadVidaaCertAndMac(vidIp, certBytes, pwd, macTxt) },
            onDismiss = { vm.dismissVidaaCertPrompt() }
        )
    }
}

@Composable
private fun WizRealConnectionBanner(
    vm: VeraWattViewModel,
    glassColor: Color
) {
    var ipText by remember { mutableStateOf("") }
    var showManualIpBox by remember { mutableStateOf(false) }
    val hasDetectedDevices = vm.smartDevices.isNotEmpty()
    val hasDetectedLights = vm.smartDevices.any { it.type == SmartDeviceType.LIGHT_RGB }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = glassColor,
        border = BorderStroke(
            1.2.dp,
            if (hasDetectedDevices) SecondaryMint.copy(alpha = 0.65f) else CyanAccent.copy(alpha = 0.45f)
        ),
        shape = RoundedCornerShape(22.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(
                                if (hasDetectedDevices) SecondaryMint.copy(alpha = 0.2f)
                                else CyanAccent.copy(alpha = 0.18f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Wifi,
                            contentDescription = "Radar Smart Things Multi-Marca",
                            tint = if (hasDetectedDevices) SecondaryMint else CyanAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Radar Smart Things • Multi-Marca",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                color = if (hasDetectedDevices) SecondaryMint.copy(alpha = 0.22f) else Color(0xFFF59E0B).copy(alpha = 0.2f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = when {
                                        vm.isRemoteCloudMode && hasDetectedDevices -> "CLOUD • ${vm.smartDevices.size} DISP."
                                        hasDetectedDevices -> "${vm.smartDevices.size} DETETADO(S)"
                                        else -> "MATTER / LAN"
                                    },
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (hasDetectedDevices) SecondaryMint else Color(0xFFF59E0B),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = vm.wizStatusMessage,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Botões de Auto-Descoberta Multi-Marca na Rede Local e Conexão por IP
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { vm.scanForRealWizBulbs() },
                    enabled = !vm.isScanningWiz,
                    modifier = Modifier
                        .weight(1.4f)
                        .height(38.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
                ) {
                    if (vm.isScanningWiz) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("A procurar...", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    } else {
                        Icon(
                            imageVector = Icons.Default.Radar,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Procurar nas Proximidades",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    }
                }

                if (hasDetectedLights) {
                    OutlinedButton(
                        onClick = { vm.testRealWizBulbPulse() },
                        modifier = Modifier
                            .weight(0.85f)
                            .height(38.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        border = BorderStroke(1.dp, SecondaryMint.copy(alpha = 0.5f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.FlashOn,
                            contentDescription = null,
                            tint = SecondaryMint,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Testar Luz",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = SecondaryMint
                        )
                    }
                }

                OutlinedButton(
                    onClick = { showManualIpBox = !showManualIpBox },
                    modifier = Modifier
                        .height(38.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = "+ IP Manual",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = CyanAccent
                    )
                }
            }

            // Só mostra pílulas de luzes se tiverem sido realmente detetadas luzes nas proximidades
            if (vm.discoveredWizBulbs.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    vm.discoveredWizBulbs.forEach { bulb ->
                        val selected = vm.wizBulbIp == bulb.ip
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { vm.setManualWizBulbIp(bulb.ip) },
                            color = if (selected) SecondaryMint.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f),
                            border = BorderStroke(1.dp, if (selected) SecondaryMint else Color.White.copy(alpha = 0.18f)),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "${bulb.moduleName} (${bulb.ip})",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) SecondaryMint else Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = showManualIpBox) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = ipText,
                        onValueChange = { ipText = it },
                        placeholder = { Text("Ex: 192.168.1.x", fontSize = 12.sp) },
                        label = { Text("IP do Dispositivo Smart Things na Rede Local", fontSize = 10.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Button(
                        onClick = {
                            vm.setManualWizBulbIp(ipText)
                            showManualIpBox = false
                        },
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CyanAccent)
                    ) {
                        Text(
                            text = "Conectar",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF061510)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SmartMetricPill(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    accent: Color
) {
    Surface(
        modifier = modifier,
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.32f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                maxLines = 1
            )
            Text(
                text = label,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SmartDeviceInteractiveCard(
    dev: SmartDevice,
    vm: VeraWattViewModel,
    isDark: Boolean,
    onOpenControl: () -> Unit
) {
    val activeDeviceColor = when (dev.type) {
        SmartDeviceType.LIGHT_RGB -> Color(dev.colorHex)
        SmartDeviceType.SMART_TV -> if (dev.tvAmbilight) Color(dev.colorHex) else CyanAccent
        SmartDeviceType.CLIMATE_AC -> Color(0xFF38BDF8)
        SmartDeviceType.APPLIANCE -> SecondaryMint
        SmartDeviceType.WATER_HEATER -> Color(0xFFF59E0B)
        SmartDeviceType.ENERGY_METER -> SecondaryMint
    }

    val infiniteTransition = rememberInfiniteTransition(label = "device_pulse_${dev.id}")
    val pulseGlow by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_glow_${dev.id}"
    )
    val effectiveAlpha = if (dev.isOn && dev.type == SmartDeviceType.LIGHT_RGB && dev.lightEffect != "Estático") {
        pulseGlow
    } else {
        1f
    }

    val cardBg = if (isDark) {
        if (dev.isOn) activeDeviceColor.copy(alpha = 0.085f) else Color.White.copy(alpha = 0.045f)
    } else {
        Color.White.copy(alpha = 0.92f)
    }

    val cardBorder = if (dev.isOn) {
        BorderStroke(1.2.dp, activeDeviceColor.copy(alpha = 0.5f * effectiveAlpha))
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f))
    }

    val deviceIcon: ImageVector = when (dev.type) {
        SmartDeviceType.LIGHT_RGB -> Icons.Default.Lightbulb
        SmartDeviceType.SMART_TV -> Icons.Default.Tv
        SmartDeviceType.CLIMATE_AC -> Icons.Default.AcUnit
        SmartDeviceType.APPLIANCE -> Icons.Default.LocalLaundryService
        SmartDeviceType.WATER_HEATER -> Icons.Default.WaterDrop
        SmartDeviceType.ENERGY_METER -> Icons.Default.Speed
    }

    val statusSubtitle = when (dev.type) {
        SmartDeviceType.LIGHT_RGB -> if (dev.isOn) "${dev.colorName} • Brilho ${dev.brightness}% • ${dev.lightEffect}" else "Luzes Desligadas (0 W)"
        SmartDeviceType.SMART_TV -> if (dev.isOn) "Ativa: ${dev.tvInput} • Vol ${if (dev.tvMuted) "Mudo" else "${dev.tvVolume}%"}" else "TV em Standby (2 W)"
        SmartDeviceType.CLIMATE_AC -> if (dev.isOn) "${dev.targetTemp}°C • ${dev.acMode} • Ventoinha ${dev.fanSpeed}" else "Climatização Desligada (0 W)"
        SmartDeviceType.WATER_HEATER -> if (dev.isOn) "Água a ${dev.targetTemp}°C • ${dev.programMode}" else "Em Standby (0 W)"
        else -> if (dev.isOn) "Ciclo: ${dev.programMode}" else "Em Standby • Agendado (${dev.programMode})"
    }

    val openActionLabel = if (dev.type == SmartDeviceType.SMART_TV) "Abrir Comando" else "Controlar"

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable { onOpenControl() },
        color = cardBg,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = cardBorder,
        shape = RoundedCornerShape(22.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 15.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(
                            if (dev.isOn) activeDeviceColor.copy(alpha = 0.22f * effectiveAlpha)
                            else Color.Gray.copy(alpha = 0.14f)
                        )
                        .border(
                            width = 1.dp,
                            color = if (dev.isOn) activeDeviceColor.copy(alpha = 0.65f) else Color.Transparent,
                            shape = RoundedCornerShape(15.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = deviceIcon,
                        contentDescription = dev.name,
                        tint = if (dev.isOn) activeDeviceColor else Color.Gray,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = dev.name,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${dev.brand} • ${dev.room}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = statusSubtitle,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (dev.isOn) activeDeviceColor else Color.Gray,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = openActionLabel,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = SecondaryMint
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = SecondaryMint,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { vm.toggleSaveDevice(dev.id) },
                            shape = RoundedCornerShape(50),
                            color = if (dev.isSaved) SecondaryMint.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.06f),
                            border = BorderStroke(
                                1.dp,
                                if (dev.isSaved) SecondaryMint.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.16f)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = if (dev.isSaved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                    contentDescription = if (dev.isSaved) "Guardado" else "Guardar",
                                    tint = if (dev.isSaved) SecondaryMint else Color.White.copy(alpha = 0.65f),
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = if (dev.isSaved) "Guardado" else "Guardar",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (dev.isSaved) SecondaryMint else Color.White.copy(alpha = 0.72f)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = { vm.toggleSaveDevice(dev.id) }) {
                        Icon(
                            imageVector = if (dev.isSaved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = if (dev.isSaved) "Guardado na conta" else "Guardar dispositivo",
                            tint = if (dev.isSaved) SecondaryMint else Color.White.copy(alpha = 0.65f)
                        )
                    }
                    Switch(
                        checked = dev.isOn,
                        onCheckedChange = { vm.toggleSmartDevice(dev.id) },
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = PrimaryGreen,
                            checkedThumbColor = Color.White
                        )
                    )
                }
                Text(
                    text = if (dev.isOn) "${dev.wattsUsage} W" else if (dev.type == SmartDeviceType.SMART_TV) "2 W" else "0 W",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (dev.isOn) SecondaryMint else Color.Gray
                )
            }
        }
    }
}

@Composable
private fun SmartDeviceDetailScreen(
    dev: SmartDevice,
    vm: VeraWattViewModel,
    isDark: Boolean,
    glassColor: Color,
    glassBorder: BorderStroke,
    onBack: () -> Unit
) {
    val activeDeviceColor = when (dev.type) {
        SmartDeviceType.LIGHT_RGB -> Color(dev.colorHex)
        SmartDeviceType.SMART_TV -> CyanAccent
        SmartDeviceType.CLIMATE_AC -> Color(0xFF38BDF8)
        SmartDeviceType.WATER_HEATER -> Color(0xFFF59E0B)
        else -> SecondaryMint
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Barra Superior Organizada com Voltar + Título + Switch de Energia
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = glassColor,
            border = glassBorder,
            shape = RoundedCornerShape(22.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable { onBack() },
                        shape = CircleShape,
                        color = SecondaryMint.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, SecondaryMint.copy(alpha = 0.45f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Voltar aos Dispositivos",
                                tint = SecondaryMint,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = dev.name.substringBefore(" ("),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${dev.wizIp.ifEmpty { dev.room }} • ${if (dev.isOn) "${dev.wattsUsage} W" else "Standby"}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = activeDeviceColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = { vm.toggleSaveDevice(dev.id) }) {
                        Icon(
                            imageVector = if (dev.isSaved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = if (dev.isSaved) "Guardado na conta" else "Guardar dispositivo",
                            tint = if (dev.isSaved) SecondaryMint else Color.White.copy(alpha = 0.65f)
                        )
                    }
                    Switch(
                        checked = dev.isOn,
                        onCheckedChange = { vm.toggleSmartDevice(dev.id) },
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = PrimaryGreen,
                            checkedThumbColor = Color.White
                        )
                    )
                }
            }
        }

        // Barra de Estado Ao Vivo do Comando / Dispositivo
        if (vm.wizStatusMessage.isNotBlank()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = CyanAccent.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.24f))
            ) {
                Text(
                    text = vm.wizStatusMessage,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }

        // Conteúdo Dedicado do Dispositivo (Comando TV ou Painel Completo)
        if (dev.type == SmartDeviceType.SMART_TV) {
            SmartTvControlPanel(dev = dev, vm = vm)
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = glassColor,
                border = BorderStroke(
                    1.2.dp,
                    if (dev.isOn) activeDeviceColor.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
                ),
                shape = RoundedCornerShape(24.dp)
            ) {
                Box(modifier = Modifier.padding(16.dp)) {
                    when (dev.type) {
                        SmartDeviceType.LIGHT_RGB -> LightRgbControlPanel(dev = dev, vm = vm)
                        SmartDeviceType.CLIMATE_AC -> ClimateAcControlPanel(dev = dev, vm = vm)
                        SmartDeviceType.WATER_HEATER -> WaterHeaterControlPanel(dev = dev, vm = vm)
                        SmartDeviceType.ENERGY_METER -> NetworkNodeControlPanel(dev = dev, vm = vm)
                        else -> ApplianceControlPanel(dev = dev, vm = vm)
                    }
                }
            }

            if (dev.wizIp.isNotBlank()) {
                OutlinedButton(
                    onClick = {
                        vm.removeSmartDevice(dev.id)
                        onBack()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.45f))
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = DangerRed, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Remover Dispositivo", color = DangerRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun NetworkNodeControlPanel(dev: SmartDevice, vm: VeraWattViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Telemetria Real do Dispositivo na Rede",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = SecondaryMint
            )
            Text(
                text = dev.wizIp.ifEmpty { "Sub-rede Local" },
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = CyanAccent
            )
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Color.White.copy(alpha = 0.05f),
            border = BorderStroke(1.dp, SecondaryMint.copy(alpha = 0.25f)),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Endereço IPv4: ${dev.wizIp.ifEmpty { "Automático" }}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (dev.wizMac.isNotEmpty()) {
                    Text(
                        text = "Endereço MAC: ${dev.wizMac.uppercase()}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                    )
                }
                Text(
                    text = "Diagnóstico: ${dev.statusNote}",
                    fontSize = 11.sp,
                    color = SecondaryMint
                )
            }
        }
        Button(
            onClick = { vm.verifyNetworkDeviceReachability(dev.id) },
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
        ) {
            Icon(Icons.Default.NetworkCheck, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Testar Ping / Verificar Estado na Rede", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}

@Composable
private fun LightRgbControlPanel(dev: SmartDevice, vm: VeraWattViewModel) {
    val selectedColor = Color(dev.colorHex)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Seletor de Cores RGB
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Cor da Iluminação RGB",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Surface(
                color = selectedColor.copy(alpha = 0.22f),
                border = BorderStroke(1.dp, selectedColor),
                shape = RoundedCornerShape(50)
            ) {
                Text(
                    text = dev.colorName,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = selectedColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            rgbPresets.forEach { preset ->
                val isSelected = dev.colorHex == preset.hex
                val presetColor = Color(preset.hex)
                Box(
                    modifier = Modifier
                        .size(if (isSelected) 38.dp else 34.dp)
                        .clip(CircleShape)
                        .background(presetColor)
                        .border(
                            width = if (isSelected) 3.dp else 1.dp,
                            color = if (isSelected) Color.White else Color.White.copy(alpha = 0.35f),
                            shape = CircleShape
                        )
                        .clickable {
                            vm.updateLightColor(dev.id, preset.hex, preset.name)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = preset.name,
                            tint = Color(0xFF071510),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 2. Slider de Brilho (10% a 100%)
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Intensidade / Brilho Real (Dimming)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                )
                Text(
                    text = "${dev.brightness}% (${dev.wattsUsage} W)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = selectedColor
                )
            }
            Slider(
                value = dev.brightness.toFloat(),
                onValueChange = { vm.updateLightBrightness(dev.id, it.toInt()) },
                valueRange = 10f..100f,
                colors = SliderDefaults.colors(
                    thumbColor = selectedColor,
                    activeTrackColor = selectedColor,
                    inactiveTrackColor = selectedColor.copy(alpha = 0.22f)
                )
            )
        }

        // 2B. Temperatura de Branco Real WiZ v2 (2200K a 6500K)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Temperatura de Branco (Kelvin)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                )
                if (dev.colorTempKelvin > 0) {
                    Text(
                        text = "${dev.colorTempKelvin}K",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFFFDE68A)
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val kelvinPresets = listOf(
                    2200 to "2200K Vela",
                    2700 to "2700K Quente",
                    4000 to "4000K Neutro",
                    6500 to "6500K Luz do Dia"
                )
                kelvinPresets.forEach { (kelvin, label) ->
                    val active = dev.colorTempKelvin == kelvin
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { vm.updateLightKelvin(dev.id, kelvin) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) Color(0xFFFDE68A).copy(alpha = 0.25f) else Color.White.copy(alpha = 0.05f),
                        border = BorderStroke(
                            1.dp,
                            if (active) Color(0xFFFDE68A) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
                        )
                    ) {
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                            color = if (active) Color(0xFFFDE68A) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // 3. Efeitos & Cenas Dinâmicas de Iluminação
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Modos & Cenas Dinâmicas",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "Estático",
                    "Respira (Pulse)",
                    "Party (Festa)",
                    "Ocean (Oceano)",
                    "Romance",
                    "Cozy (Aconchego)",
                    "Luz Noturna",
                    "Ambilight TV",
                    "Ciclo Solar"
                ).forEach { effect ->
                    val active = dev.lightEffect == effect
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { vm.updateLightEffect(dev.id, effect) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) selectedColor.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.05f),
                        border = BorderStroke(
                            1.dp,
                            if (active) selectedColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
                        )
                    ) {
                        Text(
                            text = effect,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                            color = if (active) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SmartTvControlPanel(dev: SmartDevice, vm: VeraWattViewModel) {
    var showFullscreenRemote by remember(dev.id) { mutableStateOf(false) }

    AndroidTvRemoteChassis(
        dev = dev,
        vm = vm,
        isFullscreen = false,
        onToggleFullscreen = { showFullscreenRemote = true }
    )

    if (showFullscreenRemote) {
        Dialog(
            onDismissRequest = { showFullscreenRemote = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xF2040D0A))
                    .padding(horizontal = 18.dp, vertical = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    AndroidTvRemoteChassis(
                        dev = dev,
                        vm = vm,
                        isFullscreen = true,
                        onToggleFullscreen = { showFullscreenRemote = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun AndroidTvRemoteChassis(
    dev: SmartDevice,
    vm: VeraWattViewModel,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var showHdmiPicker by remember { mutableStateOf(false) }
    val ringSize = if (isFullscreen) 224.dp else 192.dp
    val centerOkSize = if (isFullscreen) 78.dp else 68.dp
    val rockerHeight = if (isFullscreen) 132.dp else 116.dp

    fun tapHaptic(strong: Boolean = false) {
        haptic.performHapticFeedback(
            if (strong) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove
        )
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = Color(0xFF07130F),
        border = BorderStroke(
            width = 1.4.dp,
            brush = Brush.verticalGradient(
                listOf(
                    if (dev.isOn) SecondaryMint.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.16f),
                    CyanAccent.copy(alpha = 0.25f)
                )
            )
        ),
        shadowElevation = if (isFullscreen) 20.dp else 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF0D221B), Color(0xFF07130F), Color(0xFF0A1A15))
                    )
                )
                .padding(horizontal = if (isFullscreen) 20.dp else 14.dp, vertical = if (isFullscreen) 20.dp else 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (isFullscreen) 18.dp else 14.dp)
        ) {
            // 1. Cabeçalho Físico do Comando (Power • Visor OLED • Expandir/Fechar)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Botão Power Real (Circulo Tátil)
                Surface(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .clickable {
                            tapHaptic(strong = true)
                            vm.toggleSmartDevice(dev.id)
                        },
                    shape = CircleShape,
                    color = if (dev.isOn) DangerRed.copy(alpha = 0.20f) else PrimaryGreen.copy(alpha = 0.22f),
                    border = BorderStroke(1.5.dp, if (dev.isOn) DangerRed else SecondaryMint)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.PowerSettingsNew,
                            contentDescription = "Power TV",
                            tint = if (dev.isOn) DangerRed else SecondaryMint,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Mini Visor OLED Central do Comando
                val drvHint = com.vera_watt.network.WizLightController.resolveTvDriver(dev)
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            if (drvHint == "vidaa") {
                                vm.verifyNetworkDeviceReachability(dev.id)
                            } else if (dev.wizIp.isNotBlank() && drvHint == "castv2") {
                                vm.startTvPairing(dev.wizIp, drvHint)
                            }
                        },
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Black.copy(alpha = 0.36f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (dev.isOn) SecondaryMint else Color(0xFF64748B))
                            )
                            Text(
                                text = dev.name.substringBefore(" ("),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = if (dev.atvPaired) {
                                "${dev.tvInput} • PIN ✓"
                            } else {
                                "${dev.tvInput} • Toca p/ PIN"
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (dev.atvPaired) SecondaryMint else CyanAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Botão Modo Comando Ecrã Inteiro / Fechar
                Surface(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable {
                            tapHaptic()
                            onToggleFullscreen()
                        },
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isFullscreen) Icons.Default.Close else Icons.Default.OpenInFull,
                            contentDescription = if (isFullscreen) "Fechar Comando" else "Abrir Comando em Ecrã Inteiro",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            // 2. Roda Direcional Central (D-Pad Circular + OK Elevado)
            Box(
                modifier = Modifier
                    .size(ringSize)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color(0xFF143127), Color(0xFF0A1B15))
                        )
                    )
                    .border(
                        width = 1.5.dp,
                        color = CyanAccent.copy(alpha = 0.34f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                // Cima (↑)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .size(width = 96.dp, height = 58.dp)
                        .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                        .clickable {
                            tapHaptic()
                            vm.sendTvRemoteKey(dev.id, "up")
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowUp,
                        contentDescription = "Cima",
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(28.dp)
                    )
                }

                // Baixo (↓)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .size(width = 96.dp, height = 58.dp)
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .clickable {
                            tapHaptic()
                            vm.sendTvRemoteKey(dev.id, "down")
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Baixo",
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(28.dp)
                    )
                }

                // Esquerda (←)
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(width = 58.dp, height = 96.dp)
                        .clip(RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp))
                        .clickable {
                            tapHaptic()
                            vm.sendTvRemoteKey(dev.id, "left")
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Esquerda",
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(28.dp)
                    )
                }

                // Direita (→)
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(width = 58.dp, height = 96.dp)
                        .clip(RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp))
                        .clickable {
                            tapHaptic()
                            vm.sendTvRemoteKey(dev.id, "right")
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Direita",
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(28.dp)
                    )
                }

                // Centro (OK)
                Surface(
                    modifier = Modifier
                        .size(centerOkSize)
                        .clip(CircleShape)
                        .clickable {
                            tapHaptic(strong = true)
                            vm.sendTvRemoteKey(dev.id, "ok")
                        },
                    shape = CircleShape,
                    color = PrimaryGreen.copy(alpha = 0.28f),
                    border = BorderStroke(2.dp, SecondaryMint),
                    shadowElevation = 10.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "OK",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp,
                            color = Color.White
                        )
                    }
                }
            }

            // 3. Linha Tátil Abaixo da Roda (Voltar • Home • Play/Pausa)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RemotePillButton(
                    modifier = Modifier.weight(1f),
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    label = "Voltar",
                    accent = Color.White,
                    onClick = {
                        tapHaptic()
                        vm.sendTvRemoteKey(dev.id, "back")
                    }
                )
                RemotePillButton(
                    modifier = Modifier.weight(1.15f),
                    icon = Icons.Default.Home,
                    label = "Home",
                    accent = CyanAccent,
                    highlighted = true,
                    onClick = {
                        tapHaptic(strong = true)
                        vm.sendTvRemoteKey(dev.id, "home")
                    }
                )
                RemotePillButton(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.PlayArrow,
                    label = "Play/Pausa",
                    accent = SecondaryMint,
                    onClick = {
                        tapHaptic()
                        vm.controlTvMedia(dev.id, "PAUSE")
                    }
                )
            }

            // 4. Rockers Verticais Hardware (VOL +/- | Controlos Centrais | CH +/-)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Rocker Esquerdo: VOLUME +/-
                RemoteRockerCapsule(
                    modifier = Modifier
                        .width(68.dp)
                        .height(rockerHeight),
                    title = "VOL",
                    centerText = if (dev.tvMuted) "MUDO" else "${dev.tvVolume}%",
                    accent = CyanAccent,
                    onUp = {
                        tapHaptic()
                        if (dev.atvPaired) {
                            vm.sendTvRemoteKey(dev.id, "vol_up")
                        } else {
                            vm.commitTvVolume(dev.id, (dev.tvVolume + 5).coerceAtMost(100), false)
                        }
                    },
                    onDown = {
                        tapHaptic()
                        if (dev.atvPaired) {
                            vm.sendTvRemoteKey(dev.id, "vol_down")
                        } else {
                            val nextV = (dev.tvVolume - 5).coerceAtLeast(0)
                            vm.commitTvVolume(dev.id, nextV, nextV == 0)
                        }
                    }
                )

                // Coluna Central: Mute + HDMI/Fonte + Parar Cast
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .clickable {
                                tapHaptic(strong = true)
                                vm.commitTvVolume(dev.id, dev.tvVolume, !dev.tvMuted)
                            },
                        shape = CircleShape,
                        color = if (dev.tvMuted) DangerRed.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f),
                        border = BorderStroke(1.2.dp, if (dev.tvMuted) DangerRed else Color.White.copy(alpha = 0.2f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (dev.tvMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Mudo",
                                tint = if (dev.tvMuted) DangerRed else SecondaryMint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    tapHaptic()
                                    showHdmiPicker = !showHdmiPicker
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = if (showHdmiPicker) CyanAccent.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.07f),
                            border = BorderStroke(1.dp, if (showHdmiPicker) CyanAccent else Color.White.copy(alpha = 0.14f))
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 7.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Default.SettingsInputHdmi, contentDescription = "HDMI", tint = if (showHdmiPicker) CyanAccent else Color.White, modifier = Modifier.size(14.dp))
                                Text("HDMI", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = if (showHdmiPicker) CyanAccent else Color.White.copy(alpha = 0.85f))
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    tapHaptic()
                                    vm.stopTvCast(dev.id)
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF59E0B).copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.38f))
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 7.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Default.Cast, contentDescription = "Parar Cast", tint = Color(0xFFFBBF24), modifier = Modifier.size(14.dp))
                                Text("Parar", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFBBF24))
                            }
                        }
                    }
                }

                // Rocker Direito: CANAIS +/-
                RemoteRockerCapsule(
                    modifier = Modifier
                        .width(68.dp)
                        .height(rockerHeight),
                    title = "CH",
                    centerText = "${dev.tvChannel}",
                    accent = SecondaryMint,
                    onUp = {
                        tapHaptic()
                        vm.updateTvChannel(dev.id, 1)
                    },
                    onDown = {
                        tapHaptic()
                        vm.updateTvChannel(dev.id, -1)
                    }
                )
            }

            AnimatedVisibility(visible = showHdmiPicker) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "Fonte / Menu" to "hdmi",
                        "HDMI 1" to "hdmi1",
                        "HDMI 2" to "hdmi2",
                        "HDMI 3" to "hdmi3",
                        "HDMI 4" to "hdmi4",
                        "TV" to "tv",
                        "Definições" to "settings"
                    ).forEach { (label, keyName) ->
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    tapHaptic()
                                    vm.sendTvRemoteKey(dev.id, keyName)
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = CyanAccent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = label,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // Barra de Precisão de Volume Cast (dispara ao largar)
            Slider(
                value = dev.tvVolume.toFloat(),
                onValueChange = { vm.previewTvVolume(dev.id, it.toInt()) },
                onValueChangeFinished = {
                    tapHaptic()
                    vm.commitTvVolume(dev.id, dev.tvVolume, dev.tvVolume == 0)
                },
                valueRange = 0f..100f,
                modifier = Modifier.height(26.dp),
                colors = SliderDefaults.colors(
                    thumbColor = CyanAccent,
                    activeTrackColor = CyanAccent,
                    inactiveTrackColor = Color.White.copy(alpha = 0.12f)
                )
            )

            // 5. Atalhos Rápidos de Apps (Grelha 3x2 estilo comandos modernos)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val appRows = listOf(
                    listOf(
                        Triple("YouTube", Icons.Default.PlayCircleFilled, Color(0xFFEF4444)),
                        Triple("Netflix", Icons.Default.Movie, Color(0xFFDC2626)),
                        Triple("Spotify TV", Icons.Default.MusicNote, Color(0xFF22C55E))
                    ),
                    listOf(
                        Triple("Prime Video", Icons.Default.LiveTv, Color(0xFF0EA5E9)),
                        Triple("RTP Play", Icons.Default.Tv, SecondaryMint),
                        Triple("Ecrã Casa", Icons.Default.Cast, Color(0xFFA855F7))
                    )
                )
                appRows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { (appLabel, appIcon, appColor) ->
                            val isSelectedApp = dev.tvInput.equals(appLabel, ignoreCase = true) ||
                                (appLabel == "Spotify TV" && dev.tvInput.equals("Spotify", ignoreCase = true))
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        tapHaptic()
                                        vm.updateTvInput(dev.id, appLabel)
                                    },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelectedApp) appColor.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.06f),
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelectedApp) appColor else Color.White.copy(alpha = 0.12f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = appIcon,
                                        contentDescription = appLabel,
                                        tint = appColor,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = appLabel.replace(" TV", "").replace(" Video", ""),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 6. Estado do Emparelhamento / Ligação (Android TV :6467 ou VIDAA UPnP :38400 + :36669 / Smart TVs)
            val resolvedDriver = com.vera_watt.network.WizLightController.resolveTvDriver(dev)
            if (resolvedDriver == "vidaa") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = SecondaryMint.copy(alpha = 0.11f),
                        border = BorderStroke(1.dp, SecondaryMint.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = "UPnP + Wake-on-LAN ativos sem .p12 ✓ (Volume, Mudo, Media e Ligar)",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SecondaryMint,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    tapHaptic()
                                    if (dev.wizIp.isNotBlank()) vm.openVidaaCertPrompt(dev.wizIp)
                                },
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.06f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (dev.vidaaCertInstalled) Icons.Default.VerifiedUser else Icons.Default.Key,
                                    contentDescription = null,
                                    tint = if (dev.vidaaCertInstalled) SecondaryMint else Color.White.copy(alpha = 0.75f),
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = if (dev.vidaaCertInstalled) "Cert :36669 ✓" else "Cert .p12 (Opc.)",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (dev.vidaaCertInstalled) SecondaryMint else Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    tapHaptic()
                                    if (dev.wizIp.isNotBlank()) vm.startTvPairing(dev.wizIp, "vidaa")
                                },
                            shape = RoundedCornerShape(14.dp),
                            color = if (dev.atvPaired) SecondaryMint.copy(alpha = 0.14f) else CyanAccent.copy(alpha = 0.12f),
                            border = BorderStroke(
                                1.dp,
                                if (dev.atvPaired) SecondaryMint.copy(alpha = 0.45f) else CyanAccent.copy(alpha = 0.35f)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (dev.atvPaired) Icons.Default.CheckCircle else Icons.Default.LockOpen,
                                    contentDescription = null,
                                    tint = if (dev.atvPaired) SecondaryMint else CyanAccent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = if (dev.atvPaired) "PIN VIDAA ✓" else "PIN :36669 (Opc.)",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (dev.atvPaired) SecondaryMint else CyanAccent
                                )
                            }
                        }
                    }
                }
            } else if (resolvedDriver == "castv2") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            tapHaptic()
                            if (dev.wizIp.isNotBlank()) vm.startTvPairing(dev.wizIp, "castv2")
                        },
                    shape = RoundedCornerShape(14.dp),
                    color = if (dev.atvPaired) SecondaryMint.copy(alpha = 0.12f) else CyanAccent.copy(alpha = 0.14f),
                    border = BorderStroke(
                        1.dp,
                        if (dev.atvPaired) SecondaryMint.copy(alpha = 0.4f) else CyanAccent.copy(alpha = 0.45f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (dev.atvPaired) Icons.Default.CheckCircle else Icons.Default.LockOpen,
                            contentDescription = null,
                            tint = if (dev.atvPaired) SecondaryMint else CyanAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = if (dev.atvPaired) "Comando Android TV Ligado por PIN ✓ (Re-emparelhar)" else "Emparelhar TV por PIN (Ativa Power, Setas, Prime e RTP)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (dev.atvPaired) SecondaryMint else CyanAccent,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = CyanAccent.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.3f))
                ) {
                    Text(
                        text = "Protocolo: ${dev.brand} • Power + Botões Remotos Ativos",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CyanAccent,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RemotePillButton(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    label: String,
    accent: Color,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        color = if (highlighted) accent.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.07f),
        border = BorderStroke(1.dp, if (highlighted) accent.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.14f))
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(18.dp))
            Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.9f))
        }
    }
}

@Composable
private fun RemoteRockerCapsule(
    modifier: Modifier = Modifier,
    title: String,
    centerText: String,
    accent: Color,
    onUp: () -> Unit,
    onDown: () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = Color.White.copy(alpha = 0.065f),
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clickable { onUp() },
                contentAlignment = Alignment.Center
            ) {
                Text("+", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = accent, letterSpacing = 0.8.sp)
                Text(centerText, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.8f))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clickable { onDown() },
                contentAlignment = Alignment.Center
            ) {
                Text("−", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

@Composable
private fun ClimateAcControlPanel(dev: SmartDevice, vm: VeraWattViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Controlo de Temperatura (- / +)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Temperatura Alvo",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Recomendado Eco: 22°C - 24°C",
                    fontSize = 10.sp,
                    color = SecondaryMint
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FilledIconButton(
                    onClick = { vm.updateAcTemp(dev.id, dev.targetTemp - 1) },
                    modifier = Modifier.size(34.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = Color(0xFF38BDF8).copy(alpha = 0.2f)
                    )
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "-1°C", tint = Color(0xFF38BDF8))
                }
                Text(
                    text = "${dev.targetTemp}°C",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF38BDF8)
                )
                FilledIconButton(
                    onClick = { vm.updateAcTemp(dev.id, dev.targetTemp + 1) },
                    modifier = Modifier.size(34.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = Color(0xFF38BDF8).copy(alpha = 0.2f)
                    )
                ) {
                    Icon(Icons.Default.Add, contentDescription = "+1°C", tint = Color(0xFF38BDF8))
                }
            }
        }

        // Modos de Climatização
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("WindFree Eco", "Frio (Cool)", "Quente (Heat)", "Desumidificar").forEach { mode ->
                val active = dev.acMode == mode
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { vm.updateAcMode(dev.id, mode) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (active) Color(0xFF38BDF8).copy(alpha = 0.24f) else Color.White.copy(alpha = 0.05f),
                    border = BorderStroke(
                        1.dp,
                        if (active) Color(0xFF38BDF8) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
                    )
                ) {
                    Text(
                        text = mode,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                        color = if (active) Color(0xFF38BDF8) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Velocidade da Ventoinha
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Silencioso", "Auto", "Médio", "Turbo").forEach { fan ->
                val active = dev.fanSpeed == fan
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { vm.updateAcFan(dev.id, fan) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (active) PrimaryGreen.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.04f),
                    border = BorderStroke(
                        1.dp,
                        if (active) SecondaryMint else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                    )
                ) {
                    Text(
                        text = fan,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        color = if (active) SecondaryMint else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun WaterHeaterControlPanel(dev: SmartDevice, vm: VeraWattViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Temperatura da Água Sanitária",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${dev.targetTemp}°C",
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFFF59E0B)
            )
        }
        Slider(
            value = dev.targetTemp.toFloat(),
            onValueChange = { vm.updateAcTemp(dev.id, it.toInt()) },
            valueRange = 40f..70f,
            colors = SliderDefaults.colors(
                thumbColor = Color(0xFFF59E0B),
                activeTrackColor = Color(0xFFF59E0B)
            )
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Pré-Aquecimento Solar", "Eco Bi-Horário (Vazio)", "Boost Rápido 65°C").forEach { prog ->
                val active = dev.programMode == prog
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { vm.updateApplianceProgram(dev.id, prog) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (active) Color(0xFFF59E0B).copy(alpha = 0.22f) else Color.White.copy(alpha = 0.05f),
                    border = BorderStroke(
                        1.dp,
                        if (active) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
                    )
                ) {
                    Text(
                        text = prog,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                        color = if (active) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ApplianceControlPanel(dev: SmartDevice, vm: VeraWattViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Programa & Otimização Horária",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "Eco 40-60 (Pico Solar 13:30)",
                "Rápido 30 min",
                "Algodão Vapor",
                "Noturno Vazio (22:30)"
            ).forEach { prog ->
                val active = dev.programMode == prog
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { vm.updateApplianceProgram(dev.id, prog) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (active) PrimaryGreen.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.05f),
                    border = BorderStroke(
                        1.dp,
                        if (active) SecondaryMint else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
                    )
                ) {
                    Text(
                        text = prog,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                        color = if (active) SecondaryMint else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AddSmartDeviceDialog(
    onDismiss: () -> Unit,
    onAdd: (String, String, String, SmartDeviceType, String, String, Int, String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var room by remember { mutableStateOf("Sala de Estar") }
    var selectedType by remember { mutableStateOf(SmartDeviceType.CLIMATE_AC) }
    var protoMode by remember { mutableStateOf("TEST") }
    var ipOrHost by remember { mutableStateOf("") }
    var wattsText by remember { mutableStateOf("420") }
    var extra1 by remember { mutableStateOf("") }
    var extra2 by remember { mutableStateOf("") }

    fun defaultWattsFor(t: SmartDeviceType): String = when (t) {
        SmartDeviceType.LIGHT_RGB -> "15"
        SmartDeviceType.SMART_TV -> "85"
        SmartDeviceType.CLIMATE_AC -> "420"
        SmartDeviceType.WATER_HEATER -> "550"
        SmartDeviceType.APPLIANCE -> "320"
        SmartDeviceType.ENERGY_METER -> "14"
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF0C221B),
            border = BorderStroke(1.2.dp, SecondaryMint.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Adicionar Dispositivo IoT",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                Text(
                    text = "Escolhe a categoria e protocolo (Hardware LAN, MQTT, Home Assistant, Webhook ou Perfil de Teste):",
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.72f)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SmartDeviceType.entries.forEach { t ->
                        val active = selectedType == t
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    selectedType = t
                                    wattsText = defaultWattsFor(t)
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) PrimaryGreen.copy(alpha = 0.3f) else Color.White.copy(alpha = 0.06f),
                            border = BorderStroke(1.dp, if (active) SecondaryMint else Color.White.copy(alpha = 0.15f))
                        ) {
                            Text(
                                text = t.label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) SecondaryMint else Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "TEST" to "Perfil / Teste",
                        "AUTO_IP" to "IP LAN Auto",
                        "MQTT" to "MQTT :1883",
                        "HA" to "Home Assistant",
                        "WEBHOOK" to "Webhook Cloud"
                    ).forEach { (code, label) ->
                        val active = protoMode == code
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { protoMode = code },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) CyanAccent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.05f),
                            border = BorderStroke(1.dp, if (active) CyanAccent else Color.White.copy(alpha = 0.14f))
                        ) {
                            Text(
                                text = label,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) CyanAccent else Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                if (protoMode != "AUTO_IP") {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nome (ex: AC Sala, Tomada Shelly, Termoacumulador)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = room,
                            onValueChange = { room = it },
                            label = { Text("Divisão") },
                            singleLine = true,
                            modifier = Modifier.weight(1.3f)
                        )
                        OutlinedTextField(
                            value = wattsText,
                            onValueChange = { wattsText = it.filter { ch -> ch.isDigit() }.take(4) },
                            label = { Text("Watts (W)") },
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                    }
                }

                if (protoMode == "AUTO_IP" || protoMode == "MQTT") {
                    OutlinedTextField(
                        value = ipOrHost,
                        onValueChange = { ipOrHost = it },
                        label = {
                            Text(
                                if (protoMode == "MQTT") "Broker MQTT (ex: broker.hivemq.com ou 192.168.1.50)"
                                else "IP na Rede Local (ex: 192.168.1.78 / Shelly / Daikin / WLED)"
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (protoMode == "MQTT") {
                    OutlinedTextField(
                        value = extra1,
                        onValueChange = { extra1 = it },
                        label = { Text("Tópico MQTT (ex: cmnd/tasmota/POWER)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = extra2,
                        onValueChange = { extra2 = it },
                        label = { Text("Payload ON|OFF (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (protoMode == "HA") {
                    OutlinedTextField(
                        value = extra1,
                        onValueChange = { extra1 = it },
                        label = { Text("URL Home Assistant (ex: http://192.168.1.50:8123)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = extra2,
                        onValueChange = { extra2 = it },
                        label = { Text("Entity ID | Token Bearer (ex: climate.sala|eyJ...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (protoMode == "WEBHOOK") {
                    OutlinedTextField(
                        value = extra1,
                        onValueChange = { extra1 = it },
                        label = { Text("URL Webhook ON (https://...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = extra2,
                        onValueChange = { extra2 = it },
                        label = { Text("URL Webhook OFF (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Cancelar", color = Color.White)
                    }
                    Button(
                        onClick = {
                            onAdd(
                                name,
                                "Matter / Multi-Marca",
                                room,
                                selectedType,
                                protoMode,
                                ipOrHost,
                                wattsText.toIntOrNull() ?: 0,
                                extra1,
                                extra2
                            )
                        },
                        modifier = Modifier.weight(1.2f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
                    ) {
                        Text(if (protoMode == "AUTO_IP") "Detetar" else "Guardar", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun AtvPinPairingDialog(
    ip: String,
    driver: String,
    pinLength: Int,
    hasSession: Boolean,
    isBusy: Boolean,
    statusMessage: String,
    onRetry: () -> Unit,
    onSubmitPin: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var pinText by remember { mutableStateOf("") }
    val titleLabel = if (driver == "vidaa") "Emparelhar Toshiba VIDAA ($ip)" else "Emparelhar Android TV ($ip)"
    val placeholderHint = if (pinLength == 4) "Ex: 4829" else "Ex: A1B2C3"
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF0C221B),
            border = BorderStroke(1.2.dp, CyanAccent.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = titleLabel,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                Text(
                    text = statusMessage.ifBlank { "Introduz o código de $pinLength caracteres mostrado na televisão." },
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.78f)
                )
                if (hasSession) {
                    OutlinedTextField(
                        value = pinText,
                        onValueChange = { pinText = it.uppercase().take(pinLength) },
                        label = { Text("Código PIN da TV ($pinLength caracteres)") },
                        placeholder = { Text(placeholderHint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Fechar", color = Color.White)
                    }
                    if (!hasSession) {
                        Button(
                            onClick = onRetry,
                            enabled = !isBusy,
                            modifier = Modifier.weight(1.2f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = CyanAccent)
                        ) {
                            Text(if (isBusy) "A ligar..." else "Mostrar PIN", color = Color(0xFF061510), fontWeight = FontWeight.ExtraBold)
                        }
                    } else {
                        Button(
                            onClick = { onSubmitPin(pinText) },
                            enabled = !isBusy && pinText.trim().length >= pinLength,
                            modifier = Modifier.weight(1.2f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
                        ) {
                            Text(if (isBusy) "A validar..." else "Confirmar PIN", color = Color.White, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VidaaCertImportDialog(
    ip: String,
    initialMac: String,
    isBusy: Boolean,
    statusMessage: String,
    onSave: (ByteArray?, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedName by remember { mutableStateOf("") }
    var selectedBytes by remember { mutableStateOf<ByteArray?>(null) }
    var password by remember { mutableStateOf("") }
    var macText by remember(initialMac) { mutableStateOf(initialMac) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    selectedBytes = stream.readBytes()
                    selectedName = uri.lastPathSegment?.substringAfterLast('/') ?: "certificado_vidaa"
                }
            } catch (_: Exception) {
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF0C221B),
            border = BorderStroke(1.2.dp, Color(0xFFF59E0B).copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Configurar Toshiba / VIDAA ($ip)",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                Text(
                    text = statusMessage,
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.8f)
                )
                OutlinedButton(
                    onClick = { filePicker.launch(arrayOf("*/*")) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.55f))
                ) {
                    Icon(Icons.Default.UploadFile, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (selectedName.isNotEmpty()) "Ficheiro: $selectedName" else "Selecionar .p12 / .pem VIDAA",
                        color = CyanAccent,
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password do .p12 (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = macText,
                    onValueChange = { macText = it },
                    label = { Text("MAC para Wake-on-LAN (opcional)") },
                    placeholder = { Text("Ex: 64:d8:1b:c6:b7:79") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Fechar", color = Color.White)
                    }
                    Button(
                        onClick = { onSave(selectedBytes, password, macText) },
                        enabled = !isBusy && (selectedBytes != null || macText.trim().length >= 12),
                        modifier = Modifier.weight(1.2f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
                    ) {
                        Text(if (isBusy) "A guardar..." else "Guardar", color = Color.White, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}
