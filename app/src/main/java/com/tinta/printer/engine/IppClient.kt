package com.tinta.printer.engine

import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Very small IPP client (RFC 8010/8011) for AirPrint-style printers.
 * Only two operations are needed: Get-Printer-Attributes and Print-Job.
 */
internal object IppClient {

    private const val OP_PRINT_JOB = 0x0002
    private const val OP_GET_PRINTER_ATTRIBUTES = 0x000B

    data class Parsed(
        val statusCode: Int,
        val jobId: Int?,
        val statusMessage: String?,
        val values: Map<String, List<String>>,
        val ints: Map<String, Int>,
    ) {
        val ok: Boolean get() = statusCode <= 0x00FF
    }

    /** Ask the printer for its name and state. Null when IPP is not available. */
    fun getPrinterAttributes(host: String, timeoutMs: Int = 1500): Parsed? {
        val paths = listOf("/ipp/print", "/ipp/printer")
        for (path in paths) {
            val request = buildRequest(OP_GET_PRINTER_ATTRIBUTES, host, path, null, 1, null)
            val response = Http.post(
                "http://$host:631$path",
                "application/ipp",
                request,
                connectMs = timeoutMs,
                readMs = timeoutMs + 1500,
                maxBytes = 200_000,
            ) ?: continue
            if (response.code != 200) continue
            val parsed = parse(response.body) ?: continue
            if (parsed.ok) return parsed
        }
        return null
    }

    /** Print a PDF. IPP first, raw port 9100 second. */
    fun printPdf(
        host: String,
        pdf: ByteArray,
        jobName: String,
        copies: Int,
        paper: String,
    ): PrintResult {
        if (pdf.isEmpty()) {
            return PrintResult.Failure("PDF is empty", "PdfBuilder returned 0 bytes")
        }
        var detail: String? = null
        for (path in listOf("/ipp/print", "/ipp/printer")) {
            val request = buildRequest(OP_PRINT_JOB, host, path, jobName, copies, paper) + pdf
            val response = Http.post(
                "http://$host:631$path",
                "application/ipp",
                request,
                connectMs = 2500,
                readMs = 12000,
                maxBytes = 100_000,
            )
            if (response == null) {
                detail = "No answer from http://$host:631$path"
                continue
            }
            if (response.code != 200) {
                detail = "HTTP ${response.code} from $path"
                continue
            }
            val parsed = parse(response.body)
            if (parsed == null) {
                detail = "Unreadable IPP response from $path"
                continue
            }
            if (parsed.ok) {
                return PrintResult.Success(parsed.jobId, "ipp")
            }
            detail = "IPP status 0x${parsed.statusCode.toString(16)}" +
                (parsed.statusMessage?.let { ": $it" } ?: "")
        }
        val raw = rawPrint(host, pdf)
        if (raw is PrintResult.Success) return raw
        return PrintResult.Failure(
            "Printer did not accept the job",
            detail ?: (raw as? PrintResult.Failure)?.detail,
        )
    }

    private fun rawPrint(host: String, pdf: ByteArray): PrintResult {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, 9100), 3000)
                socket.soTimeout = 10000
                val out = socket.getOutputStream()
                out.write(pdf)
                out.flush()
                try {
                    socket.shutdownOutput()
                } catch (_: Throwable) {
                    // some stacks do not allow it; closing is enough
                }
            }
            PrintResult.Success(null, "raw 9100")
        } catch (t: Throwable) {
            PrintResult.Failure("No connection to port 9100", t.message)
        }
    }

    private fun buildRequest(
        op: Int,
        host: String,
        path: String,
        jobName: String?,
        copies: Int,
        paper: String?,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(0x01)
        out.write(0x01)
        out.write((op shr 8) and 0xFF)
        out.write(op and 0xFF)
        out.write(0x00)
        out.write(0x00)
        out.write(0x00)
        out.write(0x01)
        out.write(0x01)

        writeString(out, 0x47, "attributes-charset", "utf-8")
        writeString(out, 0x48, "attributes-natural-language", "en")
        writeString(out, 0x45, "printer-uri", "ipp://$host$path")
        writeString(out, 0x42, "requesting-user-name", "tinta")

        if (jobName != null) {
            writeString(out, 0x42, "job-name", jobName.take(120).ifBlank { "Tinta Job" })
            if (copies > 1) writeInt(out, "copies", copies)
            if (!paper.isNullOrBlank()) writeString(out, 0x44, "media", paper)
            writeString(out, 0x49, "document-format", "application/pdf")
        } else {
            listOf(
                "printer-name",
                "printer-info",
                "printer-make-and-model",
                "printer-state",
                "printer-state-reasons",
                "printer-is-accepting-jobs",
            ).forEach { writeString(out, 0x44, "requested-attributes", it) }
        }
        out.write(0x03)
        return out.toByteArray()
    }

    private fun writeString(out: ByteArrayOutputStream, tag: Int, name: String, value: String) {
        val nameBytes = name.toByteArray(Charsets.UTF_8)
        val valueBytes = value.toByteArray(Charsets.UTF_8)
        out.write(tag)
        out.write((nameBytes.size shr 8) and 0xFF)
        out.write(nameBytes.size and 0xFF)
        out.write(nameBytes)
        out.write(0)
        out.write((valueBytes.size shr 8) and 0xFF)
        out.write(valueBytes.size and 0xFF)
        out.write(valueBytes)
    }

    private fun writeInt(out: ByteArrayOutputStream, name: String, value: Int) {
        val nameBytes = name.toByteArray(Charsets.UTF_8)
        out.write(0x21)
        out.write((nameBytes.size shr 8) and 0xFF)
        out.write(nameBytes.size and 0xFF)
        out.write(nameBytes)
        out.write(0)
        out.write(0x00)
        out.write(0x04)
        out.write((value shr 24) and 0xFF)
        out.write((value shr 16) and 0xFF)
        out.write((value shr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    private fun parse(body: ByteArray): Parsed? {
        if (body.size < 8) return null
        val status = ((body[2].toInt() and 0xFF) shl 8) or (body[3].toInt() and 0xFF)
        val values = LinkedHashMap<String, MutableList<String>>()
        val ints = LinkedHashMap<String, Int>()
        var jobId: Int? = null
        var index = 8
        while (index < body.size) {
            val tag = body[index].toInt() and 0xFF
            index++
            if (tag == 0x03) break
            if (tag in 0x01..0x05) continue
            if (index + 2 > body.size) break
            val nameLength = ((body[index].toInt() and 0xFF) shl 8) or (body[index + 1].toInt() and 0xFF)
            index += 2
            if (index + nameLength > body.size) break
            val name = String(body, index, nameLength, Charsets.UTF_8).lowercase()
            index += nameLength
            if (index + 2 > body.size) break
            val valueLength = ((body[index].toInt() and 0xFF) shl 8) or (body[index + 1].toInt() and 0xFF)
            index += 2
            if (index + valueLength > body.size) break

            if (valueLength == 4 && (tag == 0x21 || tag == 0x23 || tag == 0x22)) {
                val number = ((body[index].toInt() and 0xFF) shl 24) or
                    ((body[index + 1].toInt() and 0xFF) shl 16) or
                    ((body[index + 2].toInt() and 0xFF) shl 8) or
                    (body[index + 3].toInt() and 0xFF)
                if (name == "job-id") jobId = number
                ints[name] = number
            }
            val value = String(body, index, valueLength, Charsets.UTF_8)
            values.getOrPut(name) { ArrayList() }.add(value)
            index += valueLength
        }
        return Parsed(
            statusCode = status,
            jobId = jobId,
            statusMessage = values["status-message"]?.firstOrNull()?.takeIf { it.isNotBlank() },
            values = values,
            ints = ints,
        )
    }
}
