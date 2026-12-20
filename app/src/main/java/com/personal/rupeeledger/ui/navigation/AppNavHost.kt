package com.personal.rupeeledger.ui.navigation

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.personal.rupeeledger.domain.model.DetectedNotification
import com.personal.rupeeledger.domain.model.FinancialBucket
import com.personal.rupeeledger.domain.model.LedgerTransaction
import com.personal.rupeeledger.domain.model.TransactionType
import com.personal.rupeeledger.ui.MainViewModel
import com.personal.rupeeledger.ui.allocation.AllocationRulesScreen
import com.personal.rupeeledger.ui.analytics.AnalyticsScreen
import com.personal.rupeeledger.ui.components.AddEditTransactionDialog
import com.personal.rupeeledger.ui.components.InternalTransferDialog
import com.personal.rupeeledger.ui.components.ReviewDetectedNotificationDialog
import com.personal.rupeeledger.ui.goals.GoalsScreen
import com.personal.rupeeledger.ui.home.HomeScreen
import com.personal.rupeeledger.ui.microearnings.MicroEarningsScreen
import com.personal.rupeeledger.ui.onboarding.OnboardingScreen
import com.personal.rupeeledger.ui.reconciliation.ReconciliationScreen
import com.personal.rupeeledger.ui.settings.SettingsScreen
import com.personal.rupeeledger.ui.transactions.TransactionsScreen
import com.personal.rupeeledger.ui.wallets.WalletDetailScreen
import com.personal.rupeeledger.ui.wallets.WalletsScreen
import kotlinx.coroutines.flow.collectLatest

sealed class Route(val path: String) {
    data object Home : Route("home")
    data object Transactions : Route("transactions")
    data object Analytics : Route("analytics")
    data object Settings : Route("settings")
    data object MicroEarnings : Route("micro_earnings")
    data object Wallets : Route("wallets")
    data object WalletDetail : Route("wallet_detail/{walletId}") {
        fun build(id: Long) = "wallet_detail/$id"
    }
    data object Goals : Route("goals")
    data object Reconciliation : Route("reconciliation")
    data object AllocationRules : Route("allocation_rules")
}

private data class BottomNavTab(val route: Route, val label: String, val icon: ImageVector)

private val bottomTabs = listOf(
    BottomNavTab(Route.Home, "Home", Icons.Outlined.Home),
    BottomNavTab(Route.Transactions, "Transactions", Icons.AutoMirrored.Outlined.ReceiptLong),
    BottomNavTab(Route.Analytics, "Analytics", Icons.Outlined.BarChart),
    BottomNavTab(Route.Settings, "Settings", Icons.Outlined.Settings)
)

@Composable
fun RupeeLedgerRoot(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.messages.collectLatest { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    if (state.isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    Crossfade(targetState = state.prefs.onboardingCompleted, label = "onboarding_transition") { onboarded ->
        if (!onboarded) {
            OnboardingScreen(onComplete = viewModel::completeOnboarding)
        } else {
            val navController = rememberNavController()
            val backStack by navController.currentBackStackEntryAsState()
            val currentRoute = backStack?.destination?.route
            val showBottomBar = bottomTabs.any { it.route.path == currentRoute }

            var txDialogInitialType by remember { mutableStateOf<TransactionType?>(null) }
            var editingTx by remember { mutableStateOf<LedgerTransaction?>(null) }
            var transferDialogPair by remember { mutableStateOf<Pair<FinancialBucket, FinancialBucket>?>(null) }
            var reviewingAlert by remember { mutableStateOf<DetectedNotification?>(null) }

            val primaryAccountId = state.accounts.firstOrNull { it.isPrimary }?.id ?: state.accounts.firstOrNull()?.id

            // Global Add/Edit Transaction Dialog
            if (txDialogInitialType != null || editingTx != null) {
                AddEditTransactionDialog(
                    initialType = txDialogInitialType ?: editingTx?.type ?: TransactionType.EXPENSE,
                    existing = editingTx,
                    accounts = state.accounts,
                    rules = state.rules,
                    snapshot = state.snapshot,
                    mothersLabel = state.prefs.mothersSavingsLabel,
                    mySavingsLabel = state.prefs.mySavingsLabel,
                    onDismiss = { txDialogInitialType = null; editingTx = null },
                    onSave = { tx, isEdit -> viewModel.saveTransaction(tx, isEdit) },
                    onWithdrawAndExpense = { bucket, amt, tx ->
                        viewModel.withdrawFromSavingsAndRecordExpense(bucket, amt, tx)
                    }
                )
            }

            // Global Internal Transfer / Allocation Dialog
            transferDialogPair?.let { (from, to) ->
                InternalTransferDialog(
                    defaultFrom = from,
                    defaultTo = to,
                    snapshot = state.snapshot,
                    accountId = primaryAccountId,
                    mothersLabel = state.prefs.mothersSavingsLabel,
                    mySavingsLabel = state.prefs.mySavingsLabel,
                    onDismiss = { transferDialogPair = null },
                    onConfirmTransfer = viewModel::recordInternalTransfer
                )
            }

            // Global Detected Notification Review Dialog
            reviewingAlert?.let { alert ->
                ReviewDetectedNotificationDialog(
                    detected = alert,
                    accounts = state.accounts,
                    microSources = state.microSources,
                    mothersLabel = state.prefs.mothersSavingsLabel,
                    mySavingsLabel = state.prefs.mySavingsLabel,
                    onDismiss = { reviewingAlert = null },
                    onConfirmBankTx = { accId, type, cat, title, fromB, toB ->
                        viewModel.confirmDetectedBankTx(alert, accId, type, cat, title, fromB, toB)
                    },
                    onConfirmMicro = { srcId, status ->
                        viewModel.confirmDetectedMicroEarning(alert, srcId, status)
                    },
                    onReject = { viewModel.dismissDetected(alert.id) }
                )
            }

            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (showBottomBar) {
                        androidx.compose.foundation.layout.Column {
                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 0.dp
                            ) {
                                bottomTabs.forEach { tab ->
                                    val selected = currentRoute == tab.route.path
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            navController.navigate(tab.route.path) {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.primary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                                        label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = Route.Home.path,
                    enterTransition = { fadeIn(tween(200)) },
                    exitTransition = { fadeOut(tween(180)) },
                    modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
                ) {
                    composable(Route.Home.path) {
                        HomeScreen(
                            state = state,
                            onAddIncome = { txDialogInitialType = TransactionType.INCOME },
                            onAddExpense = { txDialogInitialType = TransactionType.EXPENSE },
                            onOpenTransfer = { from, to -> transferDialogPair = from to to },
                            onOpenMicroEarnings = { navController.navigate(Route.MicroEarnings.path) },
                            onOpenWallets = { navController.navigate(Route.Wallets.path) },
                            onOpenReconciliation = { navController.navigate(Route.Reconciliation.path) },
                            onOpenGoals = { navController.navigate(Route.Goals.path) },
                            onOpenAllTransactions = {
                                navController.navigate(Route.Transactions.path) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onTransactionClick = { tx ->
                                if (tx.type == TransactionType.INCOME || tx.type == TransactionType.EXPENSE) {
                                    editingTx = tx
                                } else {
                                    navController.navigate(Route.Transactions.path)
                                }
                            },
                            onReviewNotification = { reviewingAlert = it }
                        )
                    }

                    composable(Route.Transactions.path) {
                        TransactionsScreen(
                            state = state,
                            onAddTransaction = { txDialogInitialType = TransactionType.EXPENSE },
                            onOpenTransfer = { transferDialogPair = FinancialBucket.UNALLOCATED to FinancialBucket.MY_SAVINGS },
                            onEditTransaction = { editingTx = it },
                            onDeleteTransaction = viewModel::deleteTransaction,
                            onReviewNotification = { reviewingAlert = it }
                        )
                    }

                    composable(Route.Analytics.path) {
                        AnalyticsScreen(state = state)
                    }

                    composable(Route.Settings.path) {
                        SettingsScreen(
                            state = state,
                            onOpenReconciliation = { navController.navigate(Route.Reconciliation.path) },
                            onOpenGoals = { navController.navigate(Route.Goals.path) },
                            onOpenAllocationRules = { navController.navigate(Route.AllocationRules.path) },
                            onOpenMicroEarnings = { navController.navigate(Route.MicroEarnings.path) },
                            onOpenWallets = { navController.navigate(Route.Wallets.path) },
                            onUpdateProfileName = viewModel::updateProfileName,
                            onUpdateTheme = viewModel::updateThemeMode,
                            onUpdateAppLock = viewModel::updateAppLock,
                            onUpdateAutoDetect = viewModel::updateAutoDetect,
                            onUpdateAutoRecordHigh = viewModel::updateAutoRecordHigh,
                            onUpdateDetectUpi = viewModel::updateDetectUpi,
                            onUpdateDetectSms = viewModel::updateDetectSms,
                            onUpdateDetectRewards = viewModel::updateDetectRewards,
                            onUpdateSavingsLabels = viewModel::updateSavingsLabels,
                            onSaveBankAccount = viewModel::saveBankAccount,
                            onExportJson = viewModel::exportJsonBackup,
                            onExportCsv = viewModel::exportCsv,
                            onRestoreJson = viewModel::restoreJsonBackup
                        )
                    }

                    composable(Route.MicroEarnings.path) {
                        MicroEarningsScreen(
                            state = state,
                            onBack = { navController.popBackStack() },
                            onSaveSource = viewModel::saveMicroSource,
                            onDeleteSource = viewModel::deleteMicroSource,
                            onSaveEntry = viewModel::saveMicroEntry,
                            onSaveEntryWithSourceName = viewModel::saveMicroEntryWithSourceName,
                            onDeleteEntry = viewModel::deleteMicroEntry,
                            onMarkReceived = viewModel::markMicroEntryReceived,
                            onRedeemGiftCard = viewModel::redeemMicroEntryAsGiftCard,
                            onWithdrawToBank = viewModel::withdrawPlatformToBank
                        )
                    }

                    composable(Route.Goals.path) {
                        GoalsScreen(
                            state = state,
                            onBack = { navController.popBackStack() },
                            onSaveGoal = viewModel::saveGoal,
                            onDeleteGoal = viewModel::deleteGoal
                        )
                    }

                    composable(Route.Reconciliation.path) {
                        ReconciliationScreen(
                            state = state,
                            onBack = { navController.popBackStack() },
                            onReconcile = viewModel::reconcileAccount
                        )
                    }

                    composable(Route.AllocationRules.path) {
                        AllocationRulesScreen(
                            state = state,
                            onBack = { navController.popBackStack() },
                            onSaveRule = viewModel::saveRule,
                            onDeleteRule = viewModel::deleteRule
                        )
                    }

                    composable(Route.Wallets.path) {
                        WalletsScreen(
                            state = state,
                            onBack = { navController.popBackStack() },
                            onOpenWalletDetail = { id -> navController.navigate(Route.WalletDetail.build(id)) },
                            onAddWallet = viewModel::addWallet,
                            onUpdateWallet = viewModel::updateWallet,
                            onUpdateBalance = viewModel::updateWalletBalance,
                            onDeleteWallet = viewModel::deleteWallet,
                            onTransferToBank = viewModel::transferWalletToBank,
                            onAddGiftCard = viewModel::addGiftCard,
                            onRedeemGiftCard = viewModel::redeemGiftCard,
                            onMarkCardExpired = viewModel::markGiftCardExpired,
                            onDeleteGiftCard = viewModel::deleteGiftCard,
                            onUpdateWalletTx = viewModel::updateWalletTx,
                            onDeleteWalletTx = viewModel::deleteWalletTx
                        )
                    }

                    composable(
                        route = Route.WalletDetail.path,
                        arguments = listOf(navArgument("walletId") { type = NavType.LongType })
                    ) { backStackEntry ->
                        val walletId = backStackEntry.arguments?.getLong("walletId") ?: return@composable
                        val wallet = state.wallets.firstOrNull { it.id == walletId }
                        if (wallet != null) {
                            WalletDetailScreen(
                                wallet = wallet,
                                state = state,
                                onBack = { navController.popBackStack() },
                                onUpdateBalance = { newBal, note -> viewModel.updateWalletBalance(wallet.id, newBal, note) },
                                onEditWallet = { updated -> viewModel.updateWallet(updated, wallet.currentBalancePaise) },
                                onTransferToBank = { amt, bankId, bucket, note ->
                                    viewModel.transferWalletToBank(wallet, amt, bankId, bucket, note)
                                },
                                onDeleteWallet = { viewModel.deleteWallet(wallet) },
                                onDeleteTx = viewModel::deleteWalletTx
                            )
                        }
                    }
                }
            }
        }
    }
}
