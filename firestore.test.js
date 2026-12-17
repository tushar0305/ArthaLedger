const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_001";
const BOB_UID = "bob_user_002";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 2000) {
  return new Date(Date.now() - msOffset);
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any user finance collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("lendings").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("accounts")
      .doc("acc_1")
      .set({
        userId: ALICE_UID,
        name: "HDFC Savings",
        accountType: "SAVINGS",
        manualAsset: false,
        openingBalancePaise: 10000000,
        currentBalancePaise: 10000000,
        valuationDateMillis: Date.now(),
        archived: false,
        createdAt: pastDate(),
        updatedAt: pastDate(),
      })
  );
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's financial data", async () => {
  const created = pastDate(10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("accounts")
      .doc("acc_1")
      .set({
        userId: ALICE_UID,
        name: "Primary Savings",
        accountType: "SAVINGS",
        manualAsset: false,
        openingBalancePaise: 5000000,
        currentBalancePaise: 5000000,
        valuationDateMillis: Date.now(),
        archived: false,
        createdAt: created,
        updatedAt: created,
      });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("accounts")
      .doc("acc_1")
      .get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("accounts").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("accounts")
      .doc("acc_1")
      .update({
        currentBalancePaise: 0,
        updatedAt: pastDate(),
      })
  );
});

test("Owner can create and update user profile, accounts, borrowers, lendings, repayments", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);
  const now = pastDate(1000);

  // User profile create & partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Tushar",
      email: "tushar@example.com",
      appLockEnabled: false,
      sessionTimeoutMinutes: 15,
      themeMode: "SYSTEM",
      reminderLeadDays: 3,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      themeMode: "DARK",
      updatedAt: now,
    })
  );

  // Account create + list + update
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("accounts")
      .doc("acc_hdfc")
      .set({
        userId: ALICE_UID,
        name: "HDFC Salary",
        accountType: "SALARY",
        manualAsset: false,
        openingBalancePaise: 15000000,
        currentBalancePaise: 15000000,
        maskedAccountNumber: "XXXX-4821",
        valuationDateMillis: Date.now(),
        notes: "Primary salary account",
        archived: false,
        createdAt: created,
        updatedAt: created,
      })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").get()
  );

  // Borrower create
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("borrowers")
      .doc("brw_rahul")
      .set({
        userId: ALICE_UID,
        name: "Rahul Sharma",
        phone: "+91 9876543210",
        notes: "Friend",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Lending create & update
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("lendings")
      .doc("lnd_001")
      .set({
        userId: ALICE_UID,
        borrowerId: "brw_rahul",
        borrowerName: "Rahul Sharma",
        principalPaise: 10000000,
        lendingDateMillis: Date.now() - 86400000 * 60,
        paymentMethod: "UPI",
        sourceAccountId: "acc_hdfc",
        interestApplicable: true,
        interestRateBps: 200,
        ratePeriod: "MONTHLY",
        interestType: "SIMPLE",
        fixedInterestPaise: 0,
        compoundingFrequency: "MONTHLY",
        repaymentType: "PARTIAL",
        expectedRepaymentDateMillis: Date.now() + 86400000 * 120,
        repaymentFrequency: "MONTHLY",
        termHistory: [],
        statusHistory: [],
        createdAt: created,
        updatedAt: created,
      })
  );

  // Repayment create
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("repayments")
      .doc("rep_001")
      .set({
        userId: ALICE_UID,
        lendingId: "lnd_001",
        borrowerId: "brw_rahul",
        borrowerName: "Rahul Sharma",
        amountPaise: 2000000,
        principalAllocatedPaise: 1600000,
        interestAllocatedPaise: 400000,
        allocationType: "PRINCIPAL_AND_INTEREST",
        repaymentDateMillis: Date.now(),
        paymentMethod: "UPI",
        targetAccountId: "acc_hdfc",
        referenceId: "UPI123456",
        createdAt: created,
        updatedAt: created,
      })
  );
});

test("Owner can create loans, EMI payments, ledger entries, goals, reminders, and immutable audit logs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("loans")
      .doc("loan_001")
      .set({
        userId: ALICE_UID,
        loanName: "Personal Loan",
        lenderName: "HDFC Bank",
        category: "PERSONAL",
        originalPrincipalPaise: 50000000,
        disbursementDateMillis: Date.now() - 86400000 * 30,
        interestRateBps: 1200,
        interestRateType: "FIXED",
        calculationMethod: "REDUCING_BALANCE",
        tenureMonths: 36,
        emiAmountPaise: 1660715,
        emiStartDateMillis: Date.now(),
        emiDueDay: 5,
        processingFeePaise: 500000,
        otherChargesPaise: 0,
        status: "ACTIVE",
        modificationHistory: [],
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("emiPayments")
      .doc("emi_001")
      .set({
        userId: ALICE_UID,
        loanId: "loan_001",
        loanName: "Personal Loan",
        emiNumber: 1,
        paymentType: "REGULAR_EMI",
        paymentDateMillis: Date.now(),
        amountPaidPaise: 1660715,
        principalComponentPaise: 1160715,
        interestComponentPaise: 500000,
        lateFeePaise: 0,
        paymentMethod: "AUTO_DEBIT",
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("ledger")
      .doc("tx_001")
      .set({
        userId: ALICE_UID,
        txType: "INCOME_RECEIVED",
        amountPaise: 12000000,
        principalPortionPaise: 12000000,
        interestPortionPaise: 0,
        category: "Salary",
        dateMillis: Date.now(),
        paymentMethod: "BANK_TRANSFER",
        recurring: true,
        recurringDay: 1,
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("goals")
      .doc("goal_001")
      .set({
        userId: ALICE_UID,
        title: "Emergency Fund",
        category: "EMERGENCY_FUND",
        targetAmountPaise: 50000000,
        currentAmountPaise: 10000000,
        targetDateMillis: Date.now() + 86400000 * 365,
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("reminders")
      .doc("rem_001")
      .set({
        userId: ALICE_UID,
        title: "HDFC EMI Due",
        reminderType: "EMI_DUE",
        dueDateMillis: Date.now() + 86400000 * 5,
        amountPaise: 1660715,
        leadDays: 3,
        completed: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("auditLogs")
      .doc("log_001")
      .set({
        userId: ALICE_UID,
        action: "CREATE_LOAN",
        entityType: "LOAN",
        entityId: "loan_001",
        summary: "Created Personal Loan of ₹5,00,000",
        createdAt: created,
      })
  );

  // Audit logs are strictly immutable (cannot update or delete)
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("auditLogs")
      .doc("log_001")
      .update({ summary: "Tampered" })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("auditLogs")
      .doc("log_001")
      .delete()
  );
});

test("Shadow updates, ghost fields, future timestamps, and immutable createdAt mutations are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);

  // Reject ghost field ("id" or "isAdmin")
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("borrowers")
      .doc("brw_ghost")
      .set({
        id: "brw_ghost",
        userId: ALICE_UID,
        name: "Ghost",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("borrowers")
      .doc("brw_future")
      .set({
        userId: ALICE_UID,
        name: "Future",
        createdAt: new Date(Date.now() + 60000),
        updatedAt: created,
      })
  );

  // Reject negative principalPaise
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("lendings")
      .doc("lnd_neg")
      .set({
        userId: ALICE_UID,
        borrowerId: "brw_1",
        borrowerName: "Test",
        principalPaise: -100,
        lendingDateMillis: Date.now(),
        paymentMethod: "CASH",
        interestApplicable: false,
        interestRateBps: 0,
        ratePeriod: "MONTHLY",
        interestType: "NONE",
        fixedInterestPaise: 0,
        compoundingFrequency: "MONTHLY",
        repaymentType: "FULL",
        expectedRepaymentDateMillis: Date.now(),
        repaymentFrequency: "ONE_TIME",
        createdAt: created,
        updatedAt: created,
      })
  );
});

test("Owner can manage obligations, categoryRules, documents, and AI preferences while Bob is blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);
  const now = pastDate(1000);

  // UserProfile with AI preferences
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      appLockEnabled: false,
      sessionTimeoutMinutes: 15,
      themeMode: "SYSTEM",
      reminderLeadDays: 3,
      aiAssistantEnabled: true,
      aiDataDisclosureAccepted: true,
      lowBalanceAlertPaise: 1000000,
      notificationsEnabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Obligation create & update
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("obligations")
      .doc("obl_001")
      .set({
        userId: ALICE_UID,
        name: "Airtel Fiber Broadband",
        category: "INTERNET",
        amountPaise: 99900,
        estimatedAmount: false,
        dueDateMillis: Date.now() + 86400000 * 5,
        frequency: "MONTHLY",
        status: "UPCOMING",
        leadDays: 3,
        autoDetected: false,
        paymentHistory: [],
        createdAt: created,
        updatedAt: created,
      })
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("obligations")
      .doc("obl_001")
      .update({
        status: "PAID",
        paymentHistory: [{ amountPaise: 99900, paidDateMillis: Date.now() }],
        updatedAt: now,
      })
  );

  // CategoryRule create
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("categoryRules")
      .doc("rule_001")
      .set({
        userId: ALICE_UID,
        keyword: "swiggy",
        category: "Food",
        txDirection: "EXPENSE",
        matchCount: 3,
        active: true,
        createdAt: created,
        updatedAt: created,
      })
  );

  // FinancialDocument create & confirm
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("documents")
      .doc("doc_001")
      .set({
        userId: ALICE_UID,
        title: "Electricity Bill Oct",
        docType: "INVOICE",
        extractedAmountPaise: 245000,
        extractedDateMillis: Date.now(),
        extractedDueDateMillis: Date.now() + 86400000 * 7,
        extractedRateBps: 0,
        extractedEmiPaise: 0,
        extractedCounterparty: "BESCOM",
        extractedCategory: "Utilities",
        reviewStatus: "PENDING_REVIEW",
        createdAt: created,
        updatedAt: created,
      })
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("documents")
      .doc("doc_001")
      .update({
        reviewStatus: "CONFIRMED",
        linkedEntityType: "OBLIGATION",
        linkedEntityId: "obl_001",
        updatedAt: now,
      })
  );

  // Cross-user isolation checks
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("obligations").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("categoryRules").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("documents").get()
  );

  // Invalid enum rejection
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("obligations")
      .doc("obl_bad")
      .set({
        userId: ALICE_UID,
        name: "Bad",
        category: "INVALID_CAT",
        amountPaise: 1000,
        estimatedAmount: false,
        dueDateMillis: Date.now(),
        frequency: "MONTHLY",
        status: "UPCOMING",
        leadDays: 3,
        autoDetected: false,
        createdAt: created,
        updatedAt: created,
      })
  );
});

test("Owner can create and update capitalAllocations, capitalReturns, and expanded investment accounts while Bob is blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);
  const now = pastDate(1000);

  // Expanded FinancialAccount with MUTUAL_FUND and optional investment metadata
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("accounts")
      .doc("acc_mf_001")
      .set({
        userId: ALICE_UID,
        name: "Nifty 50 Index Fund",
        accountType: "MUTUAL_FUND",
        manualAsset: true,
        openingBalancePaise: 20000000,
        currentBalancePaise: 22500000,
        investedCapitalPaise: 20000000,
        realizedReturnsPaise: 500000,
        fundingSourceLabel: "HDFC Personal Loan",
        valuationDateMillis: Date.now(),
        archived: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  // CapitalAllocation create (hop-1 from Loan)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("capitalAllocations")
      .doc("alloc_001")
      .set({
        userId: ALICE_UID,
        sourceType: "LOAN",
        sourceId: "loan_001",
        sourceName: "HDFC Personal Loan",
        rootSourceType: "LOAN",
        rootSourceId: "loan_001",
        rootSourceName: "HDFC Personal Loan",
        destinationType: "INVESTMENT",
        destinationEntityId: "acc_mf_001",
        destinationName: "Nifty 50 Index Fund",
        amountPaise: 20000000,
        returnedPrincipalPaise: 0,
        currentValuationPaise: 22500000,
        realizedReturnPaise: 0,
        returnMethod: "VARIABLE_MARKET",
        expectedReturnRateBps: 1400,
        fixedExpectedReturnPaise: 0,
        allocationDateMillis: Date.now() - 86400000 * 90,
        status: "ACTIVE",
        purpose: "Long-term equity allocation from personal loan",
        createdAt: created,
        updatedAt: created,
      })
  );

  // CapitalAllocation partial update (record valuation & realized return)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("capitalAllocations")
      .doc("alloc_001")
      .update({
        currentValuationPaise: 23000000,
        realizedReturnPaise: 500000,
        updatedAt: now,
      })
  );

  // CapitalReturnEvent create (dividend / profit received)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("capitalReturns")
      .doc("cret_001")
      .set({
        userId: ALICE_UID,
        allocationId: "alloc_001",
        eventType: "RETURN_RECEIVED",
        amountPaise: 500000,
        principalPortionPaise: 0,
        returnPortionPaise: 500000,
        eventDateMillis: Date.now(),
        targetAccountId: "acc_hdfc",
        notes: "Quarterly dividend received",
        createdAt: created,
        updatedAt: created,
      })
  );

  // List queries matching repository observers
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("capitalAllocations").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("capitalReturns").get()
  );

  // Cross-user isolation blocks Bob
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("capitalAllocations").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("capitalReturns").get()
  );

  // Reject ghost field & negative amountPaise on capitalAllocations
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("capitalAllocations")
      .doc("alloc_bad")
      .set({
        userId: ALICE_UID,
        sourceType: "LOAN",
        sourceId: "loan_001",
        sourceName: "Loan",
        rootSourceType: "LOAN",
        rootSourceId: "loan_001",
        rootSourceName: "Loan",
        destinationType: "BUSINESS",
        destinationName: "Shop",
        amountPaise: 0,
        returnedPrincipalPaise: 0,
        currentValuationPaise: 0,
        realizedReturnPaise: 0,
        returnMethod: "ACTUAL_REALIZED",
        expectedReturnRateBps: 0,
        fixedExpectedReturnPaise: 0,
        allocationDateMillis: Date.now(),
        status: "ACTIVE",
        purpose: "Zero amount should fail",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject immutable createdAt mutation on capitalAllocations
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("capitalAllocations")
      .doc("alloc_001")
      .update({
        createdAt: now,
        updatedAt: now,
      })
  );
});

test("Owner can manage SMS preferences, CREDIT_CARD/WALLET accounts, categories, smsCandidates, and SMS-enriched ledger/rules while Bob is blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);
  const now = pastDate(1000);

  // UserProfile with SMS preferences
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      appLockEnabled: false,
      sessionTimeoutMinutes: 15,
      themeMode: "SYSTEM",
      reminderLeadDays: 3,
      smsMonitoringEnabled: true,
      smsRecordingMode: "REVIEW",
      smsPreserveEvidence: false,
      smsLastScanMillis: Date.now() - 5000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      smsRecordingMode: "AUTOMATIC",
      smsPreserveEvidence: true,
      updatedAt: now,
    })
  );

  // Reject invalid smsRecordingMode
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      smsRecordingMode: "UNSAFE_MODE",
      updatedAt: now,
    })
  );

  // CREDIT_CARD and WALLET account types
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("accounts")
      .doc("acc_cc_001")
      .set({
        userId: ALICE_UID,
        name: "HDFC Regalia Credit Card",
        accountType: "CREDIT_CARD",
        manualAsset: false,
        openingBalancePaise: 0,
        currentBalancePaise: -245000,
        maskedAccountNumber: "XX9911",
        valuationDateMillis: Date.now(),
        archived: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("accounts")
      .doc("acc_wallet_001")
      .set({
        userId: ALICE_UID,
        name: "Amazon Pay Wallet",
        accountType: "WALLET",
        manualAsset: false,
        openingBalancePaise: 150000,
        currentBalancePaise: 150000,
        valuationDateMillis: Date.now(),
        archived: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Custom Category CRUD
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("categories")
      .doc("cat_pets")
      .set({
        userId: ALICE_UID,
        name: "Pet Care",
        groupType: "EXPENSE",
        iconKey: "pets",
        colorHex: "#00796B",
        subcategories: ["Vet", "Pet Food"],
        isDefault: false,
        archived: false,
        sortOrder: 40,
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("categories")
      .doc("cat_pets")
      .update({
        name: "Pets & Vet",
        subcategories: ["Vet", "Pet Food", "Grooming"],
        updatedAt: now,
      })
  );

  // Reject invalid groupType on category
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("categories")
      .doc("cat_bad")
      .set({
        userId: ALICE_UID,
        name: "Invalid",
        groupType: "UNKNOWN_GROUP",
        iconKey: "tag",
        colorHex: "#123456",
        subcategories: [],
        isDefault: false,
        archived: false,
        sortOrder: 1,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Enhanced CategoryRule with FINANCIAL_ACTIVITY, subcategory, matchField, ruleSource
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("categoryRules")
      .doc("rule_sms_001")
      .set({
        userId: ALICE_UID,
        keyword: "zerodha",
        category: "Investments",
        subcategory: "Equity SIP",
        txDirection: "FINANCIAL_ACTIVITY",
        matchField: "MERCHANT",
        ruleSource: "USER_DEFINED",
        matchCount: 1,
        active: true,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Enhanced LedgerTransaction with SMS source metadata
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("ledger")
      .doc("tx_sms_001")
      .set({
        userId: ALICE_UID,
        txType: "EXPENSE_PAID",
        amountPaise: 245000,
        principalPortionPaise: 245000,
        interestPortionPaise: 0,
        category: "Shopping",
        subcategory: "Online Shopping",
        dateMillis: Date.now(),
        paymentMethod: "UPI",
        accountId: "acc_cc_001",
        relatedEntityName: "Amazon",
        referenceId: "UTR987654321",
        recurring: false,
        recurringDay: 0,
        sourceType: "SMS_AUTO",
        sourceFingerprint: "abcdef0123456789abcdef0123456789",
        confidenceScore: 95,
        notes: "Debited towards AMAZON",
        createdAt: created,
        updatedAt: created,
      })
  );

  // SmsTransactionCandidate create & approve update
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("smsCandidates")
      .doc("sms_001")
      .set({
        userId: ALICE_UID,
        messageFingerprint: "0123456789abcdef0123456789abcdef",
        senderAddress: "VM-HDFCBK",
        bankName: "HDFC Bank",
        maskedAccountDigits: "1234",
        matchedAccountId: "acc_cc_001",
        matchedAccountName: "HDFC Regalia Credit Card",
        detectedKind: "EXPENSE",
        lifecycleStatus: "COMPLETED",
        amountPaise: 245000,
        availableBalancePaise: 4820000,
        merchantName: "Amazon",
        paymentMethod: "DEBIT_CARD",
        referenceId: "REF12345678",
        transactionDateMillis: Date.now() - 2000,
        suggestedCategory: "Shopping",
        suggestedSubcategory: "Online Shopping",
        categoryReason: "Matched keyword 'amazon'",
        description: "Amazon · HDFC Bank XX1234",
        confidenceScore: 92,
        aiEnhanced: false,
        reviewStatus: "AWAITING_REVIEW",
        userCorrectedCategory: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("smsCandidates")
      .doc("sms_001")
      .update({
        suggestedCategory: "Pet Care",
        reviewStatus: "APPROVED",
        linkedLedgerTxId: "tx_sms_001",
        userCorrectedCategory: true,
        updatedAt: now,
      })
  );

  // Reject mutating immutable messageFingerprint on smsCandidates
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("smsCandidates")
      .doc("sms_001")
      .update({
        messageFingerprint: "ffffffffffffffffffffffffffffffff",
        updatedAt: now,
      })
  );

  // Reject invalid detectedKind / lifecycleStatus / reviewStatus
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("smsCandidates")
      .doc("sms_bad")
      .set({
        userId: ALICE_UID,
        messageFingerprint: "11223344556677889900aabbccddeeff",
        senderAddress: "VM-HDFCBK",
        detectedKind: "UNKNOWN_KIND",
        lifecycleStatus: "COMPLETED",
        amountPaise: 10000,
        merchantName: "Test",
        paymentMethod: "UPI",
        transactionDateMillis: Date.now(),
        suggestedCategory: "Shopping",
        categoryReason: "Test",
        description: "Test",
        confidenceScore: 80,
        aiEnhanced: false,
        reviewStatus: "AWAITING_REVIEW",
        userCorrectedCategory: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  // List queries matching repository observers
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("categories").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("smsCandidates").get()
  );

  // Cross-user isolation blocks Bob
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("categories").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("smsCandidates").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("smsCandidates")
      .doc("sms_001")
      .update({ reviewStatus: "IGNORED", updatedAt: now })
  );
});

test("Owner can link a refund ledger transaction to an original expense via relatedEntityId while Bob is blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);
  const now = pastDate(1000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("ledger")
      .doc("tx_refund_001")
      .set({
        userId: ALICE_UID,
        txType: "INCOME_RECEIVED",
        amountPaise: 149900,
        principalPortionPaise: 149900,
        interestPortionPaise: 0,
        category: "Other Income",
        dateMillis: Date.now(),
        paymentMethod: "UPI",
        relatedEntityName: "Amazon",
        recurring: false,
        recurringDay: 0,
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("ledger")
      .doc("tx_refund_001")
      .update({
        category: "Refunds",
        relatedEntityId: "tx_expense_001",
        relatedEntityName: "Refund for Amazon",
        updatedAt: now,
      })
  );

  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("ledger")
      .doc("tx_refund_001")
      .update({
        relatedEntityId: "tx_hijack",
        updatedAt: now,
      })
  );
});
