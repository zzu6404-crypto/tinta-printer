package com.tinta.printer.engine

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A printer the app can talk to. */
data class PrinterInfo(
    val name: String,
    val host: String,
    val port: Int = 631,
    val model: String? = null,
    val source: String = "manual",
)

/** Best-effort status of a printer. Unknown values stay null. */
data class PrinterStatus(
    val reachable: Boolean,
    val state: String? = null,
    val stateReasons: List<String> = emptyList(),
    val tonerPercent: Int? = null,
    val tonerText: String? = null,
    val pageCount: Int? = null,
    val displayName: String? = null,
    val note: String? = null,
)

/** Result of a print job. */
sealed class PrintResult {
    data class Success(val jobId: Int? = null, val via: String = "ipp") : PrintResult()
    data class Failure(val message: String, val detail: String? = null) : PrintResult()
}

/**
 * Network engine for the HP LaserJet Pro MFP M125nw family.
 *
 * Printing happens over the home network (IPP on port 631, raw PDF on port
 * 9100), so the phone stays on its normal Wi-Fi and keeps its internet
 * connection. No internet service is needed.
 */
object Engine {

    /** Find printers with mDNS and a short local subnet scan. */
    suspend fun discover(context: Context, timeoutMs: Long = 5000): List<PrinterInfo> =
        withContext(Dispatchers.IO) { Discovery.discover(context, timeoutMs) }

    /** Check one address and build a printer entry for it. Null when nothing answers. */
    suspend fun probe(host: String, timeoutMs: Int = 1500): PrinterInfo? =
        withContext(Dispatchers.IO) { Discovery.probe(host, timeoutMs) }

    /** Read status and supplies. Never throws. */
    suspend fun status(host: String): PrinterStatus =
        withContext(Dispatchers.IO) { PrinterStatusReader.read(host) }

    /** Print a PDF over IPP, with a raw port 9100 fallback. */
    suspend fun printPdf(
        host: String,
        pdf: ByteArray,
        jobName: String,
        copies: Int = 1,
        paper: String = "iso_a4_210x297mm",
    ): PrintResult = withContext(Dispatchers.IO) {
        IppClient.printPdf(host, pdf, jobName, copies, paper)
    }

    /** Try an AirScan/eSCL scan. Null when the printer does not support it. */
    suspend fun scanToJpeg(host: String, dpi: Int = 200, color: Boolean = true): ByteArray? =
        withContext(Dispatchers.IO) { ScanClient.scan(host, dpi, color) }

    /** Fast TCP reachability check. Never throws. */
    fun ping(host: String, port: Int, timeoutMs: Int = 800): Boolean =
        Discovery.ping(host, port, timeoutMs)

    /** All usable host addresses of the current /24, own address excluded. */
    fun localSubnetHosts(): List<String> = Discovery.localSubnetHosts()
}
