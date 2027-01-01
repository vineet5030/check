package com.workpaylog.app.domain

import java.math.BigDecimal
import java.net.URLEncoder

/** Payment links in the format every UPI app reads from a QR code. UPI pays in rupees only. */
object Upi {
    private val ID = Regex("""[A-Za-z0-9._-]{2,64}@[A-Za-z][A-Za-z0-9]{1,63}""")

    fun isValid(id: String): Boolean = ID.matches(id)

    /** [amountMinor] is in paise. Leave it out to let the payer type the amount. */
    fun link(id: String, name: String, amountMinor: Long?): String = buildString {
        append("upi://pay?pa=").append(id).append("&pn=").append(encode(name.ifBlank { id }))
        if (amountMinor != null && amountMinor > 0) append("&am=").append(BigDecimal.valueOf(amountMinor, 2).toPlainString())
        append("&cu=INR")
    }

    private fun encode(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
}
