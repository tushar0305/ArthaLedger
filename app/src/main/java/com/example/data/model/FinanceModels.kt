package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AccountType(val label: String, val defaultManualAsset: Boolean) {
    CASH("Cash in Hand", false),
    SAVINGS("Savings Account", false),
    SALARY("Salary Account", false),
    OTHER_BANK("Other Bank Account", false),
    CREDIT_CARD("Credit Card", false),
    WALLET("Digital Wallet", false),
    FIXED_DEPOSIT("Fixed Deposit", false),
    LIQUID_ASSET("Liquid Asset", false),
    GOLD("Gold", true),
    MUTUAL_FUND("Mutual Funds", true),
    STOCKS("Stocks & Equity", true),
    REAL_ESTATE("Real Estate", true),
    BUSINESS_INVESTMENT("Business Investment", true),
    INVESTMENT("Other Investments", true),
    OTHER_ASSET("Other Asset", true);

    companion object {
        fun fromRaw(raw: String): AccountType =
            entries.firstOrNull { it.name == raw } ?: SAVINGS
    }
}

enum class PaymentMethod(val label: String) {
    CASH("Cash"),
    UPI("UPI"),
    DEBIT_CARD("Debit Card"),
    CREDIT_CARD("Credit Card"),
    BANK_TRANSFER("Bank Transfer"),
    NEFT("NEFT"),
    IMPS("IMPS"),
    ATM("ATM Withdrawal"),
    NET_BANKING("Net Banking"),
    WALLET("Wallet"),
    AUTO_DEBIT("Auto-Debit / NACH"),
    OTHER("Other");

    companion object {
        fun fromRaw(raw: String): PaymentMethod =
            entries.firstOrNull { it.name == raw } ?: UPI
    }
}

enum class LendingPaymentMethod(val label: String) {
    CASH("Cash"),
    UPI("UPI"),
    BANK_TRANSFER("Bank Transfer"),
    OTHER("Other");

    companion object {
        fun fromRaw(raw: String): LendingPaymentMethod =
            entries.firstOrNull { it.name == raw } ?: UPI
    }
}

enum class InterestType(val label: String) {
    SIMPLE("Simple Interest"),
    COMPOUND("Compound Interest"),
    FIXED_MONTHLY("Fixed Monthly Interest"),
    FIXED_TOTAL("Fixed Total Interest"),
    NONE("No Interest");

    companion object {
        fun fromRaw(raw: String): InterestType =
            entries.firstOrNull { it.name == raw } ?: SIMPLE
    }
}

enum class RatePeriod(val label: String) {
    MONTHLY("Per Month"),
    YEARLY("Per Annum");

    companion object {
        fun fromRaw(raw: String): RatePeriod =
            entries.firstOrNull { it.name == raw } ?: MONTHLY
    }
}

enum class CompoundingFrequency(val label: String, val periodsPerYear: Int) {
    MONTHLY("Monthly", 12),
    QUARTERLY("Quarterly", 4),
    HALF_YEARLY("Half-Yearly", 2),
    YEARLY("Yearly", 1);

    companion object {
        fun fromRaw(raw: String): CompoundingFrequency =
            entries.firstOrNull { it.name == raw } ?: MONTHLY
    }
}

enum class RepaymentType(val label: String) {
    FULL("Full Payment"),
    PARTIAL("Partial Payments"),
    MONTHLY_INSTALLMENTS("Monthly Installments"),
    FLEXIBLE("Flexible Repayment");

    companion object {
        fun fromRaw(raw: String): RepaymentType =
            entries.firstOrNull { it.name == raw } ?: FLEXIBLE
    }
}

enum class RepaymentFrequency(val label: String) {
    ONE_TIME("One-Time"),
    MONTHLY("Monthly"),
    QUARTERLY("Quarterly"),
    FLEXIBLE("Flexible");

    companion object {
        fun fromRaw(raw: String): RepaymentFrequency =
            entries.firstOrNull { it.name == raw } ?: MONTHLY
    }
}

enum class RepaymentAllocationType(val label: String) {
    PRINCIPAL("Principal Only"),
    INTEREST("Interest Only"),
    PRINCIPAL_AND_INTEREST("Interest First, then Principal"),
    CUSTOM("Custom Split");

    companion object {
        fun fromRaw(raw: String): RepaymentAllocationType =
            entries.firstOrNull { it.name == raw } ?: PRINCIPAL_AND_INTEREST
    }
}

enum class LendingStatus(val label: String) {
    ACTIVE("Active"),
    PARTIALLY_REPAID("Partially Repaid"),
    FULLY_REPAID("Fully Repaid"),
    UPCOMING("Upcoming"),
    OVERDUE("Overdue"),
    ON_HOLD("On Hold"),
    WRITTEN_OFF("Written Off");

    companion object {
        fun fromRaw(raw: String): LendingStatus? =
            entries.firstOrNull { it.name == raw }
    }
}

enum class LoanCategory(val label: String) {
    PERSONAL("Personal Loan"),
    HOME("Home Loan"),
    CAR("Car Loan"),
    EDUCATION("Education Loan"),
    CREDIT_CARD_EMI("Credit Card EMI"),
    CONSUMER_DURABLE("Consumer Durable"),
    BUSINESS("Business Loan"),
    INDIVIDUAL("Loan from Individual"),
    OTHER("Other");

    companion object {
        fun fromRaw(raw: String): LoanCategory =
            entries.firstOrNull { it.name == raw } ?: PERSONAL
    }
}

enum class LoanRateType(val label: String) {
    FIXED("Fixed Rate"),
    FLOATING("Floating Rate");

    companion object {
        fun fromRaw(raw: String): LoanRateType =
            entries.firstOrNull { it.name == raw } ?: FIXED
    }
}

enum class LoanCalcMethod(val label: String) {
    REDUCING_BALANCE("Reducing Balance"),
    FLAT_RATE("Flat Rate");

    companion object {
        fun fromRaw(raw: String): LoanCalcMethod =
            entries.firstOrNull { it.name == raw } ?: REDUCING_BALANCE
    }
}

enum class LoanStatus(val label: String) {
    ACTIVE("Active"),
    CLOSED("Closed"),
    FORECLOSED("Foreclosed");

    companion object {
        fun fromRaw(raw: String): LoanStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class EmiPaymentType(val label: String) {
    REGULAR_EMI("Regular EMI"),
    PARTIAL_EMI("Partial EMI"),
    EXTRA_PRINCIPAL("Extra Principal / Prepayment"),
    FORECLOSURE("Foreclosure Settlement"),
    SKIPPED("Skipped EMI");

    companion object {
        fun fromRaw(raw: String): EmiPaymentType =
            entries.firstOrNull { it.name == raw } ?: REGULAR_EMI
    }
}

enum class LedgerTxType(val label: String, val isInflow: Boolean) {
    MONEY_LENT("Money Lent", false),
    MONEY_RECEIVED("Money Received", true),
    PRINCIPAL_REPAID("Principal Repaid", true),
    INTEREST_RECEIVED("Interest Received", true),
    LOAN_DISBURSED("Loan Disbursed", true),
    EMI_PAID("EMI Paid", false),
    PRINCIPAL_PREPAID("Principal Prepaid", false),
    INTEREST_PAID("Interest Paid", false),
    INCOME_RECEIVED("Income Received", true),
    EXPENSE_PAID("Expense Paid", false),
    ACCOUNT_TRANSFER("Account Transfer", false),
    FEES_AND_CHARGES("Fees & Charges", false),
    ADJUSTMENT("Adjustment", true);

    companion object {
        fun fromRaw(raw: String): LedgerTxType =
            entries.firstOrNull { it.name == raw } ?: EXPENSE_PAID
    }
}

enum class GoalCategory(val label: String) {
    EMERGENCY_FUND("Emergency Fund"),
    SAVINGS("Savings Corpus"),
    LOAN_FREEDOM("Repay All Loans"),
    VEHICLE("Purchase Vehicle"),
    INVESTMENT("Investment Corpus"),
    OTHER("Other Goal");

    companion object {
        fun fromRaw(raw: String): GoalCategory =
            entries.firstOrNull { it.name == raw } ?: SAVINGS
    }
}

enum class ReminderType(val label: String) {
    EMI_DUE("EMI Due"),
    REPAYMENT_EXPECTED("Expected Repayment"),
    INTEREST_COLLECTION("Interest Collection"),
    RECURRING_BILL("Recurring Bill"),
    CUSTOM("Custom Reminder");

    companion object {
        fun fromRaw(raw: String): ReminderType =
            entries.firstOrNull { it.name == raw } ?: CUSTOM
    }
}

enum class ObligationCategory(val label: String) {
    CREDIT_CARD("Credit Card"),
    LOAN_EMI("Loan EMI"),
    ELECTRICITY("Electricity"),
    INTERNET("Internet & Wi-Fi"),
    MOBILE("Mobile & Postpaid"),
    INSURANCE("Insurance Premium"),
    RENT("House Rent"),
    SUBSCRIPTION("Subscription / OTT"),
    OTHER("Other Obligation");

    companion object {
        fun fromRaw(raw: String): ObligationCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class ObligationStatus(val label: String) {
    UPCOMING("Upcoming"),
    DUE_TODAY("Due Today"),
    OVERDUE("Overdue"),
    PAID("Paid"),
    SKIPPED("Skipped"),
    CANCELLED("Cancelled");

    companion object {
        fun fromRaw(raw: String): ObligationStatus =
            entries.firstOrNull { it.name == raw } ?: UPCOMING
    }
}

enum class ObligationFrequency(val label: String, val monthsInterval: Int) {
    ONE_TIME("One-Time", 0),
    MONTHLY("Monthly", 1),
    QUARTERLY("Quarterly", 3),
    HALF_YEARLY("Half-Yearly", 6),
    YEARLY("Yearly", 12);

    companion object {
        fun fromRaw(raw: String): ObligationFrequency =
            entries.firstOrNull { it.name == raw } ?: MONTHLY
    }
}

enum class DocumentType(val label: String) {
    BANK_STATEMENT("Bank Statement"),
    LOAN_AGREEMENT("Loan Agreement"),
    PAYMENT_RECEIPT("Payment Receipt"),
    INVOICE("Invoice / Bill"),
    CREDIT_CARD_STATEMENT("Credit Card Statement"),
    INSURANCE("Insurance Policy"),
    INVESTMENT_STATEMENT("Investment Statement"),
    TAX_DOCUMENT("Tax Document"),
    OTHER("Other Document");

    companion object {
        fun fromRaw(raw: String): DocumentType =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class DocumentReviewStatus(val label: String) {
    PENDING_REVIEW("Pending Review"),
    CONFIRMED("Confirmed"),
    DISMISSED("Dismissed");

    companion object {
        fun fromRaw(raw: String): DocumentReviewStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING_REVIEW
    }
}

object FinanceCategories {
    val incomeCategories = listOf(
        "Salary", "Business Income", "Interest Income", "Refunds",
        "Freelance Income", "Investment Returns", "Rental Income", "Other Income"
    )
    val expenseCategories = listOf(
        "Food & Dining", "Groceries", "Shopping", "Transportation", "Fuel",
        "Housing & Rent", "Utilities", "Entertainment", "Healthcare", "Insurance",
        "Travel", "Education", "Subscriptions", "Personal Care", "Business Expenses",
        "Loan Interest", "Electronics", "Family Expenses", "Other Expenses"
    )
    val activityCategories = listOf(
        "Money Transfer", "Money Lent", "Money Received Back",
        "Loan Disbursement", "Loan Repayment",
        "Credit Card Payment", "Investment", "Cash Withdrawal", "Account Transfer"
    )
    val fixedExpenseCategories = setOf(
        "Housing", "Rent", "Housing & Rent", "Utilities", "Subscriptions",
        "Loan Payments", "Loan EMI", "Loan Interest", "Education", "Insurance"
    )

    fun defaultCategoryEntities(userId: String = ""): List<FinanceCategory> {
        val list = mutableListOf<FinanceCategory>()
        var order = 1L
        fun add(name: String, group: CategoryGroupType, icon: String, color: String, subs: List<String> = emptyList()) {
            list += FinanceCategory(
                id = "def_${group.name.lowercase()}_${name.lowercase().replace(Regex("[^a-z0-9]+"), "_")}",
                userId = userId,
                name = name,
                groupType = group.name,
                iconKey = icon,
                colorHex = color,
                subcategories = subs,
                isDefault = true,
                archived = false,
                sortOrder = order++
            )
        }
        // Expenses
        add("Food & Dining", CategoryGroupType.EXPENSE, "restaurant", "#D97706", listOf("Restaurants", "Food Delivery", "Cafes"))
        add("Groceries", CategoryGroupType.EXPENSE, "shopping_cart", "#15803D", listOf("Supermarket", "Quick Commerce", "Vegetables"))
        add("Shopping", CategoryGroupType.EXPENSE, "shopping_bag", "#7C3AED", listOf("Online Shopping", "Apparel", "Electronics"))
        add("Transportation", CategoryGroupType.EXPENSE, "directions_car", "#0284C7", listOf("Cab & Auto", "Metro & Rail", "Parking & Toll"))
        add("Fuel", CategoryGroupType.EXPENSE, "local_gas_station", "#EA580C", listOf("Petrol", "Diesel", "EV Charging"))
        add("Housing & Rent", CategoryGroupType.EXPENSE, "home", "#0F766E", listOf("House Rent", "Maintenance", "Furnishing"))
        add("Utilities", CategoryGroupType.EXPENSE, "bolt", "#CA8A04", listOf("Electricity", "Internet & Wi-Fi", "Mobile Recharge", "Gas & Water"))
        add("Entertainment", CategoryGroupType.EXPENSE, "movie", "#DB2777", listOf("Movies", "Events", "Gaming"))
        add("Healthcare", CategoryGroupType.EXPENSE, "medical_services", "#DC2626", listOf("Pharmacy", "Doctor Visit", "Lab Tests"))
        add("Insurance", CategoryGroupType.EXPENSE, "shield", "#0284C7", listOf("Health Insurance", "Life Insurance", "Vehicle Insurance"))
        add("Travel", CategoryGroupType.EXPENSE, "flight", "#2563EB", listOf("Flights", "Hotels", "Bus & Train"))
        add("Education", CategoryGroupType.EXPENSE, "school", "#4F46E5", listOf("Courses", "Books", "Tuition"))
        add("Subscriptions", CategoryGroupType.EXPENSE, "subscriptions", "#9333EA", listOf("Streaming", "Software & Cloud", "Memberships"))
        add("Personal Care", CategoryGroupType.EXPENSE, "spa", "#EC4899", listOf("Salon & Grooming", "Fitness & Gym"))
        add("Business Expenses", CategoryGroupType.EXPENSE, "work", "#0D9488", listOf("Inventory", "Office Supplies", "Vendor Payout"))
        add("Loan Interest", CategoryGroupType.EXPENSE, "percent", "#B91C1C", listOf("EMI Interest", "Late Fee"))
        add("Other Expenses", CategoryGroupType.EXPENSE, "category", "#64748B", emptyList())

        // Income
        add("Salary", CategoryGroupType.INCOME, "payments", "#059669", listOf("Monthly Salary", "Bonus"))
        add("Business Income", CategoryGroupType.INCOME, "storefront", "#16A34A", listOf("Sales", "Client Retainer"))
        add("Interest Income", CategoryGroupType.INCOME, "savings", "#0D9488", listOf("Bank Interest", "FD Interest", "Lending Interest"))
        add("Refunds", CategoryGroupType.INCOME, "replay", "#0284C7", listOf("Merchant Refund", "Cashback"))
        add("Freelance Income", CategoryGroupType.INCOME, "laptop", "#0891B2", listOf("Consulting", "Project Fee"))
        add("Investment Returns", CategoryGroupType.INCOME, "trending_up", "#15803D", listOf("Dividends", "Capital Gains"))
        add("Rental Income", CategoryGroupType.INCOME, "home", "#0D9488", listOf("House Rent", "Commercial Rent"))
        add("Other Income", CategoryGroupType.INCOME, "account_balance_wallet", "#64748B", emptyList())

        // Other Financial Activities
        add("Money Transfer", CategoryGroupType.FINANCIAL_ACTIVITY, "swap_horiz", "#475569", listOf("Family Transfer", "Self Transfer"))
        add("Money Lent", CategoryGroupType.FINANCIAL_ACTIVITY, "call_made", "#D97706", listOf("Friend / Family", "Business Loan Given"))
        add("Money Received Back", CategoryGroupType.FINANCIAL_ACTIVITY, "call_received", "#059669", listOf("Principal Back", "Interest Received"))
        add("Loan Disbursement", CategoryGroupType.FINANCIAL_ACTIVITY, "account_balance", "#0F766E", emptyList())
        add("Loan Repayment", CategoryGroupType.FINANCIAL_ACTIVITY, "credit_score", "#B45309", listOf("EMI", "Prepayment"))
        add("Credit Card Payment", CategoryGroupType.FINANCIAL_ACTIVITY, "credit_card", "#6366F1", emptyList())
        add("Investment", CategoryGroupType.FINANCIAL_ACTIVITY, "show_chart", "#047857", listOf("Mutual Funds", "Stocks", "Gold", "FD"))
        add("Cash Withdrawal", CategoryGroupType.FINANCIAL_ACTIVITY, "atm", "#475569", listOf("ATM"))
        add("Account Transfer", CategoryGroupType.FINANCIAL_ACTIVITY, "compare_arrows", "#0284C7", emptyList())
        return list
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String? = null,
    val email: String? = null,
    val pinHash: String? = null,
    val pinSalt: String? = null,
    val appLockEnabled: Boolean = false,
    val sessionTimeoutMinutes: Long = 15L,
    val themeMode: String = "SYSTEM",
    val reminderLeadDays: Long = 3L,
    val aiAssistantEnabled: Boolean = true,
    val aiDataDisclosureAccepted: Boolean = false,
    val lowBalanceAlertPaise: Long = 1_000_000L,
    val notificationsEnabled: Boolean = true,
    val smsMonitoringEnabled: Boolean = false,
    val smsRecordingMode: String = SmsRecordingMode.REVIEW.name,
    val smsPreserveEvidence: Boolean = false,
    val smsLastScanMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FinancialAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val accountType: String = AccountType.SAVINGS.name,
    val manualAsset: Boolean = false,
    val openingBalancePaise: Long = 0L,
    val currentBalancePaise: Long = 0L,
    val investedCapitalPaise: Long = 0L,
    val realizedReturnsPaise: Long = 0L,
    val fundingSourceLabel: String? = null,
    val maskedAccountNumber: String? = null,
    val valuationDateMillis: Long = 0L,
    val notes: String? = null,
    val archived: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BorrowerProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val phone: String? = null,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LendingRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val borrowerId: String = "",
    val borrowerName: String = "",
    val principalPaise: Long = 0L,
    val lendingDateMillis: Long = 0L,
    val paymentMethod: String = LendingPaymentMethod.UPI.name,
    val sourceAccountId: String? = null,
    val interestApplicable: Boolean = false,
    val interestRateBps: Long = 0L,
    val ratePeriod: String = RatePeriod.MONTHLY.name,
    val interestType: String = InterestType.NONE.name,
    val fixedInterestPaise: Long = 0L,
    val compoundingFrequency: String = CompoundingFrequency.MONTHLY.name,
    val repaymentType: String = RepaymentType.FLEXIBLE.name,
    val expectedRepaymentDateMillis: Long = 0L,
    val repaymentFrequency: String = RepaymentFrequency.MONTHLY.name,
    val manualStatusOverride: String? = null,
    val statusOverrideReason: String? = null,
    val attachmentUri: String? = null,
    val notes: String? = null,
    val termHistory: List<Map<String, Any>> = emptyList(),
    val statusHistory: List<Map<String, Any>> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RepaymentRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val lendingId: String = "",
    val borrowerId: String = "",
    val borrowerName: String = "",
    val amountPaise: Long = 0L,
    val principalAllocatedPaise: Long = 0L,
    val interestAllocatedPaise: Long = 0L,
    val allocationType: String = RepaymentAllocationType.PRINCIPAL_AND_INTEREST.name,
    val repaymentDateMillis: Long = 0L,
    val paymentMethod: String = LendingPaymentMethod.UPI.name,
    val targetAccountId: String? = null,
    val referenceId: String? = null,
    val notes: String? = null,
    val attachmentUri: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LoanRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val loanName: String = "",
    val lenderName: String = "",
    val category: String = LoanCategory.PERSONAL.name,
    val originalPrincipalPaise: Long = 0L,
    val disbursementDateMillis: Long = 0L,
    val interestRateBps: Long = 0L,
    val interestRateType: String = LoanRateType.FIXED.name,
    val calculationMethod: String = LoanCalcMethod.REDUCING_BALANCE.name,
    val tenureMonths: Long = 12L,
    val emiAmountPaise: Long = 0L,
    val emiStartDateMillis: Long = 0L,
    val emiDueDay: Long = 5L,
    val processingFeePaise: Long = 0L,
    val otherChargesPaise: Long = 0L,
    val paymentAccountId: String? = null,
    val status: String = LoanStatus.ACTIVE.name,
    val attachmentUri: String? = null,
    val notes: String? = null,
    val modificationHistory: List<Map<String, Any>> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EmiPaymentRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val loanId: String = "",
    val loanName: String = "",
    val emiNumber: Long = 1L,
    val paymentType: String = EmiPaymentType.REGULAR_EMI.name,
    val paymentDateMillis: Long = 0L,
    val amountPaidPaise: Long = 0L,
    val principalComponentPaise: Long = 0L,
    val interestComponentPaise: Long = 0L,
    val lateFeePaise: Long = 0L,
    val paymentMethod: String = PaymentMethod.AUTO_DEBIT.name,
    val accountId: String? = null,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LedgerTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val txType: String = LedgerTxType.EXPENSE_PAID.name,
    val amountPaise: Long = 0L,
    val principalPortionPaise: Long = 0L,
    val interestPortionPaise: Long = 0L,
    val category: String = "Other Expenses",
    val subcategory: String? = null,
    val dateMillis: Long = 0L,
    val paymentMethod: String = PaymentMethod.UPI.name,
    val accountId: String? = null,
    val toAccountId: String? = null,
    val relatedEntityId: String? = null,
    val relatedEntityName: String? = null,
    val referenceId: String? = null,
    val recurring: Boolean = false,
    val recurringDay: Long = 0L,
    val sourceType: String? = null, // MANUAL, SMS_AUTO, SMS_REVIEWED, DOCUMENT
    val sourceFingerprint: String? = null,
    val confidenceScore: Long = 100L,
    val notes: String? = null,
    val attachmentUri: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FinancialGoal(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = GoalCategory.SAVINGS.name,
    val targetAmountPaise: Long = 0L,
    val currentAmountPaise: Long = 0L,
    val targetDateMillis: Long = 0L,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FinancialReminder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val reminderType: String = ReminderType.CUSTOM.name,
    val dueDateMillis: Long = 0L,
    val amountPaise: Long = 0L,
    val leadDays: Long = 3L,
    val relatedEntityId: String? = null,
    val relatedPersonName: String? = null,
    val completed: Boolean = false,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLogEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val action: String = "",
    val entityType: String = "",
    val entityId: String = "",
    val summary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FinancialObligation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val category: String = ObligationCategory.OTHER.name,
    val amountPaise: Long = 0L,
    val estimatedAmount: Boolean = false,
    val dueDateMillis: Long = 0L,
    val frequency: String = ObligationFrequency.MONTHLY.name,
    val paymentAccountId: String? = null,
    val status: String = ObligationStatus.UPCOMING.name,
    val leadDays: Long = 3L,
    val autoDetected: Boolean = false,
    val paymentHistory: List<Map<String, Any>> = emptyList(),
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CategoryRule(
    @DocumentId val id: String = "",
    val userId: String = "",
    val keyword: String = "",
    val category: String = "Other Expenses",
    val subcategory: String? = null,
    val txDirection: String = "EXPENSE",
    val matchField: String = "ANY", // MERCHANT, DESCRIPTION, ANY
    val ruleSource: String = "USER", // USER, AI_SUGGESTED
    val matchCount: Long = 1L,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FinancialDocument(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val docType: String = DocumentType.OTHER.name,
    val fileUri: String? = null,
    val mimeType: String? = null,
    val extractedSummary: String? = null,
    val extractedAmountPaise: Long = 0L,
    val extractedDateMillis: Long = 0L,
    val extractedDueDateMillis: Long = 0L,
    val extractedRateBps: Long = 0L,
    val extractedEmiPaise: Long = 0L,
    val extractedCounterparty: String? = null,
    val extractedCategory: String? = null,
    val reviewStatus: String = DocumentReviewStatus.PENDING_REVIEW.name,
    val linkedEntityType: String? = null,
    val linkedEntityId: String? = null,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

// ---- Capital Flow, Fund Lineage & Borrowed vs. Returns Models ----

enum class CapitalSourceType(val label: String) {
    LOAN("Loan Proceeds"),
    ACCOUNT("Bank / Cash Account"),
    SAVINGS("Own Savings"),
    INVESTMENT_REDEMPTION("Investment Redemption"),
    BORROWED_FUND("Borrowed Funds"),
    INCOME("Income / Surplus"),
    ALLOCATION_RECYCLE("Re-allocated / Chained Capital");

    companion object {
        fun fromRaw(raw: String): CapitalSourceType =
            entries.firstOrNull { it.name == raw } ?: ACCOUNT
    }
}

enum class CapitalDestinationType(val label: String, val shortLabel: String) {
    BUSINESS("Business / Venture", "Business"),
    INVESTMENT("Investments & Assets", "Investments"),
    LENDING("Lending to Borrowers", "Lending"),
    BANK_SAVINGS("Bank / Savings Reserve", "Savings"),
    PERSONAL_EXPENSE("Personal Expenses", "Expenses"),
    LOAN_REPAYMENT("Debt / Loan Repayment", "Debt Paydown"),
    OTHER("Other Utilization", "Other");

    companion object {
        fun fromRaw(raw: String): CapitalDestinationType =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class CapitalReturnMethod(val label: String) {
    SIMPLE_INTEREST("Simple Interest (% p.a.)"),
    COMPOUND_INTEREST("Compound Interest (% p.a.)"),
    FIXED_RETURN("Fixed Expected Return"),
    ACTUAL_REALIZED("Actual Recorded Returns"),
    VARIABLE_MARKET("Market / Valuation Driven"),
    NONE("No Return (Consumption / Reserve)");

    companion object {
        fun fromRaw(raw: String): CapitalReturnMethod =
            entries.firstOrNull { it.name == raw } ?: ACTUAL_REALIZED
    }
}

enum class CapitalAllocationStatus(val label: String) {
    ACTIVE("Active"),
    PARTIALLY_RETURNED("Partially Returned"),
    CLOSED("Closed"),
    RECYCLED("Recycled"),
    WRITTEN_OFF("Written Off");

    companion object {
        fun fromRaw(raw: String): CapitalAllocationStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class CapitalReturnEventType(val label: String) {
    RETURN_RECEIVED("Realized Return / Profit"),
    PRINCIPAL_LIQUIDATION("Principal Liquidation / Withdrawal"),
    CAPITAL_CONTRIBUTION("Additional Capital Contribution"),
    VALUATION_UPDATE("Market Valuation Update"),
    EMI_FUNDED_FROM_RETURN("Loan EMI Paid from Return"),
    REINVESTMENT("Capital Reinvestment / Recycle");

    companion object {
        fun fromRaw(raw: String): CapitalReturnEventType =
            entries.firstOrNull { it.name == raw } ?: RETURN_RECEIVED
    }
}

@Keep
@IgnoreExtraProperties
data class CapitalAllocation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sourceType: String = CapitalSourceType.LOAN.name,
    val sourceId: String = "",
    val sourceName: String = "",
    val rootSourceType: String = CapitalSourceType.LOAN.name,
    val rootSourceId: String = "",
    val rootSourceName: String = "",
    val parentAllocationId: String? = null,
    val destinationType: String = CapitalDestinationType.INVESTMENT.name,
    val destinationEntityId: String? = null,
    val destinationName: String = "",
    val amountPaise: Long = 0L,
    val returnedPrincipalPaise: Long = 0L,
    val currentValuationPaise: Long = 0L,
    val realizedReturnPaise: Long = 0L,
    val returnMethod: String = CapitalReturnMethod.ACTUAL_REALIZED.name,
    val expectedReturnRateBps: Long = 0L,
    val fixedExpectedReturnPaise: Long = 0L,
    val allocationDateMillis: Long = 0L,
    val status: String = CapitalAllocationStatus.ACTIVE.name,
    val purpose: String = "",
    val relatedLedgerTxId: String? = null,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CapitalReturnEvent(
    @DocumentId val id: String = "",
    val userId: String = "",
    val allocationId: String = "",
    val eventType: String = CapitalReturnEventType.RETURN_RECEIVED.name,
    val amountPaise: Long = 0L,
    val principalPortionPaise: Long = 0L,
    val returnPortionPaise: Long = 0L,
    val eventDateMillis: Long = 0L,
    val targetAccountId: String? = null,
    val targetLoanId: String? = null,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

// ---- Flexible Category Management & SMS Auto-Tracking Models ----

enum class CategoryGroupType(val label: String) {
    EXPENSE("Expenses"),
    INCOME("Income"),
    FINANCIAL_ACTIVITY("Other Financial Activities");

    companion object {
        fun fromRaw(raw: String): CategoryGroupType =
            entries.firstOrNull { it.name == raw } ?: EXPENSE
    }
}

enum class SmsRecordingMode(val label: String, val subtitle: String) {
    AUTOMATIC("Automatic", "High-confidence completed transactions on known accounts are saved automatically"),
    REVIEW("Review Mode", "All detected transactions appear in the Review Center before saving"),
    MANUAL("Manual Only", "SMS is analyzed for reference only; transactions are never auto-saved");

    companion object {
        fun fromRaw(raw: String): SmsRecordingMode =
            entries.firstOrNull { it.name == raw } ?: REVIEW
    }
}

enum class SmsTxLifecycleStatus(val label: String) {
    COMPLETED("Completed"),
    PENDING("Pending"),
    FAILED("Failed"),
    REVERSED("Reversed"),
    INFORMATIONAL("Informational");

    companion object {
        fun fromRaw(raw: String): SmsTxLifecycleStatus =
            entries.firstOrNull { it.name == raw } ?: COMPLETED
    }
}

enum class SmsDetectedKind(val label: String, val isDebit: Boolean) {
    EXPENSE("Expense", true),
    INCOME("Income", false),
    REFUND("Refund", false),
    ACCOUNT_TRANSFER("Account Transfer", true),
    CREDIT_CARD_PAYMENT("Credit Card Payment", true),
    LOAN_EMI("Loan EMI", true),
    LOAN_DISBURSEMENT("Loan Disbursement", false),
    CASH_WITHDRAWAL("Cash Withdrawal", true),
    INVESTMENT("Investment", true);

    companion object {
        fun fromRaw(raw: String): SmsDetectedKind =
            entries.firstOrNull { it.name == raw } ?: EXPENSE
    }
}

enum class SmsReviewStatus(val label: String) {
    AWAITING_REVIEW("Awaiting Review"),
    AUTO_RECORDED("Auto-Recorded"),
    APPROVED("Approved"),
    DUPLICATE("Duplicate Flagged"),
    IGNORED("Ignored");

    companion object {
        fun fromRaw(raw: String): SmsReviewStatus =
            entries.firstOrNull { it.name == raw } ?: AWAITING_REVIEW
    }
}

@Keep
@IgnoreExtraProperties
data class FinanceCategory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val groupType: String = CategoryGroupType.EXPENSE.name,
    val iconKey: String = "category",
    val colorHex: String = "#0F766E",
    val subcategories: List<String> = emptyList(),
    val isDefault: Boolean = false,
    val archived: Boolean = false,
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SmsTransactionCandidate(
    @DocumentId val id: String = "",
    val userId: String = "",
    val messageFingerprint: String = "",
    val senderAddress: String = "",
    val bankName: String? = null,
    val maskedAccountDigits: String? = null,
    val matchedAccountId: String? = null,
    val matchedAccountName: String? = null,
    val detectedKind: String = SmsDetectedKind.EXPENSE.name,
    val lifecycleStatus: String = SmsTxLifecycleStatus.COMPLETED.name,
    val amountPaise: Long = 0L,
    val availableBalancePaise: Long? = null,
    val merchantName: String = "",
    val counterpartyName: String? = null,
    val paymentMethod: String = PaymentMethod.UPI.name,
    val referenceId: String? = null,
    val transactionDateMillis: Long = 0L,
    val suggestedCategory: String = "Other Expenses",
    val suggestedSubcategory: String? = null,
    val categoryReason: String = "",
    val description: String = "",
    val confidenceScore: Long = 0L,
    val aiEnhanced: Boolean = false,
    val reviewStatus: String = SmsReviewStatus.AWAITING_REVIEW.name,
    val duplicateOfId: String? = null,
    val duplicateReason: String? = null,
    val linkedLedgerTxId: String? = null,
    val redactedEvidence: String? = null,
    val userCorrectedCategory: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)



