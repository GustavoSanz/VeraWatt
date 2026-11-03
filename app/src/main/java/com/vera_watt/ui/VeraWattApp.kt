package com.vera_watt.ui

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.nothing.ketchum.Common
import com.nothing.ketchum.Glyph
import com.nothing.ketchum.GlyphManager
import com.vera_watt.AppVersion
import com.vera_watt.R
import com.vera_watt.ui.screens.*
import com.vera_watt.ui.theme.*
import com.vera_watt.viewmodel.VeraWattViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun VeraWattApp(vm: VeraWattViewModel) {
    val ctx = LocalContext.current
    var sessionOpen by remember { mutableStateOf(false) }
    val gm = remember {
        try {
            GlyphManager.getInstance(ctx.applicationContext)
        } catch (e: Exception) {
            null
        }
    }

    // 1. Inicializacao segura do Nothing Glyph SDK sem bloquear a UI
    DisposableEffect(Unit) {
        val callback = object : GlyphManager.Callback {
            override fun onServiceConnected(p0: ComponentName?) {
                try {
                    val manager = gm ?: return
                    val registered = when {
                        Common.is20111() -> manager.register(Glyph.DEVICE_20111)
                        Common.is22111() -> manager.register(Glyph.DEVICE_22111)
                        Common.is23111() -> manager.register(Glyph.DEVICE_23111)
                        Common.is23113() -> manager.register(Glyph.DEVICE_23113)
                        Common.is24111() -> manager.register(Glyph.DEVICE_24111)
                        Common.is25111() -> manager.register(Glyph.DEVICE_25111)
                        Common.is25131() -> manager.register(Glyph.DEVICE_25131)
                        else -> manager.register(Glyph.DEVICE_23111)
                    }
                    if (registered) {
                        manager.openSession()
                        sessionOpen = true
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            override fun onServiceDisconnected(p0: ComponentName?) {
                sessionOpen = false
            }
        }
        try {
            gm?.init(callback)
        } catch (e: Exception) {}

        onDispose {
            try {
                gm?.turnOff()
                if (sessionOpen) gm?.closeSession()
                gm?.unInit()
            } catch (e: Exception) {}
        }
    }

    // 2. Atualizacao do Glyph em Background Thread (Dispatchers.IO)
    val glyphLevel by remember {
        derivedStateOf {
            if (!vm.isNothingMode) 0
            else {
                val pct = (vm.watts / 3500f).coerceIn(0f, 1f)
                when {
                    pct > 0.66f -> 3
                    pct > 0.33f -> 2
                    else -> 1
                }
            }
        }
    }

    LaunchedEffect(glyphLevel, sessionOpen) {
        if (sessionOpen && gm != null) {
            withContext(Dispatchers.IO) {
                try {
                    if (glyphLevel > 0) {
                        val builder = gm.glyphFrameBuilder
                        if (builder != null) {
                            when (glyphLevel) {
                                3 -> builder.buildChannelA().buildChannelB().buildChannelC()
                                2 -> builder.buildChannelA().buildChannelB()
                                1 -> builder.buildChannelA()
                            }
                            gm.toggle(builder.build())
                        }
                    } else {
                        gm.turnOff()
                    }
                } catch (e: Exception) {}
            }
        }
    }

    LaunchedEffect(Unit) {
        vm.checkForUpdates()
    }

    LaunchedEffect(vm.loggedIn) {
        if (vm.loggedIn) {
            vm.checkServerStatus()
            vm.checkForUpdates()
        }
    }

    var showSplash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(1800)
        showSplash = false
    }

    Box(Modifier.fillMaxSize()) {
        if (vm.isAppLocked) {
            LockScreen(vm)
        } else if (!vm.loggedIn) {
            AuthScreen(vm) { vm.saveLoginSession(true) }
        } else if (!vm.hasCompletedOnboarding) {
            OnboardingScreen { vm.saveLoginSession(true, true) }
        } else {
            val tabs = remember {
                listOf(
                    Icons.Default.ElectricBolt to "Live",
                    Icons.Default.Analytics to "Graficos",
                    Icons.Default.Eco to "Eco & IoT",
                    Icons.Default.Receipt to "Faturas",
                    Icons.Default.Calculate to "Simular",
                    Icons.Default.Person to "Conta"
                )
            }
            val pagerState = rememberPagerState(pageCount = { tabs.size })
            val coroutineScope = rememberCoroutineScope()

            val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

            Scaffold(
                containerColor = Color.Transparent,
                topBar = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                    ) {
                        var taps by remember { mutableIntStateOf(0) }

                        TopAppBar(
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        taps++
                                        if (taps == 5) {
                                            vm.isNothingMode = !vm.isNothingMode
                                            if (vm.isNothingMode) {
                                                Toast.makeText(
                                                    ctx,
                                                    "Glyph Interface Connected. Nothing OS Detected.",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                            taps = 0
                                        }
                                    }
                                ) {
                                    VeraWattAnimatedLogo(isDarkTheme = isDark)

                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = if (vm.isNothingMode) "V E R A  W A T T" else "Vera",
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 19.sp,
                                                fontFamily = if (vm.isNothingMode) FontFamily(Font(R.font.dot)) else FontFamily.Default,
                                                color = MaterialTheme.colorScheme.onBackground
                                            )
                                            if (!vm.isNothingMode) {
                                                Text(
                                                    text = "Watt",
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 19.sp,
                                                    color = SecondaryMint
                                                )
                                            }
                                            Spacer(Modifier.width(6.dp))
                                            Surface(
                                                color = PrimaryGreen.copy(alpha = 0.16f),
                                                shape = RoundedCornerShape(6.dp),
                                                border = BorderStroke(0.5.dp, SecondaryMint.copy(alpha = 0.5f))
                                            ) {
                                                Text(
                                                    text = "BETA ${AppVersion.NAME}",
                                                    color = SecondaryMint,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 9.sp,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = "Ecossistema Renovavel Inteligente",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                                        )
                                    }
                                }
                            },
                            actions = {
                                IconButton(
                                    onClick = { vm.toggleTheme(!vm.isDarkMode) },
                                    modifier = Modifier.padding(end = 2.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isDark) Icons.Default.WbSunny else Icons.Default.DarkMode,
                                        contentDescription = "Alternar Tema",
                                        tint = if (isDark) TertiaryWarm else Color(0xFF0D221C),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                LiveWattsBadge(vm = vm)
                            },
                            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                        )

                        AnimatedVisibility(
                            visible = vm.isServerOffline,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Surface(
                                color = DangerRed.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        Icons.Default.CloudOff,
                                        contentDescription = null,
                                        tint = Color(0xFFFCA5A5),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "Modo Local Ativo (Sincronizacao Offline)",
                                        color = Color(0xFFFCA5A5),
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                },
                bottomBar = {
                    var showRegisterDialog by remember { mutableStateOf(false) }

                    // Popup Nativo Glassmorphic (Abre diretamente na aba "Criar Conta" sem WebView quebrada!)
                    if (showRegisterDialog) {
                        VeraWattAuthPopupDialog(
                            vm = vm,
                            initialTab = 1,
                            onDismiss = { showRegisterDialog = false }
                        )
                    }

                    // Navbar Dinâmica Flutuante (Cápsula Glassmorphism com animação elástica da bolha)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(bottom = 14.dp, start = 10.dp, end = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            modifier = Modifier.clip(RoundedCornerShape(48.dp)),
                            color = if (isDark) Color(0xFF0A1914).copy(alpha = 0.88f) else Color.White.copy(alpha = 0.90f),
                            border = BorderStroke(
                                1.2.dp,
                                if (isDark) SecondaryMint.copy(alpha = 0.32f) else PrimaryGreen.copy(alpha = 0.25f)
                            ),
                            shadowElevation = 24.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                tabs.forEachIndexed { i, t ->
                                    val isSelected = pagerState.currentPage == i
                                    // Animação de "teimosia da bolha" com efeito elástico suave
                                    val width by animateDpAsState(
                                        targetValue = if (isSelected) 96.dp else 40.dp,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioLowBouncy,
                                            stiffness = Spring.StiffnessMediumLow
                                        ),
                                        label = "bubble_width"
                                    )
                                    val bubbleScale by animateFloatAsState(
                                        targetValue = if (isSelected) 1.03f else 1f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessLow
                                        ),
                                        label = "bubble_scale"
                                    )

                                    Box(
                                        modifier = Modifier
                                            .height(42.dp)
                                            .width(width)
                                            .scale(bubbleScale)
                                            .clip(RoundedCornerShape(24.dp))
                                            .background(
                                                if (isSelected) {
                                                    Brush.horizontalGradient(
                                                        colors = listOf(
                                                            PrimaryGreen.copy(alpha = 0.28f),
                                                            SecondaryMint.copy(alpha = 0.18f)
                                                        )
                                                    )
                                                } else {
                                                    Brush.horizontalGradient(
                                                        colors = listOf(Color.Transparent, Color.Transparent)
                                                    )
                                                }
                                            )
                                            .clickable {
                                                if (pagerState.currentPage != i) {
                                                    coroutineScope.launch {
                                                        if (abs(pagerState.currentPage - i) > 1) {
                                                            pagerState.scrollToPage(i)
                                                        } else {
                                                            pagerState.animateScrollToPage(i)
                                                        }
                                                    }
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center,
                                            modifier = Modifier.padding(horizontal = 6.dp)
                                        ) {
                                            Icon(
                                                imageVector = t.first,
                                                contentDescription = t.second,
                                                modifier = Modifier.size(19.dp),
                                                tint = if (isSelected) SecondaryMint
                                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                            )
                                            AnimatedVisibility(
                                                visible = isSelected,
                                                enter = fadeIn(tween(180)) + expandHorizontally(tween(180)),
                                                exit = fadeOut(tween(100)) + shrinkHorizontally(tween(100))
                                            ) {
                                                Row {
                                                    Spacer(Modifier.width(5.dp))
                                                    Text(
                                                        text = t.second,
                                                        color = if (isDark) SecondaryMint else PrimaryGreenDark,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                VerticalDivider(
                                    modifier = Modifier
                                        .height(24.dp)
                                        .padding(horizontal = 3.dp),
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
                                )

                                // Botão para abrir o Popup Glassmorphic de Criar Conta / Trocar Conta
                                IconButton(
                                    onClick = { showRegisterDialog = true },
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(PrimaryGreen.copy(alpha = 0.18f))
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PersonAdd,
                                        contentDescription = "Criar Conta / Aderir",
                                        tint = SecondaryMint,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            ) { padding ->
                // Fundo Dark Botanical Emerald com luz ambiente orgânica (igual ao site!)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            if (isDark) {
                                Brush.linearGradient(
                                    colors = listOf(
                                        BackgroundDark,
                                        BackgroundDarkMid,
                                        BackgroundDarkDeep
                                    )
                                )
                            } else {
                                Brush.linearGradient(
                                    colors = listOf(
                                        BackgroundLight,
                                        Color(0xFFE8F5EF),
                                        BackgroundLight
                                    )
                                )
                            }
                        )
                        .padding(top = padding.calculateTopPadding())
                ) {
                    if (isDark) {
                        Box(
                            modifier = Modifier
                                .size(300.dp)
                                .offset(x = (-90).dp, y = (-40).dp)
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(PrimaryGreen.copy(alpha = 0.10f), Color.Transparent)
                                    ),
                                    CircleShape
                                )
                        )
                        Box(
                            modifier = Modifier
                                .size(260.dp)
                                .align(Alignment.BottomEnd)
                                .offset(x = 80.dp, y = 60.dp)
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(CyanAccent.copy(alpha = 0.07f), Color.Transparent)
                                    ),
                                    CircleShape
                                )
                        )
                    }

                    // Marca de água subtil animada
                    Crossfade(
                        targetState = tabs[pagerState.currentPage].first,
                        animationSpec = tween(400),
                        modifier = Modifier.align(Alignment.Center),
                        label = "bg_watermark"
                    ) { icon ->
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier
                                .size(310.dp)
                                .offset(y = (-30).dp)
                                .alpha(0.03f),
                            tint = SecondaryMint
                        )
                    }

                    HorizontalPager(
                        state = pagerState,
                        beyondViewportPageCount = 0,
                        key = { it },
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        Box(Modifier.fillMaxSize()) {
                            when (page) {
                                0 -> RealtimeScreen(vm)
                                1 -> AnalyticsScreen(vm)
                                2 -> EcoFootprintScreen(vm)
                                3 -> InvoicesScreen(vm)
                                4 -> SimulatorScreen()
                                else -> ProfileScreen(vm) {
                                    vm.saveLoginSession(false)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Dialog de Atualização Disponível
        if (vm.hasUpdateAvailable) {
            Dialog(onDismissRequest = { vm.dismissUpdateDialog() }) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFF0D221C).copy(alpha = 0.96f),
                    border = BorderStroke(1.5.dp, SecondaryMint.copy(alpha = 0.4f)),
                    shadowElevation = 24.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = PrimaryGreen.copy(alpha = 0.18f),
                            modifier = Modifier.size(56.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.SystemUpdate,
                                    contentDescription = "Atualizacao",
                                    tint = SecondaryMint,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "Atualizacao Disponivel",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                "Instalada: v${AppVersion.NAME}",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                            Text(" -> ", fontSize = 12.sp, color = SecondaryMint)
                            Text(
                                "Nova: v${vm.latestVersionName}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = SecondaryMint
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = if (vm.updateMessage.isNotEmpty()) vm.updateMessage
                            else "Existe uma nova versao disponivel da VeraWatt.",
                            fontSize = 14.sp,
                            color = Color.White.copy(alpha = 0.8f),
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(24.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = { vm.dismissUpdateDialog() },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                            ) {
                                Text("Mais Tarde", fontSize = 13.sp, color = Color.White, maxLines = 1, softWrap = false)
                            }
                            Button(
                                onClick = {
                                    vm.dismissUpdateDialog()
                                    if (vm.updateDownloadUrl.isNotEmpty()) {
                                        try {
                                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(vm.updateDownloadUrl))
                                            ctx.startActivity(intent)
                                        } catch (e: Exception) {
                                            Toast.makeText(ctx, "Erro ao abrir link de download", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
                            ) {
                                Text("Atualizar", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                }
            }
        }

        // Splash Screen Animada (Dark Botanical Emerald)
        val isSystemDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        AnimatedVisibility(
            visible = showSplash,
            enter = fadeIn(),
            exit = fadeOut(tween(400))
        ) {
            VeraWattSplashScreen(isDarkTheme = isSystemDark)
        }
    }
}

@Composable
fun LiveWattsBadge(vm: VeraWattViewModel) {
    val infiniteTransition = rememberInfiniteTransition(label = "watts_pulse")
    val dotAlpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "dot_alpha"
    )

    Surface(
        color = PrimaryGreen.copy(alpha = 0.15f),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, SecondaryMint.copy(alpha = 0.4f)),
        modifier = Modifier.padding(end = 12.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .alpha(dotAlpha)
                    .background(SecondaryMint, CircleShape)
            )
            Text(
                text = "${vm.watts} W",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp,
                color = SecondaryMint
            )
        }
    }
}

@Composable
fun VeraWattAnimatedLogo(
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "logo_anim")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.2f,
        targetValue = 0.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow"
    )

    val iconRes = if (isDarkTheme) R.drawable.verawatt_ativo2_4x else R.drawable.verawatt_ativo1_4x

    Box(
        modifier = modifier.size(42.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .scale(pulseScale * 1.15f)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            PrimaryGreen.copy(alpha = glowAlpha),
                            Color.Transparent
                        )
                    ),
                    shape = RoundedCornerShape(12.dp)
                )
        )

        Image(
            painter = painterResource(id = iconRes),
            contentDescription = "VeraWatt Logo",
            modifier = Modifier
                .size(34.dp)
                .scale(pulseScale)
                .clip(RoundedCornerShape(9.dp))
        )
    }
}

@Composable
fun VeraWattSplashScreen(isDarkTheme: Boolean) {
    val infiniteTransition = rememberInfiniteTransition(label = "splash_energy")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow"
    )
    val progressAnim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progressAnim.animateTo(1f, animationSpec = tween(1600, easing = LinearOutSlowInEasing))
    }

    val iconRes = if (isDarkTheme) R.drawable.verawatt_ativo2_4x else R.drawable.verawatt_ativo1_4x

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                if (isDarkTheme) {
                    Brush.linearGradient(
                        colors = listOf(BackgroundDark, BackgroundDarkMid, BackgroundDarkDeep)
                    )
                } else {
                    Brush.linearGradient(
                        colors = listOf(BackgroundLight, Color(0xFFE2F3EC))
                    )
                }
            ),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(140.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(130.dp)
                    .scale(pulseScale * 1.25f)
                    .background(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                PrimaryGreen.copy(alpha = glowAlpha),
                                Color.Transparent
                            )
                        ),
                        shape = CircleShape
                    )
            )

            Image(
                painter = painterResource(id = iconRes),
                contentDescription = "VeraWatt Emblem",
                modifier = Modifier
                    .size(96.dp)
                    .scale(pulseScale)
                    .clip(RoundedCornerShape(22.dp))
            )
        }

        Spacer(Modifier.height(26.dp))

        Image(
            painter = painterResource(id = R.drawable.verawatt_typography_4x),
            contentDescription = "VERAWATT",
            modifier = Modifier
                .width(180.dp)
                .height(44.dp)
        )

        Spacer(Modifier.height(10.dp))

        Text(
            text = "Energia Renovavel Inteligente",
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = (if (isDarkTheme) Color.White else Color(0xFF0D221C)).copy(alpha = 0.78f),
            letterSpacing = 1.1.sp
        )

        Spacer(Modifier.height(48.dp))

        // Cápsula de onda energética estilo Navbar Dinâmica do Site
        Box(
            modifier = Modifier
                .width(180.dp)
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background((if (isDarkTheme) Color.White else Color.Black).copy(alpha = 0.1f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progressAnim.value)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(PrimaryGreen, SecondaryMint, CyanAccent)
                        )
                    )
            )
        }

        Spacer(Modifier.height(14.dp))

        Text(
            text = "BETA ${AppVersion.NAME}",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = SecondaryMint
        )
    }
}

@Composable
fun LockScreen(vm: VeraWattViewModel) {
    val ctx = LocalContext.current
    val executor = androidx.core.content.ContextCompat.getMainExecutor(ctx)
    val biometricPrompt = remember {
        androidx.biometric.BiometricPrompt(
            ctx as androidx.fragment.app.FragmentActivity,
            executor,
            object : androidx.biometric.BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: androidx.biometric.BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    vm.isAppLocked = false
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    Toast.makeText(ctx, "Autenticacao falhou: $errString", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    val authenticate = {
        val promptInfo = androidx.biometric.BiometricPrompt.PromptInfo.Builder()
            .setTitle("VeraWatt Bloqueada")
            .setSubtitle("Confirme a sua identidade para continuar")
            .setNegativeButtonText("Cancelar")
            .build()
        biometricPrompt.authenticate(promptInfo)
    }

    LaunchedEffect(Unit) {
        authenticate()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(BackgroundDark, BackgroundDarkMid, BackgroundDarkDeep)
                )
            ),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VeraWattAnimatedLogo(
            isDarkTheme = isSystemInDarkTheme(),
            modifier = Modifier.scale(1.8f)
        )
        Spacer(Modifier.height(32.dp))
        Text(
            "App Bloqueada",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Protegido por Biometria VeraWatt",
            color = Color.White.copy(alpha = 0.7f)
        )
        Spacer(Modifier.height(48.dp))
        Button(
            onClick = authenticate,
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .height(56.dp)
                .padding(horizontal = 32.dp)
        ) {
            Icon(Icons.Default.Fingerprint, contentDescription = null, tint = Color.White)
            Spacer(Modifier.width(8.dp))
            Text("Desbloquear", color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}
