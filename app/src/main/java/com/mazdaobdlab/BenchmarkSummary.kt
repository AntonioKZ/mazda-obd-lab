package com.mazdaobdlab

data class BenchmarkSummary(
    val attempts: Long = 0,
    val noData: Long = 0,
    val errors: Long = 0,
    val totalMs: Double = 0.0
) {
    val meanMs: Double? get() = if (attempts == 0L) null else totalMs / attempts
    fun add(ms: Long, raw: String?, error: String?): BenchmarkSummary {
        require(ms >= 0)
        val lines = raw.orEmpty().uppercase(java.util.Locale.ROOT).split('\r', '\n', '>').map { it.trim() }
        val failed = error != null || raw.isNullOrBlank() || lines.any {
            it in setOf("CAN ERROR", "BUS ERROR", "BUS BUSY", "DATA ERROR", "<DATA ERROR", "STOPPED", "BUFFER FULL", "UNABLE TO CONNECT", "?", "<RX ERROR") || it.endsWith(" <DATA ERROR") || it.endsWith(" <RX ERROR")
        }
        return copy(attempts = attempts + 1,
            noData = noData + if ("NO DATA" in lines) 1 else 0,
            errors = errors + if (failed) 1 else 0,
            totalMs = totalMs + ms)
    }
}
