package com.mani.envelopex.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.mani.envelopex.R
import com.mani.envelopex.ui.screens.cycle.NewCycleScreen
import com.mani.envelopex.ui.screens.envelopes.EnvelopesScreen
import com.mani.envelopex.ui.screens.home.HomeScreen
import com.mani.envelopex.ui.screens.manual.ManualExpenseScreen
import com.mani.envelopex.ui.screens.pay.PayAmountScreen
import com.mani.envelopex.ui.screens.pay.PayPickerScreen
import com.mani.envelopex.ui.screens.pay.PendingScreen
import com.mani.envelopex.ui.screens.pay.ScannerScreen
import com.mani.envelopex.ui.screens.reports.ReportsScreen
import com.mani.envelopex.ui.screens.settings.SettingsScreen
import com.mani.envelopex.ui.screens.transactions.TransactionsScreen
import com.mani.envelopex.ui.screens.transfers.TransfersScreen

private data class BottomDestination(
    val route: String,
    val label: Int,
    val icon: ImageVector,
)

private val bottomDestinations = listOf(
    BottomDestination(Routes.HOME, R.string.nav_home, Icons.Rounded.Home),
    BottomDestination(Routes.TRANSACTIONS, R.string.nav_transactions, Icons.Rounded.ReceiptLong),
    BottomDestination(Routes.PAY_PICKER, R.string.nav_pay, Icons.Rounded.Payments),
    BottomDestination(Routes.REPORTS, R.string.nav_reports, Icons.Rounded.BarChart),
    BottomDestination(Routes.SETTINGS, R.string.nav_settings, Icons.Rounded.Settings),
)

private val bottomBarRoutes = setOf(
    Routes.HOME,
    Routes.TRANSACTIONS,
    Routes.REPORTS,
    Routes.SETTINGS,
)

@Composable
fun EnvelopeXNavHost() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute in bottomBarRoutes

    fun navigateTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    bottomDestinations.forEach { destination ->
                        val selected = currentRoute == destination.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (destination.route == Routes.PAY_PICKER) {
                                    navController.navigate(Routes.PAY_PICKER)
                                } else {
                                    navigateTab(destination.route)
                                }
                            },
                            icon = {
                                if (destination.route == Routes.PAY_PICKER) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .background(
                                                color = MaterialTheme.colorScheme.primary,
                                                shape = CircleShape,
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = destination.icon,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = destination.icon,
                                        contentDescription = null,
                                    )
                                }
                            },
                            label = {
                                Text(
                                    text = stringResource(destination.label),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    onPayEnvelope = { envelopeId ->
                        navController.navigate(Routes.scanner(envelopeId))
                    },
                    onAddExpense = { navController.navigate(Routes.manual()) },
                    onManageEnvelopes = { navController.navigate(Routes.ENVELOPES) },
                    onNewCycle = { navController.navigate(Routes.NEW_CYCLE) },
                    onViewTransactions = { navigateTab(Routes.TRANSACTIONS) },
                    onPendingReview = { navController.navigate(Routes.PENDING) },
                    onEditExpense = { id -> navController.navigate(Routes.manual(id)) },
                    onViewReport = { navigateTab(Routes.REPORTS) },
                )
            }
            composable(Routes.TRANSACTIONS) {
                TransactionsScreen(
                    onEditExpense = { id -> navController.navigate(Routes.manual(id)) },
                )
            }
            composable(Routes.REPORTS) {
                ReportsScreen()
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onManageEnvelopes = { navController.navigate(Routes.ENVELOPES) },
                    onTransfers = { navController.navigate(Routes.TRANSFERS) },
                    onNewCycle = { navController.navigate(Routes.NEW_CYCLE) },
                )
            }
            composable(Routes.ENVELOPES) {
                EnvelopesScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.TRANSFERS) {
                TransfersScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.NEW_CYCLE) {
                NewCycleScreen(
                    onBack = { navController.popBackStack() },
                    onStarted = { navController.popBackStack(Routes.HOME, false) },
                )
            }
            composable(Routes.PENDING) {
                PendingScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.PAY_PICKER) {
                PayPickerScreen(
                    onEnvelopeSelected = { envelopeId ->
                        navController.navigate(Routes.scanner(envelopeId))
                    },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(
                route = Routes.SCANNER,
                arguments = listOf(navArgument("envelopeId") { type = NavType.StringType }),
            ) { entry ->
                val envelopeId = entry.arguments?.getString("envelopeId").orEmpty()
                if (envelopeId.isBlank()) return@composable
                ScannerScreen(
                    onScanned = { raw ->
                        navController.navigate(Routes.amount(envelopeId, raw))
                    },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(
                route = Routes.AMOUNT,
                arguments = listOf(
                    navArgument("envelopeId") { type = NavType.StringType },
                    navArgument("qr") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) {
                PayAmountScreen(
                    onBack = { navController.popBackStack() },
                    onDone = { navController.popBackStack(Routes.HOME, false) },
                )
            }
            composable(
                route = Routes.MANUAL,
                arguments = listOf(
                    navArgument("expenseId") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) {
                ManualExpenseScreen(
                    onBack = { navController.popBackStack() },
                    onDone = { navController.popBackStack() },
                )
            }
        }
    }
}
