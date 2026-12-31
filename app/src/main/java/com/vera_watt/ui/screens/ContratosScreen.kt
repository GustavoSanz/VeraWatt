package com.vera_watt.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vera_watt.model.EnergyOffer
import com.vera_watt.ui.theme.*
import com.vera_watt.viewmodel.VeraWattViewModel

@Composable
fun ContratosScreen(
    vm: VeraWattViewModel,
    onContractAssociated: (() -> Unit)? = null
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val ctx = LocalContext.current
    var nifInput by remember(vm.userNif) { mutableStateOf(vm.userNif) }
    var activeFilter by remember { mutableStateOf("todas") } // todas | sem_fidel | verde | indexada
    var pendingFidelityConfirmOffer by remember { mutableStateOf<EnergyOffer?>(null) }
    var pendingFidelityMsg by remember { mutableStateOf("") }

    // Questionário + Painéis & Potência (movido da configuração inicial para o Contrato de Energia)
    var qPerfil by remember { mutableStateOf("3_4_pessoas") }
    var qHorario by remember { mutableStateOf("todo_dia") }
    var qPrioridade by remember { mutableStateOf("economizar") }
    var selectedPanels by remember(vm.configuredPanels) { mutableIntStateOf(vm.configuredPanels) }
    var selectedKva by remember(vm.contratoPotenciaKva) { mutableDoubleStateOf(vm.contratoPotenciaKva) }

    LaunchedEffect(vm.userId, vm.smartToken) {
        if (vm.energyOffers.isEmpty()) {
            vm.fetchEnergyOffers(false)
        }
        vm.fetchMyContract()
    }

    val glassColor = if (isDark) Color.White.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.85f)
    val glassBorder = BorderStroke(
        1.dp,
        if (isDark) SecondaryMint.copy(alpha = 0.22f) else PrimaryGreen.copy(alpha = 0.25f)
    )

    val filteredOffers = remember(vm.energyOffers.toList(), activeFilter) {
        vm.energyOffers.filter { o ->
            when (activeFilter) {
                "sem_fidel" -> o.fidelizacaoMeses == 0
                "verde" -> o.energiaVerde
                "indexada" -> o.tipoTarifa.contains("Index", ignoreCase = true)
                else -> true
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Comercializadoras & Contrato",
                    fontSize = 23.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Preços reais semanais (ERSE, OMIE PT e Selectra) + Assistente IA Ollama.",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                )
            }
            IconButton(
                onClick = { vm.fetchEnergyOffers(true) },
                enabled = !vm.isLoadingOffers
            ) {
                if (vm.isLoadingOffers) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = SecondaryMint)
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = "Atualizar", tint = SecondaryMint)
                }
            }
        }

        // Transparência Semanal & OMIE
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = CyanAccent.copy(alpha = 0.11f),
            border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (vm.offersLastSync.isNotBlank())
                        "SYNC SEMANAL: ${vm.offersLastSync.take(10)} • PRÓX.: ${vm.offersNextSync.take(10)}"
                    else "A SINCRONIZAR FONTES REAIS...",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = CyanAccent,
                    letterSpacing = 0.6.sp
                )
                if (vm.omieSpotEurKwh != null) {
                    Text(
                        text = "OMIE Portugal (Spotpuls): ${"%.4f".format(vm.omieSpotEurKwh)} EUR/kWh" +
                            (vm.omieTodayCent?.let { " • Média hoje ${"%.2f".format(it)} ct" } ?: ""),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "Base: ${vm.offersConsumoRefKwh.toInt()} kWh/mês${if (vm.offersConsumoBaseReal) " (o teu consumo real)" else " (perfil referência PT)"} • Preços base s/ IVA.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
        }

        // Assistente IA Ollama + Configuração de Painéis Solares & Potência do Contrato
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = glassColor,
            border = BorderStroke(1.2.dp, CyanAccent.copy(alpha = 0.42f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Assistente IA • Plano & Painéis",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Surface(shape = RoundedCornerShape(50), color = CyanAccent.copy(alpha = 0.16f)) {
                        Text(
                            text = "Ollama IA",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = CyanAccent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                Text(
                    text = "1. Perfil da habitação & consumo:",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = SecondaryMint
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "1_2_pessoas" to "1-2 Pess.",
                        "3_4_pessoas" to "3-4 Pess.",
                        "5_ou_ve" to "5+ / VE"
                    ).forEach { (k, lbl) ->
                        FilterChip(
                            selected = qPerfil == k,
                            onClick = { qPerfil = k },
                            label = { Text(lbl, fontSize = 10.5.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Text(
                    text = "2. Quando consomes mais eletricidade?",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = SecondaryMint
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "todo_dia" to "Todo o Dia",
                        "dia_solar" to "De Dia",
                        "noite_fim_semana" to "Noite/FDS"
                    ).forEach { (k, lbl) ->
                        FilterChip(
                            selected = qHorario == k,
                            onClick = { qHorario = k },
                            label = { Text(lbl, fontSize = 10.5.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Text(
                    text = "3. Prioridade principal:",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = SecondaryMint
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "economizar" to "+ Barato",
                        "verde" to "100% Verde",
                        "sem_fidelizacao" to "S/ Fidel."
                    ).forEach { (k, lbl) ->
                        FilterChip(
                            selected = qPrioridade == k,
                            onClick = { qPrioridade = k },
                            label = { Text(lbl, fontSize = 10.5.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Text(
                    text = "4. Painéis solares no contrato (${selectedPanels} painéis • ${"%.2f".format(selectedPanels * 0.45)} kWp):",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = SecondaryMint
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf(0, 2, 4, 6, 8, 10).forEach { count ->
                        FilterChip(
                            selected = selectedPanels == count,
                            onClick = { selectedPanels = count },
                            label = { Text("${count}p", fontSize = 10.5.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Text(
                    text = "5. Potência contratada (${"%.2f".format(selectedKva)} kVA):",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = SecondaryMint
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf(3.45, 4.60, 6.90, 10.35).forEach { kvaVal ->
                        FilterChip(
                            selected = kotlin.math.abs(selectedKva - kvaVal) < 0.1,
                            onClick = { selectedKva = kvaVal },
                            label = { Text("%.2f".format(kvaVal), fontSize = 10.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Button(
                    onClick = {
                        vm.askOllamaContractRecommendation(
                            perfilCasa = qPerfil,
                            horarioConsumo = qHorario,
                            prioridade = qPrioridade,
                            numPaineis = selectedPanels,
                            potenciaKva = selectedKva
                        ) { _, msg ->
                            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = !vm.isAskingAiContract,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                ) {
                    if (vm.isAskingAiContract) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                        Spacer(Modifier.width(8.dp))
                        Text("A consultar IA Ollama...", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Recomendar Melhor Plano com IA (Ollama)", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                }

                vm.aiContractRecommendation?.let { rec ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = PrimaryGreen.copy(alpha = 0.18f),
                        border = BorderStroke(1.2.dp, SecondaryMint),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${rec.empresa} — ${rec.tarifa}",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp,
                                    color = SecondaryMint,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = rec.fonteIa,
                                    fontSize = 9.5.sp,
                                    color = CyanAccent,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = rec.motivo,
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 16.sp
                            )
                            if (rec.dicaExtra.isNotBlank()) {
                                Text(
                                    text = "Dica: ${rec.dicaExtra}",
                                    fontSize = 11.sp,
                                    color = Color(0xFFFDE68A),
                                    lineHeight = 15.sp
                                )
                            }
                            TextButton(
                                onClick = {
                                    selectedPanels = rec.paineisRecomendados
                                    selectedKva = rec.potenciaKvaSugerida
                                    Toast.makeText(ctx, "Aplicado: ${rec.paineisRecomendados} painéis • ${rec.potenciaKvaSugerida} kVA", Toast.LENGTH_SHORT).show()
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    text = "Aplicar sugestão (${rec.paineisRecomendados} painéis • ${"%.2f".format(rec.potenciaKvaSugerida)} kVA)",
                                    fontSize = 11.sp,
                                    color = CyanAccent,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Estado do contrato atual do utilizador
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = if (vm.hasActiveEnergyContract) PrimaryGreen.copy(alpha = 0.15f) else Color(0xFFF59E0B).copy(alpha = 0.12f),
            border = BorderStroke(
                1.2.dp,
                if (vm.hasActiveEnergyContract) SecondaryMint.copy(alpha = 0.5f) else Color(0xFFFBBF24).copy(alpha = 0.45f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (vm.hasActiveEnergyContract) {
                    Text(
                        text = "CONTRATO ATIVO NO TEU NIF (${vm.userNif})",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = SecondaryMint
                    )
                    Text(
                        text = "${vm.contratoEmpresa} — ${vm.contratoTarifa} (${vm.configuredPanels} painéis)",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (vm.contratoEmFidelidade)
                            "Fidelização ativa (${vm.contratoDiasRestantes} dias restantes até ${vm.contratoDataFim.take(10)})"
                        else "Sem fidelização — podes mudar de comercializadora livremente",
                        fontSize = 11.5.sp,
                        color = if (vm.contratoEmFidelidade) Color(0xFFFCD34D) else SecondaryMint
                    )
                } else {
                    Text(
                        text = "SEM CONTRATO ASSOCIADO AO NIF",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFFFBBF24)
                    )
                    Text(
                        text = "Escolhe uma comercializadora e associa o teu NIF abaixo (com os painéis e kVA escolhidos acima). Esta aba oculta-se da navegação principal após associares.",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                        lineHeight = 16.sp
                    )
                }
            }
        }

        // NIF + Filtros
        OutlinedTextField(
            value = nifInput,
            onValueChange = { if (it.length <= 9 && it.all { c -> c.isDigit() }) nifInput = it },
            label = { Text("NIF Contratual (9 dígitos)", fontSize = 12.sp) },
            placeholder = { Text("Ex: 234567890") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            leadingIcon = { Icon(Icons.Default.Badge, contentDescription = null, tint = SecondaryMint) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "todas" to "Todas",
                "sem_fidel" to "S/ Fidelização",
                "verde" to "100% Verde",
                "indexada" to "OMIE Spot"
            ).forEach { (key, label) ->
                val selected = activeFilter == key
                FilterChip(
                    selected = selected,
                    onClick = { activeFilter = key },
                    label = { Text(label, fontSize = 10.5.sp) },
                    modifier = Modifier.height(32.dp)
                )
            }
        }

        // Lista de Tarifários Reais
        filteredOffers.forEach { offer ->
            val isAtiva = vm.hasActiveEnergyContract &&
                vm.contratoEmpresa.equals(offer.empresa, ignoreCase = true) &&
                vm.contratoTarifa.equals(offer.tarifa, ignoreCase = true)
            val isAiPick = vm.aiContractRecommendation?.codigoOferta == offer.codigoOferta

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (isAtiva) PrimaryGreen.copy(alpha = 0.16f) else if (isAiPick) CyanAccent.copy(alpha = 0.08f) else glassColor,
                border = when {
                    isAtiva -> BorderStroke(1.5.dp, SecondaryMint)
                    isAiPick -> BorderStroke(1.6.dp, CyanAccent)
                    else -> glassBorder
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (isAiPick) {
                                Surface(shape = RoundedCornerShape(50), color = CyanAccent.copy(alpha = 0.25f)) {
                                    Text(
                                        text = "IA RECOMENDA",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = CyanAccent,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = CyanAccent.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = offer.tipoTarifa,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CyanAccent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (offer.fidelizacaoMeses > 0) Color(0xFFF59E0B).copy(alpha = 0.2f) else SecondaryMint.copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = if (offer.fidelizacaoMeses > 0) "${offer.fidelizacaoMeses}m fidelização" else "Sem fidelização",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (offer.fidelizacaoMeses > 0) Color(0xFFFCD34D) else SecondaryMint,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Text(
                        text = offer.empresa,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = offer.tarifa + if (offer.energiaVerde) " • 100% Verde" else "",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp,
                        color = SecondaryMint
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${"%.4f".format(offer.precoKwh)} EUR/kWh • ${"%.4f".format(offer.potenciaDia)} EUR/dia",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                            )
                            Text(
                                text = "Fonte: ${offer.fonteOrigem}",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                            )
                        }
                        Text(
                            text = "~%.2f €/mês".format(offer.estimativaMensalEur),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            color = SecondaryMint
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (offer.urlOficial.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    try {
                                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(offer.urlOficial)))
                                    } catch (_: Exception) {}
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text("Fonte", fontSize = 11.sp)
                            }
                        }
                        Button(
                            onClick = {
                                val cleanNif = nifInput.trim()
                                if (cleanNif.length != 9) {
                                    Toast.makeText(ctx, "Indica um NIF válido com 9 dígitos.", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                vm.chooseEnergyContract(
                                    codigoOferta = offer.codigoOferta,
                                    nifInput = cleanNif,
                                    confirmarTroca = false,
                                    numPaineis = selectedPanels,
                                    potenciaKva = selectedKva
                                ) { ok, msg, needFidelConfirm ->
                                    if (needFidelConfirm) {
                                        pendingFidelityConfirmOffer = offer
                                        pendingFidelityMsg = msg
                                    } else {
                                        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                                        if (ok) {
                                            onContractAssociated?.invoke()
                                        }
                                    }
                                }
                            },
                            enabled = !isAtiva && !vm.isSavingContract,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
                        ) {
                            Text(
                                text = when {
                                    isAtiva -> "Contrato Ativo"
                                    vm.hasActiveEnergyContract -> "Mudar para Esta"
                                    else -> "Associar (${selectedPanels}p)"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(95.dp))
    }

    pendingFidelityConfirmOffer?.let { offer ->
        AlertDialog(
            onDismissRequest = { pendingFidelityConfirmOffer = null },
            containerColor = Color(0xFF101C16),
            titleContentColor = Color.White,
            textContentColor = Color(0xFFFDE68A),
            title = { Text("Atenção: Contrato em Fidelização", fontWeight = FontWeight.Bold) },
            text = { Text(pendingFidelityMsg, fontSize = 13.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingFidelityConfirmOffer = null
                        vm.chooseEnergyContract(
                            codigoOferta = offer.codigoOferta,
                            nifInput = nifInput.trim(),
                            confirmarTroca = true,
                            numPaineis = selectedPanels,
                            potenciaKva = selectedKva
                        ) { ok, msg, _ ->
                            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                            if (ok) onContractAssociated?.invoke()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
                ) {
                    Text("Confirmar Mudança", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingFidelityConfirmOffer = null }) {
                    Text("Cancelar", color = Color.White.copy(alpha = 0.75f))
                }
            }
        )
    }
}
