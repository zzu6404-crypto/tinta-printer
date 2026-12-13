package com.tinta.printer.engine

/**
 * Best-effort AirScan (eSCL) scan client. The M125nw supports AirPrint for
 * printing only, so this usually returns null. Callers must handle that.
 */
internal object ScanClient {

    fun scan(host: String, dpi: Int, color: Boolean): ByteArray? {
        val base = "http://$host"
        val status = Http.get("$base/eSCL/ScannerStatus", 1800, 2500, 200_000) ?: return null
        if (status.code != 200 || !status.text.contains("Scanner", ignoreCase = true)) return null

        val colorMode = if (color) "RGB24" else "Grayscale8"
        val body = """
            <?xml version="1.0" encoding="UTF-8"?>
            <scan:ScanSettings xmlns:scan="http://schemas.hp.com/imaging/escl/2011/05/03"
                xmlns:pwg="http://www.pwg.org/schemas/2010/12/sm">
              <pwg:Version>2.0</pwg:Version>
              <pwg:InputSource>Platen</pwg:InputSource>
              <scan:ColorMode>$colorMode</scan:ColorMode>
              <scan:XResolution>$dpi</scan:XResolution>
              <scan:YResolution>$dpi</scan:YResolution>
              <pwg:DocumentFormat>image/jpeg</pwg:DocumentFormat>
              <scan:DocumentFormatExt>image/jpeg</scan:DocumentFormatExt>
              <scan:CompressionFactor>30</scan:CompressionFactor>
            </scan:ScanSettings>
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val created = Http.post("$base/eSCL/ScanJobs", "text/xml", body, 2000, 8000, 200_000) ?: return null
        if (created.code !in 200..299) return null
        val location = created.header("Location") ?: return null
        val jobUrl = when {
            location.startsWith("http://") || location.startsWith("https://") -> location
            location.startsWith("/") -> "$base$location"
            else -> "$base/$location"
        }

        val document = Http.get("$jobUrl/NextDocument", 2500, 20_000, 25_000_000) ?: return null
        if (document.code !in 200..299) return null
        val bytes = document.body
        if (bytes.size < 4) return null
        val jpeg = bytes.size >= 2 &&
            (bytes[0].toInt() and 0xFF) == 0xFF &&
            (bytes[1].toInt() and 0xFF) == 0xD8
        return if (jpeg) bytes else null
    }
}
