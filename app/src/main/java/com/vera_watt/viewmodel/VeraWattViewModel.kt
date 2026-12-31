package com.vera_watt.viewmodel

import android.app.Application
import android.content.Context
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vera_watt.model.*
import com.vera_watt.network.DiscoveredWizBulb
import com.vera_watt.network.WizLightController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class VeraWattViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences("vera_watt_prefs", Context.MODE_PRIVATE)

    val baseServerUrl = "https://bina-server.taila8ef3d.ts.net/verawatt"
    val a51StatusUrl = "https://bina-server.taila8ef3d.ts.net/a51-sec/api/a51/public-status"
    val a51UnlockUrl = "https://bina-server.taila8ef3d.ts.net/a51-sec/unlock"
    private val kaliContingencyUrl = "http://100.121.149.83:9002/api/status"

    private val shieldHttpClient = okhttp3.OkHttpClient.Builder()
        .connectTimeout(5500, TimeUnit.MILLISECONDS)
        .readTimeout(7000, TimeUnit.MILLISECONDS)
        .build()

    private val kaliContingencyClient = okhttp3.OkHttpClient.Builder()
        .connectTimeout(2000, TimeUnit.MILLISECONDS)
        .readTimeout(2500, TimeUnit.MILLISECONDS)
        .build()

    var loggedIn by mutableStateOf(prefs.getBoolean("is_logged_in", false))
    var autoBiometric by mutableStateOf(prefs.getBoolean("auto_biometric", true))
    var hasCompletedOnboarding by mutableStateOf(prefs.getBoolean("has_completed_onboarding", false))
    var hasCompletedSmartThingsIntro by mutableStateOf(prefs.getBoolean("has_completed_smartthings_intro_v1", false))
    var paymentMethod by mutableStateOf(prefs.getString("payment_method", "") ?: "")
    var isDarkMode by mutableStateOf(prefs.getBoolean("is_dark_mode", true))

    fun toggleTheme(dark: Boolean) {
        isDarkMode = dark
        prefs.edit().putBoolean("is_dark_mode", dark).apply()
    }

    fun completeSmartThingsIntro() {
        hasCompletedSmartThingsIntro = true
        prefs.edit().putBoolean("has_completed_smartthings_intro_v1", true).apply()
    }

    fun replaySmartThingsIntro() {
        hasCompletedSmartThingsIntro = false
        prefs.edit().putBoolean("has_completed_smartthings_intro_v1", false).apply()
    }

    fun updatePaymentMethod(method: String) {
        paymentMethod = method
        prefs.edit().putString("payment_method", method).apply()
    }

    var isServerOffline by mutableStateOf(false)
    var isKaliLocked by mutableStateOf(false)
    var isServerOfflineStrict by mutableStateOf(false)
    var isKaliOnline by mutableStateOf(true)
    var isCheckingSecurity by mutableStateOf(false)
    var kaliLockReason by mutableStateOf("A verificar integridade no BinaOS + Kali A51...")
    val isShieldRestricted: Boolean get() = isKaliLocked || isServerOfflineStrict
    var isAppLocked by mutableStateOf(loggedIn && autoBiometric)

    @Volatile
    private var isAppInForeground = true
    @Volatile
    private var lastForegroundResumeAtMs = System.currentTimeMillis()
    @Volatile
    private var securityCheckInFlight = false
    @Volatile
    private var consecutiveOfflineFailures = 0

    fun setAppInForeground(inForeground: Boolean) {
        val wasInBg = !isAppInForeground
        isAppInForeground = inForeground
        if (inForeground && wasInBg) {
            lastForegroundResumeAtMs = System.currentTimeMillis()
            // Evita sustos no exato instante em que a antena/socket do telemóvel está a acordar
            if (isServerOfflineStrict && !isKaliLocked) {
                isServerOfflineStrict = false
                consecutiveOfflineFailures = 0
            }
            viewModelScope.launch {
                delay(900)
                if (isAppInForeground) {
                    checkA51SecurityStatus(manual = false)
                }
            }
        }
    }

    var userId by mutableIntStateOf(prefs.getInt("user_id", 0))
    var userName by mutableStateOf(prefs.getString("user_name", "Utilizador") ?: "Utilizador")
    var userEmail by mutableStateOf(prefs.getString("user_email", "") ?: "")
    var userRole by mutableStateOf(prefs.getString("user_role", "cliente") ?: "cliente")
    var ecoPontos by mutableIntStateOf(prefs.getInt("eco_pontos", 0))
    var contaVerificada by mutableStateOf(prefs.getBoolean("conta_verificada", false))
    var smartToken by mutableStateOf(prefs.getString("smart_token", "") ?: "")
    var userNif by mutableStateOf(prefs.getString("user_nif", "") ?: "")
    var contratoEmpresa by mutableStateOf(prefs.getString("contrato_empresa", "") ?: "")
    var contratoTarifa by mutableStateOf(prefs.getString("contrato_tarifa", "") ?: "")
    var contratoTipo by mutableStateOf(prefs.getString("contrato_tipo", "") ?: "")
    var contratoPrecoKwh by mutableStateOf(prefs.getString("contrato_preco_kwh", "") ?: "")
    var contratoPotenciaDia by mutableStateOf(prefs.getString("contrato_potencia_dia", "") ?: "")
    var contratoFidelizacaoMeses by mutableIntStateOf(prefs.getInt("contrato_fidelizacao_meses", 0))
    var contratoDataFim by mutableStateOf(prefs.getString("contrato_data_fim", "") ?: "")
    var contratoEmFidelidade by mutableStateOf(prefs.getBoolean("contrato_em_fidelidade", false))
    var contratoDiasRestantes by mutableIntStateOf(prefs.getInt("contrato_dias_restantes", 0))
    val hasActiveEnergyContract: Boolean
        get() = contratoEmpresa.isNotBlank() && userNif.isNotBlank()

    val energyOffers = mutableStateListOf<EnergyOffer>()
    var offersLastSync by mutableStateOf("")
    var offersNextSync by mutableStateOf("")
    var offersSourcesSummary by mutableStateOf("")
    var omieSpotEurKwh by mutableStateOf<Double?>(null)
    var omieTodayCent by mutableStateOf<Double?>(null)
    var offersConsumoRefKwh by mutableDoubleStateOf(250.0)
    var offersConsumoBaseReal by mutableStateOf(false)
    var isLoadingOffers by mutableStateOf(false)
    var isSavingContract by mutableStateOf(false)

    val isAdminUser: Boolean
        get() = userRole.equals("admin", ignoreCase = true) ||
                userEmail.equals("sanzgustavo2@gmail.com", ignoreCase = true) ||
                userEmail.equals("lucasw4y@gmail.com", ignoreCase = true)

    fun saveUserData(
        id: Int = 1,
        nome: String,
        email: String,
        role: String,
        pontos: Int = 0,
        verificada: Boolean = false,
        tokenSmart: String = "",
        nif: String = "",
        contratoEmp: String = "",
        contratoTar: String = "",
        contratoTp: String = "",
        contratoKwh: String = "",
        contratoDia: String = "",
        contratoFidel: Int = 0,
        contratoFim: String = "",
        numPaineis: Int = 0,
        potenciaKva: Double = 4.60
    ) {
        val resolvedRole = if (
            email.equals("sanzgustavo2@gmail.com", ignoreCase = true) ||
            email.equals("lucasw4y@gmail.com", ignoreCase = true)
        ) "admin" else role

        val accountChanged = userId != id
        if (accountChanged) {
            smartDevices.clear()
            discoveredWizBulbs.clear()
            solarProposals.clear()
            tvPairedCache.clear()
            recentUserTouchAt.clear()
            wizBulbIp = ""
            wizBulbMac = ""
            wizConnected = false
            wizStatusMessage = "Ainda não procuraste dispositivos. Toca em 'Procurar nas Proximidades' ou '+ Novo'."
            refreshInstantWatts()
        }

        userId = id
        userName = nome
        userEmail = email
        userRole = resolvedRole
        ecoPontos = pontos
        contaVerificada = verificada
        if (tokenSmart.isNotBlank()) {
            smartToken = tokenSmart.trim()
        }
        userNif = nif.trim()
        contratoEmpresa = contratoEmp.trim()
        contratoTarifa = contratoTar.trim()
        contratoTipo = contratoTp.trim()
        contratoPrecoKwh = contratoKwh.trim()
        contratoPotenciaDia = contratoDia.trim()
        contratoFidelizacaoMeses = contratoFidel
        contratoDataFim = contratoFim.trim()
        configuredPanels = numPaineis.coerceIn(0, 20)
        contratoPotenciaKva = potenciaKva

        prefs.edit()
            .putInt("user_id", id)
            .putString("user_name", nome)
            .putString("user_email", email)
            .putString("user_role", resolvedRole)
            .putInt("eco_pontos", pontos)
            .putBoolean("conta_verificada", verificada)
            .putString("smart_token", smartToken)
            .putString("user_nif", userNif)
            .putString("contrato_empresa", contratoEmpresa)
            .putString("contrato_tarifa", contratoTarifa)
            .putString("contrato_tipo", contratoTipo)
            .putString("contrato_preco_kwh", contratoPrecoKwh)
            .putString("contrato_potencia_dia", contratoPotenciaDia)
            .putInt("contrato_fidelizacao_meses", contratoFidelizacaoMeses)
            .putString("contrato_data_fim", contratoDataFim)
            .putInt("configured_panels", configuredPanels)
            .apply()
        loadSavedDevicesFromLocalPrefs()
        fetchInvoices()
        syncTelemetryWithServer("tick")
        fetchMySolarProposals()
        fetchMyContract()
        fetchEcoState()
    }

    fun clearUserData() {
        userId = 0
        userName = "Utilizador"
        userEmail = ""
        userRole = "cliente"
        ecoPontos = 0
        contaVerificada = false
        smartToken = ""
        userNif = ""
        contratoEmpresa = ""
        contratoTarifa = ""
        contratoTipo = ""
        contratoPrecoKwh = ""
        contratoPotenciaDia = ""
        contratoFidelizacaoMeses = 0
        contratoDataFim = ""
        contratoEmFidelidade = false
        contratoDiasRestantes = 0
        smartDevices.clear()
        discoveredWizBulbs.clear()
        solarProposals.clear()
        energyOffers.clear()
        tvPairedCache.clear()
        recentUserTouchAt.clear()
        wizBulbIp = ""
        wizBulbMac = ""
        wizConnected = false
        wizStatusMessage = "Ainda não procuraste dispositivos. Toca em 'Procurar nas Proximidades' ou '+ Novo'."
        refreshInstantWatts()
        prefs.edit()
            .remove("user_id")
            .remove("user_name")
            .remove("user_email")
            .remove("user_role")
            .remove("eco_pontos")
            .remove("conta_verificada")
            .remove("smart_token")
            .remove("user_nif")
            .remove("contrato_empresa")
            .remove("contrato_tarifa")
            .remove("contrato_tipo")
            .remove("contrato_preco_kwh")
            .remove("contrato_potencia_dia")
            .remove("contrato_fidelizacao_meses")
            .remove("contrato_data_fim")
            .remove("contrato_em_fidelidade")
            .remove("contrato_dias_restantes")
            .remove("wiz_bulb_ip")
            .remove("wiz_bulb_mac")
            .apply()
    }

    fun saveLoginSession(login: Boolean, completeOnboarding: Boolean? = null) {
        loggedIn = login
        prefs.edit().putBoolean("is_logged_in", login).apply()
        if (!login) {
            clearUserData()
        }
        if (completeOnboarding != null) {
            hasCompletedOnboarding = completeOnboarding
            prefs.edit().putBoolean("has_completed_onboarding", completeOnboarding).apply()
        }
    }

    fun toggleAutoBiometric(enabled: Boolean) {
        autoBiometric = enabled
        prefs.edit().putBoolean("auto_biometric", enabled).apply()
    }

    fun activateKaliLockFromBody(body: String?, fallbackReason: String = "Santuário selado pelo Guardião Kali A51 (Véu Escarlate da Damselette).") {
        var parsedReason = fallbackReason
        if (!body.isNullOrBlank()) {
            try {
                val obj = JSONObject(body)
                val r = obj.optString("reason", obj.optString("erro", "")).trim()
                if (r.isNotEmpty()) parsedReason = r
            } catch (_: Exception) {}
        }
        viewModelScope.launch(Dispatchers.Main) {
            isKaliLocked = true
            isServerOfflineStrict = false
            isServerOffline = true
            isLiveSyncedWithServer = false
            kaliLockReason = parsedReason
        }
    }

    fun checkA51SecurityStatus(manual: Boolean = false) {
        if (!manual && (!isAppInForeground || securityCheckInFlight)) {
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            securityCheckInFlight = true
            withContext(Dispatchers.Main) { isCheckingSecurity = true }
            try {
                // Pequena margem se acabou de acordar de ecrã desligado/background para rede estabilizar
                if (!manual) {
                    val sinceResume = System.currentTimeMillis() - lastForegroundResumeAtMs
                    if (sinceResume in 0..1400) {
                        delay(1400 - sinceResume)
                    }
                    if (!isAppInForeground) return@launch
                }

                var resultCode = 0
                var resultBody: String? = null
                val maxAttempts = 2
                for (attempt in 1..maxAttempts) {
                    try {
                        val req = okhttp3.Request.Builder()
                            .url("$a51StatusUrl?t=${System.currentTimeMillis()}")
                            .header("Cache-Control", "no-store")
                            .build()
                        val resp = shieldHttpClient.newCall(req).execute()
                        resultCode = resp.code
                        resultBody = resp.body?.string()
                        if (resultCode == 423 || (resp.isSuccessful && !resultBody.isNullOrBlank())) {
                            break
                        }
                    } catch (_: Exception) {
                        resultCode = 0
                        resultBody = null
                    }
                    if (attempt < maxAttempts) {
                        delay(1200)
                    }
                }

                if (resultCode == 423) {
                    activateKaliLockFromBody(resultBody)
                    return@launch
                }

                if (resultCode in 200..299 && !resultBody.isNullOrBlank()) {
                    val json = JSONObject(resultBody)
                    val lk = json.optJSONObject("lockdown")
                    val locked = lk?.optBoolean("locked", false) ?: false
                    val reason = lk?.optString("reason", "Santuário selado pelo Kali A51")?.takeIf { it.isNotBlank() }
                        ?: "Santuário selado pelo Kali A51"
                    val kaliUp = json.optBoolean("online", false)
                    consecutiveOfflineFailures = 0
                    withContext(Dispatchers.Main) {
                        isKaliOnline = kaliUp
                        isServerOfflineStrict = false
                        isKaliLocked = locked
                        isServerOffline = locked
                        if (locked) {
                            kaliLockReason = reason
                            isLiveSyncedWithServer = false
                        } else {
                            kaliLockReason = ""
                        }
                    }
                } else {
                    handleStrictOfflineState(manual)
                }
            } catch (_: Exception) {
                handleStrictOfflineState(manual)
            } finally {
                securityCheckInFlight = false
                withContext(Dispatchers.Main) { isCheckingSecurity = false }
            }
        }
    }

    private suspend fun handleStrictOfflineState(manual: Boolean = false) {
        if (!manual && !isAppInForeground) {
            return
        }

        // 1. Verificar se o próprio BinaOS responde diretamente via api_version.php (evita falso offline se só o proxy /a51-sec oscilou)
        var binaDirectReachable = false
        try {
            val vReq = okhttp3.Request.Builder().url("$baseServerUrl/api_version.php?t=${System.currentTimeMillis()}").build()
            val vResp = shieldHttpClient.newCall(vReq).execute()
            if (vResp.code == 423) {
                val b = vResp.body?.string()
                activateKaliLockFromBody(b)
                return
            }
            binaDirectReachable = vResp.isSuccessful
            vResp.close()
        } catch (_: Exception) {}

        if (binaDirectReachable) {
            consecutiveOfflineFailures = 0
            withContext(Dispatchers.Main) {
                isServerOfflineStrict = false
                isServerOffline = false
            }
            return
        }

        // 2. Consultar Sentinela Kali A51 para confirmar se o BinaOS caiu mesmo
        var kaliUp = false
        var kaliConfirmsServerOffline = false
        try {
            val kReq = okhttp3.Request.Builder().url(kaliContingencyUrl).build()
            val kResp = kaliContingencyClient.newCall(kReq).execute()
            val kBody = kResp.body?.string()
            kaliUp = kResp.isSuccessful
            if (kaliUp && !kBody.isNullOrBlank()) {
                val kJson = JSONObject(kBody)
                kaliConfirmsServerOffline = kJson.optBoolean("server_was_offline", false) ||
                    (kJson.optInt("consecutive_misses", 0) >= 2)
            }
        } catch (_: Exception) {}

        consecutiveOfflineFailures++

        // Só mostra o bloqueio rigoroso se:
        // a) A Sentinela Kali confirmar explicitamente que o BinaOS caiu; OU
        // b) Utilizador pediu verificação manual; OU
        // c) 2 ciclos completos seguidos com retentativa confirmarem falha real em primeiro plano
        if (!manual && !kaliConfirmsServerOffline && consecutiveOfflineFailures < 2) {
            return
        }

        val strictMsg = if (kaliUp) {
            "BinaOS está desligado ou inalcançável — Sentinela Kali A51 assumiu Modo Rigoroso e suspendeu a VeraWatt."
        } else {
            "BinaOS desligado e sem ligação ao servidor — Modo Rigoroso Kali A51 suspendeu operações remotas e locais."
        }
        withContext(Dispatchers.Main) {
            isKaliOnline = kaliUp
            isServerOfflineStrict = true
            isKaliLocked = false
            isServerOffline = true
            isLiveSyncedWithServer = false
            kaliLockReason = strictMsg
        }
    }

    fun checkServerStatus() {
        checkA51SecurityStatus()
    }

    var hasUpdateAvailable by mutableStateOf(false)
    var latestVersionName by mutableStateOf("")
    var updateMessage by mutableStateOf("")
    var updateDownloadUrl by mutableStateOf("")
    var isCheckingUpdate by mutableStateOf(false)
    var updateCheckedFeedback by mutableStateOf<String?>(null)

    fun dismissUpdateDialog() {
        hasUpdateAvailable = false
    }

    fun checkForUpdates(manual: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            isCheckingUpdate = true
            try {
                val req = okhttp3.Request.Builder()
                    .url("$baseServerUrl/api_version.php")
                    .build()
                val resp = shieldHttpClient.newCall(req).execute()
                val body = resp.body?.string()
                if (resp.code == 423) {
                    activateKaliLockFromBody(body)
                } else if (resp.isSuccessful && body != null) {
                    val json = org.json.JSONObject(body)
                    val serverCode = json.optInt("version_code", com.vera_watt.AppVersion.CODE)
                    val serverName = json.optString("version_name", com.vera_watt.AppVersion.NAME)
                    val msg = json.optString("message", "")
                    val url = json.optString(
                        "store_url",
                        json.optString("download_url", "https://gustavosanz.github.io/Stopp-Store/verawatt.html")
                    )

                    withContext(Dispatchers.Main) {
                        if (serverCode > com.vera_watt.AppVersion.CODE) {
                            hasUpdateAvailable = true
                            latestVersionName = serverName
                            updateMessage = msg
                            updateDownloadUrl = url
                        } else if (manual) {
                            updateCheckedFeedback = "A aplicação está atualizada (v${com.vera_watt.AppVersion.NAME})."
                        }
                    }
                }
            } catch (e: Exception) {
                if (manual) {
                    withContext(Dispatchers.Main) {
                        updateCheckedFeedback = "Não foi possível verificar atualizações."
                    }
                }
            } finally {
                withContext(Dispatchers.Main) {
                    isCheckingUpdate = false
                }
            }
        }
    }

    var watts by mutableIntStateOf(850)
    var solarWatts by mutableIntStateOf(1200)
    var todayKwhConsumed by mutableDoubleStateOf(0.0)
    var todayKwhProduced by mutableDoubleStateOf(0.0)
    var todayCostEur by mutableDoubleStateOf(0.0)
    var isLiveSyncedWithServer by mutableStateOf(false)
    var liveSyncLabel by mutableStateOf("A ligar ao servidor...")
    var solarSourceLabel by mutableStateOf("Irradiância Solar Real (Open-Meteo)")
    val liveBars7d = mutableStateListOf<Bar>()
    private val telemetryHttpClient = okhttp3.OkHttpClient()

    var tariff by mutableStateOf(Tariff.CHEIAS)
    var period by mutableIntStateOf(0)        // 0 semanal, 1 mensal, 2 anual
    var showCost by mutableStateOf(false)
    var isNothingMode by mutableStateOf(false)
    var activeSmartScene by mutableStateOf("SolarEco")
    var configuredPanels by mutableIntStateOf(prefs.getInt("configured_panels", 0))
    var contratoPotenciaKva by mutableDoubleStateOf(prefs.getFloat("contrato_potencia_kva", 4.60f).toDouble())
    var hasCompletedSolarSetup by mutableStateOf(prefs.getBoolean("completed_solar_setup_v1", false))

    val ecoRewards = mutableStateListOf<EcoReward>()
    val ecoRedemptions = mutableStateListOf<EcoRedemption>()
    val ecoPendingInvoices = mutableStateListOf<EcoPendingInvoice>()
    var isLoadingEco by mutableStateOf(false)
    var isRedeemingEco by mutableStateOf(false)

    var aiContractRecommendation by mutableStateOf<AiContractRecommendation?>(null)
    var isAskingAiContract by mutableStateOf(false)

    private val aiOllamaClient = okhttp3.OkHttpClient.Builder()
        .connectTimeout(5000, TimeUnit.MILLISECONDS)
        .readTimeout(35000, TimeUnit.MILLISECONDS)
        .build()

    fun updateConfiguredPanels(count: Int) {
        val clamped = count.coerceIn(0, 16)
        configuredPanels = clamped
        prefs.edit().putInt("configured_panels", clamped).apply()
        syncTelemetryWithServer("configurar_paineis", JSONObject().put("num_paineis", clamped))
    }

    fun completeFirstTimeSolarSetup(count: Int) {
        val clamped = count.coerceIn(0, 16)
        configuredPanels = clamped
        hasCompletedSolarSetup = true
        prefs.edit()
            .putInt("configured_panels", clamped)
            .putBoolean("completed_solar_setup_v1", true)
            .apply()
        syncTelemetryWithServer("configurar_paineis", JSONObject().put("num_paineis", clamped))
    }

    // Estado real do Scanner Multi-Marca de Rede Local (Matter / SSDP :1900 / UDP :38899 / LAN)
    var wizBulbIp by mutableStateOf(
        (prefs.getString("wiz_bulb_ip", "") ?: "").trim()
    )
    var wizBulbMac by mutableStateOf(
        (prefs.getString("wiz_bulb_mac", "") ?: "").trim()
    )
    var isScanningWiz by mutableStateOf(false)
    var wizConnected by mutableStateOf(false)
    var isRemoteCloudMode by mutableStateOf(false)
    var wizStatusMessage by mutableStateOf(
        "Ainda não procuraste dispositivos. Toca em 'Procurar nas Proximidades' ou '+ Novo'."
    )
    val discoveredWizBulbs = mutableStateListOf<DiscoveredWizBulb>()

    // Estado de Emparelhamento Android TV (:6467 PIN) & VIDAA (:36669 mTLS + PIN)
    var tvPairPromptIp by mutableStateOf<String?>(null)
    var tvPairPromptDriver by mutableStateOf("castv2")
    var tvPairPinLength by mutableIntStateOf(6)
    var tvPairSessionId by mutableStateOf<String?>(null)
    var tvPairBusy by mutableStateOf(false)
    var tvPairStatusMessage by mutableStateOf("")
    var vidaaCertPromptIp by mutableStateOf<String?>(null)
    var vidaaCertBusy by mutableStateOf(false)
    var vidaaCertMessage by mutableStateOf("")
    private val recentUserTouchAt = ConcurrentHashMap<String, Long>()
    private val tvPairedCache = ConcurrentHashMap<String, Boolean>()
    private val tvKeyQueue = Channel<Pair<Int, String>>(Channel.UNLIMITED)

    val invoices = mutableStateListOf<Invoice>()

    val ecoActions = mutableStateListOf(
        EcoAction(1, "Programar a máquina de lavar para as 13:30 (pico solar)", 10, 4.5, true),
        EcoAction(2, "Desligar aparelhos em standby à noite via Smart Things", 15, 9.0, false),
        EcoAction(3, "Usar forno e loiça fora da ponta (após as 22:00)", 8, 3.2, false),
        EcoAction(4, "Ativar Modo Eco Solar na Iluminação e Rede Local", 12, 5.8, true)
    )

    // Lista 100% real de dispositivos detetados na rede Wi-Fi local (Zero eletrodomésticos inventados!)
    val smartDevices = mutableStateListOf<SmartDevice>()

    // Propostas B2B e Catálogo de Patrocinadores/Parceiros Certificados
    val partnerCatalog = mutableStateListOf<PartnerOffer>()
    val solarProposals = mutableStateListOf<SolarProposal>()
    var isSubmittingProposal by mutableStateOf(false)

    val newsArticles = mutableStateListOf(
        NewsArticle(
            id = 1,
            title = "Fundo Ambiental 2026: Novos Apoios até 85% para Baterias e Painéis Solares",
            summary = "O novo programa estatal comparticipa a instalação de sistemas fotovoltaicos e armazenamento inteligente residencial até 3.000 EUR por habitação.",
            content = "O Ministério do Ambiente e Energia confirmou a abertura da nova fase do Programa de Apoio a Edifícios Mais Sustentáveis 2026. Os clientes residenciais que instalem painéis solares fotovoltaicos em conjunto com baterias de armazenamento LFP beneficiam de uma taxa de comparticipação de até 85%, com um teto máximo de 3.000 EUR.\n\nAtravés da VeraWatt, todos os instaladores certificados da nossa rede parceira trabalham com equipamentos elegíveis pelo Fundo Ambiental e organizamos os teus dados de consumo na Área de Cliente para agilizar a candidatura.",
            category = "Apoios & Fundos",
            date = "Hoje, 10:30",
            readTime = "3 min",
            impact = "Até 3.000 EUR de reembolso direto",
            author = "Equipa Regulatória VeraWatt",
            isFeatured = true
        ),
        NewsArticle(
            id = 2,
            title = "Como Otimizar a Bateria Solar nas Horas de Ponta (18h00 - 22h00)",
            summary = "Descobre como programar o teu inversor e tomadas Smart Things para zerar o consumo da rede elétrica durante o período tarifário mais caro do dia.",
            content = "Nos contratos bi-horários e tri-horários em Portugal, o período entre as 18h00 e as 22h00 concentra o custo mais elevado por kWh (0,232 EUR/kWh). Ao ativares o modo 'Reserva de Ponta' na aplicação VeraWatt, a bateria armazena o excedente solar gerado entre as 11h00 e as 16h00 para descarregar prioritariamente ao final da tarde.\n\nAlém disso, o Hub Smart Things desliga automaticamente consumos em standby e adia ciclos de máquinas de lavar e carregamento de veículos elétricos para depois das 22h00 (Tarifa de Vazio a 0,114 EUR/kWh).",
            category = "Dicas de Poupança",
            date = "Ontem, 17:15",
            readTime = "4 min",
            impact = "-38% na fatura mensal",
            author = "Engenharia de Eficiência VeraWatt",
            isFeatured = true
        ),
        NewsArticle(
            id = 3,
            title = "Protocolo Matter 1.4 e Smart Things: Mais de 500 Marcas Numa Só App",
            summary = "A nova atualização da plataforma VeraWatt integra nativamente inversores, bombas de calor Bosch, iluminação Philips Hue e medidores Shelly sem hubs extra.",
            content = "A fragmentação da domótica terminou. Com a atualização da plataforma VeraWatt, a nossa chave de sincronização API Smart Things comunica diretamente com dispositivos de mais de 500 fabricantes.\n\nO sistema lê a produção solar instantânea e cruza-a com a previsão meteorológica das próximas 24 horas: se estiver previsto sol forte ao meio-dia, a bomba de calor pré-aquece o depósito de águas quentes sanitárias a custo zero.",
            category = "Smart Things & IoT",
            date = "01 Nov 2026",
            readTime = "3 min",
            impact = "+150 Eco-Pontos / mês",
            author = "Laboratório IoT VeraWatt"
        ),
        NewsArticle(
            id = 4,
            title = "Mercado Ibérico (MIBEL): Energia Solar Reduz Preço Grossista em 42%",
            summary = "O recorde de produção renovável em Portugal e Espanha continua a baixar o preço médio nas horas solares entre as 10h00 e as 16h00.",
            content = "Os dados mais recentes da REN e do operador OMIE mostram que a injeção solar fotovoltaica e hídrica em Portugal atingiu 88% do consumo nacional no último trimestre. Este marco reflete-se diretamente nos clientes VeraWatt com tarifas dinâmicas e bi-horárias.",
            category = "Mercado Elétrico",
            date = "29 Out 2026",
            readTime = "5 min",
            impact = "Tarifa Vazio: 0,114 EUR/kWh",
            author = "Observatório Energético Ibérico"
        ),
        NewsArticle(
            id = 5,
            title = "Carregamento Bidirecional V2H: O Teu Carro Elétrico Como Bateria da Casa",
            summary = "Wallboxes compatíveis com a plataforma VeraWatt permitem alimentar a habitação a partir da bateria do veículo elétrico durante picos tarifários.",
            content = "A tecnologia Vehicle-to-Home (V2H) já pode ser monitorizada pela plataforma VeraWatt em instalações executadas por parceiros certificados. Com uma bateria média de 60 kWh, um automóvel elétrico armazena energia suficiente para alimentar uma moradia portuguesa durante 4 a 5 dias completos.",
            category = "Mobilidade Elétrica",
            date = "25 Out 2026",
            readTime = "4 min",
            impact = "Autonomia até 95%",
            author = "Divisão Mobilidade VeraWatt"
        ),
        NewsArticle(
            id = 6,
            title = "Comunidades de Energia Renovável: Partilha Excedente Solar com Vizinhos",
            summary = "Já podes acompanhar ou planear comunidades de energia solar com vizinhos num raio de 2 km e acumular Eco-Pontos pela poupança em casa.",
            content = "Se pretendes aderir ao Autoconsumo Coletivo ou instalar painéis em parceria com vizinhos ligados ao mesmo posto de transformação, a VeraWatt ajuda a simular a viabilidade e liga o grupo a instaladores certificados.\n\nAlém disso, cada kWh gerido e otimizado através da app acumula +10 Eco-Pontos no Clube de Fidelização VeraWatt.",
            category = "Sustentabilidade",
            date = "20 Out 2026",
            readTime = "3 min",
            impact = "1 kWh injetado = 10 Eco-Pontos",
            author = "Comunidades Solares VeraWatt"
        )
    )

    fun fetchNews() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val url = "$baseServerUrl/api_noticias.php"
                val req = okhttp3.Request.Builder().url(url).build()
                val resp = shieldHttpClient.newCall(req).execute()
                val body = resp.body?.string()
                if (resp.code == 423) {
                    activateKaliLockFromBody(body)
                } else if (resp.isSuccessful && body != null) {
                    val json = org.json.JSONObject(body)
                    if (json.optBoolean("sucesso", false)) {
                        val arr = json.optJSONArray("noticias")
                        if (arr != null && arr.length() > 0) {
                            val list = mutableListOf<NewsArticle>()
                            for (idx in 0 until arr.length()) {
                                val item = arr.getJSONObject(idx)
                                list.add(
                                    NewsArticle(
                                        id = item.optInt("id", idx + 1),
                                        title = item.optString("titulo"),
                                        summary = item.optString("resumo"),
                                        content = item.optString("conteudo"),
                                        category = item.optString("categoria", "Energia"),
                                        date = item.optString("data", "Hoje"),
                                        readTime = item.optString("tempo_leitura", "3 min"),
                                        impact = item.optString("impacto_poupanca", "Ecossistema VeraWatt"),
                                        author = item.optString("autor", "Equipa VeraWatt"),
                                        isFeatured = item.optBoolean("destaque", false)
                                    )
                                )
                            }
                            withContext(Dispatchers.Main) {
                                newsArticles.clear()
                                newsArticles.addAll(list)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                // Manter feed local offline
            }
        }
    }

    private fun refreshInstantWatts() {
        val activeDeviceLoad = smartDevices.filter { it.isOn }.sumOf { it.wattsUsage }
        watts = (activeDeviceLoad + 160).coerceIn(120, 3500)
    }

    /**
     * Procura verdadeira na rede local por dispositivos de qualquer marca nas proximidades
     * (Samsung, LG, Philips Hue, WiZ, Shelly, Sonoff, Tuya, Xiaomi, Bosch, Routers, etc.)
     */
    fun scanForRealWizBulbs() {
        if (isScanningWiz) return
        viewModelScope.launch {
            isScanningWiz = true
            val ownIp = WizLightController.getLocalDeviceIp(getApplication())
            val subnet = WizLightController.getLocalSubnetPrefix(getApplication())
            val remoteAway = ownIp.isEmpty() || !ownIp.startsWith("192.168.1.")
            isRemoteCloudMode = remoteAway
            wizStatusMessage = if (remoteAway) {
                "A sincronizar dispositivos via BinaOS Cloud (fora da rede de casa)..."
            } else {
                "A procurar dispositivos multi-marca nas proximidades ($subnet.x)..."
            }

            // Preservar dispositivos já guardados/emparelhados pelo utilizador (nunca apagar em 4G/fora de casa!)
            val preservedByKey = smartDevices.associateBy { it.wizIp.ifBlank { it.id.toString() } }.toMutableMap()
            val allowBridge = ownIp.startsWith("192.168.1.") ||
                preservedByKey.values.any { it.wizIp.startsWith("192.168.1.") }

            val realDevices = WizLightController.scanRealNetworkAndLights(
                getApplication(),
                wizBulbIp,
                smartToken,
                allowServerBridge = allowBridge
            )
            val foundBulbs = WizLightController.discoverWizBulbs(
                getApplication(),
                smartToken,
                allowServerBridge = allowBridge
            )

            discoveredWizBulbs.clear()
            discoveredWizBulbs.addAll(foundBulbs)

            val mergedList = mutableListOf<SmartDevice>()
            val seenKeys = mutableSetOf<String>()
            for (d in realDevices) {
                val key = d.wizIp.ifBlank { d.id.toString() }
                val prev = preservedByKey[key]
                seenKeys.add(key)
                mergedList.add(
                    if (prev != null) {
                        d.copy(
                            isSaved = prev.isSaved || d.isSaved,
                            atvPaired = prev.atvPaired || d.atvPaired,
                            wizMac = d.wizMac.ifBlank { prev.wizMac },
                            tvDriver = d.tvDriver.ifBlank { prev.tvDriver },
                            vidaaCertInstalled = prev.vidaaCertInstalled || d.vidaaCertInstalled
                        )
                    } else d
                )
            }
            // Qualquer dispositivo guardado que esteja desligado/inacessível agora mantém-se visível na lista!
            for ((key, prev) in preservedByKey) {
                if (prev.isSaved && key !in seenKeys) {
                    mergedList.add(
                        prev.copy(
                            isOn = false,
                            wattsUsage = if (prev.type == SmartDeviceType.SMART_TV) 2 else 0,
                            statusNote = if (remoteAway) "Guardado • Controlo via BinaOS Cloud" else "Guardado • Em Standby / Sem resposta"
                        )
                    )
                }
            }
            smartDevices.clear()
            smartDevices.addAll(mergedList)
            saveDevicesToLocalPrefs()
            refreshInstantWatts()

            val lightCount = smartDevices.count { it.type == SmartDeviceType.LIGHT_RGB }
            val savedCount = smartDevices.count { it.isSaved }

            if (foundBulbs.isNotEmpty()) {
                val primary = foundBulbs.first()
                applyDiscoveredWizBulb(primary)
                wizStatusMessage = if (remoteAway) {
                    "Modo Remoto BinaOS • ${smartDevices.size} dispositivo(s) (${savedCount} guardado(s))"
                } else {
                    "Detetados: ${smartDevices.size} disp. ($lightCount luz, $savedCount guardado(s))"
                }
            } else if (smartDevices.isNotEmpty()) {
                wizConnected = lightCount > 0
                wizStatusMessage = if (remoteAway) {
                    "Modo Remoto BinaOS • ${smartDevices.size} disp. prontos via Internet"
                } else {
                    "Detetados ${smartDevices.size} dispositivo(s) em $subnet.x"
                }
            } else {
                wizConnected = false
                wizStatusMessage = if (remoteAway && !allowBridge) {
                    "Liga-te ao Wi-Fi dos teus dispositivos para os procurar, ou usa '+ Novo'."
                } else if (remoteAway) {
                    "Nenhum dispositivo detetado no BinaOS agora. Verifica a ligação."
                } else {
                    "Nenhum dispositivo detetado em $subnet.x. Toca em '+ Novo' para adicionar manualmente."
                }
            }
            isScanningWiz = false
        }
    }

    fun toggleSaveDevice(id: Int) {
        val idx = smartDevices.indexOfFirst { it.id == id }
        if (idx < 0) return
        val cur = smartDevices[idx]
        val nextSaved = !cur.isSaved
        smartDevices[idx] = cur.copy(isSaved = nextSaved)
        saveDevicesToLocalPrefs()
        if (cur.wizIp.isNotBlank()) {
            val payload = JSONObject()
                .put("ip", cur.wizIp)
                .put("saved", nextSaved)
            if (nextSaved) {
                payload
                    .put("nome", cur.name)
                    .put("tipo", cur.type.name)
                    .put("protocolo", cur.brand)
                    .put("mac", cur.wizMac)
                    .put("watts", cur.wattsUsage.coerceAtLeast(1))
                    .put("ligado", cur.isOn)
                if (cur.tvDriver.isNotBlank()) {
                    payload.put("driver", cur.tvDriver)
                }
            }
            syncTelemetryWithServer("marcar_guardado", payload)
        }
        wizStatusMessage = if (nextSaved) {
            "'${cur.name.substringBefore(" (")}' guardado na conta ✓ (não desaparece fora de casa)"
        } else {
            "'${cur.name.substringBefore(" (")}' desafixado dos guardados."
        }
    }

    /**
     * Testa em tempo real a conectividade (Ping / TCP / UDP) de qualquer dispositivo detetado na rede
     */
    fun verifyNetworkDeviceReachability(id: Int) {
        val idx = smartDevices.indexOfFirst { it.id == id }
        if (idx < 0) return
        val dev = smartDevices[idx]
        val ip = dev.wizIp.trim()
        if (ip.isEmpty()) return

        viewModelScope.launch {
            wizStatusMessage = "A verificar resposta de rede em $ip..."
            if (dev.type == SmartDeviceType.LIGHT_RGB) {
                val status = WizLightController.getPilotStatus(ip, smartToken, getApplication())
                if (status != null) {
                    applyDiscoveredWizBulb(status)
                    wizStatusMessage = "Luz WiZ em $ip online"
                } else {
                    wizStatusMessage = "Sem resposta de $ip (verifica se está no interruptor físico ou ligado ao BinaOS)"
                }
            } else if (dev.type == SmartDeviceType.SMART_TV) {
                val drv = WizLightController.resolveTvDriver(dev)
                val tvRes = WizLightController.getTvStatus(ip, drv, smartToken)
                val st = tvRes.json?.optJSONObject("tv_status")
                if (tvRes.ok && st != null) {
                    val active = st.optBoolean("active", true)
                    val appN = st.optString("app_name", dev.tvInput)
                    val volN = st.optInt("volume", dev.tvVolume)
                    val mutN = st.optBoolean("muted", dev.tvMuted)
                    val pairedN = st.optBoolean("atv_paired", tvRes.json.optBoolean("atv_paired", dev.atvPaired))
                    val vidCertN = st.optBoolean("vidaa_cert", tvRes.json.optBoolean("vidaa_cert", dev.vidaaCertInstalled))
                    if (pairedN) tvPairedCache[ip] = true
                    smartDevices[idx] = dev.copy(
                        isOn = active,
                        wattsUsage = if (active) 85 else 2,
                        tvInput = appN,
                        tvVolume = volN,
                        tvMuted = mutN,
                        atvPaired = pairedN,
                        tvDriver = drv,
                        vidaaCertInstalled = vidCertN,
                        statusNote = if (active) "Online • $appN ($ip)" else "Em Standby ($ip)"
                    )
                    wizStatusMessage = "${dev.name}: $appN (${if (active) "ON" else "Standby"}, Vol $volN%)"
                } else {
                    val alive = WizLightController.pingNetworkDevice(ip, smartToken, getApplication())
                    smartDevices[idx] = dev.copy(
                        isOn = alive,
                        statusNote = if (alive) "Online • Acessível via BinaOS ($ip)" else "Em Standby / Offline ($ip)"
                    )
                    wizStatusMessage = if (alive) "TV $ip alcançável." else "A TV $ip está em standby ou offline."
                }
            } else {
                val alive = WizLightController.pingNetworkDevice(ip, smartToken, getApplication())
                smartDevices[idx] = dev.copy(
                    isOn = alive,
                    statusNote = if (alive) "Online • Ping/TCP verificado em $ip" else "Sem resposta em $ip"
                )
                wizStatusMessage = if (alive) "Dispositivo $ip ativo e confirmado na rede!" else "O IP $ip não respondeu ao teste."
            }
        }
    }

    /**
     * Conecta manualmente por IP a um dispositivo Smart Things na rede local (deteta automaticamente a marca/protocolo)
     */
    fun setManualWizBulbIp(ipInput: String) {
        val cleanIp = ipInput.trim()
        if (cleanIp.isEmpty()) return
        wizBulbIp = cleanIp
        prefs.edit().putString("wiz_bulb_ip", cleanIp).apply()

        viewModelScope.launch {
            wizStatusMessage = "A identificar dispositivo e marca em $cleanIp..."
            val status = WizLightController.getPilotStatus(cleanIp, smartToken, getApplication())
            if (status != null) {
                applyDiscoveredWizBulb(status)
                wizStatusMessage = "Luz inteligente WiZ detetada por perto em $cleanIp" +
                    if (status.mac.isNotEmpty()) " • MAC ${status.mac}" else ""
            } else {
                val probedDev = kotlinx.coroutines.withContext(Dispatchers.IO) {
                    WizLightController.probeHostPorts(cleanIp)
                }
                if (probedDev != null) {
                    val idx = smartDevices.indexOfFirst { it.wizIp == cleanIp }
                    if (idx >= 0) smartDevices[idx] = probedDev else smartDevices.add(0, probedDev)
                    refreshInstantWatts()
                    wizStatusMessage = "Detetado: ${probedDev.name} (${probedDev.brand})"
                    if (probedDev.type == SmartDeviceType.SMART_TV) {
                        val drv = WizLightController.resolveTvDriver(probedDev)
                        val tvRes = WizLightController.getTvStatus(cleanIp, drv, smartToken)
                        val st = tvRes.json?.optJSONObject("tv_status")
                        if (tvRes.ok && st != null) {
                            val idxNow = smartDevices.indexOfFirst { it.wizIp == cleanIp }
                            if (idxNow >= 0) {
                                val cur = smartDevices[idxNow]
                                val act = st.optBoolean("active", true)
                                smartDevices[idxNow] = cur.copy(
                                    isOn = act,
                                    wattsUsage = if (act) 85 else 2,
                                    tvInput = st.optString("app_name", cur.tvInput),
                                    tvVolume = st.optInt("volume", cur.tvVolume),
                                    tvMuted = st.optBoolean("muted", false),
                                    atvPaired = st.optBoolean("atv_paired", false),
                                    tvDriver = drv,
                                    vidaaCertInstalled = st.optBoolean("vidaa_cert", cur.vidaaCertInstalled)
                                )
                                refreshInstantWatts()
                            }
                        }
                    }
                } else {
                    wizConnected = false
                    wizStatusMessage = "Nenhum dispositivo respondeu em $cleanIp (verifique o IP e a rede Wi-Fi)."
                }
            }
        }
    }

    /**
     * Faz um teste rápido na lâmpada WiZ v2 real (muda cor / pisca suave)
     */
    fun testRealWizBulbPulse() {
        val targetIp = wizBulbIp.trim()
        if (targetIp.isEmpty()) {
            scanForRealWizBulbs()
            return
        }
        viewModelScope.launch {
            wizStatusMessage = "A testar lâmpada WiZ v2 em $targetIp..."
            val ok1 = WizLightController.setRgbColor(targetIp, 16, 185, 129, 100)
            delay(380)
            val current = smartDevices.firstOrNull { it.type == SmartDeviceType.LIGHT_RGB }
            if (current != null) {
                val (r, g, b) = WizLightController.hexToRgb(current.colorHex)
                WizLightController.setRgbColor(targetIp, r, g, b, current.brightness)
            }
            wizConnected = ok1
            wizStatusMessage = if (ok1) {
                "Teste concluído: Lâmpada WiZ v2 respondeu em $targetIp"
            } else {
                "Sem confirmação UDP de $targetIp:38899"
            }
        }
    }

    private fun applyDiscoveredWizBulb(bulb: DiscoveredWizBulb) {
        wizBulbIp = bulb.ip
        wizBulbMac = bulb.mac
        wizConnected = true
        prefs.edit()
            .putString("wiz_bulb_ip", bulb.ip)
            .putString("wiz_bulb_mac", bulb.mac)
            .apply()

        val syncedHex = if (bulb.tempKelvin > 0) {
            if (bulb.tempKelvin <= 3200) 0xFFFDE68A else 0xFFE0F2FE
        } else {
            WizLightController.rgbToHex(bulb.r, bulb.g, bulb.b)
        }
        val wattsCalc = if (bulb.isOn) ((bulb.dimming / 100f) * 9f).toInt().coerceAtLeast(2) else 0
        val idx = smartDevices.indexOfFirst { it.wizIp == bulb.ip || it.type == SmartDeviceType.LIGHT_RGB }
        if (idx >= 0) {
            val cur = smartDevices[idx]
            val syncedColorName = if (bulb.tempKelvin > 0) "Branco ${bulb.tempKelvin}K" else cur.colorName
            smartDevices[idx] = cur.copy(
                name = "Lâmpada WiZ v2 (${bulb.ip})",
                brand = "WiZ Connected • UDP :38899" + if (bulb.mac.isNotEmpty()) " • MAC ${bulb.mac.takeLast(6)}" else "",
                room = "Iluminação",
                isOn = bulb.isOn,
                brightness = bulb.dimming,
                colorHex = syncedHex,
                colorName = syncedColorName,
                colorTempKelvin = bulb.tempKelvin,
                wattsUsage = wattsCalc,
                wizIp = bulb.ip,
                wizMac = bulb.mac,
                isRealHardware = true,
                statusNote = "Detetada por perto via UDP :38899 (RSSI ${bulb.rssi} dBm)"
            )
        } else {
            smartDevices.add(
                0,
                SmartDevice(
                    id = 1,
                    name = "Lâmpada WiZ v2 (${bulb.ip})",
                    brand = "WiZ Connected • UDP :38899" + if (bulb.mac.isNotEmpty()) " • MAC ${bulb.mac.takeLast(6)}" else "",
                    room = "Iluminação",
                    wattsUsage = wattsCalc,
                    isOn = bulb.isOn,
                    ecoOptimized = true,
                    type = SmartDeviceType.LIGHT_RGB,
                    colorHex = syncedHex,
                    colorName = if (bulb.tempKelvin > 0) "Branco ${bulb.tempKelvin}K" else "Verde VeraWatt",
                    brightness = bulb.dimming,
                    colorTempKelvin = bulb.tempKelvin,
                    wizIp = bulb.ip,
                    wizMac = bulb.mac,
                    isRealHardware = true,
                    statusNote = "Detetada por perto via UDP :38899 (RSSI ${bulb.rssi} dBm)"
                )
            )
        }
        refreshInstantWatts()
        smartDevices.firstOrNull { it.wizIp == bulb.ip }?.let { dev ->
            syncDeviceAddedToServer(dev)
        }
    }

    private fun resolveTargetWizIp(dev: SmartDevice): String {
        return dev.wizIp.ifBlank { wizBulbIp }.trim()
    }

    fun toggleSmartDevice(id: Int) {
        val index = smartDevices.indexOfFirst { it.id == id }
        if (index >= 0) {
            val current = smartDevices[index]
            val nextState = !current.isOn
            val targetIp = resolveTargetWizIp(current)
            if (current.wizIp.isNotBlank()) {
                recentUserTouchAt[current.wizIp.trim()] = System.currentTimeMillis()
            }
            smartDevices[index] = current.copy(
                isOn = nextState,
                wattsUsage = if (current.type == SmartDeviceType.SMART_TV) (if (nextState) 85 else 2) else current.wattsUsage
            )
            refreshInstantWatts()

            if (current.type == SmartDeviceType.LIGHT_RGB) {
                if (current.wizIp.isNotBlank()) {
                    syncTelemetryWithServer(
                        "atualizar_estado_dispositivo",
                        JSONObject().put("ip", current.wizIp).put("ligado", nextState)
                    )
                }
                if (targetIp.isNotEmpty()) {
                    viewModelScope.launch {
                        val ok = WizLightController.setState(targetIp, nextState, smartToken, getApplication())
                        wizConnected = ok
                        if (ok) {
                            wizStatusMessage = "WiZ v2 ($targetIp): ${if (nextState) "LIGADA" else "DESLIGADA"}"
                        } else {
                            wizStatusMessage = "Sem resposta de WiZ ($targetIp) — confirma se o interruptor está ligado."
                        }
                    }
                }
            } else if (current.wizIp.isNotBlank()) {
                val ipTrim = current.wizIp.trim()
                val drv = if (current.type == SmartDeviceType.SMART_TV) WizLightController.resolveTvDriver(current) else current.tvDriver
                viewModelScope.launch {
                    if (nextState && (current.type == SmartDeviceType.SMART_TV || current.type == SmartDeviceType.APPLIANCE) && current.wizMac.isNotBlank() && WizLightController.isOnSameSubnet(getApplication(), ipTrim)) {
                        WizLightController.sendWakeOnLan(getApplication(), current.wizMac)
                    }
                    val res = WizLightController.setRemoteDeviceState(ipTrim, nextState, drv, smartToken)
                    if (res.ok) {
                        val realOn = res.json?.optBoolean("state", nextState) ?: nextState
                        val srvWatts = res.json?.optInt("watts", -1) ?: -1
                        val isPaired = res.json?.optBoolean("atv_paired", current.atvPaired) ?: current.atvPaired
                        if (isPaired) tvPairedCache[ipTrim] = true
                        val iNow = smartDevices.indexOfFirst { it.id == id }
                        if (iNow >= 0) {
                            smartDevices[iNow] = smartDevices[iNow].copy(
                                isOn = realOn,
                                atvPaired = isPaired,
                                wattsUsage = when {
                                    srvWatts >= 0 -> srvWatts
                                    current.type == SmartDeviceType.SMART_TV -> if (realOn) 85 else 2
                                    current.type == SmartDeviceType.CLIMATE_AC -> if (realOn) 420 else 2
                                    current.type == SmartDeviceType.WATER_HEATER -> if (realOn) 45 else 0
                                    current.type == SmartDeviceType.APPLIANCE -> if (realOn) current.wattsUsage.coerceAtLeast(15) else 0
                                    else -> smartDevices[iNow].wattsUsage
                                }
                            )
                            refreshInstantWatts()
                            saveDevicesToLocalPrefs()
                        }
                        wizStatusMessage = res.json?.optString("mensagem", "")?.takeIf { it.isNotBlank() }
                            ?: "${current.name}: ${if (realOn) "LIGADO" else "DESLIGADO"}"
                    } else {
                        val iNow = smartDevices.indexOfFirst { it.id == id }
                        if (iNow >= 0) {
                            smartDevices[iNow] = smartDevices[iNow].copy(isOn = current.isOn, wattsUsage = current.wattsUsage)
                            refreshInstantWatts()
                        }
                        wizStatusMessage = res.error ?: "Sem resposta de ${current.name}"
                        if (res.needPair && current.type == SmartDeviceType.SMART_TV) {
                            startTvPairing(ipTrim, drv)
                        }
                    }
                }
            }
        }
    }

    fun updateLightColor(id: Int, colorHex: Long, colorName: String) {
        val index = smartDevices.indexOfFirst { it.id == id }
        if (index >= 0) {
            val current = smartDevices[index]
            val kelvinForPreset = when (colorName) {
                "Branco Quente" -> 2700
                "Branco Frio" -> 6500
                else -> 0
            }
            smartDevices[index] = current.copy(
                isOn = true,
                colorHex = colorHex,
                colorName = colorName,
                colorTempKelvin = kelvinForPreset,
                lightEffect = "Estático"
            )
            // Se a TV tiver Ambilight ativo na mesma divisão, sincroniza a cor Ambilight
            smartDevices.forEachIndexed { i, dev ->
                if (dev.type == SmartDeviceType.SMART_TV && dev.tvAmbilight && dev.room == current.room) {
                    smartDevices[i] = dev.copy(colorHex = colorHex, colorName = colorName)
                }
            }

            val targetIp = resolveTargetWizIp(current)
            if (targetIp.isNotEmpty()) {
                viewModelScope.launch {
                    val ok = if (kelvinForPreset > 0) {
                        WizLightController.setWhiteKelvin(targetIp, kelvinForPreset, current.brightness, smartToken)
                    } else {
                        val (r, g, b) = WizLightController.hexToRgb(colorHex)
                        WizLightController.setRgbColor(targetIp, r, g, b, current.brightness, smartToken)
                    }
                    wizConnected = ok
                    if (ok) {
                        wizStatusMessage = "WiZ v2 ($targetIp): Cor $colorName aplicada"
                    }
                }
            }
        }
    }

    fun updateLightKelvin(id: Int, kelvin: Int) {
        val index = smartDevices.indexOfFirst { it.id == id }
        if (index >= 0) {
            val current = smartDevices[index]
            val clampedK = kelvin.coerceIn(2200, 6500)
            val previewHex = when {
                clampedK < 3000 -> 0xFFFDE68A
                clampedK < 4500 -> 0xFFFEF9C3
                else -> 0xFFE0F2FE
            }
            val labelK = when {
                clampedK <= 2400 -> "Luz de Vela (${clampedK}K)"
                clampedK <= 3100 -> "Branco Quente (${clampedK}K)"
                clampedK <= 4500 -> "Branco Neutro (${clampedK}K)"
                else -> "Branco Frio (${clampedK}K)"
            }
            smartDevices[index] = current.copy(
                isOn = true,
                colorHex = previewHex,
                colorName = labelK,
                colorTempKelvin = clampedK,
                lightEffect = "Estático"
            )

            val targetIp = resolveTargetWizIp(current)
            if (targetIp.isNotEmpty()) {
                viewModelScope.launch {
                    val ok = WizLightController.setWhiteKelvin(targetIp, clampedK, current.brightness, smartToken)
                    wizConnected = ok
                    if (ok) {
                        wizStatusMessage = "WiZ v2 ($targetIp): Branco ${clampedK}K (${current.brightness}%)"
                    }
                }
            }
        }
    }

    fun updateLightBrightness(id: Int, brightness: Int) {
        val index = smartDevices.indexOfFirst { it.id == id }
        if (index >= 0) {
            val current = smartDevices[index]
            val clamped = brightness.coerceIn(10, 100)
            val maxWatts = if (current.id == 1) 11 else 24
            val newWatts = ((clamped / 100f) * maxWatts).toInt().coerceAtLeast(2)
            smartDevices[index] = current.copy(
                isOn = true,
                brightness = clamped,
                wattsUsage = newWatts
            )
            refreshInstantWatts()
            if (current.wizIp.isNotBlank()) {
                syncTelemetryWithServer(
                    "atualizar_estado_dispositivo",
                    JSONObject()
                        .put("ip", current.wizIp)
                        .put("ligado", true)
                        .put("brilho", clamped)
                )
            }

            val targetIp = resolveTargetWizIp(current)
            if (targetIp.isNotEmpty()) {
                viewModelScope.launch {
                    val ok = if (current.colorTempKelvin > 0) {
                        WizLightController.setWhiteKelvin(targetIp, current.colorTempKelvin, clamped, smartToken)
                    } else {
                        val (r, g, b) = WizLightController.hexToRgb(current.colorHex)
                        WizLightController.setRgbColor(targetIp, r, g, b, clamped, smartToken)
                    }
                    wizConnected = ok
                }
            }
        }
    }

    fun updateLightEffect(id: Int, effect: String) {
        val index = smartDevices.indexOfFirst { it.id == id }
        if (index >= 0) {
            val current = smartDevices[index]
            smartDevices[index] = current.copy(isOn = true, lightEffect = effect)

            val targetIp = resolveTargetWizIp(current)
            if (targetIp.isNotEmpty()) {
                viewModelScope.launch {
                    // Mapeamento para os Scene IDs nativos das lâmpadas WiZ v2
                    val wizSceneId = when (effect) {
                        "Estático" -> 0
                        "Respira (Pulse)" -> 31   // Pulse
                        "Party (Festa)" -> 4      // Party
                        "Ocean (Oceano)" -> 1     // Ocean
                        "Romance" -> 2            // Romance
                        "Cozy (Aconchego)" -> 6   // Cozy
                        "Luz Noturna" -> 14       // Night light
                        "Ambilight TV" -> 2       // Romance / Ambilight
                        "Ciclo Solar" -> 12       // Daylight
                        else -> 0
                    }
                    val ok = if (wizSceneId > 0) {
                        WizLightController.setScene(targetIp, wizSceneId, current.brightness, smartToken = smartToken)
                    } else {
                        val (r, g, b) = WizLightController.hexToRgb(current.colorHex)
                        WizLightController.setRgbColor(targetIp, r, g, b, current.brightness, smartToken)
                    }
                    wizConnected = ok
                    if (ok) {
                        wizStatusMessage = "WiZ v2 ($targetIp): Modo '$effect' ativo"
                    }
                }
            }
        }
    }

    fun updateTvInput(id: Int, input: String) {
        val index = smartDevices.indexOfFirst { it.id == id }
        if (index >= 0) {
            val current = smartDevices[index]
            val ipTrim = current.wizIp.trim()
            if (ipTrim.isNotEmpty()) {
                recentUserTouchAt[ipTrim] = System.currentTimeMillis()
            }
            smartDevices[index] = current.copy(isOn = true, tvInput = input)
            if (ipTrim.isNotEmpty()) {
                val appKey = when {
                    input.contains("YouTube", ignoreCase = true) -> "youtube"
                    input.contains("Spotify", ignoreCase = true) -> "spotify"
                    input.contains("Netflix", ignoreCase = true) -> "netflix"
                    input.contains("Prime", ignoreCase = true) -> "prime video"
                    input.contains("RTP", ignoreCase = true) -> "rtp play"
                    input.contains("HDMI", ignoreCase = true) -> "hdmi"
                    else -> "backdrop"
                }
                val drv = WizLightController.resolveTvDriver(current)
                viewModelScope.launch {
                    val res = WizLightController.launchTvApp(ipTrim, appKey, drv, smartToken)
                    if (res.ok) {
                        wizStatusMessage = "${current.name}: $input aberta"
                    } else {
                        wizStatusMessage = res.error ?: "Não foi possível abrir $input"
                        if (res.needPair) {
                            startTvPairing(ipTrim, drv)
                        }
                    }
                }
            }
        }
    }

    fun previewTvVolume(id: Int, volume: Int) {
        val index = smartDevices.indexOfFirst { it.id == id }
        if (index >= 0) {
            val current = smartDevices[index]
            val clamped = volume.coerceIn(0, 100)
            if (current.wizIp.isNotBlank()) {
                recentUserTouchAt[current.wizIp.trim()] = System.currentTimeMillis()
            }
            smartDevices[index] = current.copy(
                tvVolume = clamped,
                tvMuted = clamped == 0
            )
        }
    }

    fun commitTvVolume(id: Int, volume: Int, muted: Boolean? = null) {
        val index = smartDevices.indexOfFirst { it.id == id }
        if (index >= 0) {
            val current = smartDevices[index]
            val clamped = volume.coerceIn(0, 100)
            val resolvedMuted = muted ?: (clamped == 0)
            val ipTrim = current.wizIp.trim()
            if (ipTrim.isNotEmpty()) {
                recentUserTouchAt[ipTrim] = System.currentTimeMillis()
            }
            smartDevices[index] = current.copy(
                tvVolume = clamped,
                tvMuted = resolvedMuted
            )
            if (ipTrim.isNotEmpty()) {
                val drv = WizLightController.resolveTvDriver(current)
                viewModelScope.launch {
                    val sendVol = if (muted == true) null else clamped
                    val res = WizLightController.setTvVolume(ipTrim, sendVol, muted, drv, smartToken)
                    if (res.ok) {
                        val srvVol = res.json?.optInt("volume", clamped) ?: clamped
                        val srvMut = res.json?.optBoolean("muted", resolvedMuted) ?: resolvedMuted
                        val iNow = smartDevices.indexOfFirst { it.id == id }
                        if (iNow >= 0) {
                            smartDevices[iNow] = smartDevices[iNow].copy(tvVolume = srvVol, tvMuted = srvMut)
                        }
                        wizStatusMessage = "${current.name}: Volume ${if (srvMut) "Mudo" else "$srvVol%"}"
                    } else {
                        wizStatusMessage = res.error ?: "Falha ao ajustar volume na TV"
                    }
                }
            }
        }
    }

    fun updateTvVolume(id: Int, volume: Int, muted: Boolean? = null) {
        commitTvVolume(id, volume, muted)
    }

    fun updateTvChannel(id: Int, delta: Int) {
        val index = smartDevices.indexOfFirst { it.id == id }
        if (index >= 0) {
            val current = smartDevices[index]
            val nextCh = ((current.tvChannel - 1 + delta + 99) % 99) + 1
            smartDevices[index] = current.copy(isOn = true, tvChannel = nextCh)
            sendTvRemoteKey(id, if (delta >= 0) "ch_up" else "ch_down")
        }
    }

    fun sendTvRemoteKey(id: Int, key: String) {
        val current = smartDevices.firstOrNull { it.id == id } ?: return
        val ipTrim = current.wizIp.trim()
        if (ipTrim.isEmpty()) return
        recentUserTouchAt[ipTrim] = System.currentTimeMillis()
        tvKeyQueue.trySend(id to key)
    }

    private suspend fun executeTvRemoteKey(id: Int, key: String) {
        val current = smartDevices.firstOrNull { it.id == id } ?: return
        val ipTrim = current.wizIp.trim()
        if (ipTrim.isEmpty()) return
        val drv = WizLightController.resolveTvDriver(current)
        val res = WizLightController.sendTvKey(ipTrim, key, drv, smartToken)
        withContext(Dispatchers.Main) {
            if (res.ok) {
                val kl = key.lowercase()
                val isVolKey = kl == "vol_up" || kl == "vol_down" || kl == "mute"
                val iNow = smartDevices.indexOfFirst { it.id == id }
                if (iNow >= 0) {
                    val curNow = smartDevices[iNow]
                    if (isVolKey) {
                        val srvVol = res.json?.optInt("volume", -1) ?: -1
                        val srvMut = if (res.json?.has("muted") == true && !res.json.isNull("muted")) res.json.optBoolean("muted") else curNow.tvMuted
                        val resolvedVol = when {
                            srvVol > 0 -> srvVol
                            kl == "vol_up" -> (curNow.tvVolume + 5).coerceAtMost(100)
                            kl == "vol_down" -> (curNow.tvVolume - 5).coerceAtLeast(0)
                            else -> if (srvVol == 0) 0 else curNow.tvVolume
                        }
                        val resolvedMut = if (kl == "vol_up") false else srvMut
                        smartDevices[iNow] = curNow.copy(
                            tvVolume = resolvedVol,
                            tvMuted = resolvedMut
                        )
                    } else if (kl == "power" && res.json?.has("state") == true) {
                        val realOn = res.json.optBoolean("state", !curNow.isOn)
                        smartDevices[iNow] = curNow.copy(isOn = realOn, wattsUsage = if (realOn) 85 else 2)
                        refreshInstantWatts()
                    }
                }
                val label = when (kl) {
                    "up" -> "Cima"
                    "down" -> "Baixo"
                    "left" -> "Esquerda"
                    "right" -> "Direita"
                    "ok" -> "OK"
                    "back" -> "Voltar"
                    "home" -> "Home"
                    "vol_up" -> "Volume +"
                    "vol_down" -> "Volume -"
                    "ch_up" -> "Canal +"
                    "ch_down" -> "Canal -"
                    "hdmi" -> "Menu Fontes / Inputs"
                    "hdmi1" -> "HDMI 1"
                    "hdmi2" -> "HDMI 2"
                    "hdmi3" -> "HDMI 3"
                    "hdmi4" -> "HDMI 4"
                    "tv" -> "Modo TV"
                    "settings" -> "Definições"
                    else -> key
                }
                wizStatusMessage = "${current.name.substringBefore(" (")}: $label"
            } else {
                wizStatusMessage = res.error ?: "Comando '$key' requer emparelhamento PIN"
                if (res.needPair) startTvPairing(ipTrim, drv)
            }
        }
    }

    fun controlTvMedia(id: Int, cmd: String) {
        val current = smartDevices.firstOrNull { it.id == id } ?: return
        val ipTrim = current.wizIp.trim()
        if (ipTrim.isEmpty()) return
        val drv = WizLightController.resolveTvDriver(current)
        recentUserTouchAt[ipTrim] = System.currentTimeMillis()
        viewModelScope.launch {
            val res = WizLightController.sendTvMedia(ipTrim, cmd, null, drv, smartToken)
            if (res.ok) {
                wizStatusMessage = "${current.name}: Multimédia $cmd"
            } else {
                wizStatusMessage = res.error ?: "Sem sessão média ativa na TV"
                if (res.needPair) startTvPairing(ipTrim, drv)
            }
        }
    }

    fun stopTvCast(id: Int) {
        val current = smartDevices.firstOrNull { it.id == id } ?: return
        val ipTrim = current.wizIp.trim()
        if (ipTrim.isEmpty()) return
        val drv = WizLightController.resolveTvDriver(current)
        recentUserTouchAt[ipTrim] = System.currentTimeMillis()
        viewModelScope.launch {
            val res = WizLightController.stopTvCast(ipTrim, drv, smartToken)
            wizStatusMessage = if (res.ok) "${current.name}: Transmissão parada" else (res.error ?: "Erro ao parar Cast")
        }
    }

    fun startTvPairing(ip: String, driverHint: String = "") {
        val ipTrim = ip.trim()
        if (ipTrim.isEmpty() || tvPairBusy) return
        val dev = smartDevices.firstOrNull { it.wizIp == ipTrim }
        val drv = driverHint.ifBlank { if (dev != null) WizLightController.resolveTvDriver(dev) else "castv2" }
        val pinLen = if (drv == "vidaa") 4 else 6
        tvPairPromptIp = ipTrim
        tvPairPromptDriver = drv
        tvPairPinLength = pinLen
        tvPairSessionId = null
        tvPairBusy = true
        tvPairStatusMessage = if (drv == "vidaa") {
            "A pedir código PIN de 4 dígitos à TV Toshiba VIDAA ($ipTrim)..."
        } else {
            "A abrir código PIN no ecrã da Android TV ($ipTrim)..."
        }
        viewModelScope.launch {
            val res = WizLightController.startTvPairing(ipTrim, drv, smartToken)
            tvPairBusy = false
            val pid = res.json?.optString("pair_id", "") ?: ""
            if (res.ok && pid.isNotEmpty()) {
                tvPairSessionId = pid
                tvPairStatusMessage = res.json?.optString(
                    "mensagem",
                    "Introduz o código de $pinLen caracteres mostrado na TV."
                ) ?: "Introduz o código de $pinLen caracteres mostrado na TV."
            } else if (res.needVidaaCert) {
                tvPairPromptIp = null
                openVidaaCertPrompt(ipTrim, res.error ?: "")
            } else {
                tvPairStatusMessage = res.error ?: "Não foi possível iniciar o emparelhamento na TV ($ipTrim)."
            }
        }
    }

    fun submitTvPairingPin(pin: String) {
        val ipTrim = tvPairPromptIp ?: return
        val pid = tvPairSessionId ?: return
        val drv = tvPairPromptDriver
        val minLen = tvPairPinLength
        if (pin.trim().length < minLen) {
            tvPairStatusMessage = "O PIN tem de ter $minLen caracteres."
            return
        }
        tvPairBusy = true
        tvPairStatusMessage = "A validar PIN na televisão..."
        viewModelScope.launch {
            val res = WizLightController.finishTvPairing(ipTrim, pid, pin.trim(), drv, smartToken)
            tvPairBusy = false
            if (res.ok) {
                tvPairedCache[ipTrim] = true
                smartDevices.forEachIndexed { idx, d ->
                    if (d.wizIp == ipTrim) {
                        smartDevices[idx] = d.copy(atvPaired = true, isSaved = true)
                    }
                }
                saveDevicesToLocalPrefs()
                syncTelemetryWithServer(
                    "marcar_guardado",
                    JSONObject().put("ip", ipTrim).put("saved", true)
                )
                wizStatusMessage = "Comando ligado por PIN e guardado ✓ ($ipTrim)!"
                tvPairPromptIp = null
                tvPairSessionId = null
                tvPairStatusMessage = ""
            } else {
                tvPairStatusMessage = res.error ?: "PIN incorreto ou expirado. Tenta novamente."
            }
        }
    }

    fun cancelTvPairing() {
        tvPairPromptIp = null
        tvPairSessionId = null
        tvPairBusy = false
        tvPairStatusMessage = ""
    }

    fun openVidaaCertPrompt(ip: String, hintMsg: String = "") {
        vidaaCertPromptIp = ip.trim()
        vidaaCertMessage = hintMsg.ifBlank {
            "As TVs Toshiba / Hisense VIDAA exigem o certificado mTLS (.p12 ou .pem) na porta :36669 para usar o comando completo."
        }
    }

    fun dismissVidaaCertPrompt() {
        vidaaCertPromptIp = null
        vidaaCertBusy = false
        vidaaCertMessage = ""
    }

    fun uploadVidaaCertAndMac(ip: String, certBytes: ByteArray?, password: String, macInput: String) {
        val ipTrim = ip.trim()
        val macTrim = macInput.trim().lowercase()
        viewModelScope.launch {
            if (macTrim.isNotEmpty()) {
                smartDevices.forEachIndexed { idx, d ->
                    if (d.wizIp == ipTrim) {
                        smartDevices[idx] = d.copy(wizMac = macTrim)
                        syncDeviceAddedToServer(smartDevices[idx])
                    }
                }
            }
            if (certBytes == null || certBytes.isEmpty()) {
                if (macTrim.isNotEmpty()) {
                    vidaaCertMessage = "MAC Wake-on-LAN guardado ($macTrim)!"
                    wizStatusMessage = "MAC Wake-on-LAN guardado para $ipTrim"
                } else {
                    vidaaCertMessage = "Seleciona um ficheiro .p12 ou .pem válido (ou indica o MAC para Wake-on-LAN)."
                }
                return@launch
            }
            vidaaCertBusy = true
            vidaaCertMessage = "A validar e guardar certificado mTLS no servidor..."
            val res = WizLightController.uploadVidaaCertificate(ipTrim, certBytes, password, smartToken)
            vidaaCertBusy = false
            if (res.ok) {
                smartDevices.forEachIndexed { idx, d ->
                    if (d.wizIp == ipTrim) {
                        smartDevices[idx] = d.copy(vidaaCertInstalled = true, tvDriver = "vidaa")
                    }
                }
                wizStatusMessage = res.json?.optString("mensagem", "Certificado VIDAA guardado!") ?: "Certificado VIDAA guardado!"
                vidaaCertPromptIp = null
                vidaaCertMessage = ""
                startTvPairing(ipTrim, "vidaa")
            } else {
                vidaaCertMessage = res.error ?: "Erro ao processar o ficheiro .p12 / .pem."
            }
        }
    }

    fun updateTvPictureMode(id: Int, mode: String) {
        val index = smartDevices.indexOfFirst { it.id == id }
        if (index >= 0) {
            val current = smartDevices[index]
            val baseWatts = when (mode) {
                "Eco Solar" -> 76
                "Padrão" -> 105
                "Cinema HDR" -> 125
                "Gaming 120Hz" -> 158
                else -> 115
            }
            val finalWatts = if (current.tvAmbilight) baseWatts + 12 else baseWatts
            smartDevices[index] = current.copy(
                isOn = true,
                tvPictureMode = mode,
                wattsUsage = finalWatts,
                ecoOptimized = (mode == "Eco Solar" || mode == "Padrão")
            )
            refreshInstantWatts()
        }
    }

    fun toggleTvAmbilight(id: Int) {
        val index = smartDevices.indexOfFirst { it.id == id }
        if (index >= 0) {
            val current = smartDevices[index]
            val nextAmbi = !current.tvAmbilight
            val deltaW = if (nextAmbi) 12 else -12
            smartDevices[index] = current.copy(
                tvAmbilight = nextAmbi,
                wattsUsage = (current.wattsUsage + deltaW).coerceAtLeast(60)
            )
            refreshInstantWatts()
        }
    }

    fun updateAcTemp(id: Int, temp: Int) {
        val index = smartDevices.indexOfFirst { it.id == id }
        if (index >= 0) {
            val current = smartDevices[index]
            val clamped = if (current.type == SmartDeviceType.WATER_HEATER) {
                temp.coerceIn(40, 70)
            } else {
                temp.coerceIn(16, 30)
            }
            val newWatts = if (current.type == SmartDeviceType.WATER_HEATER) {
                if (clamped > 58) 650 else 45
            } else {
                val diff = kotlin.math.abs(23 - clamped)
                (380 + diff * 45).coerceIn(320, 880)
            }
            smartDevices[index] = current.copy(
                isOn = true,
                targetTemp = clamped,
                wattsUsage = newWatts,
                ecoOptimized = if (current.type == SmartDeviceType.WATER_HEATER) clamped <= 58 else clamped in 21..25
            )
            refreshInstantWatts()
            val ipTrim = current.wizIp.trim()
            if (ipTrim.isNotEmpty()) {
                recentUserTouchAt[ipTrim] = System.currentTimeMillis()
                viewModelScope.launch {
                    val res = WizLightController.sendDeviceCommand(
                        ip = ipTrim,
                        driver = current.tvDriver,
                        params = mapOf("state" to true, "target_temp" to clamped, "watts" to newWatts),
                        smartToken = smartToken
                    )
                    if (res.ok) {
                        wizStatusMessage = "${current.name.substringBefore(" (")}: ${clamped}°C (${newWatts} W)"
                    }
                }
            }
        }
    }

    fun updateAcMode(id: Int, mode: String) {
        val index = smartDevices.indexOfFirst { it.id == id }
        if (index >= 0) {
            val current = smartDevices[index]
            val newWatts = when (mode) {
                "WindFree Eco" -> 390
                "Desumidificar" -> 310
                "Frio (Cool)" -> 590
                "Quente (Heat)" -> 710
                else -> 450
            }
            smartDevices[index] = current.copy(
                isOn = true,
                acMode = mode,
                wattsUsage = newWatts,
                ecoOptimized = (mode == "WindFree Eco" || mode == "Desumidificar")
            )
            refreshInstantWatts()
            val ipTrim = current.wizIp.trim()
            if (ipTrim.isNotEmpty()) {
                recentUserTouchAt[ipTrim] = System.currentTimeMillis()
                viewModelScope.launch {
                    val res = WizLightController.sendDeviceCommand(
                        ip = ipTrim,
                        driver = current.tvDriver,
                        params = mapOf("state" to true, "ac_mode" to mode, "watts" to newWatts),
                        smartToken = smartToken
                    )
                    if (res.ok) {
                        wizStatusMessage = "${current.name.substringBefore(" (")}: Modo $mode (${newWatts} W)"
                    }
                }
            }
        }
    }

    fun updateAcFan(id: Int, fan: String) {
        val index = smartDevices.indexOfFirst { it.id == id }
        if (index >= 0) {
            val current = smartDevices[index]
            smartDevices[index] = current.copy(isOn = true, fanSpeed = fan)
            val ipTrim = current.wizIp.trim()
            if (ipTrim.isNotEmpty()) {
                recentUserTouchAt[ipTrim] = System.currentTimeMillis()
                viewModelScope.launch {
                    val res = WizLightController.sendDeviceCommand(
                        ip = ipTrim,
                        driver = current.tvDriver,
                        params = mapOf("state" to true, "fan_speed" to fan),
                        smartToken = smartToken
                    )
                    if (res.ok) {
                        wizStatusMessage = "${current.name.substringBefore(" (")}: Ventoinha $fan"
                    }
                }
            }
        }
    }

    fun updateApplianceProgram(id: Int, program: String) {
        val index = smartDevices.indexOfFirst { it.id == id }
        if (index >= 0) {
            val current = smartDevices[index]
            val newWatts = when {
                program.contains("Eco") || program.contains("Solar") -> if (current.type == SmartDeviceType.WATER_HEATER) 45 else 360
                program.contains("Rápido") -> 480
                program.contains("Vapor") || program.contains("Boost") -> 650
                else -> 320
            }
            smartDevices[index] = current.copy(
                isOn = true,
                programMode = program,
                wattsUsage = newWatts,
                ecoOptimized = program.contains("Eco") || program.contains("Solar")
            )
            refreshInstantWatts()
            val ipTrim = current.wizIp.trim()
            if (ipTrim.isNotEmpty()) {
                recentUserTouchAt[ipTrim] = System.currentTimeMillis()
                viewModelScope.launch {
                    val res = WizLightController.sendDeviceCommand(
                        ip = ipTrim,
                        driver = current.tvDriver,
                        params = mapOf("state" to true, "program_mode" to program, "watts" to newWatts),
                        smartToken = smartToken
                    )
                    if (res.ok) {
                        wizStatusMessage = "${current.name.substringBefore(" (")}: $program (${newWatts} W)"
                    }
                }
            }
        }
    }

    fun applySmartScene(sceneId: String) {
        activeSmartScene = sceneId
        smartDevices.forEachIndexed { idx, dev ->
            when (sceneId) {
                "Cinema" -> {
                    when (dev.type) {
                        SmartDeviceType.LIGHT_RGB -> smartDevices[idx] = dev.copy(
                            isOn = true,
                            colorHex = 0xFFA855F7,
                            colorName = "Roxo Cinema",
                            brightness = 25,
                            lightEffect = "Ambilight TV",
                            wattsUsage = 10
                        )
                        SmartDeviceType.SMART_TV -> smartDevices[idx] = dev.copy(
                            isOn = true,
                            tvInput = "Netflix",
                            tvPictureMode = "Cinema HDR",
                            tvAmbilight = true,
                            colorHex = 0xFFA855F7,
                            colorName = "Roxo Cinema",
                            wattsUsage = 128
                        )
                        SmartDeviceType.CLIMATE_AC -> smartDevices[idx] = dev.copy(
                            isOn = true,
                            targetTemp = 22,
                            acMode = "WindFree Eco",
                            fanSpeed = "Silencioso",
                            wattsUsage = 390
                        )
                        else -> {}
                    }
                }
                "SolarEco" -> {
                    when (dev.type) {
                        SmartDeviceType.LIGHT_RGB -> smartDevices[idx] = dev.copy(
                            isOn = true,
                            colorHex = 0xFF10B981,
                            colorName = "Verde VeraWatt",
                            brightness = 60,
                            lightEffect = "Ciclo Solar",
                            wattsUsage = 18,
                            ecoOptimized = true
                        )
                        SmartDeviceType.SMART_TV -> smartDevices[idx] = dev.copy(
                            tvPictureMode = "Eco Solar",
                            wattsUsage = 78,
                            ecoOptimized = true
                        )
                        SmartDeviceType.CLIMATE_AC -> smartDevices[idx] = dev.copy(
                            targetTemp = 24,
                            acMode = "WindFree Eco",
                            fanSpeed = "Auto",
                            wattsUsage = 360,
                            ecoOptimized = true
                        )
                        else -> smartDevices[idx] = dev.copy(ecoOptimized = true)
                    }
                }
                "Gaming" -> {
                    when (dev.type) {
                        SmartDeviceType.LIGHT_RGB -> smartDevices[idx] = dev.copy(
                            isOn = true,
                            colorHex = if (dev.id == 1) 0xFFEC4899 else 0xFF06B6D4,
                            colorName = if (dev.id == 1) "Rosa Néon" else "Ciano Glaciar",
                            brightness = 100,
                            lightEffect = "Respira (Pulse)",
                            wattsUsage = 42
                        )
                        SmartDeviceType.SMART_TV -> smartDevices[idx] = dev.copy(
                            isOn = true,
                            tvInput = "HDMI 1 (PS5)",
                            tvPictureMode = "Gaming 120Hz",
                            tvAmbilight = true,
                            colorHex = 0xFFEC4899,
                            colorName = "Rosa Néon",
                            wattsUsage = 165
                        )
                        else -> {}
                    }
                }
                "Ausente" -> {
                    when (dev.type) {
                        SmartDeviceType.LIGHT_RGB,
                        SmartDeviceType.SMART_TV,
                        SmartDeviceType.CLIMATE_AC -> smartDevices[idx] = dev.copy(isOn = false)
                        else -> smartDevices[idx] = dev.copy(ecoOptimized = true)
                    }
                }
            }
        }
        refreshInstantWatts()

        // Sincronizar cena com a lâmpada WiZ v2 real (UDP local ou BinaOS Cloud em 4G)
        val targetIp = wizBulbIp.trim()
        if (targetIp.isNotEmpty()) {
            viewModelScope.launch {
                val ok = when (sceneId) {
                    "Cinema" -> WizLightController.setRgbColor(targetIp, 168, 85, 247, 25, smartToken, getApplication())
                    "SolarEco" -> WizLightController.setRgbColor(targetIp, 16, 185, 129, 60, smartToken, getApplication())
                    "Gaming" -> WizLightController.setRgbColor(targetIp, 236, 72, 153, 100, smartToken, getApplication())
                    "Ausente" -> WizLightController.setState(targetIp, false, smartToken, getApplication())
                    else -> false
                }
                wizConnected = ok
            }
        }
    }

    fun addCustomSmartDevice(
        name: String,
        brand: String,
        room: String,
        type: SmartDeviceType,
        protoMode: String = "TEST",
        ipOrHost: String = "",
        wattsInput: Int = 0,
        extra1: String = "",
        extra2: String = ""
    ) {
        val ipClean = ipOrHost.trim()
        if (protoMode == "AUTO_IP" && ipClean.isNotEmpty()) {
            setManualWizBulbIp(ipClean)
            return
        }
        val nextId = (smartDevices.maxOfOrNull { it.id } ?: 6) + 1
        val defaultWatts = if (wattsInput > 0) wattsInput else when (type) {
            SmartDeviceType.LIGHT_RGB -> 15
            SmartDeviceType.SMART_TV -> 85
            SmartDeviceType.CLIMATE_AC -> 420
            SmartDeviceType.APPLIANCE -> 360
            SmartDeviceType.WATER_HEATER -> 500
            SmartDeviceType.ENERGY_METER -> 14
        }
        val resolvedRoom = room.ifBlank {
            when (type) {
                SmartDeviceType.LIGHT_RGB -> "Iluminação"
                SmartDeviceType.SMART_TV -> "Smart TV & Media"
                SmartDeviceType.ENERGY_METER -> "Rede & Hub"
                else -> "Clima & Energia"
            }
        }
        val uniqueIp = when {
            ipClean.isNotEmpty() && protoMode != "MQTT" && protoMode != "HA" && protoMode != "WEBHOOK" -> ipClean
            else -> "iot-" + java.lang.Long.toString(System.currentTimeMillis(), 36)
        }
        val driverCode = when (protoMode) {
            "MQTT" -> "mqtt"
            "HA" -> "homeassistant"
            "WEBHOOK" -> "webhook"
            else -> when (type) {
                SmartDeviceType.SMART_TV -> "castv2"
                SmartDeviceType.LIGHT_RGB -> "wiz"
                SmartDeviceType.CLIMATE_AC -> "daikin_ac"
                else -> "lan_host"
            }
        }
        val protoLabel = when (protoMode) {
            "MQTT" -> "MQTT :1883 ($ipClean)"
            "HA" -> "Home Assistant REST"
            "WEBHOOK" -> "Webhook HTTPS"
            else -> brand.ifBlank { "Matter / Telemetria Real" }
        }
        val newDev = SmartDevice(
            id = nextId,
            name = name.ifBlank { "${type.label} Smart" },
            brand = protoLabel,
            room = resolvedRoom,
            wattsUsage = defaultWatts,
            isOn = true,
            ecoOptimized = true,
            type = type,
            tvDriver = driverCode,
            isSaved = true,
            wizIp = uniqueIp,
            isRealHardware = ipClean.isNotEmpty() || protoMode in listOf("MQTT", "HA", "WEBHOOK"),
            statusNote = "Guardado & Sincronizado ($protoLabel)"
        )
        smartDevices.add(0, newDev)
        refreshInstantWatts()
        saveDevicesToLocalPrefs()

        val cfg = JSONObject().put("driver", driverCode).put("saved", true)
        when (type) {
            SmartDeviceType.CLIMATE_AC -> {
                cfg.put("target_temp", newDev.targetTemp)
                cfg.put("ac_mode", newDev.acMode)
                cfg.put("fan_speed", newDev.fanSpeed)
            }
            SmartDeviceType.WATER_HEATER -> {
                cfg.put("target_temp", 55)
                cfg.put("program_mode", "Pré-Aquecimento Solar")
            }
            SmartDeviceType.APPLIANCE -> cfg.put("program_mode", newDev.programMode)
            else -> {}
        }
        when (protoMode) {
            "MQTT" -> {
                val pParts = extra2.split("|")
                cfg.put("mqtt_host", ipClean.ifBlank { "broker.hivemq.com" })
                cfg.put("mqtt_port", 1883)
                cfg.put("mqtt_topic", extra1.ifBlank { "verawatt/casa/cmd" })
                cfg.put("mqtt_on", pParts.getOrNull(0)?.trim()?.ifBlank { "ON" } ?: "ON")
                cfg.put("mqtt_off", pParts.getOrNull(1)?.trim()?.ifBlank { "OFF" } ?: "OFF")
            }
            "HA" -> {
                val hParts = extra2.split("|")
                cfg.put("ha_url", extra1.trim())
                cfg.put("ha_entity_id", hParts.getOrNull(0)?.trim() ?: "")
                cfg.put("ha_token", hParts.getOrNull(1)?.trim() ?: "")
            }
            "WEBHOOK" -> {
                cfg.put("on_url", extra1.trim())
                cfg.put("off_url", extra2.trim().ifBlank { extra1.trim() })
                cfg.put("method", "POST")
            }
        }
        syncDeviceAddedToServer(newDev, cfg)
        wizStatusMessage = "Adicionado: ${newDev.name} ($protoLabel)"
    }

    fun removeSmartDevice(id: Int) {
        val dev = smartDevices.firstOrNull { it.id == id } ?: return
        smartDevices.removeAll { it.id == id }
        refreshInstantWatts()
        saveDevicesToLocalPrefs()
        if (dev.wizIp.isNotBlank()) {
            syncTelemetryWithServer("remover_dispositivo", JSONObject().put("ip", dev.wizIp))
        }
        wizStatusMessage = "Dispositivo '${dev.name}' removido."
    }

    private fun syncDeviceAddedToServer(dev: SmartDevice, extraConfig: JSONObject? = null) {
        val payload = JSONObject()
            .put("nome", dev.name)
            .put("tipo", dev.type.name)
            .put("protocolo", dev.brand)
            .put("ip", dev.wizIp)
            .put("mac", dev.wizMac)
            .put("watts", dev.wattsUsage.coerceAtLeast(1))
            .put("ligado", dev.isOn)
        extraConfig?.let { payload.put("config_json", it) }
        syncTelemetryWithServer("adicionar_dispositivo", payload)
    }

    fun syncTelemetryWithServer(action: String = "tick", extraPayload: JSONObject? = null) {
        if (userId <= 0 || smartToken.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val payload = JSONObject().apply {
                    put("action", action)
                    put("smart_token", smartToken)
                    extraPayload?.let { extra ->
                        val keys = extra.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            put(k, extra.get(k))
                        }
                    }
                }
                val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val req = okhttp3.Request.Builder()
                    .url("$baseServerUrl/api_telemetria.php")
                    .post(body)
                    .build()
                val resp = telemetryHttpClient.newCall(req).execute()
                val respStr = resp.body?.string()
                if (resp.code == 423) {
                    activateKaliLockFromBody(respStr)
                    return@launch
                }
                if (resp.code == 401) {
                    withContext(Dispatchers.Main) {
                        isLiveSyncedWithServer = false
                        liveSyncLabel = "Sessão Live não autorizada (reinicia login)"
                    }
                    return@launch
                }
                if (resp.isSuccessful && respStr != null) {
                    val json = JSONObject(respStr)
                    if (json.optBoolean("sucesso", false)) {
                        val tel = json.optJSONObject("telemetria")
                        val usr = json.optJSONObject("utilizador")
                        val hist = json.optJSONArray("historico_7d") ?: JSONArray()

                        val barsParsed = mutableListOf<Bar>()
                        for (i in 0 until hist.length()) {
                            val item = hist.getJSONObject(i)
                            barsParsed.add(
                                Bar(
                                    label = item.optString("label_dia", ""),
                                    consumption = item.optDouble("kwh_consumido", 0.0).toFloat(),
                                    solar = item.optDouble("kwh_produzido", 0.0).toFloat()
                                )
                            )
                        }

                        withContext(Dispatchers.Main) {
                            if (tel != null) {
                                watts = tel.optInt("watts_consumo_total", watts)
                                solarWatts = tel.optInt("watts_solar", solarWatts)
                                todayKwhConsumed = tel.optDouble("hoje_kwh_consumido", todayKwhConsumed)
                                todayKwhProduced = tel.optDouble("hoje_kwh_produzido", todayKwhProduced)
                                todayCostEur = tel.optDouble("custo_hoje_eur", todayCostEur)
                                val tarNum = tel.optDouble("tarifa_atual_num", 0.148)
                                tariff = when {
                                    tarNum >= 0.20 -> Tariff.PONTA
                                    tarNum <= 0.12 -> Tariff.VAZIO
                                    else -> Tariff.CHEIAS
                                }
                                val ts = tel.optString("timestamp", "")
                                liveSyncLabel = if (ts.isNotBlank()) "Ligado ao Servidor · $ts" else "Ligado ao Servidor"
                                val fSolar = tel.optString("fonte_solar_label", "")
                                if (fSolar.isNotBlank()) {
                                    solarSourceLabel = fSolar
                                }
                                isLiveSyncedWithServer = true
                                isServerOffline = false

                                val devsJson = tel.optJSONArray("dispositivos")
                                if (devsJson != null) {
                                    mergeServerDevices(devsJson)
                                }
                            }
                            if (usr != null) {
                                val pts = usr.optInt("eco_pontos", ecoPontos)
                                ecoPontos = pts
                                val srvPanels = usr.optInt("num_paineis", configuredPanels)
                                if (action != "configurar_paineis" && srvPanels >= 0) {
                                    configuredPanels = srvPanels
                                }
                            }
                            if (barsParsed.isNotEmpty()) {
                                liveBars7d.clear()
                                liveBars7d.addAll(barsParsed)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    isLiveSyncedWithServer = false
                    liveSyncLabel = "Modo local (sem ligação ao servidor)"
                }
                checkA51SecurityStatus()
            }
        }
    }

    private fun mergeServerDevices(arr: JSONArray) {
        for (i in 0 until arr.length()) {
            val d = arr.getJSONObject(i)
            val ip = d.optString("ip", "").trim()
            val nome = d.optString("nome", "Dispositivo Smart")
            val tipoSrv = d.optString("tipo", "APPLIANCE")
            val prot = d.optString("protocolo", "Servidor VeraWatt")
            val mac = d.optString("mac", "")
            val wattsSrv = d.optInt("watts_ativos", d.optInt("watts_estimados", 10))
            val ligadoSrv = d.optBoolean("ligado", true)
            val brilhoSrv = d.optInt("brilho", 100)
            val cfgObj = d.optJSONObject("config")
            val tvDriverSrv = cfgObj?.optString("driver", "")?.takeIf { it.isNotBlank() } ?: ""
            val tvVolSrv = cfgObj?.optInt("volume", brilhoSrv) ?: brilhoSrv
            val tvMutedSrv = cfgObj?.optBoolean("muted", false) ?: false
            val tvAppSrv = cfgObj?.optString("app", "")?.takeIf { it.isNotBlank() }
            val targetTempSrv = cfgObj?.optInt("target_temp", if (tipoSrv == "WATER_HEATER") 55 else 22)
                ?: if (tipoSrv == "WATER_HEATER") 55 else 22
            val acModeSrv = cfgObj?.optString("ac_mode", "WindFree Eco")?.takeIf { it.isNotBlank() } ?: "WindFree Eco"
            val fanSrv = cfgObj?.optString("fan_speed", "Auto")?.takeIf { it.isNotBlank() } ?: "Auto"
            val progSrv = cfgObj?.optString("program_mode", "Eco 40-60 (Pico Solar)")?.takeIf { it.isNotBlank() } ?: "Eco 40-60 (Pico Solar)"
            val atvPairedSrv = (cfgObj?.optBoolean("atv_paired", false) ?: false) ||
                (cfgObj?.optBoolean("vidaa_paired", false) ?: false) ||
                (tvPairedCache[ip] == true)
            val vidaaCertSrv = cfgObj?.optBoolean("vidaa_cert", false) ?: false
            val savedSrv = cfgObj?.optBoolean("saved", false) ?: false
            if (atvPairedSrv && ip.isNotBlank()) tvPairedCache[ip] = true
            val touchedRecently = ip.isNotBlank() && ((System.currentTimeMillis() - (recentUserTouchAt[ip] ?: 0L)) < 10000L)

            val existingIdx = smartDevices.indexOfFirst {
                (ip.isNotBlank() && it.wizIp == ip) || it.name.equals(nome, ignoreCase = true)
            }
            if (existingIdx >= 0) {
                val cur = smartDevices[existingIdx]
                if (!touchedRecently) {
                    smartDevices[existingIdx] = cur.copy(
                        name = nome,
                        isOn = ligadoSrv,
                        wattsUsage = wattsSrv,
                        brightness = brilhoSrv,
                        wizMac = mac.ifBlank { cur.wizMac },
                        atvPaired = atvPairedSrv || cur.atvPaired,
                        isSaved = savedSrv || cur.isSaved,
                        tvDriver = tvDriverSrv.ifBlank { cur.tvDriver },
                        vidaaCertInstalled = vidaaCertSrv || cur.vidaaCertInstalled,
                        targetTemp = if (cur.type == SmartDeviceType.CLIMATE_AC || cur.type == SmartDeviceType.WATER_HEATER) targetTempSrv else cur.targetTemp,
                        acMode = if (cur.type == SmartDeviceType.CLIMATE_AC) acModeSrv else cur.acMode,
                        fanSpeed = if (cur.type == SmartDeviceType.CLIMATE_AC) fanSrv else cur.fanSpeed,
                        programMode = if (cur.type == SmartDeviceType.APPLIANCE || cur.type == SmartDeviceType.WATER_HEATER) progSrv else cur.programMode,
                        tvVolume = if (cur.type == SmartDeviceType.SMART_TV) tvVolSrv else cur.tvVolume,
                        tvMuted = if (cur.type == SmartDeviceType.SMART_TV) tvMutedSrv else cur.tvMuted,
                        tvInput = if (cur.type == SmartDeviceType.SMART_TV && tvAppSrv != null) tvAppSrv else cur.tvInput
                    )
                }
            } else {
                val mappedType = when (tipoSrv.uppercase()) {
                    "LIGHT_RGB" -> SmartDeviceType.LIGHT_RGB
                    "SMART_TV" -> SmartDeviceType.SMART_TV
                    "CLIMATE_AC" -> SmartDeviceType.CLIMATE_AC
                    "WATER_HEATER" -> SmartDeviceType.WATER_HEATER
                    "ENERGY_METER" -> SmartDeviceType.ENERGY_METER
                    else -> SmartDeviceType.APPLIANCE
                }
                val mappedRoom = when (mappedType) {
                    SmartDeviceType.LIGHT_RGB -> "Iluminação"
                    SmartDeviceType.SMART_TV -> "Smart TV & Media"
                    SmartDeviceType.ENERGY_METER -> "Rede & Hub"
                    else -> "Clima & Energia"
                }
                val nextId = (smartDevices.maxOfOrNull { it.id } ?: 10) + 1
                smartDevices.add(
                    SmartDevice(
                        id = nextId,
                        name = nome,
                        brand = prot,
                        room = mappedRoom,
                        wattsUsage = wattsSrv,
                        isOn = ligadoSrv,
                        ecoOptimized = true,
                        type = mappedType,
                        brightness = brilhoSrv,
                        targetTemp = targetTempSrv,
                        acMode = acModeSrv,
                        fanSpeed = fanSrv,
                        programMode = progSrv,
                        tvInput = tvAppSrv ?: if (tvDriverSrv == "vidaa") "VIDAA UPnP + WoL ✓" else "Smart TV",
                        tvVolume = tvVolSrv,
                        tvMuted = tvMutedSrv,
                        tvAmbilight = false,
                        atvPaired = atvPairedSrv,
                        tvDriver = tvDriverSrv,
                        vidaaCertInstalled = vidaaCertSrv,
                        isSaved = savedSrv,
                        wizIp = ip,
                        wizMac = mac,
                        isRealHardware = ip.isNotBlank() && !ip.startsWith("manual-") && !ip.startsWith("remote-") && !ip.startsWith("iot-"),
                        statusNote = if (isRemoteCloudMode) "Modo Remoto BinaOS Cloud" else "Sincronizado com VeraWatt Web"
                    )
                )
            }
        }
        saveDevicesToLocalPrefs()
    }

    private fun savedDevicesPrefKey(): String = "last_smart_devices_u_$userId"

    private fun saveDevicesToLocalPrefs() {
        if (userId <= 0) return
        try {
            val arr = JSONArray()
            smartDevices.filter { it.isSaved }.forEach { d ->
                arr.put(
                    JSONObject()
                        .put("id", d.id)
                        .put("name", d.name)
                        .put("brand", d.brand)
                        .put("room", d.room)
                        .put("watts", d.wattsUsage)
                        .put("isOn", d.isOn)
                        .put("type", d.type.name)
                        .put("colorHex", d.colorHex)
                        .put("colorName", d.colorName)
                        .put("brightness", d.brightness)
                        .put("wizIp", d.wizIp)
                        .put("wizMac", d.wizMac)
                        .put("isReal", d.isRealHardware)
                        .put("tvInput", d.tvInput)
                        .put("tvVolume", d.tvVolume)
                        .put("tvMuted", d.tvMuted)
                        .put("atvPaired", d.atvPaired)
                        .put("tvDriver", d.tvDriver)
                        .put("vidaaCert", d.vidaaCertInstalled)
                        .put("isSaved", d.isSaved)
                        .put("targetTemp", d.targetTemp)
                        .put("acMode", d.acMode)
                        .put("fanSpeed", d.fanSpeed)
                        .put("programMode", d.programMode)
                        .put("statusNote", d.statusNote)
                )
            }
            prefs.edit().putString(savedDevicesPrefKey(), arr.toString()).apply()
        } catch (_: Exception) {
        }
    }

    private fun loadSavedDevicesFromLocalPrefs() {
        if (userId <= 0) return
        try {
            val raw = prefs.getString(savedDevicesPrefKey(), null) ?: return
            val arr = JSONArray(raw)
            if (arr.length() == 0) return
            smartDevices.clear()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val tEnum = try {
                    SmartDeviceType.valueOf(o.optString("type", "APPLIANCE"))
                } catch (_: Exception) {
                    SmartDeviceType.APPLIANCE
                }
                val ip = o.optString("wizIp", "")
                val paired = o.optBoolean("atvPaired", false)
                if (paired && ip.isNotBlank()) tvPairedCache[ip] = true
                smartDevices.add(
                    SmartDevice(
                        id = o.optInt("id", i + 10),
                        name = o.optString("name", "Dispositivo"),
                        brand = o.optString("brand", "VeraWatt"),
                        room = o.optString("room", "Rede & Hub"),
                        wattsUsage = o.optInt("watts", 10),
                        isOn = o.optBoolean("isOn", false),
                        ecoOptimized = true,
                        type = tEnum,
                        colorHex = o.optLong("colorHex", 0xFF10B981),
                        colorName = o.optString("colorName", "Verde Esmeralda"),
                        brightness = o.optInt("brightness", 85),
                        wizIp = ip,
                        wizMac = o.optString("wizMac", ""),
                        isRealHardware = o.optBoolean("isReal", true),
                        tvInput = o.optString("tvInput", "Smart TV"),
                        tvVolume = o.optInt("tvVolume", 20),
                        tvMuted = o.optBoolean("tvMuted", false),
                        atvPaired = paired,
                        tvDriver = o.optString("tvDriver", ""),
                        vidaaCertInstalled = o.optBoolean("vidaaCert", false),
                        isSaved = o.optBoolean("isSaved", false),
                        targetTemp = o.optInt("targetTemp", 22),
                        acMode = o.optString("acMode", "WindFree Eco"),
                        fanSpeed = o.optString("fanSpeed", "Auto"),
                        programMode = o.optString("programMode", "Eco 40-60 (Pico Solar)"),
                        statusNote = o.optString("statusNote", "Cache Local")
                    )
                )
            }
            refreshInstantWatts()
        } catch (_: Exception) {
        }
    }

    init {
        if (loggedIn && userId > 0) {
            loadSavedDevicesFromLocalPrefs()
        }
        val ownIpInit = WizLightController.getLocalDeviceIp(getApplication())
        isRemoteCloudMode = ownIpInit.isEmpty() || !ownIpInit.startsWith("192.168.1.")
        viewModelScope.launch(Dispatchers.IO) {
            for ((devId, key) in tvKeyQueue) {
                executeTvRemoteKey(devId, key)
            }
        }
        checkA51SecurityStatus()
        fetchInvoices()
        fetchNews()
        syncTelemetryWithServer("tick")
        fetchMySolarProposals()
        fetchPartnerCatalog()
        fetchEcoState()
        viewModelScope.launch {
            while (true) {
                delay(8000)
                if (isAppInForeground) {
                    checkA51SecurityStatus()
                    syncTelemetryWithServer("tick")
                }
            }
        }
    }

    val ecoScore: Int get() = (45 + ecoActions.filter { it.done }.sumOf { it.points }).coerceAtMost(100)
    val savedMonthly: Double get() = ecoActions.filter { it.done }.sumOf { it.monthlySaving }
    val co2Avoided: Double get() = 14.5 + ecoActions.filter { it.done }.sumOf { it.points } * 0.85

    private fun applyEcoStateJson(obj: JSONObject) {
        ecoPontos = obj.optInt("eco_pontos", ecoPontos)
        prefs.edit().putInt("eco_pontos", ecoPontos).apply()

        val acoesArr = obj.optJSONArray("acoes")
        if (acoesArr != null) {
            val novasAcoes = mutableListOf<EcoAction>()
            for (i in 0 until acoesArr.length()) {
                val a = acoesArr.getJSONObject(i)
                novasAcoes.add(
                    EcoAction(
                        id = a.optInt("id", i + 1),
                        title = a.optString("title", ""),
                        points = a.optInt("points", 10),
                        monthlySaving = a.optDouble("monthly_saving_eur", 0.0),
                        done = a.optBoolean("done", false)
                    )
                )
            }
            if (novasAcoes.isNotEmpty()) {
                ecoActions.clear()
                ecoActions.addAll(novasAcoes)
            }
        }

        val catArr = obj.optJSONArray("catalogo")
        if (catArr != null) {
            val listCat = mutableListOf<EcoReward>()
            for (i in 0 until catArr.length()) {
                val r = catArr.getJSONObject(i)
                listCat.add(
                    EcoReward(
                        codigo = r.optString("codigo", ""),
                        titulo = r.optString("titulo", ""),
                        descricao = r.optString("descricao", ""),
                        categoria = r.optString("categoria", ""),
                        custoPontos = r.optInt("custo_pontos", 250),
                        descontoPct = r.optDouble("desconto_pct", 0.0),
                        descontoEur = r.optDouble("desconto_eur", 0.0)
                    )
                )
            }
            ecoRewards.clear()
            ecoRewards.addAll(listCat)
        }

        val resArr = obj.optJSONArray("resgates")
        if (resArr != null) {
            val listRes = mutableListOf<EcoRedemption>()
            for (i in 0 until resArr.length()) {
                val r = resArr.getJSONObject(i)
                listRes.add(
                    EcoRedemption(
                        idResgate = r.optInt("id_resgate", 0),
                        codigoCupao = r.optString("codigo_cupao", ""),
                        titulo = r.optString("titulo", ""),
                        categoria = r.optString("categoria", ""),
                        custoPontos = r.optInt("custo_pontos", 0),
                        valorDescontoEur = r.optDouble("valor_desconto_eur", 0.0),
                        estado = r.optString("estado", "ativo"),
                        nota = r.optString("nota", ""),
                        criadoEm = r.optString("criado_em", "")
                    )
                )
            }
            ecoRedemptions.clear()
            ecoRedemptions.addAll(listRes)
        }

        val fatArr = obj.optJSONArray("faturas_pendentes")
        if (fatArr != null) {
            val listFat = mutableListOf<EcoPendingInvoice>()
            for (i in 0 until fatArr.length()) {
                val f = fatArr.getJSONObject(i)
                listFat.add(
                    EcoPendingInvoice(
                        idFatura = f.optInt("id_fatura", 0),
                        titulo = f.optString("titulo", ""),
                        numeroDocumento = f.optString("numero_documento", ""),
                        valorTotal = f.optDouble("valor_total", 0.0)
                    )
                )
            }
            ecoPendingInvoices.clear()
            ecoPendingInvoices.addAll(listFat)
        }
    }

    fun fetchEcoState() {
        if (userId <= 0 || smartToken.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) { isLoadingEco = true }
            try {
                val payload = JSONObject()
                    .put("action", "estado")
                    .put("smart_token", smartToken)
                val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val req = okhttp3.Request.Builder()
                    .url("$baseServerUrl/api_ecopontos.php")
                    .post(body)
                    .build()
                val resp = telemetryHttpClient.newCall(req).execute()
                val respStr = resp.body?.string()
                if (resp.isSuccessful && !respStr.isNullOrBlank()) {
                    val obj = JSONObject(respStr)
                    if (obj.optBoolean("sucesso", false)) {
                        withContext(Dispatchers.Main) { applyEcoStateJson(obj) }
                    }
                }
            } catch (_: Exception) {
            } finally {
                withContext(Dispatchers.Main) { isLoadingEco = false }
            }
        }
    }

    fun toggleAction(id: Int) {
        val i = ecoActions.indexOfFirst { it.id == id }
        if (i >= 0) {
            val updated = !ecoActions[i].done
            val pts = ecoActions[i].points
            ecoActions[i] = ecoActions[i].copy(done = updated)
            ecoPontos = (ecoPontos + if (updated) pts else -pts).coerceAtLeast(0)
        }
        if (userId <= 0 || smartToken.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val payload = JSONObject()
                    .put("action", "toggle_acao")
                    .put("smart_token", smartToken)
                    .put("action_id", id)
                val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val req = okhttp3.Request.Builder()
                    .url("$baseServerUrl/api_ecopontos.php")
                    .post(body)
                    .build()
                val resp = telemetryHttpClient.newCall(req).execute()
                val respStr = resp.body?.string()
                if (resp.isSuccessful && !respStr.isNullOrBlank()) {
                    val obj = JSONObject(respStr)
                    if (obj.optBoolean("sucesso", false)) {
                        withContext(Dispatchers.Main) { applyEcoStateJson(obj) }
                    }
                }
            } catch (_: Exception) {}
        }
    }

    fun redeemEcoReward(codigo: String, idFatura: Int?, onResult: (Boolean, String) -> Unit) {
        if (userId <= 0 || smartToken.isBlank()) {
            onResult(false, "Inicia sessão para resgatar Eco-Pontos.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) { isRedeemingEco = true }
            try {
                val payload = JSONObject()
                    .put("action", "resgatar")
                    .put("smart_token", smartToken)
                    .put("recompensa_codigo", codigo)
                if (idFatura != null && idFatura > 0) {
                    payload.put("id_fatura", idFatura)
                }
                val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val req = okhttp3.Request.Builder()
                    .url("$baseServerUrl/api_ecopontos.php")
                    .post(body)
                    .build()
                val resp = telemetryHttpClient.newCall(req).execute()
                val respStr = resp.body?.string()
                val obj = if (!respStr.isNullOrBlank()) JSONObject(respStr) else null
                if (resp.isSuccessful && obj?.optBoolean("sucesso", false) == true) {
                    val msgOk = obj.optString("mensagem", "Resgate efetuado!")
                    withContext(Dispatchers.Main) {
                        applyEcoStateJson(obj)
                        isRedeemingEco = false
                        onResult(true, msgOk)
                    }
                    fetchInvoices()
                } else {
                    val err = obj?.optString("erro", "Não foi possível resgatar pontos.") ?: "Erro HTTP ${resp.code}"
                    withContext(Dispatchers.Main) {
                        isRedeemingEco = false
                        onResult(false, err)
                    }
                }
            } catch (_: Exception) {
                withContext(Dispatchers.Main) {
                    isRedeemingEco = false
                    onResult(false, "Sem ligação ao servidor BinaOS.")
                }
            }
        }
    }

    fun pay(id: Int) {
        val i = invoices.indexOfFirst { it.id == id }
        if (i >= 0) {
            invoices[i] = invoices[i].copy(status = InvoiceStatus.PAID)
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    val url = "$baseServerUrl/api_faturas.php?action=pagar&id_fatura=$id"
                    val req = okhttp3.Request.Builder().url(url).build()
                    val resp = shieldHttpClient.newCall(req).execute()
                    if (resp.code == 423) {
                        activateKaliLockFromBody(resp.body?.string())
                    }
                } catch (e: Exception) {
                    checkA51SecurityStatus()
                }
            }
        }
    }

    fun fetchInvoices() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val url = "$baseServerUrl/api_faturas.php?user_id=$userId"
                val req = okhttp3.Request.Builder().url(url).build()
                val resp = shieldHttpClient.newCall(req).execute()
                val body = resp.body?.string()
                if (resp.code == 423) {
                    activateKaliLockFromBody(body)
                } else if (resp.isSuccessful && body != null) {
                    val json = org.json.JSONObject(body)
                    if (json.optBoolean("sucesso", false)) {
                        val arr = json.optJSONArray("faturas")
                        if (arr != null) {
                            val list = mutableListOf<Invoice>()
                            for (idx in 0 until arr.length()) {
                                val item = arr.getJSONObject(idx)
                                val id = item.optInt("id")
                                val mes = item.optString("mes")
                                val energia = item.optDouble("energia", 30.0)
                                val potencia = item.optDouble("potencia", 8.9)
                                val taxas = item.optDouble("taxas", 8.0)
                                val vencimento = item.optString("data_vencimento", "")
                                val estadoStr = item.optString("estado", "pendente")
                                val status = when (estadoStr.lowercase()) {
                                    "pago" -> InvoiceStatus.PAID
                                    "atrasado" -> InvoiceStatus.OVERDUE
                                    else -> InvoiceStatus.PENDING
                                }
                                list.add(Invoice(id, mes, energia, potencia, taxas, status, vencimento))
                            }
                            withContext(Dispatchers.Main) {
                                invoices.clear()
                                invoices.addAll(list)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                // Manter estado local se offline
            }
        }
    }

    fun fetchPartnerCatalog() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val req = okhttp3.Request.Builder()
                    .url("$baseServerUrl/api_propostas.php?action=catalogo_parceiros")
                    .build()
                val resp = telemetryHttpClient.newCall(req).execute()
                val respStr = resp.body?.string()
                if (resp.isSuccessful && !respStr.isNullOrBlank()) {
                    val obj = JSONObject(respStr)
                    if (obj.optBoolean("sucesso", false)) {
                        val arr = obj.optJSONArray("parceiros") ?: JSONArray()
                        val list = mutableListOf<PartnerOffer>()
                        for (i in 0 until arr.length()) {
                            val item = arr.getJSONObject(i)
                            val hexStr = item.optString("cor_destaque", "#10b981").removePrefix("#")
                            val parsedCol = hexStr.toLongOrNull(16)?.let { 0xFF000000L or it } ?: 0xFF10B981L
                            list.add(
                                PartnerOffer(
                                    id = item.optInt("id_parceiro", i + 1),
                                    nomeEmpresa = item.optString("nome_empresa", "Parceiro VeraWatt"),
                                    badgePatrocinador = item.optString("badge_patrocinador", "Certificado"),
                                    especialidade = item.optString("especialidade", ""),
                                    precoPorKwpEur = item.optDouble("preco_por_kwp_eur", 1180.0),
                                    garantiaAnos = item.optInt("garantia_anos", 25),
                                    prazoDias = item.optInt("prazo_dias", 7),
                                    avaliacao = item.optDouble("avaliacao", 4.8),
                                    corHex = parsedCol
                                )
                            )
                        }
                        withContext(Dispatchers.Main) {
                            partnerCatalog.clear()
                            partnerCatalog.addAll(list)
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun fetchMySolarProposals() {
        if (userId <= 0 || smartToken.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val payload = JSONObject()
                    .put("action", "minhas")
                    .put("smart_token", smartToken)
                val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val req = okhttp3.Request.Builder()
                    .url("$baseServerUrl/api_propostas.php")
                    .post(body)
                    .build()
                val resp = telemetryHttpClient.newCall(req).execute()
                val respStr = resp.body?.string()
                if (resp.isSuccessful && !respStr.isNullOrBlank()) {
                    val obj = JSONObject(respStr)
                    if (obj.optBoolean("sucesso", false)) {
                        val arr = obj.optJSONArray("pedidos") ?: JSONArray()
                        val parsed = mutableListOf<SolarProposal>()
                        for (i in 0 until arr.length()) {
                            val item = arr.getJSONObject(i)
                            val orc = if (item.isNull("orcamento_estimado_eur")) null else item.optDouble("orcamento_estimado_eur")
                            parsed.add(
                                SolarProposal(
                                    id = item.optInt("id_pedido", 0),
                                    codigoDossier = item.optString("codigo_dossier", ""),
                                    faturaMensalEur = item.optDouble("fatura_mensal_eur", 85.0),
                                    paineis = item.optInt("paineis_recomendados", 4),
                                    potenciaKwp = item.optDouble("potencia_kwp", 1.8),
                                    poupancaAnualEur = item.optDouble("poupanca_anual_eur", 0.0),
                                    paybackAnos = item.optDouble("payback_anos", 3.2),
                                    estado = item.optString("estado", "pendente_parceiro"),
                                    estadoLabel = item.optString("estado_label", "Pendente Parceiro"),
                                    parceiroEscolhido = item.optString("parceiro_escolhido", ""),
                                    parceiroNome = item.optString("parceiro_nome", ""),
                                    orcamentoEur = orc,
                                    respostaParceiro = item.optString("resposta_parceiro", ""),
                                    criadoEm = item.optString("criado_em", "")
                                )
                            )
                        }
                        withContext(Dispatchers.Main) {
                            solarProposals.clear()
                            solarProposals.addAll(parsed)
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun submitSolarProposal(
        panels: Int,
        kwhSavedYear: Double,
        eurosSavedYear: Double,
        co2Kg: Double,
        paybackYears: Double,
        biHoraria: Boolean,
        cutStandbyPct: Int,
        telefone: String,
        localidade: String,
        selectedPartnerId: Int? = null,
        selectedPartnerName: String = "",
        onResult: (Boolean, String) -> Unit
    ) {
        if (isSubmittingProposal) return
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) { isSubmittingProposal = true }
            try {
                val faturaEst = (eurosSavedYear / 12.0 / 0.48).coerceIn(25.0, 900.0)
                val kwp = (panels * 0.45)
                val payload = JSONObject()
                    .put("action", "criar")
                    .put("smart_token", smartToken)
                    .put("origem", "android")
                    .put("nome_contacto", userName.ifBlank { "Cliente VeraWatt" })
                    .put("email_contacto", userEmail)
                    .put("telefone_contacto", telefone.trim())
                    .put("localidade", localidade.trim())
                    .put("fatura_mensal", faturaEst)
                    .put("paineis", panels.coerceAtLeast(1))
                    .put("potencia_kwp", kwp)
                    .put("poupanca_anual", eurosSavedYear)
                    .put("payback_anos", paybackYears.coerceAtLeast(0.5))
                    .put("tarifa_bi_horaria", biHoraria)
                    .put("corte_standby_pct", cutStandbyPct)
                    .put("kwh_poupados_ano", kwhSavedYear)
                    .put("co2_evitado_kg", co2Kg)
                if (selectedPartnerId != null && selectedPartnerId > 0) {
                    payload.put("id_parceiro_preferido", selectedPartnerId)
                }
                if (selectedPartnerName.isNotBlank()) {
                    payload.put("parceiro_escolhido", selectedPartnerName)
                }
                val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val req = okhttp3.Request.Builder()
                    .url("$baseServerUrl/api_propostas.php")
                    .post(body)
                    .build()
                val resp = telemetryHttpClient.newCall(req).execute()
                val respStr = resp.body?.string()
                val json = if (!respStr.isNullOrBlank()) JSONObject(respStr) else null
                if (resp.isSuccessful && json?.optBoolean("sucesso", false) == true) {
                    val dossier = json.optString("codigo_dossier", "VW-SOL")
                    fetchMySolarProposals()
                    withContext(Dispatchers.Main) {
                        isSubmittingProposal = false
                        onResult(true, dossier)
                    }
                } else {
                    val err = json?.optString("erro", "Não foi possível enviar o dossiê B2B.")
                        ?: "Erro HTTP ${resp.code}"
                    withContext(Dispatchers.Main) {
                        isSubmittingProposal = false
                        onResult(false, err)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    isSubmittingProposal = false
                    onResult(false, "Sem ligação ao servidor BinaOS.")
                }
            }
        }
    }

    fun acceptSolarProposal(idPedido: Int, onResult: (Boolean, String) -> Unit) {
        if (userId <= 0 || smartToken.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val payload = JSONObject()
                    .put("action", "aceitar_cliente")
                    .put("smart_token", smartToken)
                    .put("id_pedido", idPedido)
                    .put("decisao", "adjudicado")
                val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val req = okhttp3.Request.Builder()
                    .url("$baseServerUrl/api_propostas.php")
                    .post(body)
                    .build()
                val resp = telemetryHttpClient.newCall(req).execute()
                val respStr = resp.body?.string()
                val json = if (!respStr.isNullOrBlank()) JSONObject(respStr) else null
                if (resp.isSuccessful && json?.optBoolean("sucesso", false) == true) {
                    fetchMySolarProposals()
                    withContext(Dispatchers.Main) {
                        onResult(true, json.optString("mensagem", "Proposta adjudicada!"))
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        onResult(false, json?.optString("erro", "Erro ao adjudicar.") ?: "Erro")
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { onResult(false, "Sem ligação ao servidor.") }
            }
        }
    }

    private fun applyContractStateJson(c: JSONObject?) {
        if (c == null) return
        val nifStr = c.optString("nif", "")
        val emp = c.optString("contrato_empresa", "")
        val tar = c.optString("contrato_tarifa", "")
        val tp = c.optString("contrato_tipo", "")
        val kwh = if (c.isNull("contrato_preco_kwh")) "" else "%.4f".format(c.optDouble("contrato_preco_kwh", 0.0))
        val dia = if (c.isNull("contrato_potencia_dia")) "" else "%.4f".format(c.optDouble("contrato_potencia_dia", 0.0))
        val fidel = c.optInt("contrato_fidelizacao_meses", 0)
        val fim = c.optString("contrato_data_fim", "")
        val emFidel = c.optBoolean("em_fidelidade", false)
        val diasFidel = c.optInt("dias_restantes_fidelidade", 0)

        userNif = nifStr
        contratoEmpresa = emp
        contratoTarifa = tar
        contratoTipo = tp
        contratoPrecoKwh = kwh
        contratoPotenciaDia = dia
        contratoFidelizacaoMeses = fidel
        contratoDataFim = fim
        contratoEmFidelidade = emFidel
        contratoDiasRestantes = diasFidel
        if (!c.isNull("num_paineis")) {
            configuredPanels = c.optInt("num_paineis", configuredPanels).coerceIn(0, 20)
        }
        if (!c.isNull("contrato_potencia_kva")) {
            contratoPotenciaKva = c.optDouble("contrato_potencia_kva", 4.60)
        }

        prefs.edit()
            .putString("user_nif", nifStr)
            .putString("contrato_empresa", emp)
            .putString("contrato_tarifa", tar)
            .putString("contrato_tipo", tp)
            .putString("contrato_preco_kwh", kwh)
            .putString("contrato_potencia_dia", dia)
            .putInt("contrato_fidelizacao_meses", fidel)
            .putString("contrato_data_fim", fim)
            .putBoolean("contrato_em_fidelidade", emFidel)
            .putInt("contrato_dias_restantes", diasFidel)
            .putInt("configured_panels", configuredPanels)
            .putFloat("contrato_potencia_kva", contratoPotenciaKva.toFloat())
            .apply()
    }

    fun fetchMyContract() {
        if (userId <= 0 || smartToken.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val payload = JSONObject()
                    .put("action", "meu_contrato")
                    .put("smart_token", smartToken)
                val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val req = okhttp3.Request.Builder()
                    .url("$baseServerUrl/api_contratos.php")
                    .post(body)
                    .build()
                val resp = telemetryHttpClient.newCall(req).execute()
                val respStr = resp.body?.string()
                if (resp.isSuccessful && !respStr.isNullOrBlank()) {
                    val obj = JSONObject(respStr)
                    if (obj.optBoolean("sucesso", false)) {
                        val c = obj.optJSONObject("contrato")
                        withContext(Dispatchers.Main) {
                            applyContractStateJson(c)
                        }
                    }
                }
            } catch (_: Exception) {}
        }
    }

    fun fetchEnergyOffers(forceRefresh: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) { isLoadingOffers = true }
            try {
                val payload = JSONObject()
                    .put("action", "ofertas")
                    .put("force_refresh", if (forceRefresh) "1" else "0")
                if (smartToken.isNotBlank()) {
                    payload.put("smart_token", smartToken)
                }
                val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val req = okhttp3.Request.Builder()
                    .url("$baseServerUrl/api_contratos.php")
                    .post(body)
                    .build()
                val resp = telemetryHttpClient.newCall(req).execute()
                val respStr = resp.body?.string()
                if (resp.isSuccessful && !respStr.isNullOrBlank()) {
                    val obj = JSONObject(respStr)
                    if (obj.optBoolean("sucesso", false)) {
                        val arr = obj.optJSONArray("ofertas") ?: JSONArray()
                        val list = mutableListOf<EnergyOffer>()
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            list.add(
                                EnergyOffer(
                                    codigoOferta = o.optString("codigo_oferta", ""),
                                    empresa = o.optString("empresa", ""),
                                    tarifa = o.optString("tarifa", ""),
                                    tipoTarifa = o.optString("tipo_tarifa", "Fixa"),
                                    precoKwh = o.optDouble("preco_kwh", 0.0),
                                    potenciaDia = o.optDouble("potencia_dia", 0.0),
                                    potenciaRefKva = o.optDouble("potencia_ref_kva", 4.60),
                                    estimativaMensalEur = o.optDouble("estimativa_mensal_eur", 0.0),
                                    fidelizacaoMeses = o.optInt("fidelizacao_meses", 0),
                                    duracaoTexto = o.optString("duracao_texto", "Sem fidelização"),
                                    energiaVerde = o.optBoolean("energia_verde", false),
                                    faturacaoNota = o.optString("faturacao_nota", ""),
                                    urlOficial = o.optString("url_oficial", ""),
                                    fichaUrl = o.optString("ficha_url", ""),
                                    fonteOrigem = o.optString("fonte_origem", ""),
                                    atualizadoEm = o.optString("atualizado_em", "")
                                )
                            )
                        }
                        val omieObj = obj.optJSONObject("omie")
                        val cObj = obj.optJSONObject("meu_contrato")
                        withContext(Dispatchers.Main) {
                            energyOffers.clear()
                            energyOffers.addAll(list)
                            offersLastSync = obj.optString("ultima_sincronizacao", "")
                            offersNextSync = obj.optString("proxima_atualizacao", "")
                            offersSourcesSummary = obj.optString("fontes_resumo", "")
                            offersConsumoRefKwh = obj.optDouble("consumo_referencia_kwh_mes", 250.0)
                            offersConsumoBaseReal = obj.optBoolean("consumo_base_real", false)
                            omieSpotEurKwh = if (omieObj != null && !omieObj.isNull("spot_eur_kwh")) omieObj.optDouble("spot_eur_kwh") else null
                            omieTodayCent = if (omieObj != null && !omieObj.isNull("hoje_cent")) omieObj.optDouble("hoje_cent") else null
                            applyContractStateJson(cObj)
                        }
                    }
                }
            } catch (_: Exception) {
            } finally {
                withContext(Dispatchers.Main) { isLoadingOffers = false }
            }
        }
    }

    fun askOllamaContractRecommendation(
        perfilCasa: String,
        horarioConsumo: String,
        prioridade: String,
        numPaineis: Int,
        potenciaKva: Double,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) { isAskingAiContract = true }
            try {
                val payload = JSONObject()
                    .put("action", "recomendar_ia")
                    .put("perfil_casa", perfilCasa)
                    .put("horario_consumo", horarioConsumo)
                    .put("prioridade", prioridade)
                    .put("num_paineis", numPaineis)
                    .put("potencia_kva", potenciaKva)
                if (smartToken.isNotBlank()) {
                    payload.put("smart_token", smartToken)
                }
                val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val req = okhttp3.Request.Builder()
                    .url("$baseServerUrl/api_contratos.php")
                    .post(body)
                    .build()
                val resp = aiOllamaClient.newCall(req).execute()
                val respStr = resp.body?.string()
                val json = if (!respStr.isNullOrBlank()) JSONObject(respStr) else null
                if (resp.isSuccessful && json?.optBoolean("sucesso", false) == true) {
                    val r = json.optJSONObject("recomendacao")
                    if (r != null) {
                        val rec = AiContractRecommendation(
                            codigoOferta = r.optString("codigo_oferta", ""),
                            empresa = r.optString("empresa", ""),
                            tarifa = r.optString("tarifa", ""),
                            estimativaMensalEur = r.optDouble("estimativa_mensal_perfil_eur", 0.0),
                            paineisRecomendados = r.optInt("paineis_recomendados", numPaineis),
                            potenciaKvaSugerida = r.optDouble("potencia_kva_sugerida", potenciaKva),
                            motivo = r.optString("motivo", ""),
                            dicaExtra = r.optString("dica_extra", ""),
                            fonteIa = r.optString("fonte_ia", "Ollama IA")
                        )
                        withContext(Dispatchers.Main) {
                            aiContractRecommendation = rec
                            isAskingAiContract = false
                            onResult(true, "Recomendação pronta via ${rec.fonteIa}!")
                        }
                        return@launch
                    }
                }
                withContext(Dispatchers.Main) {
                    isAskingAiContract = false
                    onResult(false, json?.optString("erro", "Não foi possível obter recomendação IA.") ?: "Erro IA")
                }
            } catch (_: Exception) {
                withContext(Dispatchers.Main) {
                    isAskingAiContract = false
                    onResult(false, "Sem ligação ao serviço IA Ollama.")
                }
            }
        }
    }

    fun chooseEnergyContract(
        codigoOferta: String,
        nifInput: String,
        confirmarTroca: Boolean,
        numPaineis: Int = configuredPanels,
        potenciaKva: Double = contratoPotenciaKva,
        onResult: (ok: Boolean, msg: String, needFidelityConfirm: Boolean) -> Unit
    ) {
        if (userId <= 0 || smartToken.isBlank()) {
            onResult(false, "Inicia sessão para associar um contrato.", false)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) { isSavingContract = true }
            try {
                val payload = JSONObject()
                    .put("action", "escolher_contrato")
                    .put("smart_token", smartToken)
                    .put("codigo_oferta", codigoOferta)
                    .put("nif", nifInput)
                    .put("num_paineis", numPaineis)
                    .put("potencia_kva", potenciaKva)
                    .put("confirmar_troca", if (confirmarTroca) 1 else 0)
                val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val req = okhttp3.Request.Builder()
                    .url("$baseServerUrl/api_contratos.php")
                    .post(body)
                    .build()
                val resp = telemetryHttpClient.newCall(req).execute()
                val respStr = resp.body?.string()
                val json = if (!respStr.isNullOrBlank()) JSONObject(respStr) else null
                if (resp.code == 409 && json?.optBoolean("requer_confirmacao_fidelidade", false) == true) {
                    val errMsg = json.optString("erro", "Este contrato ainda tem fidelização ativa. Confirmas a alteração?")
                    withContext(Dispatchers.Main) {
                        isSavingContract = false
                        onResult(false, errMsg, true)
                    }
                } else if (resp.isSuccessful && json?.optBoolean("sucesso", false) == true) {
                    val cObj = json.optJSONObject("contrato")
                    val okMsg = json.optString("mensagem", "Contrato associado ao teu NIF!")
                    withContext(Dispatchers.Main) {
                        applyContractStateJson(cObj)
                        isSavingContract = false
                        onResult(true, okMsg, false)
                    }
                    fetchEcoState()
                    syncTelemetryWithServer("tick")
                } else {
                    val err = json?.optString("erro", "Erro ao associar contrato.") ?: "Erro HTTP ${resp.code}"
                    withContext(Dispatchers.Main) {
                        isSavingContract = false
                        onResult(false, err, false)
                    }
                }
            } catch (_: Exception) {
                withContext(Dispatchers.Main) {
                    isSavingContract = false
                    onResult(false, "Sem ligação ao servidor.", false)
                }
            }
        }
    }

    fun bars(): List<Bar> {
        if (period == 0 && liveBars7d.isNotEmpty()) {
            return liveBars7d.toList()
        }
        val horasSolPico7Dias = listOf(4.4f, 4.9f, 3.8f, 4.6f, 5.1f, 5.3f, 4.7f)
        val solar7Dias = horasSolPico7Dias.map { hSol ->
            // Formula Fotovoltaica Real: N_Paineis * 0.45 kWp (450W) * Horas_Sol_Pico * 0.85 (Eficiencia Inversor)
            ((configuredPanels * 0.45f * hSol * 0.85f) * 10f).toInt() / 10f
        }
        val (labels, cons, sol) = when (period) {
            0 -> Triple(
                listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom"),
                listOf(10.6f, 10.1f, 11.4f, 9.9f, 10.8f, 13.2f, 12.5f),
                solar7Dias
            )
            1 -> Triple(
                listOf("Jan", "Fev", "Mar", "Abr", "Mai", "Jun", "Jul", "Ago", "Set", "Out", "Nov", "Dez"),
                listOf(320f, 290f, 280f, 250f, 230f, 210f, 220f, 240f, 240f, 270f, 300f, 330f),
                listOf(90f, 120f, 180f, 240f, 300f, 340f, 350f, 320f, 250f, 170f, 100f, 80f)
            )
            else -> Triple(
                listOf("2023", "2024", "2025", "2026"),
                listOf(3300f, 3250f, 3180f, 3100f),
                listOf(1800f, 2100f, 2400f, 2300f)
            )
        }
        return labels.indices.map { Bar(labels[it], cons[it], sol[it]) }
    }
}
