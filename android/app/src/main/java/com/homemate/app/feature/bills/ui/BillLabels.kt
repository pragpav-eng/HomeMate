package com.homemate.app.feature.bills.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.homemate.app.R
import com.homemate.app.feature.auth.ui.Relation
import com.homemate.app.feature.bills.data.Person

enum class BillType(val code: String, @param:StringRes val label: Int) {
    RENT("rent", R.string.bill_rent),
    ELECTRICITY("electricity", R.string.bill_electricity),
    WATER("water", R.string.bill_water),
    WIFI("wifi", R.string.bill_wifi),
    GAS("gas", R.string.bill_gas),
    MAINTENANCE("maintenance", R.string.bill_maintenance),
    ;

    companion object {
        fun of(code: String) = entries.find { it.code == code } ?: MAINTENANCE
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
