package com.example.domain.engine

import com.example.data.model.CategoryGroupType
import com.example.data.model.CategoryRule
import com.example.data.model.FinanceCategories
import com.example.data.model.FinanceCategory
import com.example.data.model.FinancialAccount
import com.example.data.model.LedgerTransaction
import com.example.data.model.LedgerTxType
import com.example.data.model.PaymentMethod
import com.example.data.model.SmsDetectedKind
import com.example.data.model.SmsDuplicateMatch
import com.example.data.model.SmsParsedDraft
import com.example.data.model.SmsRecordingMode
import com.example.data.model.SmsReviewMetrics
import com.example.data.model.SmsReviewStatus
import com.example.data.model.SmsTransactionCandidate
import com.example.data.model.SmsTxLifecycleStatus
import com.example.data.model.SuggestedCategoryRule
import java.math.BigDecimal
import java.math.RoundingMode
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

/**
 * Pure Kotlin on-device financial SMS parsing, privacy redaction, duplicate detection,
 * account matching, and category rule engine.
 *
 * Security & Privacy Contract:
 * - Immediately rejects OTPs, PINs, CVVs, verification codes, promotional spam, and personal chats.
 * - Redacts raw full account numbers, card numbers, emails, and phone numbers before persistence or AI enrichment.
 * - Never performs unsafe balance mutations; enforces strict gating rules for Automatic Recording mode.
 */
object SmsTransactionEngine {

    private val otpAndSecretPattern = Regex(
        """\b(otp|one[\s-]?time[\s-]?password|verification[\s-]?code|security[\s-]?code|auth(?:entication)?[\s-]?code|login[\s-]?code|upi[\s-]?pin|mpin|tpin|atm[\s-]?pin|cvv|cvc|passcode|secret[\s-]?code|2fa|do not share.{0,24}(?:code|otp|pin))\b""",
        RegexOption.IGNORE_CASE
    )

    private val promoNoisePattern = Regex(
        """\b(pre[\s-]?approved|apply[\s-]?now|avail[\s-]?now|click[\s-]?here|congratulations|you are eligible|instant loan|flat \d+%|up to \d+% off|cashback up to|coupon code|promo code|use code|shop now|limited period|special offer|exclusive offer|win up to|reward points expiring|upgrade your card|refer & earn)\b""",
        RegexOption.IGNORE_CASE
    )

    private val financialExecutionVerbPattern = Regex(
        """\b(debited|credited|spent|paid|withdrawn|wdl|received|deducted|transferred|purchase|charged|sent|refund|refunded|reversed|reversal|failed|declined|unsuccessful|bounced|emi|auto[\s-]?debit|nach|disbursed|deposited|salary)\b""",
        RegexOption.IGNORE_CASE
    )

    private val balanceClausePattern = Regex(
        """(?:avl\.?\s*bal(?:ance)?|avail(?:able)?\.?\s*bal(?:ance)?|clear\s*bal(?:ance)?|a/c\s*bal(?:ance)?|closing\s*bal(?:ance)?|bal(?:ance)?\s*(?:is|:))\s*(?:rs\.?|inr|₹)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )

    private val currencyAmountPattern = Regex(
        """(?:rs\.?|inr|₹)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)\b""",
        RegexOption.IGNORE_CASE
    )

    private val amountAfterVerbPattern = Regex(
        """\b(?:debited|credited|spent|paid|withdrawn|received|deducted|transferred|of|for|by)\s+(?:by\s+)?(?:rs\.?|inr|₹)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)\b""",
        RegexOption.IGNORE_CASE
    )

    private val maskedAccountPatterns = listOf(
        Regex("""(?:a/c|acct|account|ac)\s*(?:no\.?\s*)?(?:ending\s*(?:with|in)?\s*)?(?:x+|\*+)?(\d{3,4})\b""", RegexOption.IGNORE_CASE),
        Regex("""(?:card|cc|dc)\s*(?:no\.?\s*)?(?:ending\s*(?:with|in)?\s*)?(?:x+|\*+)?(\d{4})\b""", RegexOption.IGNORE_CASE),
        Regex("""(?:xx+|x\*+|\*{2,})(\d{3,4})\b""", RegexOption.IGNORE_CASE),
        Regex("""\bending\s+(?:with\s+|in\s+)?(\d{4})\b""", RegexOption.IGNORE_CASE)
    )

    private val referenceIdPatterns = listOf(
        Regex("""\b(?:utr|rrn|upi\s*ref(?:\s*no\.?)?|ref(?:erence)?\s*(?:no\.?|id|#)?|txn\s*(?:id|no\.?|ref)?|imps\s*ref)[:\s#/-]*([A-Za-z0-9]{6,26})\b""", RegexOption.IGNORE_CASE),
        Regex("""\bref\s+([0-9]{8,20})\b""", RegexOption.IGNORE_CASE)
    )

    private val datePatterns = listOf(
        Regex("""\b(\d{1,2}[-/]\d{1,2}[-/]\d{4})\b""") to listOf("dd-MM-yyyy", "dd/MM/yyyy"),
        Regex("""\b(\d{4}-\d{2}-\d{2})\b""") to listOf("yyyy-MM-dd"),
        Regex("""\b(\d{1,2}[-/\s][A-Za-z]{3}[-/\s]\d{2,4})\b""") to listOf("dd-MMM-yyyy", "dd-MMM-yy", "dd MMM yyyy", "dd MMM yy", "dd/MMM/yyyy"),
        Regex("""\b(\d{1,2}[-/]\d{1,2}[-/]\d{2})\b""") to listOf("dd-MM-yy", "dd/MM/yy")
    )

    private val merchantExtractionPatterns = listOf(
        Regex("""\btowards\s+([A-Za-z0-9@._&'\-\s]{2,48}?)(?=\s+(?:on|via|ref|utr|upi|avl|bal|if\s+not|for\s+a/c|from|at\s+\d)|\s*[.,;]|$)""", RegexOption.IGNORE_CASE),
        Regex("""\bpaid\s+to\s+([A-Za-z0-9@._&'\-\s]{2,48}?)(?=\s+(?:on|via|ref|utr|upi|avl|bal|if\s+not|from)|\s*[.,;]|$)""", RegexOption.IGNORE_CASE),
        Regex("""\btransferred\s+to\s+([A-Za-z0-9@._&'\-\s]{2,48}?)(?=\s+(?:on|via|ref|utr|upi|avl|bal|if\s+not|from)|\s*[.,;]|$)""", RegexOption.IGNORE_CASE),
        Regex("""\bspent\s+(?:at|on)\s+([A-Za-z0-9@._&'\-\s]{2,48}?)(?=\s+(?:on\s+\d|via|ref|utr|upi|avl|bal|if\s+not)|\s*[.,;]|$)""", RegexOption.IGNORE_CASE),
        Regex("""\bat\s+([A-Za-z0-9@._&'\-\s]{2,48}?)(?=\s+(?:on\s+\d|via|ref|utr|upi|avl|bal|if\s+not|using)|\s*[.,;]|$)""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:vpa|info|merchant)[:\s/-]+([A-Za-z0-9@._&'\-\s]{2,48}?)(?=\s+(?:on\s+\d|via|ref|utr|avl|bal|if\s+not)|\s*[.,;]|$)""", RegexOption.IGNORE_CASE),
        Regex("""\bto\s+([A-Za-z0-9@._&'\-\s]{2,48}?)(?=\s+(?:on\s+\d|via|ref|utr|upi|avl|bal|if\s+not)|\s*[.,;]|$)""", RegexOption.IGNORE_CASE),
        Regex("""\bfrom\s+([A-Za-z0-9@._&'\-\s]{2,48}?)(?=\s+(?:on\s+\d|via|ref|utr|upi|avl|bal|if\s+not|to\s+your)|\s*[.,;]|$)""", RegexOption.IGNORE_CASE)
    )

    private val bankIdentifiers: List<Pair<Regex, String>> = listOf(
        Regex("""\b(hdfc|hdfcbk|hdfccc|hdfcbn)\b""", RegexOption.IGNORE_CASE) to "HDFC Bank",
        Regex("""\b(sbi|state bank|sbipsg|sbiinb|sbyono|sbicrd|sbiums|cbssbi)\b""", RegexOption.IGNORE_CASE) to "SBI",
        Regex("""\b(icici|icicib|icicic)\b""", RegexOption.IGNORE_CASE) to "ICICI Bank",
        Regex("""\b(axis|axisbk|axiscc)\b""", RegexOption.IGNORE_CASE) to "Axis Bank",
        Regex("""\b(kotak|kotakb|kmbl)\b""", RegexOption.IGNORE_CASE) to "Kotak Bank",
        Regex("""\b(idfc|idfcfb|idfcbk)\b""", RegexOption.IGNORE_CASE) to "IDFC FIRST Bank",
        Regex("""\b(indusind|indusb|indusl)\b""", RegexOption.IGNORE_CASE) to "IndusInd Bank",
        Regex("""\b(yes\s*bank|yesbnk|yesbk)\b""", RegexOption.IGNORE_CASE) to "Yes Bank",
        Regex("""\b(pnb|punjab national|pnbsms|pnbbnk)\b""", RegexOption.IGNORE_CASE) to "PNB",
        Regex("""\b(bob|bank of baroda|bobsms|bobtxns|bobcrd)\b""", RegexOption.IGNORE_CASE) to "Bank of Baroda",
        Regex("""\b(canara|canbnk)\b""", RegexOption.IGNORE_CASE) to "Canara Bank",
        Regex("""\b(union bank|uboi|unionb)\b""", RegexOption.IGNORE_CASE) to "Union Bank",
        Regex("""\b(federal|fedbnk)\b""", RegexOption.IGNORE_CASE) to "Federal Bank",
        Regex("""\b(rbl|rblbnk|rblcrd)\b""", RegexOption.IGNORE_CASE) to "RBL Bank",
        Regex("""\b(amex|american express|amexin)\b""", RegexOption.IGNORE_CASE) to "American Express",
        Regex("""\b(standard chartered|scb|scbank)\b""", RegexOption.IGNORE_CASE) to "Standard Chartered",
        Regex("""\b(hsbc|hsbcin)\b""", RegexOption.IGNORE_CASE) to "HSBC",
        Regex("""\b(au\s*bank|au\s*small|aubank)\b""", RegexOption.IGNORE_CASE) to "AU Small Finance Bank",
        Regex("""\b(paytm|paytmb|pytm)\b""", RegexOption.IGNORE_CASE) to "Paytm",
        Regex("""\b(phonepe|phonpe)\b""", RegexOption.IGNORE_CASE) to "PhonePe",
        Regex("""\b(gpay|google\s*pay|gpayin)\b""", RegexOption.IGNORE_CASE) to "Google Pay",
        Regex("""\b(amazon\s*pay|amzpay)\b""", RegexOption.IGNORE_CASE) to "Amazon Pay",
        Regex("""\b(cred|credin|credcl)\b""", RegexOption.IGNORE_CASE) to "CRED"
    )

    private data class KeywordRule(
        val keywords: List<String>,
        val category: String,
        val subcategory: String? = null,
        val direction: CategoryGroupType = CategoryGroupType.EXPENSE
    )

    private val defaultKeywordDictionary = listOf(
        // Income keywords
        KeywordRule(listOf("salary", "payroll", "monthly pay", "stipend", "wages"), "Salary", "Monthly Salary", CategoryGroupType.INCOME),
        KeywordRule(listOf("interest credited", "int.pd", "sb int", "fd interest", "quarterly interest"), "Interest Income", "Bank Interest", CategoryGroupType.INCOME),
        KeywordRule(listOf("dividend", "mutual fund redemption", "capital gain"), "Investment Returns", "Dividends", CategoryGroupType.INCOME),
        KeywordRule(listOf("rent received", "rental income", "tenant"), "Rental Income", "House Rent", CategoryGroupType.INCOME),
        KeywordRule(listOf("refund", "refunded", "cashback", "reversal credit"), "Refunds", "Merchant Refund", CategoryGroupType.INCOME),

        // Expense keywords
        KeywordRule(listOf("swiggy instamart", "blinkit", "zepto", "bigbasket", "dmart", "d-mart", "jiomart", "reliance fresh", "more supermarket", "supermarket", "grocery", "groceries", "ratnadeep", "spencers"), "Groceries", "Supermarket"),
        KeywordRule(listOf("swiggy", "zomato", "starbucks", "dominos", "mcdonalds", "kfc", "burger king", "pizza hut", "subway", "haldiram", "cafe", "coffee", "restaurant", "dining", "bakery", "eatsure", "behrouz", "chaayos"), "Food & Dining", "Restaurants"),
        KeywordRule(listOf("hpcl", "bpcl", "iocl", "indian oil", "bharat petroleum", "hindustan petroleum", "shell", "nayara", "petrol", "diesel", "fuel pump", "ev charging"), "Fuel", "Petrol"),
        KeywordRule(listOf("uber", "ola", "rapido", "metro rail", "dmrc", "bmrc", "fastag", "nhai", "toll", "parking", "blusmart", "namma yatri"), "Transportation", "Cab & Auto"),
        KeywordRule(listOf("irctc", "makemytrip", "goibibo", "indigo", "air india", "vistara", "akasa", "spicejet", "oyo", "airbnb", "cleartrip", "yatra", "redbus", "agoda", "booking.com", "hotel", "flight"), "Travel", "Flights"),
        KeywordRule(listOf("bescom", "tata power", "adani electricity", "mseb", "mahavitaran", "bses", "airtel", "jio", "vodafone", "bsnl", "act fibernet", "hathway", "broadband", "electricity", "water bill", "indane", "bharatgas", "hp gas", "mahanagar gas", "piped gas", "recharge"), "Utilities", "Electricity"),
        KeywordRule(listOf("netflix", "spotify", "amazon prime", "hotstar", "disney", "youtube premium", "apple.com/bill", "google one", "icloud", "chatgpt", "openai", "notion", "linkedin", "sonyliv", "zee5", "jiohotstar"), "Subscriptions", "Streaming"),
        KeywordRule(listOf("lic ", "hdfc life", "icici prudential", "max life", "sbi life", "acko", "policybazaar", "star health", "hdfc ergo", "niva bupa", "care health", "insurance premium"), "Insurance", "Health Insurance"),
        KeywordRule(listOf("apollo", "1mg", "tata 1mg", "pharmeasy", "medplus", "netmeds", "hospital", "clinic", "pharmacy", "diagnostic", "lal path", "thyrocare", "practo", "manipal", "fortis", "max health"), "Healthcare", "Pharmacy"),
        KeywordRule(listOf("bookmyshow", "pvr", "inox", "cinepolis", "steam", "playstation", "xbox", "cinema", "concert"), "Entertainment", "Movies"),
        KeywordRule(listOf("udemy", "coursera", "unacademy", "school", "college", "university", "tuition", "books", "kindle"), "Education", "Courses"),
        KeywordRule(listOf("nobroker", "house rent", "rent payment", "mygate", "adda", "society maintenance"), "Housing & Rent", "House Rent"),
        KeywordRule(listOf("nykaa", "urban company", "salon", "cult.fit", "cultfit", "gym", "fitness", "sephora"), "Personal Care", "Fitness & Gym"),
        KeywordRule(listOf("amazon", "flipkart", "myntra", "ajio", "meesho", "croma", "reliance digital", "vijay sales", "apple store", "zara", "decathlon", "ikea", "tata cliq", "westside", "shoppers stop"), "Shopping", "Online Shopping")
    )

    /**
     * Immediately rejects OTPs, security credentials, promotional spam, and non-financial personal SMS.
     */
    fun isOtpOrNoise(sender: String, body: String): Boolean {
        val trimmed = body.trim()
        if (trimmed.length < 15) return true
        if (otpAndSecretPattern.containsMatchIn(trimmed)) return true

        val hasAmount = currencyAmountPattern.containsMatchIn(trimmed)
        val hasVerb = financialExecutionVerbPattern.containsMatchIn(trimmed)
        if (!hasAmount || !hasVerb) return true

        if (promoNoisePattern.containsMatchIn(trimmed)) {
            // Only allow if it explicitly looks like a concrete posted transaction (debited/credited/spent/withdrawn)
            val hasConcretePostedVerb = Regex(
                """\b(is\s+debited|is\s+credited|has\s+been\s+debited|has\s+been\s+credited|debited\s+(?:by|for|with)|credited\s+(?:by|with)|spent\s+on|withdrawn\s+at)\b""",
                RegexOption.IGNORE_CASE
            ).containsMatchIn(trimmed)
            if (!hasConcretePostedVerb) return true
        }
        return false
    }

    /**
     * Strips/masks raw sensitive numbers (full account/card numbers, mobile numbers, emails)
     * while keeping masked last-4 suffixes intact for verification.
     */
    fun redactSensitiveData(body: String): String {
        var text = body.replace(Regex("""\s+"""), " ").trim()
        // Redact email addresses
        text = text.replace(Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}"""), "[email]")
        // Redact standalone 10-16 digit numbers (account/card/phone numbers), keeping last 4 if >=12 digits
        text = text.replace(Regex("""(?<![A-Za-z0-9])(\+91[\s-]?)?(\d{10,16})(?![A-Za-z0-9])""")) { m ->
            val digits = m.groupValues[2]
            if (digits.length == 10 && digits.first() in listOf('6', '7', '8', '9')) {
                "[phone]"
            } else {
                "XXXX${digits.takeLast(4)}"
            }
        }
        return text.take(380)
    }

    /**
     * Deterministic SHA-256 fingerprint for deduplicating identical SMS alerts.
     */
    fun computeFingerprint(sender: String, body: String, dateMillis: Long): String {
        val normalizedSender = normalizeSender(sender)
        val normalizedBody = redactSensitiveData(body).lowercase(Locale.ENGLISH)
            .replace(Regex("""\s+"""), " ")
            .trim()
        val minuteBucket = dateMillis / 60_000L
        val seed = "$normalizedSender|$minuteBucket|$normalizedBody"
        val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun normalizeSender(sender: String): String {
        val upper = sender.trim().uppercase(Locale.ENGLISH)
        // Strip Indian DLT 2-letter operator/circle prefix like VM-, AD-, JK-, TX-, AX-
        return upper.replace(Regex("""^[A-Z]{2}[- ]"""), "")
    }

    /**
     * Merges default system categories with user-saved custom or customized categories.
     */
    fun mergeCategories(userCategories: List<FinanceCategory>, userId: String = ""): List<FinanceCategory> {
        val defaults = FinanceCategories.defaultCategoryEntities(userId)
        val byId = LinkedHashMap<String, FinanceCategory>()
        defaults.forEach { byId[it.id] = it }

        // User records override defaults with matching id or name+group, or append as custom
        userCategories.forEach { custom ->
            val matchedDefault = byId.values.firstOrNull {
                it.id == custom.id || (it.name.equals(custom.name, ignoreCase = true) && it.groupType == custom.groupType)
            }
            if (matchedDefault != null) {
                byId.remove(matchedDefault.id)
            }
            byId[custom.id.ifBlank { "usr_${custom.name.lowercase(Locale.ENGLISH)}" }] = custom
        }
        return byId.values.sortedWith(compareBy<FinanceCategory> { it.groupType }.thenBy { it.sortOrder }.thenBy { it.name })
    }

    /**
     * Full deterministic on-device SMS parser.
     * Returns null if message is OTP, promotional spam, or lacks an extractable financial transaction.
     */
    fun parseSms(
        sender: String,
        body: String,
        receivedAtMillis: Long,
        categories: List<FinanceCategory> = FinanceCategories.defaultCategoryEntities(),
        rules: List<CategoryRule> = emptyList(),
        accounts: List<FinancialAccount> = emptyList()
    ): SmsParsedDraft? {
        if (isOtpOrNoise(sender, body)) return null

        val redacted = redactSensitiveData(body)
        val lower = body.lowercase(Locale.ENGLISH)

        // 1. Extract available balance first so we never mistake it for the transaction amount
        val balanceMatch = balanceClausePattern.find(body)
        val availableBalancePaise = balanceMatch?.groupValues?.getOrNull(1)?.let { parseAmountToPaise(it) }
        val bodyWithoutBalance = if (balanceMatch != null) {
            body.removeRange(balanceMatch.range)
        } else body

        // 2. Extract primary transaction amount
        val amountPaise = extractPrimaryAmountPaise(bodyWithoutBalance) ?: return null
        if (amountPaise <= 0L) return null

        // 3. Determine lifecycle status
        val lifecycleStatus = detectLifecycleStatus(lower)

        // 4. Identify bank & masked account digits
        val bankName = detectBankName(sender, body)
        val maskedDigits = extractMaskedAccountDigits(body)

        // 5. Identify payment method & reference ID
        val paymentMethod = detectPaymentMethod(lower)
        val referenceId = extractReferenceId(body)

        // 6. Determine direction & transaction kind
        val detectedKind = detectKind(lower, paymentMethod, lifecycleStatus)

        // 7. Extract date (fallback to receivedAtMillis)
        val txDateMillis = extractDateMillis(body, receivedAtMillis)

        // 8. Extract merchant / counterparty
        val rawMerchant = extractMerchant(body, detectedKind, bankName)
        val cleanMerchant = normalizeMerchantName(rawMerchant, detectedKind, bankName)
        val counterparty = if (detectedKind == SmsDetectedKind.ACCOUNT_TRANSFER || detectedKind == SmsDetectedKind.INCOME) {
            cleanMerchant
        } else null

        // 9. Categorize with precedence: User Rules > Kind Mapping > Keyword Dictionary > Fallback
        val activeCategories = mergeCategories(categories).filter { !it.archived }
        val (suggestedCategory, suggestedSubcategory, categoryReason, usedStrongCategoryMatch) = categorizeTransaction(
            merchant = cleanMerchant,
            bodyLower = lower,
            detectedKind = detectedKind,
            rules = rules,
            activeCategories = activeCategories
        )

        // 10. Compute confidence score (0..100)
        var confidence = 45
        if (bankName != null) confidence += 15
        if (maskedDigits != null) confidence += 10
        if (cleanMerchant.isNotBlank() && !isGenericMerchant(cleanMerchant)) confidence += 10
        if (!referenceId.isNullOrBlank()) confidence += 10
        if (usedStrongCategoryMatch) confidence += 10
        if (lifecycleStatus != SmsTxLifecycleStatus.COMPLETED) {
            confidence = (confidence - 20).coerceAtLeast(35)
        }
        confidence = confidence.coerceIn(0, 100)

        val description = buildCleanDescription(
            kind = detectedKind,
            merchant = cleanMerchant,
            paymentMethod = paymentMethod,
            bankName = bankName,
            maskedDigits = maskedDigits,
            lifecycleStatus = lifecycleStatus
        )

        val fingerprint = computeFingerprint(sender, body, receivedAtMillis)
        val needsAiEnrichment = lifecycleStatus == SmsTxLifecycleStatus.COMPLETED &&
            (confidence < 75 || isGenericMerchant(cleanMerchant) || !usedStrongCategoryMatch)

        return SmsParsedDraft(
            messageFingerprint = fingerprint,
            senderAddress = sender.trim().take(64),
            bankName = bankName,
            maskedAccountDigits = maskedDigits,
            detectedKind = detectedKind,
            lifecycleStatus = lifecycleStatus,
            amountPaise = amountPaise,
            availableBalancePaise = availableBalancePaise,
            merchantName = cleanMerchant.take(120),
            counterpartyName = counterparty?.take(120),
            paymentMethod = paymentMethod,
            referenceId = referenceId?.take(100),
            transactionDateMillis = txDateMillis,
            suggestedCategory = suggestedCategory.take(60),
            suggestedSubcategory = suggestedSubcategory?.take(60),
            categoryReason = categoryReason.take(240),
            description = description.take(300),
            confidenceScore = confidence,
            redactedPreview = redacted,
            needsAiEnrichment = needsAiEnrichment
        )
    }

    /**
     * Matches extracted masked last-4 account digits (and optional bank name) to user's active accounts.
     * Never guesses if unmatched or ambiguous across multiple accounts.
     */
    fun matchAccount(
        maskedDigits: String?,
        bankName: String?,
        accounts: List<FinancialAccount>
    ): FinancialAccount? {
        val eligible = accounts.filter { !it.archived && !it.manualAsset }
        if (eligible.isEmpty()) return null

        val cleanDigits = maskedDigits?.filter { it.isDigit() }?.takeLast(4).orEmpty()
        if (cleanDigits.length < 3) {
            // Without masked digits, only match if bankName uniquely matches a single wallet/bank account name
            // Never auto-map ambiguous or generic accounts when digits are absent
            return null
        }

        val digitMatches = eligible.filter { acc ->
            val accDigits = acc.maskedAccountNumber?.filter { it.isDigit() }.orEmpty()
            accDigits.isNotEmpty() && (accDigits.endsWith(cleanDigits) || cleanDigits.endsWith(accDigits))
        }

        if (digitMatches.size == 1) {
            val single = digitMatches.first()
            // Double-check there isn't a conflicting bank name (e.g. SMS from ICICI XX1234 vs HDFC Savings XX1234)
            if (bankName != null && hasConflictingBankName(bankName, single.name)) {
                return null
            }
            return single
        }

        if (digitMatches.size > 1 && !bankName.isNullOrBlank()) {
            val bankToken = bankName.substringBefore(" ").lowercase(Locale.ENGLISH)
            val narrowed = digitMatches.filter { it.name.lowercase(Locale.ENGLISH).contains(bankToken) }
            if (narrowed.size == 1) return narrowed.first()
        }

        return null
    }

    private fun hasConflictingBankName(smsBank: String, accountName: String): Boolean {
        val smsToken = smsBank.substringBefore(" ").lowercase(Locale.ENGLISH)
        val accLower = accountName.lowercase(Locale.ENGLISH)
        if (accLower.contains(smsToken)) return false
        val knownBanks = listOf("hdfc", "sbi", "icici", "axis", "kotak", "idfc", "indusind", "yes", "pnb", "bob", "federal", "rbl", "amex", "hsbc", "paytm", "phonepe")
        val accountExplicitBank = knownBanks.firstOrNull { accLower.contains(it) }
        return accountExplicitBank != null && accountExplicitBank != smsToken
    }

    /**
     * Multi-signal duplicate detector across both recorded Ledger transactions and existing SMS candidates.
     */
    fun detectDuplicate(
        draft: SmsParsedDraft,
        matchedAccountId: String?,
        existingLedger: List<LedgerTransaction>,
        existingCandidates: List<SmsTransactionCandidate>
    ): SmsDuplicateMatch? {
        // 1. Exact message fingerprint match
        existingCandidates.firstOrNull {
            it.messageFingerprint == draft.messageFingerprint
        }?.let { match ->
            return SmsDuplicateMatch(
                existingId = match.id,
                isLedgerEntry = false,
                reason = "Identical SMS already processed (${SmsReviewStatus.fromRaw(match.reviewStatus).label})"
            )
        }
        existingLedger.firstOrNull {
            !it.sourceFingerprint.isNullOrBlank() && it.sourceFingerprint == draft.messageFingerprint
        }?.let { match ->
            return SmsDuplicateMatch(
                existingId = match.id,
                isLedgerEntry = true,
                reason = "Already saved to ledger from this SMS"
            )
        }

        // 2. Exact bank reference ID / UTR match with same amount
        val ref = draft.referenceId?.trim()?.takeIf { it.length >= 6 }
        if (ref != null) {
            existingLedger.firstOrNull {
                !it.referenceId.isNullOrBlank() &&
                    it.referenceId.equals(ref, ignoreCase = true) &&
                    it.amountPaise == draft.amountPaise
            }?.let { match ->
                return SmsDuplicateMatch(
                    existingId = match.id,
                    isLedgerEntry = true,
                    reason = "Matches ledger transaction with same reference ($ref)"
                )
            }
            existingCandidates.firstOrNull {
                it.reviewStatus != SmsReviewStatus.IGNORED.name &&
                    !it.referenceId.isNullOrBlank() &&
                    it.referenceId.equals(ref, ignoreCase = true) &&
                    it.amountPaise == draft.amountPaise
            }?.let { match ->
                return SmsDuplicateMatch(
                    existingId = match.id,
                    isLedgerEntry = false,
                    reason = "Matches detected SMS with same reference ($ref)"
                )
            }
        }

        // 3. Multi-signal amount + direction + account + timestamp window (+ merchant similarity)
        val draftIsDebit = draft.detectedKind.isDebit
        val fifteenMinMs = 15L * 60L * 1000L
        val oneDayMs = 24L * 60L * 60L * 1000L

        existingLedger.firstOrNull { tx ->
            val txType = LedgerTxType.fromRaw(tx.txType)
            val txIsDebit = !txType.isInflow
            if (tx.amountPaise != draft.amountPaise || txIsDebit != draftIsDebit) return@firstOrNull false
            val timeDiff = abs(tx.dateMillis - draft.transactionDateMillis)
            val sameAccount = matchedAccountId != null && tx.accountId == matchedAccountId
            val similarMerchant = merchantsMatch(draft.merchantName, tx.relatedEntityName ?: tx.notes.orEmpty())
            (timeDiff <= fifteenMinMs && (sameAccount || similarMerchant)) ||
                (timeDiff <= oneDayMs && sameAccount && similarMerchant)
        }?.let { match ->
            return SmsDuplicateMatch(
                existingId = match.id,
                isLedgerEntry = true,
                reason = "Matches existing ledger entry (${IndianCurrencyFormatter.formatPaise(match.amountPaise)} on ${FinanceDateUtils.formatDate(match.dateMillis)})"
            )
        }

        existingCandidates.firstOrNull { cand ->
            if (cand.reviewStatus == SmsReviewStatus.IGNORED.name) return@firstOrNull false
            val candIsDebit = SmsDetectedKind.fromRaw(cand.detectedKind).isDebit
            if (cand.amountPaise != draft.amountPaise || candIsDebit != draftIsDebit) return@firstOrNull false
            val timeDiff = abs(cand.transactionDateMillis - draft.transactionDateMillis)
            val sameAccount = (matchedAccountId != null && cand.matchedAccountId == matchedAccountId) ||
                (!draft.maskedAccountDigits.isNullOrBlank() && cand.maskedAccountDigits == draft.maskedAccountDigits)
            val similarMerchant = merchantsMatch(draft.merchantName, cand.merchantName)
            (timeDiff <= fifteenMinMs && (sameAccount || similarMerchant)) ||
                (timeDiff <= oneDayMs && sameAccount && similarMerchant)
        }?.let { match ->
            return SmsDuplicateMatch(
                existingId = match.id,
                isLedgerEntry = false,
                reason = "Duplicate SMS alert for same amount & merchant (${match.merchantName})"
            )
        }

        return null
    }

    /**
     * Enforces strict safety gates for Automatic Recording Mode.
     * Pending/Failed/Reversed, duplicates, unknown accounts, and complex/ambiguous transfers
     * are NEVER auto-recorded and always routed to the Review Center.
     */
    fun shouldAutoRecord(
        mode: SmsRecordingMode,
        draft: SmsParsedDraft,
        matchedAccount: FinancialAccount?,
        duplicate: SmsDuplicateMatch?
    ): Boolean {
        if (mode != SmsRecordingMode.AUTOMATIC) return false
        if (draft.lifecycleStatus != SmsTxLifecycleStatus.COMPLETED) return false
        if (draft.confidenceScore < 85) return false
        if (duplicate != null) return false
        if (matchedAccount == null) return false
        return draft.detectedKind in setOf(
            SmsDetectedKind.EXPENSE,
            SmsDetectedKind.INCOME,
            SmsDetectedKind.REFUND
        )
    }

    /**
     * Maps detected SMS kind to the proper LedgerTxType to preserve strict accounting hygiene
     * (transfers, CC bill payments, and ATM cash withdrawals never inflate income or expenses).
     */
    fun toLedgerTxType(kind: SmsDetectedKind): LedgerTxType = when (kind) {
        SmsDetectedKind.EXPENSE -> LedgerTxType.EXPENSE_PAID
        SmsDetectedKind.INCOME, SmsDetectedKind.REFUND -> LedgerTxType.INCOME_RECEIVED
        SmsDetectedKind.ACCOUNT_TRANSFER,
        SmsDetectedKind.CREDIT_CARD_PAYMENT,
        SmsDetectedKind.CASH_WITHDRAWAL,
        SmsDetectedKind.INVESTMENT -> LedgerTxType.ACCOUNT_TRANSFER
        SmsDetectedKind.LOAN_EMI -> LedgerTxType.EMI_PAID
        SmsDetectedKind.LOAN_DISBURSEMENT -> LedgerTxType.LOAN_DISBURSED
    }

    /**
     * Computes Review Center KPIs, categorization accuracy, and suggested automatic rules
     * from repeated user corrections / approvals.
     */
    fun computeReviewMetrics(
        candidates: List<SmsTransactionCandidate>,
        rules: List<CategoryRule>
    ): SmsReviewMetrics {
        val total = candidates.size
        val autoRecorded = candidates.count { it.reviewStatus == SmsReviewStatus.AUTO_RECORDED.name }
        val awaiting = candidates.count { it.reviewStatus == SmsReviewStatus.AWAITING_REVIEW.name }
        val duplicates = candidates.count { it.reviewStatus == SmsReviewStatus.DUPLICATE.name }
        val failedOrReversed = candidates.count {
            it.lifecycleStatus == SmsTxLifecycleStatus.FAILED.name ||
                it.lifecycleStatus == SmsTxLifecycleStatus.REVERSED.name ||
                it.lifecycleStatus == SmsTxLifecycleStatus.PENDING.name
        }
        val unrecognizedAcc = candidates.count {
            it.reviewStatus == SmsReviewStatus.AWAITING_REVIEW.name && it.matchedAccountId.isNullOrBlank()
        }

        val finalized = candidates.filter {
            it.reviewStatus == SmsReviewStatus.APPROVED.name || it.reviewStatus == SmsReviewStatus.AUTO_RECORDED.name
        }
        val accuracy = if (finalized.isEmpty()) {
            100f
        } else {
            val unchanged = finalized.count { !it.userCorrectedCategory }
            (unchanged.toFloat() / finalized.size.toFloat()) * 100f
        }

        // Suggest new CategoryRules when a merchant was corrected or approved 2+ times to the same category without an existing rule
        val existingRuleKeywords = rules.filter { it.active }.map { it.keyword.trim().lowercase(Locale.ENGLISH) }.toSet()
        val merchantGroups = finalized
            .filter { it.merchantName.isNotBlank() && !isGenericMerchant(it.merchantName) }
            .groupBy { it.merchantName.trim().lowercase(Locale.ENGLISH) }

        val suggestions = mutableListOf<SuggestedCategoryRule>()
        merchantGroups.forEach { (merchantKey, items) ->
            if (merchantKey.length < 3 || merchantKey in existingRuleKeywords) return@forEach
            val byCategory = items.groupBy { it.suggestedCategory }
            val topEntry = byCategory.maxByOrNull { it.value.size } ?: return@forEach
            val hasCorrection = topEntry.value.any { it.userCorrectedCategory }
            if (topEntry.value.size >= 2 || (hasCorrection && topEntry.value.size >= 1)) {
                val sample = topEntry.value.first()
                val direction = directionForKind(SmsDetectedKind.fromRaw(sample.detectedKind))
                suggestions += SuggestedCategoryRule(
                    merchantKeyword = sample.merchantName.trim(),
                    suggestedCategory = topEntry.key,
                    suggestedSubcategory = sample.suggestedSubcategory,
                    txDirection = direction,
                    occurrenceCount = topEntry.value.size
                )
            }
        }

        return SmsReviewMetrics(
            totalDetectedCount = total,
            autoRecordedCount = autoRecorded,
            awaitingReviewCount = awaiting,
            duplicateFlaggedCount = duplicates,
            failedOrReversedCount = failedOrReversed,
            unrecognizedAccountCount = unrecognizedAcc,
            categorizationAccuracyPercent = accuracy,
            suggestedRules = suggestions.sortedByDescending { it.occurrenceCount }.take(5)
        )
    }

    fun directionForKind(kind: SmsDetectedKind): String = when (kind) {
        SmsDetectedKind.INCOME, SmsDetectedKind.REFUND -> "INCOME"
        SmsDetectedKind.EXPENSE -> "EXPENSE"
        else -> "FINANCIAL_ACTIVITY"
    }

    // ---- Private Extraction Helpers ----

    private fun extractPrimaryAmountPaise(textWithoutBalance: String): Long? {
        currencyAmountPattern.find(textWithoutBalance)?.groupValues?.getOrNull(1)?.let { raw ->
            parseAmountToPaise(raw)?.takeIf { it > 0L }?.let { return it }
        }
        amountAfterVerbPattern.find(textWithoutBalance)?.groupValues?.getOrNull(1)?.let { raw ->
            parseAmountToPaise(raw)?.takeIf { it > 0L }?.let { return it }
        }
        return null
    }

    private fun parseAmountToPaise(raw: String): Long? {
        val cleaned = raw.replace(",", "").trim()
        return try {
            BigDecimal(cleaned)
                .multiply(BigDecimal(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    private fun detectLifecycleStatus(lower: String): SmsTxLifecycleStatus {
        return when {
            Regex("""\b(reversed|reversal|auto[\s-]?reversed|rolled\s+back|chargeback)\b""").containsMatchIn(lower) ->
                SmsTxLifecycleStatus.REVERSED
            Regex("""\b(failed|declined|unsuccessful|rejected|could\s+not\s+be\s+processed|insufficient\s+(?:fund|balance)|not\s+completed|bounced|returned\s+unpaid)\b""").containsMatchIn(lower) ->
                SmsTxLifecycleStatus.FAILED
            Regex("""\b(pending|initiated|in\s+progress|under\s+process|will\s+be\s+debited|scheduled\s+for|upcoming\s+emi|mandate\s+scheduled)\b""").containsMatchIn(lower) ->
                SmsTxLifecycleStatus.PENDING
            Regex("""\b(bill\s+generated|statement\s+generated|total\s+due|minimum\s+due|payment\s+due\s+on)\b""").containsMatchIn(lower) &&
                !Regex("""\b(debited|credited|paid|spent|withdrawn|received)\b""").containsMatchIn(lower) ->
                SmsTxLifecycleStatus.INFORMATIONAL
            else -> SmsTxLifecycleStatus.COMPLETED
        }
    }

    private fun detectBankName(sender: String, body: String): String? {
        val combined = "$sender $body"
        return bankIdentifiers.firstOrNull { (regex, _) -> regex.containsMatchIn(combined) }?.second
    }

    private fun extractMaskedAccountDigits(body: String): String? {
        for (pattern in maskedAccountPatterns) {
            val match = pattern.find(body)
            val digits = match?.groupValues?.getOrNull(1)?.filter { it.isDigit() }
            if (!digits.isNullOrBlank() && digits.length in 3..4) {
                return digits
            }
        }
        return null
    }

    private fun detectPaymentMethod(lower: String): PaymentMethod {
        return when {
            Regex("""\b(atm|cash\s+withdrawal|cash\s+wdl|nfs\s+cash)\b""").containsMatchIn(lower) -> PaymentMethod.ATM
            Regex("""\b(upi|vpa|gpay|phonepe|bhim|@ok|@ybl|@ibl|@axl|@paytm)\b""").containsMatchIn(lower) -> PaymentMethod.UPI
            Regex("""\b(credit\s+card|cc\s+xx|cc\s+ending|amex|regalia|infinia|millennia|magnus)\b""").containsMatchIn(lower) -> PaymentMethod.CREDIT_CARD
            Regex("""\b(debit\s+card|dc\s+xx|pos\s+|ecom\s+|rupay)\b""").containsMatchIn(lower) -> PaymentMethod.DEBIT_CARD
            Regex("""\bimps\b""").containsMatchIn(lower) -> PaymentMethod.IMPS
            Regex("""\bneft\b""").containsMatchIn(lower) -> PaymentMethod.NEFT
            Regex("""\b(net\s*banking|rtgs)\b""").containsMatchIn(lower) -> PaymentMethod.NET_BANKING
            Regex("""\b(auto[\s-]?debit|nach|ecs|e[\s-]?mandate|standing\s+instruction)\b""").containsMatchIn(lower) -> PaymentMethod.AUTO_DEBIT
            Regex("""\b(paytm\s+wallet|amazon\s+pay\s+balance|mobikwik|wallet)\b""").containsMatchIn(lower) -> PaymentMethod.WALLET
            Regex("""\b(transfer|credited|debited)\b""").containsMatchIn(lower) -> PaymentMethod.BANK_TRANSFER
            else -> PaymentMethod.OTHER
        }
    }

    private fun extractReferenceId(body: String): String? {
        for (pattern in referenceIdPatterns) {
            val m = pattern.find(body)
            val candidate = m?.groupValues?.getOrNull(1)?.trim()
            if (!candidate.isNullOrBlank() && candidate.any { it.isDigit() }) {
                return candidate
            }
        }
        return null
    }

    private fun detectKind(
        lower: String,
        method: PaymentMethod,
        lifecycleStatus: SmsTxLifecycleStatus
    ): SmsDetectedKind {
        val hasCreditVerb = Regex("""\b(credited|received|deposited|refunded|refund\s+of|cashback\s+of|salary\s+credited)\b""").containsMatchIn(lower)
        val hasDebitVerb = Regex("""\b(debited|spent|paid|withdrawn|wdl|deducted|purchase|charged|sent|transferred\s+from)\b""").containsMatchIn(lower)

        // Specific high-priority financial activity kinds
        if (Regex("""\b(refund|refunded|cashback\s+credited)\b""").containsMatchIn(lower) && (hasCreditVerb || !hasDebitVerb)) {
            return SmsDetectedKind.REFUND
        }
        if (Regex("""\b(loan\s+disbursed|loan\s+amount\s+credited|disbursement\s+credited)\b""").containsMatchIn(lower)) {
            return SmsDetectedKind.LOAN_DISBURSEMENT
        }
        if (Regex("""\b(salary|payroll|monthly\s+pay)\b""").containsMatchIn(lower) && hasCreditVerb) {
            return SmsDetectedKind.INCOME
        }
        if (method == PaymentMethod.ATM || Regex("""\b(cash\s+withdrawn|withdrawn\s+at\s+atm|atm\s+withdrawal|cash\s+wdl)\b""").containsMatchIn(lower)) {
            return SmsDetectedKind.CASH_WITHDRAWAL
        }
        if (Regex("""\b(credit\s+card\s+(?:bill|payment|dues)|payment\s+towards\s+(?:your\s+)?credit\s+card|card\s+bill\s+payment|cred\s+club)\b""").containsMatchIn(lower)) {
            return SmsDetectedKind.CREDIT_CARD_PAYMENT
        }
        if (Regex("""\b(emi|loan\s+installment|loan\s+repayment|equated\s+monthly)\b""").containsMatchIn(lower) && !hasCreditVerb) {
            return SmsDetectedKind.LOAN_EMI
        }
        if (Regex("""\b(zerodha|groww|kuvera|mutual\s+fund|sip\s+for|iccl|indian\s+clearing|nps\s+tier|ppf\s+deposit|fd\s+booked|fixed\s+deposit)\b""").containsMatchIn(lower) && !hasCreditVerb) {
            return SmsDetectedKind.INVESTMENT
        }
        if (Regex("""\b(self\s+transfer|own\s+account|transferred\s+to\s+a/c|fund\s+transfer|a/c\s+transfer)\b""").containsMatchIn(lower) ||
            ((method == PaymentMethod.NEFT || method == PaymentMethod.IMPS || method == PaymentMethod.NET_BANKING) &&
                hasDebitVerb &&
                !Regex("""\b(amazon|flipkart|swiggy|zomato|uber|ola|rent|bill|electricity|grocery|hospital|hotel|flight)\b""").containsMatchIn(lower))
        ) {
            return SmsDetectedKind.ACCOUNT_TRANSFER
        }

        // Standard credit vs debit
        if (hasCreditVerb && !hasDebitVerb) return SmsDetectedKind.INCOME
        if (hasDebitVerb) return SmsDetectedKind.EXPENSE
        if (hasCreditVerb) return SmsDetectedKind.INCOME
        return if (lifecycleStatus == SmsTxLifecycleStatus.REVERSED) SmsDetectedKind.REFUND else SmsDetectedKind.EXPENSE
    }

    private fun extractDateMillis(body: String, fallbackMillis: Long): Long {
        for ((regex, formats) in datePatterns) {
            val match = regex.find(body) ?: continue
            val raw = match.groupValues.getOrNull(1)?.trim() ?: continue
            for (fmt in formats) {
                try {
                    val sdf = SimpleDateFormat(fmt, Locale.ENGLISH).apply { isLenient = false }
                    val parsed = sdf.parse(raw) ?: continue
                    val cal = Calendar.getInstance().apply { time = parsed }
                    val year = cal.get(Calendar.YEAR)
                    if (year in 2020..2035) {
                        // Preserve time of day from receivedAtMillis if SMS only had a date
                        val recvCal = Calendar.getInstance().apply { timeInMillis = fallbackMillis }
                        cal.set(Calendar.HOUR_OF_DAY, recvCal.get(Calendar.HOUR_OF_DAY))
                        cal.set(Calendar.MINUTE, recvCal.get(Calendar.MINUTE))
                        cal.set(Calendar.SECOND, recvCal.get(Calendar.SECOND))
                        return cal.timeInMillis
                    }
                } catch (_: Exception) {
                    // Try next format
                }
            }
        }
        return fallbackMillis
    }

    private fun extractMerchant(body: String, kind: SmsDetectedKind, bankName: String?): String {
        val bodyWithoutBal = balanceClausePattern.find(body)?.let { body.removeRange(it.range) } ?: body
        for (pattern in merchantExtractionPatterns) {
            val m = pattern.find(bodyWithoutBal) ?: continue
            val candidate = m.groupValues.getOrNull(1)?.trim().orEmpty()
            val cleaned = cleanRawMerchantToken(candidate)
            if (cleaned.length >= 2 && !isStopwordMerchant(cleaned)) {
                return cleaned
            }
        }
        // Fallback: look for VPA handle like merchant@okaxis
        val vpaMatch = Regex("""\b([A-Za-z0-9._-]{2,30})@(?:ok\w+|ybl|ibl|axl|paytm|upi|icici|hdfcbank)\b""", RegexOption.IGNORE_CASE)
            .find(bodyWithoutBal)
        if (vpaMatch != null) {
            val handle = cleanRawMerchantToken(vpaMatch.groupValues[1])
            if (handle.length >= 2) return handle
        }

        return when (kind) {
            SmsDetectedKind.CASH_WITHDRAWAL -> "${bankName ?: "Bank"} ATM"
            SmsDetectedKind.CREDIT_CARD_PAYMENT -> "${bankName ?: "Credit"} Card Bill"
            SmsDetectedKind.LOAN_EMI -> "${bankName ?: "Bank"} Loan EMI"
            SmsDetectedKind.LOAN_DISBURSEMENT -> "${bankName ?: "Bank"} Loan Disbursement"
            SmsDetectedKind.ACCOUNT_TRANSFER -> "Bank Transfer"
            SmsDetectedKind.REFUND -> "Merchant Refund"
            else -> bankName ?: "Bank Transaction"
        }
    }

    private fun cleanRawMerchantToken(raw: String): String {
        var s = raw
            .replace(Regex("""^(?:upi|pos|ecom|vps|ips|imps|neft|rtgs|mmt|bil|inb)[/\s-]+""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""@(?:ok\w+|ybl|ibl|axl|paytm|upi|icici|hdfcbank)$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\b(?:a/c|acct|account)\s*(?:xx+|\*+)?\d{3,4}\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\b(?:not\s+you|call\s+\d+|sms\s+block).*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""[*_]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '-', '.', '/', ':', ',')
        if (s.length > 48) s = s.take(48).trim()
        return s
    }

    private fun isStopwordMerchant(token: String): Boolean {
        val low = token.lowercase(Locale.ENGLISH)
        return low in setOf(
            "your", "your account", "your a/c", "a/c", "account", "inr", "rs", "bank",
            "upi", "imps", "neft", "rtgs", "card", "credit card", "debit card", "the", "a", "an"
        ) || low.all { it.isDigit() || it == 'x' || it == '*' }
    }

    private fun normalizeMerchantName(raw: String, kind: SmsDetectedKind, bankName: String?): String {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) {
            return when (kind) {
                SmsDetectedKind.CASH_WITHDRAWAL -> "${bankName ?: "Bank"} ATM"
                SmsDetectedKind.CREDIT_CARD_PAYMENT -> "Credit Card Payment"
                SmsDetectedKind.LOAN_EMI -> "Loan EMI"
                else -> "Bank Transaction"
            }
        }
        // Preserve well-known acronyms/brands cleanly
        val lower = cleaned.lowercase(Locale.ENGLISH)
        val canonicalMap = mapOf(
            "amazon" to "Amazon",
            "amazon pay" to "Amazon Pay",
            "amazon.in" to "Amazon",
            "amzn" to "Amazon",
            "flipkart" to "Flipkart",
            "swiggy" to "Swiggy",
            "zomato" to "Zomato",
            "uber" to "Uber",
            "ola" to "Ola",
            "netflix" to "Netflix",
            "spotify" to "Spotify",
            "irctc" to "IRCTC",
            "hpcl" to "HPCL Petrol",
            "bpcl" to "BPCL Petrol",
            "iocl" to "Indian Oil",
            "bescom" to "BESCOM",
            "airtel" to "Airtel",
            "jio" to "Jio",
            "dmart" to "DMart",
            "blinkit" to "Blinkit",
            "zepto" to "Zepto",
            "bigbasket" to "BigBasket",
            "zerodha" to "Zerodha",
            "groww" to "Groww",
            "cred" to "CRED"
        )
        canonicalMap[lower]?.let { return it }

        // Title case words while keeping short uppercase acronyms (UPI/ATM/EMI/HDFC/SBI/ICICI)
        val acronyms = setOf("UPI", "ATM", "EMI", "HDFC", "SBI", "ICICI", "IDFC", "PNB", "BOB", "RBL", "IRCTC", "HPCL", "BPCL", "IOCL", "CRED", "PVR", "INOX")
        return cleaned.split(" ").filter { it.isNotBlank() }.joinToString(" ") { word ->
            val up = word.uppercase(Locale.ENGLISH)
            if (up in acronyms) up
            else word.lowercase(Locale.ENGLISH).replaceFirstChar { it.titlecase(Locale.ENGLISH) }
        }
    }

    private fun isGenericMerchant(merchant: String): Boolean {
        val low = merchant.lowercase(Locale.ENGLISH)
        return low in setOf("bank transaction", "bank transfer", "merchant refund", "unknown", "hdfc bank", "sbi", "icici bank", "axis bank")
    }

    private data class CategoryResolution(
        val category: String,
        val subcategory: String?,
        val reason: String,
        val strongMatch: Boolean
    )

    private fun categorizeTransaction(
        merchant: String,
        bodyLower: String,
        detectedKind: SmsDetectedKind,
        rules: List<CategoryRule>,
        activeCategories: List<FinanceCategory>
    ): CategoryResolution {
        val targetDirection = directionForKind(detectedKind)
        val merchantLower = merchant.lowercase(Locale.ENGLISH)

        // 1. Highest priority: Explicit user-defined CategoryRules (never overridden!)
        val activeRules = rules.filter { it.active && it.keyword.trim().length >= 2 }
            .sortedByDescending { it.keyword.length }
        val matchedRule = activeRules.firstOrNull { rule ->
            val kw = rule.keyword.trim().lowercase(Locale.ENGLISH)
            val directionMatches = rule.txDirection == targetDirection ||
                (detectedKind == SmsDetectedKind.REFUND && rule.txDirection == "INCOME")
            if (!directionMatches) return@firstOrNull false
            when (rule.matchField.uppercase(Locale.ENGLISH)) {
                "MERCHANT" -> merchantLower.contains(kw)
                "DESCRIPTION" -> bodyLower.contains(kw)
                else -> merchantLower.contains(kw) || bodyLower.contains(kw)
            }
        }
        if (matchedRule != null) {
            return CategoryResolution(
                category = matchedRule.category,
                subcategory = matchedRule.subcategory,
                reason = "Matched your rule: \"${matchedRule.keyword}\" → ${matchedRule.category}",
                strongMatch = true
            )
        }

        // 2. Kind-specific financial activities
        when (detectedKind) {
            SmsDetectedKind.CASH_WITHDRAWAL -> return CategoryResolution("Cash Withdrawal", "ATM", "Detected ATM / cash withdrawal", true)
            SmsDetectedKind.CREDIT_CARD_PAYMENT -> return CategoryResolution("Credit Card Payment", null, "Detected credit card bill payment", true)
            SmsDetectedKind.LOAN_EMI -> return CategoryResolution("Loan Repayment", "EMI", "Detected loan EMI / NACH debit", true)
            SmsDetectedKind.LOAN_DISBURSEMENT -> return CategoryResolution("Loan Disbursement", null, "Detected loan disbursement credit", true)
            SmsDetectedKind.ACCOUNT_TRANSFER -> return CategoryResolution("Account Transfer", null, "Detected bank transfer (NEFT/IMPS/internal)", true)
            SmsDetectedKind.INVESTMENT -> return CategoryResolution("Investment", null, "Detected investment / SIP / brokerage transaction", true)
            SmsDetectedKind.REFUND -> return CategoryResolution("Refunds", "Merchant Refund", "Detected merchant refund / cashback credit", true)
            else -> Unit
        }

        // 3. Direct match against user's custom category names in the matching group
        val groupType = if (detectedKind == SmsDetectedKind.INCOME) CategoryGroupType.INCOME else CategoryGroupType.EXPENSE
        activeCategories.filter { !it.isDefault && it.groupType == groupType.name }.forEach { customCat ->
            val catLow = customCat.name.lowercase(Locale.ENGLISH)
            if (catLow.length >= 3 && (merchantLower.contains(catLow) || bodyLower.contains(catLow))) {
                return CategoryResolution(
                    category = customCat.name,
                    subcategory = customCat.subcategories.firstOrNull { bodyLower.contains(it.lowercase(Locale.ENGLISH)) },
                    reason = "Matched custom category \"${customCat.name}\"",
                    strongMatch = true
                )
            }
        }

        // 4. Built-in merchant keyword dictionary (constrained to active categories if present)
        val combinedText = "$merchantLower $bodyLower"
        for (rule in defaultKeywordDictionary) {
            if (rule.direction != groupType) continue
            val hit = rule.keywords.firstOrNull { kw -> combinedText.contains(kw) }
            if (hit != null) {
                val resolvedCat = activeCategories.firstOrNull {
                    it.name.equals(rule.category, ignoreCase = true)
                }?.name ?: rule.category
                return CategoryResolution(
                    category = resolvedCat,
                    subcategory = rule.subcategory,
                    reason = "Matched merchant/keyword \"$hit\" → $resolvedCat",
                    strongMatch = true
                )
            }
        }

        // 5. Fallback
        val fallback = if (detectedKind == SmsDetectedKind.INCOME) "Other Income" else "Other Expenses"
        return CategoryResolution(
            category = fallback,
            subcategory = null,
            reason = "No specific merchant rule matched yet; review or create a rule",
            strongMatch = false
        )
    }

    private fun buildCleanDescription(
        kind: SmsDetectedKind,
        merchant: String,
        paymentMethod: PaymentMethod,
        bankName: String?,
        maskedDigits: String?,
        lifecycleStatus: SmsTxLifecycleStatus
    ): String {
        val statusPrefix = when (lifecycleStatus) {
            SmsTxLifecycleStatus.FAILED -> "[FAILED] "
            SmsTxLifecycleStatus.REVERSED -> "[REVERSED] "
            SmsTxLifecycleStatus.PENDING -> "[PENDING] "
            SmsTxLifecycleStatus.INFORMATIONAL -> "[INFO] "
            SmsTxLifecycleStatus.COMPLETED -> ""
        }
        val accPart = buildString {
            if (!bankName.isNullOrBlank()) append(bankName)
            if (!maskedDigits.isNullOrBlank()) {
                if (isNotEmpty()) append(" ")
                append("XX$maskedDigits")
            }
        }
        return buildString {
            append(statusPrefix)
            append(kind.label)
            if (merchant.isNotBlank()) append(" · $merchant")
            append(" via ${paymentMethod.label}")
            if (accPart.isNotBlank()) append(" ($accPart)")
        }
    }

    private fun merchantsMatch(a: String, b: String): Boolean {
        val na = a.lowercase(Locale.ENGLISH).replace(Regex("""[^a-z0-9]"""), "")
        val nb = b.lowercase(Locale.ENGLISH).replace(Regex("""[^a-z0-9]"""), "")
        if (na.length < 3 || nb.length < 3) return false
        return na == nb || na.contains(nb) || nb.contains(na)
    }
}
