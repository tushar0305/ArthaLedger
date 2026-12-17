package com.example

import com.example.data.model.AccountType
import com.example.data.model.CategoryGroupType
import com.example.data.model.CategoryRule
import com.example.data.model.FinanceCategory
import com.example.data.model.FinancialAccount
import com.example.data.model.LedgerTransaction
import com.example.data.model.LedgerTxType
import com.example.data.model.PaymentMethod
import com.example.data.model.SmsDetectedKind
import com.example.data.model.SmsRecordingMode
import com.example.data.model.SmsReviewStatus
import com.example.data.model.SmsTransactionCandidate
import com.example.data.model.SmsTxLifecycleStatus
import com.example.domain.engine.SmsTransactionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * Comprehensive JVM unit test suite covering all 16 financial SMS extraction,
 * categorization, duplicate detection, account disambiguation, privacy redaction,
 * and automatic recording safety scenarios.
 */
class SmsTransactionEngineUnitTest {

    private val baseTimeMillis = 1795948800000L // 2026-11-30T10:40:00Z

    private val hdfcSavings = FinancialAccount(
        id = "acc_hdfc_1234",
        userId = "u1",
        name = "HDFC Bank Savings",
        accountType = AccountType.SAVINGS.name,
        manualAsset = false,
        openingBalancePaise = 10_000_000L,
        currentBalancePaise = 10_000_000L,
        maskedAccountNumber = "XX1234"
    )

    private val iciciSavings = FinancialAccount(
        id = "acc_icici_1234",
        userId = "u1",
        name = "ICICI Bank Salary",
        accountType = AccountType.SALARY.name,
        manualAsset = false,
        openingBalancePaise = 20_000_000L,
        currentBalancePaise = 20_000_000L,
        maskedAccountNumber = "XX1234"
    )

    private val sbiCard = FinancialAccount(
        id = "acc_sbi_cc_8899",
        userId = "u1",
        name = "SBI SimplyCLICK Credit Card",
        accountType = AccountType.CREDIT_CARD.name,
        manualAsset = false,
        openingBalancePaise = 0L,
        currentBalancePaise = -450_000L,
        maskedAccountNumber = "XXXX8899"
    )

    // 1. Standard Bank Debit Transaction (Spec Example)
    @Test
    fun scenario01_debitTransaction_extractsAmountMerchantDateMaskedAccountAndCategory() {
        val sms = "Your A/C XX1234 is debited by INR 2,450 towards AMAZON on 29-11-2026."
        val draft = SmsTransactionEngine.parseSms(
            sender = "VM-HDFCBK",
            body = sms,
            receivedAtMillis = baseTimeMillis,
            accounts = listOf(hdfcSavings)
        )

        assertNotNull(draft)
        draft!!
        assertEquals(245_000L, draft.amountPaise)
        assertEquals(SmsDetectedKind.EXPENSE, draft.detectedKind)
        assertEquals(SmsTxLifecycleStatus.COMPLETED, draft.lifecycleStatus)
        assertEquals("HDFC Bank", draft.bankName)
        assertEquals("1234", draft.maskedAccountDigits)
        assertTrue(draft.merchantName.equals("Amazon", ignoreCase = true))
        assertEquals("Shopping", draft.suggestedCategory)
        assertTrue(draft.confidenceScore >= 85)

        val cal = Calendar.getInstance().apply { timeInMillis = draft.transactionDateMillis }
        assertEquals(2026, cal.get(Calendar.YEAR))
        assertEquals(Calendar.NOVEMBER, cal.get(Calendar.MONTH))
        assertEquals(29, cal.get(Calendar.DAY_OF_MONTH))

        val matched = SmsTransactionEngine.matchAccount(draft.maskedAccountDigits, draft.bankName, listOf(hdfcSavings))
        assertEquals(hdfcSavings.id, matched?.id)
        assertTrue(SmsTransactionEngine.shouldAutoRecord(SmsRecordingMode.AUTOMATIC, draft, matched, null))
        assertFalse(SmsTransactionEngine.shouldAutoRecord(SmsRecordingMode.REVIEW, draft, matched, null))
    }

    // 2. Credit Transaction (Non-salary inflow + available balance separation)
    @Test
    fun scenario02_creditTransaction_separatesTransactionAmountFromAvailableBalance() {
        val sms = "HDFC Bank: Rs.15,000.50 credited to your A/c XX1234 from ROHIT VERMA on 28-11-2026 Ref 633210987654. Avl Bal: Rs.1,42,500.75"
        val draft = SmsTransactionEngine.parseSms("AD-HDFCBK", sms, baseTimeMillis)

        assertNotNull(draft)
        draft!!
        assertEquals(1_500_050L, draft.amountPaise)
        assertEquals(14_250_075L, draft.availableBalancePaise)
        assertEquals(SmsDetectedKind.INCOME, draft.detectedKind)
        assertEquals(LedgerTxType.INCOME_RECEIVED, SmsTransactionEngine.toLedgerTxType(draft.detectedKind))
        assertEquals("633210987654", draft.referenceId)
        assertEquals("1234", draft.maskedAccountDigits)
    }

    // 3. UPI Transaction (VPA / UTR extraction)
    @Test
    fun scenario03_upiTransaction_extractsUpiMethodMerchantAndUtr() {
        val sms = "Rs 640.00 debited from A/c XX1234 on 29-11-2026 to VPA swiggy@okicici via UPI Ref No 433412345678. Avl Bal Rs 22,100.00"
        val draft = SmsTransactionEngine.parseSms("JK-HDFCBK", sms, baseTimeMillis)

        assertNotNull(draft)
        draft!!
        assertEquals(64_000L, draft.amountPaise)
        assertEquals(PaymentMethod.UPI, draft.paymentMethod)
        assertEquals("433412345678", draft.referenceId)
        assertEquals(SmsDetectedKind.EXPENSE, draft.detectedKind)
        assertEquals("Food & Dining", draft.suggestedCategory)
        assertTrue(draft.merchantName.contains("Swiggy", ignoreCase = true))
    }

    // 4. Bank Transfer (NEFT/IMPS should not inflate expenses or auto-record blindly)
    @Test
    fun scenario04_bankTransfer_mapsToAccountTransferWithoutInflatingExpenses() {
        val sms = "INR 50,000 debited from your HDFC A/c XX1234 via NEFT fund transfer to A/c XX7788 Ref UTR8829102938 on 29-11-2026."
        val draft = SmsTransactionEngine.parseSms("VM-HDFCBK", sms, baseTimeMillis)

        assertNotNull(draft)
        draft!!
        assertEquals(5_000_000L, draft.amountPaise)
        assertEquals(PaymentMethod.NEFT, draft.paymentMethod)
        assertEquals(SmsDetectedKind.ACCOUNT_TRANSFER, draft.detectedKind)
        assertEquals(LedgerTxType.ACCOUNT_TRANSFER, SmsTransactionEngine.toLedgerTxType(draft.detectedKind))
        // Transfers are always routed to Review Center to pick destination account
        assertFalse(SmsTransactionEngine.shouldAutoRecord(SmsRecordingMode.AUTOMATIC, draft, hdfcSavings, null))
    }

    // 5. Credit Card Spend & Credit Card Bill Payment
    @Test
    fun scenario05_creditCardSpendAndBillPayment_handledDistinctlyWithoutDoubleCounting() {
        val spendSms = "Spent Rs. 3,299 on your SBI Credit Card ending 8899 at CROMA on 29-11-2026. Avl Limit Rs 1,20,000."
        val spendDraft = SmsTransactionEngine.parseSms("AX-SBICRD", spendSms, baseTimeMillis)
        assertNotNull(spendDraft)
        spendDraft!!
        assertEquals(329_900L, spendDraft.amountPaise)
        assertEquals(PaymentMethod.CREDIT_CARD, spendDraft.paymentMethod)
        assertEquals(SmsDetectedKind.EXPENSE, spendDraft.detectedKind)
        assertEquals("8899", spendDraft.maskedAccountDigits)
        assertEquals("Shopping", spendDraft.suggestedCategory)

        val billPaySms = "Rs. 25,000 debited from HDFC A/c XX1234 towards Credit Card Bill Payment via CRED on 29-11-2026 Ref 9988776655."
        val billDraft = SmsTransactionEngine.parseSms("VM-HDFCBK", billPaySms, baseTimeMillis)
        assertNotNull(billDraft)
        billDraft!!
        assertEquals(2_500_000L, billDraft.amountPaise)
        assertEquals(SmsDetectedKind.CREDIT_CARD_PAYMENT, billDraft.detectedKind)
        assertEquals(LedgerTxType.ACCOUNT_TRANSFER, SmsTransactionEngine.toLedgerTxType(billDraft.detectedKind))
        assertFalse(SmsTransactionEngine.shouldAutoRecord(SmsRecordingMode.AUTOMATIC, billDraft, hdfcSavings, null))
    }

    // 6. ATM Cash Withdrawal
    @Test
    fun scenario06_atmWithdrawal_mapsToCashWithdrawalTransfer() {
        val sms = "Alert: Rs 5,000 withdrawn at HDFC ATM MG ROAD from A/c XX1234 on 29-11-2026. Avl Bal Rs 45,000."
        val draft = SmsTransactionEngine.parseSms("VM-HDFCBK", sms, baseTimeMillis)

        assertNotNull(draft)
        draft!!
        assertEquals(500_000L, draft.amountPaise)
        assertEquals(PaymentMethod.ATM, draft.paymentMethod)
        assertEquals(SmsDetectedKind.CASH_WITHDRAWAL, draft.detectedKind)
        assertEquals(LedgerTxType.ACCOUNT_TRANSFER, SmsTransactionEngine.toLedgerTxType(draft.detectedKind))
        assertFalse(SmsTransactionEngine.shouldAutoRecord(SmsRecordingMode.AUTOMATIC, draft, hdfcSavings, null))
    }

    // 7. Salary Credit
    @Test
    fun scenario07_salaryCredit_categorizesAsSalaryIncome() {
        val sms = "Your ICICI Bank A/c XX1234 is credited with INR 1,45,000.00 on 30-11-2026 towards Monthly Salary from ACME TECH PVT LTD Ref NEFT20261130."
        val draft = SmsTransactionEngine.parseSms("VM-ICICIB", sms, baseTimeMillis)

        assertNotNull(draft)
        draft!!
        assertEquals(14_500_000L, draft.amountPaise)
        assertEquals(SmsDetectedKind.INCOME, draft.detectedKind)
        assertEquals("Salary", draft.suggestedCategory)
        assertEquals("ICICI Bank", draft.bankName)
        assertTrue(draft.confidenceScore >= 85)
    }

    // 8. Refund
    @Test
    fun scenario08_refund_categorizesAsRefundInflow() {
        val sms = "HDFC Bank: Refund of INR 1,299.00 from AMAZON has been credited to your A/c XX1234 on 29-11-2026 Ref RFD88990011."
        val draft = SmsTransactionEngine.parseSms("VM-HDFCBK", sms, baseTimeMillis)

        assertNotNull(draft)
        draft!!
        assertEquals(129_900L, draft.amountPaise)
        assertEquals(SmsDetectedKind.REFUND, draft.detectedKind)
        assertEquals("Refunds", draft.suggestedCategory)
        assertEquals(LedgerTxType.INCOME_RECEIVED, SmsTransactionEngine.toLedgerTxType(draft.detectedKind))
    }

    // 9. Failed Transaction
    @Test
    fun scenario09_failedTransaction_flaggedFailedAndBlockedFromAutoRecord() {
        val sms = "UPI transaction of Rs 1,850.00 from HDFC A/c XX1234 to ZOMATO failed due to insufficient balance on 29-11-2026 Ref 4455667788."
        val draft = SmsTransactionEngine.parseSms("VM-HDFCBK", sms, baseTimeMillis)

        assertNotNull(draft)
        draft!!
        assertEquals(SmsTxLifecycleStatus.FAILED, draft.lifecycleStatus)
        assertFalse(SmsTransactionEngine.shouldAutoRecord(SmsRecordingMode.AUTOMATIC, draft, hdfcSavings, null))
    }

    // 10. Reversed Transaction
    @Test
    fun scenario10_reversedTransaction_flaggedReversedAndBlockedFromAutoRecord() {
        val sms = "Your UPI payment of INR 750.00 from A/c XX1234 to UBER has been auto-reversed on 29-11-2026 Ref 7788990011."
        val draft = SmsTransactionEngine.parseSms("VM-HDFCBK", sms, baseTimeMillis)

        assertNotNull(draft)
        draft!!
        assertEquals(SmsTxLifecycleStatus.REVERSED, draft.lifecycleStatus)
        assertFalse(SmsTransactionEngine.shouldAutoRecord(SmsRecordingMode.AUTOMATIC, draft, hdfcSavings, null))
    }

    // 11. Duplicate SMS (Exact fingerprint, UTR match, and cross-format time window match)
    @Test
    fun scenario11_duplicateSms_detectedByFingerprintUtrAndWindowSignals() {
        val sms = "Your A/C XX1234 is debited by INR 2,450 towards AMAZON on 29-11-2026 Ref UTR5566778899."
        val draft1 = SmsTransactionEngine.parseSms("VM-HDFCBK", sms, baseTimeMillis)!!

        // A. Exact fingerprint duplicate against existing candidate
        val existingCandidate = SmsTransactionCandidate(
            id = "cand_1",
            userId = "u1",
            messageFingerprint = draft1.messageFingerprint,
            senderAddress = "VM-HDFCBK",
            maskedAccountDigits = "1234",
            matchedAccountId = hdfcSavings.id,
            detectedKind = draft1.detectedKind.name,
            lifecycleStatus = draft1.lifecycleStatus.name,
            amountPaise = draft1.amountPaise,
            merchantName = draft1.merchantName,
            paymentMethod = draft1.paymentMethod.name,
            referenceId = draft1.referenceId,
            transactionDateMillis = draft1.transactionDateMillis,
            suggestedCategory = draft1.suggestedCategory,
            reviewStatus = SmsReviewStatus.AWAITING_REVIEW.name
        )
        val fpDup = SmsTransactionEngine.detectDuplicate(draft1, hdfcSavings.id, emptyList(), listOf(existingCandidate))
        assertNotNull(fpDup)
        assertEquals("cand_1", fpDup?.existingId)

        // B. Different SMS format but same UTR + amount against existing ledger entry
        val rephrasedSms = "HDFC Alert: INR 2,450.00 spent on Amazon from A/C XX1234 on 29-11-2026. UTR: UTR5566778899."
        val draft2 = SmsTransactionEngine.parseSms("AD-HDFCBK", rephrasedSms, baseTimeMillis + 120_000L)!!
        val ledgerTx = LedgerTransaction(
            id = "tx_100",
            userId = "u1",
            txType = LedgerTxType.EXPENSE_PAID.name,
            amountPaise = 245_000L,
            category = "Shopping",
            dateMillis = draft1.transactionDateMillis,
            accountId = hdfcSavings.id,
            relatedEntityName = "Amazon",
            referenceId = "UTR5566778899"
        )
        val utrDup = SmsTransactionEngine.detectDuplicate(draft2, hdfcSavings.id, listOf(ledgerTx), emptyList())
        assertNotNull(utrDup)
        assertTrue(utrDup!!.isLedgerEntry)
        assertFalse(SmsTransactionEngine.shouldAutoRecord(SmsRecordingMode.AUTOMATIC, draft2, hdfcSavings, utrDup))

        // C. No UTR, different SMS format within 15 minutes with same amount + account + merchant
        val noUtrSms = "Debit Alert: Rs 2,450 debited from HDFC A/c XX1234 towards AMAZON on 29-11-2026."
        val draft3 = SmsTransactionEngine.parseSms("TX-HDFCBK", noUtrSms, baseTimeMillis + 180_000L)!!
        val ledgerNoRef = ledgerTx.copy(id = "tx_101", referenceId = null)
        val windowDup = SmsTransactionEngine.detectDuplicate(draft3, hdfcSavings.id, listOf(ledgerNoRef), emptyList())
        assertNotNull(windowDup)
        assertEquals("tx_101", windowDup?.existingId)
    }

    // 12. Unknown Account (Unrecognized last 4 digits must never auto-map or auto-record)
    @Test
    fun scenario12_unknownAccount_returnsNullMatchAndRequiresManualReview() {
        val sms = "Your Axis Bank A/c XX9090 is debited by INR 1,200 towards SWIGGY on 29-11-2026 Ref 123456789."
        val draft = SmsTransactionEngine.parseSms("VM-AXISBK", sms, baseTimeMillis)!!

        val matched = SmsTransactionEngine.matchAccount(draft.maskedAccountDigits, draft.bankName, listOf(hdfcSavings, sbiCard))
        assertNull(matched)
        assertFalse(SmsTransactionEngine.shouldAutoRecord(SmsRecordingMode.AUTOMATIC, draft, matched, null))
    }

    // 13. Custom Category Management & Merging
    @Test
    fun scenario13_customCategory_mergedCleanlyAndAppliedViaMerchantRule() {
        val customPetCategory = FinanceCategory(
            id = "usr_pet_care",
            userId = "u1",
            name = "Pet Care",
            groupType = CategoryGroupType.EXPENSE.name,
            iconKey = "pets",
            colorHex = "#00796B",
            subcategories = listOf("Vet", "Pet Food"),
            isDefault = false,
            archived = false,
            sortOrder = 99
        )
        val merged = SmsTransactionEngine.mergeCategories(listOf(customPetCategory), "u1")
        assertTrue(merged.any { it.name == "Pet Care" && !it.isDefault })
        assertTrue(merged.any { it.name == "Shopping" && it.isDefault })

        val rule = CategoryRule(
            id = "rule_pet",
            userId = "u1",
            keyword = "heads up for tails",
            category = "Pet Care",
            subcategory = "Pet Food",
            txDirection = "EXPENSE",
            active = true
        )
        val sms = "Rs 1,890 debited from HDFC A/c XX1234 towards HEADS UP FOR TAILS on 29-11-2026 via UPI Ref 765432109."
        val draft = SmsTransactionEngine.parseSms(
            sender = "VM-HDFCBK",
            body = sms,
            receivedAtMillis = baseTimeMillis,
            categories = merged,
            rules = listOf(rule)
        )!!

        assertEquals("Pet Care", draft.suggestedCategory)
        assertEquals("Pet Food", draft.suggestedSubcategory)
    }

    // 14. User-Corrected Categorization & Rule Learning
    @Test
    fun scenario14_userRuleOverridesDefaultDictionaryAndReviewMetricsSurfaceSuggestedRules() {
        // User explicitly defines Amazon -> Office Supplies (must override default "Shopping")
        val userRule = CategoryRule(
            id = "rule_amz",
            userId = "u1",
            keyword = "amazon",
            category = "Office Supplies",
            txDirection = "EXPENSE",
            active = true
        )
        val sms = "Your A/C XX1234 is debited by INR 2,450 towards AMAZON on 29-11-2026."
        val draft = SmsTransactionEngine.parseSms("VM-HDFCBK", sms, baseTimeMillis, rules = listOf(userRule))!!
        assertEquals("Office Supplies", draft.suggestedCategory)

        // Review metrics suggest rules from repeated user corrections & calculate accuracy
        val candidates = listOf(
            SmsTransactionCandidate(
                id = "c1",
                merchantName = "Blue Tokai",
                detectedKind = SmsDetectedKind.EXPENSE.name,
                suggestedCategory = "Food & Dining",
                suggestedSubcategory = "Coffee",
                reviewStatus = SmsReviewStatus.APPROVED.name,
                userCorrectedCategory = true
            ),
            SmsTransactionCandidate(
                id = "c2",
                merchantName = "Blue Tokai",
                detectedKind = SmsDetectedKind.EXPENSE.name,
                suggestedCategory = "Food & Dining",
                suggestedSubcategory = "Coffee",
                reviewStatus = SmsReviewStatus.APPROVED.name,
                userCorrectedCategory = false
            ),
            SmsTransactionCandidate(
                id = "c3",
                merchantName = "Swiggy",
                detectedKind = SmsDetectedKind.EXPENSE.name,
                suggestedCategory = "Food & Dining",
                reviewStatus = SmsReviewStatus.AUTO_RECORDED.name,
                userCorrectedCategory = false
            ),
            SmsTransactionCandidate(
                id = "c4",
                merchantName = "Zomato",
                detectedKind = SmsDetectedKind.EXPENSE.name,
                suggestedCategory = "Food & Dining",
                reviewStatus = SmsReviewStatus.AWAITING_REVIEW.name,
                matchedAccountId = null
            )
        )

        val metrics = SmsTransactionEngine.computeReviewMetrics(candidates, emptyList())
        assertEquals(4, metrics.totalDetectedCount)
        assertEquals(1, metrics.autoRecordedCount)
        assertEquals(1, metrics.awaitingReviewCount)
        assertEquals(1, metrics.unrecognizedAccountCount)
        // 2 of 3 finalized were unchanged => 66.67%
        assertEquals(66.66f, metrics.categorizationAccuracyPercent, 0.2f)
        assertTrue(metrics.suggestedRules.any { it.merchantKeyword.equals("Blue Tokai", ignoreCase = true) && it.suggestedCategory == "Food & Dining" })
    }

    // 15. Privacy Filtering (OTP / PIN / CVV / Spam / Personal SMS) & Sensitive Data Redaction
    @Test
    fun scenario15_otpPinCvvPromoAndPersonalMessages_immediatelyDroppedAndSensitiveDataRedacted() {
        val otpSms = "Your OTP for INR 2,450 debited on HDFC card XX1234 is 847291. Do not share OTP with anyone."
        val pinSms = "Your UPI PIN reset for A/c XX1234 is requested. Never share MPIN or CVV."
        val promoSms = "Congratulations! You are eligible for a pre-approved instant loan of Rs 5,00,000. Apply now!"
        val personalSms = "Hey bro, let's meet at 7pm for dinner near Indiranagar."

        assertTrue(SmsTransactionEngine.isOtpOrNoise("VM-HDFCBK", otpSms))
        assertNull(SmsTransactionEngine.parseSms("VM-HDFCBK", otpSms, baseTimeMillis))

        assertTrue(SmsTransactionEngine.isOtpOrNoise("AD-NPCIUP", pinSms))
        assertNull(SmsTransactionEngine.parseSms("AD-NPCIUP", pinSms, baseTimeMillis))

        assertTrue(SmsTransactionEngine.isOtpOrNoise("AX-BAJAJF", promoSms))
        assertNull(SmsTransactionEngine.parseSms("AX-BAJAJF", promoSms, baseTimeMillis))

        assertTrue(SmsTransactionEngine.isOtpOrNoise("+919876543210", personalSms))
        assertNull(SmsTransactionEngine.parseSms("+919876543210", personalSms, baseTimeMillis))

        val rawWithPii = "Account 50100234567890 debited Rs 500. Contact +919876543210 or user@example.com for disputes."
        val redacted = SmsTransactionEngine.redactSensitiveData(rawWithPii)
        assertFalse(redacted.contains("50100234567890"))
        assertTrue(redacted.contains("XXXX7890"))
        assertFalse(redacted.contains("9876543210"))
        assertTrue(redacted.contains("[phone]"))
        assertFalse(redacted.contains("user@example.com"))
        assertTrue(redacted.contains("[email]"))
    }

    // 16. Multiple Banks & Accounts Disambiguation (Same Last 4 Digits + Conflicting Bank Guard)
    @Test
    fun scenario16_multipleBanksAndAccounts_disambiguatesByBankNameAndBlocksConflicts() {
        val accounts = listOf(hdfcSavings, iciciSavings, sbiCard)

        // Both HDFC and ICICI end in 1234 -> bankName must disambiguate cleanly
        val matchedHdfc = SmsTransactionEngine.matchAccount("1234", "HDFC Bank", accounts)
        assertEquals(hdfcSavings.id, matchedHdfc?.id)

        val matchedIcici = SmsTransactionEngine.matchAccount("1234", "ICICI Bank", accounts)
        assertEquals(iciciSavings.id, matchedIcici?.id)

        // Ambiguous when bankName is missing and two accounts share 1234 -> must return null
        val ambiguousMatch = SmsTransactionEngine.matchAccount("1234", null, accounts)
        assertNull(ambiguousMatch)

        // Conflicting bank name against a single account ending in 8899 (Axis SMS vs SBI card) -> must return null
        val conflictingBank = SmsTransactionEngine.matchAccount("8899", "Axis Bank", listOf(sbiCard))
        assertNull(conflictingBank)

        // Matching SBI Credit Card ending 8899 succeeds
        val matchedSbi = SmsTransactionEngine.matchAccount("8899", "SBI", accounts)
        assertEquals(sbiCard.id, matchedSbi?.id)
    }

    // 17. Everyday Categories: Insurance, Rental Income, Money Lent, Money Received Back
    @Test
    fun scenario17_everydayCategories_insuranceRentalAndLendingCategoriesIncludedAndDetected() {
        val merged = SmsTransactionEngine.mergeCategories(emptyList(), "u1")
        assertTrue(merged.any { it.name == "Insurance" && it.groupType == CategoryGroupType.EXPENSE.name })
        assertTrue(merged.any { it.name == "Rental Income" && it.groupType == CategoryGroupType.INCOME.name })
        assertTrue(merged.any { it.name == "Money Lent" && it.groupType == CategoryGroupType.FINANCIAL_ACTIVITY.name })
        assertTrue(merged.any { it.name == "Money Received Back" && it.groupType == CategoryGroupType.FINANCIAL_ACTIVITY.name })

        val insuranceSms = "Your A/C XX1234 is debited by INR 14,500 towards HDFC ERGO Insurance Premium on 29-11-2026."
        val insDraft = SmsTransactionEngine.parseSms("VM-HDFCBK", insuranceSms, baseTimeMillis)!!
        assertEquals("Insurance", insDraft.suggestedCategory)

        val rentSms = "Rs. 28,000 credited to your A/c XX1234 on 01-12-2026 towards Rent Received from tenant Ref 918273645."
        val rentDraft = SmsTransactionEngine.parseSms("VM-HDFCBK", rentSms, baseTimeMillis)!!
        assertEquals("Rental Income", rentDraft.suggestedCategory)
    }
}
