package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.AccountType
import com.example.data.model.AuditLogEntry
import com.example.data.model.BorrowerProfile
import com.example.data.model.CapitalAllocation
import com.example.data.model.CapitalAllocationStatus
import com.example.data.model.CapitalDestinationType
import com.example.data.model.CapitalReturnEvent
import com.example.data.model.CapitalReturnEventType
import com.example.data.model.CapitalReturnMethod
import com.example.data.model.CapitalSourceType
import com.example.data.model.CategoryGroupType
import com.example.data.model.CategoryRule
import com.example.data.model.CompoundingFrequency
import com.example.data.model.DocumentReviewStatus
import com.example.data.model.EmiPaymentRecord
import com.example.data.model.EmiPaymentType
import com.example.data.model.EmiScheduleStatus
import com.example.data.model.FinanceCategory
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialDocument
import com.example.data.model.FinancialGoal
import com.example.data.model.FinancialObligation
import com.example.data.model.FinancialReminder
import com.example.data.model.InterestType
import com.example.data.model.LedgerTransaction
import com.example.data.model.LedgerTxType
import com.example.data.model.LendingRecord
import com.example.data.model.LendingValuation
import com.example.data.model.LoanRecord
import com.example.data.model.LoanStatus
import com.example.data.model.LoanValuation
import com.example.data.model.ObligationCategory
import com.example.data.model.ObligationFrequency
import com.example.data.model.ObligationStatus
import com.example.data.model.RatePeriod
import com.example.data.model.RepaymentAllocationType
import com.example.data.model.RepaymentFrequency
import com.example.data.model.RepaymentRecord
import com.example.data.model.RepaymentType
import com.example.data.model.SmsDetectedKind
import com.example.data.model.SmsParsedDraft
import com.example.data.model.SmsReviewStatus
import com.example.data.model.SmsTransactionCandidate
import com.example.data.model.SmsTxLifecycleStatus
import com.example.data.model.UserProfile
import com.example.domain.engine.FinanceDateUtils
import com.example.domain.engine.IndianCurrencyFormatter
import com.example.domain.engine.SmsTransactionEngine
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Unified Firestore repository backed by the provisioned named database
 * (`R.string.firestore_database_id`). Enforces fail-fast auth checks, atomic
 * multi-document ledger/balance updates, audit logging, and 1:1 parity with `firestore.rules`.
 */
class FinanceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private fun newDocId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    private fun <T> observeCollection(
        uid: String,
        collectionName: String,
        clazz: Class<T>,
        orderByField: String? = null,
        descending: Boolean = true
    ): Flow<List<T>> = flow {
        val signedUid = requireUserId()
        check(signedUid == uid) { "Signed-in user mismatch" }
        val path = "users/$uid/$collectionName"
        val baseQuery: Query = userDoc(uid).collection(collectionName).let { col ->
            if (orderByField != null) {
                col.orderBy(orderByField, if (descending) Query.Direction.DESCENDING else Query.Direction.ASCENDING)
            } else col
        }
        emitAll(
            baseQuery.snapshots()
                .map { snap -> snap.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        val signedUid = requireUserId()
        check(signedUid == uid)
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeAccounts(uid: String): Flow<List<FinancialAccount>> =
        observeCollection(uid, "accounts", FinancialAccount::class.java)

    fun observeBorrowers(uid: String): Flow<List<BorrowerProfile>> =
        observeCollection(uid, "borrowers", BorrowerProfile::class.java)

    fun observeLendings(uid: String): Flow<List<LendingRecord>> =
        observeCollection(uid, "lendings", LendingRecord::class.java)

    fun observeRepayments(uid: String): Flow<List<RepaymentRecord>> =
        observeCollection(uid, "repayments", RepaymentRecord::class.java)

    fun observeLoans(uid: String): Flow<List<LoanRecord>> =
        observeCollection(uid, "loans", LoanRecord::class.java)

    fun observeEmiPayments(uid: String): Flow<List<EmiPaymentRecord>> =
        observeCollection(uid, "emiPayments", EmiPaymentRecord::class.java)

    fun observeLedger(uid: String): Flow<List<LedgerTransaction>> =
        observeCollection(uid, "ledger", LedgerTransaction::class.java, "dateMillis", descending = true)

    fun observeGoals(uid: String): Flow<List<FinancialGoal>> =
        observeCollection(uid, "goals", FinancialGoal::class.java)

    fun observeReminders(uid: String): Flow<List<FinancialReminder>> =
        observeCollection(uid, "reminders", FinancialReminder::class.java)

    fun observeAuditLogs(uid: String): Flow<List<AuditLogEntry>> =
        observeCollection(uid, "auditLogs", AuditLogEntry::class.java, "createdAt", descending = true)

    fun observeObligations(uid: String): Flow<List<FinancialObligation>> =
        observeCollection(uid, "obligations", FinancialObligation::class.java, "dueDateMillis", descending = false)

    fun observeCategoryRules(uid: String): Flow<List<CategoryRule>> =
        observeCollection(uid, "categoryRules", CategoryRule::class.java)

    fun observeDocuments(uid: String): Flow<List<FinancialDocument>> =
        observeCollection(uid, "documents", FinancialDocument::class.java, "createdAt", descending = true)

    fun observeCapitalAllocations(uid: String): Flow<List<CapitalAllocation>> =
        observeCollection(uid, "capitalAllocations", CapitalAllocation::class.java, "allocationDateMillis", descending = true)

    fun observeCapitalReturns(uid: String): Flow<List<CapitalReturnEvent>> =
        observeCollection(uid, "capitalReturns", CapitalReturnEvent::class.java, "eventDateMillis", descending = true)

    fun observeCategories(uid: String): Flow<List<FinanceCategory>> =
        observeCollection(uid, "categories", FinanceCategory::class.java, "sortOrder", descending = false)

    fun observeSmsCandidates(uid: String): Flow<List<SmsTransactionCandidate>> =
        observeCollection(uid, "smsCandidates", SmsTransactionCandidate::class.java, "transactionDateMillis", descending = true)

    // ---- Profile & Settings ----

    suspend fun ensureUserProfileExists(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val snap = userDoc(uid).get().await()
            if (!snap.exists()) {
                val user = auth.currentUser
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to user?.displayName?.take(120),
                    "email" to user?.email?.take(200),
                    "appLockEnabled" to false,
                    "sessionTimeoutMinutes" to 15L,
                    "themeMode" to "SYSTEM",
                    "reminderLeadDays" to 3L,
                    "aiAssistantEnabled" to true,
                    "aiDataDisclosureAccepted" to false,
                    "lowBalanceAlertPaise" to 1_000_000L,
                    "notificationsEnabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                userDoc(uid).set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserSettings(
        themeMode: String? = null,
        sessionTimeoutMinutes: Long? = null,
        reminderLeadDays: Long? = null,
        appLockEnabled: Boolean? = null,
        pinHash: String? = null,
        pinSalt: String? = null,
        aiAssistantEnabled: Boolean? = null,
        aiDataDisclosureAccepted: Boolean? = null,
        lowBalanceAlertPaise: Long? = null,
        notificationsEnabled: Boolean? = null,
        smsMonitoringEnabled: Boolean? = null,
        smsRecordingMode: String? = null,
        smsPreserveEvidence: Boolean? = null,
        smsLastScanMillis: Long? = null
    ): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            themeMode?.let { updates["themeMode"] = it }
            sessionTimeoutMinutes?.let { updates["sessionTimeoutMinutes"] = it.coerceIn(1L, 120L) }
            reminderLeadDays?.let { updates["reminderLeadDays"] = it.coerceIn(0L, 30L) }
            appLockEnabled?.let { updates["appLockEnabled"] = it }
            pinHash?.let { updates["pinHash"] = it }
            pinSalt?.let { updates["pinSalt"] = it }
            aiAssistantEnabled?.let { updates["aiAssistantEnabled"] = it }
            aiDataDisclosureAccepted?.let { updates["aiDataDisclosureAccepted"] = it }
            lowBalanceAlertPaise?.let { updates["lowBalanceAlertPaise"] = it.coerceAtLeast(0L) }
            notificationsEnabled?.let { updates["notificationsEnabled"] = it }
            smsMonitoringEnabled?.let { updates["smsMonitoringEnabled"] = it }
            smsRecordingMode?.let { updates["smsRecordingMode"] = it }
            smsPreserveEvidence?.let { updates["smsPreserveEvidence"] = it }
            smsLastScanMillis?.let { updates["smsLastScanMillis"] = it.coerceAtLeast(0L) }
            userDoc(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // ---- Accounts & Manual Assets ----

    suspend fun addAccount(
        name: String,
        accountType: AccountType,
        openingBalancePaise: Long,
        rawAccountNumber: String?,
        notes: String?,
        investedCapitalPaise: Long? = null,
        fundingSourceLabel: String? = null
    ): Result<String> {
        var path = "users/unknown/accounts"
        return try {
            val uid = requireUserId()
            val trimmedName = name.trim().take(80)
            require(trimmedName.isNotEmpty()) { "Account name is required" }
            val accId = newDocId("acc")
            path = "users/$uid/accounts/$accId"
            val now = System.currentTimeMillis()
            val batch = db.batch()
            val accRef = userDoc(uid).collection("accounts").document(accId)
            val resolvedInvested = if (accountType.defaultManualAsset) {
                (investedCapitalPaise ?: openingBalancePaise).coerceAtLeast(0L)
            } else null
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "name" to trimmedName,
                "accountType" to accountType.name,
                "manualAsset" to accountType.defaultManualAsset,
                "openingBalancePaise" to openingBalancePaise,
                "currentBalancePaise" to openingBalancePaise,
                "investedCapitalPaise" to resolvedInvested,
                "realizedReturnsPaise" to if (accountType.defaultManualAsset) 0L else null,
                "fundingSourceLabel" to fundingSourceLabel?.trim()?.take(120)?.takeIf { it.isNotEmpty() },
                "maskedAccountNumber" to PinSecurityHelper.maskAccountNumber(rawAccountNumber),
                "valuationDateMillis" to now,
                "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "archived" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(accRef, payload)
            addAuditToBatch(batch, uid, "CREATE_ACCOUNT", "ACCOUNT", accId, "Added ${accountType.label}: $trimmedName (${IndianCurrencyFormatter.formatPaise(openingBalancePaise)})")
            batch.commit().await()
            Result.success(accId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateAccountValuation(
        accountId: String,
        newBalancePaise: Long,
        valuationDateMillis: Long,
        notes: String?
    ): Result<Unit> {
        var path = "users/unknown/accounts/$accountId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/accounts/$accountId"
            val batch = db.batch()
            val updates = mutableMapOf<String, Any>(
                "currentBalancePaise" to newBalancePaise,
                "valuationDateMillis" to valuationDateMillis,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            notes?.trim()?.take(500)?.let { updates["notes"] = it }
            batch.update(userDoc(uid).collection("accounts").document(accountId), updates)
            addAuditToBatch(batch, uid, "UPDATE_VALUATION", "ACCOUNT", accountId, "Updated balance/valuation to ${IndianCurrencyFormatter.formatPaise(newBalancePaise)}")
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordAccountTransfer(
        fromAccount: FinancialAccount,
        toAccount: FinancialAccount,
        amountPaise: Long,
        dateMillis: Long,
        notes: String?
    ): Result<Unit> {
        var path = "users/unknown/ledger"
        return try {
            val uid = requireUserId()
            require(amountPaise > 0L) { "Transfer amount must be positive" }
            require(fromAccount.id != toAccount.id) { "Source and destination accounts must differ" }
            val txId = newDocId("tx")
            path = "users/$uid/ledger/$txId"
            val batch = db.batch()
            batch.update(
                userDoc(uid).collection("accounts").document(fromAccount.id),
                mapOf(
                    "currentBalancePaise" to FieldValue.increment(-amountPaise),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                userDoc(uid).collection("accounts").document(toAccount.id),
                mapOf(
                    "currentBalancePaise" to FieldValue.increment(amountPaise),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val txPayload = mapOf<String, Any?>(
                "userId" to uid,
                "txType" to LedgerTxType.ACCOUNT_TRANSFER.name,
                "amountPaise" to amountPaise,
                "principalPortionPaise" to amountPaise,
                "interestPortionPaise" to 0L,
                "category" to "Internal Transfer",
                "dateMillis" to dateMillis,
                "paymentMethod" to "BANK_TRANSFER",
                "accountId" to fromAccount.id,
                "toAccountId" to toAccount.id,
                "relatedEntityName" to "${fromAccount.name} → ${toAccount.name}".take(100),
                "recurring" to false,
                "recurringDay" to 0L,
                "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(userDoc(uid).collection("ledger").document(txId), txPayload)
            addAuditToBatch(batch, uid, "ACCOUNT_TRANSFER", "LEDGER", txId, "Transferred ${IndianCurrencyFormatter.formatPaise(amountPaise)} from ${fromAccount.name} to ${toAccount.name}")
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // ---- Lending & Borrowers ----

    suspend fun addLendingRecord(
        existingBorrowerId: String?,
        borrowerName: String,
        borrowerPhone: String?,
        principalPaise: Long,
        lendingDateMillis: Long,
        paymentMethod: String,
        sourceAccountId: String?,
        interestApplicable: Boolean,
        interestRateBps: Long,
        ratePeriod: String,
        interestType: String,
        fixedInterestPaise: Long,
        compoundingFrequency: String,
        repaymentType: String,
        expectedRepaymentDateMillis: Long,
        repaymentFrequency: String,
        notes: String?,
        attachmentUri: String?,
        fundedFromLoanId: String? = null,
        fundedFromLoanName: String? = null
    ): Result<String> {
        var path = "users/unknown/lendings"
        return try {
            val uid = requireUserId()
            val cleanName = borrowerName.trim().take(80)
            require(cleanName.isNotEmpty()) { "Person name is required" }
            require(principalPaise > 0L) { "Amount lent must be greater than zero" }

            val borrowerId = existingBorrowerId?.takeIf { it.isNotBlank() } ?: newDocId("brw")
            val lendingId = newDocId("lnd")
            val txId = newDocId("tx")
            path = "users/$uid/lendings/$lendingId"

            val batch = db.batch()
            if (existingBorrowerId.isNullOrBlank()) {
                val borrowerPayload = mapOf<String, Any?>(
                    "userId" to uid,
                    "name" to cleanName,
                    "phone" to borrowerPhone?.trim()?.take(24)?.takeIf { it.isNotEmpty() },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(userDoc(uid).collection("borrowers").document(borrowerId), borrowerPayload)
            }

            val initialTerms = mapOf<String, Any>(
                "effectiveFromMillis" to lendingDateMillis,
                "interestApplicable" to interestApplicable,
                "interestRateBps" to interestRateBps,
                "ratePeriod" to ratePeriod,
                "interestType" to interestType,
                "fixedInterestPaise" to fixedInterestPaise,
                "compoundingFrequency" to compoundingFrequency,
                "reason" to "Initial lending agreement"
            )

            val lendingPayload = mapOf<String, Any?>(
                "userId" to uid,
                "borrowerId" to borrowerId,
                "borrowerName" to cleanName,
                "principalPaise" to principalPaise,
                "lendingDateMillis" to lendingDateMillis,
                "paymentMethod" to paymentMethod,
                "sourceAccountId" to sourceAccountId?.takeIf { it.isNotBlank() },
                "interestApplicable" to interestApplicable,
                "interestRateBps" to interestRateBps.coerceIn(0L, 100000L),
                "ratePeriod" to ratePeriod,
                "interestType" to interestType,
                "fixedInterestPaise" to fixedInterestPaise.coerceAtLeast(0L),
                "compoundingFrequency" to compoundingFrequency,
                "repaymentType" to repaymentType,
                "expectedRepaymentDateMillis" to expectedRepaymentDateMillis.coerceAtLeast(0L),
                "repaymentFrequency" to repaymentFrequency,
                "attachmentUri" to attachmentUri?.take(500)?.takeIf { it.isNotBlank() },
                "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "termHistory" to listOf(initialTerms),
                "statusHistory" to emptyList<Map<String, Any>>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(userDoc(uid).collection("lendings").document(lendingId), lendingPayload)

            // Debit source account if selected
            if (!sourceAccountId.isNullOrBlank()) {
                batch.update(
                    userDoc(uid).collection("accounts").document(sourceAccountId),
                    mapOf(
                        "currentBalancePaise" to FieldValue.increment(-principalPaise),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // Record in Global Ledger
            val txPayload = mapOf<String, Any?>(
                "userId" to uid,
                "txType" to LedgerTxType.MONEY_LENT.name,
                "amountPaise" to principalPaise,
                "principalPortionPaise" to principalPaise,
                "interestPortionPaise" to 0L,
                "category" to "Money Lent",
                "dateMillis" to lendingDateMillis,
                "paymentMethod" to paymentMethod,
                "accountId" to sourceAccountId?.takeIf { it.isNotBlank() },
                "relatedEntityId" to lendingId,
                "relatedEntityName" to cleanName,
                "recurring" to false,
                "recurringDay" to 0L,
                "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "attachmentUri" to attachmentUri?.take(500)?.takeIf { it.isNotBlank() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(userDoc(uid).collection("ledger").document(txId), txPayload)

            // If funded from a Loan, automatically create the CapitalAllocation lineage link
            if (!fundedFromLoanId.isNullOrBlank()) {
                val cleanLoanName = (fundedFromLoanName?.trim()?.take(120)).orEmpty().ifBlank { "Loan" }
                val allocId = newDocId("alloc")
                val annualReturnBps = when {
                    !interestApplicable -> 0L
                    ratePeriod == RatePeriod.MONTHLY.name -> (interestRateBps * 12L).coerceIn(0L, 100000L)
                    else -> interestRateBps.coerceIn(0L, 100000L)
                }
                val capReturnMethod = when {
                    !interestApplicable -> CapitalReturnMethod.NONE.name
                    interestType == InterestType.SIMPLE.name -> CapitalReturnMethod.SIMPLE_INTEREST.name
                    interestType == InterestType.COMPOUND.name -> CapitalReturnMethod.COMPOUND_INTEREST.name
                    interestType == InterestType.FIXED_TOTAL.name -> CapitalReturnMethod.FIXED_RETURN.name
                    else -> CapitalReturnMethod.ACTUAL_REALIZED.name
                }
                val allocPayload = mapOf<String, Any?>(
                    "userId" to uid,
                    "sourceType" to CapitalSourceType.LOAN.name,
                    "sourceId" to fundedFromLoanId.take(128),
                    "sourceName" to cleanLoanName,
                    "rootSourceType" to CapitalSourceType.LOAN.name,
                    "rootSourceId" to fundedFromLoanId.take(128),
                    "rootSourceName" to cleanLoanName,
                    "destinationType" to CapitalDestinationType.LENDING.name,
                    "destinationEntityId" to lendingId,
                    "destinationName" to "Lent to $cleanName".take(120),
                    "amountPaise" to principalPaise,
                    "returnedPrincipalPaise" to 0L,
                    "currentValuationPaise" to principalPaise,
                    "realizedReturnPaise" to 0L,
                    "returnMethod" to capReturnMethod,
                    "expectedReturnRateBps" to annualReturnBps,
                    "fixedExpectedReturnPaise" to if (interestType == InterestType.FIXED_TOTAL.name) fixedInterestPaise.coerceAtLeast(0L) else 0L,
                    "allocationDateMillis" to lendingDateMillis.coerceAtLeast(0L),
                    "status" to CapitalAllocationStatus.ACTIVE.name,
                    "purpose" to "Loan-funded lending to $cleanName".take(160),
                    "relatedLedgerTxId" to txId,
                    "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(userDoc(uid).collection("capitalAllocations").document(allocId), allocPayload)
            }

            addAuditToBatch(batch, uid, "CREATE_LENDING", "LENDING", lendingId, "Lent ${IndianCurrencyFormatter.formatPaise(principalPaise)} to $cleanName")
            batch.commit().await()
            Result.success(lendingId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordRepayment(
        lending: LendingRecord,
        amountPaise: Long,
        principalAllocatedPaise: Long,
        interestAllocatedPaise: Long,
        allocationType: String,
        repaymentDateMillis: Long,
        paymentMethod: String,
        targetAccountId: String?,
        referenceId: String?,
        notes: String?,
        attachmentUri: String?
    ): Result<String> {
        var path = "users/unknown/repayments"
        return try {
            val uid = requireUserId()
            require(amountPaise > 0L) { "Repayment amount must be positive" }
            val repId = newDocId("rep")
            val txId = newDocId("tx")
            path = "users/$uid/repayments/$repId"

            val batch = db.batch()
            val repPayload = mapOf<String, Any?>(
                "userId" to uid,
                "lendingId" to lending.id,
                "borrowerId" to lending.borrowerId,
                "borrowerName" to lending.borrowerName,
                "amountPaise" to amountPaise,
                "principalAllocatedPaise" to principalAllocatedPaise.coerceAtLeast(0L),
                "interestAllocatedPaise" to interestAllocatedPaise.coerceAtLeast(0L),
                "allocationType" to allocationType,
                "repaymentDateMillis" to repaymentDateMillis,
                "paymentMethod" to paymentMethod,
                "targetAccountId" to targetAccountId?.takeIf { it.isNotBlank() },
                "referenceId" to referenceId?.trim()?.take(100)?.takeIf { it.isNotEmpty() },
                "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "attachmentUri" to attachmentUri?.take(500)?.takeIf { it.isNotBlank() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(userDoc(uid).collection("repayments").document(repId), repPayload)

            if (!targetAccountId.isNullOrBlank()) {
                batch.update(
                    userDoc(uid).collection("accounts").document(targetAccountId),
                    mapOf(
                        "currentBalancePaise" to FieldValue.increment(amountPaise),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val txType = when {
                principalAllocatedPaise > 0L && interestAllocatedPaise == 0L -> LedgerTxType.PRINCIPAL_REPAID.name
                interestAllocatedPaise > 0L && principalAllocatedPaise == 0L -> LedgerTxType.INTEREST_RECEIVED.name
                else -> LedgerTxType.MONEY_RECEIVED.name
            }
            val txPayload = mapOf<String, Any?>(
                "userId" to uid,
                "txType" to txType,
                "amountPaise" to amountPaise,
                "principalPortionPaise" to principalAllocatedPaise.coerceAtLeast(0L),
                "interestPortionPaise" to interestAllocatedPaise.coerceAtLeast(0L),
                "category" to "Lending Repayment",
                "dateMillis" to repaymentDateMillis,
                "paymentMethod" to paymentMethod,
                "accountId" to targetAccountId?.takeIf { it.isNotBlank() },
                "relatedEntityId" to lending.id,
                "relatedEntityName" to lending.borrowerName,
                "referenceId" to referenceId?.trim()?.take(100)?.takeIf { it.isNotEmpty() },
                "recurring" to false,
                "recurringDay" to 0L,
                "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "attachmentUri" to attachmentUri?.take(500)?.takeIf { it.isNotBlank() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(userDoc(uid).collection("ledger").document(txId), txPayload)

            addAuditToBatch(
                batch, uid, "RECORD_REPAYMENT", "REPAYMENT", repId,
                "Received ${IndianCurrencyFormatter.formatPaise(amountPaise)} from ${lending.borrowerName} (P: ${IndianCurrencyFormatter.formatPaise(principalAllocatedPaise)}, I: ${IndianCurrencyFormatter.formatPaise(interestAllocatedPaise)})"
            )
            batch.commit().await()
            Result.success(repId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateLendingTermsWithHistory(
        lending: LendingRecord,
        effectiveFromMillis: Long,
        interestApplicable: Boolean,
        interestRateBps: Long,
        ratePeriod: String,
        interestType: String,
        fixedInterestPaise: Long,
        compoundingFrequency: String,
        reason: String
    ): Result<Unit> {
        var path = "users/unknown/lendings/${lending.id}"
        return try {
            val uid = requireUserId()
            path = "users/$uid/lendings/${lending.id}"
            val newEntry = mapOf<String, Any>(
                "effectiveFromMillis" to effectiveFromMillis,
                "interestApplicable" to interestApplicable,
                "interestRateBps" to interestRateBps,
                "ratePeriod" to ratePeriod,
                "interestType" to interestType,
                "fixedInterestPaise" to fixedInterestPaise,
                "compoundingFrequency" to compoundingFrequency,
                "reason" to reason.trim().take(200)
            )
            val updatedHistory = (lending.termHistory + newEntry).takeLast(50)
            val batch = db.batch()
            batch.update(
                userDoc(uid).collection("lendings").document(lending.id),
                mapOf(
                    "interestApplicable" to interestApplicable,
                    "interestRateBps" to interestRateBps.coerceIn(0L, 100000L),
                    "ratePeriod" to ratePeriod,
                    "interestType" to interestType,
                    "fixedInterestPaise" to fixedInterestPaise.coerceAtLeast(0L),
                    "compoundingFrequency" to compoundingFrequency,
                    "termHistory" to updatedHistory,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            addAuditToBatch(batch, uid, "UPDATE_LENDING_TERMS", "LENDING", lending.id, "Updated interest terms for ${lending.borrowerName}: ${IndianCurrencyFormatter.formatBpsAsPercent(interestRateBps)} ($interestType)")
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun overrideLendingStatus(
        lending: LendingRecord,
        newStatus: String?,
        reason: String
    ): Result<Unit> {
        var path = "users/unknown/lendings/${lending.id}"
        return try {
            val uid = requireUserId()
            path = "users/$uid/lendings/${lending.id}"
            val entry = mapOf<String, Any>(
                "timestampMillis" to System.currentTimeMillis(),
                "status" to (newStatus ?: "AUTO"),
                "reason" to reason.trim().take(250)
            )
            val updatedHistory = (lending.statusHistory + entry).takeLast(50)
            val batch = db.batch()
            batch.update(
                userDoc(uid).collection("lendings").document(lending.id),
                mapOf(
                    "manualStatusOverride" to (newStatus ?: ""),
                    "statusOverrideReason" to reason.trim().take(300),
                    "statusHistory" to updatedHistory,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            addAuditToBatch(batch, uid, "OVERRIDE_LENDING_STATUS", "LENDING", lending.id, "Status changed to ${newStatus ?: "Automatic"} for ${lending.borrowerName}: $reason")
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // ---- Loans & EMIs ----

    suspend fun addLoanRecord(
        loanName: String,
        lenderName: String,
        category: String,
        originalPrincipalPaise: Long,
        disbursementDateMillis: Long,
        interestRateBps: Long,
        interestRateType: String,
        calculationMethod: String,
        tenureMonths: Long,
        emiAmountPaise: Long,
        emiStartDateMillis: Long,
        emiDueDay: Long,
        processingFeePaise: Long,
        otherChargesPaise: Long,
        paymentAccountId: String?,
        creditDisbursementToAccount: Boolean,
        notes: String?,
        attachmentUri: String?
    ): Result<String> {
        var path = "users/unknown/loans"
        return try {
            val uid = requireUserId()
            val cleanName = loanName.trim().take(80)
            val cleanLender = lenderName.trim().take(80)
            require(cleanName.isNotEmpty() && cleanLender.isNotEmpty()) { "Loan name and lender are required" }
            require(originalPrincipalPaise > 0L && emiAmountPaise > 0L) { "Principal and EMI must be positive" }

            val loanId = newDocId("loan")
            val txId = newDocId("tx")
            path = "users/$uid/loans/$loanId"

            val batch = db.batch()
            val loanPayload = mapOf<String, Any?>(
                "userId" to uid,
                "loanName" to cleanName,
                "lenderName" to cleanLender,
                "category" to category,
                "originalPrincipalPaise" to originalPrincipalPaise,
                "disbursementDateMillis" to disbursementDateMillis,
                "interestRateBps" to interestRateBps.coerceIn(0L, 100000L),
                "interestRateType" to interestRateType,
                "calculationMethod" to calculationMethod,
                "tenureMonths" to tenureMonths.coerceIn(1L, 480L),
                "emiAmountPaise" to emiAmountPaise,
                "emiStartDateMillis" to emiStartDateMillis,
                "emiDueDay" to emiDueDay.coerceIn(1L, 31L),
                "processingFeePaise" to processingFeePaise.coerceAtLeast(0L),
                "otherChargesPaise" to otherChargesPaise.coerceAtLeast(0L),
                "paymentAccountId" to paymentAccountId?.takeIf { it.isNotBlank() },
                "status" to LoanStatus.ACTIVE.name,
                "attachmentUri" to attachmentUri?.take(500)?.takeIf { it.isNotBlank() },
                "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "modificationHistory" to emptyList<Map<String, Any>>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(userDoc(uid).collection("loans").document(loanId), loanPayload)

            if (creditDisbursementToAccount && !paymentAccountId.isNullOrBlank()) {
                val netCredit = (originalPrincipalPaise - processingFeePaise - otherChargesPaise).coerceAtLeast(0L)
                batch.update(
                    userDoc(uid).collection("accounts").document(paymentAccountId),
                    mapOf(
                        "currentBalancePaise" to FieldValue.increment(netCredit),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val txPayload = mapOf<String, Any?>(
                "userId" to uid,
                "txType" to LedgerTxType.LOAN_DISBURSED.name,
                "amountPaise" to originalPrincipalPaise,
                "principalPortionPaise" to originalPrincipalPaise,
                "interestPortionPaise" to 0L,
                "category" to "Loan Disbursement",
                "dateMillis" to disbursementDateMillis,
                "paymentMethod" to "BANK_TRANSFER",
                "accountId" to paymentAccountId?.takeIf { it.isNotBlank() },
                "relatedEntityId" to loanId,
                "relatedEntityName" to "$cleanName ($cleanLender)".take(100),
                "recurring" to false,
                "recurringDay" to 0L,
                "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(userDoc(uid).collection("ledger").document(txId), txPayload)

            addAuditToBatch(batch, uid, "CREATE_LOAN", "LOAN", loanId, "Added loan $cleanName (${IndianCurrencyFormatter.formatPaise(originalPrincipalPaise)}, EMI ${IndianCurrencyFormatter.formatPaise(emiAmountPaise)})")
            batch.commit().await()
            Result.success(loanId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordEmiPayment(
        loan: LoanRecord,
        emiNumber: Long,
        paymentType: EmiPaymentType,
        paymentDateMillis: Long,
        amountPaidPaise: Long,
        principalComponentPaise: Long,
        interestComponentPaise: Long,
        lateFeePaise: Long,
        paymentMethod: String,
        accountId: String?,
        notes: String?,
        closeLoanAfter: Boolean = false
    ): Result<String> {
        var path = "users/unknown/emiPayments"
        return try {
            val uid = requireUserId()
            val payId = newDocId("emi")
            val txId = newDocId("tx")
            path = "users/$uid/emiPayments/$payId"

            val batch = db.batch()
            val payPayload = mapOf<String, Any?>(
                "userId" to uid,
                "loanId" to loan.id,
                "loanName" to loan.loanName,
                "emiNumber" to emiNumber.coerceIn(0L, 600L),
                "paymentType" to paymentType.name,
                "paymentDateMillis" to paymentDateMillis,
                "amountPaidPaise" to amountPaidPaise.coerceAtLeast(0L),
                "principalComponentPaise" to principalComponentPaise.coerceAtLeast(0L),
                "interestComponentPaise" to interestComponentPaise.coerceAtLeast(0L),
                "lateFeePaise" to lateFeePaise.coerceAtLeast(0L),
                "paymentMethod" to paymentMethod,
                "accountId" to accountId?.takeIf { it.isNotBlank() },
                "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(userDoc(uid).collection("emiPayments").document(payId), payPayload)

            val totalOutflow = amountPaidPaise + lateFeePaise
            if (totalOutflow > 0L && !accountId.isNullOrBlank()) {
                batch.update(
                    userDoc(uid).collection("accounts").document(accountId),
                    mapOf(
                        "currentBalancePaise" to FieldValue.increment(-totalOutflow),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (totalOutflow > 0L) {
                val txType = when (paymentType) {
                    EmiPaymentType.EXTRA_PRINCIPAL, EmiPaymentType.FORECLOSURE -> LedgerTxType.PRINCIPAL_PREPAID.name
                    else -> LedgerTxType.EMI_PAID.name
                }
                val txPayload = mapOf<String, Any?>(
                    "userId" to uid,
                    "txType" to txType,
                    "amountPaise" to totalOutflow,
                    "principalPortionPaise" to principalComponentPaise.coerceAtLeast(0L),
                    "interestPortionPaise" to (interestComponentPaise + lateFeePaise).coerceAtLeast(0L),
                    "category" to "Loan EMI",
                    "dateMillis" to paymentDateMillis,
                    "paymentMethod" to paymentMethod,
                    "accountId" to accountId?.takeIf { it.isNotBlank() },
                    "relatedEntityId" to loan.id,
                    "relatedEntityName" to loan.loanName,
                    "recurring" to false,
                    "recurringDay" to 0L,
                    "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(userDoc(uid).collection("ledger").document(txId), txPayload)
            }

            if (closeLoanAfter || paymentType == EmiPaymentType.FORECLOSURE) {
                val newStatus = if (paymentType == EmiPaymentType.FORECLOSURE) LoanStatus.FORECLOSED.name else LoanStatus.CLOSED.name
                batch.update(
                    userDoc(uid).collection("loans").document(loan.id),
                    mapOf(
                        "status" to newStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            addAuditToBatch(batch, uid, "RECORD_EMI_PAYMENT", "LOAN", loan.id, "${paymentType.label} #${emiNumber} for ${loan.loanName}: ${IndianCurrencyFormatter.formatPaise(totalOutflow)}")
            batch.commit().await()
            Result.success(payId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun modifyLoanTerms(
        loan: LoanRecord,
        newRateBps: Long,
        newEmiPaise: Long,
        newDueDay: Long,
        reason: String
    ): Result<Unit> {
        var path = "users/unknown/loans/${loan.id}"
        return try {
            val uid = requireUserId()
            path = "users/$uid/loans/${loan.id}"
            val modEntry = mapOf<String, Any>(
                "timestampMillis" to System.currentTimeMillis(),
                "previousRateBps" to loan.interestRateBps,
                "newRateBps" to newRateBps,
                "previousEmiPaise" to loan.emiAmountPaise,
                "newEmiPaise" to newEmiPaise,
                "reason" to reason.trim().take(200)
            )
            val updatedHist = (loan.modificationHistory + modEntry).takeLast(50)
            val batch = db.batch()
            batch.update(
                userDoc(uid).collection("loans").document(loan.id),
                mapOf(
                    "interestRateBps" to newRateBps.coerceIn(0L, 100000L),
                    "emiAmountPaise" to newEmiPaise.coerceAtLeast(1L),
                    "emiDueDay" to newDueDay.coerceIn(1L, 31L),
                    "modificationHistory" to updatedHist,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            addAuditToBatch(batch, uid, "MODIFY_LOAN_TERMS", "LOAN", loan.id, "Modified ${loan.loanName}: Rate ${IndianCurrencyFormatter.formatBpsAsPercent(newRateBps)}, EMI ${IndianCurrencyFormatter.formatPaise(newEmiPaise)}")
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // ---- Income & Expense ----

    suspend fun addIncomeOrExpense(
        isIncome: Boolean,
        amountPaise: Long,
        category: String,
        dateMillis: Long,
        paymentMethod: String,
        accountId: String?,
        recurring: Boolean,
        recurringDay: Long,
        notes: String?,
        attachmentUri: String?
    ): Result<String> {
        var path = "users/unknown/ledger"
        return try {
            val uid = requireUserId()
            require(amountPaise > 0L) { "Amount must be greater than zero" }
            val txId = newDocId("tx")
            path = "users/$uid/ledger/$txId"
            val txType = if (isIncome) LedgerTxType.INCOME_RECEIVED.name else LedgerTxType.EXPENSE_PAID.name
            val delta = if (isIncome) amountPaise else -amountPaise

            val batch = db.batch()
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "txType" to txType,
                "amountPaise" to amountPaise,
                "principalPortionPaise" to amountPaise,
                "interestPortionPaise" to 0L,
                "category" to category.trim().take(60),
                "dateMillis" to dateMillis,
                "paymentMethod" to paymentMethod,
                "accountId" to accountId?.takeIf { it.isNotBlank() },
                "recurring" to recurring,
                "recurringDay" to recurringDay.coerceIn(0L, 31L),
                "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "attachmentUri" to attachmentUri?.take(500)?.takeIf { it.isNotBlank() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(userDoc(uid).collection("ledger").document(txId), payload)

            if (!accountId.isNullOrBlank()) {
                batch.update(
                    userDoc(uid).collection("accounts").document(accountId),
                    mapOf(
                        "currentBalancePaise" to FieldValue.increment(delta),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            addAuditToBatch(batch, uid, if (isIncome) "ADD_INCOME" else "ADD_EXPENSE", "LEDGER", txId, "${if (isIncome) "Income" else "Expense"} ($category): ${IndianCurrencyFormatter.formatPaise(amountPaise)}")
            batch.commit().await()
            Result.success(txId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun linkTransactionAsRefund(
        refundTx: LedgerTransaction,
        originalExpense: LedgerTransaction
    ): Result<Unit> {
        var path = "users/unknown/ledger/${refundTx.id}"
        return try {
            val uid = requireUserId()
            path = "users/$uid/ledger/${refundTx.id}"
            val label = originalExpense.relatedEntityName?.takeIf { it.isNotBlank() } ?: originalExpense.category
            userDoc(uid).collection("ledger").document(refundTx.id).update(
                mapOf(
                    "category" to "Refunds",
                    "relatedEntityId" to originalExpense.id.take(128),
                    "relatedEntityName" to "Refund for $label".take(100),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteLedgerTransaction(tx: LedgerTransaction): Result<Unit> {
        var path = "users/unknown/ledger/${tx.id}"
        return try {
            val uid = requireUserId()
            path = "users/$uid/ledger/${tx.id}"
            val batch = db.batch()
            batch.delete(userDoc(uid).collection("ledger").document(tx.id))
            // Reverse account balance impact for income/expense/transfer deletes so balances reconcile
            val type = LedgerTxType.fromRaw(tx.txType)
            if (type == LedgerTxType.ACCOUNT_TRANSFER) {
                if (!tx.accountId.isNullOrBlank()) {
                    batch.update(
                        userDoc(uid).collection("accounts").document(tx.accountId),
                        mapOf(
                            "currentBalancePaise" to FieldValue.increment(tx.amountPaise),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                if (!tx.toAccountId.isNullOrBlank()) {
                    batch.update(
                        userDoc(uid).collection("accounts").document(tx.toAccountId),
                        mapOf(
                            "currentBalancePaise" to FieldValue.increment(-tx.amountPaise),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            } else if (!tx.accountId.isNullOrBlank()) {
                val reverseDelta = when (type) {
                    LedgerTxType.INCOME_RECEIVED -> -tx.amountPaise
                    LedgerTxType.EXPENSE_PAID -> tx.amountPaise
                    else -> 0L
                }
                if (reverseDelta != 0L) {
                    batch.update(
                        userDoc(uid).collection("accounts").document(tx.accountId),
                        mapOf(
                            "currentBalancePaise" to FieldValue.increment(reverseDelta),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            addAuditToBatch(batch, uid, "DELETE_TRANSACTION", "LEDGER", tx.id, "Deleted ${type.label} (${tx.category}): ${IndianCurrencyFormatter.formatPaise(tx.amountPaise)}")
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ---- Financial Goals ----

    suspend fun addGoal(
        title: String,
        category: String,
        targetAmountPaise: Long,
        currentAmountPaise: Long,
        targetDateMillis: Long,
        notes: String?
    ): Result<String> {
        var path = "users/unknown/goals"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(100)
            require(cleanTitle.isNotEmpty() && targetAmountPaise > 0L) { "Goal title and target amount required" }
            val goalId = newDocId("goal")
            path = "users/$uid/goals/$goalId"
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "title" to cleanTitle,
                "category" to category,
                "targetAmountPaise" to targetAmountPaise,
                "currentAmountPaise" to currentAmountPaise.coerceAtLeast(0L),
                "targetDateMillis" to targetDateMillis,
                "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            userDoc(uid).collection("goals").document(goalId).set(payload).await()
            Result.success(goalId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateGoalProgress(goalId: String, newCurrentPaise: Long): Result<Unit> {
        var path = "users/unknown/goals/$goalId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/goals/$goalId"
            userDoc(uid).collection("goals").document(goalId).update(
                mapOf(
                    "currentAmountPaise" to newCurrentPaise.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteGoal(goalId: String): Result<Unit> {
        var path = "users/unknown/goals/$goalId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/goals/$goalId"
            userDoc(uid).collection("goals").document(goalId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ---- Reminders ----

    suspend fun addReminder(
        title: String,
        reminderType: String,
        dueDateMillis: Long,
        amountPaise: Long,
        leadDays: Long,
        relatedPersonName: String?,
        notes: String?
    ): Result<String> {
        var path = "users/unknown/reminders"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(120)
            require(cleanTitle.isNotEmpty()) { "Reminder title required" }
            val remId = newDocId("rem")
            path = "users/$uid/reminders/$remId"
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "title" to cleanTitle,
                "reminderType" to reminderType,
                "dueDateMillis" to dueDateMillis,
                "amountPaise" to amountPaise.coerceAtLeast(0L),
                "leadDays" to leadDays.coerceIn(0L, 30L),
                "relatedPersonName" to relatedPersonName?.trim()?.take(100)?.takeIf { it.isNotEmpty() },
                "completed" to false,
                "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            userDoc(uid).collection("reminders").document(remId).set(payload).await()
            Result.success(remId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleReminderCompleted(reminderId: String, completed: Boolean): Result<Unit> {
        var path = "users/unknown/reminders/$reminderId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/reminders/$reminderId"
            userDoc(uid).collection("reminders").document(reminderId).update(
                mapOf(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteReminder(reminderId: String): Result<Unit> {
        var path = "users/unknown/reminders/$reminderId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/reminders/$reminderId"
            userDoc(uid).collection("reminders").document(reminderId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ---- Bills & Financial Obligations ----

    suspend fun addObligation(
        name: String,
        category: ObligationCategory,
        amountPaise: Long,
        estimatedAmount: Boolean,
        dueDateMillis: Long,
        frequency: ObligationFrequency,
        paymentAccountId: String?,
        leadDays: Long,
        autoDetected: Boolean,
        notes: String?
    ): Result<String> {
        var path = "users/unknown/obligations"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(120)
            require(cleanName.isNotEmpty()) { "Obligation name is required" }
            val obId = newDocId("obl")
            path = "users/$uid/obligations/$obId"
            val batch = db.batch()
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "name" to cleanName,
                "category" to category.name,
                "amountPaise" to amountPaise.coerceAtLeast(0L),
                "estimatedAmount" to estimatedAmount,
                "dueDateMillis" to dueDateMillis.coerceAtLeast(0L),
                "frequency" to frequency.name,
                "paymentAccountId" to paymentAccountId?.takeIf { it.isNotBlank() },
                "status" to ObligationStatus.UPCOMING.name,
                "leadDays" to leadDays.coerceIn(0L, 30L),
                "autoDetected" to autoDetected,
                "paymentHistory" to emptyList<Map<String, Any>>(),
                "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(userDoc(uid).collection("obligations").document(obId), payload)
            addAuditToBatch(batch, uid, "CREATE_OBLIGATION", "OBLIGATION", obId, "Added obligation $cleanName (${IndianCurrencyFormatter.formatPaise(amountPaise)}, ${frequency.label})")
            batch.commit().await()
            Result.success(obId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Explicit user-confirmed payment of a bill/obligation.
     * Atomically records payment history, creates a ledger expense entry, adjusts account balance,
     * advances next due date for recurring obligations, and logs an audit entry.
     */
    suspend fun confirmObligationPaid(
        obligation: FinancialObligation,
        paidAmountPaise: Long,
        paidDateMillis: Long,
        accountId: String?,
        notes: String?
    ): Result<Unit> {
        var path = "users/unknown/obligations/${obligation.id}"
        return try {
            val uid = requireUserId()
            require(paidAmountPaise > 0L) { "Payment amount must be positive" }
            path = "users/$uid/obligations/${obligation.id}"

            val freq = ObligationFrequency.fromRaw(obligation.frequency)
            val newHistoryEntry = mapOf<String, Any>(
                "paidDateMillis" to paidDateMillis,
                "amountPaise" to paidAmountPaise,
                "accountId" to (accountId ?: ""),
                "notes" to (notes?.trim()?.take(200) ?: "")
            )
            val updatedHistory = (obligation.paymentHistory + newHistoryEntry).takeLast(100)
            val nextDue = if (freq.monthsInterval > 0) {
                FinanceDateUtils.addMonths(obligation.dueDateMillis.takeIf { it > 0L } ?: paidDateMillis, freq.monthsInterval)
            } else {
                obligation.dueDateMillis
            }
            val nextStatus = if (freq.monthsInterval > 0) ObligationStatus.UPCOMING.name else ObligationStatus.PAID.name

            val txId = newDocId("tx")
            val expenseCategory = when (ObligationCategory.fromRaw(obligation.category)) {
                ObligationCategory.SUBSCRIPTION -> "Subscriptions"
                ObligationCategory.RENT -> "Housing"
                ObligationCategory.ELECTRICITY, ObligationCategory.INTERNET, ObligationCategory.MOBILE -> "Utilities"
                ObligationCategory.LOAN_EMI -> "Loan Payments"
                ObligationCategory.INSURANCE -> "Healthcare"
                else -> "Other"
            }

            val batch = db.batch()
            batch.update(
                userDoc(uid).collection("obligations").document(obligation.id),
                mapOf(
                    "status" to nextStatus,
                    "dueDateMillis" to nextDue,
                    "amountPaise" to paidAmountPaise,
                    "paymentAccountId" to (accountId?.takeIf { it.isNotBlank() } ?: obligation.paymentAccountId ?: ""),
                    "paymentHistory" to updatedHistory,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val txPayload = mapOf<String, Any?>(
                "userId" to uid,
                "txType" to LedgerTxType.EXPENSE_PAID.name,
                "amountPaise" to paidAmountPaise,
                "principalPortionPaise" to paidAmountPaise,
                "interestPortionPaise" to 0L,
                "category" to expenseCategory,
                "dateMillis" to paidDateMillis,
                "paymentMethod" to "UPI",
                "accountId" to accountId?.takeIf { it.isNotBlank() },
                "relatedEntityId" to obligation.id,
                "relatedEntityName" to "Bill: ${obligation.name}".take(100),
                "recurring" to (freq.monthsInterval > 0),
                "recurringDay" to 0L,
                "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(userDoc(uid).collection("ledger").document(txId), txPayload)

            if (!accountId.isNullOrBlank()) {
                batch.update(
                    userDoc(uid).collection("accounts").document(accountId),
                    mapOf(
                        "currentBalancePaise" to FieldValue.increment(-paidAmountPaise),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            addAuditToBatch(batch, uid, "CONFIRM_OBLIGATION_PAID", "OBLIGATION", obligation.id, "Confirmed payment of ${obligation.name}: ${IndianCurrencyFormatter.formatPaise(paidAmountPaise)}")
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateObligationStatus(obligationId: String, status: ObligationStatus): Result<Unit> {
        var path = "users/unknown/obligations/$obligationId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/obligations/$obligationId"
            userDoc(uid).collection("obligations").document(obligationId).update(
                mapOf(
                    "status" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteObligation(obligationId: String): Result<Unit> {
        var path = "users/unknown/obligations/$obligationId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/obligations/$obligationId"
            userDoc(uid).collection("obligations").document(obligationId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ---- Learned Category Rules ----

    suspend fun saveCategoryRule(
        keyword: String,
        category: String,
        txDirection: String,
        existingRuleId: String? = null,
        existingMatchCount: Long = 0L,
        subcategory: String? = null,
        matchField: String = "ANY",
        ruleSource: String = "USER"
    ): Result<String> {
        var path = "users/unknown/categoryRules"
        return try {
            val uid = requireUserId()
            val cleanKw = keyword.trim().lowercase().take(80)
            require(cleanKw.length >= 2) { "Rule keyword must be at least 2 characters" }
            val ruleId = existingRuleId?.takeIf { it.isNotBlank() } ?: newDocId("rule")
            path = "users/$uid/categoryRules/$ruleId"
            val cleanSub = subcategory?.trim()?.take(60)?.takeIf { it.isNotEmpty() }
            if (!existingRuleId.isNullOrBlank()) {
                val updates = mutableMapOf<String, Any>(
                    "keyword" to cleanKw,
                    "category" to category.trim().take(60),
                    "txDirection" to txDirection,
                    "matchField" to matchField.take(24),
                    "ruleSource" to ruleSource.take(24),
                    "matchCount" to (existingMatchCount + 1L),
                    "active" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanSub != null) updates["subcategory"] = cleanSub
                userDoc(uid).collection("categoryRules").document(ruleId).update(updates).await()
            } else {
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "keyword" to cleanKw,
                    "category" to category.trim().take(60),
                    "subcategory" to cleanSub,
                    "txDirection" to txDirection,
                    "matchField" to matchField.take(24),
                    "ruleSource" to ruleSource.take(24),
                    "matchCount" to 1L,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                userDoc(uid).collection("categoryRules").document(ruleId).set(payload).await()
            }
            Result.success(ruleId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCategoryRule(ruleId: String): Result<Unit> {
        var path = "users/unknown/categoryRules/$ruleId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/categoryRules/$ruleId"
            userDoc(uid).collection("categoryRules").document(ruleId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ---- Financial Documents & AI Audit Trail ----

    suspend fun saveFinancialDocument(
        title: String,
        docType: String,
        fileUri: String?,
        mimeType: String?,
        extractedSummary: String?,
        extractedAmountPaise: Long,
        extractedDateMillis: Long,
        extractedDueDateMillis: Long,
        extractedRateBps: Long,
        extractedEmiPaise: Long,
        extractedCounterparty: String?,
        extractedCategory: String?,
        reviewStatus: DocumentReviewStatus,
        linkedEntityType: String?,
        linkedEntityId: String?,
        notes: String?
    ): Result<String> {
        var path = "users/unknown/documents"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(160)
            require(cleanTitle.isNotEmpty()) { "Document title is required" }
            val docId = newDocId("doc")
            path = "users/$uid/documents/$docId"
            val batch = db.batch()
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "title" to cleanTitle,
                "docType" to docType,
                "fileUri" to fileUri?.take(500)?.takeIf { it.isNotBlank() },
                "mimeType" to mimeType?.take(100)?.takeIf { it.isNotBlank() },
                "extractedSummary" to extractedSummary?.take(1000)?.takeIf { it.isNotBlank() },
                "extractedAmountPaise" to extractedAmountPaise.coerceAtLeast(0L),
                "extractedDateMillis" to extractedDateMillis.coerceAtLeast(0L),
                "extractedDueDateMillis" to extractedDueDateMillis.coerceAtLeast(0L),
                "extractedRateBps" to extractedRateBps.coerceIn(0L, 100000L),
                "extractedEmiPaise" to extractedEmiPaise.coerceAtLeast(0L),
                "extractedCounterparty" to extractedCounterparty?.trim()?.take(120)?.takeIf { it.isNotEmpty() },
                "extractedCategory" to extractedCategory?.trim()?.take(60)?.takeIf { it.isNotEmpty() },
                "reviewStatus" to reviewStatus.name,
                "linkedEntityType" to linkedEntityType?.take(40)?.takeIf { it.isNotBlank() },
                "linkedEntityId" to linkedEntityId?.take(128)?.takeIf { it.isNotBlank() },
                "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(userDoc(uid).collection("documents").document(docId), payload)
            addAuditToBatch(batch, uid, "SAVE_DOCUMENT", "DOCUMENT", docId, "Saved reviewed document '$cleanTitle' (${reviewStatus.label})")
            batch.commit().await()
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDocument(docId: String): Result<Unit> {
        var path = "users/unknown/documents/$docId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/documents/$docId"
            userDoc(uid).collection("documents").document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun logAiAuditEvent(action: String, entityType: String, entityId: String, summary: String): Result<Unit> {
        var path = "users/unknown/auditLogs"
        return try {
            val uid = requireUserId()
            val logId = newDocId("log")
            path = "users/$uid/auditLogs/$logId"
            val payload = mapOf(
                "userId" to uid,
                "action" to action.take(80),
                "entityType" to entityType.take(60),
                "entityId" to entityId.take(128),
                "summary" to summary.take(400),
                "createdAt" to FieldValue.serverTimestamp()
            )
            userDoc(uid).collection("auditLogs").document(logId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // ---- Capital Allocations, Multi-Hop Lineage & Return Events ----

    suspend fun addCapitalAllocation(
        sourceType: CapitalSourceType,
        sourceId: String,
        sourceName: String,
        parentAllocation: CapitalAllocation? = null,
        destinationType: CapitalDestinationType,
        destinationEntityId: String?,
        destinationName: String,
        amountPaise: Long,
        returnMethod: CapitalReturnMethod,
        expectedReturnRateBps: Long,
        fixedExpectedReturnPaise: Long,
        allocationDateMillis: Long,
        purpose: String,
        notes: String?,
        moveCashFromAccount: FinancialAccount? = null,
        moveCashToAccount: FinancialAccount? = null
    ): Result<String> {
        var path = "users/unknown/capitalAllocations"
        return try {
            val uid = requireUserId()
            require(amountPaise > 0L) { "Allocation amount must be positive" }
            val cleanDestName = destinationName.trim().take(120)
            require(cleanDestName.isNotEmpty()) { "Destination name is required" }

            // Guard against negative account balance if moving cash out of a liquid account
            if (moveCashFromAccount != null && !moveCashFromAccount.manualAsset && moveCashFromAccount.currentBalancePaise < amountPaise) {
                throw IllegalArgumentException(
                    "Insufficient balance in ${moveCashFromAccount.name} (${IndianCurrencyFormatter.formatPaise(moveCashFromAccount.currentBalancePaise)})"
                )
            }

            val allocId = newDocId("alloc")
            path = "users/$uid/capitalAllocations/$allocId"
            val batch = db.batch()

            val resolvedRootType = parentAllocation?.rootSourceType ?: sourceType.name
            val resolvedRootId = parentAllocation?.rootSourceId?.ifBlank { sourceId } ?: sourceId.trim().take(128).ifEmpty { "OWN_CAPITAL" }
            val resolvedRootName = parentAllocation?.rootSourceName?.ifBlank { sourceName } ?: sourceName.trim().take(120).ifEmpty { sourceType.label }

            var ledgerTxId: String? = null
            if (moveCashFromAccount != null && moveCashToAccount != null && moveCashFromAccount.id != moveCashToAccount.id) {
                ledgerTxId = newDocId("tx")
                batch.update(
                    userDoc(uid).collection("accounts").document(moveCashFromAccount.id),
                    mapOf(
                        "currentBalancePaise" to FieldValue.increment(-amountPaise),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val destUpdates = mutableMapOf<String, Any>(
                    "currentBalancePaise" to FieldValue.increment(amountPaise),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (moveCashToAccount.manualAsset) {
                    destUpdates["investedCapitalPaise"] = FieldValue.increment(amountPaise)
                    destUpdates["fundingSourceLabel"] = resolvedRootName.take(120)
                }
                batch.update(userDoc(uid).collection("accounts").document(moveCashToAccount.id), destUpdates)
                // Always log capital movement as ACCOUNT_TRANSFER so it NEVER inflates income/expenses!
                val txPayload = mapOf<String, Any?>(
                    "userId" to uid,
                    "txType" to LedgerTxType.ACCOUNT_TRANSFER.name,
                    "amountPaise" to amountPaise,
                    "principalPortionPaise" to amountPaise,
                    "interestPortionPaise" to 0L,
                    "category" to "Capital Allocation",
                    "dateMillis" to allocationDateMillis.coerceAtLeast(0L),
                    "paymentMethod" to "BANK_TRANSFER",
                    "accountId" to moveCashFromAccount.id,
                    "toAccountId" to moveCashToAccount.id,
                    "relatedEntityId" to allocId,
                    "relatedEntityName" to cleanDestName.take(100),
                    "recurring" to false,
                    "recurringDay" to 0L,
                    "notes" to "Capital flow: $resolvedRootName → $cleanDestName".take(500),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(userDoc(uid).collection("ledger").document(ledgerTxId), txPayload)
            }

            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "sourceType" to (if (parentAllocation != null) CapitalSourceType.ALLOCATION_RECYCLE.name else sourceType.name),
                "sourceId" to (parentAllocation?.id ?: sourceId.trim().take(128).ifEmpty { "OWN_CAPITAL" }),
                "sourceName" to (parentAllocation?.destinationName ?: sourceName.trim().take(120).ifEmpty { sourceType.label }),
                "rootSourceType" to resolvedRootType,
                "rootSourceId" to resolvedRootId,
                "rootSourceName" to resolvedRootName,
                "parentAllocationId" to parentAllocation?.id?.take(128),
                "destinationType" to destinationType.name,
                "destinationEntityId" to destinationEntityId?.trim()?.take(128)?.takeIf { it.isNotEmpty() },
                "destinationName" to cleanDestName,
                "amountPaise" to amountPaise,
                "returnedPrincipalPaise" to 0L,
                "currentValuationPaise" to amountPaise,
                "realizedReturnPaise" to 0L,
                "returnMethod" to returnMethod.name,
                "expectedReturnRateBps" to expectedReturnRateBps.coerceIn(0L, 100000L),
                "fixedExpectedReturnPaise" to fixedExpectedReturnPaise.coerceAtLeast(0L),
                "allocationDateMillis" to allocationDateMillis.coerceAtLeast(0L),
                "status" to CapitalAllocationStatus.ACTIVE.name,
                "purpose" to purpose.trim().take(160).ifEmpty { "${destinationType.shortLabel}: $cleanDestName".take(160) },
                "relatedLedgerTxId" to ledgerTxId,
                "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            batch.set(userDoc(uid).collection("capitalAllocations").document(allocId), payload)
            addAuditToBatch(
                batch,
                uid,
                "CREATE_CAPITAL_ALLOCATION",
                "CAPITAL_ALLOCATION",
                allocId,
                "Allocated ${IndianCurrencyFormatter.formatPaise(amountPaise)} from $resolvedRootName to $cleanDestName (${destinationType.shortLabel})"
            )
            batch.commit().await()
            Result.success(allocId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordCapitalReturnEvent(
        allocation: CapitalAllocation,
        eventType: CapitalReturnEventType,
        amountPaise: Long,
        principalPortionPaise: Long,
        returnPortionPaise: Long,
        newValuationPaise: Long? = null,
        eventDateMillis: Long,
        targetAccount: FinancialAccount? = null,
        targetLoan: LoanRecord? = null,
        nextEmiNumber: Long = 1L,
        emiPrincipalSplitPaise: Long = 0L,
        emiInterestSplitPaise: Long = 0L,
        reinvestDestType: CapitalDestinationType? = null,
        reinvestDestName: String? = null,
        reinvestExpectedRateBps: Long = 0L,
        notes: String? = null
    ): Result<String> {
        var path = "users/unknown/capitalReturns"
        return try {
            val uid = requireUserId()
            require(amountPaise >= 0L) { "Amount cannot be negative" }
            if (eventType != CapitalReturnEventType.VALUATION_UPDATE) {
                require(amountPaise > 0L) { "Event amount must be positive" }
            }
            val eventId = newDocId("cret")
            path = "users/$uid/capitalReturns/$eventId"
            val batch = db.batch()
            val allocRef = userDoc(uid).collection("capitalAllocations").document(allocation.id)

            val eventPayload = mapOf<String, Any?>(
                "userId" to uid,
                "allocationId" to allocation.id,
                "eventType" to eventType.name,
                "amountPaise" to amountPaise,
                "principalPortionPaise" to principalPortionPaise.coerceAtLeast(0L),
                "returnPortionPaise" to returnPortionPaise,
                "eventDateMillis" to eventDateMillis.coerceAtLeast(0L),
                "targetAccountId" to targetAccount?.id?.take(128),
                "targetLoanId" to targetLoan?.id?.take(128),
                "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(userDoc(uid).collection("capitalReturns").document(eventId), eventPayload)

            val allocUpdates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())

            when (eventType) {
                CapitalReturnEventType.RETURN_RECEIVED -> {
                    val realizedDelta = if (returnPortionPaise != 0L) returnPortionPaise else amountPaise
                    allocUpdates["realizedReturnPaise"] = FieldValue.increment(realizedDelta)
                    if (targetAccount != null) {
                        batch.update(
                            userDoc(uid).collection("accounts").document(targetAccount.id),
                            mapOf(
                                "currentBalancePaise" to FieldValue.increment(amountPaise),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    // Log realized profit/dividend as INCOME_RECEIVED (never principal!)
                    val txId = newDocId("tx")
                    batch.set(
                        userDoc(uid).collection("ledger").document(txId),
                        mapOf<String, Any?>(
                            "userId" to uid,
                            "txType" to LedgerTxType.INCOME_RECEIVED.name,
                            "amountPaise" to amountPaise,
                            "principalPortionPaise" to 0L,
                            "interestPortionPaise" to amountPaise,
                            "category" to "Investment Returns",
                            "dateMillis" to eventDateMillis.coerceAtLeast(0L),
                            "paymentMethod" to "BANK_TRANSFER",
                            "accountId" to targetAccount?.id,
                            "relatedEntityId" to allocation.id,
                            "relatedEntityName" to allocation.destinationName.take(100),
                            "recurring" to false,
                            "recurringDay" to 0L,
                            "notes" to (notes?.take(400) ?: "Realized return from ${allocation.destinationName}"),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null }
                    )
                }

                CapitalReturnEventType.PRINCIPAL_LIQUIDATION -> {
                    val principalBack = principalPortionPaise.coerceAtLeast(0L)
                    val newReturned = (allocation.returnedPrincipalPaise + principalBack).coerceAtMost(allocation.amountPaise)
                    val remaining = (allocation.amountPaise - newReturned).coerceAtLeast(0L)
                    allocUpdates["returnedPrincipalPaise"] = newReturned
                    allocUpdates["currentValuationPaise"] = remaining
                    allocUpdates["status"] = if (remaining == 0L) {
                        CapitalAllocationStatus.CLOSED.name
                    } else {
                        CapitalAllocationStatus.PARTIALLY_RETURNED.name
                    }
                    if (returnPortionPaise != 0L) {
                        allocUpdates["realizedReturnPaise"] = FieldValue.increment(returnPortionPaise)
                    }
                    if (targetAccount != null) {
                        batch.update(
                            userDoc(uid).collection("accounts").document(targetAccount.id),
                            mapOf(
                                "currentBalancePaise" to FieldValue.increment(amountPaise),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        // Principal return is an ACCOUNT_TRANSFER, never fake income!
                        val txId = newDocId("tx")
                        batch.set(
                            userDoc(uid).collection("ledger").document(txId),
                            mapOf<String, Any?>(
                                "userId" to uid,
                                "txType" to LedgerTxType.ACCOUNT_TRANSFER.name,
                                "amountPaise" to amountPaise,
                                "principalPortionPaise" to principalBack,
                                "interestPortionPaise" to returnPortionPaise.coerceAtLeast(0L),
                                "category" to "Capital Liquidation",
                                "dateMillis" to eventDateMillis.coerceAtLeast(0L),
                                "paymentMethod" to "BANK_TRANSFER",
                                "toAccountId" to targetAccount.id,
                                "relatedEntityId" to allocation.id,
                                "relatedEntityName" to allocation.destinationName.take(100),
                                "recurring" to false,
                                "recurringDay" to 0L,
                                "notes" to (notes?.take(400) ?: "Liquidated capital from ${allocation.destinationName}"),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            ).filterValues { it != null }
                        )
                    }
                }

                CapitalReturnEventType.CAPITAL_CONTRIBUTION -> {
                    if (targetAccount != null && !targetAccount.manualAsset && targetAccount.currentBalancePaise < amountPaise) {
                        throw IllegalArgumentException("Insufficient balance in ${targetAccount.name}")
                    }
                    allocUpdates["amountPaise"] = allocation.amountPaise + amountPaise
                    allocUpdates["currentValuationPaise"] = (allocation.currentValuationPaise + amountPaise).coerceAtLeast(0L)
                    if (targetAccount != null) {
                        batch.update(
                            userDoc(uid).collection("accounts").document(targetAccount.id),
                            mapOf(
                                "currentBalancePaise" to FieldValue.increment(-amountPaise),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                CapitalReturnEventType.VALUATION_UPDATE -> {
                    val updatedVal = (newValuationPaise ?: amountPaise).coerceAtLeast(0L)
                    allocUpdates["currentValuationPaise"] = updatedVal
                    // Note: Valuation update NEVER changes bank liquidity or logs cash income!
                    if (!allocation.destinationEntityId.isNullOrBlank()) {
                        // Also keep linked manual asset valuation in sync if caller passes an asset account
                        if (targetAccount != null && targetAccount.id == allocation.destinationEntityId && targetAccount.manualAsset) {
                            batch.update(
                                userDoc(uid).collection("accounts").document(targetAccount.id),
                                mapOf(
                                    "currentBalancePaise" to updatedVal,
                                    "valuationDateMillis" to eventDateMillis.coerceAtLeast(0L),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }
                }

                CapitalReturnEventType.EMI_FUNDED_FROM_RETURN -> {
                    val realizedDelta = if (returnPortionPaise != 0L) returnPortionPaise else amountPaise
                    allocUpdates["realizedReturnPaise"] = FieldValue.increment(realizedDelta)
                    if (targetLoan != null) {
                        val emiId = newDocId("emi")
                        val pComp = emiPrincipalSplitPaise.coerceIn(0L, amountPaise)
                        val iComp = emiInterestSplitPaise.coerceIn(0L, amountPaise - pComp)
                        batch.set(
                            userDoc(uid).collection("emiPayments").document(emiId),
                            mapOf<String, Any?>(
                                "userId" to uid,
                                "loanId" to targetLoan.id,
                                "loanName" to targetLoan.loanName.take(80),
                                "emiNumber" to nextEmiNumber.coerceIn(0L, 600L),
                                "paymentType" to EmiPaymentType.REGULAR_EMI.name,
                                "paymentDateMillis" to eventDateMillis.coerceAtLeast(0L),
                                "amountPaidPaise" to amountPaise,
                                "principalComponentPaise" to pComp,
                                "interestComponentPaise" to iComp,
                                "lateFeePaise" to 0L,
                                "paymentMethod" to "BANK_TRANSFER",
                                "notes" to "Funded directly from ${allocation.destinationName} returns".take(500),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            ).filterValues { it != null }
                        )
                        val txId = newDocId("tx")
                        batch.set(
                            userDoc(uid).collection("ledger").document(txId),
                            mapOf<String, Any?>(
                                "userId" to uid,
                                "txType" to LedgerTxType.EMI_PAID.name,
                                "amountPaise" to amountPaise,
                                "principalPortionPaise" to pComp,
                                "interestPortionPaise" to iComp,
                                "category" to "Loan EMI",
                                "dateMillis" to eventDateMillis.coerceAtLeast(0L),
                                "paymentMethod" to "BANK_TRANSFER",
                                "relatedEntityId" to targetLoan.id,
                                "relatedEntityName" to targetLoan.loanName.take(100),
                                "recurring" to false,
                                "recurringDay" to 0L,
                                "notes" to "EMI funded from ${allocation.destinationName} return".take(500),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            ).filterValues { it != null }
                        )
                    }
                }

                CapitalReturnEventType.REINVESTMENT -> {
                    val childDestType = reinvestDestType ?: CapitalDestinationType.INVESTMENT
                    val childDestName = (reinvestDestName?.trim()?.take(120)).orEmpty().ifBlank { "Reinvested Capital" }
                    val childId = newDocId("alloc")
                    val childPayload = mapOf<String, Any?>(
                        "userId" to uid,
                        "sourceType" to CapitalSourceType.ALLOCATION_RECYCLE.name,
                        "sourceId" to allocation.id,
                        "sourceName" to allocation.destinationName.take(120),
                        "rootSourceType" to allocation.rootSourceType,
                        "rootSourceId" to allocation.rootSourceId,
                        "rootSourceName" to allocation.rootSourceName,
                        "parentAllocationId" to allocation.id,
                        "destinationType" to childDestType.name,
                        "destinationName" to childDestName,
                        "amountPaise" to amountPaise,
                        "returnedPrincipalPaise" to 0L,
                        "currentValuationPaise" to amountPaise,
                        "realizedReturnPaise" to 0L,
                        "returnMethod" to if (reinvestExpectedRateBps > 0L) CapitalReturnMethod.SIMPLE_INTEREST.name else CapitalReturnMethod.ACTUAL_REALIZED.name,
                        "expectedReturnRateBps" to reinvestExpectedRateBps.coerceIn(0L, 100000L),
                        "fixedExpectedReturnPaise" to 0L,
                        "allocationDateMillis" to eventDateMillis.coerceAtLeast(0L),
                        "status" to CapitalAllocationStatus.ACTIVE.name,
                        "purpose" to "Chained from ${allocation.destinationName} (${allocation.rootSourceName})".take(160),
                        "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    batch.set(userDoc(uid).collection("capitalAllocations").document(childId), childPayload)
                    if (amountPaise >= (allocation.amountPaise - allocation.returnedPrincipalPaise)) {
                        allocUpdates["status"] = CapitalAllocationStatus.RECYCLED.name
                    }
                }
            }

            batch.update(allocRef, allocUpdates)
            addAuditToBatch(
                batch,
                uid,
                "CAPITAL_EVENT_${eventType.name}",
                "CAPITAL_ALLOCATION",
                allocation.id,
                "${eventType.label}: ${IndianCurrencyFormatter.formatPaise(amountPaise)} on ${allocation.destinationName}"
            )
            batch.commit().await()
            Result.success(eventId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCapitalAllocation(allocationId: String): Result<Unit> {
        var path = "users/unknown/capitalAllocations/$allocationId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/capitalAllocations/$allocationId"
            val batch = db.batch()
            batch.delete(userDoc(uid).collection("capitalAllocations").document(allocationId))
            addAuditToBatch(batch, uid, "DELETE_CAPITAL_ALLOCATION", "CAPITAL_ALLOCATION", allocationId, "Deleted capital allocation $allocationId")
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ---- Flexible Categories & SMS Auto-Tracking ----

    suspend fun saveCategory(
        existingId: String?,
        name: String,
        groupType: CategoryGroupType,
        iconKey: String,
        colorHex: String,
        subcategories: List<String>,
        isDefault: Boolean = false,
        archived: Boolean = false,
        sortOrder: Long = 50L
    ): Result<String> {
        var path = "users/unknown/categories"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(60)
            require(cleanName.isNotEmpty()) { "Category name is required" }
            val cleanSubs = subcategories.map { it.trim().take(40) }.filter { it.isNotEmpty() }.distinct().take(30)
            val catId = existingId?.takeIf { it.isNotBlank() } ?: newDocId("cat")
            path = "users/$uid/categories/$catId"
            val docRef = userDoc(uid).collection("categories").document(catId)
            val snap = if (!existingId.isNullOrBlank()) docRef.get().await() else null
            if (snap != null && snap.exists()) {
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "groupType" to groupType.name,
                        "iconKey" to iconKey.trim().take(40).ifEmpty { "category" },
                        "colorHex" to colorHex.trim().take(12).ifEmpty { "#0F766E" },
                        "subcategories" to cleanSubs,
                        "isDefault" to isDefault,
                        "archived" to archived,
                        "sortOrder" to sortOrder.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "name" to cleanName,
                    "groupType" to groupType.name,
                    "iconKey" to iconKey.trim().take(40).ifEmpty { "category" },
                    "colorHex" to colorHex.trim().take(12).ifEmpty { "#0F766E" },
                    "subcategories" to cleanSubs,
                    "isDefault" to isDefault,
                    "archived" to archived,
                    "sortOrder" to sortOrder.coerceAtLeast(0L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(catId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCategory(categoryId: String): Result<Unit> {
        var path = "users/unknown/categories/$categoryId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/categories/$categoryId"
            userDoc(uid).collection("categories").document(categoryId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun recordSmsCandidate(
        draft: SmsParsedDraft,
        matchedAccount: FinancialAccount?,
        reviewStatus: SmsReviewStatus,
        duplicateOfId: String? = null,
        duplicateReason: String? = null,
        aiEnhanced: Boolean = false,
        preserveEvidence: Boolean = false,
        autoRecordToLedger: Boolean = false
    ): Result<String> {
        var path = "users/unknown/smsCandidates"
        return try {
            val uid = requireUserId()
            val candidateId = newDocId("sms")
            path = "users/$uid/smsCandidates/$candidateId"
            val batch = db.batch()

            var linkedLedgerTxId: String? = null
            if (autoRecordToLedger &&
                draft.lifecycleStatus == SmsTxLifecycleStatus.COMPLETED &&
                matchedAccount != null &&
                draft.amountPaise > 0L
            ) {
                val txId = newDocId("tx")
                linkedLedgerTxId = txId
                val ledgerType = SmsTransactionEngine.toLedgerTxType(draft.detectedKind)
                val txPayload = mapOf<String, Any?>(
                    "userId" to uid,
                    "txType" to ledgerType.name,
                    "amountPaise" to draft.amountPaise,
                    "principalPortionPaise" to draft.amountPaise,
                    "interestPortionPaise" to 0L,
                    "category" to draft.suggestedCategory.take(60),
                    "subcategory" to draft.suggestedSubcategory?.take(60)?.takeIf { it.isNotBlank() },
                    "dateMillis" to draft.transactionDateMillis.coerceAtLeast(0L),
                    "paymentMethod" to draft.paymentMethod.name,
                    "accountId" to matchedAccount.id,
                    "relatedEntityId" to candidateId,
                    "relatedEntityName" to draft.merchantName.take(100).ifBlank { null },
                    "referenceId" to draft.referenceId?.take(100)?.takeIf { it.isNotBlank() },
                    "recurring" to false,
                    "recurringDay" to 0L,
                    "sourceType" to "SMS_AUTO",
                    "sourceFingerprint" to draft.messageFingerprint.take(128),
                    "confidenceScore" to draft.confidenceScore.toLong().coerceIn(0L, 100L),
                    "notes" to draft.description.take(500).ifBlank { null },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(userDoc(uid).collection("ledger").document(txId), txPayload)

                val balanceDelta = if (draft.detectedKind.isDebit) -draft.amountPaise else draft.amountPaise
                batch.update(
                    userDoc(uid).collection("accounts").document(matchedAccount.id),
                    mapOf(
                        "currentBalancePaise" to FieldValue.increment(balanceDelta),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                addAuditToBatch(
                    batch,
                    uid,
                    "SMS_AUTO_RECORDED",
                    "LEDGER",
                    txId,
                    "Auto-recorded ${draft.detectedKind.label} of ${IndianCurrencyFormatter.formatPaise(draft.amountPaise)} (${draft.merchantName}) → ${draft.suggestedCategory}"
                )
            }

            val candPayload = mapOf<String, Any?>(
                "userId" to uid,
                "messageFingerprint" to draft.messageFingerprint.take(128),
                "senderAddress" to draft.senderAddress.take(64),
                "bankName" to draft.bankName?.take(80)?.takeIf { it.isNotBlank() },
                "maskedAccountDigits" to draft.maskedAccountDigits?.take(16)?.takeIf { it.isNotBlank() },
                "matchedAccountId" to matchedAccount?.id?.take(128),
                "matchedAccountName" to matchedAccount?.name?.take(80),
                "detectedKind" to draft.detectedKind.name,
                "lifecycleStatus" to draft.lifecycleStatus.name,
                "amountPaise" to draft.amountPaise.coerceAtLeast(0L),
                "availableBalancePaise" to draft.availableBalancePaise,
                "merchantName" to draft.merchantName.take(120),
                "counterpartyName" to draft.counterpartyName?.take(120)?.takeIf { it.isNotBlank() },
                "paymentMethod" to draft.paymentMethod.name,
                "referenceId" to draft.referenceId?.take(100)?.takeIf { it.isNotBlank() },
                "transactionDateMillis" to draft.transactionDateMillis.coerceAtLeast(0L),
                "suggestedCategory" to draft.suggestedCategory.take(60),
                "suggestedSubcategory" to draft.suggestedSubcategory?.take(60)?.takeIf { it.isNotBlank() },
                "categoryReason" to draft.categoryReason.take(240),
                "description" to draft.description.take(300),
                "confidenceScore" to draft.confidenceScore.toLong().coerceIn(0L, 100L),
                "aiEnhanced" to aiEnhanced,
                "reviewStatus" to reviewStatus.name,
                "duplicateOfId" to duplicateOfId?.take(128)?.takeIf { it.isNotBlank() },
                "duplicateReason" to duplicateReason?.take(200)?.takeIf { it.isNotBlank() },
                "linkedLedgerTxId" to linkedLedgerTxId,
                "redactedEvidence" to if (preserveEvidence) draft.redactedPreview.take(400) else null,
                "userCorrectedCategory" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(userDoc(uid).collection("smsCandidates").document(candidateId), candPayload)
            batch.commit().await()
            Result.success(candidateId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun approveSmsCandidate(
        candidate: SmsTransactionCandidate,
        finalAmountPaise: Long,
        finalKind: SmsDetectedKind,
        finalCategory: String,
        finalSubcategory: String?,
        finalMerchant: String,
        finalDescription: String,
        finalDateMillis: Long,
        finalAccount: FinancialAccount?,
        destinationAccount: FinancialAccount? = null,
        saveRuleForMerchant: Boolean = false,
        existingRuleId: String? = null,
        existingRuleMatchCount: Long = 0L,
        linkedLoanValuation: LoanValuation? = null,
        linkedInvestmentAsset: FinancialAccount? = null,
        linkedRepaymentLending: LendingValuation? = null,
        linkedBorrowerForLending: BorrowerProfile? = null,
        linkedRefundForTx: LedgerTransaction? = null
    ): Result<String> {
        var path = "users/unknown/smsCandidates/${candidate.id}"
        return try {
            val uid = requireUserId()
            path = "users/$uid/smsCandidates/${candidate.id}"
            require(finalAmountPaise > 0L) { "Amount must be greater than zero" }
            val cleanCategory = finalCategory.trim().take(60).ifEmpty { "Other Expenses" }
            val cleanSub = finalSubcategory?.trim()?.take(60)?.takeIf { it.isNotEmpty() }
            val cleanMerchant = finalMerchant.trim().take(120)
            val cleanDesc = finalDescription.trim().take(300)
            val categoryWasCorrected = !cleanCategory.equals(candidate.suggestedCategory, ignoreCase = true)

            val batch = db.batch()
            val lifecycle = SmsTxLifecycleStatus.fromRaw(candidate.lifecycleStatus)
            var txId: String? = null

            fun mapEmiMethod(raw: String): String = when (raw) {
                "CASH", "UPI", "BANK_TRANSFER", "AUTO_DEBIT" -> raw
                "NEFT", "IMPS", "NET_BANKING" -> "BANK_TRANSFER"
                else -> "OTHER"
            }

            fun mapLendingMethod(raw: String): String = when (raw) {
                "CASH", "UPI", "BANK_TRANSFER" -> raw
                "NEFT", "IMPS", "NET_BANKING" -> "BANK_TRANSFER"
                else -> "OTHER"
            }

            // Only post to ledger & mutate balances if transaction is completed (or user explicitly approves a pending one)
            if (lifecycle != SmsTxLifecycleStatus.FAILED && lifecycle != SmsTxLifecycleStatus.REVERSED) {
                txId = newDocId("tx")
                var resolvedLedgerType = SmsTransactionEngine.toLedgerTxType(finalKind)
                var resolvedCategory = cleanCategory
                var resolvedPrincipal = finalAmountPaise
                var resolvedInterest = 0L
                var resolvedToAccountId: String? = destinationAccount?.id?.takeIf { it != finalAccount?.id }
                var resolvedRelatedId: String? = candidate.id
                var resolvedRelatedName: String? = cleanMerchant.take(100).ifBlank { null }

                when {
                    finalKind == SmsDetectedKind.LOAN_EMI && linkedLoanValuation != null -> {
                        val loan = linkedLoanValuation.loan
                        val nextRow = linkedLoanValuation.schedule.firstOrNull { it.status != EmiScheduleStatus.PAID }
                        val emiNum = (nextRow?.emiNumber?.toLong() ?: (linkedLoanValuation.paidEmisCount + 1L)).coerceIn(1L, 600L)
                        val interestComp: Long
                        val principalComp: Long
                        if (nextRow != null && finalAmountPaise == nextRow.emiAmountPaise) {
                            interestComp = nextRow.interestComponentPaise.coerceIn(0L, finalAmountPaise)
                            principalComp = (finalAmountPaise - interestComp).coerceAtLeast(0L)
                        } else {
                            val monthlyRate = (loan.interestRateBps / 10000.0) / 12.0
                            interestComp = (linkedLoanValuation.principalOutstandingPaise * monthlyRate)
                                .toLong().coerceIn(0L, finalAmountPaise)
                            principalComp = (finalAmountPaise - interestComp).coerceAtLeast(0L)
                        }
                        val payId = newDocId("emi")
                        val emiPayload = mapOf<String, Any?>(
                            "userId" to uid,
                            "loanId" to loan.id,
                            "loanName" to loan.loanName.take(80),
                            "emiNumber" to emiNum,
                            "paymentType" to EmiPaymentType.REGULAR_EMI.name,
                            "paymentDateMillis" to finalDateMillis.coerceAtLeast(0L),
                            "amountPaidPaise" to finalAmountPaise,
                            "principalComponentPaise" to principalComp,
                            "interestComponentPaise" to interestComp,
                            "lateFeePaise" to 0L,
                            "paymentMethod" to mapEmiMethod(candidate.paymentMethod),
                            "accountId" to finalAccount?.id,
                            "notes" to cleanDesc.take(500).ifBlank { null },
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null }
                        batch.set(userDoc(uid).collection("emiPayments").document(payId), emiPayload)
                        resolvedLedgerType = LedgerTxType.EMI_PAID
                        resolvedPrincipal = principalComp
                        resolvedInterest = interestComp
                        resolvedRelatedId = loan.id
                        resolvedRelatedName = loan.loanName.take(100)
                    }
                    finalKind == SmsDetectedKind.LOAN_DISBURSEMENT && linkedLoanValuation != null -> {
                        resolvedLedgerType = LedgerTxType.LOAN_DISBURSED
                        resolvedRelatedId = linkedLoanValuation.loan.id
                        resolvedRelatedName = linkedLoanValuation.loan.loanName.take(100)
                    }
                    finalKind == SmsDetectedKind.INVESTMENT && linkedInvestmentAsset != null -> {
                        resolvedLedgerType = LedgerTxType.ACCOUNT_TRANSFER
                        resolvedToAccountId = linkedInvestmentAsset.id
                        resolvedRelatedId = linkedInvestmentAsset.id
                        resolvedRelatedName = linkedInvestmentAsset.name.take(100)
                        if (linkedInvestmentAsset.id != finalAccount?.id) {
                            batch.update(
                                userDoc(uid).collection("accounts").document(linkedInvestmentAsset.id),
                                mapOf(
                                    "currentBalancePaise" to FieldValue.increment(finalAmountPaise),
                                    "investedCapitalPaise" to FieldValue.increment(finalAmountPaise),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }
                    finalKind == SmsDetectedKind.INCOME && linkedRepaymentLending != null -> {
                        val lending = linkedRepaymentLending.record
                        val interestAllocated = minOf(
                            finalAmountPaise,
                            linkedRepaymentLending.outstandingInterestPaise.coerceAtLeast(0L)
                        )
                        val principalAllocated = (finalAmountPaise - interestAllocated).coerceAtLeast(0L)
                        val allocationType = when {
                            principalAllocated > 0L && interestAllocated > 0L -> RepaymentAllocationType.PRINCIPAL_AND_INTEREST.name
                            interestAllocated > 0L -> RepaymentAllocationType.INTEREST.name
                            else -> RepaymentAllocationType.PRINCIPAL.name
                        }
                        val repId = newDocId("rep")
                        val repPayload = mapOf<String, Any?>(
                            "userId" to uid,
                            "lendingId" to lending.id,
                            "borrowerId" to lending.borrowerId,
                            "borrowerName" to lending.borrowerName.take(80),
                            "amountPaise" to finalAmountPaise,
                            "principalAllocatedPaise" to principalAllocated,
                            "interestAllocatedPaise" to interestAllocated,
                            "allocationType" to allocationType,
                            "repaymentDateMillis" to finalDateMillis.coerceAtLeast(0L),
                            "paymentMethod" to mapLendingMethod(candidate.paymentMethod),
                            "targetAccountId" to finalAccount?.id,
                            "referenceId" to candidate.referenceId?.take(100)?.takeIf { it.isNotBlank() },
                            "notes" to cleanDesc.take(500).ifBlank { null },
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null }
                        batch.set(userDoc(uid).collection("repayments").document(repId), repPayload)
                        resolvedLedgerType = when {
                            principalAllocated > 0L && interestAllocated == 0L -> LedgerTxType.PRINCIPAL_REPAID
                            interestAllocated > 0L && principalAllocated == 0L -> LedgerTxType.INTEREST_RECEIVED
                            else -> LedgerTxType.MONEY_RECEIVED
                        }
                        resolvedPrincipal = principalAllocated
                        resolvedInterest = interestAllocated
                        resolvedRelatedId = lending.id
                        resolvedRelatedName = lending.borrowerName.take(100)
                    }
                    (finalKind == SmsDetectedKind.EXPENSE || finalKind == SmsDetectedKind.ACCOUNT_TRANSFER) && linkedBorrowerForLending != null -> {
                        val lendingId = newDocId("lnd")
                        val lendingPayload = mapOf<String, Any?>(
                            "userId" to uid,
                            "borrowerId" to linkedBorrowerForLending.id,
                            "borrowerName" to linkedBorrowerForLending.name.take(80),
                            "principalPaise" to finalAmountPaise,
                            "lendingDateMillis" to finalDateMillis.coerceAtLeast(0L),
                            "paymentMethod" to mapLendingMethod(candidate.paymentMethod),
                            "sourceAccountId" to finalAccount?.id,
                            "interestApplicable" to false,
                            "interestRateBps" to 0L,
                            "ratePeriod" to RatePeriod.MONTHLY.name,
                            "interestType" to InterestType.NONE.name,
                            "fixedInterestPaise" to 0L,
                            "compoundingFrequency" to CompoundingFrequency.MONTHLY.name,
                            "repaymentType" to RepaymentType.FLEXIBLE.name,
                            "expectedRepaymentDateMillis" to 0L,
                            "repaymentFrequency" to RepaymentFrequency.FLEXIBLE.name,
                            "notes" to cleanDesc.take(500).ifBlank { null },
                            "termHistory" to emptyList<Map<String, Any>>(),
                            "statusHistory" to emptyList<Map<String, Any>>(),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null }
                        batch.set(userDoc(uid).collection("lendings").document(lendingId), lendingPayload)
                        resolvedLedgerType = LedgerTxType.MONEY_LENT
                        resolvedCategory = "Money Lent"
                        resolvedRelatedId = lendingId
                        resolvedRelatedName = linkedBorrowerForLending.name.take(100)
                    }
                    finalKind == SmsDetectedKind.REFUND && linkedRefundForTx != null -> {
                        resolvedRelatedId = linkedRefundForTx.id
                        resolvedRelatedName = "${cleanMerchant.ifBlank { "Refund" }} · Refund for ${linkedRefundForTx.category}".take(100)
                    }
                }

                val txPayload = mapOf<String, Any?>(
                    "userId" to uid,
                    "txType" to resolvedLedgerType.name,
                    "amountPaise" to finalAmountPaise,
                    "principalPortionPaise" to resolvedPrincipal,
                    "interestPortionPaise" to resolvedInterest,
                    "category" to resolvedCategory,
                    "subcategory" to cleanSub,
                    "dateMillis" to finalDateMillis.coerceAtLeast(0L),
                    "paymentMethod" to candidate.paymentMethod,
                    "accountId" to finalAccount?.id,
                    "toAccountId" to resolvedToAccountId,
                    "relatedEntityId" to resolvedRelatedId,
                    "relatedEntityName" to resolvedRelatedName,
                    "referenceId" to candidate.referenceId?.take(100)?.takeIf { it.isNotBlank() },
                    "recurring" to false,
                    "recurringDay" to 0L,
                    "sourceType" to "SMS_REVIEWED",
                    "sourceFingerprint" to candidate.messageFingerprint.take(128),
                    "confidenceScore" to candidate.confidenceScore.coerceIn(0L, 100L),
                    "notes" to cleanDesc.take(500).ifBlank { null },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(userDoc(uid).collection("ledger").document(txId), txPayload)

                if (finalAccount != null) {
                    val delta = if (finalKind.isDebit) -finalAmountPaise else finalAmountPaise
                    batch.update(
                        userDoc(uid).collection("accounts").document(finalAccount.id),
                        mapOf(
                            "currentBalancePaise" to FieldValue.increment(delta),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                val isInvestmentLinked = finalKind == SmsDetectedKind.INVESTMENT && linkedInvestmentAsset != null
                if (!isInvestmentLinked && destinationAccount != null && destinationAccount.id != finalAccount?.id && finalKind.isDebit) {
                    batch.update(
                        userDoc(uid).collection("accounts").document(destinationAccount.id),
                        mapOf(
                            "currentBalancePaise" to FieldValue.increment(finalAmountPaise),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                addAuditToBatch(
                    batch,
                    uid,
                    "SMS_REVIEW_APPROVED",
                    "LEDGER",
                    txId,
                    "Approved SMS ${finalKind.label} of ${IndianCurrencyFormatter.formatPaise(finalAmountPaise)} ($cleanMerchant) → $resolvedCategory"
                )
            }

            val candUpdates = mutableMapOf<String, Any>(
                "detectedKind" to finalKind.name,
                "amountPaise" to finalAmountPaise,
                "merchantName" to cleanMerchant,
                "suggestedCategory" to cleanCategory,
                "description" to cleanDesc,
                "transactionDateMillis" to finalDateMillis.coerceAtLeast(0L),
                "reviewStatus" to SmsReviewStatus.APPROVED.name,
                "userCorrectedCategory" to (candidate.userCorrectedCategory || categoryWasCorrected),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanSub != null) candUpdates["suggestedSubcategory"] = cleanSub
            if (finalAccount != null) {
                candUpdates["matchedAccountId"] = finalAccount.id
                candUpdates["matchedAccountName"] = finalAccount.name.take(80)
            }
            if (txId != null) {
                candUpdates["linkedLedgerTxId"] = txId
            }
            if (categoryWasCorrected) {
                candUpdates["categoryReason"] = "Categorized by you as $cleanCategory"
            }
            batch.update(userDoc(uid).collection("smsCandidates").document(candidate.id), candUpdates)

            if (saveRuleForMerchant && cleanMerchant.length >= 2) {
                val kw = cleanMerchant.lowercase().take(80)
                val direction = SmsTransactionEngine.directionForKind(finalKind)
                val ruleId = existingRuleId?.takeIf { it.isNotBlank() } ?: newDocId("rule")
                val ruleRef = userDoc(uid).collection("categoryRules").document(ruleId)
                if (!existingRuleId.isNullOrBlank()) {
                    val ruleUpdates = mutableMapOf<String, Any>(
                        "keyword" to kw,
                        "category" to cleanCategory,
                        "txDirection" to direction,
                        "matchField" to "MERCHANT",
                        "ruleSource" to "USER",
                        "matchCount" to (existingRuleMatchCount + 1L),
                        "active" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (cleanSub != null) ruleUpdates["subcategory"] = cleanSub
                    batch.update(ruleRef, ruleUpdates)
                } else {
                    val rulePayload = mapOf<String, Any?>(
                        "userId" to uid,
                        "keyword" to kw,
                        "category" to cleanCategory,
                        "subcategory" to cleanSub,
                        "txDirection" to direction,
                        "matchField" to "MERCHANT",
                        "ruleSource" to "USER",
                        "matchCount" to 1L,
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    batch.set(ruleRef, rulePayload)
                }
            }

            batch.commit().await()
            Result.success(txId ?: candidate.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun markSmsCandidateIgnored(candidateId: String, markAsDuplicate: Boolean = false): Result<Unit> {
        var path = "users/unknown/smsCandidates/$candidateId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/smsCandidates/$candidateId"
            val newStatus = if (markAsDuplicate) SmsReviewStatus.DUPLICATE.name else SmsReviewStatus.IGNORED.name
            userDoc(uid).collection("smsCandidates").document(candidateId).update(
                mapOf(
                    "reviewStatus" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearSmsCandidates(candidateIds: List<String>): Result<Int> {
        var path = "users/unknown/smsCandidates"
        return try {
            val uid = requireUserId()
            path = "users/$uid/smsCandidates"
            val chunks = candidateIds.chunked(400)
            var deleted = 0
            for (chunk in chunks) {
                val batch = db.batch()
                chunk.forEach { id ->
                    batch.delete(userDoc(uid).collection("smsCandidates").document(id))
                    deleted++
                }
                batch.commit().await()
            }
            Result.success(deleted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun addAuditToBatch(
        batch: com.google.firebase.firestore.WriteBatch,
        uid: String,
        action: String,
        entityType: String,
        entityId: String,
        summary: String
    ) {
        val logId = newDocId("log")
        val logPayload = mapOf(
            "userId" to uid,
            "action" to action.take(80),
            "entityType" to entityType.take(60),
            "entityId" to entityId.take(128),
            "summary" to summary.take(400),
            "createdAt" to FieldValue.serverTimestamp()
        )
        batch.set(userDoc(uid).collection("auditLogs").document(logId), logPayload)
    }
}
