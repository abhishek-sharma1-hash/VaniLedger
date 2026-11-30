package com.example.voice

import com.example.data.Formatters
import com.example.data.InventoryItem
import com.example.data.InventoryMatcher
import com.example.data.ParsedLedgerEntry
import com.example.data.TransactionType
import com.example.data.VoiceLanguage
import java.util.Locale

object VoiceLedgerParser {

    private val paidKeywords = listOf(
        "jama", "paid", "pay kiya", "pay kiye", "de diya", "de diye", "de gaya", "de gayi",
        "mila", "mile", "received", "vasool", "cash", "upi", "paytm", "gpay", "phonepe",
        "settled", "clear", "wapas", "returned", "payment",
        "जमा", "मिले", "मिला", "भुगतान", "नकद", "दिए", "वापस"
    )

    private val creditKeywords = listOf(
        "udhaar", "udhar", "credit", "bakaya", "baaki", "baki", "likho", "likh do", "likhna",
        "khate mein", "khata", "jod do", "jodo", "due", "pending", "pending hai", "diya", "diye",
        "उधार", "बाकी", "बकाया", "लिखो", "खाते में", "जोड़ दो"
    )

    private val hindiNumberWords = mapOf(
        "ek" to 1, "do" to 2, "teen" to 3, "char" to 4, "chaar" to 4, "paanch" to 5,
        "panch" to 5, "chhe" to 6, "saat" to 7, "aath" to 8, "nau" to 9, "das" to 10,
        "bees" to 20, "tees" to 30, "chalis" to 40, "pachaas" to 50, "pachas" to 50,
        "saath" to 60, "sattar" to 70, "assi" to 80, "nabbe" to 90,
        "sau" to 100, "hazaar" to 1000, "hazar" to 1000,
        "fifty" to 50, "hundred" to 100, "thousand" to 1000,
        "सौ" to 100, "हजार" to 1000, "हज़ार" to 1000, "पचास" to 50
    )

    /**
     * Conversational filler words ignored so the parser focuses strictly on
     * Customer Name, Product Name(s) + Quantity, and Amount.
     */
    private val conversationalNoiseWords = setOf(
        "hello", "hi", "hey", "namaste", "namaskar", "bhai", "bhaiya", "ji", "sir", "madam",
        "arey", "arre", "sun", "suno", "dekho", "please", "plz", "ok", "okay", "haan", "han",
        "toh", "to", "matlab", "actually", "basically", "just", "now", "today", "aaj", "abhi",
        "kal", "parso", "subah", "shaam", "woh", "wo", "yeh", "ye", "jo", "bhi", "aur", "and",
        "or", "the", "a", "an", "is", "are", "was", "were", "has", "have", "had", "for", "from",
        "with", "of", "on", "in", "at", "by", "my", "mera", "mere", "meri", "apna", "unke", "uska",
        "usne", "unhone", "add", "record", "write", "enter", "entry", "note", "save", "give", "given",
        "took", "taken", "bought", "purchase", "purchased", "liya", "liye", "le", "lekar", "gaya",
        "gayi", "gaye", "diya", "diye", "dena", "lena", "tha", "thi", "the", "hai", "hain", "ho",
        "kar", "karo", "karna", "kiya", "kiye", "bol", "raha", "rahi", "hun", "hoon", "ko", "ne",
        "ka", "ke", "ki", "se", "mein", "me", "par", "pe", "rupaye", "rupee", "rupees", "rs", "rp",
        "inr", "udhaar", "udhar", "credit", "bakaya", "baaki", "baki", "likho", "likh", "likhna",
        "jod", "jodo", "khata", "khate", "due", "pending", "jama", "paid", "pay", "payment",
        "received", "vasool", "cash", "upi", "settled", "clear", "wapas", "returned", "total",
        "amount", "bill", "hisab", "hisaab",
        "हेलो", "नमस्ते", "भैया", "भाई", "जी", "सुनो", "आज", "अभी", "कल", "वह", "यह", "भी",
        "और", "को", "ने", "का", "के", "की", "से", "में", "पर", "है", "हैं", "था", "थी", "थे",
        "लिया", "लिए", "ले", "लेकर", "गया", "गयी", "दिया", "दिए", "कर", "करो", "किया", "किए",
        "उधार", "बाकी", "बकाया", "लिखो", "लिख", "जोड़", "खाते", "खाता", "जमा", "भुगतान", "नकद",
        "वापस", "मिला", "मिले", "रुपये", "रुपए", "रुपया", "एंट्री", "बिल", "हिसाब"
    )

    fun parse(
        transcript: String,
        inventory: List<InventoryItem> = emptyList()
    ): ParsedLedgerEntry {
        val cleaned = normalizeDevanagariDigits(transcript.trim().replace(Regex("\\s+"), " "))
        if (cleaned.isBlank()) {
            return ParsedLedgerEntry(rawTranscript = transcript)
        }

        val lower = cleaned.lowercase(Locale.getDefault())

        // 1. Transaction Type (Paid/Jama vs Credit/Udhaar)
        val hasPaid = paidKeywords.any { lower.contains(it) }
        val hasCredit = creditKeywords.any { lower.contains(it) }
        val type = when {
            hasPaid && !hasCredit -> TransactionType.PAID
            lower.contains("jama") || lower.contains("paid") || lower.contains("received") ||
                lower.contains("जमा") || lower.contains("de gaya") -> TransactionType.PAID
            else -> TransactionType.CREDIT
        }

        // 2. Amount Extraction
        val amount = extractAmount(cleaned)

        // Build full set of product keywords (user's live inventory + Kirana dictionary)
        val productKeywords = buildSet {
            addAll(InventoryMatcher.allKnownProductKeywords)
            inventory.forEach { addAll(InventoryMatcher.buildKeywordsForItem(it)) }
        }

        // 3. Customer Name Extraction (strictly ignores conversational filler & product words)
        val customerName = extractCustomerName(cleaned, productKeywords)

        // 4. Keyword-Only Product + Explicit Quantity Extraction (ignores unrelated chatter!)
        val (itemsNote, hasExplicitQuantity) = extractProductKeywordsOnly(
            text = cleaned,
            customerName = customerName,
            amount = amount,
            type = type,
            inventory = inventory,
            productKeywords = productKeywords
        )

        val amountStr = amount?.let {
            if (it % 1.0 == 0.0) it.toInt().toString() else it.toString()
        } ?: ""

        return ParsedLedgerEntry(
            rawTranscript = transcript,
            customerName = customerName,
            amountText = amountStr,
            type = type,
            itemsNote = itemsNote,
            hasExplicitQuantity = hasExplicitQuantity
        )
    }

    private fun extractAmount(text: String): Double? {
        // Pattern 1: ₹180 / Rs 180 / Rs. 180
        val prefixCurrency = Regex("(?:₹|rs\\.?|inr)\\s*(\\d+(?:\\.\\d{1,2})?)", RegexOption.IGNORE_CASE)
        prefixCurrency.find(text)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.let { return it }

        // Pattern 2: 180 rupaye / rupees / rs / रुपये / रुपए
        val suffixCurrency = Regex("(\\d+(?:\\.\\d{1,2})?)\\s*(?:rupaye|rupee|rupees|rs\\.?|rp|रुपये|रुपए|रुपया)", RegexOption.IGNORE_CASE)
        suffixCurrency.find(text)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.let { return it }

        // Pattern 3: Standalone numbers not immediately followed by unit words (kg, packet, litre, etc.)
        val allNumbers = Regex("(\\d+(?:\\.\\d{1,2})?)").findAll(text).toList()
        val nonUnitNumbers = allNumbers.filter { match ->
            val after = text.substring(match.range.last + 1).trimStart()
            val nextWord = after.split(Regex("\\s+")).firstOrNull()?.lowercase(Locale.getDefault()).orEmpty()
                .trim(',', '.', '?', '!')
            nextWord !in InventoryMatcher.unitAliases
        }
        val chosen = nonUnitNumbers.lastOrNull()
            ?.groupValues?.getOrNull(1)?.toDoubleOrNull()
        if (chosen != null) return chosen

        // Pattern 4: Spoken Hinglish/Hindi numbers (e.g., "do sau pachaas" -> 250)
        return parseSpokenAmount(text)
    }

    private fun parseSpokenAmount(text: String): Double? {
        val tokens = text.lowercase(Locale.getDefault())
            .split(Regex("[\\s,]+"))
            .filter { it.isNotBlank() }

        var total = 0
        var current = 0
        var foundNumber = false

        for (token in tokens) {
            val value = hindiNumberWords[token]
            if (value != null) {
                foundNumber = true
                when (value) {
                    100 -> current = if (current == 0) 100 else current * 100
                    1000 -> {
                        total += (if (current == 0) 1 else current) * 1000
                        current = 0
                    }
                    else -> current += value
                }
            } else if (foundNumber && (token == "rupaye" || token == "rupees" || token == "rs" || token == "रुपये" || token == "रुपए")) {
                break
            } else if (foundNumber && current > 0 && current < 10) {
                current = 0
                foundNumber = false
            }
        }
        total += current
        return if (foundNumber && total >= 10) total.toDouble() else null
    }

    private fun extractCustomerName(text: String, productKeywords: Set<String>): String {
        // Strip leading conversational greetings like "Hello bhaiya, aaj Ramesh ko..."
        val trimmedTokens = text.split(Regex("\\s+"))
            .dropWhile { tok ->
                val clean = tok.trim(',', '.', '!', '?').lowercase(Locale.getDefault())
                clean in conversationalNoiseWords
            }
        val cleanedLead = trimmedTokens.joinToString(" ")

        // Pattern 1: "<Name> ko / ne / ka / ke / ki / se / को / ने / का / से"
        val hindiRelation = Regex(
            "([\\p{L}\\p{M}]+(?:\\s+[\\p{L}\\p{M}]+)?)\\s+(?:ko|ne|ka|ke|ki|se|को|ने|का|के|से)(?:\\s|$)",
            RegexOption.IGNORE_CASE
        )
        for (match in hindiRelation.findAll(cleanedLead)) {
            val candidate = match.groupValues.getOrNull(1).orEmpty()
            val cleaned = cleanNameCandidate(candidate, productKeywords)
            if (cleaned.isNotBlank()) return cleaned
        }

        // Pattern 2: "give/add/credit/from/to/customer/name <Name>"
        val englishAction = Regex(
            "(?:customer|name|naam|naam hai|give|add|for|from|to|by)\\s+([\\p{L}\\p{M}]+(?:\\s+[\\p{L}\\p{M}]+)?)",
            RegexOption.IGNORE_CASE
        )
        for (match in englishAction.findAll(text)) {
            val candidate = match.groupValues.getOrNull(1).orEmpty()
            val cleaned = cleanNameCandidate(candidate, productKeywords)
            if (cleaned.isNotBlank()) return cleaned
        }

        // Pattern 3: First alphabetic token that is NOT filler, unit, quantity word, or product keyword
        val firstWord = cleanedLead.split(Regex("\\s+"))
            .firstOrNull { token ->
                val clean = token.trim(',', '.', '!', '?')
                val lower = clean.lowercase(Locale.getDefault())
                clean.length >= 2 &&
                    isAlphaWord(clean) &&
                    lower !in conversationalNoiseWords &&
                    lower !in productKeywords &&
                    lower !in InventoryMatcher.unitAliases &&
                    lower !in InventoryMatcher.wordNumbers
            }
        return firstWord?.let { formatName(it.trim(',', '.', '!', '?')) } ?: ""
    }

    private fun cleanNameCandidate(raw: String, productKeywords: Set<String>): String {
        val kept = raw.split(Regex("\\s+"))
            .map { it.trim(',', '.', '!', '?') }
            .filter { word ->
                val lower = word.lowercase(Locale.getDefault())
                word.length >= 2 &&
                    isAlphaWord(word) &&
                    lower !in conversationalNoiseWords &&
                    lower !in productKeywords &&
                    lower !in InventoryMatcher.unitAliases &&
                    lower !in InventoryMatcher.wordNumbers
            }
        return kept.take(2).joinToString(" ") { formatName(it) }
    }

    private fun isAlphaWord(word: String): Boolean {
        return word.isNotBlank() && word.all { ch ->
            ch.isLetter() ||
                Character.getType(ch) == Character.NON_SPACING_MARK.toInt() ||
                Character.getType(ch) == Character.COMBINING_SPACING_MARK.toInt()
        }
    }

    private fun formatName(word: String): String {
        if (word.isBlank()) return ""
        return word.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(Locale.getDefault()) else ch.toString()
        }
    }

    /**
     * Keyword-only product extractor:
     * 1. First matches directly against the shopkeeper's live Inventory items so exact stock names & quantities are captured.
     * 2. Also scans for known Kirana product keywords + adjacent quantities/units.
     * 3. Strips all conversational filler words so unrelated talk is completely ignored!
     */
    private fun extractProductKeywordsOnly(
        text: String,
        customerName: String,
        amount: Double?,
        type: TransactionType,
        inventory: List<InventoryItem>,
        productKeywords: Set<String>
    ): Pair<String, Boolean> {
        // Remove customer name and amount phrase first so amount isn't misread as item quantity
        var body = text
        if (customerName.isNotBlank()) {
            val escaped = Regex.escape(customerName)
            body = body.replace(
                Regex("$escaped\\s*(?:ko|ne|ka|ke|ki|se|को|ने|का|के|से)?", RegexOption.IGNORE_CASE),
                " "
            )
        }
        if (amount != null) {
            val intAmt = amount.toInt().toString()
            body = body.replace(
                Regex("(?:₹|rs\\.?|inr)?\\s*$intAmt(?:\\.\\d{1,2})?\\s*(?:rupaye|rupee|rupees|rs\\.?|rp|रुपये|रुपए|रुपया)?", RegexOption.IGNORE_CASE),
                " "
            )
        }

        val tokens = body.lowercase(Locale.getDefault())
            .split(Regex("[\\s,.;:!?]+"))
            .filter { it.isNotBlank() }

        val hasExplicitQtyInBody = tokens.any { tok ->
            isQtyToken(tok) || isAttachedQtyUnit(tok)
        }

        // Step A: Direct live inventory item matching (highest accuracy!)
        val extractedParts = mutableListOf<String>()
        val coveredKeywords = mutableSetOf<String>()
        if (inventory.isNotEmpty()) {
            val deductions = InventoryMatcher.computeDeductions(body, inventory)
            deductions.forEach { d ->
                val label = if (hasExplicitQtyInBody) {
                    "${Formatters.formatQuantity(d.deductAmount, d.unit)} ${d.itemName}"
                } else {
                    d.itemName
                }
                extractedParts.add(label)
                val invItem = inventory.firstOrNull { it.id == d.itemId }
                if (invItem != null) {
                    coveredKeywords.addAll(InventoryMatcher.buildKeywordsForItem(invItem))
                }
            }
        }

        // Step B: Also capture known Kirana product keywords not yet in user's inventory
        for (i in tokens.indices) {
            val tok = tokens[i]
            if (tok in productKeywords && tok !in coveredKeywords && tok !in InventoryMatcher.unitAliases) {
                // Find quantity & unit right before (or right after) this product keyword
                val prev1 = tokens.getOrNull(i - 1)
                val prev2 = tokens.getOrNull(i - 2)
                val next1 = tokens.getOrNull(i + 1)
                val next2 = tokens.getOrNull(i + 2)

                val phrase = when {
                    prev1 != null && prev1 in InventoryMatcher.unitAliases && prev2 != null && isQtyToken(prev2) -> {
                        "${normalizeQtyToken(prev2)} ${InventoryMatcher.unitAliases[prev1]} ${formatName(tok)}"
                    }
                    prev1 != null && isQtyToken(prev1) -> {
                        "${normalizeQtyToken(prev1)} ${formatName(tok)}"
                    }
                    prev1 != null && isAttachedQtyUnit(prev1) -> {
                        "$prev1 ${formatName(tok)}"
                    }
                    next1 != null && isQtyToken(next1) && next2 != null && next2 in InventoryMatcher.unitAliases -> {
                        "${normalizeQtyToken(next1)} ${InventoryMatcher.unitAliases[next2]} ${formatName(tok)}"
                    }
                    next1 != null && isAttachedQtyUnit(next1) -> {
                        "$next1 ${formatName(tok)}"
                    }
                    else -> formatName(tok)
                }
                extractedParts.add(phrase)
                // Mark synonym group covered so we don't duplicate
                InventoryMatcher.synonymGroups.firstOrNull { tok in it }?.let { coveredKeywords.addAll(it) }
                coveredKeywords.add(tok)
            }
        }

        if (extractedParts.isNotEmpty()) {
            return extractedParts.joinToString(", ") to hasExplicitQtyInBody
        }

        // Step C: Fallback — keep ONLY non-filler meaningful tokens (drops all chit-chat)
        val meaningful = tokens.filter { tok ->
            tok !in conversationalNoiseWords &&
                tok.length >= 2 &&
                tok != "₹"
        }.map { tok ->
            InventoryMatcher.wordNumbers[tok]?.let { n ->
                if (n % 1.0 == 0.0) n.toInt().toString() else n.toString()
            } ?: tok
        }

        val fallback = meaningful.joinToString(" ").trim().replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(Locale.getDefault()) else ch.toString()
        }

        return if (fallback.length >= 2) {
            fallback to hasExplicitQtyInBody
        } else {
            val defaultLabel = if (type == TransactionType.PAID) "Payment received" else ""
            defaultLabel to false
        }
    }

    private fun isQtyToken(token: String): Boolean {
        val n = token.toDoubleOrNull()
        if (n != null && n > 0.0 && n < 5000.0) return true
        return token in InventoryMatcher.wordNumbers && token != "a"
    }

    private fun normalizeQtyToken(token: String): String {
        val n = token.toDoubleOrNull() ?: InventoryMatcher.wordNumbers[token] ?: return token
        return if (n % 1.0 == 0.0) n.toInt().toString() else n.toString()
    }

    private fun isAttachedQtyUnit(token: String): Boolean {
        val match = Regex("^(\\d+(?:\\.\\d{1,2})?)([a-zA-Z\\u0900-\\u097F]+)$").find(token) ?: return false
        return match.groupValues[2] in InventoryMatcher.unitAliases
    }

    private fun normalizeDevanagariDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '\u0966'..'\u096F') {
                sb.append(('0'.code + (ch.code - 0x0966)).toChar())
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun buildConfirmationSpeech(
        customerName: String,
        amount: Double,
        type: TransactionType,
        language: VoiceLanguage
    ): String {
        val amountDisplay = if (amount % 1.0 == 0.0) amount.toInt().toString() else String.format(Locale.US, "%.2f", amount)
        return when (language) {
            VoiceLanguage.ENGLISH_IN -> {
                if (type == TransactionType.CREDIT) {
                    "Added $amountDisplay rupees credit to $customerName's account."
                } else {
                    "Recorded $amountDisplay rupees payment received from $customerName."
                }
            }
            VoiceLanguage.HINDI -> {
                if (type == TransactionType.CREDIT) {
                    "$customerName के खाते में $amountDisplay रुपये उधार जोड़ दिए गए हैं।"
                } else {
                    "$customerName के खाते में $amountDisplay रुपये जमा कर दिए गए हैं।"
                }
            }
            VoiceLanguage.HINGLISH -> {
                if (type == TransactionType.CREDIT) {
                    "$customerName ke khate mein $amountDisplay rupaye jod diye gaye hain."
                } else {
                    "$customerName ke khate mein $amountDisplay rupaye jama kar diye gaye hain."
                }
            }
        }
    }

    enum class VoiceConfirmCommand {
        CONFIRM_SAVE,
        RETRY,
        CANCEL,
        UNKNOWN
    }

    private val confirmSavePhrases = listOf(
        "save", "haan", "han", "ha", "yes", "ok", "okay", "theek hai", "thik hai",
        "sahi hai", "confirm", "done", "kar do", "save karo", "save kar do",
        "likh do", "jod do", "सेव", "हाँ", "हां", "ठीक है", "सही है", "कन्फर्म", "लिख दो"
    )

    private val retryPhrases = listOf(
        "dobara", "retry", "again", "phir se", "fir se", "edit", "galat hai",
        "repeat", "दोबारा", "फिर से"
    )

    private val cancelPhrases = listOf(
        "cancel", "nahi", "nahin", "no", "mat karo", "hatao", "band karo",
        "रद्द", "नहीं", "कैंसल"
    )

    fun parseConfirmationCommand(transcript: String): VoiceConfirmCommand {
        val cleaned = transcript.trim().lowercase(Locale.getDefault())
        if (cleaned.isBlank()) return VoiceConfirmCommand.UNKNOWN

        val words = cleaned.split(Regex("[\\s,.;!?]+")).filter { it.isNotBlank() }

        if (cancelPhrases.any { phrase -> cleaned == phrase || (phrase.contains(" ") && cleaned.contains(phrase)) || phrase in words }) {
            return VoiceConfirmCommand.CANCEL
        }
        if (retryPhrases.any { phrase -> cleaned == phrase || (phrase.contains(" ") && cleaned.contains(phrase)) || phrase in words }) {
            return VoiceConfirmCommand.RETRY
        }
        if (confirmSavePhrases.any { phrase -> cleaned == phrase || (phrase.contains(" ") && cleaned.contains(phrase)) || phrase in words }) {
            return VoiceConfirmCommand.CONFIRM_SAVE
        }
        return VoiceConfirmCommand.UNKNOWN
    }

    val sampleVoicePhrases = listOf(
        "Ramesh ko 2 kg atta 120 rupaye udhaar",
        "Suresh 2 packet doodh aur 1 kg cheeni 180",
        "Mahesh ne 500 rupaye jama kiye",
        "Anita 5 kg atta 1 litre tel 420 credit"
    )
}
