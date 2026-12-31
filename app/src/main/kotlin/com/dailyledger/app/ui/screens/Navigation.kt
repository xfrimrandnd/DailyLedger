package com.dailyledger.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dailyledger.app.R
import com.dailyledger.app.ui.MainViewModel
import com.dailyledger.core.AccountKind
import com.dailyledger.core.AccountRef
import com.dailyledger.core.TransactionType

private val TABS = listOf(
    Triple("dashboard", R.string.nav_dashboard, Icons.Outlined.Dashboard),
    Triple("transactions", R.string.nav_transactions, Icons.Outlined.SwapHoriz),
    Triple("accounts", R.string.nav_accounts, Icons.Outlined.AccountBalance),
    Triple("budget", R.string.nav_budget, Icons.Outlined.PieChart),
    Triple("more", R.string.nav_more, Icons.Outlined.MoreHoriz),
)

private val MORE = listOf(
    "reports" to R.string.reports, "cards" to R.string.credit_cards, "borrowed" to R.string.borrowed,
    "lent" to R.string.lent, "calendar" to R.string.calendar, "backup" to R.string.backup_restore,
    "settings" to R.string.nav_settings,
)

private val QUICK = listOf(
    TransactionType.INCOME, TransactionType.EXPENSE, TransactionType.TRANSFER, TransactionType.BORROW,
    TransactionType.LOAN_REPAYMENT, TransactionType.LEND, TransactionType.LENDING_REPAYMENT, TransactionType.CARD_PAYMENT,
)

@Composable
fun LedgerNavigation(viewModel: MainViewModel) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val data by viewModel.data.collectAsStateWithLifecycle()
    val route = backStack?.destination?.route.orEmpty()
    var quick by remember { mutableStateOf(false) }
    val editing = route.startsWith("entry")

    fun entry(type: TransactionType, id: Long = 0, ref: Long = 0) = nav.navigate("entry/${type.name}/$id/$ref")
    fun open(id: Long) = nav.navigate("detail/$id")
    fun history(account: AccountRef) = nav.navigate("history/${account.kind.name}/${account.id}")
    val back: () -> Unit = { nav.popBackStack() }

    Scaffold(
        bottomBar = {
            if (!editing) {
                NavigationBar {
                    TABS.forEach { (tab, label, icon) ->
                        NavigationBarItem(
                            selected = route == tab,
                            onClick = {
                                nav.navigate(tab) {
                                    popUpTo("dashboard")
                                    launchSingleTop = true
                                }
                            },
                            icon = { Icon(icon, null) },
                            label = { Text(stringResource(label), maxLines = 1) },
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (!editing) {
                Box {
                    FloatingActionButton({ quick = true }) { Icon(Icons.Outlined.Add, stringResource(R.string.add)) }
                    DropdownMenu(quick, { quick = false }) {
                        QUICK.forEach { type ->
                            DropdownMenuItem({ Text(stringResource(typeLabel(type))) }, { quick = false; entry(type) })
                        }
                    }
                }
            }
        },
    ) { padding ->
        if (!data.loaded) return@Scaffold
        NavHost(nav, "dashboard", Modifier.padding(padding).consumeWindowInsets(padding)) {
            composable("dashboard") { DashboardScreen(data, ::open) }
            composable("transactions") { TransactionsScreen(data, null, ::open) }
            composable("accounts") { AccountsScreen(viewModel, data, ::history) }
            composable("budget") { BudgetScreen(viewModel, data) }
            composable("more") {
                Page(R.string.nav_more) {
                    MORE.forEach { (target, label) ->
                        item {
                            OutlinedButton({ nav.navigate(target) }, Modifier.fillMaxWidth().height(52.dp)) {
                                Text(stringResource(label))
                            }
                        }
                    }
                }
            }
            composable("reports") { ReportsScreen(viewModel, data) }
            composable("cards") {
                CardsScreen(viewModel, data, { entry(TransactionType.CARD_PAYMENT, ref = it) }, ::history)
            }
            composable("borrowed") {
                PartiesScreen(data, true, { entry(TransactionType.LOAN_REPAYMENT, ref = it) }, ::open) { entry(TransactionType.BORROW) }
            }
            composable("lent") {
                PartiesScreen(data, false, { entry(TransactionType.LENDING_REPAYMENT, ref = it) }, ::open) { entry(TransactionType.LEND) }
            }
            composable("calendar") { CalendarScreen(data, ::open) }
            composable("backup") { BackupScreen(viewModel, data) }
            composable("settings") {
                SettingsScreen(viewModel, data, { nav.navigate("accounts") }, { nav.navigate("backup") }, { nav.navigate("reports") })
            }
            composable("history/{kind}/{id}") {
                val kind = AccountKind.valueOf(it.arguments?.getString("kind").orEmpty())
                TransactionsScreen(data, AccountRef(kind, it.arguments?.getString("id")!!.toLong()), ::open)
            }
            composable("detail/{id}") {
                val id = it.arguments?.getString("id")!!.toLong()
                DetailScreen(viewModel, data, id, { type -> entry(type, id) }, back)
            }
            composable("entry/{type}/{id}/{ref}") {
                val args = it.arguments!!
                EntryScreen(
                    viewModel, data, TransactionType.valueOf(args.getString("type")!!),
                    args.getString("id")!!.toLong(), args.getString("ref")!!.toLong(), back,
                )
            }
        }
    }

    val message by viewModel.message.collectAsStateWithLifecycle()
    message?.let {
        AlertDialog(
            onDismissRequest = viewModel::dismissMessage,
            text = { Text(stringResource(it)) },
            confirmButton = { TextButton(viewModel::dismissMessage) { Text(stringResource(R.string.ok)) } },
        )
    }
}
