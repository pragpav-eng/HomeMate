package com.homemate.app.feature.groceries.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.homemate.app.R
import com.homemate.app.core.designsystem.Tone
import com.homemate.app.core.designsystem.Tones
import com.homemate.app.feature.groceries.data.GroceryItem
import java.math.BigDecimal

enum class Category(val code: String, @param:StringRes val label: Int, val tone: Tone) {
    GRAINS("grains", R.string.cat_grains, Tones.Amber),
    VEGETABLES("vegetables", R.string.cat_vegetables, Tones.Green),
    FRUITS("fruits", R.string.cat_fruits, Tones.Red),
    DAIRY("dairy", R.string.cat_dairy, Tones.Blue),
    OIL_SPICES("oil_spices", R.string.cat_oil_spices, Tones.Amber),
    SNACKS("snacks", R.string.cat_snacks, Tones.Purple),
    BEVERAGES("beverages", R.string.cat_beverages, Tones.Teal),
    CLEANING("cleaning", R.string.cat_cleaning, Tones.Blue),
    PERSONAL_CARE("personal_care", R.string.cat_personal_care, Tones.Purple),
    OTHER("other", R.string.cat_other, Tones.Teal),
    ;

    companion object {
        fun of(code: String) = entries.find { it.code == code } ?: OTHER
    }
}

/** [step] is what one tap of − or + changes, [usual] what is suggested for shopping. */
enum class MeasureUnit(
    val code: String,
    @param:StringRes val label: Int,
    val step: Long,
    val usual: Long,
) {
    KG("kg", R.string.unit_kg, 500, 1_000),
    G("g", R.string.unit_g, 100_000, 500_000),
    LITRE("litre", R.string.unit_litre, 500, 1_000),
    ML("ml", R.string.unit_ml, 100_000, 500_000),
    PIECE("piece", R.string.unit_piece, 1_000, 1_000),
    PACKET("packet", R.string.unit_packet, 1_000, 1_000),
    BOTTLE("bottle", R.string.unit_bottle, 1_000, 1_000),
    BOX("box", R.string.unit_box, 1_000, 1_000),
    DOZEN("dozen", R.string.unit_dozen, 1_000, 1_000),
    ;

    companion object {
        fun of(code: String) = entries.find { it.code == code } ?: PIECE
    }
}

enum class Stock(val code: String, @param:StringRes val label: Int, val tone: Tone) {
    IN("in", R.string.stock_in, Tones.Green),
    LOW("low", R.string.stock_low, Tones.Amber),
    OUT("out", R.string.stock_out, Tones.Red),
    ;

    companion object {
        fun of(code: String) = entries.find { it.code == code } ?: IN
    }
}

enum class SortBy(@param:StringRes val label: Int) {
    NAME(R.string.sort_name),
    NEEDED(R.string.sort_needed),
    NEWEST(R.string.sort_newest),
    CATEGORY(R.string.sort_category),
}

data class GroceryFilter(
    val query: String = "",
    val category: Category? = null,
    val stock: Stock? = null,
    val sort: SortBy = SortBy.NAME,
)

/** The items to show. The server already sends them by name. */
fun List<GroceryItem>.matching(filter: GroceryFilter): List<GroceryItem> {
    val query = filter.query.trim()
    val found = filter { item ->
        (query.isEmpty() || item.name.contains(query, ignoreCase = true) ||
            item.brand.contains(query, ignoreCase = true)) &&
            (filter.category == null || item.category == filter.category.code) &&
            (filter.stock == null || item.status == filter.stock.code)
    }
    return when (filter.sort) {
        SortBy.NAME -> found
        // Finished first, then low.
        SortBy.NEEDED -> found.sortedByDescending { Stock.of(it.status).ordinal }
        SortBy.NEWEST -> found.sortedByDescending { it.addedOn }
        SortBy.CATEGORY -> found.sortedBy { Category.of(it.category).ordinal }
    }
}

/** 1500 → "1.5". */
fun quantityText(thousandths: Long): String =
    BigDecimal.valueOf(thousandths, 3).stripTrailingZeros().toPlainString()

/** "1.5" → 1500. Null when it is not a number with up to 3 decimals. */
fun parseQuantity(text: String): Long? {
    val match = Regex("(\\d{1,5})(\\.(\\d{0,3}))?").matchEntire(text.trim()) ?: return null
    return match.groupValues[1].toLong() * 1_000 + match.groupValues[3].padEnd(3, '0').toLong()
}

@Composable
fun quantityWithUnit(thousandths: Long, unit: String): String =
    quantityText(thousandths) + " " + stringResource(MeasureUnit.of(unit).label)
