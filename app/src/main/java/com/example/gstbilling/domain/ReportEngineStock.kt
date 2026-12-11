package com.example.gstbilling.domain

import com.example.gstbilling.utils.ReportExportPayload

object ReportEngineStock {

    private fun inRange(date: String, from: String, to: String) = ReportEngine.inRange(date, from, to)
    private fun fmt(v: Double) = ReportEngine.fmt(v)
    private fun num(v: Double) = ReportEngine.num(v)
    private fun inr(b: BillDocument, raw: Double) = ReportEngine.inrAmount(b, raw)

    fun buildStockReport(id: ReportId, input: ReportInput): ReportExportPayload = when (id) {
        ReportId.STOCK_SUMMARY -> buildStockSummary(input)
        ReportId.ITEM_BY_PARTY -> buildItemByParty(input)
        ReportId.ITEM_PROFIT_LOSS -> buildItemProfitLoss(input)
        ReportId.LOW_STOCK_SUMMARY -> buildLowStockSummary(input)
        ReportId.ITEM_DETAIL -> buildItemDetail(input)
        ReportId.STOCK_DETAIL -> buildStockDetail(input)
        ReportId.SALE_PURCHASE_BY_CATEGORY -> buildSalePurchaseByCategory(input)
        ReportId.STOCK_SUMMARY_BY_CATEGORY -> buildStockSummaryByCategory(input)
        ReportId.ITEM_BATCH -> buildItemBatchReport(input)
        ReportId.ITEM_SERIAL -> buildItemSerialReport(input)
        ReportId.ITEM_WISE_DISCOUNT -> buildItemWiseDiscount(input)
        ReportId.MANUFACTURING_REPORT -> buildManufacturingReport(input)
        ReportId.CONSUMPTION_REPORT -> buildConsumptionReport(input)
        else -> buildStockSummary(input)
    }

    // 12. Stock Summary Report
    private fun buildStockSummary(input: ReportInput): ReportExportPayload {
        val goods = input.products.filter { it.kind != "service" }
        var totalQty = 0.0; var totalVal = 0.0
        val rows = goods.map { p ->
            val qty = p.stock ?: 0.0
            val cost = if (p.purchasePrice > 0) p.purchasePrice else p.sellingPrice
            val value = GstEngine.r2(qty * cost)
            totalQty += qty; totalVal += value
            listOf(p.name, p.hsn.ifBlank { "—" }, p.category.ifBlank { "Uncategorized" }, num(p.sellingPrice), num(p.purchasePrice), "${num(qty)} ${p.unit}", num(value))
        }
        return ReportExportPayload(
            title = "Stock Summary Report",
            periodLabel = input.periodLabel,
            fileBaseName = "Stock_Summary_${input.periodLabel}",
            summaryMetrics = listOf("Goods Items" to goods.size.toString(), "Total Stock Qty" to num(totalQty), "Stock Valuation" to fmt(totalVal)),
            columns = listOf("Item Name", "HSN", "Category", "Sale Price", "Purchase Price", "Stock Qty", "Stock Value"),
            rows = rows,
            footerRow = listOf("TOTAL", "${goods.size} items", "", "", "", num(totalQty), num(totalVal))
        )
    }

    // 13. Item Report by Party
    private fun buildItemByParty(input: ReportInput): ReportExportPayload {
        val partyFilter = input.selectedParty.trim()
        val matchParty = { name: String -> partyFilter.isBlank() || name.equals(partyFilter, true) }
        data class Acc(var saleQty: Double = 0.0, var saleAmt: Double = 0.0, var purQty: Double = 0.0, var purAmt: Double = 0.0)
        val map = linkedMapOf<Pair<String, String>, Acc>()

        input.bills.filter { inRange(it.invoiceDate, input.fromDate, input.toDate) && GstEngine.salesSign(it) != 0 && matchParty(it.clientName) }.forEach { b ->
            val sign = GstEngine.salesSign(b)
            val party = b.clientName.ifBlank { "Walk-in" }
            b.items.forEachIndexed { idx, it ->
                val acc = map.getOrPut(party to it.name.ifBlank { "Item" }) { Acc() }
                val amt = inr(b, b.totals.lines.getOrNull(idx)?.taxable ?: (it.quantity * it.rate))
                acc.saleQty += sign * it.quantity
                acc.saleAmt += sign * amt
            }
        }
        input.purchases.filter { inRange(it.date, input.fromDate, input.toDate) && matchParty(it.supplierName) }.forEach { p ->
            val party = p.supplierName.ifBlank { "Non-Party" }
            p.items.forEach { it ->
                val acc = map.getOrPut(party to it.name.ifBlank { "Item" }) { Acc() }
                acc.purQty += it.quantity
                acc.purAmt += it.quantity * it.rate
            }
        }
        val rows = map.entries.map { (k, a) ->
            listOf(k.first, k.second, num(a.saleQty), num(a.saleAmt), num(a.purQty), num(a.purAmt))
        }
        return ReportExportPayload(
            title = if (partyFilter.isBlank()) "Item Report by Party" else "Item Report: $partyFilter",
            periodLabel = input.periodLabel,
            fileBaseName = "Item_By_Party_${input.periodLabel}",
            summaryMetrics = listOf("Rows" to rows.size.toString(), "Sale Value" to fmt(map.values.sumOf { it.saleAmt }), "Purchase Value" to fmt(map.values.sumOf { it.purAmt })),
            columns = listOf("Party", "Item Name", "Sale Qty", "Sale Amount", "Purchase Qty", "Purchase Amount"),
            rows = rows,
            footerRow = listOf("TOTAL", "${rows.size} rows", num(map.values.sumOf { it.saleQty }), num(map.values.sumOf { it.saleAmt }), num(map.values.sumOf { it.purQty }), num(map.values.sumOf { it.purAmt }))
        )
    }

    // 14. Item Wise Profit & Loss
    private fun buildItemProfitLoss(input: ReportInput): ReportExportPayload {
        val costById = input.products.associate { it.id to it.purchasePrice }
        val costByName = input.products.associate { it.name.lowercase() to it.purchasePrice }
        data class Acc(var qty: Double = 0.0, var sale: Double = 0.0, var cost: Double = 0.0)
        val map = linkedMapOf<String, Acc>()

        input.bills.filter { inRange(it.invoiceDate, input.fromDate, input.toDate) && GstEngine.salesSign(it) != 0 }.forEach { b ->
            val sign = GstEngine.salesSign(b)
            b.items.forEachIndexed { idx, it ->
                val name = it.name.ifBlank { "Item" }
                val acc = map.getOrPut(name) { Acc() }
                val saleVal = inr(b, b.totals.lines.getOrNull(idx)?.taxable ?: (it.quantity * it.rate))
                val unitCost = costById[it.productId] ?: costByName[name.lowercase()] ?: 0.0
                acc.qty += sign * it.quantity
                acc.sale += sign * saleVal
                acc.cost += sign * it.quantity * unitCost
            }
        }
        val rows = map.entries.map { (name, a) ->
            val profit = GstEngine.r2(a.sale - a.cost)
            val margin = if (a.sale > 0) GstEngine.r2(profit * 100.0 / a.sale) else 0.0
            listOf(name, num(a.qty), num(a.sale), num(a.cost), num(profit), "${num(margin)}%")
        }
        val totSale = map.values.sumOf { it.sale }
        val totCost = map.values.sumOf { it.cost }
        val totProfit = GstEngine.r2(totSale - totCost)
        return ReportExportPayload(
            title = "Item Wise Profit & Loss",
            periodLabel = input.periodLabel,
            fileBaseName = "Item_Wise_PL_${input.periodLabel}",
            summaryMetrics = listOf("Items Sold" to rows.size.toString(), "Sales Value" to fmt(totSale), "Est. Cost" to fmt(totCost), "Profit" to fmt(totProfit)),
            columns = listOf("Item Name", "Qty Sold", "Sale Value", "Est. Cost", "Profit / Loss", "Margin %"),
            rows = rows,
            footerRow = listOf("TOTAL", num(map.values.sumOf { it.qty }), num(totSale), num(totCost), num(totProfit), "")
        )
    }

    // 15. Low Stock Summary Report
    private fun buildLowStockSummary(input: ReportInput): ReportExportPayload {
        val lowItems = input.products.filter { it.kind != "service" && it.stock != null && it.stock <= input.stockAlertThreshold }
        val totVal = lowItems.sumOf { (it.stock ?: 0.0) * (if (it.purchasePrice > 0) it.purchasePrice else it.sellingPrice) }
        return ReportExportPayload(
            title = "Low Stock Summary Report",
            subtitle = "Threshold: <= ${input.stockAlertThreshold} units",
            periodLabel = input.periodLabel,
            fileBaseName = "Low_Stock_Summary_${input.periodLabel}",
            summaryMetrics = listOf("Low Stock Items" to lowItems.size.toString(), "Threshold" to input.stockAlertThreshold.toString(), "Stock Value" to fmt(totVal)),
            columns = listOf("Item Name", "Category", "Min Alert", "Current Stock", "Unit", "Purchase Price", "Stock Value"),
            rows = lowItems.map { p ->
                val qty = p.stock ?: 0.0
                val cost = if (p.purchasePrice > 0) p.purchasePrice else p.sellingPrice
                listOf(p.name, p.category.ifBlank { "—" }, input.stockAlertThreshold.toString(), num(qty), p.unit, num(cost), num(qty * cost))
            },
            footerRow = listOf("TOTAL", "${lowItems.size} items", "", num(lowItems.sumOf { it.stock ?: 0.0 }), "", "", num(totVal))
        )
    }

    // 16. Item Detail Report (Transaction Movement Log)
    private fun buildItemDetail(input: ReportInput): ReportExportPayload {
        val itemFilter = input.selectedItem.trim()
        val matchItem = { name: String -> itemFilter.isBlank() || name.equals(itemFilter, true) }
        data class Move(val date: String, val item: String, val type: String, val ref: String, val party: String, val inQty: Double, val outQty: Double, val rate: Double)
        val moves = mutableListOf<Move>()

        input.purchases.filter { inRange(it.date, input.fromDate, input.toDate) }.forEach { p ->
            p.items.filter { matchItem(it.name) }.forEach { it ->
                moves += Move(p.date, it.name, "Purchase (In)", p.invoiceNumber.ifBlank { "PUR" }, p.supplierName, it.quantity, 0.0, it.rate)
            }
        }
        input.bills.filter { inRange(it.invoiceDate, input.fromDate, input.toDate) && it.status != "cancelled" }.forEach { b ->
            val sign = InvoiceType.fromKey(b.invoiceType).stockSign
            if (sign != 0) {
                b.items.filter { matchItem(it.name) }.forEach { it ->
                    moves += Move(
                        b.invoiceDate, it.name, InvoiceType.fromKey(b.invoiceType).label, b.invoiceNumber, b.clientName,
                        if (sign > 0) it.quantity else 0.0,
                        if (sign < 0) it.quantity else 0.0,
                        it.rate
                    )
                }
            }
        }
        val sorted = moves.sortedBy { it.date }
        val totIn = sorted.sumOf { it.inQty }
        val totOut = sorted.sumOf { it.outQty }
        return ReportExportPayload(
            title = if (itemFilter.isBlank()) "Item Detail Report" else "Item Detail: $itemFilter",
            periodLabel = input.periodLabel,
            fileBaseName = "Item_Detail_${itemFilter.ifBlank { "All" }}_${input.periodLabel}",
            summaryMetrics = listOf("Movements" to sorted.size.toString(), "Total In Qty" to num(totIn), "Total Out Qty" to num(totOut), "Net Change" to num(totIn - totOut)),
            columns = listOf("Date", "Item", "Type", "Ref No", "Party", "In Qty", "Out Qty", "Rate"),
            rows = sorted.map { listOf(it.date, it.item, it.type, it.ref, it.party.ifBlank { "—" }, num(it.inQty), num(it.outQty), num(it.rate)) },
            footerRow = listOf("TOTAL", "${sorted.size} rows", "", "", "", num(totIn), num(totOut), "")
        )
    }

    // 17. Stock Detail Report (Opening, Inward, Outward, Closing)
    private fun buildStockDetail(input: ReportInput): ReportExportPayload {
        val goods = input.products.filter { it.kind != "service" }
        var totIn = 0.0; var totOut = 0.0; var totCloseVal = 0.0
        val rows = goods.map { p ->
            val inQty = input.purchases.filter { inRange(it.date, input.fromDate, input.toDate) }
                .flatMap { it.items }.filter { it.productId == p.id || it.name.equals(p.name, true) }.sumOf { it.quantity }
            val outQty = input.bills.filter { inRange(it.invoiceDate, input.fromDate, input.toDate) && it.status != "cancelled" && InvoiceType.fromKey(it.invoiceType).stockSign < 0 }
                .flatMap { it.items }.filter { it.productId == p.id || it.name.equals(p.name, true) }.sumOf { it.quantity }
            val closing = p.stock ?: 0.0
            val opening = GstEngine.r2(closing - inQty + outQty)
            val cost = if (p.purchasePrice > 0) p.purchasePrice else p.sellingPrice
            val valClose = GstEngine.r2(closing * cost)
            totIn += inQty; totOut += outQty; totCloseVal += valClose
            listOf(p.name, p.unit, num(opening), num(inQty), num(outQty), num(closing), num(valClose))
        }
        return ReportExportPayload(
            title = "Stock Detail Report",
            periodLabel = input.periodLabel,
            fileBaseName = "Stock_Detail_${input.periodLabel}",
            summaryMetrics = listOf("Items" to goods.size.toString(), "Inward Qty" to num(totIn), "Outward Qty" to num(totOut), "Closing Value" to fmt(totCloseVal)),
            columns = listOf("Item Name", "Unit", "Est. Opening", "Inward Qty", "Outward Qty", "Closing Qty", "Closing Value"),
            rows = rows,
            footerRow = listOf("TOTAL", "${goods.size} items", "", num(totIn), num(totOut), num(goods.sumOf { it.stock ?: 0.0 }), num(totCloseVal))
        )
    }

    // 18. Sale/Purchase By Item Category
    private fun buildSalePurchaseByCategory(input: ReportInput): ReportExportPayload {
        val catById = input.products.associate { it.id to it.category.ifBlank { "Uncategorized" } }
        val catByName = input.products.associate { it.name.lowercase() to it.category.ifBlank { "Uncategorized" } }
        data class Acc(var sQty: Double = 0.0, var sAmt: Double = 0.0, var pQty: Double = 0.0, var pAmt: Double = 0.0)
        val map = linkedMapOf<String, Acc>()

        input.bills.filter { inRange(it.invoiceDate, input.fromDate, input.toDate) && GstEngine.salesSign(it) != 0 }.forEach { b ->
            val sign = GstEngine.salesSign(b)
            b.items.forEachIndexed { idx, it ->
                val cat = it.category.ifBlank { catById[it.productId] ?: catByName[it.name.lowercase()] ?: "Uncategorized" }
                val acc = map.getOrPut(cat) { Acc() }
                acc.sQty += sign * it.quantity
                acc.sAmt += sign * inr(b, b.totals.lines.getOrNull(idx)?.taxable ?: (it.quantity * it.rate))
            }
        }
        input.purchases.filter { inRange(it.date, input.fromDate, input.toDate) }.forEach { p ->
            p.items.forEach { it ->
                val cat = it.category.ifBlank { catById[it.productId] ?: catByName[it.name.lowercase()] ?: "Uncategorized" }
                val acc = map.getOrPut(cat) { Acc() }
                acc.pQty += it.quantity
                acc.pAmt += it.quantity * it.rate
            }
        }
        val rows = map.entries.map { (cat, a) -> listOf(cat, num(a.sQty), num(a.sAmt), num(a.pQty), num(a.pAmt)) }
        return ReportExportPayload(
            title = "Sale / Purchase By Item Category",
            periodLabel = input.periodLabel,
            fileBaseName = "Sale_Purchase_By_Category_${input.periodLabel}",
            summaryMetrics = listOf("Categories" to rows.size.toString(), "Total Sales" to fmt(map.values.sumOf { it.sAmt }), "Total Purchases" to fmt(map.values.sumOf { it.pAmt })),
            columns = listOf("Item Category", "Sale Qty", "Sale Amount", "Purchase Qty", "Purchase Amount"),
            rows = rows,
            footerRow = listOf("TOTAL", num(map.values.sumOf { it.sQty }), num(map.values.sumOf { it.sAmt }), num(map.values.sumOf { it.pQty }), num(map.values.sumOf { it.pAmt }))
        )
    }

    // 19. Stock Summary By Item Category
    private fun buildStockSummaryByCategory(input: ReportInput): ReportExportPayload {
        val grouped = input.products.filter { it.kind != "service" }.groupBy { it.category.ifBlank { "Uncategorized" } }
        var totQty = 0.0; var totVal = 0.0
        val rows = grouped.map { (cat, list) ->
            val q = list.sumOf { it.stock ?: 0.0 }
            val v = GstEngine.r2(list.sumOf { (it.stock ?: 0.0) * (if (it.purchasePrice > 0) it.purchasePrice else it.sellingPrice) })
            totQty += q; totVal += v
            listOf(cat, list.size.toString(), num(q), num(v))
        }
        return ReportExportPayload(
            title = "Stock Summary By Item Category",
            periodLabel = input.periodLabel,
            fileBaseName = "Stock_By_Category_${input.periodLabel}",
            summaryMetrics = listOf("Categories" to rows.size.toString(), "Total Qty" to num(totQty), "Total Value" to fmt(totVal)),
            columns = listOf("Item Category", "Item Count", "Stock Qty", "Stock Value"),
            rows = rows,
            footerRow = listOf("TOTAL", input.products.count { it.kind != "service" }.toString(), num(totQty), num(totVal))
        )
    }

    // 20. Item Batch Report
    private fun buildItemBatchReport(input: ReportInput): ReportExportPayload {
        val rows = mutableListOf<List<String>>()
        input.products.filter { it.batchNo.isNotBlank() || it.expiryDate.isNotBlank() }.forEach { p ->
            rows += listOf("Catalog", p.name, p.batchNo.ifBlank { "—" }, p.mfgDate.ifBlank { "—" }, p.expiryDate.ifBlank { "—" }, num(p.stock ?: 0.0), num(p.sellingPrice))
        }
        input.purchases.filter { inRange(it.date, input.fromDate, input.toDate) }.forEach { p ->
            p.items.filter { it.batchNo.isNotBlank() || it.expiryDate.isNotBlank() }.forEach { it ->
                rows += listOf("Purchase (${p.date})", it.name, it.batchNo.ifBlank { "—" }, "—", it.expiryDate.ifBlank { "—" }, num(it.quantity), num(it.rate))
            }
        }
        input.bills.filter { inRange(it.invoiceDate, input.fromDate, input.toDate) && it.status != "cancelled" }.forEach { b ->
            b.items.filter { it.batchNo.isNotBlank() || it.expiryDate.isNotBlank() }.forEach { it ->
                rows += listOf("Sale (${b.invoiceDate})", it.name, it.batchNo.ifBlank { "—" }, "—", it.expiryDate.ifBlank { "—" }, num(-it.quantity), num(it.rate))
            }
        }
        return ReportExportPayload(
            title = "Item Batch Report",
            periodLabel = input.periodLabel,
            fileBaseName = "Item_Batch_Report_${input.periodLabel}",
            summaryMetrics = listOf("Batch Records" to rows.size.toString()),
            columns = listOf("Source", "Item Name", "Batch No", "Mfg Date", "Expiry Date", "Qty", "Rate"),
            rows = rows
        )
    }

    // 21. Item Serial Report
    private fun buildItemSerialReport(input: ReportInput): ReportExportPayload {
        val rows = mutableListOf<List<String>>()
        input.products.filter { it.serialNo.isNotBlank() }.forEach { p ->
            rows += listOf("In Stock", p.name, p.serialNo, p.hsn.ifBlank { "—" }, "Catalog", num(p.sellingPrice))
        }
        input.purchases.filter { inRange(it.date, input.fromDate, input.toDate) }.forEach { p ->
            p.items.filter { it.serialNo.isNotBlank() }.forEach { it ->
                rows += listOf("Purchased (${p.date})", it.name, it.serialNo, it.hsn.ifBlank { "—" }, p.supplierName, num(it.rate))
            }
        }
        input.bills.filter { inRange(it.invoiceDate, input.fromDate, input.toDate) && it.status != "cancelled" }.forEach { b ->
            b.items.filter { it.serialNo.isNotBlank() }.forEach { it ->
                rows += listOf("Sold (${b.invoiceDate})", it.name, it.serialNo, it.hsn.ifBlank { "—" }, b.clientName, num(it.rate))
            }
        }
        return ReportExportPayload(
            title = "Item Serial Report",
            periodLabel = input.periodLabel,
            fileBaseName = "Item_Serial_Report_${input.periodLabel}",
            summaryMetrics = listOf("Tracked Serials" to rows.size.toString()),
            columns = listOf("Status / Date", "Item Name", "Serial No", "HSN", "Party / Source", "Rate"),
            rows = rows
        )
    }

    // 22. Item Wise Discount
    private fun buildItemWiseDiscount(input: ReportInput): ReportExportPayload {
        data class Acc(var qty: Double = 0.0, var gross: Double = 0.0, var disc: Double = 0.0)
        val map = linkedMapOf<String, Acc>()
        input.bills.filter { inRange(it.invoiceDate, input.fromDate, input.toDate) && GstEngine.salesSign(it) != 0 }.forEach { b ->
            val sign = GstEngine.salesSign(b)
            b.items.forEachIndexed { idx, it ->
                val line = b.totals.lines.getOrNull(idx)
                val d = inr(b, line?.discount ?: 0.0)
                if (d > 0) {
                    val acc = map.getOrPut(it.name.ifBlank { "Item" }) { Acc() }
                    acc.qty += sign * it.quantity
                    acc.gross += sign * inr(b, line?.gross ?: (it.quantity * it.rate))
                    acc.disc += sign * d
                }
            }
        }
        val rows = map.entries.map { (name, a) ->
            val avgPct = if (a.gross > 0) GstEngine.r2(a.disc * 100.0 / a.gross) else 0.0
            listOf(name, num(a.qty), num(a.gross), num(a.disc), "${num(avgPct)}%")
        }
        val totDisc = map.values.sumOf { it.disc }
        return ReportExportPayload(
            title = "Item Wise Discount",
            periodLabel = input.periodLabel,
            fileBaseName = "Item_Wise_Discount_${input.periodLabel}",
            summaryMetrics = listOf("Discounted Items" to rows.size.toString(), "Total Discount" to fmt(totDisc)),
            columns = listOf("Item Name", "Qty", "Gross Sale", "Discount Given", "Avg Disc %"),
            rows = rows,
            footerRow = listOf("TOTAL", num(map.values.sumOf { it.qty }), num(map.values.sumOf { it.gross }), num(totDisc), "")
        )
    }

    // 23. Manufacturing Report
    private fun buildManufacturingReport(input: ReportInput): ReportExportPayload {
        val mfgProducts = input.products.filter { it.isManufactured }
        val scopedBills = input.bills.filter { inRange(it.invoiceDate, input.fromDate, input.toDate) && GstEngine.salesSign(it) > 0 }
        var totProducedStock = 0.0; var totSaleVal = 0.0
        val rows = mfgProducts.map { p ->
            val soldQty = scopedBills.flatMap { it.items }.filter { it.productId == p.id || it.name.equals(p.name, true) }.sumOf { it.quantity }
            val soldVal = GstEngine.r2(soldQty * p.sellingPrice)
            val stockQty = p.stock ?: 0.0
            totProducedStock += stockQty; totSaleVal += soldVal
            listOf(p.name, p.hsn.ifBlank { "—" }, p.rawMaterialNotes.ifBlank { "Standard BOM" }, num(stockQty), num(soldQty), num(p.purchasePrice), num(soldVal))
        }
        return ReportExportPayload(
            title = "Manufacturing Report",
            periodLabel = input.periodLabel,
            fileBaseName = "Manufacturing_Report_${input.periodLabel}",
            summaryMetrics = listOf("Manufactured Items" to mfgProducts.size.toString(), "Finished Stock" to num(totProducedStock), "Output Sales" to fmt(totSaleVal)),
            columns = listOf("Finished Good", "HSN", "Raw Materials / BOM", "In Stock", "Sold Qty", "Unit Cost", "Sales Value"),
            rows = rows,
            footerRow = listOf("TOTAL", "${mfgProducts.size} items", "", num(totProducedStock), "", "", num(totSaleVal))
        )
    }

    // 24. Consumption Report
    private fun buildConsumptionReport(input: ReportInput): ReportExportPayload {
        data class Acc(var unit: String = "Pcs", var purchasedQty: Double = 0.0, var purchaseCost: Double = 0.0, var currentStock: Double = 0.0)
        val map = linkedMapOf<String, Acc>()

        input.purchases.filter { inRange(it.date, input.fromDate, input.toDate) }.forEach { p ->
            p.items.filter { it.isRawMaterial || it.category.contains("raw", true) }.forEach { it ->
                val acc = map.getOrPut(it.name.ifBlank { "Raw Material" }) { Acc(unit = it.unit) }
                acc.purchasedQty += it.quantity
                acc.purchaseCost += it.quantity * it.rate
                val prod = input.products.firstOrNull { pr -> pr.id == it.productId || pr.name.equals(it.name, true) }
                if (prod?.stock != null) acc.currentStock = prod.stock
            }
        }
        // Also include raw material expenses
        val rawExp = input.expenses.filter { inRange(it.date, input.fromDate, input.toDate) && it.category.contains("Raw", true) }
        rawExp.forEach { e ->
            val acc = map.getOrPut(e.description.ifBlank { "Raw Material Expense" }) { Acc(unit = "Lot") }
            acc.purchasedQty += 1.0
            acc.purchaseCost += (e.amount - e.gstAmount).coerceAtLeast(0.0)
        }

        val rows = map.entries.map { (name, a) ->
            val consumed = (a.purchasedQty - a.currentStock).coerceAtLeast(0.0)
            listOf(name, a.unit, num(a.purchasedQty), num(a.currentStock), num(consumed), num(a.purchaseCost))
        }
        val totCost = map.values.sumOf { it.purchaseCost }
        return ReportExportPayload(
            title = "Consumption Report",
            periodLabel = input.periodLabel,
            fileBaseName = "Consumption_Report_${input.periodLabel}",
            summaryMetrics = listOf("Materials" to rows.size.toString(), "Total Material Cost" to fmt(totCost)),
            columns = listOf("Raw Material", "Unit", "Procured Qty", "Remaining Stock", "Est. Consumed", "Total Cost"),
            rows = rows,
            footerRow = listOf("TOTAL", "${rows.size} items", num(map.values.sumOf { it.purchasedQty }), num(map.values.sumOf { it.currentStock }), "", num(totCost))
        )
    }
}
