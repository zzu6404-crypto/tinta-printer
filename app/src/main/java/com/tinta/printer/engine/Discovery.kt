package com.tinta.printer.engine

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.Collections
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

/** Finds printers on the local network. No internet, no cloud. */
internal object Discovery {

    private val SERVICE_TYPES = listOf("_ipp._tcp.", "_pdl-datastream._tcp.", "_printer._tcp.")

    suspend fun discover(context: Context, timeoutMs: Long): List<PrinterInfo> {
        val mdns = Collections.synchronizedList(ArrayList<PrinterInfo>())
        val nsd = try {
            context.getSystemService(Context.NSD_SERVICE) as? NsdManager
        } catch (_: Throwable) {
            null
        }
        val listeners = ArrayList<NsdManager.DiscoveryListener>()

        if (nsd != null) {
            for (type in SERVICE_TYPES) {
                val listener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(serviceType: String) = Unit

                    override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                        try {
                            nsd.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                                override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = Unit

                                override fun onServiceResolved(info: NsdServiceInfo) {
                                    try {
                                        val address = info.host ?: return
                                        if (address !is Inet4Address) return
                                        val host = address.hostAddress ?: return
                                        if (mdns.none { it.host == host }) {
                                            mdns.add(
                                                PrinterInfo(
                                                    name = info.serviceName?.takeIf { it.isNotBlank() } ?: "HP LaserJet",
                                                    host = host,
                                                    port = if (info.port > 0) info.port else 631,
                                                    source = "mdns",
                                                ),
                                            )
                                        }
                                    } catch (_: Throwable) {
                                        // ignore single resolve problems
                                    }
                                }
                            })
                        } catch (_: Throwable) {
                            // discovery may be unavailable; the subnet scan still runs
                        }
                    }

                    override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit
                    override fun onDiscoveryStopped(serviceType: String) = Unit
                    override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
                    override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
                }
                try {
                    nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
                    listeners.add(listener)
                } catch (_: Throwable) {
                    // ignore and continue with other types
                }
            }
        }

        val hosts = localSubnetHosts()
        val scanned: List<PrinterInfo> = coroutineScope {
            val deferred = async(Dispatchers.IO) {
                withTimeoutOrNull(4500) { scanSubnet(hosts) } ?: emptyList()
            }
            delay(minOf(timeoutMs, 2500L))
            deferred.await()
        }

        for (listener in listeners) {
            try {
                nsd?.stopServiceDiscovery(listener)
            } catch (_: Throwable) {
                // already stopped
            }
        }

        val merged = ArrayList<PrinterInfo>()
        for (item in mdns + scanned) {
            if (merged.none { it.host == item.host }) merged.add(item)
        }
        return merged
    }

    fun probe(host: String, timeoutMs: Int): PrinterInfo? {
        val ipp = IppClient.getPrinterAttributes(host, timeoutMs)
        if (ipp != null) {
            val name = ipp.values["printer-name"]?.firstOrNull()?.takeIf { it.isNotBlank() }
                ?: ipp.values["printer-info"]?.firstOrNull()?.takeIf { it.isNotBlank() }
            val model = ipp.values["printer-make-and-model"]?.firstOrNull()?.takeIf { it.isNotBlank() }
            return PrinterInfo(name ?: model ?: "HP LaserJet", host, 631, model, "ipp")
        }
        val config = Http.get("http://$host/DevMgmt/ProductConfigDyn.xml", timeoutMs, timeoutMs, 200_000)
        if (config != null && config.code == 200) {
            val name = firstTag(config.text, "ProductName") ?: firstTag(config.text, "DeviceName")
            return PrinterInfo(name ?: "HP LaserJet", host, 631, null, "ledm")
        }
        if (ping(host, 631, timeoutMs) || ping(host, 9100, timeoutMs)) {
            return PrinterInfo("HP LaserJet", host, 631, null, "port")
        }
        return null
    }

    fun ping(host: String, port: Int, timeoutMs: Int): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun localSubnetHosts(): List<String> {
        val address = localAddress() ?: return emptyList()
        val bytes = address.address
        if (bytes.size != 4) return emptyList()
        val prefix = "${bytes[0].toInt() and 0xFF}.${bytes[1].toInt() and 0xFF}.${bytes[2].toInt() and 0xFF}"
        val own = bytes[3].toInt() and 0xFF
        return (1..254).filter { it != own }.map { "$prefix.$it" }
    }

    private fun localAddress(): Inet4Address? {
        var fallback: Inet4Address? = null
        try {
            for (iface in NetworkInterface.getNetworkInterfaces()) {
                if (!iface.isUp || iface.isLoopback) continue
                val name = iface.name ?: ""
                for (address in iface.inetAddresses) {
                    if (address !is Inet4Address) continue
                    if (address.isLoopbackAddress || address.isLinkLocalAddress) continue
                    if (!address.isSiteLocalAddress) continue
                    if (name.startsWith("wlan")) return address
                    if (name.startsWith("rmnet") || name.startsWith("tun") || name.startsWith("ccmni")) continue
                    if (fallback == null) fallback = address
                }
            }
        } catch (_: Throwable) {
            // ignore
        }
        return fallback
    }

    private suspend fun scanSubnet(hosts: List<String>): List<PrinterInfo> = coroutineScope {
        if (hosts.isEmpty()) return@coroutineScope emptyList()
        val found = Collections.synchronizedList(ArrayList<PrinterInfo>())
        val gate = Semaphore(48)
        val jobs = hosts.map { host ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    if (found.size >= 6) return@withPermit
                    val open = ping(host, 631, 320) || ping(host, 9100, 320)
                    if (!open) return@withPermit
                    if (!looksLikePrinter(host)) return@withPermit
                    val name = printerName(host) ?: "HP LaserJet"
                    if (found.none { it.host == host }) {
                        found.add(PrinterInfo(name, host, 631, source = "scan"))
                    }
                }
            }
        }
        jobs.awaitAll()
        found.toList()
    }

    private fun looksLikePrinter(host: String): Boolean {
        val status = Http.get("http://$host/DevMgmt/ProductStatusDyn.xml", 600, 900, 60_000)
        if (status != null && status.code == 200 && status.text.contains("Printer", ignoreCase = true)) {
            return true
        }
        val home = Http.get("http://$host/", 600, 900, 60_000)
        if (home != null && home.code == 200) {
            val text = home.text.lowercase()
            return text.contains("hp") || text.contains("laserjet") || text.contains("printer")
        }
        return false
    }

    private fun printerName(host: String): String? {
        val config = Http.get("http://$host/DevMgmt/ProductConfigDyn.xml", 700, 900, 120_000)
        if (config != null && config.code == 200) {
            return firstTag(config.text, "ProductName") ?: firstTag(config.text, "DeviceName")
        }
        return null
    }

    private fun firstTag(xml: String, tag: String): String? {
        val match = Regex(
            "<(?:[A-Za-z0-9_.-]+:)?$tag(?:\\s[^>]*)?>([\\s\\S]*?)</(?:[A-Za-z0-9_.-]+:)?$tag>",
            RegexOption.IGNORE_CASE,
        ).find(xml) ?: return null
        return match.groupValues.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
    }
}
