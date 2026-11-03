package com.vera_watt.model

// Tarifas alinhadas com o Semáforo de Preço em Tempo Real do Portal Web VeraWatt
enum class Tariff(val label: String, val price: Double) {
    VAZIO("Vazio (Economica)", 0.114),
    CHEIAS("Fora de Vazio (Cheias)", 0.148),
    PONTA("Horas de Ponta", 0.232)
}

enum class InvoiceStatus(val label: String) {
    PAID("Liquidada"),
    PENDING("Pendente"),
    OVERDUE("Em Atraso")
}

data class Invoice(
    val id: Int,
    val month: String,
    val energy: Double,
    val power: Double,
    val taxes: Double,
    val status: InvoiceStatus
) {
    val total: Double get() = energy + power + taxes
}

data class EcoAction(
    val id: Int,
    val title: String,
    val points: Int,
    val monthlySaving: Double,
    val done: Boolean = false
)

data class SmartDevice(
    val id: Int,
    val name: String,
    val brand: String,
    val room: String,
    val wattsUsage: Int,
    val isOn: Boolean = true,
    val ecoOptimized: Boolean = true
)

data class Bar(
    val label: String,
    val consumption: Float,
    val solar: Float
)
