package com.vera_watt.network

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Base64
import com.vera_watt.model.SmartDevice
import com.vera_watt.model.SmartDeviceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class DiscoveredWizBulb(
    val ip: String,
    val mac: String = "",
    val isOn: Boolean = true,
    val dimming: Int = 85,
    val r: Int = 16,
    val g: Int = 185,
    val b: Int = 129,
    val tempKelvin: Int = 0,
    val sceneId: Int = 0,
    val rssi: Int = -55,
    val moduleName: String = "WiZ v2 Smart Bulb"
)

data class BridgeResult(
    val ok: Boolean,
    val json: JSONObject? = null,
    val error: String? = null,
    val needPair: Boolean = false,
    val needVidaaCert: Boolean = false
)

object WizLightController {
    private const val WIZ_UDP_PORT = 38899
    const val DEFAULT_WIZ_IP = "192.168.1.2"
    const val DEFAULT_WIZ_MAC = "d8a0114d7c1c"
    private const val BRIDGE_BASE_URL = "https://bina-server.taila8ef3d.ts.net/verawatt/api_wiz_control.php"

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(4000, TimeUnit.MILLISECONDS)
        .readTimeout(9500, TimeUnit.MILLISECONDS)
        .build()

    fun resolveTvDriver(dev: SmartDevice): String {
        val d = dev.tvDriver.trim().lowercase()
        if (d.isNotEmpty()) return d
        val hay = "${dev.brand} ${dev.statusNote} ${dev.tvInput} ${dev.name}".lowercase()
        return when {
            hay.contains("vidaa") || hay.contains("toshiba") || hay.contains("hisense") || hay.contains("36669") -> "vidaa"
            hay.contains("samsung") || hay.contains("tizen") -> "samsung"
            hay.contains("webos") || hay.contains("lg ") -> "lg_webos"
            hay.contains("roku") -> "roku"
            hay.contains("philips") || hay.contains("jointspace") -> "philips_tv"
            else -> "castv2"
        }
    }

    /**
     * Descobre o endereço IPv4 local do próprio telemóvel (ex.: "10.73.99.42" ou "192.168.1.68")
     */
    fun getLocalDeviceIp(context: Context): String {
        try {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val ipInt = wifiManager?.connectionInfo?.ipAddress ?: 0
            if (ipInt != 0) {
                val b1 = ipInt and 0xff
                val b2 = (ipInt shr 8) and 0xff
                val b3 = (ipInt shr 16) and 0xff
                val b4 = (ipInt shr 24) and 0xff
                if (b1 != 0 && b1 != 127) {
                    return "$b1.$b2.$b3.$b4"
                }
            }
        } catch (_: Exception) {
        }

        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            // Priorizar interfaces Wi-Fi (wlan0, swlan0, ap0) antes de interfaces móveis (rmnet)
            val sortedInterfaces = interfaces.sortedBy { iface ->
                val n = iface.name.lowercase()
                when {
                    n.startsWith("wlan") || n.startsWith("swlan") || n.startsWith("ap") || n.startsWith("wifi") -> 0
                    n.startsWith("eth") || n.startsWith("en") -> 1
                    n.startsWith("rmnet") || n.startsWith("ccmni") || n.startsWith("pdp") -> 9
                    else -> 5
                }
            }
            for (iface in sortedInterfaces) {
                if (!iface.isUp || iface.isLoopback) continue
                val addresses = iface.inetAddresses
                while (addresses.hasMoreElements()) {
                    val addr = addresses.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val host = addr.hostAddress ?: continue
                        if (host.startsWith("192.") || host.startsWith("10.") || host.startsWith("172.")) {
                            return host
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
        return ""
    }

    /**
     * Descobre o prefixo da sub-rede IPv4 local do telemóvel (ex.: "192.168.1" ou "10.73.99")
     */
    fun getLocalSubnetPrefix(context: Context): String {
        val localIp = getLocalDeviceIp(context)
        if (localIp.isNotEmpty()) {
            val parts = localIp.split(".")
            if (parts.size == 4) {
                return "${parts[0]}.${parts[1]}.${parts[2]}"
            }
        }
        return "192.168.1"
    }

    fun isOnSameSubnet(context: Context, targetIp: String): Boolean {
        val cleanIp = targetIp.trim()
        val parts = cleanIp.split(".")
        if (parts.size != 4 || parts.any { it.toIntOrNull() !in 0..255 }) return false
        val ownIp = getLocalDeviceIp(context)
        if (ownIp.isEmpty()) return false
        val ownPrefix = ownIp.substringBeforeLast(".")
        return cleanIp.startsWith("$ownPrefix.")
    }

    /**
     * Procura automaticamente lâmpadas WiZ v2 reais via UDP :38899 na rede Wi-Fi local
     * e opcionalmente através da bridge do servidor.
     */
    suspend fun discoverWizBulbs(
        context: Context,
        smartToken: String = "",
        allowServerBridge: Boolean = false
    ): List<DiscoveredWizBulb> = withContext(Dispatchers.IO) {
        val foundByIp = linkedMapOf<String, DiscoveredWizBulb>()
        val subnet = getLocalSubnetPrefix(context)
        val probePayload = """{"method":"getPilot","params":{}}""".toByteArray(Charsets.UTF_8)

        // Só faz broadcast UDP local se estiver ligado a uma rede Wi-Fi local
        val ownIp = getLocalDeviceIp(context)
        if (ownIp.isNotEmpty()) {
            var socket: DatagramSocket? = null
            var multicastLock: WifiManager.MulticastLock? = null
            try {
                val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                multicastLock = wifi?.createMulticastLock("verawatt_wiz_discovery")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            } catch (_: Exception) {
            }

            try {
                socket = DatagramSocket()
                socket.broadcast = true
                socket.soTimeout = 110

                val priorityTargets = mutableListOf("255.255.255.255", "$subnet.255")
                if (subnet == "192.168.1") {
                    priorityTargets.add(0, DEFAULT_WIZ_IP)
                }
                for (target in priorityTargets.distinct()) {
                    try {
                        val addr = InetAddress.getByName(target)
                        socket.send(DatagramPacket(probePayload, probePayload.size, addr, WIZ_UDP_PORT))
                    } catch (_: Exception) {
                    }
                }

                // Varrimento UDP :38899 em toda a sub-rede local atual
                for (host in 1..254) {
                    try {
                        val addr = InetAddress.getByName("$subnet.$host")
                        socket.send(DatagramPacket(probePayload, probePayload.size, addr, WIZ_UDP_PORT))
                    } catch (_: Exception) {
                    }
                }

                val deadline = System.currentTimeMillis() + 750L
                val recvBuf = ByteArray(2048)

                while (System.currentTimeMillis() < deadline) {
                    try {
                        val recvPacket = DatagramPacket(recvBuf, recvBuf.size)
                        socket.receive(recvPacket)
                        val senderIp = recvPacket.address?.hostAddress ?: continue
                        val jsonStr = String(recvPacket.data, 0, recvPacket.length, Charsets.UTF_8)
                        parsePilotResponse(senderIp, jsonStr)?.let { bulb ->
                            foundByIp[senderIp] = bulb
                        }
                    } catch (_: SocketTimeoutException) {
                    } catch (_: Exception) {
                        break
                    }
                }
            } catch (_: Exception) {
            } finally {
                try {
                    socket?.close()
                } catch (_: Exception) {
                }
                try {
                    multicastLock?.let { if (it.isHeld) it.release() }
                } catch (_: Exception) {
                }
            }
        }

        // Fallback via Bridge apenas quando autorizado na rede/hub da conta
        if (allowServerBridge && foundByIp.isEmpty()) {
            callServerBridge("action=discover&ip=$DEFAULT_WIZ_IP", smartToken)?.let { bridgeJson ->
                val ip = bridgeJson.optString("ip", DEFAULT_WIZ_IP)
                val rawObj = bridgeJson.optJSONObject("raw")
                if (rawObj != null) {
                    parsePilotResponse(ip, rawObj.toString())?.let { bulb ->
                        foundByIp[ip] = bulb
                    }
                }
            }
        }

        foundByIp.values.toList()
    }

    /**
     * Procura verdadeira na rede local por:
     * 1. Lâmpadas Inteligentes WiZ (UDP :38899) ou Yeelight (TCP :55443)
     * 2. Smart TVs / Google Cast / UPnP Media Renderers (SSDP :1900 e TCP :8008/:8009)
     * 3. Routers, Gateways, Medidores Shelly e nós ativos na sub-rede Wi-Fi (TCP :80/:443 + ARP Bridge)
     */
    suspend fun scanRealNetworkAndLights(
        context: Context,
        savedWizIp: String = "",
        smartToken: String = "",
        allowServerBridge: Boolean = false
    ): List<SmartDevice> = withContext(Dispatchers.IO) {
        val discoveredMap = ConcurrentHashMap<String, SmartDevice>()
        val subnet = getLocalSubnetPrefix(context)
        val ownIp = getLocalDeviceIp(context)

        // 1. Procurar lâmpadas WiZ reais na sub-rede
        val wizBulbs = discoverWizBulbs(context, smartToken, allowServerBridge)
        for (bulb in wizBulbs) {
            val syncedHex = if (bulb.tempKelvin > 0) {
                if (bulb.tempKelvin <= 3200) 0xFFFDE68A else 0xFFE0F2FE
            } else {
                rgbToHex(bulb.r, bulb.g, bulb.b)
            }
            val colorLabel = if (bulb.tempKelvin > 0) "Branco ${bulb.tempKelvin}K" else "RGB Sincronizado"
            val watts = if (bulb.isOn) ((bulb.dimming / 100f) * 9f).toInt().coerceAtLeast(2) else 0
            discoveredMap[bulb.ip] = SmartDevice(
                id = ipToStableId(bulb.ip, 1),
                name = "Lâmpada WiZ v2 (${bulb.ip})",
                brand = "WiZ Connected • UDP :38899" + if (bulb.mac.isNotEmpty()) " • MAC ${bulb.mac.takeLast(6)}" else "",
                room = "Iluminação",
                wattsUsage = watts,
                isOn = bulb.isOn,
                ecoOptimized = true,
                type = SmartDeviceType.LIGHT_RGB,
                colorHex = syncedHex,
                colorName = colorLabel,
                brightness = bulb.dimming,
                colorTempKelvin = bulb.tempKelvin,
                wizIp = bulb.ip,
                wizMac = bulb.mac,
                isRealHardware = true,
                statusNote = "Detetada por perto via UDP :38899 (RSSI ${bulb.rssi} dBm)"
            )
        }

        // 2. Descoberta SSDP / UPnP Multicast apenas quando o telemóvel está numa rede Wi-Fi local
        if (ownIp.isNotEmpty()) {
            val ssdpDevices = discoverSsdpDevices(context)
            for ((ip, serverBanner) in ssdpDevices) {
                if (discoveredMap.containsKey(ip) || ip == ownIp) continue
                val isHue = serverBanner.contains("IpBridge", ignoreCase = true) || serverBanner.contains("Hue", ignoreCase = true)
                val isVidaa = serverBanner.contains("VIDAA", ignoreCase = true) || serverBanner.contains("Hisense", ignoreCase = true) || serverBanner.contains("Toshiba", ignoreCase = true) || serverBanner.contains("His/1.0", ignoreCase = true)
                val isTv = isVidaa ||
                    serverBanner.contains("TV", ignoreCase = true) ||
                    serverBanner.contains("Render", ignoreCase = true) ||
                    serverBanner.contains("Samsung", ignoreCase = true) ||
                    serverBanner.contains("WebOS", ignoreCase = true) ||
                    serverBanner.contains("LG", ignoreCase = true) ||
                    serverBanner.contains("Roku", ignoreCase = true) ||
                    serverBanner.contains("Cast", ignoreCase = true)

                val devType = when {
                    isHue -> SmartDeviceType.LIGHT_RGB
                    isTv -> SmartDeviceType.SMART_TV
                    else -> SmartDeviceType.ENERGY_METER
                }
                val roomCat = when (devType) {
                    SmartDeviceType.LIGHT_RGB -> "Iluminação"
                    SmartDeviceType.SMART_TV -> "Smart TV & Media"
                    else -> "Rede & Hub"
                }
                val detectedDriver = when {
                    isVidaa -> "vidaa"
                    serverBanner.contains("Samsung", ignoreCase = true) -> "samsung"
                    serverBanner.contains("WebOS", ignoreCase = true) || serverBanner.contains("LG", ignoreCase = true) -> "lg_webos"
                    serverBanner.contains("Roku", ignoreCase = true) -> "roku"
                    serverBanner.contains("Philips", ignoreCase = true) -> "philips_tv"
                    isTv -> "castv2"
                    else -> ""
                }

                discoveredMap[ip] = SmartDevice(
                    id = ipToStableId(ip, 100),
                    name = when {
                        isHue -> "Philips Hue Bridge ($ip)"
                        isVidaa -> "Toshiba / VIDAA Smart TV ($ip)"
                        isTv -> "Smart TV UPnP ($ip)"
                        else -> "Dispositivo Smart UPnP ($ip)"
                    },
                    brand = serverBanner.take(42).ifBlank { "UPnP / SSDP :1900" },
                    room = roomCat,
                    wattsUsage = if (isTv) 85 else 12,
                    isOn = true,
                    ecoOptimized = true,
                    type = devType,
                    tvDriver = detectedDriver,
                    wizIp = ip,
                    isRealHardware = true,
                    statusNote = "Detetado via SSDP Multicast :1900"
                )
            }
        }

        // 3. Ler também o scanner da Bridge apenas quando na rede doméstica/hub associado
        (if (allowServerBridge) callServerBridge("action=scan_network", smartToken) else null)?.let { bridgeScan ->
            val arr = bridgeScan.optJSONArray("devices")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val ip = obj.optString("ip")
                    if (ip.isEmpty() || discoveredMap.containsKey(ip)) continue
                    val mac = obj.optString("mac")
                    val name = obj.optString("name", "Dispositivo ($ip)")
                    val brand = obj.optString("brand", "Rede Local")
                    val proto = obj.optString("protocol", "ARP / LAN")
                    val isWiz = obj.optBoolean("isWiz", false)
                    val typeStr = obj.optString("type", "ENERGY_METER")
                    val devType = when {
                        isWiz || typeStr == "LIGHT_RGB" -> SmartDeviceType.LIGHT_RGB
                        typeStr == "SMART_TV" -> SmartDeviceType.SMART_TV
                        typeStr == "CLIMATE_AC" -> SmartDeviceType.CLIMATE_AC
                        typeStr == "WATER_HEATER" -> SmartDeviceType.WATER_HEATER
                        typeStr == "ENERGY_METER" -> SmartDeviceType.ENERGY_METER
                        typeStr == "APPLIANCE" -> SmartDeviceType.APPLIANCE
                        else -> SmartDeviceType.ENERGY_METER
                    }
                    val roomCat = when (devType) {
                        SmartDeviceType.LIGHT_RGB -> "Iluminação"
                        SmartDeviceType.SMART_TV -> "Smart TV & Media"
                        SmartDeviceType.CLIMATE_AC,
                        SmartDeviceType.WATER_HEATER,
                        SmartDeviceType.APPLIANCE -> "Clima & Energia"
                        else -> "Rede & Hub"
                    }
                    val tvSt = obj.optJSONObject("tv_status")
                    val cfgEx = obj.optJSONObject("config_extra")
                    val srvDriver = cfgEx?.optString("driver", "")?.takeIf { it.isNotBlank() } ?: ""
                    val atvPairedSrv = obj.optBoolean("atv_paired", tvSt?.optBoolean("atv_paired", false) ?: false)
                    val vidCertSrv = tvSt?.optBoolean("vidaa_cert", cfgEx?.optBoolean("vidaa_cert", false) ?: false) ?: false
                    val savedSrv = cfgEx?.optBoolean("saved", false) ?: false
                    val tvVol = tvSt?.optInt("volume", obj.optInt("dimming", 20)) ?: obj.optInt("dimming", 20)
                    val tvMuted = tvSt?.optBoolean("muted", false) ?: false
                    val tvApp = tvSt?.optString("app", "")?.takeIf { it.isNotBlank() }
                        ?: if (srvDriver == "vidaa") "VIDAA OS" else "Smart TV"
                    val tTemp = cfgEx?.optInt("target_temp", if (devType == SmartDeviceType.WATER_HEATER) 55 else 22)
                        ?: if (devType == SmartDeviceType.WATER_HEATER) 55 else 22
                    val acModeSrv = cfgEx?.optString("ac_mode", "WindFree Eco")?.takeIf { it.isNotBlank() } ?: "WindFree Eco"
                    val fanSrv = cfgEx?.optString("fan_speed", "Auto")?.takeIf { it.isNotBlank() } ?: "Auto"
                    val progSrv = cfgEx?.optString("program_mode", "Eco 40-60 (Pico Solar)")?.takeIf { it.isNotBlank() } ?: "Eco 40-60 (Pico Solar)"
                    discoveredMap[ip] = SmartDevice(
                        id = ipToStableId(ip, 200 + i),
                        name = name,
                        brand = brand,
                        room = roomCat,
                        wattsUsage = obj.optInt("watts", 10),
                        isOn = obj.optBoolean("isOn", true),
                        ecoOptimized = true,
                        type = devType,
                        tvInput = tvApp,
                        tvVolume = tvVol,
                        tvMuted = tvMuted,
                        tvAmbilight = false,
                        atvPaired = atvPairedSrv,
                        tvDriver = srvDriver,
                        vidaaCertInstalled = vidCertSrv,
                        isSaved = savedSrv,
                        targetTemp = tTemp,
                        acMode = acModeSrv,
                        fanSpeed = fanSrv,
                        programMode = progSrv,
                        wizIp = ip,
                        wizMac = mac,
                        isRealHardware = true,
                        statusNote = "Via BinaOS Internet ($proto)"
                    )
                }
            }
        }

        // 4. Varrimento paralelo na sub-rede Wi-Fi apenas quando ligado a Wi-Fi local (em 4G/5G usa diretamente o BinaOS)
        if (ownIp.isNotEmpty()) {
            coroutineScope {
                val hostsToProbe = (1..254).map { "$subnet.$it" }.filter { it != ownIp && !discoveredMap.containsKey(it) }
                for (chunk in hostsToProbe.chunked(45)) {
                    val jobs = chunk.map { targetIp ->
                        async(Dispatchers.IO) {
                            probeHostPorts(targetIp)?.let { dev ->
                                discoveredMap.putIfAbsent(targetIp, dev)
                            }
                        }
                    }
                    jobs.awaitAll()
                }
            }
        }

        // Ordenar: primeiro luzes inteligentes, depois Smart TVs, depois Routers e nós de rede
        discoveredMap.values.sortedWith(
            compareBy<SmartDevice> {
                when (it.type) {
                    SmartDeviceType.LIGHT_RGB -> 0
                    SmartDeviceType.SMART_TV -> 1
                    else -> 2
                }
            }.thenBy { it.wizIp }
        )
    }

    fun probeHostPorts(ip: String): SmartDevice? {
        val lastOctet = ip.substringAfterLast(".").toIntOrNull() ?: 0

        // 1. Porta TCP 55443 (Xiaomi / Yeelight)
        if (isTcpPortOpen(ip, 55443, 110)) {
            return SmartDevice(
                id = ipToStableId(ip, 300),
                name = "Luz Inteligente Xiaomi / Yeelight ($ip)",
                brand = "Xiaomi / Yeelight • TCP :55443",
                room = "Iluminação",
                wattsUsage = 9,
                isOn = true,
                ecoOptimized = true,
                type = SmartDeviceType.LIGHT_RGB,
                wizIp = ip,
                isRealHardware = true,
                statusNote = "Detetada via LAN Control TCP :55443"
            )
        }

        // 1B. Porta TCP 9999 (TP-Link Tapo/Kasa), 6668 (Tuya Smart) ou 8081 (Sonoff eWeLink)
        if (isTcpPortOpen(ip, 9999, 100)) {
            return SmartDevice(
                id = ipToStableId(ip, 320),
                name = "Dispositivo TP-Link Tapo/Kasa ($ip)",
                brand = "TP-Link Smart • TCP :9999",
                room = "Clima & Energia",
                wattsUsage = 12,
                isOn = true,
                ecoOptimized = true,
                type = SmartDeviceType.ENERGY_METER,
                wizIp = ip,
                isRealHardware = true,
                statusNote = "Detetado via protocolo TP-Link :9999"
            )
        }
        if (isTcpPortOpen(ip, 6668, 100)) {
            return SmartDevice(
                id = ipToStableId(ip, 340),
                name = "Dispositivo Tuya Smart ($ip)",
                brand = "Tuya / Smart Life • TCP :6668",
                room = "Clima & Energia",
                wattsUsage = 10,
                isOn = true,
                ecoOptimized = true,
                type = SmartDeviceType.ENERGY_METER,
                wizIp = ip,
                isRealHardware = true,
                statusNote = "Detetado via protocolo Tuya LAN :6668"
            )
        }
        if (isTcpPortOpen(ip, 8081, 100)) {
            return SmartDevice(
                id = ipToStableId(ip, 360),
                name = "Interruptor / Tomada Sonoff ($ip)",
                brand = "Sonoff DIY / eWeLink • TCP :8081",
                room = "Clima & Energia",
                wattsUsage = 8,
                isOn = true,
                ecoOptimized = true,
                type = SmartDeviceType.ENERGY_METER,
                wizIp = ip,
                isRealHardware = true,
                statusNote = "Detetado via Sonoff REST :8081"
            )
        }

        // 2. Smart TVs: Toshiba/Hisense VIDAA (:36669/:9080/:38400 UPnP), Roku (:8060), Philips (:1925), Samsung (:8001), LG webOS (:3000), Android TV (:8009)
        if (isTcpPortOpen(ip, 36669, 120) && (isVidaaStatusOk(ip) || isTcpPortOpen(ip, 38400, 100))) {
            val upnpInfo = fetchVidaaUpnpInfo(ip)
            val vidName = upnpInfo?.first ?: "Toshiba / VIDAA Smart TV"
            val vidMac = upnpInfo?.second ?: ""
            return SmartDevice(
                id = ipToStableId(ip, 405),
                name = "$vidName ($ip)",
                brand = "Toshiba / VIDAA OS • UPnP :38400 + :36669",
                room = "Smart TV & Media",
                wattsUsage = 88,
                isOn = true,
                ecoOptimized = true,
                type = SmartDeviceType.SMART_TV,
                tvInput = "VIDAA UPnP + WoL ✓",
                tvVolume = 20,
                tvMuted = false,
                tvDriver = "vidaa",
                wizIp = ip,
                wizMac = vidMac,
                isRealHardware = true,
                statusNote = "Detetada na rede local (:38400 UPnP / :36669)"
            )
        }
        if (isTcpPortOpen(ip, 8060, 105)) {
            val rkName = fetchRokuFriendlyName(ip) ?: "Roku Smart TV ($ip)"
            return SmartDevice(
                id = ipToStableId(ip, 408),
                name = if (rkName.contains(ip)) rkName else "$rkName ($ip)",
                brand = "Roku ECP • HTTP :8060",
                room = "Smart TV & Media",
                wattsUsage = 75,
                isOn = true,
                ecoOptimized = true,
                type = SmartDeviceType.SMART_TV,
                tvInput = "Roku Home",
                tvDriver = "roku",
                wizIp = ip,
                isRealHardware = true,
                statusNote = "Detetada via Roku ECP :8060"
            )
        }
        if (isTcpPortOpen(ip, 8001, 105) || isTcpPortOpen(ip, 8002, 105)) {
            val sam = fetchSamsungTvInfo(ip)
            if (sam != null) {
                val (samName, samOn, samMac) = sam
                return SmartDevice(
                    id = ipToStableId(ip, 410),
                    name = "$samName ($ip)",
                    brand = "Samsung Tizen • TCP :8001",
                    room = "Smart TV & Media",
                    wattsUsage = if (samOn) 95 else 2,
                    isOn = samOn,
                    ecoOptimized = true,
                    type = SmartDeviceType.SMART_TV,
                    tvInput = "Samsung Tizen",
                    tvDriver = "samsung",
                    wizIp = ip,
                    wizMac = samMac,
                    isRealHardware = true,
                    statusNote = "Detetada via API Samsung Tizen :8001"
                )
            }
        }
        if ((isTcpPortOpen(ip, 3000, 105) || isTcpPortOpen(ip, 3001, 105)) && !isHttpWebHtmlServer(ip, 3000)) {
            return SmartDevice(
                id = ipToStableId(ip, 420),
                name = "LG webOS Smart TV ($ip)",
                brand = "LG ThinQ / webOS • TCP :3000",
                room = "Smart TV & Media",
                wattsUsage = 92,
                isOn = true,
                ecoOptimized = true,
                type = SmartDeviceType.SMART_TV,
                tvInput = "LG webOS",
                tvDriver = "lg_webos",
                wizIp = ip,
                isRealHardware = true,
                statusNote = "Detetada via LG webOS SSAP :3000"
            )
        }
        if (isTcpPortOpen(ip, 1925, 105)) {
            return SmartDevice(
                id = ipToStableId(ip, 430),
                name = "Philips Smart TV ($ip)",
                brand = "Philips JointSPACE • TCP :1925",
                room = "Smart TV & Media",
                wattsUsage = 80,
                isOn = true,
                ecoOptimized = true,
                type = SmartDeviceType.SMART_TV,
                tvInput = "Philips TV",
                tvDriver = "philips_tv",
                wizIp = ip,
                isRealHardware = true,
                statusNote = "Detetada via JointSPACE :1925"
            )
        }
        if (isTcpPortOpen(ip, 8009, 120) || isTcpPortOpen(ip, 8008, 120) || isTcpPortOpen(ip, 6466, 110)) {
            val friendlyName = fetchCastFriendlyName(ip) ?: "Android TV ($ip)"
            return SmartDevice(
                id = ipToStableId(ip, 400),
                name = "$friendlyName ($ip)",
                brand = "Android TV • CastV2 + Remote v2",
                room = "Smart TV & Media",
                wattsUsage = 85,
                isOn = true,
                ecoOptimized = true,
                type = SmartDeviceType.SMART_TV,
                tvInput = "Android TV Ativa",
                tvVolume = 20,
                tvMuted = false,
                tvAmbilight = false,
                tvDriver = "castv2",
                wizIp = ip,
                isRealHardware = true,
                statusNote = "Detetada na rede local (:8009 / :6466)"
            )
        }

        // 3. Porta TCP 80 ou 443 (Shelly, Tasmota, WLED, Daikin AC, Philips Hue, ESPHome, Impressoras, Router Gateway)
        if (isTcpPortOpen(ip, 80, 110) || isTcpPortOpen(ip, 443, 110)) {
            probeHttpSmartDevice(ip, lastOctet)?.let { return it }
        }

        // 4. ESPHome Native (:6053) e Gateway IP 1 ICMP
        if (isTcpPortOpen(ip, 6053, 100)) {
            return SmartDevice(
                id = ipToStableId(ip, 520),
                name = "Nó ESPHome / Sensor ($ip)",
                brand = "ESPHome API • TCP :6053",
                room = "Clima & Energia",
                wattsUsage = 6,
                isOn = true,
                ecoOptimized = true,
                type = SmartDeviceType.ENERGY_METER,
                wizIp = ip,
                isRealHardware = true,
                statusNote = "Detetado via ESPHome :6053"
            )
        }
        if (lastOctet == 1) {
            try {
                if (InetAddress.getByName(ip).isReachable(120)) {
                    return SmartDevice(
                        id = ipToStableId(ip, 600),
                        name = "Router / Gateway ($ip)",
                        brand = "Gateway Principal • Ping OK",
                        room = "Rede & Hub",
                        wattsUsage = 14,
                        isOn = true,
                        ecoOptimized = true,
                        type = SmartDeviceType.ENERGY_METER,
                        wizIp = ip,
                        isRealHardware = true,
                        statusNote = "Gateway ativo na LAN"
                    )
                }
            } catch (_: Exception) {
            }
        }

        return null
    }

    private fun probeHttpSmartDevice(ip: String, lastOctet: Int): SmartDevice? {
        val quickClient = OkHttpClient.Builder()
            .connectTimeout(260, TimeUnit.MILLISECONDS)
            .readTimeout(360, TimeUnit.MILLISECONDS)
            .build()

        fun getJson(path: String): Pair<JSONObject?, Map<String, String>> {
            return try {
                val req = Request.Builder().url("http://$ip$path").build()
                quickClient.newCall(req).execute().use { resp ->
                    val hdrMap = resp.headers.names().associate { it.lowercase() to (resp.header(it) ?: "") }
                    val raw = resp.body?.string() ?: ""
                    val obj = if (resp.isSuccessful && raw.trim().startsWith("{")) JSONObject(raw) else null
                    obj to hdrMap
                }
            } catch (_: Exception) {
                null to emptyMap()
            }
        }

        // Shelly Gen2
        val (sh2, _) = getJson("/rpc/Shelly.GetDeviceInfo")
        if (sh2 != null && sh2.has("app")) {
            val isEm = sh2.optString("app", "").contains("EM", ignoreCase = true)
            val sName = sh2.optString("name", "").ifBlank { "Shelly ${sh2.optString("app")} ($ip)" }
            return SmartDevice(
                id = ipToStableId(ip, 510),
                name = sName,
                brand = "Shelly Gen2 • HTTP RPC",
                room = if (isEm) "Rede & Hub" else "Clima & Energia",
                wattsUsage = 15,
                isOn = true,
                ecoOptimized = true,
                type = if (isEm) SmartDeviceType.ENERGY_METER else SmartDeviceType.APPLIANCE,
                tvDriver = "shelly",
                wizIp = ip,
                wizMac = sh2.optString("mac", ""),
                isRealHardware = true,
                statusNote = "Detetado via Shelly Gen2 RPC"
            )
        }

        // WLED RGB
        val (wled, _) = getJson("/json/info")
        if (wled != null && wled.has("leds")) {
            val wName = wled.optString("name", "WLED").ifBlank { "WLED" } + " ($ip)"
            return SmartDevice(
                id = ipToStableId(ip, 512),
                name = wName,
                brand = "WLED RGB • HTTP :80",
                room = "Iluminação",
                wattsUsage = 12,
                isOn = true,
                ecoOptimized = true,
                type = SmartDeviceType.LIGHT_RGB,
                tvDriver = "wled",
                wizIp = ip,
                wizMac = wled.optString("mac", ""),
                isRealHardware = true,
                statusNote = "Fita LED WLED na LAN"
            )
        }

        // Daikin AC
        try {
            val reqDk = Request.Builder().url("http://$ip/aircon/get_control_info").build()
            quickClient.newCall(reqDk).execute().use { resp ->
                val raw = resp.body?.string() ?: ""
                if (resp.isSuccessful && raw.contains("pow=")) {
                    val map = raw.split(",").mapNotNull { kv ->
                        val p = kv.split("=", limit = 2)
                        if (p.size == 2) p[0].trim() to p[1].trim() else null
                    }.toMap()
                    val isOn = map["pow"] == "1"
                    val stemp = map["stemp"]?.toFloatOrNull()?.toInt() ?: 22
                    return SmartDevice(
                        id = ipToStableId(ip, 514),
                        name = "Ar Condicionado Daikin ($ip)",
                        brand = "Daikin AC • HTTP :80",
                        room = "Clima & Energia",
                        wattsUsage = if (isOn) 440 else 2,
                        isOn = isOn,
                        ecoOptimized = true,
                        type = SmartDeviceType.CLIMATE_AC,
                        targetTemp = stemp,
                        tvDriver = "daikin_ac",
                        wizIp = ip,
                        isRealHardware = true,
                        statusNote = "Daikin AC Local ($stemp°C)"
                    )
                }
            }
        } catch (_: Exception) {
        }

        // Philips Hue Bridge
        val (hue, _) = getJson("/api/config")
        if (hue != null && hue.has("bridgeid")) {
            return SmartDevice(
                id = ipToStableId(ip, 516),
                name = hue.optString("name", "Philips Hue Bridge").ifBlank { "Philips Hue Bridge" } + " ($ip)",
                brand = "Philips Hue • HTTP Bridge",
                room = "Iluminação",
                wattsUsage = 5,
                isOn = true,
                ecoOptimized = true,
                type = SmartDeviceType.LIGHT_RGB,
                tvDriver = "hue_bridge",
                wizIp = ip,
                wizMac = hue.optString("mac", ""),
                isRealHardware = true,
                statusNote = "Hue Bridge detetada na LAN"
            )
        }

        // Tasmota / Printer / Router HTTP Root Header
        try {
            val req = Request.Builder().url("http://$ip/").build()
            quickClient.newCall(req).execute().use { resp ->
                val srvHdr = (resp.header("Server") ?: "")
                val srvLow = srvHdr.lowercase()
                val raw = (resp.body?.string() ?: "").lowercase()
                if (srvLow.contains("caddy") || raw.contains("verawatt")) return null
                if (srvLow.contains("hp ") || srvLow.contains("deskjet") || srvLow.contains("officejet") || srvLow.contains("laserjet") || srvLow.contains("epson") || srvLow.contains("canon") || srvLow.contains("brother")) {
                    val prName = Regex("HP\\s+[A-Za-z0-9\\s-]{3,28}", RegexOption.IGNORE_CASE).find(srvHdr)?.value?.trim()
                        ?: "Impressora de Rede"
                    return SmartDevice(
                        id = ipToStableId(ip, 518),
                        name = "$prName ($ip)",
                        brand = "Impressora LAN • HTTP / IPP",
                        room = "Rede & Hub",
                        wattsUsage = 14,
                        isOn = true,
                        ecoOptimized = true,
                        type = SmartDeviceType.APPLIANCE,
                        programMode = "Standby Eco",
                        tvDriver = "lan_host",
                        wizIp = ip,
                        isRealHardware = true,
                        statusNote = "Impressora detetada na LAN"
                    )
                }
                if (lastOctet == 1 || lastOctet == 254) {
                    return SmartDevice(
                        id = ipToStableId(ip, 500),
                        name = "Router / Gateway Wi-Fi ($ip)",
                        brand = "Gateway Principal • HTTP/HTTPS",
                        room = "Rede & Hub",
                        wattsUsage = 14,
                        isOn = true,
                        ecoOptimized = true,
                        type = SmartDeviceType.ENERGY_METER,
                        tvDriver = "gateway",
                        wizIp = ip,
                        isRealHardware = true,
                        statusNote = "Gateway ativo em $ip"
                    )
                }
            }
        } catch (_: Exception) {
        }
        return null
    }

    private fun fetchVidaaUpnpInfo(ip: String): Pair<String, String>? {
        return try {
            val quickClient = OkHttpClient.Builder()
                .connectTimeout(280, TimeUnit.MILLISECONDS)
                .readTimeout(420, TimeUnit.MILLISECONDS)
                .build()
            val req = Request.Builder().url("http://$ip:38400/MediaServer/rendererdevicedesc.xml").build()
            quickClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string() ?: return@use null
                if (!resp.isSuccessful || !raw.contains("<device", ignoreCase = true)) return@use null
                val name = Regex("<friendlyName>([^<]+)</friendlyName>", RegexOption.IGNORE_CASE)
                    .find(raw)?.groupValues?.getOrNull(1)?.trim()?.ifBlank { "Toshiba / VIDAA Smart TV" }
                    ?: "Toshiba / VIDAA Smart TV"
                val macHex = Regex("(?:macWifi|mac|macEthernet)=([0-9a-fA-F:]{12,17})", RegexOption.IGNORE_CASE)
                    .find(raw)?.groupValues?.getOrNull(1)?.replace(Regex("[^0-9a-fA-F]"), "")?.lowercase() ?: ""
                val macFmt = if (macHex.length == 12) macHex.chunked(2).joinToString(":") else ""
                name to macFmt
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun isVidaaStatusOk(ip: String): Boolean {
        return try {
            val quickClient = OkHttpClient.Builder()
                .connectTimeout(260, TimeUnit.MILLISECONDS)
                .readTimeout(350, TimeUnit.MILLISECONDS)
                .build()
            val req = Request.Builder().url("http://$ip:9080/").build()
            quickClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string() ?: return@use false
                resp.isSuccessful && raw.contains("status=ok")
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun isHttpWebHtmlServer(ip: String, port: Int): Boolean {
        return try {
            val quickClient = OkHttpClient.Builder()
                .connectTimeout(240, TimeUnit.MILLISECONDS)
                .readTimeout(300, TimeUnit.MILLISECONDS)
                .build()
            val req = Request.Builder().url("http://$ip:$port/").build()
            quickClient.newCall(req).execute().use { resp ->
                val raw = (resp.body?.string() ?: "").lowercase()
                resp.isSuccessful && (raw.contains("<html") || raw.contains("<!doctype") || raw.contains("gitea") || raw.contains("grafana"))
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun fetchRokuFriendlyName(ip: String): String? {
        return try {
            val quickClient = OkHttpClient.Builder()
                .connectTimeout(320, TimeUnit.MILLISECONDS)
                .readTimeout(420, TimeUnit.MILLISECONDS)
                .build()
            val req = Request.Builder().url("http://$ip:8060/query/device-info").build()
            quickClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string() ?: return@use null
                if (!resp.isSuccessful) return@use null
                Regex("<friendly-device-name>([^<]+)</friendly-device-name>", RegexOption.IGNORE_CASE)
                    .find(raw)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchSamsungTvInfo(ip: String): Triple<String, Boolean, String>? {
        return try {
            val quickClient = OkHttpClient.Builder()
                .connectTimeout(350, TimeUnit.MILLISECONDS)
                .readTimeout(450, TimeUnit.MILLISECONDS)
                .build()
            val req = Request.Builder().url("http://$ip:8001/api/v2/").build()
            quickClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string() ?: return@use null
                if (!resp.isSuccessful) return@use null
                val dev = JSONObject(raw).optJSONObject("device") ?: return@use null
                val name = dev.optString("name", "Samsung Smart TV").trim().ifBlank { "Samsung Smart TV" }
                val isOn = dev.optString("PowerState", "on").equals("on", ignoreCase = true)
                val mac = dev.optString("wifiMac", "").trim().lowercase()
                Triple(name, isOn, mac)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchCastFriendlyName(ip: String): String? {
        return try {
            val quickClient = OkHttpClient.Builder()
                .connectTimeout(350, TimeUnit.MILLISECONDS)
                .readTimeout(450, TimeUnit.MILLISECONDS)
                .build()
            val req = Request.Builder().url("http://$ip:8008/setup/eureka_info").build()
            quickClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string() ?: return@use null
                if (!resp.isSuccessful) return@use null
                JSONObject(raw).optString("name", "").trim().takeIf { it.isNotBlank() }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun isTcpPortOpen(ip: String, port: Int, timeoutMs: Int): Boolean {
        var s: Socket? = null
        return try {
            s = Socket()
            s.connect(InetSocketAddress(ip, port), timeoutMs)
            true
        } catch (_: Exception) {
            false
        } finally {
            try {
                s?.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun discoverSsdpDevices(context: Context): Map<String, String> {
        val result = linkedMapOf<String, String>()
        var multicastLock: WifiManager.MulticastLock? = null
        var socket: DatagramSocket? = null
        try {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wifi?.createMulticastLock("verawatt_ssdp_discovery")?.apply {
                setReferenceCounted(false)
                acquire()
            }
            socket = DatagramSocket()
            socket.soTimeout = 200
            val query = (
                "M-SEARCH * HTTP/1.1\r\n" +
                    "HOST: 239.255.255.250:1900\r\n" +
                    "MAN: \"ssdp:discover\"\r\n" +
                    "MX: 1\r\n" +
                    "ST: ssdp:all\r\n\r\n"
                ).toByteArray(Charsets.UTF_8)
            val group = InetAddress.getByName("239.255.255.250")
            socket.send(DatagramPacket(query, query.size, group, 1900))

            val deadline = System.currentTimeMillis() + 650L
            val buf = ByteArray(2048)
            while (System.currentTimeMillis() < deadline) {
                try {
                    val pkt = DatagramPacket(buf, buf.size)
                    socket.receive(pkt)
                    val ip = pkt.address?.hostAddress ?: continue
                    val raw = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                    val serverLine = raw.lineSequence()
                        .firstOrNull { it.startsWith("SERVER:", ignoreCase = true) }
                        ?.substringAfter(":")?.trim() ?: "UPnP Device"
                    result[ip] = serverLine
                } catch (_: SocketTimeoutException) {
                } catch (_: Exception) {
                    break
                }
            }
        } catch (_: Exception) {
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
            try {
                if (multicastLock?.isHeld == true) multicastLock.release()
            } catch (_: Exception) {
            }
        }
        return result
    }

    private fun ipToStableId(ip: String, fallback: Int): Int {
        val parts = ip.split(".")
        return if (parts.size == 4) {
            val p3 = parts[2].toIntOrNull() ?: 1
            val p4 = parts[3].toIntOrNull() ?: fallback
            (p3 * 1000) + p4
        } else {
            fallback
        }
    }

    /**
     * Lê o estado atual real de uma lâmpada WiZ v2 específica pelo IP (UDP direto ou Bridge)
     */
    suspend fun getPilotStatus(ip: String, smartToken: String = "", context: Context? = null): DiscoveredWizBulb? = withContext(Dispatchers.IO) {
        val cleanIp = ip.trim().ifEmpty { DEFAULT_WIZ_IP }
        val tryLocal = context == null || isOnSameSubnet(context, cleanIp)
        if (tryLocal) {
            val resp = sendRawUdp(cleanIp, """{"method":"getPilot","params":{}}""", waitReply = true)
            if (resp != null) {
                parsePilotResponse(cleanIp, resp)?.let { return@withContext it }
            }
        }
        val bridgeJson = callServerBridge("action=status&ip=${URLEncoder.encode(cleanIp, "UTF-8")}", smartToken)
        val rawObj = bridgeJson?.optJSONObject("raw") ?: return@withContext null
        parsePilotResponse(cleanIp, rawObj.toString())
    }

    /**
     * Testa conectividade real (Ping / TCP / Bridge) de qualquer dispositivo
     */
    suspend fun pingNetworkDevice(ip: String, smartToken: String = "", context: Context? = null): Boolean = withContext(Dispatchers.IO) {
        val cleanIp = ip.trim()
        if (cleanIp.isEmpty()) return@withContext false
        val tryLocal = context == null || isOnSameSubnet(context, cleanIp)
        if (tryLocal) {
            if (
                isTcpPortOpen(cleanIp, 80, 220) ||
                isTcpPortOpen(cleanIp, 443, 220) ||
                isTcpPortOpen(cleanIp, 8009, 220) ||
                isTcpPortOpen(cleanIp, 6466, 220) ||
                isTcpPortOpen(cleanIp, 36669, 220) ||
                isTcpPortOpen(cleanIp, 38400, 220) ||
                isTcpPortOpen(cleanIp, 9080, 220) ||
                isTcpPortOpen(cleanIp, 8001, 220) ||
                isTcpPortOpen(cleanIp, 3000, 220) ||
                isTcpPortOpen(cleanIp, 8060, 220) ||
                isTcpPortOpen(cleanIp, 1925, 220)
            ) {
                return@withContext true
            }
            try {
                if (InetAddress.getByName(cleanIp).isReachable(280)) return@withContext true
            } catch (_: Exception) {
            }
        }
        val stRes = callServerBridgeRaw("action=status&ip=${URLEncoder.encode(cleanIp, "UTF-8")}", smartToken)
        if (stRes.ok) return@withContext true
        val bridgeScan = callServerBridge("action=scan_network", smartToken)
        val arr = bridgeScan?.optJSONArray("devices")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                if (arr.getJSONObject(i).optString("ip") == cleanIp) return@withContext true
            }
        }
        false
    }

    /**
     * Liga ou desliga a lâmpada WiZ v2 real (UDP direto na LAN + Bridge BinaOS pela Internet)
     */
    suspend fun setState(ip: String, isOn: Boolean, smartToken: String = "", context: Context? = null): Boolean = withContext(Dispatchers.IO) {
        val cleanIp = ip.trim().ifEmpty { DEFAULT_WIZ_IP }
        if (context == null || isOnSameSubnet(context, cleanIp)) {
            val payload = """{"id":1,"method":"setState","params":{"state":$isOn}}"""
            val directReply = sendRawUdp(cleanIp, payload, waitReply = true)
            if (directReply != null) return@withContext true
        }

        val bridgeReply = callServerBridge("action=state&ip=${URLEncoder.encode(cleanIp, "UTF-8")}&state=$isOn", smartToken)
        bridgeReply?.optBoolean("sucesso", false) == true
    }

    /**
     * Muda a cor RGB (0..255) e o brilho (10..100) da lâmpada WiZ v2 real
     */
    suspend fun setRgbColor(ip: String, r: Int, g: Int, b: Int, dimming: Int, smartToken: String = "", context: Context? = null): Boolean = withContext(Dispatchers.IO) {
        val cleanIp = ip.trim().ifEmpty { DEFAULT_WIZ_IP }
        val cr = r.coerceIn(0, 255)
        val cg = g.coerceIn(0, 255)
        val cb = b.coerceIn(0, 255)
        val cDim = dimming.coerceIn(10, 100)
        if (context == null || isOnSameSubnet(context, cleanIp)) {
            val payload = """{"id":1,"method":"setPilot","params":{"state":true,"r":$cr,"g":$cg,"b":$cb,"dimming":$cDim}}"""
            val directReply = sendRawUdp(cleanIp, payload, waitReply = true)
            if (directReply != null) return@withContext true
        }

        val bridgeReply = callServerBridge(
            "action=rgb&ip=${URLEncoder.encode(cleanIp, "UTF-8")}&r=$cr&g=$cg&b=$cb&dimming=$cDim",
            smartToken
        )
        bridgeReply?.optBoolean("sucesso", false) == true
    }

    /**
     * Muda a temperatura de branco em Kelvin (2200K a 6500K) e o brilho (10..100) da lâmpada WiZ v2 real
     */
    suspend fun setWhiteKelvin(ip: String, kelvin: Int, dimming: Int, smartToken: String = "", context: Context? = null): Boolean = withContext(Dispatchers.IO) {
        val cleanIp = ip.trim().ifEmpty { DEFAULT_WIZ_IP }
        val cKelvin = kelvin.coerceIn(2200, 6500)
        val cDim = dimming.coerceIn(10, 100)
        if (context == null || isOnSameSubnet(context, cleanIp)) {
            val payload = """{"id":1,"method":"setPilot","params":{"state":true,"temp":$cKelvin,"dimming":$cDim}}"""
            val directReply = sendRawUdp(cleanIp, payload, waitReply = true)
            if (directReply != null) return@withContext true
        }

        val bridgeReply = callServerBridge(
            "action=kelvin&ip=${URLEncoder.encode(cleanIp, "UTF-8")}&temp=$cKelvin&dimming=$cDim",
            smartToken
        )
        bridgeReply?.optBoolean("sucesso", false) == true
    }

    /**
     * Ativa uma cena nativa da lâmpada WiZ v2 (ex.: 4 = Party, 1 = Ocean, 2 = Romance, 6 = Cozy, 14 = Night light, 31 = Pulse)
     */
    suspend fun setScene(ip: String, sceneId: Int, dimming: Int, speed: Int = 100, smartToken: String = "", context: Context? = null): Boolean = withContext(Dispatchers.IO) {
        val cleanIp = ip.trim().ifEmpty { DEFAULT_WIZ_IP }
        val cDim = dimming.coerceIn(10, 100)
        val cSpeed = speed.coerceIn(20, 200)
        if (context == null || isOnSameSubnet(context, cleanIp)) {
            val payload = """{"id":1,"method":"setPilot","params":{"state":true,"sceneId":$sceneId,"dimming":$cDim,"speed":$cSpeed}}"""
            val directReply = sendRawUdp(cleanIp, payload, waitReply = true)
            if (directReply != null) return@withContext true
        }

        val bridgeReply = callServerBridge(
            "action=scene&ip=${URLEncoder.encode(cleanIp, "UTF-8")}&sceneId=$sceneId&dimming=$cDim&speed=$cSpeed",
            smartToken
        )
        bridgeReply?.optBoolean("sucesso", false) == true
    }

    /**
     * Controlo remoto pela Internet de Smart TVs (Google Cast, DIAL, Android TV Remote v2, Roku, Philips) e outros dispositivos
     */
    suspend fun setRemoteDeviceState(ip: String, isOn: Boolean, driver: String = "castv2", smartToken: String = ""): BridgeResult = withContext(Dispatchers.IO) {
        val cleanIp = ip.trim()
        if (cleanIp.isEmpty()) return@withContext BridgeResult(false, error = "IP inválido")
        val drvParam = if (driver.isNotBlank()) "&driver=${URLEncoder.encode(driver, "UTF-8")}" else ""
        callServerBridgeRaw(
            "action=state&ip=${URLEncoder.encode(cleanIp, "UTF-8")}&state=$isOn$drvParam",
            smartToken
        )
    }

    suspend fun getTvStatus(ip: String, driver: String = "castv2", smartToken: String = ""): BridgeResult = withContext(Dispatchers.IO) {
        val cleanIp = ip.trim()
        if (cleanIp.isEmpty()) return@withContext BridgeResult(false, error = "IP inválido")
        val drv = driver.ifBlank { "castv2" }
        callServerBridgeRaw("action=tv_status&driver=${URLEncoder.encode(drv, "UTF-8")}&ip=${URLEncoder.encode(cleanIp, "UTF-8")}", smartToken)
    }

    suspend fun setTvVolume(ip: String, volume: Int?, muted: Boolean?, driver: String = "castv2", smartToken: String = ""): BridgeResult = withContext(Dispatchers.IO) {
        val cleanIp = ip.trim()
        if (cleanIp.isEmpty()) return@withContext BridgeResult(false, error = "IP inválido")
        val drv = driver.ifBlank { "castv2" }
        val sb = StringBuilder("action=tv_volume&driver=${URLEncoder.encode(drv, "UTF-8")}&ip=${URLEncoder.encode(cleanIp, "UTF-8")}")
        if (volume != null) sb.append("&volume=${volume.coerceIn(0, 100)}")
        if (muted != null) sb.append("&muted=$muted")
        callServerBridgeRaw(sb.toString(), smartToken)
    }

    suspend fun launchTvApp(ip: String, appKey: String, driver: String = "castv2", smartToken: String = ""): BridgeResult = withContext(Dispatchers.IO) {
        val cleanIp = ip.trim()
        if (cleanIp.isEmpty()) return@withContext BridgeResult(false, error = "IP inválido")
        val drv = driver.ifBlank { "castv2" }
        callServerBridgeRaw(
            "action=tv_app&driver=${URLEncoder.encode(drv, "UTF-8")}&ip=${URLEncoder.encode(cleanIp, "UTF-8")}&app=${URLEncoder.encode(appKey, "UTF-8")}",
            smartToken
        )
    }

    suspend fun sendTvKey(ip: String, key: String, driver: String = "castv2", smartToken: String = ""): BridgeResult = withContext(Dispatchers.IO) {
        val cleanIp = ip.trim()
        if (cleanIp.isEmpty()) return@withContext BridgeResult(false, error = "IP inválido")
        val drv = driver.ifBlank { "castv2" }
        callServerBridgeRaw(
            "action=tv_key&driver=${URLEncoder.encode(drv, "UTF-8")}&ip=${URLEncoder.encode(cleanIp, "UTF-8")}&key=${URLEncoder.encode(key, "UTF-8")}",
            smartToken
        )
    }

    suspend fun stopTvCast(ip: String, driver: String = "castv2", smartToken: String = ""): BridgeResult = withContext(Dispatchers.IO) {
        val cleanIp = ip.trim()
        if (cleanIp.isEmpty()) return@withContext BridgeResult(false, error = "IP inválido")
        val drv = driver.ifBlank { "castv2" }
        callServerBridgeRaw("action=tv_stop&driver=${URLEncoder.encode(drv, "UTF-8")}&ip=${URLEncoder.encode(cleanIp, "UTF-8")}", smartToken)
    }

    suspend fun sendTvMedia(ip: String, cmd: String, mediaUrl: String? = null, driver: String = "castv2", smartToken: String = ""): BridgeResult = withContext(Dispatchers.IO) {
        val cleanIp = ip.trim()
        if (cleanIp.isEmpty()) return@withContext BridgeResult(false, error = "IP inválido")
        val drv = driver.ifBlank { "castv2" }
        val urlPart = if (!mediaUrl.isNullOrBlank()) "&media_url=${URLEncoder.encode(mediaUrl, "UTF-8")}" else ""
        callServerBridgeRaw(
            "action=tv_media&driver=${URLEncoder.encode(drv, "UTF-8")}&ip=${URLEncoder.encode(cleanIp, "UTF-8")}&cmd=${URLEncoder.encode(cmd, "UTF-8")}$urlPart",
            smartToken
        )
    }

    suspend fun startTvPairing(ip: String, driver: String = "castv2", smartToken: String = ""): BridgeResult = withContext(Dispatchers.IO) {
        val cleanIp = ip.trim()
        if (cleanIp.isEmpty()) return@withContext BridgeResult(false, error = "IP inválido")
        val drv = driver.ifBlank { "castv2" }
        callServerBridgeRaw("action=tv_pair_start&driver=${URLEncoder.encode(drv, "UTF-8")}&ip=${URLEncoder.encode(cleanIp, "UTF-8")}", smartToken)
    }

    suspend fun finishTvPairing(ip: String, pairId: String, pin: String, driver: String = "castv2", smartToken: String = ""): BridgeResult = withContext(Dispatchers.IO) {
        val cleanIp = ip.trim()
        if (cleanIp.isEmpty()) return@withContext BridgeResult(false, error = "IP inválido")
        val drv = driver.ifBlank { "castv2" }
        callServerBridgeRaw(
            "action=tv_pair_finish&driver=${URLEncoder.encode(drv, "UTF-8")}&ip=${URLEncoder.encode(cleanIp, "UTF-8")}&pair_id=${URLEncoder.encode(pairId, "UTF-8")}&pin=${URLEncoder.encode(pin.trim(), "UTF-8")}",
            smartToken
        )
    }

    suspend fun sendDeviceCommand(
        ip: String,
        driver: String,
        params: Map<String, Any>,
        smartToken: String = ""
    ): BridgeResult = withContext(Dispatchers.IO) {
        val cleanIp = ip.trim()
        if (cleanIp.isEmpty()) return@withContext BridgeResult(false, error = "Dispositivo sem identificador/IP")
        val payload = JSONObject()
            .put("action", "device_command")
            .put("ip", cleanIp)
            .put("driver", driver)
            .put("smart_token", smartToken)
        params.forEach { (k, v) -> payload.put(k, v) }
        callServerBridgeRaw("action=device_command", smartToken, postJson = payload)
    }

    suspend fun uploadVidaaCertificate(
        ip: String,
        certBytes: ByteArray,
        password: String = "",
        smartToken: String = ""
    ): BridgeResult = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("action", "tv_vidaa_cert")
            .put("ip", ip.trim())
            .put("cert_base64", Base64.encodeToString(certBytes, Base64.NO_WRAP))
            .put("cert_password", password)
            .put("smart_token", smartToken)
        callServerBridgeRaw("action=tv_vidaa_cert", smartToken, postJson = payload)
    }

    suspend fun sendWakeOnLan(context: Context, macAddress: String): Boolean = withContext(Dispatchers.IO) {
        val hex = macAddress.replace(Regex("[^0-9a-fA-F]"), "")
        if (hex.length != 12) return@withContext false
        val macBytes = ByteArray(6) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
        val packet = ByteArray(6 + 16 * 6)
        for (i in 0 until 6) packet[i] = 0xFF.toByte()
        for (rep in 0 until 16) {
            System.arraycopy(macBytes, 0, packet, 6 + rep * 6, 6)
        }
        val subnet = getLocalSubnetPrefix(context)
        var sent = false
        var sock: DatagramSocket? = null
        try {
            sock = DatagramSocket()
            sock.broadcast = true
            for (bcast in listOf("255.255.255.255", "$subnet.255")) {
                try {
                    val addr = InetAddress.getByName(bcast)
                    sock.send(DatagramPacket(packet, packet.size, addr, 9))
                    sent = true
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
        } finally {
            try {
                sock?.close()
            } catch (_: Exception) {
            }
        }
        sent
    }

    private fun callServerBridgeRaw(queryParams: String, smartToken: String = "", postJson: JSONObject? = null): BridgeResult {
        return try {
            val tokSuffix = if (smartToken.isNotBlank() && !queryParams.contains("smart_token=")) {
                "&smart_token=${URLEncoder.encode(smartToken, "UTF-8")}"
            } else {
                ""
            }
            val reqBuilder = Request.Builder().url("$BRIDGE_BASE_URL?$queryParams$tokSuffix")
            if (postJson != null) {
                reqBuilder.post(postJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            }
            val req = reqBuilder.build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string()
                if (!resp.isSuccessful || body.isNullOrBlank()) {
                    return BridgeResult(false, error = "Erro HTTP ${resp.code}")
                }
                val obj = JSONObject(body)
                val ok = obj.optBoolean("sucesso", false)
                val err = obj.optString("erro", "").takeIf { it.isNotBlank() }
                val needPair = obj.optBoolean("need_pair", false)
                val needVidaa = obj.optBoolean("need_vidaa_cert", false)
                BridgeResult(ok, obj, err, needPair, needVidaa)
            }
        } catch (e: Exception) {
            BridgeResult(false, error = e.message ?: "Falha na ligação ao BinaOS")
        }
    }

    private fun callServerBridge(queryParams: String, smartToken: String = ""): JSONObject? {
        val res = callServerBridgeRaw(queryParams, smartToken)
        return if (res.ok) res.json else null
    }

    private fun sendRawUdp(ip: String, jsonPayload: String, waitReply: Boolean = true): String? {
        var socket: DatagramSocket? = null
        return try {
            socket = DatagramSocket()
            socket.soTimeout = 350
            val bytes = jsonPayload.toByteArray(Charsets.UTF_8)
            val addr = InetAddress.getByName(ip)
            val packet = DatagramPacket(bytes, bytes.size, addr, WIZ_UDP_PORT)
            socket.send(packet)
            if (!waitReply) return """{"success":true}"""

            val recvBuf = ByteArray(1024)
            val recvPacket = DatagramPacket(recvBuf, recvBuf.size)
            socket.receive(recvPacket)
            String(recvPacket.data, 0, recvPacket.length, Charsets.UTF_8)
        } catch (_: Exception) {
            null
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun parsePilotResponse(ip: String, jsonStr: String): DiscoveredWizBulb? {
        return try {
            val root = JSONObject(jsonStr)
            val res = root.optJSONObject("result") ?: return null
            val mac = res.optString("mac", DEFAULT_WIZ_MAC)
            val state = res.optBoolean("state", true)
            val dimming = res.optInt("dimming", 85).coerceIn(10, 100)
            val r = res.optInt("r", 16).coerceIn(0, 255)
            val g = res.optInt("g", 185).coerceIn(0, 255)
            val b = res.optInt("b", 129).coerceIn(0, 255)
            val temp = res.optInt("temp", 0)
            val sceneId = res.optInt("sceneId", 0)
            val rssi = res.optInt("rssi", -50)

            DiscoveredWizBulb(
                ip = ip,
                mac = mac,
                isOn = state,
                dimming = dimming,
                r = r,
                g = g,
                b = b,
                tempKelvin = temp,
                sceneId = sceneId,
                rssi = rssi
            )
        } catch (_: Exception) {
            null
        }
    }

    fun hexToRgb(colorHex: Long): Triple<Int, Int, Int> {
        val r = ((colorHex shr 16) and 0xFF).toInt()
        val g = ((colorHex shr 8) and 0xFF).toInt()
        val b = (colorHex and 0xFF).toInt()
        return Triple(r, g, b)
    }

    fun rgbToHex(r: Int, g: Int, b: Int): Long {
        val cr = (r and 0xFF).toLong()
        val cg = (g and 0xFF).toLong()
        val cb = (b and 0xFF).toLong()
        return (0xFFL shl 24) or (cr shl 16) or (cg shl 8) or cb
    }
}
