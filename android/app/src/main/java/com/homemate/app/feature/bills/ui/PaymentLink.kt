package com.homemate.app.feature.bills.ui

import com.homemate.app.core.money.paiseToInput
import java.net.URLEncoder

/**
 * The address to open for paying: a UPI request for a UPI ID, or the saved
 * https link. Null for anything else, so no other kind of link is ever opened.
 */
fun paymentAddress(payTo: String, billName: String, amountPaise: Long): String? {
    if (payTo.startsWith("https://")) return payTo
    if (!Regex("[\\w.-]{2,}@[a-zA-Z]{2,}").matches(payTo)) return null
    val name = URLEncoder.encode(billName, "UTF-8").replace("+", "%20")
    return "upi://pay?pa=$payTo&pn=$name&am=${paiseToInput(amountPaise)}&cu=INR"
}
