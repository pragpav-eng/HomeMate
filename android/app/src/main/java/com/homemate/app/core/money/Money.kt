package com.homemate.app.core.money

/** Money is always whole paise. These turn it into text and back without decimals. */
fun formatRupees(paise: Long): String {
    val rupees = (paise / 100).toString()
    val rest = paise % 100
    // Indian grouping: the last three digits, then pairs (12,34,567).
    val head = rupees.dropLast(3)
    val grouped = if (head.isEmpty()) {
        rupees
    } else {
        head.reversed().chunked(2).joinToString(",").reversed() + "," + rupees.takeLast(3)
    }
    return "₹$grouped" + if (rest == 0L) "" else "." + rest.toString().padStart(2, '0')
}

/** "1,250.5" → 125050. Null when it is not a valid amount above zero. */
fun parseRupees(text: String): Long? {
    val match = Regex("(\\d{1,8})(\\.(\\d{0,2}))?").matchEntire(text.replace(",", "").trim())
        ?: return null
    val paise = match.groupValues[1].toLong() * 100 +
        match.groupValues[3].padEnd(2, '0').toLong()
    return paise.takeIf { it in 1..1_000_000_000L }
}

/** For putting a saved amount back into an input box. */
fun paiseToInput(paise: Long): String =
    if (paise % 100 == 0L) {
        (paise / 100).toString()
    } else {
        "${paise / 100}.${(paise % 100).toString().padStart(2, '0')}"
    }
