package com.homemate.app.feature.bills.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.homemate.app.R
import com.homemate.app.core.designsystem.Tone
import com.homemate.app.core.designsystem.Tones
import com.homemate.app.feature.auth.ui.Relation
import com.homemate.app.feature.bills.data.Person

enum class BillType(
    val code: String,
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
    val tone: Tone,
) {
    RENT("rent", R.string.bill_rent, R.drawable.ic_home, Tones.Purple),
    ELECTRICITY("electricity", R.string.bill_electricity, R.drawable.ic_bolt, Tones.Amber),
    WATER("water", R.string.bill_water, R.drawable.ic_water, Tones.Blue),
    WIFI("wifi", R.string.bill_wifi, R.drawable.ic_wifi, Tones.Blue),
    GAS("gas", R.string.bill_gas, R.drawable.ic_flame, Tones.Red),
    MAINTENANCE("maintenance", R.string.bill_maintenance, R.drawable.ic_wrench, Tones.Teal),
    OTHER("other", R.string.bill_other, R.drawable.ic_bills, Tones.Green),
    ;

    companion object {
        fun of(code: String) = entries.find { it.code == code } ?: OTHER
    }
}

enum class Frequency(val code: String, @param:StringRes val label: Int) {
    WEEKLY("weekly", R.string.repeat_weekly),
    MONTHLY("monthly", R.string.repeat_monthly),
    YEARLY("yearly", R.string.repeat_yearly),
    CUSTOM("custom", R.string.repeat_custom),
    ;

    companion object {
        /** Null for a one-time bill. */
        fun of(code: String) = entries.find { it.code == code }
    }
}

enum class PaymentMethod(val code: String, @param:StringRes val label: Int) {
    UPI("upi", R.string.method_upi),
    CASH("cash", R.string.method_cash),
    BANK("bank", R.string.method_bank),
    ;

    companion object {
        fun of(code: String) = entries.find { it.code == code } ?: CASH
    }
}

/** A person's name, or who they are in the family when they gave no name. */
@Composable
fun personName(name: String, relation: String): String = name.ifEmpty {
    stringResource((Relation.entries.find { it.code == relation } ?: Relation.OTHER).label)
}

@Composable
fun Person?.label(): String {
    if (this == null) return stringResource(R.string.former_member)
    val shown = personName(name, relation)
    return if (left) stringResource(R.string.member_left, shown) else shown
}
