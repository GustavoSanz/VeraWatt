package com.vera_watt.model

// Tarifas alinhadas com o Semáforo de Preço em Tempo Real do Portal Web VeraWatt
enum class Tariff(val label: String, val price: Double) {
    VAZIO("Vazio (Económica)", 0.114),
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
    val status: InvoiceStatus,
    val dueDate: String = ""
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

enum class SmartDeviceType(val label: String) {
    LIGHT_RGB("Iluminação RGB"),
    SMART_TV("Smart TV & Media"),
    CLIMATE_AC("Climatização AC"),
    APPLIANCE("Eletrodoméstico"),
    WATER_HEATER("Águas Quentes"),
    ENERGY_METER("Medidor & Quadro")
}

data class SmartDevice(
    val id: Int,
    val name: String,
    val brand: String,
    val room: String,
    val wattsUsage: Int,
    val isOn: Boolean = true,
    val ecoOptimized: Boolean = true,
    val type: SmartDeviceType = SmartDeviceType.APPLIANCE,
    // Controlos de Iluminação RGB & WiZ v2 Real:
    val colorHex: Long = 0xFF10B981,
    val colorName: String = "Verde Esmeralda",
    val brightness: Int = 85,
    val lightEffect: String = "Estático",
    val colorTempKelvin: Int = 0,
    val wizIp: String = "",
    val wizMac: String = "",
    val isRealHardware: Boolean = false,
    // Controlos de Smart TV:
    val tvInput: String = "Netflix",
    val tvVolume: Int = 28,
    val tvMuted: Boolean = false,
    val tvChannel: Int = 1,
    val tvAmbilight: Boolean = false,
    val tvPictureMode: String = "Cinema HDR",
    val atvPaired: Boolean = false,
    val tvDriver: String = "",
    val vidaaCertInstalled: Boolean = false,
    val isSaved: Boolean = false,
    // Controlos de Climatização AC / Termoacumulador:
    val targetTemp: Int = 22,
    val acMode: String = "WindFree Eco",
    val fanSpeed: String = "Auto",
    // Controlos de Eletrodomésticos e Medidor:
    val programMode: String = "Eco 40-60 (Pico Solar)",
    val statusNote: String = "Sincronizado via Matter 1.4"
)

data class Bar(
    val label: String,
    val consumption: Float,
    val solar: Float
)

data class NewsArticle(
    val id: Int,
    val title: String,
    val summary: String,
    val content: String,
    val category: String,
    val date: String,
    val readTime: String,
    val impact: String,
    val author: String = "Equipa VeraWatt",
    val isFeatured: Boolean = false
)

data class PartnerOffer(
    val id: Int,
    val nomeEmpresa: String,
    val badgePatrocinador: String,
    val especialidade: String,
    val precoPorKwpEur: Double,
    val garantiaAnos: Int,
    val prazoDias: Int,
    val avaliacao: Double,
    val corHex: Long = 0xFF10B981
)

data class SolarProposal(
    val id: Int,
    val codigoDossier: String,
    val faturaMensalEur: Double,
    val paineis: Int,
    val potenciaKwp: Double,
    val poupancaAnualEur: Double,
    val paybackAnos: Double,
    val estado: String,
    val estadoLabel: String,
    val parceiroEscolhido: String = "",
    val parceiroNome: String = "",
    val orcamentoEur: Double? = null,
    val respostaParceiro: String = "",
    val criadoEm: String = ""
)

data class EnergyOffer(
    val codigoOferta: String,
    val empresa: String,
    val tarifa: String,
    val tipoTarifa: String,
    val precoKwh: Double,
    val potenciaDia: Double,
    val potenciaRefKva: Double,
    val estimativaMensalEur: Double,
    val fidelizacaoMeses: Int,
    val duracaoTexto: String,
    val energiaVerde: Boolean,
    val faturacaoNota: String,
    val urlOficial: String,
    val fichaUrl: String,
    val fonteOrigem: String,
    val atualizadoEm: String
)

data class EcoReward(
    val codigo: String,
    val titulo: String,
    val descricao: String,
    val categoria: String,
    val custoPontos: Int,
    val descontoPct: Double,
    val descontoEur: Double
)

data class EcoRedemption(
    val idResgate: Int,
    val codigoCupao: String,
    val titulo: String,
    val categoria: String,
    val custoPontos: Int,
    val valorDescontoEur: Double,
    val estado: String,
    val nota: String,
    val criadoEm: String
)

data class EcoPendingInvoice(
    val idFatura: Int,
    val titulo: String,
    val numeroDocumento: String,
    val valorTotal: Double
)

data class AiContractRecommendation(
    val codigoOferta: String,
    val empresa: String,
    val tarifa: String,
    val estimativaMensalEur: Double,
    val paineisRecomendados: Int,
    val potenciaKvaSugerida: Double,
    val motivo: String,
    val dicaExtra: String,
    val fonteIa: String
)
