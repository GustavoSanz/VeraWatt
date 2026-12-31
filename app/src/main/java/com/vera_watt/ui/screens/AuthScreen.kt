package com.vera_watt.ui.screens

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.vera_watt.R
import com.vera_watt.ui.theme.*
import com.vera_watt.viewmodel.VeraWattViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * Ecrã Principal de Autenticação e Registo com estética Dark Botanical Emerald & Glassmorphism.
 * Integra na mesma cápsula de vidro as abas "Entrar", "Criar Conta" e "Recuperar Palavra-passe".
 */
@Composable
fun AuthScreen(
    vm: VeraWattViewModel,
    initialTab: Int = 0,
    onLoginSucesso: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        BackgroundDark,
                        BackgroundDarkMid,
                        BackgroundDarkDeep
                    )
                )
            )
    ) {
        // Luzes radiais de ambiente equivalentes ao body.area-cliente-body::before do site
        Box(
            modifier = Modifier
                .size(320.dp)
                .offset(x = (-80).dp, y = (-60).dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(PrimaryGreen.copy(alpha = 0.16f), Color.Transparent)
                    ),
                    CircleShape
                )
        )
        Box(
            modifier = Modifier
                .size(280.dp)
                .align(Alignment.BottomEnd)
                .offset(x = 70.dp, y = 70.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(CyanAccent.copy(alpha = 0.12f), Color.Transparent)
                    ),
                    CircleShape
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Cabeçalho de Marca VeraWatt (Sem bolha opaca, limpo como no site)
            Image(
                painter = painterResource(id = R.drawable.verawatt_ativo2_4x),
                contentDescription = "Simbolo VeraWatt",
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(16.dp))
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Vera",
                    fontSize = 30.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                Text(
                    text = "Watt",
                    fontSize = 30.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = SecondaryMint
                )
            }
            Text(
                text = "Plataforma CleanTech • Gestão & Parceiros Solares",
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.65f),
                modifier = Modifier.padding(top = 4.dp, bottom = 24.dp)
            )

            // Cartão Glassmorphic Dinâmico (Entrar / Criar Conta / Recuperar)
            GlassAuthCard(
                vm = vm,
                initialTab = initialTab,
                showCloseButton = false,
                onClose = {},
                onSuccess = onLoginSucesso
            )
        }
    }
}

/**
 * Popup Modal de Autenticação / Registo em Glassmorphism.
 * Usado quando o utilizador clica no botão de Criar Conta / Aderir na Navbar inferior,
 * abrindo diretamente na aba "Criar Conta" sem erros de WebView.
 */
@Composable
fun VeraWattAuthPopupDialog(
    vm: VeraWattViewModel,
    initialTab: Int = 1,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xCC040C08))
                .clickable(onClick = onDismiss)
                .padding(horizontal = 18.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = false) {}
            ) {
                GlassAuthCard(
                    vm = vm,
                    initialTab = initialTab,
                    showCloseButton = true,
                    onClose = onDismiss,
                    onSuccess = onDismiss
                )
            }
        }
    }
}

@Composable
fun GlassAuthCard(
    vm: VeraWattViewModel,
    initialTab: Int = 0,
    showCloseButton: Boolean = false,
    onClose: () -> Unit = {},
    onSuccess: () -> Unit
) {
    // 0 = Entrar, 1 = Criar Conta, 2 = Recuperar Palavra-passe
    var activeTab by remember { mutableIntStateOf(initialTab) }

    var nome by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    var aCarregar by remember { mutableStateOf(false) }
    var mensagemErro by remember { mutableStateOf("") }
    var mensagemSucesso by remember { mutableStateOf("") }

    val ctx = LocalContext.current

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ),
        shape = RoundedCornerShape(28.dp),
        color = Color(0xFF0D1D15).copy(alpha = 0.92f),
        border = BorderStroke(1.5.dp, SecondaryMint.copy(alpha = 0.35f)),
        shadowElevation = 24.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
        ) {
            // Topo do Popup: Seletor de Abas estilo Cápsula Glassmorphic + Botão Fechar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val tabs = listOf("Entrar", "Criar Conta")
                        tabs.forEachIndexed { idx, label ->
                            val selected = (activeTab == idx) || (activeTab == 2 && idx == 0)
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (selected) PrimaryGreen else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(50))
                                    .clickable {
                                        activeTab = idx
                                        mensagemErro = ""
                                        mensagemSucesso = ""
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        color = if (selected) Color.White else Color.White.copy(alpha = 0.7f),
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    }
                }

                if (showCloseButton) {
                    Spacer(Modifier.width(10.dp))
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Fechar",
                            tint = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            // Título e Subtítulo Dinâmicos conforme a Aba
            val titulo = when (activeTab) {
                1 -> "Criar Nova Conta"
                2 -> "Recuperar Palavra-passe"
                else -> "Aceder à VeraWatt"
            }
            val subtitulo = when (activeTab) {
                1 -> "Junta-te à rede sustentável VeraWatt e recebe notificações no teu e-mail."
                2 -> "Introduz o teu e-mail associado à conta VeraWatt para receberes o link de redefinição."
                else -> "Gere a tua energia, dispositivos Smart Things e faturas."
            }

            Text(
                text = titulo,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitulo,
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.68f),
                lineHeight = 18.sp
            )

            // Alertas de Erro ou Sucesso em Vidro
            AnimatedVisibility(visible = mensagemErro.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = DangerRed.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = Color(0xFFFCA5A5),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = mensagemErro,
                            color = Color(0xFFFCA5A5),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            AnimatedVisibility(visible = mensagemSucesso.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PrimaryGreen.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, SecondaryMint.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = SecondaryMint,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = mensagemSucesso,
                            color = EmeraldLight,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            val fieldColors = OutlinedTextFieldDefaults.colors(
                unfocusedTextColor = Color.White,
                focusedTextColor = Color.White,
                unfocusedContainerColor = Color.White.copy(alpha = 0.04f),
                focusedContainerColor = Color.White.copy(alpha = 0.07f),
                unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                focusedBorderColor = SecondaryMint,
                cursorColor = SecondaryMint
            )

            // Campo Nome (Apenas em Criar Conta)
            AnimatedVisibility(visible = activeTab == 1) {
                Column {
                    OutlinedTextField(
                        value = nome,
                        onValueChange = { nome = it },
                        label = { Text("Nome Completo", color = Color.White.copy(alpha = 0.6f)) },
                        leadingIcon = {
                            Icon(Icons.Default.Person, contentDescription = null, tint = SecondaryMint)
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }

            // Campo E-mail (Comum às 3 abas)
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("E-mail da Conta", color = Color.White.copy(alpha = 0.6f)) },
                leadingIcon = {
                    Icon(Icons.Default.Email, contentDescription = null, tint = SecondaryMint)
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors
            )

            // Campo Password (Entrar e Criar Conta)
            AnimatedVisibility(visible = activeTab != 2) {
                Column {
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Palavra-passe", color = Color.White.copy(alpha = 0.6f)) },
                        leadingIcon = {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = SecondaryMint)
                        },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "Mostrar Palavra-passe",
                                    tint = Color.White.copy(alpha = 0.6f)
                                )
                            }
                        },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors
                    )
                }
            }

            // Confirmar Password (Apenas em Criar Conta)
            AnimatedVisibility(visible = activeTab == 1) {
                Column {
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = { Text("Confirmar Palavra-passe", color = Color.White.copy(alpha = 0.6f)) },
                        leadingIcon = {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = SecondaryMint)
                        },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors
                    )
                }
            }

            // Link "Esqueci a palavra-passe" na aba de Login
            if (activeTab == 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    TextButton(
                        onClick = {
                            activeTab = 2
                            mensagemErro = ""
                            mensagemSucesso = ""
                        },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = "Esqueci a palavra-passe",
                            color = SecondaryMint,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(18.dp))
            }

            // Botão Principal de Submissão (Entrar / Registar / Recuperar)
            Button(
                onClick = {
                    mensagemErro = ""
                    mensagemSucesso = ""

                    when (activeTab) {
                        0 -> {
                            // LOGIN
                            if (email.isBlank() || password.isBlank()) {
                                mensagemErro = "Preencha o e-mail e a palavra-passe."
                                return@Button
                            }
                            aCarregar = true
                            CoroutineScope(Dispatchers.IO).launch {
                                try {
                                    val payload = JSONObject().apply {
                                        put("email", email.trim())
                                        put("password", password)
                                    }.toString()
                                    val body = payload.toRequestBody("application/json; charset=utf-8".toMediaType())
                                    val req = okhttp3.Request.Builder()
                                        .url("${vm.baseServerUrl}/api_login.php")
                                        .post(body)
                                        .build()
                                    val resp = okhttp3.OkHttpClient().newCall(req).execute()
                                    val respText = resp.body?.string()

                                    withContext(Dispatchers.Main) {
                                        aCarregar = false
                                        if (resp.code == 423) {
                                            vm.activateKaliLockFromBody(respText)
                                            mensagemErro = "BLOQUEADO POR KALI // Serviço selado."
                                        } else if (respText != null) {
                                            val json = JSONObject(respText)
                                            if (json.optBoolean("sucesso", false)) {
                                                val u = json.optJSONObject("utilizador")
                                                val id = u?.optInt("id_utilizador", 1) ?: 1
                                                val nomeUser = u?.optString("nome", "Cliente") ?: "Cliente"
                                                val role = u?.optString("tipo_utilizador", "cliente") ?: "cliente"
                                                val pts = u?.optInt("eco_pontos", 0) ?: 0
                                                val verif = u?.optBoolean("conta_verificada", false) ?: false
                                                val sToken = u?.optString("smart_token", "") ?: ""
                                                val nifStr = u?.optString("nif", "") ?: ""
                                                val cEmp = u?.optString("contrato_empresa", "") ?: ""
                                                val cTar = u?.optString("contrato_tarifa", "") ?: ""
                                                val cTp = u?.optString("contrato_tipo", "") ?: ""
                                                val cKwh = u?.optString("contrato_preco_kwh", "") ?: ""
                                                val cDia = u?.optString("contrato_potencia_dia", "") ?: ""
                                                val cFidel = u?.optInt("contrato_fidelizacao_meses", 0) ?: 0
                                                val cFim = u?.optString("contrato_data_fim", "") ?: ""
                                                val nPain = u?.optInt("num_paineis", 0) ?: 0
                                                val pKva = u?.optDouble("potencia_kva", 4.60) ?: 4.60

                                                vm.saveUserData(
                                                    id = id,
                                                    nome = nomeUser,
                                                    email = email.trim(),
                                                    role = role,
                                                    pontos = pts,
                                                    verificada = verif,
                                                    tokenSmart = sToken,
                                                    nif = nifStr,
                                                    contratoEmp = cEmp,
                                                    contratoTar = cTar,
                                                    contratoTp = cTp,
                                                    contratoKwh = cKwh,
                                                    contratoDia = cDia,
                                                    contratoFidel = cFidel,
                                                    contratoFim = cFim,
                                                    numPaineis = nPain,
                                                    potenciaKva = pKva
                                                )
                                                vm.saveLoginSession(true)
                                                Toast.makeText(ctx, "Bem-vindo, $nomeUser!", Toast.LENGTH_SHORT).show()
                                                onSuccess()
                                            } else {
                                                mensagemErro = json.optString("erro", "Credenciais inválidas.")
                                            }
                                        } else {
                                            mensagemErro = "Sem resposta do servidor."
                                        }
                                    }
                                } catch (e: Exception) {
                                    vm.checkA51SecurityStatus()
                                    withContext(Dispatchers.Main) {
                                        aCarregar = false
                                        mensagemErro = "BinaOS inacessível. Em Modo Rigoroso Kali A51 é obrigatório estar ligado ao servidor."
                                    }
                                }
                            }
                        }

                        1 -> {
                            // REGISTO NATIVO
                            if (nome.isBlank() || email.isBlank() || password.isBlank()) {
                                mensagemErro = "Preencha todos os campos obrigatórios."
                                return@Button
                            }
                            if (password.length < 6) {
                                mensagemErro = "A palavra-passe deve ter pelo menos 6 caracteres."
                                return@Button
                            }
                            if (password != confirmPassword) {
                                mensagemErro = "A confirmação da palavra-passe não coincide."
                                return@Button
                            }
                            aCarregar = true
                            CoroutineScope(Dispatchers.IO).launch {
                                try {
                                    val payload = JSONObject().apply {
                                        put("nome", nome.trim())
                                        put("email", email.trim())
                                        put("password", password)
                                    }.toString()
                                    val body = payload.toRequestBody("application/json; charset=utf-8".toMediaType())
                                    val req = okhttp3.Request.Builder()
                                        .url("${vm.baseServerUrl}/api_register.php")
                                        .post(body)
                                        .build()
                                    val resp = okhttp3.OkHttpClient().newCall(req).execute()
                                    val respText = resp.body?.string()

                                    withContext(Dispatchers.Main) {
                                        aCarregar = false
                                        if (resp.code == 423) {
                                            vm.activateKaliLockFromBody(respText)
                                            mensagemErro = "BLOQUEADO POR KALI // Registos suspensos."
                                        } else if (respText != null) {
                                            val json = JSONObject(respText)
                                            if (json.optBoolean("sucesso", false)) {
                                                val u = json.optJSONObject("utilizador")
                                                val id = u?.optInt("id_utilizador", 1) ?: 1
                                                val nomeUser = u?.optString("nome", nome.trim()) ?: nome.trim()
                                                val role = u?.optString("tipo_utilizador", "cliente") ?: "cliente"
                                                val sToken = u?.optString("smart_token", "") ?: ""

                                                vm.saveUserData(
                                                    id = id,
                                                    nome = nomeUser,
                                                    email = email.trim(),
                                                    role = role,
                                                    pontos = 0,
                                                    verificada = false,
                                                    tokenSmart = sToken
                                                )
                                                vm.saveLoginSession(true)
                                                Toast.makeText(
                                                    ctx,
                                                    "Conta criada! E-mail de boas-vindas enviado para ${email.trim()}.",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                                onSuccess()
                                            } else {
                                                mensagemErro = json.optString("erro", "Nao foi possivel criar a conta.")
                                            }
                                        } else {
                                            mensagemErro = "Erro ao comunicar com o servidor de registo."
                                        }
                                    }
                                } catch (e: Exception) {
                                    vm.checkA51SecurityStatus()
                                    withContext(Dispatchers.Main) {
                                        aCarregar = false
                                        mensagemErro = "Servidor BinaOS inalcançável — registo bloqueado pelo Modo Rigoroso Kali A51."
                                    }
                                }
                            }
                        }

                        2 -> {
                            // RECUPERAR PALAVRA-PASSE
                            if (email.isBlank()) {
                                mensagemErro = "Introduza o e-mail associado a sua conta."
                                return@Button
                            }
                            aCarregar = true
                            CoroutineScope(Dispatchers.IO).launch {
                                try {
                                    val payload = JSONObject().apply {
                                        put("email", email.trim())
                                    }.toString()
                                    val body = payload.toRequestBody("application/json; charset=utf-8".toMediaType())
                                    val req = okhttp3.Request.Builder()
                                        .url("${vm.baseServerUrl}/process_recuperar_senha.php")
                                        .post(body)
                                        .build()
                                    val resp = okhttp3.OkHttpClient().newCall(req).execute()
                                    val respText = resp.body?.string()

                                    withContext(Dispatchers.Main) {
                                        aCarregar = false
                                        if (resp.code == 423) {
                                            vm.activateKaliLockFromBody(respText)
                                            mensagemErro = "BLOQUEADO POR KALI // Recuperação suspensa."
                                        } else if (respText != null) {
                                            val json = JSONObject(respText)
                                            if (json.optBoolean("sucesso", false)) {
                                                mensagemSucesso = json.optString(
                                                    "mensagem",
                                                    "Enviamos as instrucoes de recuperacao para o seu e-mail!"
                                                )
                                            } else {
                                                mensagemErro = json.optString("mensagem", "Nao foi possivel enviar o e-mail.")
                                            }
                                        } else {
                                            mensagemErro = "Sem resposta do servidor BinaOS."
                                        }
                                    }
                                } catch (e: Exception) {
                                    vm.checkA51SecurityStatus()
                                    withContext(Dispatchers.Main) {
                                        aCarregar = false
                                        mensagemErro = "BinaOS inacessível — pedido de recuperação bloqueado pelo Modo Rigoroso."
                                    }
                                }
                            }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen),
                enabled = !aCarregar
            ) {
                if (aCarregar) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp
                    )
                } else {
                    val btnLabel = when (activeTab) {
                        1 -> "Registar e Ativar Conta"
                        2 -> "Enviar Link de Recuperação"
                        else -> "Entrar na Área de Cliente"
                    }
                    Text(
                        text = btnLabel,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }

            if (activeTab == 2) {
                Spacer(Modifier.height(10.dp))
                TextButton(
                    onClick = {
                        activeTab = 0
                        mensagemErro = ""
                        mensagemSucesso = ""
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        tint = SecondaryMint,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Voltar ao Início de Sessão",
                        color = SecondaryMint,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}
