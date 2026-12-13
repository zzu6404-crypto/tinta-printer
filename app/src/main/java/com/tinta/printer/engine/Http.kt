package com.tinta.printer.engine

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

/**
 * Minimal HTTP helper used by all engine parts.
 *
 * It uses [HttpURLConnection] so that chunked transfer encoding and
 * "100 Continue" responses are handled by the platform. Bodies are capped
 * so a misbehaving device cannot exhaust the phone's memory.
 */
internal object Http {

    data class Response(
        val code: Int,
        val body: ByteArray,
        val headers: Map<String, List<String>>,
    ) {
        fun header(name: String): String? =
            headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }
                ?.value?.firstOrNull()

        val text: String get() = body.toString(Charsets.UTF_8)
    }

    fun get(
        url: String,
        connectMs: Int = 2000,
        readMs: Int = 3000,
        maxBytes: Int = 2_000_000,
    ): Response? = request("GET", url, null, null, connectMs, readMs, maxBytes)

    fun post(
        url: String,
        contentType: String,
        body: ByteArray,
        connectMs: Int = 2500,
        readMs: Int = 8000,
        maxBytes: Int = 2_000_000,
    ): Response? = request("POST", url, contentType, body, connectMs, readMs, maxBytes)

    private fun request(
        method: String,
        url: String,
        contentType: String?,
        body: ByteArray?,
        connectMs: Int,
        readMs: Int,
        maxBytes: Int,
    ): Response? {
        var connection: HttpURLConnection? = null
        return try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = connectMs
                readTimeout = readMs
                instanceFollowRedirects = false
                useCaches = false
                setRequestProperty("User-Agent", "Tinta/1.0")
                setRequestProperty("Connection", "close")
                setRequestProperty("Accept", "*/*")
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", contentType ?: "application/octet-stream")
                    setFixedLengthStreamingMode(body.size)
                }
            }
            connection = conn
            if (body != null) {
                conn.outputStream.use { it.write(body) }
            }
            val code = conn.responseCode
            val input = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = input?.use { readLimited(it, maxBytes) } ?: ByteArray(0)
            val bytes = if (conn.contentEncoding?.contains("gzip", ignoreCase = true) == true) {
                try {
                    GZIPInputStream(raw.inputStream()).use { readLimited(it, maxBytes) }
                } catch (_: Throwable) {
                    raw
                }
            } else {
                raw
            }
            val headers = HashMap<String, List<String>>()
            conn.headerFields.forEach { (key, value) ->
                if (key != null) headers[key] = value
            }
            Response(code, bytes, headers)
        } catch (_: Throwable) {
            null
        } finally {
            try {
                connection?.disconnect()
            } catch (_: Throwable) {
                // ignore
            }
        }
    }

    private fun readLimited(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            val allowed = minOf(read, maxBytes - total)
            if (allowed > 0) out.write(buffer, 0, allowed)
            total += read
            if (total >= maxBytes) break
        }
        return out.toByteArray()
    }
}
