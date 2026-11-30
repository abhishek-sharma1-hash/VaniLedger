package com.example.data

import java.util.Locale
import kotlin.math.roundToInt

/**
 * Matches purchased items mentioned in customer ledger entries (Hinglish, Hindi, or English)
 * against the shop's live InventoryItem list and computes accurate quantity deductions.
 *
 * Supports:
 * - Multiple items with or without separators ("2 kg atta 1 packet doodh", "2 kg atta aur cheeni")
 * - Quantity before OR after item name ("2 kg atta", "atta 2 kg", "आटा 2 किलो", "500g cheeni")
 * - Bilingual Hinglish / Hindi Devanagari / English synonyms
 */
object InventoryMatcher {

    val synonymGroups: List<Set<String>> = listOf(
        setOf("atta", "aata", "flour", "wheat", "wheat flour", "gehu", "आटा", "गेहूं आटा", "गेहूँ आटा"),
        setOf("doodh", "dudh", "milk", "amul milk", "दूध"),
        setOf("cheeni", "chini", "sugar", "shakkar", "shakar", "शक्कर", "चीनी"),
        setOf("chawal", "rice", "basmati", "चावल", "बासमती"),
        setOf("tel", "oil", "mustard oil", "refined oil", "cooking oil", "sarso tel", "तेल", "सरसों तेल", "रिफाइंड"),
        setOf("ghee", "desi ghee", "घी", "देसी घी"),
        setOf("dal", "daal", "toor dal", "arhar dal", "moong dal", "masoor dal", "chana dal", "lentils", "दाल"),
        setOf("namak", "salt", "tata salt", "नमक"),
        setOf("chai", "chay", "tea", "chai patti", "चाय", "चाय पत्ती"),
        setOf("coffee", "कॉफी"),
        setOf("haldi", "turmeric", "हल्दी"),
        setOf("mirch", "mirchi", "chilli", "red chilli", "मिर्च", "लाल मिर्च"),
        setOf("jeera", "cumin", "जीरा"),
        setOf("dhania", "dhaniya", "coriander", "धनिया"),
        setOf("masala", "garam masala", "spices", "मसाला"),
        setOf("biscuit", "biscuits", "parle", "बिस्किट"),
        setOf("sabun", "soap", "साबुन"),
        setOf("shampoo", "शैम्पू", "शैंपू"),
        setOf("surf", "detergent", "washing powder", "सर्फ", "डिटर्जेंट"),
        setOf("toothpaste", "paste", "colgate", "टूथपेस्ट", "पेस्ट"),
        setOf("bread", "double roti", "ब्रेड"),
        setOf("dahi", "curd", "दही"),
        setOf("paneer", "पनीर"),
        setOf("makkhan", "butter", "मक्खन", "बटर"),
        setOf("anda", "ande", "egg", "eggs", "अंडा", "अंडे"),
        setOf("besan", "बेसन"),
        setOf("maida", "मैदा"),
        setOf("suji", "sooji", "rava", "सूजी", "रवा"),
        setOf("poha", "पोहा"),
        setOf("maggi", "noodles", "मैगी", "नूडल्स"),
        setOf("aloo", "alu", "potato", "आलू"),
        setOf("pyaz", "pyaaz", "onion", "प्याज"),
        setOf("tamatar", "tomato", "टमाटर"),
        setOf("chips", "namkeen", "snacks", "चिप्स", "नमकीन"),
        setOf("cold drink", "coke", "pepsi", "sprite", "soda", "कोल्ड ड्रिंक"),
        setOf("chocolate", "चॉकलेट"),
        setOf("water", "pani", "paani", "mineral water", "पानी")
    )

    val allKnownProductKeywords: Set<String> = synonymGroups.flatten().toSet()

    private val nonProductNotes = setOf(
        "payment received",
        "khata payment",
        "total outstanding khata balance",
        "general store items",
        "cash payment",
        "upi payment",
        "jama"
    )

    val wordNumbers = mapOf(
        "ek" to 1.0, "one" to 1.0, "a" to 1.0, "एक" to 1.0,
        "do" to 2.0, "two" to 2.0, "दो" to 2.0,
        "teen" to 3.0, "three" to 3.0, "तीन" to 3.0,
        "char" to 4.0, "chaar" to 4.0, "four" to 4.0, "चार" to 4.0,
        "paanch" to 5.0, "panch" to 5.0, "five" to 5.0, "पांच" to 5.0, "पाँच" to 5.0,
        "chhe" to 6.0, "che" to 6.0, "six" to 6.0, "छह" to 6.0,
        "saat" to 7.0, "seven" to 7.0, "सात" to 7.0,
        "aath" to 8.0, "eight" to 8.0, "आठ" to 8.0,
        "nau" to 9.0, "nine" to 9.0, "नौ" to 9.0,
        "das" to 10.0, "ten" to 10.0, "दस" to 10.0,
        "aadha" to 0.5, "adha" to 0.5, "half" to 0.5, "आधा" to 0.5,
        "dedh" to 1.5, "डेढ़" to 1.5,
        "dhai" to 2.5, "ढाई" to 2.5,
        "pao" to 0.25, "paav" to 0.25, "पाव" to 0.25
    )

    val unitAliases = mapOf(
        "kg" to "kg", "kilo" to "kg", "kilos" to "kg", "kilogram" to "kg", "kgs" to "kg", "किलो" to "kg", "किग्रा" to "kg",
        "g" to "gram", "gm" to "gram", "gms" to "gram", "gram" to "gram", "grams" to "gram", "ग्राम" to "gram",
        "l" to "litre", "ltr" to "litre", "ltrs" to "litre", "liter" to "litre", "litre" to "litre", "litres" to "litre", "liters" to "litre", "लीटर" to "litre",
        "ml" to "ml", "मिली" to "ml",
        "packet" to "packet", "packets" to "packet", "pkt" to "packet", "pkts" to "packet", "pack" to "packet", "packs" to "packet", "पैकेट" to "packet",
        "piece" to "piece", "pieces" to "piece", "pc" to "piece", "pcs" to "piece", "nag" to "piece", "पीस" to "piece",
        "bottle" to "bottle", "bottles" to "bottle", "बोतल" to "bottle",
        "box" to "box", "boxes" to "box", "dabba" to "box", "डिब्बा" to "box",
        "dozen" to "dozen", "darjan" to "dozen", "दर्जन" to "dozen"
    )

    fun computeDeductions(
        itemsNote: String,
        inventory: List<InventoryItem>
    ): List<StockDeductionPreview> {
        val trimmed = itemsNote.trim()
        if (trimmed.isBlank() || inventory.isEmpty()) return emptyList()
        if (trimmed.lowercase(Locale.getDefault()) in nonProductNotes) return emptyList()

        val normalized = normalizeDevanagariDigits(trimmed)
        // First split on explicit clause delimiters
        val clauses = normalized
            .split(Regex("(?:,|\\band\\b|\\baur\\b|\\bor\\b|और|तथा|\\+|&)", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val deductionByItemId = linkedMapOf<String, Double>()

        for (clause in clauses) {
            // Find ALL inventory items mentioned in this clause (handles "2 kg atta 1 packet doodh" & "atta 3 kg doodh 2 packet")
            val itemHits = findAllMatchingItemsInClause(clause, inventory)
            var consumedUpTo = 0
            for (index in itemHits.indices) {
                val hit = itemHits[index]
                val nextHitStart = itemHits.getOrNull(index + 1)?.startIdx ?: clause.length
                val (rawQty, parsedUnit, nextConsumedEnd) = extractQuantityNearMatch(
                    clause = clause,
                    matchStart = hit.startIdx,
                    matchEnd = hit.endIdx,
                    prefixFloor = consumedUpTo,
                    suffixCeiling = nextHitStart
                )
                consumedUpTo = maxOf(consumedUpTo, nextConsumedEnd)
                val convertedQty = convertUnitIfNeeded(
                    qty = rawQty,
                    fromUnit = parsedUnit,
                    toUnit = hit.item.unit.lowercase(Locale.getDefault())
                )
                if (convertedQty > 0.0) {
                    deductionByItemId[hit.item.id] = (deductionByItemId[hit.item.id] ?: 0.0) + convertedQty
                }
            }
        }

        return deductionByItemId.mapNotNull { (itemId, deduct) ->
            val item = inventory.firstOrNull { it.id == itemId } ?: return@mapNotNull null
            val roundedDeduct = (deduct * 100.0).roundToInt() / 100.0
            val remaining = ((item.quantity - roundedDeduct).coerceAtLeast(0.0) * 100.0).roundToInt() / 100.0
            StockDeductionPreview(
                itemId = item.id,
                itemName = item.name,
                unit = item.unit,
                deductAmount = roundedDeduct,
                previousQuantity = item.quantity,
                remainingQuantity = remaining
            )
        }
    }

    fun applyDeductions(
        inventory: List<InventoryItem>,
        deductions: List<StockDeductionPreview>
    ): List<InventoryItem> {
        if (deductions.isEmpty()) return inventory
        val map = deductions.associateBy { it.itemId }
        val now = System.currentTimeMillis()
        return inventory.map { item ->
            val preview = map[item.id]
            if (preview != null) {
                item.copy(
                    quantity = preview.remainingQuantity,
                    updatedAtMillis = now
                )
            } else {
                item
            }
        }
    }

    fun buildKeywordsForItem(item: InventoryItem): Set<String> {
        val base = mutableSetOf<String>()
        val nameLower = item.name.trim().lowercase(Locale.getDefault())
        if (nameLower.isNotBlank()) {
            base.add(nameLower)
            nameLower.split(Regex("[\\s,.;:/()-]+"))
                .filter { it.length >= 2 && it !in unitAliases }
                .forEach { base.add(it) }
        }
        item.aliases
            .split(",", ";", "/")
            .map { it.trim().lowercase(Locale.getDefault()) }
            .filter { it.length >= 2 }
            .forEach { base.add(it) }

        val expanded = base.toMutableSet()
        for (group in synonymGroups) {
            if (group.any { syn -> base.any { it == syn || (syn.length >= 3 && it.contains(syn)) } }) {
                expanded.addAll(group)
            }
        }
        return expanded
    }

    private data class ItemSpanHit(
        val item: InventoryItem,
        val startIdx: Int,
        val endIdx: Int,
        val score: Int
    )

    private fun findAllMatchingItemsInClause(
        clause: String,
        inventory: List<InventoryItem>
    ): List<ItemSpanHit> {
        val clauseLower = clause.lowercase(Locale.getDefault())
        val rawHits = mutableListOf<ItemSpanHit>()

        for (item in inventory) {
            val keywords = buildKeywordsForItem(item)
                .filter { it.length >= 2 && it !in unitAliases && it !in wordNumbers }
                .sortedByDescending { it.length }

            var bestHit: ItemSpanHit? = null
            for (kw in keywords) {
                val idx = findKeywordBoundaryIndex(clauseLower, kw)
                if (idx >= 0) {
                    val isFullName = kw == item.name.trim().lowercase(Locale.getDefault())
                    val score = (if (isFullName) 120 else 80) + kw.length
                    if (bestHit == null || score > bestHit.score) {
                        bestHit = ItemSpanHit(item, idx, idx + kw.length, score)
                    }
                }
            }
            if (bestHit != null) {
                rawHits.add(bestHit)
            }
        }

        // Resolve overlapping spans by keeping highest score first
        val selected = mutableListOf<ItemSpanHit>()
        for (hit in rawHits.sortedByDescending { it.score }) {
            val overlaps = selected.any { existing ->
                hit.startIdx < existing.endIdx && hit.endIdx > existing.startIdx
            }
            if (!overlaps) {
                selected.add(hit)
            }
        }
        return selected.sortedBy { it.startIdx }
    }

    private fun findKeywordBoundaryIndex(text: String, keyword: String): Int {
        var searchFrom = 0
        while (searchFrom <= text.length - keyword.length) {
            val idx = text.indexOf(keyword, searchFrom)
            if (idx < 0) return -1
            val beforeOk = idx == 0 || !isWordChar(text[idx - 1])
            val afterIdx = idx + keyword.length
            val afterOk = afterIdx == text.length || !isWordChar(text[afterIdx])
            if (beforeOk && afterOk) return idx
            searchFrom = idx + 1
        }
        return -1
    }

    private fun isWordChar(ch: Char): Boolean {
        return ch.isLetterOrDigit() ||
            Character.getType(ch) == Character.NON_SPACING_MARK.toInt() ||
            Character.getType(ch) == Character.COMBINING_SPACING_MARK.toInt()
    }

    /**
     * Looks immediately BEFORE the matched item within [prefixFloor, matchStart),
     * and if not found there, looks immediately AFTER the matched item within [matchEnd, suffixCeiling).
     * Returns Triple(quantity, parsedUnit, nextConsumedCharEnd).
     */
    private fun extractQuantityNearMatch(
        clause: String,
        matchStart: Int,
        matchEnd: Int,
        prefixFloor: Int,
        suffixCeiling: Int
    ): Triple<Double, String?, Int> {
        // 1. Check up to 3 tokens immediately BEFORE the item (only unclaimed text after previous item)
        val safeFloor = prefixFloor.coerceIn(0, matchStart)
        val prefix = clause.substring(safeFloor, matchStart).trim()
        if (prefix.isNotBlank()) {
            val prefixTokens = tokenize(prefix)
            val tailWindow = prefixTokens.takeLast(3)
            extractQtyFromTokens(tailWindow, preferLast = true)?.let { (qty, unit) ->
                return Triple(qty, unit, matchEnd)
            }
        }

        // 2. Check up to 3 tokens immediately AFTER the item ("Atta 2 kg", "Sugar 500g"), stopping before next item
        val safeCeiling = suffixCeiling.coerceIn(matchEnd, clause.length)
        val suffix = clause.substring(matchEnd, safeCeiling).trim()
        if (suffix.isNotBlank()) {
            val suffixTokens = tokenize(suffix)
            val headWindow = suffixTokens.take(3)
            extractQtyFromTokens(headWindow, preferLast = false)?.let { (qty, unit) ->
                return Triple(qty, unit, safeCeiling)
            }
        }

        // Default to 1 unit when item is named without explicit quantity
        return Triple(1.0, null, matchEnd)
    }

    private fun tokenize(text: String): List<String> {
        return text.lowercase(Locale.getDefault())
            .split(Regex("\\s+"))
            .map { it.trim(',', '.', '?', '!', ':', ';', '-', '(', ')') }
            .filter { it.isNotBlank() }
    }

    private fun extractQtyFromTokens(tokens: List<String>, preferLast: Boolean): Pair<Double, String?>? {
        val candidates = mutableListOf<Pair<Double, String?>>()
        var i = 0
        while (i < tokens.size) {
            val token = tokens[i]

            // Attached number+unit like "2kg", "500g", "1.5ltr", "2किलो"
            val attached = Regex("^(\\d+(?:\\.\\d{1,2})?)([a-zA-Z\\u0900-\\u097F]+)$").find(token)
            if (attached != null) {
                val n = attached.groupValues[1].toDoubleOrNull()
                val u = unitAliases[attached.groupValues[2]]
                if (n != null && n > 0.0 && n < 5000.0 && u != null) {
                    candidates.add(n to u)
                    i++
                    continue
                }
            }

            val numeric = token.toDoubleOrNull()
            if (numeric != null && numeric > 0.0 && numeric < 5000.0) {
                val nextUnit = tokens.getOrNull(i + 1)?.let { unitAliases[it] }
                candidates.add(numeric to nextUnit)
                i += if (nextUnit != null) 2 else 1
                continue
            }

            val wordVal = wordNumbers[token]
            if (wordVal != null) {
                val nextUnit = tokens.getOrNull(i + 1)?.let { unitAliases[it] }
                // Only treat "a" as 1 if followed by a unit ("a packet", "a kilo")
                if (token != "a" || nextUnit != null) {
                    candidates.add(wordVal to nextUnit)
                }
                i += if (nextUnit != null) 2 else 1
                continue
            }
            i++
        }
        return if (preferLast) candidates.lastOrNull() else candidates.firstOrNull()
    }

    private fun convertUnitIfNeeded(qty: Double, fromUnit: String?, toUnit: String): Double {
        if (fromUnit == null || fromUnit == toUnit) return qty
        return when {
            fromUnit == "gram" && toUnit == "kg" -> qty / 1000.0
            fromUnit == "kg" && toUnit == "gram" -> qty * 1000.0
            fromUnit == "ml" && toUnit == "litre" -> qty / 1000.0
            fromUnit == "litre" && toUnit == "ml" -> qty * 1000.0
            fromUnit == "dozen" && toUnit == "piece" -> qty * 12.0
            else -> qty
        }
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
}
