# GST Billing Mobile App — Complete Changelog & Audit Report

### Cutoff Milestone Confirmation
**Strict Cutoff Milestone:** All changes documented below are strictly limited to those discussed and implemented **prior to User Request #10** (the message where commercial multi-company licensing and the SQL web admin panel were first introduced).

*Scope Exclusion Note:* All multi-tenant SQL Web Admin Panel implementations, company licensing registries, and backend revisions introduced in or after Request #10 (`cloud-hosting/sql-admin-panel/`, `cloud-hosting/php-mysql-admin/`, multi-company licensing tables, and commercial tier management) are **completely excluded** from this audit.

*Context Truncation Disclosure:* Early turns covering the initial raw PC-to-Android conversion are preserved in the conversation's persistent project state and architectural summaries, while recent turns detailing build signing, UI symmetrical fixes, crash debugging, and role-based team login are directly visible in full. All sections below are reconstructed faithfully from the active codebase and conversation record without speculation.

---

## 1. PC-to-Mobile Conversion Changes

1. **Native Android Platform & Toolchain Migration**
   - Transformed the original desktop/PC billing application into a native 64-bit Android application targeting Android 14/15 (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`).
   - Configured Gradle Kotlin DSL (`build.gradle.kts`, `settings.gradle.kts`) with Kotlin 2.x, Compose Compiler Plugin, Kotlinx Serialization, and Kotlin Symbol Processing (KSP).
   - Set fixed application identity (`applicationId = "com.aistudio.gstbilling.rkmxvp"`, `versionCode = 1`, `versionName = "1.10.88"`).

2. **Database Engine Replacement (Room SQLite)**
   - Replaced PC flat-file/desktop database storage with Android **Room ORM** (`AppDatabase.kt`, `Daos.kt`, `Entities.kt`).
   - Implemented relational DAOs for Bills, Clients, Products, Raw Materials, Purchases, Expenses, Receipts, Cash & Bank entries, Recurring Profiles, Business Profiles, and Users.
   - Added JSON type converters (`Converters.kt`) to store complex nested bill item lists and transport metadata natively inside SQLite columns.

3. **Architecture & State Management (MVVM + Coroutines)**
   - Replaced synchronous PC event scripts with reactive Clean MVVM Architecture (`BillingRepository.kt`, `BillingViewModel.kt`, `GstBillingAppShell.kt`).
   - Converted all database and sync operations to non-blocking Kotlin Coroutines (`Dispatchers.IO`) with reactive `StateFlow` streams.

4. **Type-Safe Jetpack Navigation Compose**
   - Eliminated PC multi-window/modal window structures in favor of single-activity Jetpack Navigation Compose.
   - Defined 17 type-safe `@Serializable` destination objects (`RouteDashboard`, `RouteNewInvoice`, `RouteNonGstSales`, `RouteExportInvoice`, `RouteClients`, `RouteProducts`, `RouteRawMaterials`, `RoutePurchases`, `RouteExpenses`, `RouteReceipts`, `RouteCashBook`, `RouteRecurring`, `RouteGstReturns`, `RouteReports`, `RouteIncomeTax`, `RouteTeamUsers`, `RouteSettings`).

5. **Hardware & Operating System Integrations**
   - **Zero-Permission Photo Picker**: Replaced desktop file-browsing dialogs with Android Activity Result Contracts (`ActivityResultContracts.PickVisualMedia`) for importing business logos and authorized signatures without requiring legacy storage permissions.
   - **Native PDF Graphics Generation**: Replaced desktop browser printing with an on-device Android `PdfDocument` engine (`InvoicePdfGenerator.kt`, `ReportExporter.kt`), generating both standard A4 invoices and 58mm/80mm Thermal POS receipts with direct sharing via Android `FileProvider`.
   - **On-Device UPI QR Engine**: Built an embedded ZXing bitmap matrix renderer (`UpiQrGenerator.kt`) that draws dynamic payment QR codes (`upi://pay?...`) on generated bills without external network requests.
   - **Lightweight Icon Subset**: Substituted the heavy `material-icons-extended` dependency with a tailored subset (`ExtendedIconsSubset.kt`) to reduce APK size and build overhead.

---

## 2. UI & UX Changes

1. **Material Design 3 Theming & Responsive Shell**
   - Established a centralized M3 theme (`Theme.kt`) with dynamic Light/Dark mode toggling persisted in DataStore.
   - Built an adaptable application shell (`GstBillingAppShell.kt`) featuring an organized Modal Navigation Drawer grouping screens into *CRM Billing*, *Money & Books*, *Tax & Reports*, and *Workspace*.
   - Designed a persistent Top App Bar displaying active Business Profile badges, notification indicators, dark mode toggles, and contextual back navigation.

2. **Dashboard & Analytics Screen (`DashboardScreen.kt`)**
   - Built a mobile dashboard with responsive KPI summary cards (Today's Sales, Monthly GST, Total Receivables, Total Payables, Cash in Hand, Low-Stock items).
   - Added an interactive 30-day sales volume trend bar chart and quick-action pills for fast invoice and expense creation.

3. **Mobile Invoice Editor (`InvoiceEditorScreen.kt`)**
   - Created a mobile billing flow with party type selectors (Registered B2B, Unregistered B2C, Composition, SEZ), auto-suggesting client dropdowns, and collapsible item cards.
   - Added interactive rate chips (0%, 0.25%, 3%, 5%, 12%, 18%, 28%, 40%), cess fields, line-item discounts, transport/E-Way bill accordions, and instant PDF preview sheets.

4. **Dedicated Sales Interfaces (`NonGstSalesScreen.kt` & `ExportInvoiceScreen.kt`)**
   - Designed a simplified retail sales screen (`NonGstSalesScreen.kt`) optimized for quick over-the-counter cash transactions.
   - Built an export billing screen (`ExportInvoiceScreen.kt`) with multi-currency selectors (USD, EUR, GBP, AED, etc.), exchange rate fields, Port Code, Shipping Bill inputs, and LUT ARN toggles.

5. **Inventory & Directory Management (`ClientsScreen.kt`, `ProductsScreen.kt`, `RawMaterialsScreen.kt`)**
   - Implemented searchable list screens with sticky search bars, category chips, zero-stock badges, client ledger balance badges, and one-tap WhatsApp/Phone shortcuts.
   - Built `RawMaterialsScreen.kt` to monitor raw stock levels, purchase rates, and reorder alerts.

6. **Financial Bookkeeping Screens (`CashBookScreen.kt`, `PurchasesScreen.kt`, `ExpensesScreen.kt`)**
   - Designed a dual-column cashbook view with running balances, cash vs. bank tabs, and physical cash drawer reconciliation dialogs.
   - Created purchase and expense logging screens with ITC eligibility tags (Ineligible, Capital Goods, Input Services, Normal) and expense classification.

7. **Tax & Compliance Screens (`GstReturnsScreen.kt` & `IncomeTaxScreen.kt`)**
   - Built accordion filing dashboards for GSTR-1, GSTR-3B, and GSTR-2B with period selectors (Monthly/Quarterly) and JSON export actions.
   - Created an interactive Income Tax calculator for Section 44AD / 44ADA presumptive taxation with advance tax calendar milestones.

8. **26-Report Analytics Suite (`ReportsScreen.kt`)**
   - Created a categorized report browser with date-range filters, party/item dropdowns, in-app data tables, and export options (PDF, CSV, text).

9. **Settings & Customization (`SettingsScreen.kt`)**
   - Implemented an interactive customization screen for uploading business logos, capturing signatures, selecting invoice PDF color themes (5 palettes), configuring numbering schemes, and managing multi-business profiles.

10. **Role-Gated Start Screen (`LoginGateScreen` in `TeamAndAuthScreens.kt`)**
    - Built a mobile authentication gate with a 3-way role selector (**Admin | Manager | Staff**), password fields, an offline local setup mode for Admins, and a Team Link Code input area for staff phones.

---

## 3. Features & Functionality Added

1. **Indian GST Calculation Engine (`GstEngine.kt`)**
   - Auto-detection of intra-state transactions (CGST + SGST) versus inter-state transactions (IGST) using 2-digit Indian state codes (01 to 38).
   - Special tax logic for 5 Union Territories without legislature (04, 26, 31, 35, 38) where CGST + UTGST applies.
   - Support for Reverse Charge Mechanism (RCM), item-level Cess, and Section 206C(1H) TCS / Section 194Q TDS calculations with threshold tracking.
   - Indian numbering system currency formatting (`en-IN`: Lakhs and Crores) and automated Words-to-Currency conversion for invoices.

2. **Comprehensive Document Generation (`InvoicePdfGenerator.kt`)**
   - Support for 8 document types: Tax Invoices, Proforma Invoices, Quotations/Estimates, Delivery Challans, Credit Notes, Debit Notes, Non-GST Cash Memos, and Export Invoices.
   - Automated generation of dynamic UPI payment QR codes on invoices.
   - Generation of compact 58mm and 80mm thermal receipt formats for portable Bluetooth POS printers.

3. **Export Packing List Engine (`PackingListComponents.kt`)**
   - Added container/carton packing list generators supporting package dimensions, carton counts, net weight, and gross weight calculations.

4. **Full 26-Report Business Intelligence Engine (`ReportCatalog.kt`, `ReportEngineCore.kt`, `ReportEngineStock.kt`)**
   - GSTR-1, Sale Report, Purchase Report, Day Book, All Transactions, Profit & Loss, Balance Sheet.
   - Party Statement, Party P&L, All Parties, Sale/Purchase by Party.
   - Stock Summary, Item by Party, Item P&L, Low Stock Summary, Item Detail, Stock Detail, Category Sales, Category Stock, Item Batch, Item Serial, Item Discount, Manufacturing Report, Consumption Report.
   - Bank Statement, Form 27EQ TCS Statement.

5. **Multi-Business Profile Switcher**
   - Built an in-app profile switcher allowing users to maintain multiple independent businesses/branches (with separate GSTINs, addresses, logos, and bank details) in the same app.

6. **Role-Based Access Control (RBAC) & Team Management**
   - Three distinct operational roles: `ADMIN`, `MANAGER`, and `USER` (Staff).
   - Granular permission flags: `canCreateBills`, `canEditBills`, `canDeleteBills`, `canViewExportInvoices`, `canManageClientsProducts`, `canManagePurchasesExpenses`, `canViewCashAndBank`, `canViewProfitAndLoss`, `canViewGstAndReports`, `canManageSettings`.
   - Monthly sales staff commission calculator supporting both flat slabs and percentage models.

7. **Initial Multi-User Team Sync Engine (`CloudSyncManager.kt`, `cloud-hosting/php/`, `cloud-hosting/node/`)**
   - Complete bi-directional sync of bills, clients, products, raw materials, purchases, expenses, receipts, cash entries, recurring schedules, and profiles.
   - Deletion tombstone tracking (`deletedIds`) to propagate record deletions reliably across devices.
   - PBKDF2-HMAC-SHA256 password hashing (100,000 iterations, 16-byte random salt) implemented in `PasswordUtils.kt`.
   - Team Link Code generator (`GSTLINK:...` base64url payload with Server URL + Workspace ID) for securely provisioning staff phones without exposing Admin's master API key.
   - Per-user signed session tokens (`gst1.<payload>.<sig>`) generated by the backend to enforce role-based sync permissions.
   - Automatic sync triggers on local data mutations.

---

## 4. Bugs Fixed & Issues Resolved

1. **GitHub Actions Keystore Mismatch / APK Installation Failure**
   - *(a) Bug/Issue:* When compiling APKs via GitHub Actions, every build runner generated a fresh temporary keystore with a conflicting SHA-256 certificate fingerprint. When users tried to install the updated APK on their phone, Android blocked the update with `INSTALL_FAILED_UPDATE_INCOMPATIBLE` ("App not installed as package appears to be invalid").
   - *(b) Exact Fix:* Generated a persistent debug keystore, encoded it as a base64 string (`debug.keystore.base64`) committed to the repository, updated `.github/workflows/build-apk.yml` to decode this exact keystore before building, and explicitly pinned `signingConfig = signingConfigs.getByName("debugConfig")` for both `debug` and `release` build types in `app/build.gradle.kts`.

2. **Data Reset / Data Loss Upon Installing New Builds**
   - *(a) Bug/Issue:* Users reported that products and bills entered in an earlier build disappeared when installing a new build because signature mismatches forced a full uninstall/reinstall or triggered Room database destruction.
   - *(b) Exact Fix:* Pinned a consistent `applicationId = "com.aistudio.gstbilling.rkmxvp"` and signing keystore across all builds to allow seamless in-place APK updates without data wipes. Verified Room schema stability (`AppDatabase.kt`), and built an offline JSON Backup & Restore utility (`exportBackupJson()` / `importBackupJson()`) in `SettingsScreen.kt` so users can export and re-import complete business datasets.

3. **Asymmetrical Margins, Paddings, and Misaligned UI Boxes**
   - *(a) Bug/Issue:* User screenshots showed uneven horizontal and vertical spacing across segmented pills, metric overview cards, and container boxes in Dashboard, Expenses, Products, Raw Materials, Settings, and Team screens (e.g., chips with lopsided text padding and cards pressing unevenly against screen edges).
   - *(b) Exact Fix:* Refactored `CommonComponents.kt`, `DashboardScreen.kt`, `ExpensesScreen.kt`, `ProductsScreen.kt`, `RawMaterialsScreen.kt`, `SettingsScreen.kt`, and `TeamAndAuthScreens.kt`. Standardized `CrmSegmentedPill` inner padding (`horizontal = 14.dp, vertical = 8.dp`), wrapped card contents in symmetric padding (`16.dp` / `18.dp`), and replaced inconsistent spacers with symmetric `Arrangement.spacedBy(8.dp)`.

4. **App Automatically Closing / Crashing After Sometime**
   - *(a) Bug/Issue:* The application unexpectedly crashed or became sluggish after running for a few minutes. Root-cause analysis revealed: (1) severe GPU/RenderNode memory exhaustion caused by four heavy `.blur(80.dp)` modifiers in `CommonComponents.kt` (`CrmGlassBackdrop`) rendering continuously, (2) unbounded coroutine flow collections in `BillingViewModel.kt`, and (3) null-pointer exceptions from unsafe `!!` operators in composables.
   - *(b) Exact Fix:*
     - Removed all four `.blur(80.dp)` modifiers in `CommonComponents.kt` and replaced them with hardware-accelerated semi-transparent gradient surfaces (`Brush.radialGradient` with lightweight alpha fills).
     - Refactored flow subscriptions in `BillingViewModel.kt` to use `stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ...)` to automatically release inactive collectors.
     - Replaced all unsafe force-unwraps (`!!`) across screen composables with safe-calls (`?.`) and fallback defaults.

5. **Security Leak: Staff Devices Auto-Logging into Admin Screen on Clean Install**
   - *(a) Bug/Issue:* When the APK was installed on a staff member's device, the app defaulted to automatically logging in as Owner/Admin with full access to Profit & Loss, Bank Balances, and Settings without prompting for credentials.
   - *(b) Exact Fix:*
     - Introduced an explicit `AuthGateState` state machine (`LOADING`, `LOGGED_OUT`, `LOGGED_IN`) in `BillingViewModel.kt` and `GstBillingAppShell.kt`.
     - Disabled automatic Admin auto-login on clean install in `BillingRepository.kt`.
     - Created `LoginGateScreen` in `TeamAndAuthScreens.kt` requiring users to select their role (**Admin | Manager | Staff**) and authenticate with credentials.
     - Secured accounts with PBKDF2-HMAC-SHA256 password hashing (`PasswordUtils.kt`) and implemented Team Link Codes so staff phones authenticate directly against the sync server with session tokens rather than gaining unrestricted admin privileges.

6. **Raw Materials Missing from Cloud Sync Bundle**
   - *(a) Bug/Issue:* While invoices, products, and clients synchronized across devices, raw materials inventory created on one device failed to sync to other team members' phones.
   - *(b) Exact Fix:* Added `rawMaterials: List<RawMaterialRecord>` to `BackupBundle` in `GstModels.kt`, updated `CloudSyncManager.kt` merge logic (`mergeBundles`) to resolve raw materials using timestamp-based conflict resolution, and connected Room DAO and Repository methods to pull and push raw materials during cloud sync.

---

## 5. Affected Files / Components Summary

- **Build & CI/CD Configurations:**
  - `app/build.gradle.kts`
  - `.github/workflows/build-apk.yml`
  - `debug.keystore.base64`

- **Android System & Manifest:**
  - `app/src/main/AndroidManifest.xml`
  - `app/src/main/res/xml/file_paths.xml`
  - `app/src/main/res/values/strings.xml`
  - `app/src/main/res/values/themes.xml`

- **Database Layer (Room SQLite):**
  - `app/src/main/java/com/example/gstbilling/data/db/AppDatabase.kt`
  - `app/src/main/java/com/example/gstbilling/data/db/Daos.kt`
  - `app/src/main/java/com/example/gstbilling/data/db/Entities.kt`
  - `app/src/main/java/com/example/gstbilling/data/repository/BillingRepository.kt`

- **Domain Models & Computation Engines:**
  - `app/src/main/java/com/example/gstbilling/domain/GstEngine.kt`
  - `app/src/main/java/com/example/gstbilling/domain/GstModels.kt`
  - `app/src/main/java/com/example/gstbilling/domain/ReportCatalog.kt`
  - `app/src/main/java/com/example/gstbilling/domain/ReportEngineCore.kt`
  - `app/src/main/java/com/example/gstbilling/domain/ReportEngineStock.kt`

- **Application Architecture & Navigation:**
  - `app/src/main/java/com/example/gstbilling/GstBillingApp.kt`
  - `app/src/main/java/com/example/gstbilling/MainActivity.kt`
  - `app/src/main/java/com/example/gstbilling/ui/BillingViewModel.kt`
  - `app/src/main/java/com/example/gstbilling/ui/GstBillingAppShell.kt`

- **UI Components & Themes:**
  - `app/src/main/java/com/example/gstbilling/ui/theme/Theme.kt`
  - `app/src/main/java/com/example/gstbilling/ui/components/CommonComponents.kt`
  - `app/src/main/java/com/example/gstbilling/ui/components/PackingListComponents.kt`
  - `app/src/main/java/androidx/compose/material/icons/filled/ExtendedIconsSubset.kt`

- **UI Screens:**
  - `app/src/main/java/com/example/gstbilling/ui/screens/DashboardScreen.kt`
  - `app/src/main/java/com/example/gstbilling/ui/screens/InvoiceEditorScreen.kt`
  - `app/src/main/java/com/example/gstbilling/ui/screens/NonGstSalesScreen.kt`
  - `app/src/main/java/com/example/gstbilling/ui/screens/ExportInvoiceScreen.kt`
  - `app/src/main/java/com/example/gstbilling/ui/screens/ClientsScreen.kt`
  - `app/src/main/java/com/example/gstbilling/ui/screens/ProductsScreen.kt`
  - `app/src/main/java/com/example/gstbilling/ui/screens/RawMaterialsScreen.kt`
  - `app/src/main/java/com/example/gstbilling/ui/screens/PurchasesScreen.kt`
  - `app/src/main/java/com/example/gstbilling/ui/screens/ExpensesScreen.kt`
  - `app/src/main/java/com/example/gstbilling/ui/screens/ReceiptsAndRecurringScreens.kt`
  - `app/src/main/java/com/example/gstbilling/ui/screens/CashBookScreen.kt`
  - `app/src/main/java/com/example/gstbilling/ui/screens/GstReturnsScreen.kt`
  - `app/src/main/java/com/example/gstbilling/ui/screens/ReportsScreen.kt`
  - `app/src/main/java/com/example/gstbilling/ui/screens/IncomeTaxScreen.kt`
  - `app/src/main/java/com/example/gstbilling/ui/screens/SettingsScreen.kt`
  - `app/src/main/java/com/example/gstbilling/ui/screens/TeamAndAuthScreens.kt`

- **Utilities & Early Self-Hosted Sync Backends:**
  - `app/src/main/java/com/example/gstbilling/utils/CloudSyncManager.kt`
  - `app/src/main/java/com/example/gstbilling/utils/InvoicePdfGenerator.kt`
  - `app/src/main/java/com/example/gstbilling/utils/ReportExporter.kt`
  - `app/src/main/java/com/example/gstbilling/utils/UpiQrGenerator.kt`
  - `app/src/main/java/com/example/gstbilling/utils/LogoUtils.kt`
  - `app/src/main/java/com/example/gstbilling/utils/PasswordUtils.kt`
  - `cloud-hosting/HOSTING_SETUP.md`
  - `cloud-hosting/node/` (`server.js`, `package.json`)
  - `cloud-hosting/php/` (`sync.php`, `config.sample.php`, `.htaccess`)
