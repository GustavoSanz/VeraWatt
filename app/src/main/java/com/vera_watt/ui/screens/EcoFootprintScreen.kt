package com.vera_watt.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vera_watt.model.EcoPendingInvoice
import com.vera_watt.model.EcoReward
import com.vera_watt.ui.theme.*
import com.vera_watt.viewmodel.VeraWattViewModel

@Composable
fun EcoFootprintScreen(vm: VeraWattViewModel) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val ctx = LocalContext.current
    val score = vm.ecoScore
    val level = score / 25 + 1

    var rewardPendingConfirm by remember { mutableStateOf<EcoReward?>(null) }
    var selectedInvoiceId by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(vm.userId, vm.smartToken) {
        vm.fetchEcoState()
    }

    val glassColor = if (isDark) Color.White.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.85f)
    val glassBorder = BorderStroke(
        1.dp,
        if (isDark) SecondaryMint.copy(alpha = 0.22f) else PrimaryGreen.copy(alpha = 0.25f)
    )
    val glassShape = RoundedCornerShape(20.dp)
    val progresso500 = (vm.ecoPontos.toFloat() / 500f).coerceIn(0f, 1f)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Cabeçalho Clube Eco-Pontos (Saldo Real + Progresso para Meta 500 pts)
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = PrimaryGreen.copy(alpha = if (isDark) 0.16f else 0.12f),
                border = BorderStroke(1.3.dp, SecondaryMint.copy(alpha = 0.48f)),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "CLUBE ECO-PONTOS • EXCLUSIVO APP",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = SecondaryMint,
                                letterSpacing = 0.8.sp
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "${vm.ecoPontos} Eco-Pontos",
                                fontSize = 28.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(onClick = { vm.fetchEcoState() }, enabled = !vm.isLoadingEco) {
                            if (vm.isLoadingEco) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = SecondaryMint)
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = "Atualizar Eco-Pontos", tint = SecondaryMint)
                            }
                        }
                    }

                    LinearProgressIndicator(
                        progress = { progresso500 },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(50)),
                        color = SecondaryMint,
                        trackColor = Color.White.copy(alpha = 0.14f)
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = if (vm.ecoPontos >= 500) "Meta dos 5% na fatura desbloqueada!" else "Faltam ${500 - vm.ecoPontos} pts para 5% na fatura",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SecondaryMint
                        )
                        Text(
                            text = "Meta: 500 pts",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                        )
                    }
                }
            }
        }

        // 2. Resumo Guardião Solar & CO2 evitado (sem árvores oferecidas)
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = glassColor,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = glassBorder,
                shape = RoundedCornerShape(24.dp)
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) {
                            val st = Stroke(16f, cap = StrokeCap.Round)
                            val tl = Offset(10f, 10f)
                            val sz = Size(size.width - 20f, size.height - 20f)
                            drawArc(Color.Gray.copy(alpha = 0.2f), 0f, 360f, false, topLeft = tl, size = sz, style = st)
                            drawArc(PrimaryGreen, -90f, 360f * score / 100f, false, topLeft = tl, size = sz, style = st)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(text = "$score", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = SecondaryMint)
                            Text("SCORE", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }

                    Spacer(Modifier.width(16.dp))

                    Column {
                        Surface(color = PrimaryGreen.copy(alpha = 0.18f), shape = RoundedCornerShape(50)) {
                            Text(
                                text = "Guardião Solar • Nível $level",
                                color = SecondaryMint,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "%.1f kg CO2 evitados".format(vm.co2Avoided),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.5.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Poupança ativa estimada: %.2f EUR/mês".format(vm.savedMonthly),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SecondaryMint
                        )
                    }
                }
            }
        }

        // 3. Loja / Resgate de Eco-Pontos (Faturas, Smart Things e Solar B2B)
        item {
            Text(
                text = "Gastar Eco-Pontos (Descontos & Vales)",
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        items(vm.ecoRewards, key = { it.codigo }) { reward ->
            val podeResgatar = vm.ecoPontos >= reward.custoPontos && !vm.isRedeemingEco
            val accentCol = when (reward.categoria) {
                "fatura" -> SecondaryMint
                "iot" -> CyanAccent
                else -> Color(0xFFFBBF24)
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = glassColor,
                border = BorderStroke(1.2.dp, accentCol.copy(alpha = if (podeResgatar) 0.55f else 0.22f)),
                shape = glassShape
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = reward.titulo,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(shape = RoundedCornerShape(50), color = accentCol.copy(alpha = 0.18f)) {
                            Text(
                                text = "${reward.custoPontos} pts",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = accentCol,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Text(
                        text = reward.descricao,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                        lineHeight = 16.sp
                    )
                    Button(
                        onClick = {
                            if (reward.categoria == "fatura") {
                                selectedInvoiceId = vm.ecoPendingInvoices.firstOrNull()?.idFatura
                                rewardPendingConfirm = reward
                            } else {
                                vm.redeemEcoReward(reward.codigo, null) { ok, msg ->
                                    Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        enabled = podeResgatar,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
                    ) {
                        Text(
                            text = if (vm.ecoPontos >= reward.custoPontos) "Resgatar por ${reward.custoPontos} pts"
                            else "Faltam ${reward.custoPontos - vm.ecoPontos} pts",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // 4. Histórico de Vales e Descontos Resgatados
        if (vm.ecoRedemptions.isNotEmpty()) {
            item {
                Text(
                    text = "Os Meus Vales & Descontos (${vm.ecoRedemptions.size})",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            items(vm.ecoRedemptions, key = { it.idResgate }) { res ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = PrimaryGreen.copy(alpha = 0.1f),
                    border = glassBorder,
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = res.codigoCupao,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.5.sp,
                                color = CyanAccent
                            )
                            TextButton(
                                onClick = {
                                    val cb = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cb.setPrimaryClip(ClipData.newPlainText("VeraWatt Cupao", res.codigoCupao))
                                    Toast.makeText(ctx, "Cupão ${res.codigoCupao} copiado!", Toast.LENGTH_SHORT).show()
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text("Copiar", fontSize = 11.sp, color = SecondaryMint, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text(text = res.titulo, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurface)
                        Text(text = res.nota, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f), lineHeight = 15.sp)
                    }
                }
            }
        }

        // 5. Ganhar Pontos: Ações de Otimização Persistidas na BD
        item {
            Text(
                text = "Ganhar Mais Eco-Pontos",
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        items(vm.ecoActions, key = { it.id }) { a ->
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
    }

    rewardPendingConfirm?.let { reward ->
        AlertDialog(
            onDismissRequest = { rewardPendingConfirm = null },
            containerColor = Color(0xFF101C16),
            titleContentColor = Color.White,
            textContentColor = Color(0xFFD1FAE5),
            title = { Text("Aplicar ${reward.titulo}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (vm.ecoPendingInvoices.isEmpty()) {
                        Text(
                            text = "Não tens faturas pendentes neste momento. Ao confirmares, será gerado um cupão ativo válido para a tua próxima fatura.",
                            fontSize = 12.5.sp
                        )
                    } else {
                        Text(text = "Escolhe a fatura onde aplicar o desconto imediatamente:", fontSize = 12.5.sp)
                        vm.ecoPendingInvoices.forEach { fat ->
                            val isSel = selectedInvoiceId == fat.idFatura
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSel) PrimaryGreen.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.05f),
                                border = BorderStroke(1.dp, if (isSel) SecondaryMint else Color.White.copy(alpha = 0.15f)),
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { selectedInvoiceId = fat.idFatura }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(fat.titulo, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    Text("%.2f €".format(fat.valorTotal), fontSize = 12.sp, color = SecondaryMint, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targetFid = selectedInvoiceId
                        rewardPendingConfirm = null
                        vm.redeemEcoReward(reward.codigo, targetFid) { ok, msg ->
                            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
                ) {
                    Text("Confirmar (${reward.custoPontos} pts)", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { rewardPendingConfirm = null }) {
                    Text("Cancelar", color = Color.White.copy(alpha = 0.75f))
                }
            }
        )
    }
}
