package com.example.gstbilling.domain

import org.json.JSONArray
import org.json.JSONObject
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

object GstEngine {

    const val TDS_TCS_THRESHOLD = 5_000_000.0

    val GST_RATES = listOf(0.0, 0.25, 3.0, 5.0, 12.0, 18.0, 28.0, 40.0)

    val DEFAULT_UNITS = listOf(
        "Pcs", "Nos", "Box", "Kg", "Gm", "Ltr", "Ml", "Mtr", "Sqft", "Set", "Pair", "Hrs", "Days", "Service"
    )

    val PAYMENT_MODES = listOf(
        "bank-transfer" to "Bank Transfer",
        "upi" to "UPI",
        "cash" to "Cash",
        "cheque" to "Cheque",
        "card" to "Card",
        "other" to "Other"
    )

    fun paymentModeLabel(mode: String): String =
        PAYMENT_MODES.firstOrNull { it.first.equals(mode, ignoreCase = true) || it.second.equals(mode, ignoreCase = true) }?.second
            ?: mode.ifBlank { "Other" }

    fun isCashMode(mode: String?): Boolean = mode?.trim().equals("cash", ignoreCase = true)

    fun isBankMode(mode: String?): Boolean = !mode.isNullOrBlank() && !isCashMode(mode)

    val EXPENSE_CATEGORIES = listOf(
        "Office Rent" to "business",
        "Utilities" to "business",
        "Internet & Phone" to "business",
        "Software & Tools" to "business",
        "Travel" to "business",
        "Meals & Entertainment" to "business",
        "Office Supplies" to "business",
        "Salary & Wages" to "salary",
        "Professional Fees" to "business",
        "Insurance" to "business",
        "Marketing & Ads" to "business",
        "Raw Materials" to "business",
        "Shipping & Courier" to "business",
        "Repairs & Maintenance" to "business",
        "Bank Charges" to "business",
        "GST Paid" to "business",
        "Asset Purchase" to "depreciation",
        "Personal / Drawings" to "notDeductible",
        "Other" to "business"
    )

    val CURRENCIES = mapOf(
        "INR" to "₹",
        "USD" to "$",
        "EUR" to "€",
        "GBP" to "£",
        "AED" to "AED ",
        "AUD" to "A$",
        "SGD" to "S$",
        "CAD" to "C$",
        "JPY" to "¥"
    )

    val INCOTERMS = listOf("FOB", "CIF", "CFR", "EXW", "FCA", "CPT", "CIP", "DAP", "DPU", "DDP")

    val EXPORT_COUNTRIES = listOf(
        "United States", "United Kingdom", "United Arab Emirates", "Singapore", "Germany",
        "Australia", "Canada", "France", "Netherlands", "Japan", "Saudi Arabia",
        "Qatar", "Oman", "Kuwait", "Malaysia", "Thailand", "Sri Lanka", "Nepal",
        "Bangladesh", "South Africa", "Italy", "Spain", "Switzerland", "Other"
    )

    val INDIAN_STATES = listOf(
        "Andhra Pradesh", "Arunachal Pradesh", "Assam", "Bihar", "Chhattisgarh",
        "Goa", "Gujarat", "Haryana", "Himachal Pradesh", "Jharkhand",
        "Karnataka", "Kerala", "Madhya Pradesh", "Maharashtra", "Manipur",
        "Meghalaya", "Mizoram", "Nagaland", "Odisha", "Punjab",
        "Rajasthan", "Sikkim", "Tamil Nadu", "Telangana", "Tripura",
        "Uttar Pradesh", "Uttarakhand", "West Bengal",
        "Andaman and Nicobar Islands", "Chandigarh",
        "Dadra and Nagar Haveli and Daman and Diu",
        "Delhi", "Jammu and Kashmir", "Ladakh", "Lakshadweep", "Puducherry"
    )

    val STATE_CODE_MAP = mapOf(
        "jammu and kashmir" to "01", "himachal pradesh" to "02", "punjab" to "03",
        "chandigarh" to "04", "uttarakhand" to "05", "haryana" to "06",
        "delhi" to "07", "rajasthan" to "08", "uttar pradesh" to "09",
        "bihar" to "10", "sikkim" to "11", "arunachal pradesh" to "12",
        "nagaland" to "13", "manipur" to "14", "mizoram" to "15",
        "tripura" to "16", "meghalaya" to "17", "assam" to "18",
        "west bengal" to "19", "jharkhand" to "20", "odisha" to "21",
        "chhattisgarh" to "22", "madhya pradesh" to "23", "gujarat" to "24",
        "dadra and nagar haveli and daman and diu" to "26", "maharashtra" to "27",
        "karnataka" to "29", "goa" to "30", "lakshadweep" to "31",
        "kerala" to "32", "tamil nadu" to "33", "puducherry" to "34",
        "andaman and nicobar islands" to "35", "telangana" to "36",
        "andhra pradesh" to "37", "ladakh" to "38"
    )

    val CODE_TO_STATE = STATE_CODE_MAP.entries.associate { (k, v) ->
        v to (INDIAN_STATES.firstOrNull { it.equals(k, ignoreCase = true) } ?: k)
    }

    // 5 Indian Union Territories without legislature (CGST + UTGST applies)
    val UT_WITHOUT_LEGISLATURE = setOf("04", "26", "31", "35", "38")

    private val GSTIN_REGEX = Regex("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$")

    fun r2(n: Double): Double = if (n.isNaN() || n.isInfinite()) 0.0 else (n * 100.0).roundToLong() / 100.0

    fun localToday(): String = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)

    fun parseDateOrNull(iso: String?): LocalDate? = try {
        if (iso.isNullOrBlank()) null else LocalDate.parse(iso.take(10))
    } catch (_: Exception) {
        null
    }

    fun formatDisplayDate(iso: String?): String {
        val d = parseDateOrNull(iso) ?: return iso.orEmpty()
        return d.format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH))
    }

    fun getFinancialYearLabel(date: LocalDate = LocalDate.now()): String {
        val startYear = if (date.monthValue >= 4) date.year else date.year - 1
        val endShort = (startYear + 1) % 100
        return "$startYear-${endShort.toString().padStart(2, '0')}"
    }

    data class FyOption(val label: String, val value: String, val from: String, val to: String)

    data class MonthOption(val label: String, val value: String, val fp: String, val from: String, val to: String)

    data class QuarterOption(val label: String, val value: String, val from: String, val to: String)

    fun getFyOptions(count: Int = 5): List<FyOption> {
        val now = LocalDate.now()
        val currentStart = if (now.monthValue >= 4) now.year else now.year - 1
        return (0 until count).map { offset ->
            val y = currentStart - offset
            val endShort = (y + 1) % 100
            val value = "$y-${endShort.toString().padStart(2, '0')}"
            FyOption(
                label = "FY $value",
                value = value,
                from = "$y-04-01",
                to = "${y + 1}-03-31"
            )
        }
    }

    fun getMonthOptions(monthsBack: Int = 24): List<MonthOption> {
        val now = LocalDate.now().withDayOfMonth(1)
        val labelFmt = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)
        return (0 until monthsBack).map { i ->
            val start = now.minusMonths(i.toLong())
            val end = start.withDayOfMonth(start.lengthOfMonth())
            val mm = start.monthValue.toString().padStart(2, '0')
            MonthOption(
                label = start.format(labelFmt),
                value = "${start.year}-$mm",
                fp = "$mm${start.year}",
                from = start.format(DateTimeFormatter.ISO_LOCAL_DATE),
                to = end.format(DateTimeFormatter.ISO_LOCAL_DATE)
            )
        }
    }

    fun getQuarterOptions(): List<QuarterOption> {
        val now = LocalDate.now()
        val fyStart = if (now.monthValue >= 4) now.year else now.year - 1
        val nextY = fyStart + 1
        val prevStart = fyStart - 1
        return listOf(
            QuarterOption("Q1 (Apr–Jun $fyStart)", "Q1_$fyStart", "$fyStart-04-01", "$fyStart-06-30"),
            QuarterOption("Q2 (Jul–Sep $fyStart)", "Q2_$fyStart", "$fyStart-07-01", "$fyStart-09-30"),
            QuarterOption("Q3 (Oct–Dec $fyStart)", "Q3_$fyStart", "$fyStart-10-01", "$fyStart-12-31"),
            QuarterOption("Q4 (Jan–Mar $nextY)", "Q4_$nextY", "$nextY-01-01", "$nextY-03-31"),
            QuarterOption("Prev Q4 (Jan–Mar $fyStart)", "Q4_$fyStart", "$fyStart-01-01", "$fyStart-03-31"),
            QuarterOption("Prev Q3 (Oct–Dec $prevStart)", "Q3_$prevStart", "$prevStart-10-01", "$prevStart-12-31")
        )
    }

    fun getStateCode(stateOrGstin: String?): String {
        val raw = stateOrGstin?.trim().orEmpty()
        if (raw.isBlank()) return ""
        val lower = raw.lowercase(Locale.ENGLISH)
        STATE_CODE_MAP[lower]?.let { return it }
        if (raw.length >= 2 && raw[0].isDigit() && raw[1].isDigit()) {
            val code = raw.substring(0, 2)
            if (CODE_TO_STATE.containsKey(code)) return code
        }
        return ""
    }

    data class DecodedGstin(
        val valid: Boolean,
        val stateCode: String,
        val stateName: String,
        val pan: String
    )

    fun decodeGstin(gstin: String?): DecodedGstin {
        val clean = gstin?.trim()?.uppercase(Locale.ENGLISH).orEmpty()
        val valid = GSTIN_REGEX.matches(clean)
        val code = if (clean.length >= 2) clean.substring(0, 2) else ""
        val state = CODE_TO_STATE[code].orEmpty()
        val pan = if (clean.length >= 12) clean.substring(2, 12) else ""
        return DecodedGstin(valid && state.isNotEmpty(), code, state, pan)
    }

    fun formatCurrency(amount: Double, currency: String = "INR", useRsPrefix: Boolean = false): String {
        val safe = if (amount.isNaN() || amount.isInfinite()) 0.0 else amount
        val neg = safe < -0.004
        val absVal = abs(safe)
        val symbol = if (useRsPrefix && currency == "INR") "Rs. " else (CURRENCIES[currency] ?: "$currency ")
        if (currency == "INR") {
            val formatted = formatIndianNumber(absVal)
            return "${if (neg) "-" else ""}$symbol$formatted"
        }
        val df = DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US))
        return "${if (neg) "-" else ""}$symbol${df.format(absVal)}"
    }

    private fun formatIndianNumber(value: Double): String {
        val rounded = String.format(Locale.US, "%.2f", value)
        val parts = rounded.split(".")
        val intPart = parts[0]
        val decPart = parts.getOrElse(1) { "00" }
        val grouped = if (intPart.length <= 3) {
            intPart
        } else {
            val last3 = intPart.takeLast(3)
            val rest = intPart.dropLast(3)
            val sb = StringBuilder()
            var rem = rest
            while (rem.length > 2) {
                sb.insert(0, "," + rem.takeLast(2))
                rem = rem.dropLast(2)
            }
            sb.insert(0, rem)
            "$sb,$last3"
        }
        return "$grouped.$decPart"
    }

    fun numberToWords(num: Double): String {
        val rounded = r2(abs(num))
        if (rounded == 0.0) return "Zero Rupees Only"
        val ones = arrayOf(
            "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
            "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen",
            "Seventeen", "Eighteen", "Nineteen"
        )
        val tens = arrayOf("", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety")

        fun twoDigits(n: Int): String =
            if (n < 20) ones[n]
            else tens[n / 10] + if (n % 10 != 0) " ${ones[n % 10]}" else ""

        fun indianWords(nInput: Long): String {
            var n = nInput
            val parts = mutableListOf<String>()
            val crore = n / 10_000_000L
            n %= 10_000_000L
            val lakh = (n / 100_000L).toInt()
            n %= 100_000L
            val thousand = (n / 1_000L).toInt()
            n %= 1_000L
            val hundred = (n / 100L).toInt()
            val rest = (n % 100L).toInt()

            if (crore > 99) parts += "${indianWords(crore)} Crore"
            else if (crore > 0) parts += "${twoDigits(crore.toInt())} Crore"
            if (lakh > 0) parts += "${twoDigits(lakh)} Lakh"
            if (thousand > 0) parts += "${twoDigits(thousand)} Thousand"
            if (hundred > 0) parts += "${twoDigits(hundred)} Hundred"
            if (rest > 0) {
                if (parts.isNotEmpty()) parts += "and ${twoDigits(rest)}"
                else parts += twoDigits(rest)
            }
            return parts.joinToString(" ")
        }

        val rupees = floor(rounded).toLong()
        val paise = ((rounded - rupees) * 100.0).roundToInt()
        val sb = StringBuilder()
        if (rupees > 0) sb.append(indianWords(rupees)).append(" Rupees")
        if (paise > 0) {
            if (sb.isNotEmpty()) sb.append(" and ")
            sb.append(indianWords(paise.toLong())).append(" Paise")
        }
        sb.append(" Only")
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    private fun nonNeg(v: Double): Double = if (v.isNaN() || v.isInfinite() || v <= 0.0) 0.0 else v

    fun lineOwnDiscount(item: InvoiceLineItem, taxIncluded: Boolean): Double {
        val qty = nonNeg(item.quantity)
        val rate = nonNeg(item.rate)
        val net = qty * rate
        val raw = nonNeg(item.discount)
        if (raw <= 0.0 || net <= 0.0) return 0.0
        if (item.discountType == "percent") {
            return min(net, net * min(raw, 100.0) / 100.0)
        }
        return when (item.discountBase) {
            "unit" -> min(net, qty * raw)
            "with-tax" -> {
                if (taxIncluded) min(net, raw)
                else {
                    val divisor = 1.0 + nonNeg(item.taxPercent) / 100.0
                    min(net, if (divisor > 0.0) raw / divisor else raw)
                }
            }
            else -> min(net, raw)
        }
    }

    fun resolveLineDiscount(item: InvoiceLineItem, taxIncluded: Boolean): Double {
        val own = lineOwnDiscount(item, taxIncluded)
        val share = nonNeg(item.billDiscShare)
        if (share <= 0.0) return own
        return min(nonNeg(item.quantity) * nonNeg(item.rate), own + share)
    }

    fun spreadBillDiscount(
        items: List<InvoiceLineItem>,
        options: InvoiceOptions,
        taxIncluded: Boolean
    ): List<InvoiceLineItem> {
        val clean = items.map { it.copy(billDiscShare = 0.0) }
        val value = nonNeg(options.invoiceDiscountValue)
        if (!options.invoiceDiscountBeforeGst || !options.showGst || value <= 0.0) return clean
        val bases = clean.map { max(0.0, nonNeg(it.quantity) * nonNeg(it.rate) - lineOwnDiscount(it, taxIncluded)) }
        val totalBase = bases.sum()
        if (totalBase <= 0.0) return clean
        val discount = if (options.invoiceDiscountType == "percent") {
            totalBase * min(value, 100.0) / 100.0
        } else {
            min(value, totalBase)
        }
        val paise = min((discount * 100.0).roundToLong(), floor(totalBase * 100.0 + 1e-6).toLong())
        val raw = bases.map { paise * it / totalBase }
        val parts = raw.map { floor(it + 1e-9).toLong() }.toMutableList()
        var left = paise - parts.sum()
        val order = raw.indices.sortedWith(compareByDescending<Int> { raw[it] - parts[it] }.thenBy { it })
        for (i in order) {
            if (left <= 0) break
            if (bases[i] <= 0.0) continue
            parts[i] += 1L
            left -= 1L
        }
        return clean.mapIndexed { idx, it ->
            if (parts[idx] > 0L) it.copy(billDiscShare = parts[idx] / 100.0) else it
        }
    }

    fun computeInvoiceTotals(
        items: List<InvoiceLineItem>,
        profile: BusinessProfile,
        clientState: String,
        clientGstin: String,
        clientCountry: String,
        clientIsSez: Boolean,
        placeOfSupply: String,
        options: InvoiceOptions
    ): InvoiceTotals {
        val showGst = options.showGst
        val taxInclusive = options.taxInclusive
        val discBeforeGst = options.invoiceDiscountBeforeGst && showGst
        val spreadItems = spreadBillDiscount(
            items,
            if (discBeforeGst) options else options.copy(invoiceDiscountBeforeGst = false),
            !showGst || taxInclusive
        )

        val warnings = mutableListOf<String>()
        val isIndia = profile.country.ifBlank { "India" }.equals("India", ignoreCase = true)
        val trimmedClientCountry = clientCountry.trim()
        val posCodeDirect = getStateCode(placeOfSupply)
        val isExportClient = isIndia && trimmedClientCountry.isNotEmpty() &&
            !trimmedClientCountry.equals("India", ignoreCase = true) && posCodeDirect.isEmpty()

        val lutZeroRated = isIndia && showGst && options.isLut && !options.reverseCharge &&
            (clientIsSez || isExportClient)

        val applyTax = showGst && !lutZeroRated

        val lines = spreadItems.map { item ->
            val qty = nonNeg(item.quantity)
            val rate = nonNeg(item.rate)
            val disc = resolveLineDiscount(item, !showGst || taxInclusive)
            val taxPct = nonNeg(item.taxPercent)
            val cessPct = if (options.showCess) nonNeg(item.cessPercent) else 0.0
            val gross = qty * rate
            val afterDisc = max(0.0, gross - disc)
            val taxableRaw = if (applyTax && taxInclusive && taxPct > 0.0) afterDisc / (1.0 + taxPct / 100.0) else afterDisc
            val tax = if (applyTax) r2(taxableRaw * taxPct / 100.0) else 0.0
            val cess = if (applyTax) r2(taxableRaw * cessPct / 100.0) else 0.0
            ComputedLine(
                qty = qty,
                rate = rate,
                discount = r2(disc),
                taxPct = taxPct,
                cessPct = cessPct,
                gross = r2(gross),
                afterDiscount = r2(afterDisc),
                taxable = r2(taxableRaw),
                tax = tax,
                cess = cess
            )
        }

        val subtotal = r2(lines.sumOf { it.gross })
        val totalDiscount = r2(lines.sumOf { it.discount })
        val taxableAmount = r2(lines.sumOf { it.taxable })
        val taxTotal = r2(lines.sumOf { it.tax })
        val cessTotal = r2(lines.sumOf { it.cess })

        val businessCode = getStateCode(profile.state.ifBlank { profile.gstin })
        val posCode = getStateCode(placeOfSupply.ifBlank { clientState }.ifBlank { clientGstin })

        if (isIndia && showGst && businessCode.isEmpty()) {
            warnings += "Set your business state in Settings for accurate CGST/SGST vs IGST detection."
        }

        val isInterstate = isIndia && (clientIsSez || isExportClient ||
            (businessCode.isNotEmpty() && posCode.isNotEmpty() && businessCode != posCode))

        val isIntraUt = isIndia && !isInterstate && businessCode.isNotEmpty() &&
            businessCode == posCode && UT_WITHOUT_LEGISLATURE.contains(businessCode)

        // Exact split: CGST gets half rounded up, SGST/UTGST gets the remainder
        val taxPaise = (taxTotal * 100.0).roundToLong()
        val half = ceil(taxPaise / 2.0) / 100.0
        val otherHalf = r2(taxTotal - half)

        val rawCgst = if (isIndia && !isInterstate) half else 0.0
        val rawSgst = if (isIndia && !isInterstate && !isIntraUt) otherHalf else 0.0
        val rawUtgst = if (isIndia && isIntraUt) otherHalf else 0.0
        val rawIgst = if (isIndia) (if (isInterstate) taxTotal else 0.0) else taxTotal

        val isReverseCharge = options.reverseCharge && showGst
        val baseTotal = when {
            isReverseCharge -> taxableAmount
            taxInclusive && showGst && !lutZeroRated -> r2(subtotal - totalDiscount)
            else -> r2(taxableAmount + taxTotal)
        }

        // TDS & TCS calculation with ₹50L annual threshold for 194Q / 206C(1H)
        val receiptInclGst = r2(taxableAmount + taxTotal + cessTotal)
        val tcsThresholded = options.tcsSection.isBlank() || options.tcsSection == "206C(1H)"
        val tdsThresholded = options.tdsSection == "194Q"
        val tcsCumBefore = if (tcsThresholded) options.tcsCumulativeThisYear else Double.POSITIVE_INFINITY
        val tdsCumBefore = if (tdsThresholded) options.tdsCumulativeThisYear else Double.POSITIVE_INFINITY
        val tcsBase = if (options.tcsSection == "52") taxableAmount else receiptInclGst
        val tdsBase = taxableAmount

        val marginalTcsBase = if (tcsCumBefore >= TDS_TCS_THRESHOLD) tcsBase
        else max(0.0, (tcsCumBefore + tcsBase) - TDS_TCS_THRESHOLD)
        val marginalTdsBase = if (tdsCumBefore >= TDS_TCS_THRESHOLD) tdsBase
        else max(0.0, (tdsCumBefore + tdsBase) - TDS_TCS_THRESHOLD)

        val tcsAmount = if (options.showTcs && options.tcsRate > 0.0) r2(marginalTcsBase * options.tcsRate / 100.0) else 0.0
        val tdsAmount = if (options.showTds && options.tdsRate > 0.0) r2(marginalTdsBase * options.tdsRate / 100.0) else 0.0

        val cessOnInvoice = if (isReverseCharge) 0.0 else cessTotal
        val preInvDiscTotal = r2(baseTotal + tcsAmount + cessOnInvoice)
        val billDiscountBeforeGst = if (discBeforeGst) r2(spreadItems.sumOf { nonNeg(it.billDiscShare) }) else 0.0
        val invDiscVal = nonNeg(options.invoiceDiscountValue)
        val invoiceDiscountAmount = if (discBeforeGst) 0.0 else {
            if (options.invoiceDiscountType == "percent") {
                min(preInvDiscTotal, r2(preInvDiscTotal * min(invDiscVal, 100.0) / 100.0))
            } else {
                min(preInvDiscTotal, r2(invDiscVal))
            }
        }

        val shippingCharges = r2(nonNeg(options.shippingCharges))
        val totalBeforeRound = r2(preInvDiscTotal - invoiceDiscountAmount + shippingCharges)
        val roundOff = if (options.showRoundOff) r2(totalBeforeRound.roundToLong().toDouble() - totalBeforeRound) else 0.0
        val total = r2(totalBeforeRound + roundOff)

        val finalCgst = if (isReverseCharge) 0.0 else rawCgst
        val finalSgst = if (isReverseCharge) 0.0 else rawSgst
        val finalUtgst = if (isReverseCharge) 0.0 else rawUtgst
        val finalIgst = if (isReverseCharge) 0.0 else rawIgst
        val totalTaxAmount = r2(finalCgst + finalSgst + finalUtgst + finalIgst + (if (isReverseCharge) 0.0 else cessTotal))

        return InvoiceTotals(
            subtotal = subtotal,
            totalDiscount = totalDiscount,
            taxableAmount = taxableAmount,
            cgst = finalCgst,
            sgst = finalSgst,
            utgst = finalUtgst,
            igst = finalIgst,
            cess = cessTotal,
            tcsAmount = tcsAmount,
            tdsAmount = tdsAmount,
            invoiceDiscountAmount = invoiceDiscountAmount,
            billDiscountBeforeGst = billDiscountBeforeGst,
            shippingCharges = shippingCharges,
            roundOff = roundOff,
            total = total,
            netReceivable = r2(total - tdsAmount),
            totalTaxAmount = totalTaxAmount,
            isInterstate = isInterstate,
            isIntraUt = isIntraUt,
            taxInclusive = taxInclusive && showGst && !lutZeroRated,
            lutZeroRated = lutZeroRated,
            isReverseCharge = isReverseCharge,
            rcmTaxTotal = if (isReverseCharge) r2(rawCgst + rawSgst + rawUtgst + rawIgst) else 0.0,
            warnings = warnings,
            lines = lines
        )
    }

    fun amountDue(bill: BillDocument): Double {
        val total = bill.totals.total
        val tds = bill.totals.tdsAmount
        return r2(max(0.0, total - tds))
    }

    fun computePaymentStatus(bill: BillDocument, paidAmount: Double): String {
        if (bill.status == "cancelled") return "cancelled"
        val due = amountDue(bill)
        if (due <= 0.005 || paidAmount >= due - 0.005) return "paid"
        if (paidAmount > 0.005) return "partial"
        val dueDate = parseDateOrNull(bill.dueDate.ifBlank { bill.orderDetails.dueDate })
        if (dueDate != null && dueDate.isBefore(LocalDate.now())) return "overdue"
        return "unpaid"
    }

    fun salesSign(bill: BillDocument): Int {
        if (bill.status == "cancelled" || bill.trashedAt != null) return 0
        val type = InvoiceType.fromKey(bill.invoiceType)
        return when {
            type.countsAsSale -> 1
            type == InvoiceType.CREDIT_NOTE -> -1
            else -> 0
        }
    }

    fun stockEffect(items: List<InvoiceLineItem>, invoiceTypeKey: String, status: String): Map<String, Double> {
        if (status == "cancelled") return emptyMap()
        val type = InvoiceType.fromKey(invoiceTypeKey)
        if (type.stockSign == 0) return emptyMap()
        val out = mutableMapOf<String, Double>()
        for (it in items) {
            if (it.productId.isBlank() || it.quantity <= 0.0) continue
            if (type == InvoiceType.CREDIT_NOTE && it.returnCondition != "Good") continue
            val prev = out[it.productId] ?: 0.0
            out[it.productId] = r2(prev + type.stockSign * it.quantity)
        }
        return out
    }

    fun stockDelta(from: Map<String, Double>, to: Map<String, Double>): Map<String, Double> {
        val keys = (from.keys + to.keys)
        val delta = mutableMapOf<String, Double>()
        for (k in keys) {
            val d = r2((to[k] ?: 0.0) - (from[k] ?: 0.0))
            if (abs(d) > 0.0001) delta[k] = d
        }
        return delta
    }

    fun formatDocNumber(
        settings: InvoiceNumberSettings,
        typePrefix: String,
        next: Int,
        dateIso: String = localToday()
    ): String {
        val d = parseDateOrNull(dateIso) ?: LocalDate.now()
        val fy = getFinancialYearLabel(d)
        val sep = settings.separator.ifBlank { "/" }
        val padded = next.toString().padStart(settings.padDigits.coerceIn(1, 8), '0')
        val prefix = when {
            typePrefix.equals(InvoiceType.NON_GST_SALE.prefix, ignoreCase = true) ->
                settings.nonGstPrefix.trim().ifBlank { "NGST" }.uppercase(Locale.ENGLISH)
            settings.format == "branded" && settings.brandPrefix.isNotBlank() ->
                settings.brandPrefix.trim().uppercase(Locale.ENGLISH)
            else -> typePrefix
        }
        return if (settings.showFinYear) "$prefix$sep$fy$sep$padded" else "$prefix$sep$padded"
    }

    // ---- Staff Monthly Commission Calculator (Net Sales excl. GST & Shipping) ----
    data class StaffCommissionResult(
        val netSalesExclGstAndShipping: Double,
        val billCount: Int,
        val appliedPercent: Double,
        val commissionAmount: Double,
        val matchedSlabLabel: String
    )

    fun netSalesForCommission(bill: BillDocument): Double {
        val sign = salesSign(bill)
        if (sign == 0) return 0.0
        val fx = if (bill.options.currency != "INR" && bill.options.exchangeRate > 0) bill.options.exchangeRate else 1.0
        // taxableAmount already excludes GST and excludes shippingCharges; subtract post-GST bill discount if any
        val base = max(0.0, bill.totals.taxableAmount - bill.totals.invoiceDiscountAmount)
        return r2(sign * base * fx)
    }

    fun computeStaffCommission(
        netSales: Double,
        billCount: Int,
        slabs: List<CommissionSlab>,
        mode: String = "flat_slab"
    ): StaffCommissionResult {
        val cleanSales = r2(max(0.0, netSales))
        if (cleanSales <= 0.0 || slabs.isEmpty()) {
            return StaffCommissionResult(cleanSales, billCount, 0.0, 0.0, if (slabs.isEmpty()) "No slabs set" else "No sales")
        }
        val sorted = slabs.sortedBy { it.minAmount }
        return if (mode == "progressive") {
            var totalComm = 0.0
            for (slab in sorted) {
                if (cleanSales <= slab.minAmount) continue
                val upper = slab.maxAmount ?: Double.POSITIVE_INFINITY
                val slice = max(0.0, min(cleanSales, upper) - slab.minAmount)
                totalComm += slice * slab.percent / 100.0
            }
            val rounded = r2(totalComm)
            val effPct = if (cleanSales > 0.0) r2(rounded * 100.0 / cleanSales) else 0.0
            StaffCommissionResult(cleanSales, billCount, effPct, rounded, "Tiered (${effPct}% eff.)")
        } else {
            val matched = sorted.lastOrNull { slab ->
                cleanSales >= slab.minAmount && (slab.maxAmount == null || cleanSales <= slab.maxAmount)
            } ?: sorted.lastOrNull { cleanSales >= it.minAmount }
            if (matched == null) {
                StaffCommissionResult(cleanSales, billCount, 0.0, 0.0, "Below min slab")
            } else {
                val comm = r2(cleanSales * matched.percent / 100.0)
                val maxTxt = matched.maxAmount?.let { formatCurrency(it) } ?: "Above"
                StaffCommissionResult(cleanSales, billCount, matched.percent, comm, "${formatCurrency(matched.minAmount)} – $maxTxt @ ${matched.percent}%")
            }
        }
    }

    // ---- GSTR-3B Section 49(5) & Rule 88A ITC Set-Off ----
    data class TaxBucket(val igst: Double = 0.0, val cgst: Double = 0.0, val sgst: Double = 0.0)
    data class ItcSetOffResult(val payable: TaxBucket, val used: TaxBucket, val carry: TaxBucket)

    fun setOffItc(liability: TaxBucket, credit: TaxBucket): ItcSetOffResult {
        var dueIgst = r2(max(0.0, liability.igst))
        var dueCgst = r2(max(0.0, liability.cgst))
        var dueSgst = r2(max(0.0, liability.sgst))

        var leftIgst = r2(max(0.0, credit.igst))
        var leftCgst = r2(max(0.0, credit.cgst))
        var leftSgst = r2(max(0.0, credit.sgst))

        var usedIgst = 0.0
        var usedCgst = 0.0
        var usedSgst = 0.0

        // 1. IGST credit -> IGST first
        val igstToIgst = min(leftIgst, dueIgst)
        leftIgst = r2(leftIgst - igstToIgst); dueIgst = r2(dueIgst - igstToIgst); usedIgst = r2(usedIgst + igstToIgst)

        // 2. Remaining IGST -> shortfall of CGST & SGST, then any remaining CGST/SGST
        val cgstShortfall = max(0.0, dueCgst - leftCgst)
        val igstToCgst1 = min(leftIgst, min(dueCgst, cgstShortfall))
        leftIgst = r2(leftIgst - igstToCgst1); dueCgst = r2(dueCgst - igstToCgst1); usedCgst = r2(usedCgst + igstToCgst1)

        val sgstShortfall = max(0.0, dueSgst - leftSgst)
        val igstToSgst1 = min(leftIgst, min(dueSgst, sgstShortfall))
        leftIgst = r2(leftIgst - igstToSgst1); dueSgst = r2(dueSgst - igstToSgst1); usedSgst = r2(usedSgst + igstToSgst1)

        val igstToCgst2 = min(leftIgst, dueCgst)
        leftIgst = r2(leftIgst - igstToCgst2); dueCgst = r2(dueCgst - igstToCgst2); usedCgst = r2(usedCgst + igstToCgst2)

        val igstToSgst2 = min(leftIgst, dueSgst)
        leftIgst = r2(leftIgst - igstToSgst2); dueSgst = r2(dueSgst - igstToSgst2); usedSgst = r2(usedSgst + igstToSgst2)

        // 3. CGST credit -> CGST, then IGST (never SGST)
        val cgstToCgst = min(leftCgst, dueCgst)
        leftCgst = r2(leftCgst - cgstToCgst); dueCgst = r2(dueCgst - cgstToCgst); usedCgst = r2(usedCgst + cgstToCgst)
        val cgstToIgst = min(leftCgst, dueIgst)
        leftCgst = r2(leftCgst - cgstToIgst); dueIgst = r2(dueIgst - cgstToIgst); usedIgst = r2(usedIgst + cgstToIgst)

        // 4. SGST credit -> SGST, then IGST (never CGST)
        val sgstToSgst = min(leftSgst, dueSgst)
        leftSgst = r2(leftSgst - sgstToSgst); dueSgst = r2(dueSgst - sgstToSgst); usedSgst = r2(usedSgst + sgstToSgst)
        val sgstToIgst = min(leftSgst, dueIgst)
        leftSgst = r2(leftSgst - sgstToIgst); dueIgst = r2(dueIgst - sgstToIgst); usedIgst = r2(usedIgst + sgstToIgst)

        return ItcSetOffResult(
            payable = TaxBucket(dueIgst, dueCgst, dueSgst),
            used = TaxBucket(usedIgst, usedCgst, usedSgst),
            carry = TaxBucket(leftIgst, leftCgst, leftSgst)
        )
    }

    // ---- GSTR-1 Summary & GSTN JSON Builder ----
    data class HsnSummaryRow(
        val hsn: String,
        val description: String,
        val uqc: String,
        val rate: Double,
        val qty: Double,
        val taxable: Double,
        val cgst: Double,
        val sgst: Double,
        val igst: Double,
        val cess: Double
    ) {
        val totalValue: Double get() = r2(taxable + cgst + sgst + igst + cess)
    }

    data class Gstr1Summary(
        val b2bBills: List<BillDocument>,
        val b2clBills: List<BillDocument>,
        val b2csBills: List<BillDocument>,
        val exportBills: List<BillDocument>,
        val creditNotes: List<BillDocument>,
        val hsnRows: List<HsnSummaryRow>,
        val totalTaxable: Double,
        val totalIgst: Double,
        val totalCgst: Double,
        val totalSgst: Double,
        val totalCess: Double
    )

    fun buildGstr1Summary(bills: List<BillDocument>): Gstr1Summary {
        // Strictly exclude Non-GST Sales (NON_GST_SALE) and non-GST bills from GSTR-1
        val active = bills.filter {
            it.trashedAt == null && it.status != "cancelled" &&
                it.invoiceType != InvoiceType.NON_GST_SALE.key &&
                (it.invoiceType == InvoiceType.TAX_INVOICE.key ||
                    it.invoiceType == InvoiceType.EXPORT_INVOICE.key ||
                    it.invoiceType == InvoiceType.CREDIT_NOTE.key)
        }
        val b2b = mutableListOf<BillDocument>()
        val b2cl = mutableListOf<BillDocument>()
        val b2cs = mutableListOf<BillDocument>()
        val exports = mutableListOf<BillDocument>()
        val cdnr = mutableListOf<BillDocument>()

        for (b in active) {
            if (b.invoiceType == InvoiceType.CREDIT_NOTE.key) {
                cdnr += b
                continue
            }
            val isExport = b.invoiceType == InvoiceType.EXPORT_INVOICE.key ||
                (b.clientCountry.isNotBlank() && !b.clientCountry.equals("India", ignoreCase = true))
            val hasGstin = decodeGstin(b.clientGstin).valid
            when {
                isExport -> exports += b
                hasGstin -> b2b += b
                b.totals.isInterstate && b.totals.total > 100_000.0 -> b2cl += b
                else -> b2cs += b
            }
        }

        // HSN Summary Table 12
        val hsnMap = linkedMapOf<String, HsnSummaryRow>()
        for (b in active) {
            val sign = if (b.invoiceType == InvoiceType.CREDIT_NOTE.key) -1.0 else 1.0
            val interstate = b.totals.isInterstate
            b.items.forEachIndexed { idx, item ->
                val computed = b.totals.lines.getOrNull(idx)
                val taxable = (computed?.taxable ?: (item.quantity * item.rate)) * sign
                val tax = (computed?.tax ?: 0.0) * sign
                val cess = (computed?.cess ?: 0.0) * sign
                val hsnCode = item.hsn.trim().ifBlank { "NA" }
                val key = "$hsnCode|${item.taxPercent}|${item.unit}"
                val prev = hsnMap[key]
                val igst = if (interstate) tax else 0.0
                val cgst = if (!interstate) r2(tax / 2.0) else 0.0
                val sgst = if (!interstate) r2(tax - cgst) else 0.0
                hsnMap[key] = if (prev == null) {
                    HsnSummaryRow(
                        hsn = hsnCode,
                        description = item.name.take(30),
                        uqc = item.unit.uppercase(Locale.ENGLISH),
                        rate = item.taxPercent,
                        qty = r2(item.quantity * sign),
                        taxable = r2(taxable),
                        cgst = cgst,
                        sgst = sgst,
                        igst = r2(igst),
                        cess = r2(cess)
                    )
                } else {
                    prev.copy(
                        qty = r2(prev.qty + item.quantity * sign),
                        taxable = r2(prev.taxable + taxable),
                        cgst = r2(prev.cgst + cgst),
                        sgst = r2(prev.sgst + sgst),
                        igst = r2(prev.igst + igst),
                        cess = r2(prev.cess + cess)
                    )
                }
            }
        }

        val totalTaxable = r2(active.sumOf { (if (it.invoiceType == InvoiceType.CREDIT_NOTE.key) -1 else 1) * it.totals.taxableAmount })
        val totalIgst = r2(active.sumOf { (if (it.invoiceType == InvoiceType.CREDIT_NOTE.key) -1 else 1) * it.totals.igst })
        val totalCgst = r2(active.sumOf { (if (it.invoiceType == InvoiceType.CREDIT_NOTE.key) -1 else 1) * it.totals.cgst })
        val totalSgst = r2(active.sumOf { (if (it.invoiceType == InvoiceType.CREDIT_NOTE.key) -1 else 1) * (it.totals.sgst + it.totals.utgst) })
        val totalCess = r2(active.sumOf { (if (it.invoiceType == InvoiceType.CREDIT_NOTE.key) -1 else 1) * it.totals.cess })

        return Gstr1Summary(
            b2bBills = b2b,
            b2clBills = b2cl,
            b2csBills = b2cs,
            exportBills = exports,
            creditNotes = cdnr,
            hsnRows = hsnMap.values.toList(),
            totalTaxable = totalTaxable,
            totalIgst = totalIgst,
            totalCgst = totalCgst,
            totalSgst = totalSgst,
            totalCess = totalCess
        )
    }

    fun buildGstr1Json(profile: BusinessProfile, fp: String, summary: Gstr1Summary): String {
        val root = JSONObject()
        root.put("gstin", profile.gstin.trim().uppercase(Locale.ENGLISH))
        root.put("fp", fp)
        root.put("version", "GST3.1.6")

        // B2B grouped by customer GSTIN
        val b2bArr = JSONArray()
        summary.b2bBills.groupBy { it.clientGstin.trim().uppercase(Locale.ENGLISH) }.forEach { (ctin, list) ->
            val supObj = JSONObject()
            supObj.put("ctin", ctin)
            val invArr = JSONArray()
            list.forEach { bill ->
                val inv = JSONObject()
                inv.put("inum", bill.invoiceNumber)
                val d = parseDateOrNull(bill.invoiceDate)
                inv.put("idt", d?.format(DateTimeFormatter.ofPattern("dd-MM-yyyy")) ?: bill.invoiceDate)
                inv.put("val", bill.totals.total)
                inv.put("pos", getStateCode(bill.orderDetails.placeOfSupply.ifBlank { bill.clientState }.ifBlank { bill.clientGstin }))
                inv.put("rchrg", if (bill.options.reverseCharge) "Y" else "N")
                inv.put("inv_typ", if (bill.clientIsSez) "SEWP" else "R")
                val itms = JSONArray()
                bill.items.forEachIndexed { idx, item ->
                    val comp = bill.totals.lines.getOrNull(idx)
                    val det = JSONObject()
                    det.put("txval", comp?.taxable ?: 0.0)
                    det.put("rt", item.taxPercent)
                    if (bill.totals.isInterstate) {
                        det.put("iamt", comp?.tax ?: 0.0)
                    } else {
                        val half = r2((comp?.tax ?: 0.0) / 2.0)
                        det.put("camt", half)
                        det.put("samt", r2((comp?.tax ?: 0.0) - half))
                    }
                    det.put("csamt", comp?.cess ?: 0.0)
                    val itemWrap = JSONObject()
                    itemWrap.put("num", (idx + 1) * 100)
                    itemWrap.put("itm_det", det)
                    itms.put(itemWrap)
                }
                inv.put("itms", itms)
                invArr.put(inv)
            }
            supObj.put("inv", invArr)
            b2bArr.put(supObj)
        }
        root.put("b2b", b2bArr)

        // Exports Table 6A (WPAY / WOPAY)
        val expArr = JSONArray()
        summary.exportBills.groupBy { if (it.options.isLut || it.orderDetails.exportType == "WOPAY") "WOPAY" else "WPAY" }.forEach { (expType, list) ->
            val grp = JSONObject()
            grp.put("exp_typ", expType)
            val invArr = JSONArray()
            list.forEach { bill ->
                val inv = JSONObject()
                val rate = if (bill.options.currency != "INR" && bill.options.exchangeRate > 0) bill.options.exchangeRate else 1.0
                inv.put("inum", bill.invoiceNumber)
                val d = parseDateOrNull(bill.invoiceDate)
                inv.put("idt", d?.format(DateTimeFormatter.ofPattern("dd-MM-yyyy")) ?: bill.invoiceDate)
                inv.put("val", r2(bill.totals.total * rate))
                if (bill.orderDetails.portCode.isNotBlank()) inv.put("sbpcode", bill.orderDetails.portCode.uppercase(Locale.ENGLISH))
                if (bill.orderDetails.shippingBillNo.isNotBlank()) inv.put("sbnum", bill.orderDetails.shippingBillNo)
                if (bill.orderDetails.shippingBillDate.isNotBlank()) {
                    val sbd = parseDateOrNull(bill.orderDetails.shippingBillDate)
                    inv.put("sbdt", sbd?.format(DateTimeFormatter.ofPattern("dd-MM-yyyy")) ?: bill.orderDetails.shippingBillDate)
                }
                val itms = JSONArray()
                bill.items.forEachIndexed { idx, item ->
                    val comp = bill.totals.lines.getOrNull(idx)
                    val det = JSONObject()
                    det.put("txval", r2((comp?.taxable ?: 0.0) * rate))
                    det.put("rt", item.taxPercent)
                    det.put("iamt", if (expType == "WPAY") r2((comp?.tax ?: 0.0) * rate) else 0.0)
                    det.put("csamt", r2((comp?.cess ?: 0.0) * rate))
                    itms.put(det)
                }
                inv.put("itms", itms)
                invArr.put(inv)
            }
            grp.put("inv", invArr)
            expArr.put(grp)
        }
        root.put("exp", expArr)

        // HSN Summary Table 12
        val hsnObj = JSONObject()
        val hsnData = JSONArray()
        summary.hsnRows.forEachIndexed { idx, r ->
            val row = JSONObject()
            row.put("num", idx + 1)
            row.put("hsn_sc", r.hsn)
            row.put("desc", r.description)
            row.put("uqc", r.uqc)
            row.put("qty", r.qty)
            row.put("rt", r.rate)
            row.put("txval", r.taxable)
            row.put("iamt", r.igst)
            row.put("camt", r.cgst)
            row.put("samt", r.sgst)
            row.put("csamt", r.cess)
            hsnData.put(row)
        }
        hsnObj.put("data", hsnData)
        root.put("hsn", hsnObj)
        return root.toString(2)
    }

    // ---- GSTR-2B Reconciliation ----
    data class Gstr2bRow(
        val status: String, // matched, amount_mismatch, book_only, twob_only
        val supplierName: String,
        val ctin: String,
        val invoiceNumber: String,
        val date: String,
        val twoBVal: Double,
        val bookVal: Double,
        val twoBTax: Double,
        val bookTax: Double
    )

    private fun normInv(s: String): String = s.uppercase(Locale.ENGLISH).replace(Regex("[^A-Z0-9]"), "")

    fun reconcileGstr2b(twoBJsonText: String, purchases: List<PurchaseRecord>): List<Gstr2bRow> {
        val root = JSONObject(twoBJsonText)
        val dataNode = root.optJSONObject("data") ?: root
        val docData = dataNode.optJSONObject("docdata") ?: dataNode
        val b2b = docData.optJSONArray("b2b") ?: JSONArray()

        val bookByKey = purchases.associateBy { "${it.supplierGstin.trim().uppercase()}::${normInv(it.invoiceNumber)}" }
        val matched = mutableSetOf<String>()
        val rows = mutableListOf<Gstr2bRow>()

        for (i in 0 until b2b.length()) {
            val sup = b2b.optJSONObject(i) ?: continue
            val ctin = sup.optString("ctin").uppercase(Locale.ENGLISH)
            val supName = sup.optString("trdnm")
            val invs = sup.optJSONArray("inv") ?: continue
            for (j in 0 until invs.length()) {
                val inv = invs.optJSONObject(j) ?: continue
                val inum = inv.optString("inum")
                val key = "$ctin::${normInv(inum)}"
                val twoBVal = inv.optDouble("val", 0.0)
                val itemsArr = inv.optJSONArray("items") ?: JSONArray()
                var twoBTax = 0.0
                for (k in 0 until itemsArr.length()) {
                    val it = itemsArr.optJSONObject(k) ?: continue
                    twoBTax += it.optDouble("igst", 0.0) + it.optDouble("cgst", 0.0) + it.optDouble("sgst", 0.0)
                }
                val book = bookByKey[key]
                if (book == null) {
                    rows += Gstr2bRow("twob_only", supName, ctin, inum, inv.optString("dt"), r2(twoBVal), 0.0, r2(twoBTax), 0.0)
                } else {
                    matched += key
                    val diff = abs(twoBVal - book.totalAmount)
                    val status = if (diff <= 1.0) "matched" else "amount_mismatch"
                    rows += Gstr2bRow(
                        status = status,
                        supplierName = supName.ifBlank { book.supplierName },
                        ctin = ctin,
                        invoiceNumber = inum,
                        date = inv.optString("dt").ifBlank { book.date },
                        twoBVal = r2(twoBVal),
                        bookVal = r2(book.totalAmount),
                        twoBTax = r2(twoBTax),
                        bookTax = r2(book.totalTax)
                    )
                }
            }
        }

        purchases.forEach { p ->
            val key = "${p.supplierGstin.trim().uppercase()}::${normInv(p.invoiceNumber)}"
            if (!matched.contains(key)) {
                rows += Gstr2bRow(
                    status = "book_only",
                    supplierName = p.supplierName,
                    ctin = p.supplierGstin.uppercase(Locale.ENGLISH),
                    invoiceNumber = p.invoiceNumber,
                    date = p.date,
                    twoBVal = 0.0,
                    bookVal = r2(p.totalAmount),
                    twoBTax = 0.0,
                    bookTax = r2(p.totalTax)
                )
            }
        }
        return rows
    }

    // ---- Income Tax Helper (FY 2025-26 / 2026-27 Old vs New Regime 115BAC) ----
    data class TaxRegimeComparison(
        val newTaxableIncome: Double,
        val newBaseTax: Double,
        val newRebate87A: Double,
        val newCess: Double,
        val newTotalTax: Double,
        val oldTaxableIncome: Double,
        val oldBaseTax: Double,
        val oldRebate87A: Double,
        val oldCess: Double,
        val oldTotalTax: Double,
        val recommended: String,
        val savings: Double
    )

    fun compareIncomeTaxRegimes(
        grossSalary: Double,
        businessProfit: Double,
        otherIncome: Double,
        deduction80C: Double,
        deduction80D: Double,
        deduction80CCD1B: Double,
        homeLoanInterest: Double,
        otherDeductions: Double
    ): TaxRegimeComparison {
        val totalGross = max(0.0, grossSalary + businessProfit + otherIncome)

        // New Regime (Section 115BAC - FY 2025-26 / 2026-27 slabs: ₹4L slabs + ₹75k std ded for salaried + ₹12L 87A rebate)
        val newStdDed = if (grossSalary > 0) min(75_000.0, grossSalary) else 0.0
        val newTaxable = max(0.0, totalGross - newStdDed)
        val newBase = computeSlabTax(
            newTaxable,
            listOf(
                400_000.0 to 0.0,
                800_000.0 to 0.05,
                1_200_000.0 to 0.10,
                1_600_000.0 to 0.15,
                2_000_000.0 to 0.20,
                2_400_000.0 to 0.25,
                Double.POSITIVE_INFINITY to 0.30
            )
        )
        val newRebate = if (newTaxable <= 1_200_000.0) min(newBase, 60_000.0) else 0.0
        val newAfterRebate = max(0.0, newBase - newRebate)
        val newCess = r2(newAfterRebate * 0.04)
        val newTotal = r2(newAfterRebate + newCess)

        // Old Regime (₹2.5L / ₹5L / ₹10L slabs + Chapter VI-A deductions + ₹5L 87A rebate)
        val oldStdDed = if (grossSalary > 0) min(50_000.0, grossSalary) else 0.0
        val capped80C = min(150_000.0, max(0.0, deduction80C))
        val capped80D = min(100_000.0, max(0.0, deduction80D))
        val cappedNps = min(50_000.0, max(0.0, deduction80CCD1B))
        val cappedHome = min(200_000.0, max(0.0, homeLoanInterest))
        val oldTaxable = max(0.0, totalGross - oldStdDed - capped80C - capped80D - cappedNps - cappedHome - max(0.0, otherDeductions))
        val oldBase = computeSlabTax(
            oldTaxable,
            listOf(
                250_000.0 to 0.0,
                500_000.0 to 0.05,
                1_000_000.0 to 0.20,
                Double.POSITIVE_INFINITY to 0.30
            )
        )
        val oldRebate = if (oldTaxable <= 500_000.0) min(oldBase, 12_500.0) else 0.0
        val oldAfterRebate = max(0.0, oldBase - oldRebate)
        val oldCess = r2(oldAfterRebate * 0.04)
        val oldTotal = r2(oldAfterRebate + oldCess)

        val recommended = if (newTotal <= oldTotal) "New Regime (115BAC)" else "Old Regime"
        val savings = r2(abs(oldTotal - newTotal))

        return TaxRegimeComparison(
            newTaxableIncome = r2(newTaxable),
            newBaseTax = r2(newBase),
            newRebate87A = r2(newRebate),
            newCess = newCess,
            newTotalTax = newTotal,
            oldTaxableIncome = r2(oldTaxable),
            oldBaseTax = r2(oldBase),
            oldRebate87A = r2(oldRebate),
            oldCess = oldCess,
            oldTotalTax = oldTotal,
            recommended = recommended,
            savings = savings
        )
    }

    private fun computeSlabTax(income: Double, slabs: List<Pair<Double, Double>>): Double {
        var prevLimit = 0.0
        var tax = 0.0
        for ((limit, rate) in slabs) {
            if (income <= prevLimit) break
            val slice = min(income, limit) - prevLimit
            if (slice > 0) tax += slice * rate
            prevLimit = limit
        }
        return r2(tax)
    }

    data class AdvanceTaxInstallment(val label: String, val dueDate: String, val cumulativePct: Int, val cumulativeAmount: Double, val installmentAmount: Double)

    fun computeAdvanceTaxSchedule(estimatedTax: Double): List<AdvanceTaxInstallment> {
        if (estimatedTax < 10_000.0) return emptyList()
        val quarters = listOf(
            Triple("Q1", "15 June", 15),
            Triple("Q2", "15 September", 45),
            Triple("Q3", "15 December", 75),
            Triple("Q4", "15 March", 100)
        )
        var prevCum = 0.0
        return quarters.map { (q, due, pct) ->
            val cum = r2(estimatedTax * pct / 100.0)
            val inst = r2(cum - prevCum)
            prevCum = cum
            AdvanceTaxInstallment(q, due, pct, cum, inst)
        }
    }
}
