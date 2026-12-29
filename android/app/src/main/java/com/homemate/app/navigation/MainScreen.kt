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
import com.homemate.app.feature.bills.ui.BillDetailScreen
import com.homemate.app.feature.bills.ui.BillFormScreen
import com.homemate.app.feature.bills.ui.BillsScreen
import com.homemate.app.feature.bills.ui.PayBillScreen
import com.homemate.app.feature.family.ui.HomeScreen
import com.homemate.app.feature.family.ui.MembersScreen
import kotlinx.serialization.Serializable

@Serializable
data object Home

@Serializable
data object More

@Serializable
data object Members

@Serializable
data object Bills

/** Without an id, the form adds a new bill. */
@Serializable
data class BillEdit(val id: String? = null)

@Serializable
data class BillView(val id: String)

@Serializable
data class BillPay(val id: String)

/** Tabs appear here as their features are built. */
private enum class Tab(
    val route: Any,
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
) {
    HOME(Home, R.string.tab_home, R.drawable.ic_home),
    BILLS(Bills, R.string.tab_bills, R.drawable.ic_bills),
    MORE(More, R.string.tab_more, R.drawable.ic_more),
}

/** Everything behind sign-in, with the bottom bar. */
@Composable
fun MainScreen(familyName: String, onLogOut: () -> Unit) {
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
            composable<Bills> {
                BillsScreen(
                    onAdd = { navController.navigate(BillEdit()) { launchSingleTop = true } },
                    onOpen = { navController.navigate(BillView(it)) { launchSingleTop = true } },
                )
            }
            composable<BillView> {
                BillDetailScreen(
                    onBack = back,
                    onPay = { navController.navigate(BillPay(it)) { launchSingleTop = true } },
                    onEdit = { navController.navigate(BillEdit(it)) { launchSingleTop = true } },
                )
            }
            composable<BillEdit> { BillFormScreen(onBack = back) }
            composable<BillPay> { PayBillScreen(onBack = back) }
            composable<Home> { HomeScreen(familyName, onMembers = members) }
            composable<More> { MoreScreen(onMembers = members, onLogOut = onLogOut) }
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
        route == More::class.qualifiedName -> Tab.MORE
        else -> Tab.entries.find {
            it.route::class.qualifiedName == navController.previousBackStackEntry?.destination?.route
        }
    }

    NavigationBar {
        Tab.entries.forEach { tab ->
            NavigationBarItem(
                selected = tab == selected,
                onClick = {
                    navController.navigate(tab.route) {
                        popUpTo(navController.graph.findStartDestination().id)
                        launchSingleTop = true
                    }
                },
                icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                label = { Text(stringResource(tab.label)) },
            )
        }
    }
}
