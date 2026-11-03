package com.vera_watt.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import com.vera_watt.ui.theme.*

@Composable
fun SimulatorScreen() {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    var panels by remember { mutableFloatStateOf(4f) }
    var bi by remember { mutableStateOf(true) }
    var cut by remember { mutableFloatStateOf(35f) }
    val ctx = LocalContext.current

    val kwhSaved = panels.toInt() * 420.0 + (145 * 24 * 365 / 1000.0) * (cut / 100.0)
    val euros = kwhSaved * 0.15 + if (bi) 60.0 else 0.0
    val invest = panels.toInt() * 350.0
    val co2 = kwhSaved * 0.2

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
                text = "Calcula o retorno da tua instalacao fotovoltaica e automacao",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
            )
        }

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = glassColor,
            border = glassBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Paineis Fotovoltaicos", fontWeight = FontWeight.SemiBold)
                    Text("${panels.toInt()} paineis", color = SecondaryMint, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = panels,
                    onValueChange = { panels = it },
                    valueRange = 0f..12f,
                    steps = 11,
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
                    Column {
                        Text("Tarifa Bi-Horaria Inteligente", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Otimiza consumos no horario de vazio",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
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
                    Text("Corte de Standby (Smart Things)", fontWeight = FontWeight.SemiBold)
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
            border = BorderStroke(1.dp, SecondaryMint.copy(alpha = 0.38f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "PROJECAO ANUAL ESTIMADA",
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
                    Text("Poupanca Anual", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                    Text(
                        "%.0f EUR / ano".format(euros),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 24.sp,
                        color = SecondaryMint
                    )
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Energia Poupada / Gerada", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                    Text("%.0f kWh".format(kwhSaved), fontWeight = FontWeight.Bold)
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Emissoes CO2 Evitadas", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                    Text("%.0f kg".format(co2), fontWeight = FontWeight.Bold)
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Retorno do Investimento (ROI)", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                    Text(
                        if (euros > 0 && invest > 0) "%.1f anos".format(invest / euros) else "Imediato",
                        fontWeight = FontWeight.Bold,
                        color = SecondaryMint
                    )
                }
            }
        }

        Button(
            onClick = {
                Toast.makeText(
                    ctx,
                    "Proposta de instalacao enviada para o seu e-mail!",
                    Toast.LENGTH_SHORT
                ).show()
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
        ) {
            Icon(Icons.Default.SolarPower, contentDescription = null, tint = Color.White)
            Spacer(Modifier.width(8.dp))
            Text(
                "Solicitar Proposta Personalizada",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }

        Spacer(Modifier.height(110.dp))
    }
}
