package com.vera_watt.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.vera_watt.model.Invoice
import com.vera_watt.model.InvoiceStatus
import com.vera_watt.ui.theme.*
import com.vera_watt.viewmodel.VeraWattViewModel
import kotlinx.coroutines.delay

private val NOMES_MESES_PT = listOf(
    "Janeiro", "Fevereiro", "Março", "Abril", "Maio", "Junho",
    "Julho", "Agosto", "Setembro", "Outubro", "Novembro", "Dezembro"
)

private val MAPA_MESES_PT = mapOf(
    "janeiro" to 1, "jan" to 1,
    "fevereiro" to 2, "fev" to 2,
    "março" to 3, "marco" to 3, "mar" to 3,
    "abril" to 4, "abr" to 4,
    "maio" to 5, "mai" to 5,
    "junho" to 6, "jun" to 6,
    "julho" to 7, "jul" to 7,
    "agosto" to 8, "ago" to 8,
    "setembro" to 9, "set" to 9,
    "outubro" to 10, "out" to 10,
    "novembro" to 11, "nov" to 11,
    "dezembro" to 12, "dez" to 12
)

internal data class InvoiceChrono(
    val year: Int,
    val month: Int,
    val day: Int
) {
    val sortKey: Int get() = year * 10000 + month * 100 + day
    val monthKey: Int get() = year * 100 + month
    val monthLabel: String
        get() {
            val nome = NOMES_MESES_PT.getOrNull(month - 1) ?: "Mês $month"
            return "$nome $year"
        }
}

internal fun extrairCronoFatura(inv: Invoice): InvoiceChrono {
    val raw = inv.month.trim()
    // Ex.: "Semana 10/12 a 16/12/2026" ou "Sem 26/11-02/12"
    val regexFimData = Regex("""(?:\s+a\s+|-)\s*(\d{1,2})/(\d{1,2})(?:/(\d{4}))?""")
    regexFimData.find(raw)?.let { m ->
        val dia = m.groupValues[1].toIntOrNull()?.coerceIn(1, 31) ?: 28
        val mes = m.groupValues[2].toIntOrNull()?.coerceIn(1, 12) ?: 12
        val ano = m.groupValues[3].toIntOrNull()
            ?: Regex("""\b(20\d{2})\b""").find(raw)?.groupValues?.get(1)?.toIntOrNull()
            ?: Regex("""\b(20\d{2})\b""").find(inv.dueDate)?.groupValues?.get(1)?.toIntOrNull()
            ?: 2026
        return InvoiceChrono(ano, mes, dia)
    }

    // Data simples ex.: "15/11/2026"
    Regex("""(\d{1,2})/(\d{1,2})(?:/(\d{4}))?""").find(raw)?.let { m ->
        val dia = m.groupValues[1].toIntOrNull()?.coerceIn(1, 31) ?: 28
        val mes = m.groupValues[2].toIntOrNull()?.coerceIn(1, 12) ?: 12
        val ano = m.groupValues[3].toIntOrNull() ?: 2026
        return InvoiceChrono(ano, mes, dia)
    }

    // Nome de mês textual ex.: "Outubro 2026" ou "Novembro"
    val lower = raw.lowercase()
    val mesTxt = MAPA_MESES_PT.entries.firstOrNull { lower.contains(it.key) }?.value ?: 1
    val anoTxt = Regex("""\b(20\d{2})\b""").find(raw)?.groupValues?.get(1)?.toIntOrNull()
        ?: Regex("""\b(20\d{2})\b""").find(inv.dueDate)?.groupValues?.get(1)?.toIntOrNull()
        ?: 2026
    return InvoiceChrono(anoTxt, mesTxt, 28)
}

internal fun ordenarAgruparFaturasPorMes(
    lista: List<Invoice>,
    maisRecentes: Boolean = true
): Map<Int, List<Pair<Invoice, InvoiceChrono>>> {
    val comCrono = lista.map { it to extrairCronoFatura(it) }
    val ordenadas = if (maisRecentes) {
        comCrono.sortedWith(
            compareByDescending<Pair<Invoice, InvoiceChrono>> { it.second.sortKey }
                .thenByDescending { it.first.id }
        )
    } else {
        comCrono.sortedWith(
            compareBy<Pair<Invoice, InvoiceChrono>> { it.second.sortKey }
                .thenBy { it.first.id }
        )
    }
    return ordenadas.groupBy { it.second.monthKey }
}

@Composable
fun InvoicesScreen(vm: VeraWattViewModel) {
    var open by remember { mutableStateOf<Invoice?>(null) }
    var ordemMaisRecentes by remember { mutableStateOf(true) }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    val faturasOrdenadasPorMes = remember(vm.invoices.toList(), ordemMaisRecentes) {
        ordenarAgruparFaturasPorMes(vm.invoices.toList(), ordemMaisRecentes)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, start = 20.dp, end = 20.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text(
                    text = "As Minhas Faturas",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Histórico mensal de faturação e pagamentos",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = PrimaryGreen.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, SecondaryMint.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { ordemMaisRecentes = !ordemMaisRecentes }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (ordemMaisRecentes) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
                            contentDescription = "Alternar ordem dos meses",
                            tint = SecondaryMint,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (ordemMaisRecentes) "Recentes" else "Antigas",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = SecondaryMint,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                IconButton(
                    onClick = { vm.fetchInvoices() },
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(PrimaryGreen.copy(alpha = 0.16f))
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Atualizar Faturas",
                        tint = SecondaryMint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (vm.invoices.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = if (isDark) Color.White.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, SecondaryMint.copy(alpha = 0.28f)),
                        shape = RoundedCornerShape(22.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ReceiptLong,
                                contentDescription = null,
                                tint = SecondaryMint,
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = "0 Faturas Emitidas",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "O controlo semanal começou hoje. A tua primeira fatura semanal será gerada automaticamente ao fim de 7 dias fechados.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                            )
                        }
                    }
                }
            } else {
                faturasOrdenadasPorMes.forEach { (monthKey, listaMes) ->
                    val labelMes = listaMes.firstOrNull()?.second?.monthLabel ?: ""
                    val totalMes = listaMes.sumOf { it.first.total }
                    item(key = "header-$monthKey") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, bottom = 2.dp, start = 4.dp, end = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CalendarMonth,
                                    contentDescription = null,
                                    tint = SecondaryMint,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = labelMes.uppercase(),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.8.sp,
                                    color = SecondaryMint
                                )
                            }
                            Text(
                                text = "${listaMes.size} ${if (listaMes.size == 1) "fatura" else "faturas"} · %.2f EUR".format(totalMes),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.62f),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    items(listaMes, key = { it.first.id }) { (inv, _) ->
                        InvoiceCard(inv = inv, isDark = isDark, onClick = { open = inv })
                    }
                }
            }
        }
    }

    open?.let { shown ->
        val currentInv = vm.invoices.firstOrNull { it.id == shown.id } ?: shown
        InvoicePaymentDialog(
            inv = currentInv,
            vm = vm,
            onDismiss = { open = null }
        )
    }
}

@Composable
fun InvoiceCard(inv: Invoice, isDark: Boolean, onClick: () -> Unit) {
    val statusColor = when (inv.status) {
        InvoiceStatus.PAID -> SecondaryMint
        InvoiceStatus.PENDING -> TertiaryWarm
        InvoiceStatus.OVERDUE -> DangerRed
    }
    val statusIcon = when (inv.status) {
        InvoiceStatus.PAID -> Icons.Default.CheckCircle
        InvoiceStatus.PENDING -> Icons.Default.Schedule
        InvoiceStatus.OVERDUE -> Icons.Default.WarningAmber
    }

    val glassColor = if (isDark) Color.White.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.85f)
    val glassBorder = BorderStroke(
        1.dp,
        if (isDark) SecondaryMint.copy(alpha = 0.22f) else PrimaryGreen.copy(alpha = 0.25f)
    )
    val tituloLimpo = if (inv.month.startsWith("Fatura", ignoreCase = true)) {
        inv.month
    } else {
        "Fatura ${inv.month}"
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .animateContentSize(),
        shape = RoundedCornerShape(20.dp),
        color = glassColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = glassBorder
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(statusColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.ReceiptLong,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(21.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            ) {
                Text(
                    text = tituloLimpo,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(5.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = "Estado",
                        tint = statusColor,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (inv.dueDate.isNotBlank() && inv.status != InvoiceStatus.PAID) {
                            "${inv.status.label} · ${inv.dueDate}"
                        } else {
                            inv.status.label
                        },
                        color = statusColor,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "%.2f EUR".format(inv.total),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = SecondaryMint,
                    maxLines = 1,
                    softWrap = false
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Ver detalhes ›",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
fun InvoicePaymentDialog(inv: Invoice, vm: VeraWattViewModel, onDismiss: () -> Unit) {
    var method by remember { mutableIntStateOf(0) }
    var phone by remember { mutableStateOf("") }
    var showProcessing by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val ref = "123 456 789"

    if (showProcessing) {
        LaunchedEffect(Unit) {
            delay(1600)
            vm.pay(inv.id)
            Toast.makeText(ctx, "Pagamento da fatura confirmado com sucesso!", Toast.LENGTH_SHORT).show()
            onDismiss()
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = Color(0xFF0D221C).copy(alpha = 0.96f),
            border = BorderStroke(1.5.dp, SecondaryMint.copy(alpha = 0.38f)),
            shadowElevation = 24.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(22.dp)
                    .animateContentSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Fatura ${inv.month}",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Resumo discriminado e liquidação",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.65f)
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Fechar",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // Quadro de Custos em Vidro Escuro
                Surface(
                    color = Color.White.copy(alpha = 0.05f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Energia ativa consumida", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                            Text("%.2f EUR".format(inv.energy), color = Color.White, fontWeight = FontWeight.Medium)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Potência contratada (6.9 kVA)", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                            Text("%.2f EUR".format(inv.power), color = Color.White, fontWeight = FontWeight.Medium)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Taxas audiovisuais e IVA", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                            Text("%.2f EUR".format(inv.taxes), color = Color.White, fontWeight = FontWeight.Medium)
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Total da Fatura", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
                            Text(
                                "%.2f EUR".format(inv.total),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp,
                                color = SecondaryMint
                            )
                        }
                    }
                }

                // Botão para enviar notificação/fatura para o e-mail do cliente
                OutlinedButton(
                    onClick = {
                        val dest = if (vm.userEmail.isNotEmpty()) vm.userEmail else "o seu e-mail registado"
                        Toast.makeText(
                            ctx,
                            "Segunda via da fatura de ${inv.month} enviada para $dest!",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SecondaryMint.copy(alpha = 0.35f))
                ) {
                    Icon(Icons.Default.Email, contentDescription = null, tint = SecondaryMint, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Receber Fatura por E-mail", color = SecondaryMint, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }

                if (inv.status != InvoiceStatus.PAID) {
                    Text(
                        text = "Método de Pagamento",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = Color.White
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("MB WAY", "Multibanco", "Cartão").forEachIndexed { i, label ->
                            val selected = method == i
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (selected) PrimaryGreen else Color.White.copy(alpha = 0.06f),
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) SecondaryMint else Color.White.copy(alpha = 0.15f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(50))
                                    .clickable { method = i }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                ) {
                                    Text(
                                        text = label,
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    when (method) {
                        0 -> OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text("Telemóvel MB WAY", color = Color.White.copy(alpha = 0.6f)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedTextColor = Color.White,
                                focusedTextColor = Color.White,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                                focusedBorderColor = SecondaryMint
                            )
                        )

                        1 -> Surface(
                            color = Color.White.copy(alpha = 0.04f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("Entidade: 21000  |  Referência: $ref", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Spacer(Modifier.height(6.dp))
                                TextButton(
                                    onClick = {
                                        val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("Referência MB", ref))
                                        Toast.makeText(ctx, "Referência copiada!", Toast.LENGTH_SHORT).show()
                                    }
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, tint = SecondaryMint, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Copiar Referência", color = SecondaryMint, fontSize = 12.sp)
                                }
                            }
                        }

                        else -> Text(
                            text = if (vm.paymentMethod.isNotEmpty()) "Cartão associado: ${vm.paymentMethod}"
                            else "Cartão Bancário VeraWatt Pay pronto para autorização.",
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 12.sp
                        )
                    }

                    Button(
                        onClick = {
                            if (method == 0 && phone.length < 9) {
                                Toast.makeText(ctx, "Introduza um número de telemóvel válido.", Toast.LENGTH_SHORT).show()
                            } else {
                                showProcessing = true
                            }
                        },
                        enabled = !showProcessing,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        if (showProcessing) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("A processar...", color = Color.White, fontWeight = FontWeight.Bold)
                        } else {
                            Text(
                                text = if (method == 1) "Confirmar Liquidação" else "Liquidar Fatura Agora",
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
