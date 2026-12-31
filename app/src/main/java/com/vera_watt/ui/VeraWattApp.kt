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
            vm.fetchMyContract()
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
            val showContractsTab = !vm.hasActiveEnergyContract
            val tabs = remember(showContractsTab) {
                buildList {
                    add(Icons.Default.ElectricBolt to "Live")
                    add(Icons.Default.Analytics to "Gráficos")
                    add(Icons.Default.Hub to "Smart IoT")
                    add(Icons.Default.Receipt to "Faturas")
                    add(Icons.Default.Eco to "Eco & Metas")
                    add(Icons.Default.Newspaper to "Notícias")
                    if (showContractsTab) {
                        add(Icons.Default.SwapHoriz to "Contratos")
                    }
                    add(Icons.Default.Calculate to "Simular")
                    add(Icons.Default.Person to "Conta")
                }
            }
            val pagerState = rememberPagerState(pageCount = { tabs.size })
            val coroutineScope = rememberCoroutineScope()

            LaunchedEffect(tabs.size) {
                if (pagerState.currentPage >= tabs.size) {
                    pagerState.scrollToPage((tabs.size - 1).coerceAtLeast(0))
                }
            }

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
                                            text = "Gestão Energética & Transição Solar",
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
                                        "Modo Local Ativo (Sincronização Offline)",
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
                    VeraWattDynamicBottomDock(
                        tabs = tabs,
                        currentPage = pagerState.currentPage,
                        isDark = isDark,
                        onSelectTab = { index ->
                            if (pagerState.currentPage != index) {
                                coroutineScope.launch {
                                    if (abs(pagerState.currentPage - index) > 1) {
                                        pagerState.scrollToPage(index)
                                    } else {
                                        pagerState.animateScrollToPage(index)
                                    }
                                }
                            }
                        }
                    )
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
                        targetState = tabs.getOrNull(pagerState.currentPage)?.first ?: tabs.first().first,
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
                        key = { tabs.getOrNull(it)?.second ?: it.toString() },
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        Box(Modifier.fillMaxSize()) {
                            when (tabs.getOrNull(page)?.second) {
                                "Live" -> RealtimeScreen(vm)
                                "Gráficos" -> AnalyticsScreen(vm)
                                "Smart IoT" -> SmartThingsScreen(vm)
                                "Faturas" -> InvoicesScreen(vm)
                                "Eco & Metas" -> EcoFootprintScreen(vm)
                                "Notícias" -> NewsScreen(vm)
                                "Contratos" -> ContratosScreen(vm) {
                                    coroutineScope.launch { pagerState.animateScrollToPage(0) }
                                }
                                "Simular" -> SimulatorScreen(vm)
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
                                    contentDescription = "Atualização",
                                    tint = SecondaryMint,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "Atualização Disponível",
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
                            else "Existe uma nova versão disponível da VeraWatt.",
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

        // Véu Escarlate da Damselette / Bloqueio Rigoroso Kali A51
        AnimatedVisibility(
            visible = vm.isShieldRestricted && !showSplash,
            enter = fadeIn(tween(260)),
            exit = fadeOut(tween(260))
        ) {
            KaliA51SealOverlay(vm = vm)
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
fun VeraWattDynamicBottomDock(
    tabs: List<Pair<androidx.compose.ui.graphics.vector.ImageVector, String>>,
    currentPage: Int,
    isDark: Boolean,
    onSelectTab: (Int) -> Unit
) {
    // Índices das 4 abas principais fixas e das abas dinâmicas no Hub Expansível ("Mais")
    val primaryIndices = remember { listOf(0, 1, 2, 3) }
    val secondaryItems = remember(tabs) {
        tabs.mapIndexedNotNull { idx, (icon, shortTitle) ->
            if (idx < 4) null
            else {
                val fullTitle = when (shortTitle) {
                    "Eco & Metas" -> "Pegada Eco & Metas"
                    "Notícias" -> "Notícias & Radar"
                    "Contratos" -> "Escolher Contrato"
                    "Simular" -> "Simulador Solar"
                    "Conta" -> "Definições & Conta"
                    else -> shortTitle
                }
                Triple(idx, icon, fullTitle)
            }
        }
    }
    var moreExpanded by remember { mutableStateOf(false) }

    // Fechar o menu "Mais" automaticamente se o utilizador deslizar (swipe) para uma aba principal
    LaunchedEffect(currentPage) {
        if (currentPage in primaryIndices) {
            moreExpanded = false
        }
    }

    val isSecondarySelected = currentPage >= 4
    val activeSecondaryTab = tabs.getOrNull(currentPage)

    // Fundo inferior com véu degradê para evitar que o texto dos cartões por baixo fique sobreposto à cápsula
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = if (isDark) {
                        listOf(
                            Color.Transparent,
                            BackgroundDarkDeep.copy(alpha = 0.85f),
                            BackgroundDarkDeep.copy(alpha = 0.99f)
                        )
                    } else {
                        listOf(
                            Color.Transparent,
                            BackgroundLight.copy(alpha = 0.88f),
                            BackgroundLight.copy(alpha = 0.99f)
                        )
                    }
                )
            )
            .navigationBarsPadding()
            .padding(top = 8.dp, bottom = 12.dp, start = 14.dp, end = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Gaveta Expansível em Vidro (Pop-up Dock de 2.º Nível quando clica em "Mais" / 5.º botão)
        AnimatedVisibility(
            visible = moreExpanded,
            enter = fadeIn(tween(180)) + expandVertically(expandFrom = Alignment.Bottom, animationSpec = tween(220)) + scaleIn(initialScale = 0.94f),
            exit = fadeOut(tween(140)) + shrinkVertically(shrinkTowards = Alignment.Bottom, animationSpec = tween(180)) + scaleOut(targetScale = 0.94f)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                shape = RoundedCornerShape(24.dp),
                color = if (isDark) Color(0xFF0C221B).copy(alpha = 0.97f) else Color.White.copy(alpha = 0.97f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(
                    1.2.dp,
                    if (isDark) SecondaryMint.copy(alpha = 0.42f) else PrimaryGreen.copy(alpha = 0.32f)
                ),
                shadowElevation = 24.dp
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "MAIS SECÇÕES VERAWATT",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.9.sp,
                            color = SecondaryMint
                        )
                        Text(
                            text = "Escolhe uma aba",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                        )
                    }

                    Spacer(Modifier.height(8.dp))

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        secondaryItems.chunked(2).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { (tabIdx, icon, fullTitle) ->
                                    val isThisSelected = currentPage == tabIdx
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable {
                                                moreExpanded = false
                                                onSelectTab(tabIdx)
                                            },
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (isThisSelected) {
                                            PrimaryGreen.copy(alpha = 0.28f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            if (isThisSelected) SecondaryMint else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(vertical = 11.dp, horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isThisSelected) SecondaryMint.copy(alpha = 0.22f)
                                                        else PrimaryGreen.copy(alpha = 0.14f)
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = icon,
                                                    contentDescription = fullTitle,
                                                    tint = if (isThisSelected) SecondaryMint else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Column {
                                                Text(
                                                    text = tabs[tabIdx].second,
                                                    fontSize = 12.sp,
                                                    fontWeight = if (isThisSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                    color = if (isThisSelected) SecondaryMint else MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1
                                                )
                                                Text(
                                                    text = fullTitle,
                                                    fontSize = 9.sp,
                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f),
                                                    maxLines = 1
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
        }

        // Cápsula Principal da Barra Inferior (4 Abas Diretas + 1 Botão Inteligente "Mais" / Aba Ativa)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(30.dp)),
            shape = RoundedCornerShape(30.dp),
            color = if (isDark) Color(0xFF0B1E18).copy(alpha = 0.96f) else Color.White.copy(alpha = 0.96f),
            border = BorderStroke(
                1.2.dp,
                if (isDark) SecondaryMint.copy(alpha = 0.35f) else PrimaryGreen.copy(alpha = 0.28f)
            ),
            shadowElevation = 22.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                primaryIndices.forEach { i ->
                    val t = tabs[i]
                    val isSelected = currentPage == i && !moreExpanded
                    val itemWeight by animateFloatAsState(
                        targetValue = if (isSelected) 1.65f else 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        label = "dock_weight_$i"
                    )

                    Box(
                        modifier = Modifier
                            .weight(itemWeight)
                            .height(44.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                if (isSelected) {
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            PrimaryGreen.copy(alpha = 0.32f),
                                            SecondaryMint.copy(alpha = 0.20f)
                                        )
                                    )
                                } else {
                                    Brush.horizontalGradient(
                                        colors = listOf(Color.Transparent, Color.Transparent)
                                    )
                                }
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                moreExpanded = false
                                onSelectTab(i)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            ) {
                                Icon(
                                    imageVector = t.first,
                                    contentDescription = t.second,
                                    modifier = Modifier.size(if (isSelected) 20.dp else 19.dp),
                                    tint = if (isSelected) {
                                        if (isDark) SecondaryMint else PrimaryGreenDark
                                    } else {
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f)
                                    }
                                )
                                AnimatedVisibility(
                                    visible = isSelected,
                                    enter = fadeIn(tween(180)) + expandHorizontally(tween(180)),
                                    exit = fadeOut(tween(100)) + shrinkHorizontally(tween(100))
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = t.second,
                                            color = if (isDark) Color.White else PrimaryGreenDark,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            AnimatedVisibility(
                                visible = isSelected,
                                enter = fadeIn(tween(200)) + scaleIn(tween(200)),
                                exit = fadeOut(tween(100)) + scaleOut(tween(100))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 3.dp)
                                        .width(16.dp)
                                        .height(2.5.dp)
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(SecondaryMint)
                                )
                            }
                        }
                    }
                }

                // 5.º Slot Inteligente: Mostra a aba secundária ativa (Notícias / Simular / Conta) ou o botão "Mais"
                val isMoreHighlighted = isSecondarySelected || moreExpanded
                val moreWeight by animateFloatAsState(
                    targetValue = if (isMoreHighlighted) 1.75f else 1.05f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "dock_more_weight"
                )
                val moreIcon = when {
                    moreExpanded -> Icons.Default.Close
                    isSecondarySelected && activeSecondaryTab != null -> activeSecondaryTab.first
                    else -> Icons.Default.Apps
                }
                val moreLabel = when {
                    moreExpanded -> "Fechar"
                    isSecondarySelected && activeSecondaryTab != null -> activeSecondaryTab.second
                    else -> "Mais"
                }

                Box(
                    modifier = Modifier
                        .weight(moreWeight)
                        .height(44.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            if (isMoreHighlighted) {
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        PrimaryGreen.copy(alpha = 0.34f),
                                        SecondaryMint.copy(alpha = 0.22f)
                                    )
                                )
                            } else {
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                                    )
                                )
                            }
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            moreExpanded = !moreExpanded
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        ) {
                            Icon(
                                imageVector = moreIcon,
                                contentDescription = moreLabel,
                                modifier = Modifier.size(19.dp),
                                tint = if (isMoreHighlighted) {
                                    if (isDark) SecondaryMint else PrimaryGreenDark
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                }
                            )
                            AnimatedVisibility(
                                visible = isMoreHighlighted,
                                enter = fadeIn(tween(180)) + expandHorizontally(tween(180)),
                                exit = fadeOut(tween(100)) + shrinkHorizontally(tween(100))
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = moreLabel,
                                        color = if (isDark) Color.White else PrimaryGreenDark,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1
                                    )
                                    if (!moreExpanded && isSecondarySelected) {
                                        Spacer(Modifier.width(2.dp))
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowUp,
                                            contentDescription = "Abrir menu",
                                            tint = SecondaryMint,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                        AnimatedVisibility(
                            visible = isSecondarySelected && !moreExpanded,
                            enter = fadeIn(tween(200)) + scaleIn(tween(200)),
                            exit = fadeOut(tween(100)) + scaleOut(tween(100))
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 3.dp)
                                    .width(16.dp)
                                    .height(2.5.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(SecondaryMint)
                            )
                        }
                    }
                }
            }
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
            text = "Energia Renovável Inteligente",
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
                    Toast.makeText(ctx, "Autenticação falhou: $errString", Toast.LENGTH_SHORT).show()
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

@Composable
fun KaliA51SealOverlay(vm: VeraWattViewModel) {
    val ctx = LocalContext.current
    val pulseTransition = rememberInfiniteTransition(label = "kali_seal_pulse")
    val haloScale by pulseTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "haloScale"
    )
    val crimson = Color(0xFFC81D4E)
    val rose = Color(0xFFFF9EB5)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF3B081A), Color(0xFF14080E), Color(0xFF07060A))
                )
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = Color(0xFF180A12).copy(alpha = 0.95f),
            border = BorderStroke(1.3.dp, crimson.copy(alpha = 0.65f)),
            shadowElevation = 28.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "✦ III · PROTOCOLO DAMSELETTE ✦",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.4.sp,
                    color = rose
                )
                Spacer(Modifier.height(18.dp))
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .scale(haloScale)
                        .clip(CircleShape)
                        .background(crimson.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF280B18),
                        border = BorderStroke(1.5.dp, crimson),
                        modifier = Modifier.size(72.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "Bloqueado por Kali A51",
                                tint = rose,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    text = "BLOQUEADO POR KALI",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.2.sp,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (vm.isKaliLocked) {
                        "Véu Escarlate da Damselette · Santuário Selado"
                    } else {
                        "Modo Rigoroso · BinaOS Inalcançável"
                    },
                    fontSize = 13.sp,
                    color = Color(0xFFB8AEB6),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(18.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = crimson.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, crimson.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "MOTIVO DO BLOQUEIO",
                            fontSize = 10.sp,
                            letterSpacing = 1.8.sp,
                            fontWeight = FontWeight.Bold,
                            color = rose
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = vm.kaliLockReason.ifBlank { "Guardião Kali A51 bloqueou o acesso." },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.04f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Sentinela Kali A51",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                        Text(
                            text = if (vm.isKaliOnline) "Ativo (Modo Rigoroso)" else "Offline / Alerta",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (vm.isKaliOnline) Color(0xFF5EEAD4) else rose
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                if (vm.isKaliLocked) {
                    Button(
                        onClick = {
                            try {
                                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(vm.a51UnlockUrl)))
                            } catch (_: Exception) {
                                Toast.makeText(ctx, "Abre /a51-sec/unlock no Chrome do Nothing Phone.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = crimson),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Icon(Icons.Default.Fingerprint, contentDescription = null, tint = Color.White)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Desbloquear (Nothing Phone)",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }
                OutlinedButton(
                    onClick = { vm.checkA51SecurityStatus(manual = true) },
                    enabled = !vm.isCheckingSecurity,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    if (vm.isCheckingSecurity) {
                        CircularProgressIndicator(
                            color = rose,
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("A verificar BinaOS...", color = Color.White, fontSize = 13.sp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = rose, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Verificar Segurança Agora", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}
