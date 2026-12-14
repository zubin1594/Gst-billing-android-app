-- Multi-Tenant Commercial SaaS SQL Schema for GST Billing CRM
-- Compatible with PostgreSQL 14+ and SQLite 3 (Node 22+ built-in node:sqlite)

CREATE TABLE IF NOT EXISTS system_settings (
    key TEXT PRIMARY KEY,
    value TEXT NOT NULL,
    updated_at BIGINT NOT NULL
);

CREATE TABLE IF NOT EXISTS companies (
    id TEXT PRIMARY KEY,
    company_code TEXT NOT NULL UNIQUE,
    company_name TEXT NOT NULL,
    gstin TEXT NOT NULL DEFAULT '',
    owner_name TEXT NOT NULL DEFAULT '',
    owner_phone TEXT NOT NULL DEFAULT '',
    owner_email TEXT NOT NULL DEFAULT '',
    plan_name TEXT NOT NULL DEFAULT 'PRO',
    license_status TEXT NOT NULL DEFAULT 'ACTIVE',
    license_expires_at BIGINT NOT NULL DEFAULT 0,
    max_users INTEGER NOT NULL DEFAULT 10,
    sync_revision BIGINT NOT NULL DEFAULT 0,
    last_synced_at BIGINT NOT NULL DEFAULT 0,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_companies_code ON companies(company_code);
CREATE INDEX IF NOT EXISTS idx_companies_status ON companies(license_status);

CREATE TABLE IF NOT EXISTS company_users (
    id TEXT PRIMARY KEY,
    company_id TEXT NOT NULL,
    username TEXT NOT NULL,
    display_name TEXT NOT NULL,
    role TEXT NOT NULL DEFAULT 'USER',
    password_hash TEXT NOT NULL DEFAULT '',
    password_salt TEXT NOT NULL DEFAULT '',
    aadhar_number TEXT NOT NULL DEFAULT '',
    permissions_json TEXT NOT NULL,
    commission_slabs_json TEXT NOT NULL DEFAULT '[]',
    commission_mode TEXT NOT NULL DEFAULT 'flat_slab',
    active INTEGER NOT NULL DEFAULT 1,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    deleted_at BIGINT NOT NULL DEFAULT 0,
    FOREIGN KEY (company_id) REFERENCES companies(id) ON DELETE CASCADE,
    UNIQUE (company_id, username)
);

CREATE INDEX IF NOT EXISTS idx_company_users_company ON company_users(company_id);

CREATE TABLE IF NOT EXISTS company_invoices (
    id TEXT PRIMARY KEY,
    company_id TEXT NOT NULL,
    invoice_number TEXT NOT NULL DEFAULT '',
    invoice_type TEXT NOT NULL DEFAULT 'tax-invoice',
    invoice_date TEXT NOT NULL DEFAULT '',
    client_name TEXT NOT NULL DEFAULT '',
    grand_total DOUBLE PRECISION NOT NULL DEFAULT 0,
    tax_total DOUBLE PRECISION NOT NULL DEFAULT 0,
    paid_amount DOUBLE PRECISION NOT NULL DEFAULT 0,
    status TEXT NOT NULL DEFAULT 'unpaid',
    created_by_user_id TEXT NOT NULL DEFAULT '',
    created_by_user_name TEXT NOT NULL DEFAULT '',
    trashed_at BIGINT NOT NULL DEFAULT 0,
    payload_json TEXT NOT NULL,
    updated_at BIGINT NOT NULL,
    deleted_at BIGINT NOT NULL DEFAULT 0,
    FOREIGN KEY (company_id) REFERENCES companies(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_company_invoices_company_date ON company_invoices(company_id, invoice_date);

CREATE TABLE IF NOT EXISTS company_records (
    company_id TEXT NOT NULL,
    entity_type TEXT NOT NULL,
    record_id TEXT NOT NULL,
    payload_json TEXT NOT NULL,
    updated_at BIGINT NOT NULL,
    deleted_at BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (company_id, entity_type, record_id),
    FOREIGN KEY (company_id) REFERENCES companies(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_company_records_lookup ON company_records(company_id, entity_type);

CREATE TABLE IF NOT EXISTS company_meta (
    company_id TEXT PRIMARY KEY,
    number_settings_json TEXT NOT NULL DEFAULT '{}',
    stock_alert_settings_json TEXT NOT NULL DEFAULT '{}',
    deleted_ids_json TEXT NOT NULL DEFAULT '{}',
    last_modified_by TEXT NOT NULL DEFAULT '',
    updated_at BIGINT NOT NULL,
    FOREIGN KEY (company_id) REFERENCES companies(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS audit_logs (
    id TEXT PRIMARY KEY,
    company_id TEXT NOT NULL DEFAULT '',
    actor TEXT NOT NULL,
    action TEXT NOT NULL,
    details TEXT NOT NULL DEFAULT '',
    created_at BIGINT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_audit_logs_created ON audit_logs(created_at);
