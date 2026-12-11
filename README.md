# GST Billing (Native Android)

An offline-first native Android GST billing, inventory, and accounting application built with **Kotlin**, **Jetpack Compose**, **Material 3**, and **Room**.

## Features

- **Dashboard**: Real-time financial summary (sales, collected, receivable, GST payable, expenses), attention alerts, and quick actions.
- **Invoice & Document Editor**: Create and edit Tax Invoices, Quotations, Proforma Invoices, Delivery Challans, Credit Notes, Debit Notes, Purchase Orders, and Sales Orders with automatic CGST/SGST/UTGST/IGST computation, tax-inclusive MRP back-calculation, LUT exports, RCM, Cess, TDS/TCS, whole-bill discounts, round-off, and native A4 PDF export/sharing.
- **Clients & Products**: Manage customer/supplier GSTINs, billing/shipping addresses, credit limits, product catalog, HSN/SAC codes, GST slabs, stock tracking, and low-stock alerts.
- **Purchases, Expenses, Receipts & Cash Book**: Record supplier purchase bills with ITC eligibility, track business expenses, issue payment receipts, and maintain a daily cash & bank book.
- **Recurring Invoices**: Configure recurring billing templates and generate scheduled invoices on demand.
- **GST Returns (GSTR-1, GSTR-3B & GSTR-2B)**: Automatic B2B/B2CL/B2CS/CDNR/Export/HSN summaries, GSTN-compatible GSTR-1 JSON export, Rule 88A / Section 49(5) ITC set-off calculation, and GSTR-2B JSON reconciliation.
- **Reports & Income Tax**: Sales, purchase, party ledger, stock valuation, profit & loss reports, plus Old vs. New Regime (Section 115BAC) income tax comparison and advance tax schedule.
- **Local-First Storage & Backup**: All data is stored privately on-device using Room and DataStore, with full JSON backup export and restore.

## Architecture

- **UI**: Jetpack Compose + Material 3 (Light & Dark themes, bundled Inter typography, edge-to-edge layout, type-safe Navigation Compose)
- **Domain**: Pure Kotlin GST calculation and tax engine (`domain/GstEngine.kt`, `domain/GstModels.kt`)
- **Persistence**: Room database (`data/db/`) + Jetpack DataStore (`data/repository/BillingRepository.kt`)
- **PDF Generation**: Native Android `PdfDocument` A4 invoice and receipt renderer (`utils/InvoicePdfGenerator.kt`)

## Build

```bash
./gradlew :app:assembleDebug
```
