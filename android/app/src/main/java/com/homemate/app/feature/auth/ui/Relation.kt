package com.homemate.app.feature.auth.ui

import androidx.annotation.StringRes
import com.homemate.app.R

/** [code] is what the server stores. */
enum class Relation(val code: String, @param:StringRes val label: Int) {
    DAD("dad", R.string.relation_dad),
    MAMMA("mamma", R.string.relation_mamma),
    SON("son", R.string.relation_son),
    DAUGHTER("daughter", R.string.relation_daughter),
    GRANDPA("grandpa", R.string.relation_grandpa),
    GRANDMA("grandma", R.string.relation_grandma),
    OTHER("other", R.string.relation_other),
}
