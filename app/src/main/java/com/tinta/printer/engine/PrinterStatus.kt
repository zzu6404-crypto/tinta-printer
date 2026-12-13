package com.tinta.printer.engine

/**
 * Reads status, toner and page count from the printer's LEDM XML pages,
 * with IPP as a fallback for the basic state.
 */
internal object PrinterStatusReader {

    fun read(host: String): PrinterStatus {
        val base = "http://$host"
        val statusXml = fetch("$base/DevMgmt/ProductStatusDyn.xml")
        val ipp = if (statusXml == null) IppClient.getPrinterAttributes(host) else null

        if (statusXml == null && ipp == null) {
            val alive = Engine.ping(host, 80, 900) || Engine.ping(host, 9100, 900)
            return PrinterStatus(reachable = alive, note = if (alive) "Device answers, no status page." else null)
        }

        var state = firstTag(statusXml, "PrinterState")?.lowercase()
        val reasons = allTags(statusXml, "PrinterStateReason") + allTags(statusXml, "StateReason")
        if (state == null && ipp != null) {
            state = when (ipp.ints["printer-state"]) {
                3 -> "idle"
                4 -> "processing"
                5 -> "stopped"
                else -> null
            }
        }
        val ippReasons = ipp?.values?.get("printer-state-reasons").orEmpty()
        val stateReasons = (reasons + ippReasons)
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.equals("none", true) }
            .distinct()

        val consumables = fetch("$base/DevMgmt/ConsumableConfigDyn.xml")
        val usage = fetch("$base/DevMgmt/ProductUsageDyn.xml")
        val config = fetch("$base/DevMgmt/ProductConfigDyn.xml")

        val tonerText = firstTag(consumables, "ConsumableDescription")
            ?: firstTag(consumables, "ConsumableTypeEnum")
            ?: "Toner"
        val toner = firstTag(consumables, "ConsumablePercentageLevelRemaining")?.toIntOrNull()

        val pages = firstTag(usage, "TotalImpressions")?.toIntOrNull()
            ?: firstTag(usage, "TotalPagesPrinted")?.toIntOrNull()

        val name = firstTag(config, "ProductName")
            ?: firstTag(config, "DeviceName")
            ?: firstTag(statusXml, "ProductName")
            ?: ipp?.values?.get("printer-name")?.firstOrNull()

        return PrinterStatus(
            reachable = true,
            state = state,
            stateReasons = stateReasons,
            tonerPercent = toner,
            tonerText = tonerText,
            pageCount = pages,
            displayName = name,
        )
    }

    private fun fetch(url: String): String? {
        val response = Http.get(url, connectMs = 1800, readMs = 2500, maxBytes = 300_000) ?: return null
        if (response.code != 200) return null
        val text = response.text
        return if (text.contains("<", false)) text else null
    }

    private fun firstTag(xml: String?, tag: String): String? {
        if (xml.isNullOrBlank()) return null
        val match = Regex(
            "<(?:[A-Za-z0-9_.-]+:)?$tag(?:\\s[^>]*)?>([\\s\\S]*?)</(?:[A-Za-z0-9_.-]+:)?$tag>",
            RegexOption.IGNORE_CASE,
        ).find(xml) ?: return null
        return match.groupValues.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun allTags(xml: String?, tag: String): List<String> {
        if (xml.isNullOrBlank()) return emptyList()
        return Regex(
            "<(?:[A-Za-z0-9_.-]+:)?$tag(?:\\s[^>]*)?>([\\s\\S]*?)</(?:[A-Za-z0-9_.-]+:)?$tag>",
            RegexOption.IGNORE_CASE,
        ).findAll(xml).mapNotNull { it.groupValues.getOrNull(1)?.trim()?.takeIf { v -> v.isNotEmpty() } }.toList()
    }
}
