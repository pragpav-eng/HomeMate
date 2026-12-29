package com.homemate.app.feature.home.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homemate.app.R
import com.homemate.app.core.date.formatDate
import com.homemate.app.core.designsystem.Tones
import com.homemate.app.core.money.formatRupees
import com.homemate.app.core.ui.AppScreen
import com.homemate.app.core.ui.IconCircle
import com.homemate.app.core.ui.Loadable
import com.homemate.app.core.ui.SectionHeader
import com.homemate.app.core.ui.SoftCard
import com.homemate.app.core.ui.SummaryTile
import com.homemate.app.feature.bills.data.Totals
import com.homemate.app.feature.bills.ui.BillCard
import com.homemate.app.feature.bills.ui.BillFilter
import com.homemate.app.feature.bills.ui.label
import com.homemate.app.feature.bills.ui.personName
import com.homemate.app.feature.family.data.Member
import com.homemate.app.feature.groceries.ui.Stock
import com.homemate.app.feature.home.data.Activity
import com.homemate.app.feature.home.data.GrocerySummary
import java.time.LocalTime

private const val AVATARS_SHOWN = 6

@Composable
fun HomeScreen(
    familyName: String,
    onMembers: () -> Unit,
    onBills: (BillFilter) -> Unit,
    onAddBill: () -> Unit,
    onOpenBill: (String) -> Unit,
    onPayBill: (String) -> Unit,
    onGroceries: (Stock?) -> Unit,
    onShopping: () -> Unit,
    onAddItem: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LifecycleResumeEffect(viewModel) {
        viewModel.load()
        onPauseOrDispose {}
    }

    AppScreen(familyName) {
        Loadable(state, viewModel::load) { (family, summary) ->
            Greeting(family.members, onMembers)
            if (family.requests.isNotEmpty()) {
                Button(
                    onClick = onMembers,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) {
                    Text(
                        pluralStringResource(
                            R.plurals.waiting_to_join,
                            family.requests.size,
                            family.requests.size,
                        ),
                    )
                }
            }

            SectionHeader(
                stringResource(R.string.tab_bills),
                stringResource(R.string.action_all_bills),
            ) { onBills(BillFilter.ALL) }
            BillTotals(summary.bills, onBills)
            Text(
                stringResource(R.string.upcoming_bills),
                style = MaterialTheme.typography.titleSmall,
            )
            if (summary.nextBills.isEmpty()) {
                Text(
                    stringResource(R.string.no_bills_due),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            summary.nextBills.forEach { bill ->
                BillCard(bill, onOpen = { onOpenBill(bill.id) }, onPay = { onPayBill(bill.id) })
            }
            Button(
                onClick = onAddBill,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = null)
                Text(stringResource(R.string.action_add_bill))
            }

            SectionHeader(
                stringResource(R.string.tab_groceries),
                stringResource(R.string.action_inventory),
            ) { onGroceries(null) }
            GroceryTotals(summary.groceries, onGroceries, onShopping, onAddItem)

            SectionHeader(stringResource(R.string.recent_activity))
            RecentActivity(summary.activity)

            if (family.members.size == 1) {
                Text(
                    stringResource(R.string.family_only_you, family.family.name),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Kept short so the household numbers are visible without scrolling. */
@Composable
private fun Greeting(members: List<Member>, onMembers: () -> Unit) {
    val greeting = when (LocalTime.now().hour) {
        in 4..11 -> R.string.good_morning
        in 12..16 -> R.string.good_afternoon
        else -> R.string.good_evening
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(greeting), style = MaterialTheme.typography.bodyMedium)
            members.find { it.you }?.let {
                Text(
                    personName(it.name, it.relation),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Avatars(members, onMembers)
    }
}

/** A circle with the first letter of each person. Opens the members list. */
@Composable
private fun Avatars(members: List<Member>, onClick: () -> Unit) {
    val description = stringResource(R.string.title_members)
    Row(
        modifier = Modifier
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy((-8).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        members.take(AVATARS_SHOWN).forEachIndexed { index, member ->
            val tone = Tones.all[index % Tones.all.size]
            Surface(shape = CircleShape, color = tone.container, modifier = Modifier.size(40.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        personName(member.name, member.relation).take(1).uppercase(),
                        color = tone.content,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        if (members.size > AVATARS_SHOWN) {
            Text("+${members.size - AVATARS_SHOWN}", Modifier.padding(start = 12.dp))
        }
    }
}

/** This month's total, then what is paid, pending and late. Each opens that list. */
@Composable
private fun BillTotals(totals: Totals, onBills: (BillFilter) -> Unit) {
    SoftCard(onClick = { onBills(BillFilter.ALL) }) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconCircle(R.drawable.ic_wallet, Tones.Teal)
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.bills_this_month),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    formatRupees(totals.monthTotalPaise),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            Icon(painterResource(R.drawable.ic_chevron), contentDescription = null)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val tile = Modifier.weight(1f)
        SummaryTile(
            R.drawable.ic_check,
            Tones.Green,
            formatRupees(totals.paidThisMonthPaise),
            stringResource(R.string.summary_paid),
            tile,
        ) { onBills(BillFilter.PAID) }
        SummaryTile(
            R.drawable.ic_clock,
            Tones.Amber,
            formatRupees(totals.pendingPaise),
            stringResource(R.string.summary_pending),
            tile,
        ) { onBills(BillFilter.PENDING) }
        SummaryTile(
            R.drawable.ic_calendar,
            Tones.Red,
            formatRupees(totals.overduePaise),
            stringResource(R.string.summary_overdue),
            tile,
        ) { onBills(BillFilter.OVERDUE) }
    }
}

/** Counted from the family's own items. Each number opens what it counts. */
@Composable
private fun GroceryTotals(
    groceries: GrocerySummary,
    onInventory: (Stock?) -> Unit,
    onShopping: () -> Unit,
    onAdd: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val tile = Modifier.weight(1f)
        SummaryTile(
            R.drawable.ic_basket,
            Tones.Teal,
            groceries.total.toString(),
            stringResource(R.string.count_items),
            tile,
        ) { onInventory(null) }
        SummaryTile(
            R.drawable.ic_clock,
            Tones.Amber,
            groceries.low.toString(),
            stringResource(R.string.count_low),
            tile,
        ) { onInventory(Stock.LOW) }
        SummaryTile(
            R.drawable.ic_basket,
            Tones.Red,
            groceries.out.toString(),
            stringResource(R.string.count_out),
            tile,
        ) { onInventory(Stock.OUT) }
    }
    SoftCard(onClick = onShopping) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconCircle(R.drawable.ic_notes, Tones.Purple)
            Text(
                stringResource(R.string.button_shopping_list, groceries.shopping),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
            )
            Icon(painterResource(R.drawable.ic_chevron), contentDescription = null)
        }
    }
    if (groceries.recent.isNotEmpty()) {
        SoftCard {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(R.string.recent_groceries),
                    style = MaterialTheme.typography.titleSmall,
                )
                groceries.recent.forEach { entry ->
                    val who = entry.person.label()
                    val text = if (entry.kind == "bought") {
                        stringResource(R.string.recent_bought, entry.name, who)
                    } else {
                        stringResource(R.string.recent_added, entry.name, who)
                    }
                    Text(text)
                }
            }
        }
    }
    Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Icon(painterResource(R.drawable.ic_add), contentDescription = null)
        Text(stringResource(R.string.action_add_item))
    }
}

@Composable
private fun RecentActivity(entries: List<Activity>) {
    if (entries.isEmpty()) {
        Text(
            stringResource(R.string.no_activity),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    SoftCard {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            entries.forEach { entry ->
                val text = entry.sentence() ?: return@forEach
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val aboutBill = entry.action.startsWith("bill.")
                    val aboutGrocery = entry.action.startsWith("grocery.")
                    IconCircle(
                        when {
                            aboutBill -> R.drawable.ic_bills
                            aboutGrocery -> R.drawable.ic_basket
                            else -> R.drawable.ic_person
                        },
                        if (aboutBill || aboutGrocery) Tones.Teal else Tones.Purple,
                        size = 36.dp,
                    )
                    Column {
                        Text(text)
                        Text(
                            formatDate(entry.date),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** Null for something this version of the app does not know about. */
@Composable
private fun Activity.sentence(): String? {
    val who = actor.label()
    return when (action) {
        "family.created" -> stringResource(R.string.did_create_family, who)
        "member.joined" -> stringResource(R.string.did_join, who)
        "member.made_admin" -> stringResource(R.string.did_make_admin, who, target.label())
        "member.made_member" -> stringResource(R.string.did_make_member, who, target.label())
        "member.removed" -> stringResource(R.string.did_remove, who, target.label())
        "grocery.added" -> stringResource(R.string.did_add_item, who, name)
        "grocery.changed" -> stringResource(R.string.did_change_item, who, name)
        "grocery.deleted" -> stringResource(R.string.did_delete_item, who, name)
        "grocery.bought" -> stringResource(R.string.did_buy_item, who, name)
        "bill.added" -> stringResource(R.string.did_add_bill, who, name)
        "bill.changed" -> stringResource(R.string.did_change_bill, who, name)
        "bill.deleted" -> stringResource(R.string.did_delete_bill, who, name)
        "bill.paid" -> stringResource(R.string.did_pay_bill, who, name)
        "bill.payment_undone" -> stringResource(R.string.did_undo_bill, who, name)
        else -> null
    }
}
