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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.vera_watt.model.Invoice
import com.vera_watt.model.InvoiceStatus
import com.vera_watt.ui.theme.*
import com.vera_watt.viewmodel.VeraWattViewModel
import kotlinx.coroutines.delay

@Composable
fun InvoicesScreen(vm: VeraWattViewModel) {
    var open by remember { mutableStateOf<Invoice?>(null) }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, start = 20.dp, end = 20.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "As Minhas Faturas",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Historico de faturacao e pagamentos digitais",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                )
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

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(vm.invoices) { inv ->
                InvoiceCard(inv = inv, isDark = isDark, onClick = { open = inv })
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

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .animateContentSize(),
        shape = RoundedCornerShape(20.dp),
        color = glassColor,
        border = glassBorder
    ) {
        Row(
            modifier = Modifier
                .padding(18.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(statusColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ReceiptLong,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    Text(
                        text = "Fatura ${inv.month}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = "Estado",
                            tint = statusColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = inv.status.label,
                            color = statusColor,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "%.2f EUR".format(inv.total),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = SecondaryMint
                )
                Text(
                    text = "Ver detalhes",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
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
                    Column {
                        Text(
                            text = "Fatura ${inv.month}",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 20.sp,
                            color = Color.White
                        )
                        Text(
                            text = "Resumo discriminado e liquidacao",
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
                            Text("Potencia contratada (6.9 kVA)", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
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
                        text = "Metodo de Pagamento",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = Color.White
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("MB WAY", "Multibanco", "Cartao").forEachIndexed { i, label ->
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
                            label = { Text("Telemovel MB WAY", color = Color.White.copy(alpha = 0.6f)) },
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
                                Text("Entidade: 21000  |  Referencia: $ref", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Spacer(Modifier.height(6.dp))
                                TextButton(
                                    onClick = {
                                        val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("Referencia MB", ref))
                                        Toast.makeText(ctx, "Referencia copiada!", Toast.LENGTH_SHORT).show()
                                    }
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, tint = SecondaryMint, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Copiar Referencia", color = SecondaryMint, fontSize = 12.sp)
                                }
                            }
                        }

                        else -> Text(
                            text = if (vm.paymentMethod.isNotEmpty()) "Cartao associado: ${vm.paymentMethod}"
                            else "Cartao Bancario VeraWatt Pay pronto para autorizacao.",
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 12.sp
                        )
                    }

                    Button(
                        onClick = {
                            if (method == 0 && phone.length < 9) {
                                Toast.makeText(ctx, "Introduza um numero de telemovel valido.", Toast.LENGTH_SHORT).show()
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
                                text = if (method == 1) "Confirmar Liquidacao" else "Liquidar Fatura Agora",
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
