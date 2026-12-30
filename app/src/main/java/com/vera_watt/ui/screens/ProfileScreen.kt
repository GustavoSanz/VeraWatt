package com.vera_watt.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.vera_watt.ui.theme.*
import com.vera_watt.viewmodel.VeraWattViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

@Composable
fun ProfileScreen(vm: VeraWattViewModel, onLogout: () -> Unit) {
    val context = LocalContext.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    var alertsFaturas by remember { mutableStateOf(true) }
    var alertsSolar by remember { mutableStateOf(true) }
    var showPaymentDialog by remember { mutableStateOf(false) }
    var showSupportModal by remember { mutableStateOf(false) }
    var showContractsModal by remember { mutableStateOf(false) }

    val glassColor = if (isDark) Color.White.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.85f)
    val glassBorder = BorderStroke(
        1.dp,
        if (isDark) SecondaryMint.copy(alpha = 0.22f) else PrimaryGreen.copy(alpha = 0.25f)
    )

    if (showPaymentDialog) {
        Dialog(onDismissRequest = { showPaymentDialog = false }) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(550.dp),
                shape = RoundedCornerShape(22.dp),
                color = Color.Transparent
            ) {
                AndroidView(factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        setBackgroundColor(0)
                        addJavascriptInterface(WebAppInterface { card ->
                            post {
                                vm.updatePaymentMethod(card)
                                showPaymentDialog = false
                            }
                        }, "Android")
                        loadUrl("file:///android_asset/payment.html")
                    }
                })
            }
        }
    }

    if (showSupportModal) {
        SupportTicketDialog(
            vm = vm,
            onDismiss = { showSupportModal = false }
        )
    }

    if (showContractsModal) {
        Dialog(
            onDismissRequest = { showContractsModal = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                    ContratosScreen(vm = vm, onContractAssociated = { showContractsModal = false })
                    IconButton(
                        onClick = { showContractsModal = false },
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Fechar", tint = MaterialTheme.colorScheme.onBackground)
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Definições da Conta",
            fontSize = 26.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 4.dp)
        )

        // 1. Cartão de Identidade, Eco-Pontos e Verificação (Alinhado com definicoes.php)
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = glassColor,
            border = glassBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val initial = (vm.userName.trim().firstOrNull()?.uppercaseChar() ?: 'V').toString()
                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .clip(CircleShape)
                            .background(PrimaryGreen.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = initial,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = SecondaryMint
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (vm.userName.isNotEmpty()) vm.userName else "Cliente VeraWatt",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (vm.userEmail.isNotEmpty()) vm.userEmail else "cliente@verawatt.pt",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val isAdmin = vm.isAdminUser
                            val isDemo = vm.userRole.equals("demo", ignoreCase = true)
                            val badgeColor = when {
                                isAdmin -> CyanAccent
                                isDemo -> Color(0xFF8B5CF6)
                                else -> PrimaryGreen
                            }
                            val badgeText = when {
                                isAdmin -> "Administrador"
                                isDemo -> "Modo Demo"
                                else -> "Cliente Ativo"
                            }
                            Surface(
                                color = badgeColor.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = badgeText,
                                    color = badgeColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }

                            Surface(
                                color = PrimaryGreen.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, SecondaryMint.copy(alpha = 0.4f)),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "${vm.ecoPontos} Eco-Pontos",
                                    color = SecondaryMint,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
                Spacer(Modifier.height(12.dp))

                // Estado de Verificação de Conta
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (vm.contaVerificada) Icons.Default.Verified else Icons.Default.MarkEmailUnread,
                            contentDescription = null,
                            tint = if (vm.contaVerificada) SecondaryMint else TertiaryWarm,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (vm.contaVerificada) "Identidade Verificada" else "Verificação Pendente (+50 pts)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (vm.contaVerificada) SecondaryMint else TertiaryWarm
                        )
                    }
                    if (!vm.contaVerificada) {
                        TextButton(
                            onClick = {
                                vm.contaVerificada = true
                                vm.ecoPontos += 50
                                Toast.makeText(
                                    context,
                                    "Conta verificada! +50 Eco-Pontos creditados.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("Verificar Agora", color = SecondaryMint, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // 2. Acesso Exclusivo Back-Office Administrador (Para Gustavo e Lucas)
        if (vm.isAdminUser) {
            ProfileSection(title = "Administração & Back-Office", glassColor = glassColor, glassBorder = glassBorder) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = CyanAccent)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Painel Back-Office VeraWatt",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Gerir tickets de suporte, faturas e Eco-Pontos",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("${vm.baseServerUrl}/admin.php"))
                                context.startActivity(intent)
                            } catch (e: Exception) {
                                Toast.makeText(context, "Erro ao abrir Back-Office", Toast.LENGTH_SHORT).show()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.5f))
                    ) {
                        Text("Abrir Admin", color = CyanAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 2.5 Contrato de Energia & Comercializadora (Mudar comercializadora ou associar NIF)
        ProfileSection(title = "Contrato de Energia & NIF", glassColor = glassColor, glassBorder = glassBorder) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (vm.hasActiveEnergyContract) {
                    Text(
                        text = "${vm.contratoEmpresa} — ${vm.contratoTarifa}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = SecondaryMint
                    )
                    Text(
                        text = "NIF ${vm.userNif} • ${vm.contratoPrecoKwh} EUR/kWh • " +
                            if (vm.contratoEmFidelidade) "Fidelizado (${vm.contratoDiasRestantes} dias)" else "Sem fidelização",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                    )
                } else {
                    Text(
                        text = "Sem comercializadora associada à conta e NIF",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = TertiaryWarm
                    )
                    Text(
                        text = "Compara tarifas semanais (ERSE/OMIE/Selectra) e associa o teu contrato.",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    )
                }
                Button(
                    onClick = { showContractsModal = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
                ) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (vm.hasActiveEnergyContract) "Mudar de Comercializadora" else "Escolher Comercializadora",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 3. Apoio ao Cliente & Tickets de Suporte (Com Resposta Automática por E-mail)
        ProfileSection(title = "Apoio ao Cliente & Suporte", glassColor = glassColor, glassBorder = glassBorder) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.SupportAgent, contentDescription = null, tint = SecondaryMint)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Centro de Suporte e Tickets",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Gera um token VW-SUP e recebe confirmação no e-mail",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                        )
                    }
                }
                Button(
                    onClick = { showSupportModal = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
                ) {
                    Text("Abrir Ticket", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 4. Ecossistema Smart Things API Token
        ProfileSection(title = "Chave API Smart Things", glassColor = glassColor, glassBorder = glassBorder) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Key, contentDescription = null, tint = SecondaryMint)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Token de Sincronização Multi-Marca",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                        )
                        Text(
                            text = vm.smartToken,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = SecondaryMint
                        )
                    }
                }
                IconButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("SmartToken", vm.smartToken))
                        Toast.makeText(context, "Chave Smart Things copiada!", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copiar Token", tint = SecondaryMint)
                }
            }
        }

        // 5. Contrato & Pagamentos
        ProfileSection(title = "Contrato & Pagamentos", glassColor = glassColor, glassBorder = glassBorder) {
            ProfileItemRow(icon = Icons.Default.ElectricBolt, label = "Potência contratada", value = "6.9 kVA (Bi-Horária)")
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 10.dp),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showPaymentDialog = true },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    ProfileItemRow(
                        icon = Icons.Default.CreditCard,
                        label = "Método de Pagamento",
                        value = if (vm.paymentMethod.isEmpty()) "Configurar Cartão / MB WAY" else vm.paymentMethod
                    )
                }
                IconButton(onClick = { showPaymentDialog = true }) {
                    Icon(Icons.Default.Edit, contentDescription = "Editar Pagamento", tint = SecondaryMint)
                }
            }
        }

        // 6. Segurança & Notificações por E-mail
        ProfileSection(title = "Segurança & Notificações E-mail", glassColor = glassColor, glassBorder = glassBorder) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                ) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null, tint = SecondaryMint)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Desbloqueio por Biometria",
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Switch(
                    checked = vm.autoBiometric,
                    onCheckedChange = { vm.toggleAutoBiometric(it) },
                    colors = SwitchDefaults.colors(checkedTrackColor = PrimaryGreen)
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                ) {
                    Icon(Icons.Default.MarkEmailRead, contentDescription = null, tint = SecondaryMint)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Notificar Fatura Mensal por E-mail",
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Switch(
                    checked = alertsFaturas,
                    onCheckedChange = { alertsFaturas = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = PrimaryGreen)
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                ) {
                    Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = SecondaryMint)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Alertas de Pico Solar e Standby",
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Switch(
                    checked = alertsSolar,
                    onCheckedChange = { alertsSolar = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = PrimaryGreen)
                )
            }
        }

        LaunchedEffect(vm.updateCheckedFeedback) {
            vm.updateCheckedFeedback?.let {
                Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
                vm.updateCheckedFeedback = null
            }
        }

        // 7. Sistema & Versão
        ProfileSection(title = "Sistema & Versão", glassColor = glassColor, glassBorder = glassBorder) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Versão da App",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        "v${com.vera_watt.AppVersion.NAME} (Build ${com.vera_watt.AppVersion.CODE})",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    )
                }
                if (vm.isCheckingUpdate) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), color = SecondaryMint, strokeWidth = 2.dp)
                } else {
                    TextButton(onClick = { vm.checkForUpdates(manual = true) }) {
                        Text("Verificar Atualizações", color = SecondaryMint, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 10.dp),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
            )
            ProfileItemRow(
                icon = Icons.Default.Dns,
                label = "Infraestrutura BinaOS",
                value = "bina-server.taila8ef3d.ts.net"
            )
            Spacer(Modifier.height(8.dp))
            ProfileItemRow(
                icon = Icons.Default.Shield,
                label = "Guardião Kali A51",
                value = if (vm.isKaliOnline) "Sentinela Ativa · Modo Rigoroso" else "Sentinela em Aviso"
            )
        }

        Button(
            onClick = onLogout,
            colors = ButtonDefaults.buttonColors(
                containerColor = DangerRed.copy(alpha = 0.16f),
                contentColor = Color(0xFFFCA5A5)
            ),
            border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.4f)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
        ) {
            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sair")
            Spacer(Modifier.width(8.dp))
            Text("Terminar Sessão", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }

        Spacer(Modifier.height(110.dp))
    }
}

@Composable
fun SupportTicketDialog(vm: VeraWattViewModel, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var assunto by remember { mutableStateOf("Duvida sobre Faturacao / Smart Things") }
    var mensagem by remember { mutableStateOf("") }
    var aEnviar by remember { mutableStateOf(false) }
    var tokenGerado by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = Color(0xFF0D221C).copy(alpha = 0.96f),
            border = BorderStroke(1.5.dp, SecondaryMint.copy(alpha = 0.4f)),
            shadowElevation = 24.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(PrimaryGreen.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.SupportAgent, contentDescription = null, tint = SecondaryMint)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Apoio ao Cliente", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Color.White)
                            Text("Resposta automatica e acompanhamento", fontSize = 11.sp, color = Color.White.copy(alpha = 0.65f))
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Fechar", tint = Color.White)
                    }
                }

                if (tokenGerado.isNotEmpty()) {
                    Surface(
                        color = PrimaryGreen.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, SecondaryMint.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SecondaryMint, modifier = Modifier.size(34.dp))
                            Spacer(Modifier.height(8.dp))
                            Text("Ticket Registado com Sucesso!", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 16.sp)
                            Spacer(Modifier.height(4.dp))
                            Text("Codigo: $tokenGerado", fontWeight = FontWeight.ExtraBold, color = SecondaryMint, fontSize = 15.sp)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Enviamos uma confirmacao automatica para o teu e-mail e o pedido ja se encontra no Back-Office.",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                        }
                    }
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Concluir", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                } else {
                    val fieldColors = OutlinedTextFieldDefaults.colors(
                        unfocusedTextColor = Color.White,
                        focusedTextColor = Color.White,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                        focusedBorderColor = SecondaryMint
                    )

                    OutlinedTextField(
                        value = assunto,
                        onValueChange = { assunto = it },
                        label = { Text("Assunto do Pedido", color = Color.White.copy(alpha = 0.6f)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors
                    )

                    OutlinedTextField(
                        value = mensagem,
                        onValueChange = { mensagem = it },
                        label = { Text("Descreve a tua questao...", color = Color.White.copy(alpha = 0.6f)) },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors
                    )

                    Button(
                        onClick = {
                            if (mensagem.isBlank()) {
                                Toast.makeText(ctx, "Escreva a sua mensagem antes de enviar.", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            aEnviar = true
                            val nomeEnvio = if (vm.userName.isNotEmpty()) vm.userName else "Cliente VeraWatt"
                            val emailEnvio = if (vm.userEmail.isNotEmpty()) vm.userEmail else "cliente@verawatt.pt"

                            CoroutineScope(Dispatchers.IO).launch {
                                try {
                                    val payload = JSONObject().apply {
                                        put("nome", nomeEnvio)
                                        put("email", emailEnvio)
                                        put("assunto", assunto)
                                        put("mensagem", mensagem)
                                    }.toString()
                                    val body = payload.toRequestBody("application/json; charset=utf-8".toMediaType())
                                    val req = okhttp3.Request.Builder()
                                        .url("${vm.baseServerUrl}/process_suporte.php")
                                        .post(body)
                                        .build()
                                    val resp = okhttp3.OkHttpClient().newCall(req).execute()
                                    val respStr = resp.body?.string()

                                    withContext(Dispatchers.Main) {
                                        aEnviar = false
                                        if (resp.code == 423) {
                                            vm.activateKaliLockFromBody(respStr)
                                            onDismiss()
                                        } else if (resp.isSuccessful && respStr != null) {
                                            val json = JSONObject(respStr)
                                            tokenGerado = json.optString("token", "VW-SUP-261103-A8F2")
                                        } else {
                                            Toast.makeText(ctx, "Erro do servidor ao criar ticket.", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                } catch (e: Exception) {
                                    vm.checkA51SecurityStatus()
                                    withContext(Dispatchers.Main) {
                                        aEnviar = false
                                        Toast.makeText(ctx, "BinaOS inacessível no momento.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        },
                        enabled = !aEnviar,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        if (aEnviar) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Enviar Pedido de Suporte", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileSection(
    title: String,
    glassColor: Color,
    glassBorder: BorderStroke,
    content: @Composable ColumnScope.() -> Unit
) {
    Column {
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = SecondaryMint,
            modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)
        )
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = glassColor,
            border = glassBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                content()
            }
        }
    }
}

@Composable
fun ProfileItemRow(icon: ImageVector, label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = SecondaryMint)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
            Text(value, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

class WebAppInterface(private val onPaymentSuccess: (String) -> Unit) {
    @JavascriptInterface
    fun paymentComplete(cardNumber: String) {
        onPaymentSuccess(cardNumber)
    }
}
