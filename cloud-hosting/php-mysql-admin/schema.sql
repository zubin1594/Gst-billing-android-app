-- Commercial Multi-Tenant GST Billing SaaS Schema (MySQL 5.7+ / MySQL 8.0+ / MariaDB 10.3+)
-- Import this file via phpMyAdmin, OR let db.php create all tables automatically on first visit.

CREATE TABLE IF NOT EXISTS system_settings (
  setting_key VARCHAR(120) NOT NULL PRIMARY KEY,
  setting_value TEXT NOT NULL,
  updated_at BIGINT NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS rate_limits (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  bucket_key VARCHAR(160) NOT NULL,
  attempted_at BIGINT NOT NULL,
  INDEX idx_rate_bucket_time (bucket_key, attempted_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS companies (
  id VARCHAR(64) NOT NULL PRIMARY KEY,
  company_code VARCHAR(64) NOT NULL UNIQUE,
  company_name VARCHAR(191) NOT NULL,
  gstin VARCHAR(32) NOT NULL DEFAULT '',
  owner_name VARCHAR(191) NOT NULL DEFAULT '',
  owner_phone VARCHAR(40) NOT NULL DEFAULT '',
  owner_email VARCHAR(191) NOT NULL DEFAULT '',
  plan_name VARCHAR(32) NOT NULL DEFAULT 'PRO',
  license_status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
  license_expires_at BIGINT NOT NULL DEFAULT 0,
  max_users INT NOT NULL DEFAULT 10,
  sync_revision BIGINT NOT NULL DEFAULT 1,
  last_synced_at BIGINT NOT NULL DEFAULT 0,
  created_at BIGINT NOT NULL DEFAULT 0,
  updated_at BIGINT NOT NULL DEFAULT 0,
  INDEX idx_companies_status (license_status),
  INDEX idx_companies_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS company_users (
  id VARCHAR(80) NOT NULL PRIMARY KEY,
  company_id VARCHAR(64) NOT NULL,
  username VARCHAR(120) NOT NULL,
  display_name VARCHAR(191) NOT NULL,
  role VARCHAR(20) NOT NULL DEFAULT 'USER',
  password_hash TEXT NOT NULL,
  password_salt VARCHAR(191) NOT NULL,
  aadhar_number VARCHAR(64) NOT NULL DEFAULT '',
  permissions_json LONGTEXT NOT NULL,
  commission_slabs_json LONGTEXT NOT NULL,
  commission_mode VARCHAR(32) NOT NULL DEFAULT 'flat_slab',
  active TINYINT(1) NOT NULL DEFAULT 1,
  created_at BIGINT NOT NULL DEFAULT 0,
  updated_at BIGINT NOT NULL DEFAULT 0,
  deleted_at BIGINT NOT NULL DEFAULT 0,
  UNIQUE KEY uq_company_username (company_id, username),
  INDEX idx_users_company (company_id, deleted_at),
  CONSTRAINT fk_users_company FOREIGN KEY (company_id) REFERENCES companies(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS company_invoices (
  id VARCHAR(120) NOT NULL PRIMARY KEY,
  company_id VARCHAR(64) NOT NULL,
  invoice_number VARCHAR(120) NOT NULL DEFAULT '',
  invoice_type VARCHAR(40) NOT NULL DEFAULT 'tax-invoice',
  invoice_date VARCHAR(32) NOT NULL DEFAULT '',
  client_name VARCHAR(191) NOT NULL DEFAULT '',
  grand_total DOUBLE NOT NULL DEFAULT 0,
  tax_total DOUBLE NOT NULL DEFAULT 0,
  paid_amount DOUBLE NOT NULL DEFAULT 0,
  status VARCHAR(32) NOT NULL DEFAULT 'unpaid',
  created_by_user_id VARCHAR(80) NOT NULL DEFAULT '',
  created_by_user_name VARCHAR(191) NOT NULL DEFAULT '',
  trashed_at BIGINT NOT NULL DEFAULT 0,
  payload_json LONGTEXT NOT NULL,
  updated_at BIGINT NOT NULL DEFAULT 0,
  deleted_at BIGINT NOT NULL DEFAULT 0,
  INDEX idx_invoices_company (company_id, deleted_at, trashed_at),
  INDEX idx_invoices_date (company_id, invoice_date),
  CONSTRAINT fk_invoices_company FOREIGN KEY (company_id) REFERENCES companies(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS company_records (
  company_id VARCHAR(64) NOT NULL,
  entity_type VARCHAR(32) NOT NULL,
  record_id VARCHAR(120) NOT NULL,
  payload_json LONGTEXT NOT NULL,
  updated_at BIGINT NOT NULL DEFAULT 0,
  deleted_at BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (company_id, entity_type, record_id),
  INDEX idx_records_company_type (company_id, entity_type, deleted_at),
  CONSTRAINT fk_records_company FOREIGN KEY (company_id) REFERENCES companies(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS company_meta (
  company_id VARCHAR(64) NOT NULL PRIMARY KEY,
  number_settings_json LONGTEXT NOT NULL,
  stock_alert_settings_json LONGTEXT NOT NULL,
  deleted_ids_json LONGTEXT NOT NULL,
  last_modified_by VARCHAR(120) NOT NULL DEFAULT '',
  updated_at BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT fk_meta_company FOREIGN KEY (company_id) REFERENCES companies(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS audit_logs (
  id VARCHAR(64) NOT NULL PRIMARY KEY,
  company_id VARCHAR(64) NOT NULL DEFAULT '',
  actor VARCHAR(120) NOT NULL DEFAULT 'system',
  action VARCHAR(64) NOT NULL,
  details TEXT NOT NULL,
  created_at BIGINT NOT NULL DEFAULT 0,
  INDEX idx_audit_created (created_at),
  INDEX idx_audit_company (company_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
