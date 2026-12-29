package com.homemate.app.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.homemate.app.R
import com.homemate.app.feature.auth.ui.LogOutProblem
import com.homemate.app.feature.notifications.AskForNotifications
import com.homemate.app.feature.bills.ui.BillDetailScreen
import com.homemate.app.feature.bills.ui.BillFormScreen
import com.homemate.app.feature.bills.ui.BillsScreen
import com.homemate.app.feature.bills.ui.PayBillScreen
import com.homemate.app.feature.groceries.ui.GroceriesScreen
import com.homemate.app.feature.groceries.ui.GroceryDetailScreen
import com.homemate.app.feature.groceries.ui.GroceryFormScreen
import com.homemate.app.feature.groceries.ui.PurchaseHistoryScreen
import com.homemate.app.feature.groceries.ui.ShoppingScreen
import com.homemate.app.feature.home.ui.HomeScreen
import com.homemate.app.feature.family.ui.MembersScreen
import kotlinx.serialization.Serializable

@Serializable
data object Home

@Serializable
data class Groceries(val stock: String? = null)

/** Without an id, the form adds a new item. */
@Serializable
data class GroceryEdit(val id: String? = null, val toList: Boolean = false)

@Serializable
data class GroceryView(val id: String)

@Serializable
data object GroceryShopping

@Serializable
data object GroceryHistory

@Serializable
data object More

@Serializable
data object Members

@Serializable
data class Bills(val filter: String? = null)

/** Without an id, the form adds a new bill. */
@Serializable
data class BillEdit(val id: String? = null)

@Serializable
data class BillView(val id: String)

@Serializable
data class BillPay(val id: String)

/** A tab is added when its feature works. */
private enum class Tab(
    val route: Any,
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
) {
    HOME(Home, R.string.tab_home, R.drawable.ic_home),
    BILLS(Bills(), R.string.tab_bills, R.drawable.ic_bills),
    GROCERIES(Groceries(), R.string.tab_groceries, R.drawable.ic_basket),
    MORE(More, R.string.tab_more, R.drawable.ic_more),
}

/** Everything behind sign-in, with the bottom bar. */
@Composable
fun MainScreen(
    familyName: String,
    onLogOut: () -> Unit,
    logOutProblem: LogOutProblem?,
    onProblemShown: () -> Unit,
) {
    AskForNotifications()
    val navController = rememberNavController()

    Scaffold(
        bottomBar = { BottomBar(navController) },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Home,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            val members = { navController.navigate(Members) { launchSingleTop = true } }
            val back: () -> Unit = { navController.popBackStack() }
            val addBill: () -> Unit =
                { navController.navigate(BillEdit()) { launchSingleTop = true } }
            val openBill: (String) -> Unit =
                { navController.navigate(BillView(it)) { launchSingleTop = true } }
            val payBill: (String) -> Unit =
                { navController.navigate(BillPay(it)) { launchSingleTop = true } }
            val shopping: () -> Unit =
                { navController.navigate(GroceryShopping) { launchSingleTop = true } }
            val addItem: () -> Unit =
                { navController.navigate(GroceryEdit()) { launchSingleTop = true } }
            composable<Bills> {
                BillsScreen(onAdd = addBill, onOpen = openBill, onPay = payBill)
            }
            composable<BillView> {
                BillDetailScreen(
                    onBack = back,
                    onPay = payBill,
                    onEdit = { navController.navigate(BillEdit(it)) { launchSingleTop = true } },
                )
            }
            composable<BillEdit> { BillFormScreen(onBack = back) }
            composable<BillPay> { PayBillScreen(onBack = back) }
            composable<Home> {
                HomeScreen(
                    familyName,
                    onMembers = members,
                    onBills = { navController.openTab(Bills(it.name)) },
                    onAddBill = addBill,
                    onOpenBill = openBill,
                    onPayBill = payBill,
                    onGroceries = { navController.openTab(Groceries(it?.code)) },
                    onShopping = shopping,
                    onAddItem = addItem,
                )
            }
            composable<Groceries> {
                GroceriesScreen(
                    onAdd = addItem,
                    onOpen = { navController.navigate(GroceryView(it)) { launchSingleTop = true } },
                    onShopping = shopping,
                    onHistory = {
                        navController.navigate(GroceryHistory) { launchSingleTop = true }
                    },
                )
            }
            composable<GroceryView> {
                GroceryDetailScreen(
                    onBack = back,
                    onEdit = { navController.navigate(GroceryEdit(it)) { launchSingleTop = true } },
                    onShopping = shopping,
                )
            }
            composable<GroceryEdit> { GroceryFormScreen(onBack = back) }
            composable<GroceryShopping> {
                ShoppingScreen(
                    onBack = back,
                    onAddNew = {
                        navController.navigate(GroceryEdit(toList = true)) { launchSingleTop = true }
                    },
                )
            }
            composable<GroceryHistory> { PurchaseHistoryScreen(onBack = back) }
            composable<More> { MoreScreen(
                    onMembers = members,
                    onLogOut = onLogOut,
                    logOutProblem = logOutProblem,
                    onProblemShown = onProblemShown,
                ) }
            composable<Members> { MembersScreen(onBack = back) }
        }
    }
}

@Composable
private fun BottomBar(navController: NavHostController) {
    val entry by navController.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    // Members opens from Home or More; keep the tab it came from lit.
    val selected = when {
        // Every bill screen has "Bill" in its route name.
        route?.substringAfterLast('.')?.startsWith("Bill") == true -> Tab.BILLS
        route == Home::class.qualifiedName -> Tab.HOME
        // Every grocery screen has "Grocer" in its route name.
        route?.substringAfterLast('.')?.startsWith("Grocer") == true -> Tab.GROCERIES
        route == More::class.qualifiedName -> Tab.MORE
        else -> Tab.entries.find {
            it.route::class.qualifiedName == navController.previousBackStackEntry?.destination?.route
        }
    }

    NavigationBar {
        Tab.entries.forEach { tab ->
            NavigationBarItem(
                selected = tab == selected,
                onClick = { navController.openTab(tab.route) },
                icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                label = { Text(stringResource(tab.label)) },
            )
        }
    }
}

private fun NavHostController.openTab(route: Any) = navigate(route) {
    popUpTo(graph.findStartDestination().id)
    launchSingleTop = true
}
