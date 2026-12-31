package com.dailyledger.core

/** Money is always a Long count of minor units (paisa, cents). Float and Double are never used. */
object Money {
    private const val BANGLA_ZERO = '০'
    private val AMOUNT = Regex("""\d{1,13}(\.\d{0,2})?""")

    /** Parses user input such as "1,250.50" or "৫০০". Returns null for anything that is not a valid amount. */
    fun parse(text: String): Long? {
        val clean = text.trim().replace(",", "")
            .map { if (it in '০'..'৯') '0' + (it - BANGLA_ZERO) else it }
            .joinToString("")
        if (!AMOUNT.matches(clean)) return null
        val whole = clean.substringBefore('.').toLong()
        val fraction = clean.substringAfter('.', "").padEnd(2, '0').toLong()
        return whole * 100 + fraction
    }

    /** [southAsian] groups as 12,34,567 instead of 1,234,567. */
    fun format(minor: Long, symbol: String, southAsian: Boolean, banglaDigits: Boolean): String {
        val absolute = Math.abs(minor)
        val whole = (absolute / 100).toString()
        val fraction = (absolute % 100).toString().padStart(2, '0')
        val head = whole.dropLast(3)
        val tail = whole.takeLast(3)
        val grouped = if (head.isEmpty()) tail else
            head.reversed().chunked(if (southAsian) 2 else 3).joinToString(",").reversed() + "," + tail
        val text = (if (minor < 0) "-" else "") + symbol + grouped + "." + fraction
        return if (banglaDigits) toBanglaDigits(text) else text
    }

    fun toBanglaDigits(text: String): String =
        text.map { if (it in '0'..'9') BANGLA_ZERO + (it - '0') else it }.joinToString("")
}
