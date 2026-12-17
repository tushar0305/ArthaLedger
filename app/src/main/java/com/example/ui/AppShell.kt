package com.example.ui

import android.content.IntentFilter
import android.provider.Telephony
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CreditScore
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.SpaceDashboard
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CreditScore
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.SpaceDashboard
import androidx.core.content.ContextCompat
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.BorrowerProfile
import com.example.data.model.BriefingActionTarget
import com.example.data.model.LendingValuation
import com.example.data.sms.FinancialSmsReceiver
import com.example.data.sms.SmsInboxReader
import com.example.ui.components.PinLockOverlay
import com.example.ui.navigation.ArthaBottomNavigationBar
import com.example.ui.navigation.ArthaNavigationRail
import com.example.ui.navigation.ArthaSidebarContent
import com.example.ui.navigation.rememberNavigationChromeState
import com.example.ui.screens.AccountTransferSheet
import com.example.ui.screens.AccountsAssetsScreen
import com.example.ui.screens.ActivityScreen
import com.example.ui.screens.AddAccountSheet
import com.example.ui.screens.AddIncomeExpenseSheet
import com.example.ui.screens.AddLendingSheet
import com.example.ui.screens.AddLoanSheet
import com.example.ui.screens.AllocateCapitalSheet
import com.example.ui.screens.BorrowerDetailScreen
import com.example.ui.screens.CalendarRemindersScreen
import com.example.ui.screens.CapitalFlowScreen
import com.example.ui.screens.DocumentsScreen
import com.example.ui.screens.GlobalSearchDialog
import com.example.ui.screens.IncomeExpenseScreen
import com.example.ui.screens.IntelligenceScreen
import com.example.ui.screens.LendingScreen
import com.example.ui.screens.LoanDetailScreen
import com.example.ui.screens.LoansScreen
import com.example.ui.screens.ObligationsScreen
import com.example.ui.screens.OverviewScreen
import com.example.ui.screens.PlanningScreen
import com.example.ui.screens.QuickActionType
import com.example.ui.screens.RecordRepaymentSheet
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SmsReviewCenterScreen
import com.example.ui.screens.TransactionsScreen
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.viewmodel.FinanceViewModel
import kotlinx.coroutines.launch

enum class NavGroup(val label: String) {
    WORKSPACE("EVERYDAY"),
    MONEY_CREDIT("MONEY & LOANS"),
    PLANNING_RECORDS("PLAN & RECORDS"),
    SYSTEM("SETTINGS")
}

enum class AppSection(
    val title: String,
    val shortLabel: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val inBottomBar: Boolean,
    val group: NavGroup
) {
    OVERVIEW(
        title = "Home",
        shortLabel = "Home",
        selectedIcon = Icons.Rounded.SpaceDashboard,
        unselectedIcon = Icons.Outlined.SpaceDashboard,
        inBottomBar = true,
        group = NavGroup.WORKSPACE
    ),
    ACTIVITY(
        title = "Money Activity",
        shortLabel = "Activity",
        selectedIcon = Icons.Rounded.History,
        unselectedIcon = Icons.Outlined.History,
        inBottomBar = true,
        group = NavGroup.WORKSPACE
    ),
    LENDING(
        title = "Money You Lent",
        shortLabel = "Lent",
        selectedIcon = Icons.Rounded.People,
        unselectedIcon = Icons.Outlined.People,
        inBottomBar = true,
        group = NavGroup.MONEY_CREDIT
    ),
    OBLIGATIONS(
        title = "Bills & Due Dates",
        shortLabel = "Bills",
        selectedIcon = Icons.Rounded.EventNote,
        unselectedIcon = Icons.Outlined.EventNote,
        inBottomBar = true,
        group = NavGroup.MONEY_CREDIT
    ),
    INTELLIGENCE(
        title = "Assistant",
        shortLabel = "Assistant",
        selectedIcon = Icons.Rounded.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome,
        inBottomBar = true,
        group = NavGroup.WORKSPACE
    ),
    LOANS(
        title = "Loans & EMIs",
        shortLabel = "Loans",
        selectedIcon = Icons.Rounded.CreditScore,
        unselectedIcon = Icons.Outlined.CreditScore,
        inBottomBar = false,
        group = NavGroup.MONEY_CREDIT
    ),
    CAPITAL_FLOW(
        title = "Where Money Goes",
        shortLabel = "Money Flow",
        selectedIcon = Icons.Rounded.AccountTree,
        unselectedIcon = Icons.Outlined.AccountTree,
        inBottomBar = false,
        group = NavGroup.MONEY_CREDIT
    ),
    INCOME_EXPENSE(
        title = "Income & Spending",
        shortLabel = "Income",
        selectedIcon = Icons.AutoMirrored.Rounded.TrendingUp,
        unselectedIcon = Icons.AutoMirrored.Outlined.TrendingUp,
        inBottomBar = false,
        group = NavGroup.MONEY_CREDIT
    ),
    SMS_REVIEW(
        title = "Auto-Track (SMS)",
        shortLabel = "Auto-Track",
        selectedIcon = Icons.Rounded.Sms,
        unselectedIcon = Icons.Outlined.Sms,
        inBottomBar = false,
        group = NavGroup.MONEY_CREDIT
    ),
    ACCOUNTS(
        title = "Accounts & Assets",
        shortLabel = "Accounts",
        selectedIcon = Icons.Rounded.AccountBalance,
        unselectedIcon = Icons.Outlined.AccountBalance,
        inBottomBar = false,
        group = NavGroup.MONEY_CREDIT
    ),
    TRANSACTIONS(
        title = "All Transactions",
        shortLabel = "Transactions",
        selectedIcon = Icons.AutoMirrored.Rounded.ReceiptLong,
        unselectedIcon = Icons.AutoMirrored.Outlined.ReceiptLong,
        inBottomBar = false,
        group = NavGroup.PLANNING_RECORDS
    ),
    PLANNING(
        title = "Future Estimate & Goals",
        shortLabel = "Plan & Goals",
        selectedIcon = Icons.Rounded.ShowChart,
        unselectedIcon = Icons.Outlined.ShowChart,
        inBottomBar = false,
        group = NavGroup.PLANNING_RECORDS
    ),
    DOCUMENTS(
        title = "Documents",
        shortLabel = "Documents",
        selectedIcon = Icons.Rounded.Description,
        unselectedIcon = Icons.Outlined.Description,
        inBottomBar = false,
        group = NavGroup.PLANNING_RECORDS
    ),
    CALENDAR(
        title = "Calendar",
        shortLabel = "Calendar",
        selectedIcon = Icons.Rounded.CalendarMonth,
        unselectedIcon = Icons.Outlined.CalendarMonth,
        inBottomBar = false,
        group = NavGroup.PLANNING_RECORDS
    ),
    REPORTS(
        title = "Reports",
        shortLabel = "Reports",
        selectedIcon = Icons.Rounded.Assessment,
        unselectedIcon = Icons.Outlined.Assessment,
        inBottomBar = false,
        group = NavGroup.PLANNING_RECORDS
    ),
    SETTINGS(
        title = "Settings",
        shortLabel = "Settings",
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        inBottomBar = false,
        group = NavGroup.SYSTEM
    );

    val icon: ImageVector get() = selectedIcon
}

private enum class ActiveQuickSheet {
    NONE,
    ADD_LENDING,
    RECORD_REPAYMENT,
    ADD_LOAN,
    ADD_INCOME,
    ADD_EXPENSE,
    ADD_ACCOUNT,
    TRANSFER,
    ALLOCATE_CAPITAL
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppShell(
    viewModel: FinanceViewModel,
    userEmail: String?,
    userName: String?,
    onSignOut: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val docExtractionState by viewModel.docExtractionState.collectAsStateWithLifecycle()
    val semanticSearchParsing by viewModel.semanticSearchParsing.collectAsStateWithLifecycle()
    val semanticSearchNote by viewModel.semanticSearchNote.collectAsStateWithLifecycle()
    val snackbarMsg by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val isAppLocked by viewModel.isAppLocked.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    var currentSection by remember { mutableStateOf(AppSection.OVERVIEW) }
    var intelligenceInitialTab by remember { mutableIntStateOf(0) }
    var smsReviewInitialTab by remember { mutableIntStateOf(0) }
    var selectedBorrowerId by remember { mutableStateOf<String?>(null) }
    var selectedLoanId by remember { mutableStateOf<String?>(null) }

    var activeSheet by remember { mutableStateOf(ActiveQuickSheet.NONE) }
    var preselectedBorrowerForLending by remember { mutableStateOf<BorrowerProfile?>(null) }
    var preselectedLendingForRepayment by remember { mutableStateOf<LendingValuation?>(null) }
    var preselectedLoanForCapital by remember { mutableStateOf<String?>(null) }
    var showGlobalSearch by remember { mutableStateOf(false) }
    var showQuickAddMenu by remember { mutableStateOf(false) }

    // Session timeout lifecycle tracking
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> viewModel.onAppBackgrounded()
                Lifecycle.Event.ON_RESUME -> viewModel.onAppResumed()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Dynamic real-time financial SMS listener (active only when explicitly enabled + RECEIVE_SMS granted)
    val smsMonitoringEnabled = uiState.userProfile?.smsMonitoringEnabled == true
    DisposableEffect(context, smsMonitoringEnabled) {
        if (smsMonitoringEnabled && SmsInboxReader.hasReceiveSmsPermission(context)) {
            val receiver = FinancialSmsReceiver { rawSms ->
                viewModel.processIncomingSms(rawSms)
            }
            val filter = IntentFilter(Telephony.Sms.Intents.SMS_RECEIVED_ACTION)
            try {
                ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
            } catch (_: SecurityException) {
                // Gracefully ignore if permission was revoked concurrently
            }
            onDispose {
                try {
                    context.unregisterReceiver(receiver)
                } catch (_: IllegalArgumentException) {
                    // Already unregistered
                }
            }
        } else {
            onDispose { }
        }
    }

    LaunchedEffect(snackbarMsg) {
        snackbarMsg?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    if (currentSection != AppSection.OVERVIEW && selectedBorrowerId == null && selectedLoanId == null) {
        BackHandler { currentSection = AppSection.OVERVIEW }
    }
    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    val navChromeState = rememberNavigationChromeState(uiState)

    fun handleBriefingTarget(target: BriefingActionTarget) {
        selectedBorrowerId = null
        selectedLoanId = null
        currentSection = when (target) {
            BriefingActionTarget.LENDING -> AppSection.LENDING
            BriefingActionTarget.OBLIGATIONS -> AppSection.OBLIGATIONS
            BriefingActionTarget.MONEY -> AppSection.ACCOUNTS
            BriefingActionTarget.PLANNING -> AppSection.PLANNING
            BriefingActionTarget.INTELLIGENCE -> {
                intelligenceInitialTab = 1
                AppSection.INTELLIGENCE
            }
            BriefingActionTarget.DOCUMENTS -> AppSection.DOCUMENTS
            BriefingActionTarget.CAPITAL_FLOW -> AppSection.CAPITAL_FLOW
            BriefingActionTarget.SMS_REVIEW -> {
                smsReviewInitialTab = 0
                AppSection.SMS_REVIEW
            }
        }
    }

    fun handleQuickAction(action: QuickActionType) {
        preselectedBorrowerForLending = null
        preselectedLendingForRepayment = null
        preselectedLoanForCapital = null
        when (action) {
            QuickActionType.ADD_LENDING -> activeSheet = ActiveQuickSheet.ADD_LENDING
            QuickActionType.RECORD_REPAYMENT -> activeSheet = ActiveQuickSheet.RECORD_REPAYMENT
            QuickActionType.ADD_LOAN -> activeSheet = ActiveQuickSheet.ADD_LOAN
            QuickActionType.RECORD_EMI -> {
                val activeLoans = uiState.loanValuations.filter { it.principalOutstandingPaise > 0L }
                if (activeLoans.size == 1) {
                    selectedLoanId = activeLoans.first().loan.id
                } else {
                    currentSection = AppSection.LOANS
                    viewModel.postMessage(
                        if (activeLoans.isEmpty()) "Add a loan first to record an EMI payment"
                        else "Select a loan below to record an EMI payment"
                    )
                }
            }
            QuickActionType.ALLOCATE_CAPITAL -> activeSheet = ActiveQuickSheet.ALLOCATE_CAPITAL
            QuickActionType.ADD_INCOME -> activeSheet = ActiveQuickSheet.ADD_INCOME
            QuickActionType.ADD_EXPENSE -> activeSheet = ActiveQuickSheet.ADD_EXPENSE
            QuickActionType.ADD_BILL -> currentSection = AppSection.OBLIGATIONS
            QuickActionType.SCAN_DOC -> currentSection = AppSection.DOCUMENTS
            QuickActionType.ADD_ACCOUNT -> activeSheet = ActiveQuickSheet.ADD_ACCOUNT
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Detail screens take over with their own TopAppBar and BackHandler
        val activeBorrower = selectedBorrowerId?.let { id ->
            uiState.borrowerSummaries.firstOrNull { it.borrower.id == id }
        }
        val activeLoan = selectedLoanId?.let { id ->
            uiState.loanValuations.firstOrNull { it.loan.id == id }
        }

        if (activeBorrower != null) {
            BorrowerDetailScreen(
                summary = activeBorrower,
                accounts = uiState.accounts,
                loanUtilizations = uiState.capitalFlowSummary.loanAnalyses,
                onBack = { selectedBorrowerId = null },
                onAddLendingForBorrower = {
                    preselectedBorrowerForLending = activeBorrower.borrower
                    activeSheet = ActiveQuickSheet.ADD_LENDING
                },
                onRecordRepaymentForLending = { lv ->
                    preselectedLendingForRepayment = lv
                    activeSheet = ActiveQuickSheet.RECORD_REPAYMENT
                },
                onUpdateTerms = { lending, eff, app, rate, period, type, fixed, freq, reason ->
                    viewModel.updateLendingTerms(lending, eff, app, rate, period, type, fixed, freq, reason)
                },
                onOverrideStatus = { lending, status, reason ->
                    viewModel.overrideLendingStatus(lending, status, reason)
                }
            )
        } else if (activeLoan != null) {
            val activeLoanUtil = uiState.capitalFlowSummary.loanAnalyses
                .firstOrNull { it.loanValuation.loan.id == activeLoan.loan.id }
            LoanDetailScreen(
                valuation = activeLoan,
                accounts = uiState.accounts,
                loanUtilization = activeLoanUtil,
                onBack = { selectedLoanId = null },
                onRecordEmiPayment = { loan, num, type, date, paid, prin, intr, late, method, accId, notes, close ->
                    viewModel.recordEmiPayment(loan, num, type, date, paid, prin, intr, late, method, accId, notes, close)
                },
                onModifyLoan = { loan, rateBps, emiPaise, dueDay, reason ->
                    viewModel.modifyLoanTerms(loan, rateBps, emiPaise, dueDay, reason)
                },
                onAllocateFromLoan = {
                    preselectedLoanForCapital = activeLoan.loan.id
                    activeSheet = ActiveQuickSheet.ALLOCATE_CAPITAL
                },
                onOpenCapitalFlow = {
                    selectedLoanId = null
                    currentSection = AppSection.CAPITAL_FLOW
                }
            )
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isExpandedScreen = maxWidth >= 840.dp
                val isMediumScreen = maxWidth >= 600.dp && !isExpandedScreen
                val isCompactScreen = maxWidth < 600.dp

                val mainContent: @Composable (Modifier) -> Unit = { contentModifier ->
                    Crossfade(
                        targetState = currentSection,
                        animationSpec = tween(durationMillis = 140),
                        modifier = contentModifier.fillMaxSize(),
                        label = "section_crossfade"
                    ) { section ->
                        Box(modifier = Modifier.fillMaxSize()) {
                            when (section) {
                                AppSection.OVERVIEW -> OverviewScreen(
                                    uiState = uiState,
                                    onSelectDatePreset = viewModel::selectDateRangePreset,
                                    onSelectCustomDateRange = viewModel::selectCustomDateRange,
                                    onQuickAction = ::handleQuickAction,
                                    onNavigateToLending = { currentSection = AppSection.LENDING },
                                    onNavigateToLoans = { currentSection = AppSection.LOANS },
                                    onNavigateToTransactions = { currentSection = AppSection.ACTIVITY },
                                    onNavigateToAccounts = { currentSection = AppSection.ACCOUNTS },
                                    onNavigateToPlanning = { currentSection = AppSection.PLANNING },
                                    onNavigateToCapitalFlow = { currentSection = AppSection.CAPITAL_FLOW },
                                    onNavigateTarget = ::handleBriefingTarget,
                                    onOpenAiAssistant = {
                                        intelligenceInitialTab = 0
                                        currentSection = AppSection.INTELLIGENCE
                                    }
                                )
                                AppSection.ACTIVITY -> ActivityScreen(
                                    uiState = uiState,
                                    onOpenBorrower = { selectedBorrowerId = it },
                                    onOpenLoan = { selectedLoanId = it },
                                    onOpenObligations = { currentSection = AppSection.OBLIGATIONS },
                                    onOpenFullLedger = { currentSection = AppSection.TRANSACTIONS }
                                )
                                AppSection.LENDING -> LendingScreen(
                                    uiState = uiState,
                                    onOpenBorrower = { selectedBorrowerId = it },
                                    onAddLending = {
                                        preselectedBorrowerForLending = null
                                        activeSheet = ActiveQuickSheet.ADD_LENDING
                                    },
                                    onRecordRepayment = {
                                        preselectedLendingForRepayment = null
                                        activeSheet = ActiveQuickSheet.RECORD_REPAYMENT
                                    }
                                )
                                AppSection.OBLIGATIONS -> ObligationsScreen(
                                    uiState = uiState,
                                    onAddObligation = { name, cat, amt, est, due, freq, accId, lead, notes ->
                                        viewModel.addObligation(name, cat, amt, est, due, freq, accId, lead, false, notes)
                                    },
                                    onConfirmObligationPaid = viewModel::confirmObligationPaid,
                                    onUpdateObligationStatus = viewModel::updateObligationStatus,
                                    onDeleteObligation = viewModel::deleteObligation,
                                    onConfirmRecurring = viewModel::confirmDetectedRecurringAsObligation,
                                    onDismissRecurring = viewModel::dismissDetectedRecurring,
                                    onOpenLoan = { selectedLoanId = it }
                                )
                                AppSection.INTELLIGENCE -> IntelligenceScreen(
                                    uiState = uiState,
                                    aiState = aiState,
                                    initialTab = intelligenceInitialTab,
                                    onSendAiMessage = viewModel::sendAiMessage,
                                    onClearAiChat = viewModel::clearAiChat,
                                    onAcceptAiDisclosure = { viewModel.updateAiPreferences(disclosureAccepted = true) },
                                    onNavigateTarget = ::handleBriefingTarget,
                                    onOpenSettings = { currentSection = AppSection.SETTINGS },
                                    onSaveCategoryRule = viewModel::saveCategoryRule,
                                    onDeleteCategoryRule = viewModel::deleteCategoryRule
                                )
                                AppSection.LOANS -> LoansScreen(
                                    uiState = uiState,
                                    onOpenLoan = { selectedLoanId = it },
                                    onAddLoan = { activeSheet = ActiveQuickSheet.ADD_LOAN }
                                )
                                AppSection.CAPITAL_FLOW -> CapitalFlowScreen(
                                    uiState = uiState,
                                    onOpenLoan = { selectedLoanId = it },
                                    onAddAllocation = viewModel::addCapitalAllocation,
                                    onRecordCapitalEvent = viewModel::recordCapitalReturnEvent,
                                    onDeleteAllocation = viewModel::deleteCapitalAllocation
                                )
                                AppSection.TRANSACTIONS -> TransactionsScreen(
                                    uiState = uiState,
                                    onDeleteTransaction = viewModel::deleteLedgerTransaction,
                                    onLinkAsRefund = viewModel::linkTransactionAsRefund
                                )
                                AppSection.INCOME_EXPENSE -> IncomeExpenseScreen(
                                    uiState = uiState,
                                    onAddIncome = { activeSheet = ActiveQuickSheet.ADD_INCOME },
                                    onAddExpense = { activeSheet = ActiveQuickSheet.ADD_EXPENSE },
                                    onDeleteTransaction = viewModel::deleteLedgerTransaction
                                )
                                AppSection.SMS_REVIEW -> SmsReviewCenterScreen(
                                    uiState = uiState,
                                    initialTab = smsReviewInitialTab,
                                    onUpdateSmsPreferences = viewModel::updateSmsPreferences,
                                    onScanSmsInbox = { days -> viewModel.scanSmsInbox(context, days) },
                                    onAnalyzePastedSms = viewModel::analyzePastedSms,
                                    onApproveCandidate = viewModel::approveSmsCandidate,
                                    onIgnoreCandidate = viewModel::ignoreSmsCandidate,
                                    onAcceptSuggestedRule = viewModel::acceptSuggestedCategoryRule,
                                    onSaveCategory = viewModel::saveCategory,
                                    onArchiveOrDeleteCategory = viewModel::deleteCategory,
                                    onSaveCategoryRuleDetailed = { kw, cat, dir, sub, field ->
                                        viewModel.saveCategoryRuleDetailed(kw, cat, dir, sub, field, "USER")
                                    },
                                    onDeleteCategoryRule = viewModel::deleteCategoryRule
                                )
                                AppSection.ACCOUNTS -> AccountsAssetsScreen(
                                    uiState = uiState,
                                    onAddAccount = { activeSheet = ActiveQuickSheet.ADD_ACCOUNT },
                                    onTransfer = { activeSheet = ActiveQuickSheet.TRANSFER },
                                    onUpdateValuation = viewModel::updateAccountValuation,
                                    onOpenCapitalFlow = { currentSection = AppSection.CAPITAL_FLOW }
                                )
                                AppSection.PLANNING -> PlanningScreen(
                                    uiState = uiState,
                                    onSetForecastMonths = viewModel::setForecastMonths,
                                    onUpdateWhatIf = viewModel::updateWhatIf,
                                    onResetWhatIf = viewModel::resetWhatIf,
                                    onAddGoal = viewModel::addGoal,
                                    onUpdateGoalProgress = viewModel::updateGoalProgress,
                                    onDeleteGoal = viewModel::deleteGoal
                                )
                                AppSection.DOCUMENTS -> DocumentsScreen(
                                    uiState = uiState,
                                    extractionState = docExtractionState,
                                    onAnalyzeDocument = viewModel::analyzeDocument,
                                    onClearDraft = viewModel::clearDocumentDraft,
                                    onConfirmSaveDocument = viewModel::confirmAndSaveDocument,
                                    onDeleteDocument = viewModel::deleteDocument
                                )
                                AppSection.CALENDAR -> CalendarRemindersScreen(
                                    uiState = uiState,
                                    onAddReminder = viewModel::addReminder,
                                    onToggleReminder = viewModel::toggleReminder,
                                    onDeleteReminder = viewModel::deleteReminder
                                )
                                AppSection.REPORTS -> ReportsScreen(
                                    uiState = uiState,
                                    onSelectDatePreset = viewModel::selectDateRangePreset,
                                    onFeedbackMessage = viewModel::postMessage
                                )
                                AppSection.SETTINGS -> SettingsScreen(
                                    uiState = uiState,
                                    userEmail = userEmail,
                                    userName = userName,
                                    onSetThemeMode = { viewModel.updateSettings(themeMode = it) },
                                    onSetSessionTimeout = { viewModel.updateSettings(timeoutMinutes = it) },
                                    onSetReminderLeadDays = { viewModel.updateSettings(leadDays = it) },
                                    onConfigurePin = viewModel::configurePinLock,
                                    onDisablePin = viewModel::disablePinLock,
                                    onLockNow = viewModel::lockNow,
                                    onSignOut = onSignOut,
                                    onFeedbackMessage = viewModel::postMessage,
                                    onUpdateAiPreferences = viewModel::updateAiPreferences,
                                    onUpdateSmsPreferences = viewModel::updateSmsPreferences,
                                    onOpenSmsReviewCenter = { tab ->
                                        smsReviewInitialTab = tab
                                        currentSection = AppSection.SMS_REVIEW
                                    },
                                    onClearSmsDrafts = { viewModel.clearSmsCandidates(includeApproved = false) }
                                )
                            }
                        }
                    }
                }

                val appScaffold: @Composable (Modifier) -> Unit = { scaffoldModifier ->
                    val colorScheme = MaterialTheme.colorScheme
                    val isDarkSurface = colorScheme.surface.luminance() < 0.5f
                    val topHairline = colorScheme.outline.copy(alpha = if (isDarkSurface) 0.24f else 0.30f)

                    Scaffold(
                        modifier = scaffoldModifier,
                        containerColor = colorScheme.background,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        topBar = {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                TopAppBar(
                                    colors = TopAppBarDefaults.topAppBarColors(
                                        containerColor = colorScheme.background,
                                        scrolledContainerColor = colorScheme.surface,
                                        titleContentColor = colorScheme.onBackground,
                                        navigationIconContentColor = colorScheme.onSurface,
                                        actionIconContentColor = colorScheme.onSurfaceVariant
                                    ),
                                    title = {
                                        Text(
                                            text = currentSection.title,
                                            style = MaterialTheme.typography.titleLarge.copy(
                                                fontFamily = DisplayFontFamily,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 18.sp,
                                                letterSpacing = (-0.25).sp
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    navigationIcon = {
                                        if (isCompactScreen) {
                                            IconButton(
                                                onClick = { scope.launch { drawerState.open() } },
                                                modifier = Modifier.testTag("open_drawer_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Menu,
                                                    contentDescription = "Open navigation menu",
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                    },
                                    actions = {
                                        val isAiActive = currentSection == AppSection.INTELLIGENCE
                                        IconButton(
                                            onClick = {
                                                intelligenceInitialTab = 0
                                                currentSection = AppSection.INTELLIGENCE
                                            },
                                            modifier = Modifier.testTag("topbar_ai_button")
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isAiActive) {
                                                            colorScheme.primary.copy(alpha = if (isDarkSurface) 0.20f else 0.12f)
                                                        } else {
                                                            Color.Transparent
                                                        }
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = if (isAiActive) Icons.Rounded.AutoAwesome else Icons.Outlined.AutoAwesome,
                                                    contentDescription = "Open Artha AI Assistant",
                                                    tint = colorScheme.primary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { showGlobalSearch = true },
                                            modifier = Modifier.testTag("global_search_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Search,
                                                contentDescription = "Universal search",
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                        Box {
                                            IconButton(
                                                onClick = { showQuickAddMenu = true },
                                                modifier = Modifier.testTag("quick_add_menu_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Add,
                                                    contentDescription = "Quick add transaction",
                                                    modifier = Modifier.size(23.dp)
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = showQuickAddMenu,
                                                onDismissRequest = { showQuickAddMenu = false }
                                            ) {
                                                QuickActionType.entries.forEach { qa ->
                                                    DropdownMenuItem(
                                                        text = { Text(qa.label) },
                                                        leadingIcon = { Icon(qa.icon, contentDescription = null) },
                                                        onClick = {
                                                            showQuickAddMenu = false
                                                            handleQuickAction(qa)
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                        if (uiState.userProfile?.appLockEnabled == true) {
                                            IconButton(
                                                onClick = viewModel::lockNow,
                                                modifier = Modifier.testTag("topbar_lock_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Lock,
                                                    contentDescription = "Lock app now",
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                )
                                HorizontalDivider(thickness = 0.5.dp, color = topHairline)
                            }
                        },
                        bottomBar = {
                            if (isCompactScreen) {
                                ArthaBottomNavigationBar(
                                    currentSection = currentSection,
                                    chromeState = navChromeState,
                                    onSelectSection = { currentSection = it }
                                )
                            }
                        }
                    ) { innerPadding ->
                        mainContent(Modifier.padding(innerPadding))
                    }
                }

                if (isExpandedScreen) {
                    val isDarkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.5f
                    val dividerColor = MaterialTheme.colorScheme.outline.copy(
                        alpha = if (isDarkSurface) 0.28f else 0.34f
                    )
                    Row(modifier = Modifier.fillMaxSize()) {
                        ArthaSidebarContent(
                            currentSection = currentSection,
                            chromeState = navChromeState,
                            userName = userName,
                            userEmail = userEmail,
                            onSelectSection = { currentSection = it },
                            onCloseDrawer = null,
                            onLockNow = if (navChromeState.appLockEnabled) viewModel::lockNow else null,
                            modifier = Modifier.width(276.dp)
                        )
                        Box(
                            modifier = Modifier
                                .width(0.5.dp)
                                .fillMaxHeight()
                                .background(dividerColor)
                        )
                        appScaffold(Modifier.weight(1f))
                    }
                } else {
                    ModalNavigationDrawer(
                        drawerState = drawerState,
                        gesturesEnabled = isCompactScreen || drawerState.isOpen,
                        scrimColor = Color.Black.copy(alpha = 0.36f),
                        drawerContent = {
                            ModalDrawerSheet(
                                drawerShape = RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp),
                                drawerContainerColor = MaterialTheme.colorScheme.surface,
                                drawerTonalElevation = 0.dp,
                                windowInsets = WindowInsets(0),
                                modifier = Modifier
                                    .fillMaxWidth(0.84f)
                                    .widthIn(min = 276.dp, max = 312.dp)
                            ) {
                                ArthaSidebarContent(
                                    currentSection = currentSection,
                                    chromeState = navChromeState,
                                    userName = userName,
                                    userEmail = userEmail,
                                    onSelectSection = { section ->
                                        currentSection = section
                                        scope.launch { drawerState.close() }
                                    },
                                    onCloseDrawer = { scope.launch { drawerState.close() } },
                                    onLockNow = if (navChromeState.appLockEnabled) {
                                        {
                                            scope.launch { drawerState.close() }
                                            viewModel.lockNow()
                                        }
                                    } else null
                                )
                            }
                        }
                    ) {
                        if (isMediumScreen) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                ArthaNavigationRail(
                                    currentSection = currentSection,
                                    chromeState = navChromeState,
                                    onSelectSection = { currentSection = it },
                                    onOpenDrawer = { scope.launch { drawerState.open() } }
                                )
                                appScaffold(Modifier.weight(1f))
                            }
                        } else {
                            appScaffold(Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }

        // Quick-add modal sheets
        when (activeSheet) {
            ActiveQuickSheet.ADD_LENDING -> AddLendingSheet(
                borrowers = uiState.borrowers,
                accounts = uiState.accounts,
                loanAnalyses = uiState.capitalFlowSummary.loanAnalyses,
                preselectedBorrower = preselectedBorrowerForLending,
                onDismiss = { activeSheet = ActiveQuickSheet.NONE },
                onSubmit = { bId, name, phone, principal, lDate, method, srcAcc, loanId, loanName, intApp, rateBps, ratePeriod, intType, fixedPaise, compFreq, repType, expDate, repFreq, notes, att ->
                    viewModel.addLending(bId, name, phone, principal, lDate, method, srcAcc, loanId, loanName, intApp, rateBps, ratePeriod, intType, fixedPaise, compFreq, repType, expDate, repFreq, notes, att)
                }
            )
            ActiveQuickSheet.RECORD_REPAYMENT -> RecordRepaymentSheet(
                activeLendings = uiState.lendingValuations.filter { it.totalOutstandingPaise > 0L },
                accounts = uiState.accounts,
                preselectedLending = preselectedLendingForRepayment,
                onDismiss = { activeSheet = ActiveQuickSheet.NONE },
                onSubmit = { lv, amt, prin, intr, alloc, date, method, targetAcc, refId, notes, att ->
                    viewModel.recordRepayment(lv.record, amt, prin, intr, alloc, date, method, targetAcc, refId, notes, att)
                }
            )
            ActiveQuickSheet.ADD_LOAN -> AddLoanSheet(
                accounts = uiState.accounts,
                onDismiss = { activeSheet = ActiveQuickSheet.NONE },
                onSubmit = { name, lender, cat, principal, disbDate, rateBps, rateType, calcMethod, tenure, emi, emiStart, dueDay, procFee, otherFee, payAcc, creditDisb, notes, att ->
                    viewModel.addLoan(name, lender, cat, principal, disbDate, rateBps, rateType, calcMethod, tenure, emi, emiStart, dueDay, procFee, otherFee, payAcc, creditDisb, notes, att)
                }
            )
            ActiveQuickSheet.ADD_INCOME -> AddIncomeExpenseSheet(
                initialIsIncome = true,
                accounts = uiState.accounts,
                onDismiss = { activeSheet = ActiveQuickSheet.NONE },
                onSubmit = { isInc, amt, cat, date, method, accId, rec, recDay, notes, att ->
                    viewModel.addIncomeOrExpense(isInc, amt, cat, date, method, accId, rec, recDay, notes, att)
                },
                onSuggestCategory = viewModel::suggestCategory,
                onSaveCategoryRule = viewModel::saveCategoryRule,
                effectiveCategories = uiState.effectiveCategories
            )
            ActiveQuickSheet.ADD_EXPENSE -> AddIncomeExpenseSheet(
                initialIsIncome = false,
                accounts = uiState.accounts,
                onDismiss = { activeSheet = ActiveQuickSheet.NONE },
                onSubmit = { isInc, amt, cat, date, method, accId, rec, recDay, notes, att ->
                    viewModel.addIncomeOrExpense(isInc, amt, cat, date, method, accId, rec, recDay, notes, att)
                },
                onSuggestCategory = viewModel::suggestCategory,
                onSaveCategoryRule = viewModel::saveCategoryRule,
                effectiveCategories = uiState.effectiveCategories
            )
            ActiveQuickSheet.ADD_ACCOUNT -> AddAccountSheet(
                onDismiss = { activeSheet = ActiveQuickSheet.NONE },
                onSubmit = { name, type, balance, rawNum, notes, investedPaise, fundingSource ->
                    viewModel.addAccount(name, type, balance, rawNum, notes, investedPaise, fundingSource)
                }
            )
            ActiveQuickSheet.TRANSFER -> AccountTransferSheet(
                accounts = uiState.accounts,
                onDismiss = { activeSheet = ActiveQuickSheet.NONE },
                onSubmit = { from, to, amt, date, notes ->
                    viewModel.recordTransfer(from, to, amt, date, notes)
                }
            )
            ActiveQuickSheet.ALLOCATE_CAPITAL -> AllocateCapitalSheet(
                loanAnalyses = uiState.capitalFlowSummary.loanAnalyses,
                accounts = uiState.accounts,
                lendings = uiState.lendingValuations,
                existingAllocations = uiState.capitalAllocations,
                preselectedLoanId = preselectedLoanForCapital,
                onDismiss = {
                    preselectedLoanForCapital = null
                    activeSheet = ActiveQuickSheet.NONE
                },
                onSubmit = { sType, sId, sName, parent, dType, dEntityId, dName, amt, method, rateBps, fixedPaise, date, purpose, notes, fromAcc, toAcc ->
                    viewModel.addCapitalAllocation(
                        sType, sId, sName, parent, dType, dEntityId, dName,
                        amt, method, rateBps, fixedPaise, date, purpose, notes, fromAcc, toAcc
                    )
                    preselectedLoanForCapital = null
                    activeSheet = ActiveQuickSheet.NONE
                }
            )
            ActiveQuickSheet.NONE -> Unit
        }

        if (showGlobalSearch) {
            GlobalSearchDialog(
                uiState = uiState,
                onQueryChange = viewModel::updateSearchQuery,
                onSelectBorrower = { id ->
                    selectedBorrowerId = id
                    selectedLoanId = null
                },
                onSelectLoan = { id ->
                    selectedLoanId = id
                    selectedBorrowerId = null
                },
                onSelectAccounts = {
                    selectedBorrowerId = null
                    selectedLoanId = null
                    currentSection = AppSection.ACCOUNTS
                },
                onSelectObligations = {
                    selectedBorrowerId = null
                    selectedLoanId = null
                    currentSection = AppSection.OBLIGATIONS
                },
                onSelectDocuments = {
                    selectedBorrowerId = null
                    selectedLoanId = null
                    currentSection = AppSection.DOCUMENTS
                },
                onSelectReports = {
                    selectedBorrowerId = null
                    selectedLoanId = null
                    currentSection = AppSection.REPORTS
                },
                semanticSearchParsing = semanticSearchParsing,
                semanticSearchNote = semanticSearchNote,
                onRunSemanticSearch = viewModel::runSemanticSearchAssist,
                onDismiss = { showGlobalSearch = false }
            )
        }

        if (isAppLocked) {
            PinLockOverlay(onVerifyPin = viewModel::unlockWithPin)
        }
    }
}
