package com.vera_watt.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SolarPower
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vera_watt.model.SolarProposal
import com.vera_watt.ui.theme.*
import com.vera_watt.viewmodel.VeraWattViewModel

@Composable
fun SimulatorScreen(vm: VeraWattViewModel) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    var panels by remember { mutableFloatStateOf(4f) }
    var bi by remember { mutableStateOf(true) }
    var cut by remember { mutableFloatStateOf(35f) }
    var showPartnerDialog by remember { mutableStateOf(false) }
    var localidadeInput by remember { mutableStateOf("") }
    var telefoneInput by remember { mutableStateOf("") }
    var lastDossierCreated by remember { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current

    LaunchedEffect(vm.userId, vm.smartToken) {
        vm.fetchMySolarProposals()
    }

    val panelCount = panels.toInt().coerceAtLeast(1)
    val kwp = panelCount * 0.45
    val kwhSaved = panelCount * 420.0 + (145 * 24 * 365 / 1000.0) * (cut / 100.0)
    val euros = kwhSaved * 0.15 + if (bi) 60.0 else 0.0
    val invest = panelCount * 350.0
    val co2 = kwhSaved * 0.2
    val paybackYears = if (euros > 0 && invest > 0) (invest / euros) else 0.5

    val glassColor = if (isDark) Color.White.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.85f)
    val glassBorder = BorderStroke(
        1.dp,
        if (isDark) SecondaryMint.copy(alpha = 0.22f) else PrimaryGreen.copy(alpha = 0.25f)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(modifier = Modifier.padding(start = 4.dp)) {
            Text(
                text = "Simulador Solar",
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Calcula a poupança fotovoltaica estimada para a tua habitação",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
            )
        }

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = glassColor,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = glassBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "Painéis Fotovoltaicos",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text("$panelCount painéis (${"%.2f".format(kwp)} kWp)", color = SecondaryMint, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = panels,
                    onValueChange = { panels = it },
                    valueRange = 1f..16f,
                    steps = 14,
                    colors = SliderDefaults.colors(
                        thumbColor = SecondaryMint,
                        activeTrackColor = PrimaryGreen
                    )
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            "Tarifa Bi-Horária Inteligente",
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "Otimiza consumos no horário de vazio",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                        )
                    }
                    Switch(
                        checked = bi,
                        onCheckedChange = { bi = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = PrimaryGreen)
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "Corte de Standby (Smart Things)",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text("${cut.toInt()}%", color = SecondaryMint, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = cut,
                    onValueChange = { cut = it },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = SecondaryMint,
                        activeTrackColor = PrimaryGreen
                    )
                )
            }
        }

        // Resultados Anuais em Vidro Esmeralda
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = PrimaryGreen.copy(alpha = 0.12f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, SecondaryMint.copy(alpha = 0.38f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "PROJEÇÃO ANUAL ESTIMADA",
                    color = SecondaryMint,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Poupança Anual",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        "%.0f EUR / ano".format(euros),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 24.sp,
                        color = SecondaryMint
                    )
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Energia Poupada / Estimada", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
                    Text(
                        "%.0f kWh".format(kwhSaved),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Emissões CO2 Evitadas", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
                    Text(
                        "%.0f kg".format(co2),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Retorno do Investimento (ROI)", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
                    Text(
                        if (euros > 0 && invest > 0) "%.1f anos".format(paybackYears) else "Imediato",
                        fontWeight = FontWeight.Bold,
                        color = SecondaryMint
                    )
                }
            }
        }

        Button(
            onClick = {
                showPartnerDialog = true
            },
            enabled = !vm.isSubmittingProposal,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
        ) {
            if (vm.isSubmittingProposal) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                Spacer(Modifier.width(8.dp))
                Text("A enviar estudo solar...", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
            } else {
                Icon(Icons.Default.SolarPower, contentDescription = null, tint = Color.White)
                Spacer(Modifier.width(8.dp))
                Text(
                    "Pedir Proposta de Painéis Solares",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }

        lastDossierCreated?.let { code ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SecondaryMint.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, SecondaryMint.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SecondaryMint)
                    Text(
                        text = "Dossiê $code enviado para o Portal B2B! Podes aceitar a proposta aqui assim que o instalador responder.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Lista em tempo real dos pedidos submetidos + botão para o cliente aceitar proposta
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "OS MEUS PEDIDOS B2B (${vm.solarProposals.size})",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.9.sp,
                color = SecondaryMint
            )
            TextButton(onClick = {
                vm.fetchMySolarProposals()
            }) {
                Icon(Icons.Default.Refresh, contentDescription = "Atualizar", tint = CyanAccent, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Atualizar", fontSize = 11.sp, color = CyanAccent, fontWeight = FontWeight.Bold)
            }
        }

        if (vm.solarProposals.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = glassColor,
                border = glassBorder,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Ainda não submeteste nenhum dossiê solar. Clica no botão acima para pedir um estudo técnico.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            vm.solarProposals.forEach { prop ->
                SolarProposalStatusCard(
                    prop = prop,
                    glassColor = glassColor,
                    glassBorder = glassBorder,
                    onAccept = {
                        vm.acceptSolarProposal(prop.id) { _, msg ->
                            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                        }
                    }
                )
            }
        }

        if (showPartnerDialog) {
            AlertDialog(
                onDismissRequest = { showPartnerDialog = false },
                containerColor = Color(0xFF101C16),
                titleContentColor = Color.White,
                textContentColor = Color(0xFFD1FAE5),
                title = {
                    Text(
                        text = "Pedir Orçamento Solar",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Simulação: $panelCount painéis (${"%.2f".format(kwp)} kWp) • Poupança estimada de %.0f EUR/ano.".format(euros),
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp
                        )
                        OutlinedTextField(
                            value = localidadeInput,
                            onValueChange = { localidadeInput = it },
                            label = { Text("Localidade / Distrito (opcional)", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = telefoneInput,
                            onValueChange = { telefoneInput = it },
                            label = { Text("Telemóvel contacto (opcional)", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showPartnerDialog = false
                            vm.submitSolarProposal(
                                panels = panelCount,
                                kwhSavedYear = kwhSaved,
                                eurosSavedYear = euros,
                                co2Kg = co2,
                                paybackYears = paybackYears,
                                biHoraria = bi,
                                cutStandbyPct = cut.toInt(),
                                telefone = telefoneInput,
                                localidade = localidadeInput,
                                selectedPartnerId = null,
                                selectedPartnerName = ""
                            ) { ok, info ->
                                if (ok) {
                                    lastDossierCreated = info
                                    Toast.makeText(ctx, "Dossiê $info enviado aos parceiros!", Toast.LENGTH_LONG).show()
                                } else {
                                    Toast.makeText(ctx, info, Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
                    ) {
                        Text("Confirmar Envio", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showPartnerDialog = false }) {
                        Text("Cancelar", color = Color.White.copy(alpha = 0.75f))
                    }
                }
            )
        }

        Spacer(Modifier.height(110.dp))
    }
}

@Composable
private fun SolarProposalStatusCard(
    prop: SolarProposal,
    glassColor: Color,
    glassBorder: BorderStroke,
    onAccept: () -> Unit
) {
    val badgeColor = when (prop.estado) {
        "proposta_enviada", "adjudicado" -> SecondaryMint
        "em_analise" -> CyanAccent
        "recusado" -> Color(0xFFF87171)
        else -> Color(0xFFFBBF24)
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = glassColor,
        border = glassBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${prop.codigoDossier} • ${prop.paineis} painéis (${"%.2f".format(prop.potenciaKwp)} kWp)",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = badgeColor.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = prop.estadoLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            if (prop.parceiroEscolhido.isNotBlank()) {
                Text(
                    text = "Parceiro escolhido: ${prop.parceiroEscolhido}",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SecondaryMint
                )
            }
            Text(
                text = "Poupança est.: ${"%.0f".format(prop.poupancaAnualEur)} EUR/ano • ROI ~${"%.1f".format(prop.paybackAnos)} anos",
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
            )
            if (prop.orcamentoEur != null) {
                Text(
                    text = "Orçamento Chave-na-Mão: ${"%.2f".format(prop.orcamentoEur)} EUR",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = CyanAccent
                )
            }
            if (prop.respostaParceiro.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = PrimaryGreen.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "${prop.parceiroNome.ifBlank { "Parceiro B2B" }}: ${prop.respostaParceiro}",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
            if (prop.estado == "proposta_enviada") {
                Button(
                    onClick = onAccept,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
                ) {
                    Text("Aceitar & Escolher Esta Proposta", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}
