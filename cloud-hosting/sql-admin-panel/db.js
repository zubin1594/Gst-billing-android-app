/**
 * Multi-Tenant SQL Storage Engine for GST Billing Commercial SaaS Admin Panel.
 *
 * Automatically selects:
 * - PostgreSQL (via `pg` pool) when DATABASE_URL is configured (commercial Play Store production scale)
 * - Built-in Node.js SQLite (`node:sqlite`) when DATABASE_URL is empty (zero-config local/single-server mode)
 *
 * Every query is strictly parameterized and tenant-isolated by `company_id`.
 */

const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

const PBKDF2_ITERATIONS = 100000;
const PBKDF2_KEYLEN = 32;
const PBKDF2_DIGEST = 'sha256';

function hashPasswordPbkdf2(plainPassword) {
  const salt = crypto.randomBytes(16);
  const derived = crypto.pbkdf2Sync(
    String(plainPassword),
    salt,
    PBKDF2_ITERATIONS,
    PBKDF2_KEYLEN,
    PBKDF2_DIGEST
  );
  return {
    hashBase64: derived.toString('base64'),
    saltBase64: salt.toString('base64')
  };
}

function verifyPasswordPbkdf2(plainPassword, expectedHashBase64, saltBase64) {
  if (!expectedHashBase64 || !saltBase64) return false;
  try {
    const salt = Buffer.from(String(saltBase64), 'base64');
    const expected = Buffer.from(String(expectedHashBase64), 'base64');
    const actual = crypto.pbkdf2Sync(
      String(plainPassword),
      salt,
      PBKDF2_ITERATIONS,
      PBKDF2_KEYLEN,
      PBKDF2_DIGEST
    );
    if (actual.length !== expected.length) return false;
    return crypto.timingSafeEqual(actual, expected);
  } catch {
    return false;
  }
}

function defaultPermissionsForRole(role) {
  const r = String(role || 'USER').toUpperCase();
  if (r === 'ADMIN') {
    return {
      canCreateBills: true,
      canEditBills: true,
      canDeleteBills: true,
      canViewExportInvoices: true,
      canManageClientsProducts: true,
      canManagePurchasesExpenses: true,
      canViewCashAndBank: true,
      canViewProfitAndLoss: true,
      canViewGstAndReports: true,
      canManageSettings: true
    };
  }
  if (r === 'MANAGER') {
    return {
      canCreateBills: true,
      canEditBills: true,
      canDeleteBills: true,
      canViewExportInvoices: true,
      canManageClientsProducts: true,
      canManagePurchasesExpenses: true,
      canViewCashAndBank: true,
      canViewProfitAndLoss: false,
      canViewGstAndReports: true,
      canManageSettings: false
    };
  }
  return {
    canCreateBills: true,
    canEditBills: true,
    canDeleteBills: false,
    canViewExportInvoices: true,
    canManageClientsProducts: true,
    canManagePurchasesExpenses: true,
    canViewCashAndBank: false,
    canViewProfitAndLoss: false,
    canViewGstAndReports: true,
    canManageSettings: false
  };
}

function safeJsonParse(str, fallback) {
  if (!str) return fallback;
  try {
    return JSON.parse(str);
  } catch {
    return fallback;
  }
}

function normalizeCompanyCode(code) {
  return String(code || '').trim().toLowerCase();
}

function toPgSql(sql) {
  let idx = 0;
  return sql.replace(/\?/g, () => `$${++idx}`);
}

class SqlDatabase {
  constructor() {
    this.driver = null; // 'postgres' | 'sqlite'
    this.pgPool = null;
    this.sqlite = null;
  }

  async init() {
    const dbUrl = String(process.env.DATABASE_URL || '').trim();
    if (dbUrl) {
      const { Pool } = require('pg');
      const useSsl = String(process.env.DATABASE_SSL || 'true').toLowerCase() !== 'false';
      this.pgPool = new Pool({
        connectionString: dbUrl,
        ssl: useSsl ? { rejectUnauthorized: false } : false,
        max: 20
      });
      this.driver = 'postgres';
      // Verify connectivity
      await this.pgPool.query('SELECT 1');
    } else {
      const { DatabaseSync } = require('node:sqlite');
      const dataDir = path.resolve(process.env.DATA_DIR || path.join(__dirname, 'data'));
      fs.mkdirSync(dataDir, { recursive: true });
      const dbFile = path.join(dataDir, 'gst_saas.sqlite');
      this.sqlite = new DatabaseSync(dbFile);
      this.sqlite.exec('PRAGMA journal_mode = WAL; PRAGMA foreign_keys = ON;');
      this.driver = 'sqlite';
    }

    const schemaSql = fs.readFileSync(path.join(__dirname, 'schema.sql'), 'utf8');
    await this.execSchema(schemaSql);
    return this.driver;
  }

  async execSchema(schemaSql) {
    if (this.driver === 'postgres') {
      await this.pgPool.query(schemaSql);
    } else {
      this.sqlite.exec(schemaSql);
    }
  }

  async queryAll(sql, params = []) {
    if (this.driver === 'postgres') {
      const res = await this.pgPool.query(toPgSql(sql), params);
      return res.rows;
    }
    const stmt = this.sqlite.prepare(sql);
    return stmt.all(...params);
  }

  async queryOne(sql, params = []) {
    const rows = await this.queryAll(sql, params);
    return rows[0] || null;
  }

  async execute(sql, params = []) {
    if (this.driver === 'postgres') {
      const res = await this.pgPool.query(toPgSql(sql), params);
      return res.rowCount || 0;
    }
    const stmt = this.sqlite.prepare(sql);
    const info = stmt.run(...params);
    return Number(info.changes || 0);
  }

  // ---- System Settings (Super Admin Claim) ----
  async getSystemSetting(key) {
    const row = await this.queryOne('SELECT value FROM system_settings WHERE key = ?', [key]);
    return row ? row.value : null;
  }

  async setSystemSetting(key, value) {
    const now = Date.now();
    await this.execute(
      `INSERT INTO system_settings (key, value, updated_at)
       VALUES (?, ?, ?)
       ON CONFLICT (key) DO UPDATE SET value = excluded.value, updated_at = excluded.updated_at`,
      [key, String(value), now]
    );
  }

  // ---- Audit Logs ----
  async addAuditLog(companyId, actor, action, details = '') {
    const id = `aud_${crypto.randomBytes(8).toString('hex')}`;
    await this.execute(
      `INSERT INTO audit_logs (id, company_id, actor, action, details, created_at)
       VALUES (?, ?, ?, ?, ?, ?)`,
      [id, String(companyId || ''), String(actor || 'system'), String(action), String(details || ''), Date.now()]
    );
  }

  async listRecentAuditLogs(limit = 30) {
    return this.queryAll(
      `SELECT a.id, a.company_id, a.actor, a.action, a.details, a.created_at, c.company_code, c.company_name
       FROM audit_logs a
       LEFT JOIN companies c ON c.id = a.company_id
       ORDER BY a.created_at DESC
       LIMIT ?`,
      [Number(limit)]
    );
  }

  // ---- Companies (Multi-Tenant Registry) ----
  async getCompanyById(id) {
    return this.queryOne('SELECT * FROM companies WHERE id = ?', [id]);
  }

  async getCompanyByCode(companyCode) {
    const normalized = normalizeCompanyCode(companyCode);
    if (!normalized) return null;
    return this.queryOne('SELECT * FROM companies WHERE company_code = ?', [normalized]);
  }

  async listCompanies() {
    const rows = await this.queryAll(
      `SELECT c.*,
        (SELECT COUNT(*) FROM company_users u WHERE u.company_id = c.id AND u.deleted_at = 0) AS user_count,
        (SELECT COUNT(*) FROM company_invoices i WHERE i.company_id = c.id AND i.deleted_at = 0 AND i.trashed_at = 0) AS bill_count,
        (SELECT COALESCE(SUM(i.grand_total), 0) FROM company_invoices i WHERE i.company_id = c.id AND i.deleted_at = 0 AND i.trashed_at = 0 AND i.status != 'cancelled') AS total_billed
       FROM companies c
       ORDER BY c.created_at DESC`
    );
    return rows.map((r) => ({
      ...r,
      license_expires_at: Number(r.license_expires_at || 0),
      max_users: Number(r.max_users || 10),
      sync_revision: Number(r.sync_revision || 0),
      last_synced_at: Number(r.last_synced_at || 0),
      created_at: Number(r.created_at || 0),
      updated_at: Number(r.updated_at || 0),
      user_count: Number(r.user_count || 0),
      bill_count: Number(r.bill_count || 0),
      total_billed: Number(r.total_billed || 0)
    }));
  }

  async createCompany({
    companyCode,
    companyName,
    gstin = '',
    ownerName = '',
    ownerPhone = '',
    ownerEmail = '',
    planName = 'PRO',
    licenseStatus = 'ACTIVE',
    licenseExpiresAt = 0,
    maxUsers = 10
  }) {
    const code = normalizeCompanyCode(companyCode);
    const id = `cmp_${crypto.randomBytes(6).toString('hex')}`;
    const now = Date.now();
    await this.execute(
      `INSERT INTO companies (
        id, company_code, company_name, gstin, owner_name, owner_phone, owner_email,
        plan_name, license_status, license_expires_at, max_users, sync_revision, last_synced_at, created_at, updated_at
      ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?, ?, ?)`,
      [
        id,
        code,
        String(companyName).trim(),
        String(gstin || '').trim().toUpperCase(),
        String(ownerName || '').trim(),
        String(ownerPhone || '').trim(),
        String(ownerEmail || '').trim(),
        String(planName || 'PRO').toUpperCase(),
        String(licenseStatus || 'ACTIVE').toUpperCase(),
        Number(licenseExpiresAt || 0),
        Math.max(1, Number(maxUsers || 10)),
        now,
        now,
        now
      ]
    );

    // Seed initial BusinessProfile record so mobile app immediately displays the company name & GSTIN
    const defaultProfile = {
      id: `bp_${id}`,
      businessName: String(companyName).trim(),
      gstin: String(gstin || '').trim().toUpperCase(),
      phone: String(ownerPhone || '').trim(),
      email: String(ownerEmail || '').trim(),
      isActive: true
    };
    await this.execute(
      `INSERT INTO company_records (company_id, entity_type, record_id, payload_json, updated_at, deleted_at)
       VALUES (?, 'profile', ?, ?, ?, 0)
       ON CONFLICT (company_id, entity_type, record_id) DO UPDATE SET payload_json = excluded.payload_json, updated_at = excluded.updated_at, deleted_at = 0`,
      [id, defaultProfile.id, JSON.stringify(defaultProfile), now]
    );
    await this.execute(
      `INSERT INTO company_meta (company_id, number_settings_json, stock_alert_settings_json, deleted_ids_json, last_modified_by, updated_at)
       VALUES (?, '{}', '{}', '{}', 'super-admin', ?)
       ON CONFLICT (company_id) DO NOTHING`,
      [id, now]
    );

    return this.getCompanyById(id);
  }

  async updateCompany(id, updates) {
    const existing = await this.getCompanyById(id);
    if (!existing) return null;
    const now = Date.now();
    await this.execute(
      `UPDATE companies SET
        company_name = ?,
        gstin = ?,
        owner_name = ?,
        owner_phone = ?,
        owner_email = ?,
        plan_name = ?,
        license_status = ?,
        license_expires_at = ?,
        max_users = ?,
        updated_at = ?
       WHERE id = ?`,
      [
        updates.companyName !== undefined ? String(updates.companyName).trim() : existing.company_name,
        updates.gstin !== undefined ? String(updates.gstin).trim().toUpperCase() : existing.gstin,
        updates.ownerName !== undefined ? String(updates.ownerName).trim() : existing.owner_name,
        updates.ownerPhone !== undefined ? String(updates.ownerPhone).trim() : existing.owner_phone,
        updates.ownerEmail !== undefined ? String(updates.ownerEmail).trim() : existing.owner_email,
        updates.planName !== undefined ? String(updates.planName).toUpperCase() : existing.plan_name,
        updates.licenseStatus !== undefined ? String(updates.licenseStatus).toUpperCase() : existing.license_status,
        updates.licenseExpiresAt !== undefined ? Number(updates.licenseExpiresAt || 0) : Number(existing.license_expires_at || 0),
        updates.maxUsers !== undefined ? Math.max(1, Number(updates.maxUsers || 10)) : Number(existing.max_users || 10),
        now,
        id
      ]
    );
    return this.getCompanyById(id);
  }

  async deleteCompany(id) {
    await this.execute('DELETE FROM company_invoices WHERE company_id = ?', [id]);
    await this.execute('DELETE FROM company_records WHERE company_id = ?', [id]);
    await this.execute('DELETE FROM company_users WHERE company_id = ?', [id]);
    await this.execute('DELETE FROM company_meta WHERE company_id = ?', [id]);
    return this.execute('DELETE FROM companies WHERE id = ?', [id]);
  }

  checkCompanyLicense(company) {
    if (!company) return 'Company code not found. Contact your administrator.';
    const status = String(company.license_status || 'ACTIVE').toUpperCase();
    if (status === 'SUSPENDED') {
      return `License for "${company.company_name}" is suspended. Contact support to reactivate.`;
    }
    if (status === 'EXPIRED') {
      return `License for "${company.company_name}" has expired. Please renew to continue syncing.`;
    }
    const exp = Number(company.license_expires_at || 0);
    if (exp > 0 && Date.now() > exp) {
      return `License for "${company.company_name}" expired on ${new Date(exp).toISOString().slice(0, 10)}. Please renew.`;
    }
    return null;
  }

  // ---- Company Users (Synced bi-directionally with Android AppUser) ----
  rowToAppUser(row, includeSecrets = true) {
    return {
      id: row.id,
      displayName: row.display_name,
      username: row.username,
      aadharNumber: row.aadhar_number || '',
      passwordHash: includeSecrets ? (row.password_hash || '') : '',
      passwordSalt: includeSecrets ? (row.password_salt || '') : '',
      role: String(row.role || 'USER').toUpperCase(),
      permissions: safeJsonParse(row.permissions_json, defaultPermissionsForRole(row.role)),
      commissionSlabs: safeJsonParse(row.commission_slabs_json, []),
      commissionMode: row.commission_mode || 'flat_slab',
      active: Number(row.active) !== 0 && row.active !== false,
      createdAt: Number(row.created_at || 0),
      updatedAt: Number(row.updated_at || 0)
    };
  }

  async listCompanyUsers(companyId, includeDeleted = false) {
    const sql = includeDeleted
      ? 'SELECT * FROM company_users WHERE company_id = ? ORDER BY created_at ASC'
      : 'SELECT * FROM company_users WHERE company_id = ? AND deleted_at = 0 ORDER BY CASE WHEN role = \'ADMIN\' THEN 0 WHEN role = \'MANAGER\' THEN 1 ELSE 2 END, display_name ASC';
    return this.queryAll(sql, [companyId]);
  }

  async findUserByUsername(companyId, username) {
    const clean = String(username || '').trim().toLowerCase();
    return this.queryOne(
      'SELECT * FROM company_users WHERE company_id = ? AND username = ? AND deleted_at = 0',
      [companyId, clean]
    );
  }

  async findUserById(companyId, userId) {
    return this.queryOne(
      'SELECT * FROM company_users WHERE company_id = ? AND id = ? AND deleted_at = 0',
      [companyId, userId]
    );
  }

  async createOrUpdateCompanyUser(companyId, {
    id = '',
    displayName,
    username,
    password = '',
    role = 'USER',
    aadharNumber = '',
    permissions = null,
    active = true
  }) {
    const company = await this.getCompanyById(companyId);
    if (!company) throw new Error('Company not found');

    const cleanUsername = String(username || '').trim().toLowerCase().replace(/\s+/g, '');
    if (cleanUsername.length < 3) throw new Error('Username must be at least 3 characters');

    const cleanRole = ['ADMIN', 'MANAGER', 'USER'].includes(String(role).toUpperCase())
      ? String(role).toUpperCase()
      : 'USER';

    const existingList = await this.listCompanyUsers(companyId, false);
    const userId = id && String(id).trim() ? String(id).trim() : `usr_${crypto.randomBytes(5).toString('hex')}`;
    const existing = existingList.find((u) => u.id === userId);

    if (!existing && existingList.length >= Number(company.max_users || 10)) {
      throw new Error(`User limit reached (${company.max_users} max users on ${company.plan_name} plan). Increase max users in Company settings.`);
    }

    const dup = existingList.find((u) => u.id !== userId && u.username.toLowerCase() === cleanUsername);
    if (dup) throw new Error(`Username "${cleanUsername}" already exists in this company`);

    let hash = existing ? existing.password_hash : '';
    let salt = existing ? existing.password_salt : '';
    if (password && String(password).trim().length > 0) {
      if (String(password).length < 4) throw new Error('Password must be at least 4 characters');
      const hashed = hashPasswordPbkdf2(password);
      hash = hashed.hashBase64;
      salt = hashed.saltBase64;
    } else if (!existing) {
      throw new Error('Password (min 4 characters) is required for a new user');
    }

    const now = Date.now();
    const finalPerms = permissions || (existing && existing.role === cleanRole
      ? safeJsonParse(existing.permissions_json, defaultPermissionsForRole(cleanRole))
      : defaultPermissionsForRole(cleanRole));

    await this.execute(
      `INSERT INTO company_users (
        id, company_id, username, display_name, role, password_hash, password_salt,
        aadhar_number, permissions_json, commission_slabs_json, commission_mode, active, created_at, updated_at, deleted_at
      ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)
      ON CONFLICT (id) DO UPDATE SET
        username = excluded.username,
        display_name = excluded.display_name,
        role = excluded.role,
        password_hash = excluded.password_hash,
        password_salt = excluded.password_salt,
        aadhar_number = excluded.aadhar_number,
        permissions_json = excluded.permissions_json,
        active = excluded.active,
        updated_at = excluded.updated_at,
        deleted_at = 0`,
      [
        userId,
        companyId,
        cleanUsername,
        String(displayName || cleanUsername).trim(),
        cleanRole,
        hash,
        salt,
        String(aadharNumber || '').trim(),
        JSON.stringify(finalPerms),
        existing ? existing.commission_slabs_json : '[]',
        existing ? existing.commission_mode : 'flat_slab',
        active ? 1 : 0,
        existing ? Number(existing.created_at) : now,
        now
      ]
    );

    // Clear any deletion tombstone for this user & bump company revision so mobile phones pull immediately
    await this.clearMetaTombstone(companyId, `user:${userId}`);
    await this.bumpCompanyRevision(companyId);

    return this.findUserById(companyId, userId);
  }

  async deleteCompanyUser(companyId, userId) {
    const now = Date.now();
    await this.execute(
      'UPDATE company_users SET deleted_at = ?, active = 0, updated_at = ? WHERE company_id = ? AND id = ?',
      [now, now, companyId, userId]
    );
    await this.recordMetaTombstone(companyId, `user:${userId}`, now);
    await this.bumpCompanyRevision(companyId);
  }

  async bumpCompanyRevision(companyId) {
    const now = Date.now();
    await this.execute(
      'UPDATE companies SET sync_revision = sync_revision + 1, updated_at = ? WHERE id = ?',
      [now, companyId]
    );
  }

  async recordMetaTombstone(companyId, key, ts) {
    const row = await this.queryOne('SELECT deleted_ids_json FROM company_meta WHERE company_id = ?', [companyId]);
    const map = safeJsonParse(row?.deleted_ids_json, {});
    map[key] = ts;
    const now = Date.now();
    await this.execute(
      `INSERT INTO company_meta (company_id, number_settings_json, stock_alert_settings_json, deleted_ids_json, last_modified_by, updated_at)
       VALUES (?, '{}', '{}', ?, 'admin-panel', ?)
       ON CONFLICT (company_id) DO UPDATE SET deleted_ids_json = excluded.deleted_ids_json, updated_at = excluded.updated_at`,
      [companyId, JSON.stringify(map), now]
    );
  }

  async clearMetaTombstone(companyId, key) {
    const row = await this.queryOne('SELECT deleted_ids_json FROM company_meta WHERE company_id = ?', [companyId]);
    if (!row) return;
    const map = safeJsonParse(row.deleted_ids_json, {});
    if (Object.prototype.hasOwnProperty.call(map, key)) {
      delete map[key];
      await this.execute(
        'UPDATE company_meta SET deleted_ids_json = ?, updated_at = ? WHERE company_id = ?',
        [JSON.stringify(map), Date.now(), companyId]
      );
    }
  }

  // ---- Assemble Live Sync BackupBundle Directly from SQL Tables ----
  async buildCompanyBundle(companyId, callerRole = 'ADMIN', callerUserId = '') {
    const company = await this.getCompanyById(companyId);
    if (!company) return null;

    const [userRows, invoiceRows, recordRows, metaRow] = await Promise.all([
      this.listCompanyUsers(companyId, false),
      this.queryAll('SELECT payload_json FROM company_invoices WHERE company_id = ? AND deleted_at = 0', [companyId]),
      this.queryAll('SELECT entity_type, payload_json FROM company_records WHERE company_id = ? AND deleted_at = 0', [companyId]),
      this.queryOne('SELECT * FROM company_meta WHERE company_id = ?', [companyId])
    ]);

    const byType = {
      profile: [],
      client: [],
      product: [],
      raw_material: [],
      purchase: [],
      expense: [],
      receipt: [],
      cash: [],
      recurring: []
    };
    for (const r of recordRows) {
      if (byType[r.entity_type]) {
        const parsed = safeJsonParse(r.payload_json, null);
        if (parsed) byType[r.entity_type].push(parsed);
      }
    }

    const bills = invoiceRows
      .map((r) => safeJsonParse(r.payload_json, null))
      .filter(Boolean);

    const isAdmin = String(callerRole).toUpperCase() === 'ADMIN';
    const users = userRows.map((u) => this.rowToAppUser(u, isAdmin || u.id === callerUserId));

    const numberSettings = safeJsonParse(metaRow?.number_settings_json, {
      format: 'branded',
      brandPrefix: '',
      nonGstPrefix: 'NGST',
      separator: '/',
      showFinYear: true,
      startNumber: 1,
      padDigits: 4
    });
    const stockAlertSettings = safeJsonParse(metaRow?.stock_alert_settings_json, {
      enabled: true,
      threshold: 5
    });
    const deletedIds = safeJsonParse(metaRow?.deleted_ids_json, {});

    return {
      version: '2.0.0-crm-android',
      revision: Number(company.sync_revision || 1),
      exportedAt: Number(company.last_synced_at || company.updated_at || Date.now()),
      lastModifiedBy: metaRow?.last_modified_by || '',
      profiles: byType.profile,
      bills,
      clients: byType.client,
      products: byType.product,
      purchases: byType.purchase,
      expenses: byType.expense,
      receipts: byType.receipt,
      cashEntries: byType.cash,
      recurring: byType.recurring,
      users,
      rawMaterials: byType.raw_material,
      deletedIds,
      numberSettings,
      stockAlertSettings
    };
  }

  // ---- Save & Merge Incoming Mobile Sync Bundle into SQL Tables ----
  async mergeAndSaveCompanyBundle(companyId, payload, callerRole = 'USER', callerUsername = '') {
    const company = await this.getCompanyById(companyId);
    if (!company) throw new Error('Company not found');

    const now = Date.now();
    const isAdmin = String(callerRole).toUpperCase() === 'ADMIN';

    // Load existing tombstones
    const metaRow = await this.queryOne('SELECT * FROM company_meta WHERE company_id = ?', [companyId]);
    const existingDeleted = safeJsonParse(metaRow?.deleted_ids_json, {});
    const mergedDeleted = { ...existingDeleted };

    if (payload.deletedIds && typeof payload.deletedIds === 'object') {
      for (const [k, ts] of Object.entries(payload.deletedIds)) {
        // Non-Admins cannot inject user:* deletions
        if (!isAdmin && String(k).startsWith('user:')) continue;
        const numTs = Number(ts || 0);
        if (numTs > Number(mergedDeleted[k] || 0)) {
          mergedDeleted[k] = numTs;
        }
      }
    }

    const isDeleted = (prefix, id, itemTs = 0) => {
      const delTs = Number(mergedDeleted[`${prefix}:${id}`] || 0);
      if (!delTs) return false;
      return itemTs <= 0 || delTs >= itemTs;
    };

    // Apply deletions to SQL tables
    for (const [k, ts] of Object.entries(mergedDeleted)) {
      const sep = k.indexOf(':');
      if (sep <= 0) continue;
      const prefix = k.slice(0, sep);
      const recId = k.slice(sep + 1);
      if (prefix === 'bill') {
        await this.execute(
          'UPDATE company_invoices SET deleted_at = ?, updated_at = ? WHERE company_id = ? AND id = ? AND updated_at <= ?',
          [Number(ts), now, companyId, recId, Number(ts)]
        );
      } else if (prefix === 'user' && isAdmin) {
        await this.execute(
          'UPDATE company_users SET deleted_at = ?, active = 0, updated_at = ? WHERE company_id = ? AND id = ? AND updated_at <= ?',
          [Number(ts), now, companyId, recId, Number(ts)]
        );
      } else if (['profile', 'client', 'product', 'raw_material', 'purchase', 'expense', 'receipt', 'cash', 'recurring'].includes(prefix)) {
        await this.execute(
          'UPDATE company_records SET deleted_at = ?, updated_at = ? WHERE company_id = ? AND entity_type = ? AND record_id = ? AND updated_at <= ?',
          [Number(ts), now, companyId, prefix, recId, Number(ts)]
        );
      }
    }

    // Upsert Invoices (from Admin, Manager, or Staff — all bills sync company-wide!)
    if (Array.isArray(payload.bills)) {
      for (const bill of payload.bills) {
        if (!bill || !bill.id) continue;
        const updatedAt = Number(bill.updatedAt || bill.createdAt || now);
        if (isDeleted('bill', bill.id, updatedAt)) continue;
        const grandTotal = Number(bill.totals?.grandTotal || 0);
        const taxTotal = Number(bill.totals?.totalTax || 0);
        const paidAmount = Number(bill.paidAmount || 0);
        const trashedAt = Number(bill.trashedAt || 0);

        await this.execute(
          `INSERT INTO company_invoices (
            id, company_id, invoice_number, invoice_type, invoice_date, client_name,
            grand_total, tax_total, paid_amount, status, created_by_user_id, created_by_user_name,
            trashed_at, payload_json, updated_at, deleted_at
          ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)
          ON CONFLICT (id) DO UPDATE SET
            invoice_number = CASE WHEN excluded.updated_at >= company_invoices.updated_at THEN excluded.invoice_number ELSE company_invoices.invoice_number END,
            invoice_type = CASE WHEN excluded.updated_at >= company_invoices.updated_at THEN excluded.invoice_type ELSE company_invoices.invoice_type END,
            invoice_date = CASE WHEN excluded.updated_at >= company_invoices.updated_at THEN excluded.invoice_date ELSE company_invoices.invoice_date END,
            client_name = CASE WHEN excluded.updated_at >= company_invoices.updated_at THEN excluded.client_name ELSE company_invoices.client_name END,
            grand_total = CASE WHEN excluded.updated_at >= company_invoices.updated_at THEN excluded.grand_total ELSE company_invoices.grand_total END,
            tax_total = CASE WHEN excluded.updated_at >= company_invoices.updated_at THEN excluded.tax_total ELSE company_invoices.tax_total END,
            paid_amount = CASE WHEN excluded.updated_at >= company_invoices.updated_at THEN excluded.paid_amount ELSE company_invoices.paid_amount END,
            status = CASE WHEN excluded.updated_at >= company_invoices.updated_at THEN excluded.status ELSE company_invoices.status END,
            trashed_at = CASE WHEN excluded.updated_at >= company_invoices.updated_at THEN excluded.trashed_at ELSE company_invoices.trashed_at END,
            payload_json = CASE WHEN excluded.updated_at >= company_invoices.updated_at THEN excluded.payload_json ELSE company_invoices.payload_json END,
            updated_at = CASE WHEN excluded.updated_at >= company_invoices.updated_at THEN excluded.updated_at ELSE company_invoices.updated_at END,
            deleted_at = 0
          WHERE company_invoices.company_id = excluded.company_id`,
          [
            String(bill.id),
            companyId,
            String(bill.invoiceNumber || ''),
            String(bill.invoiceType || 'tax-invoice'),
            String(bill.invoiceDate || ''),
            String(bill.clientName || ''),
            grandTotal,
            taxTotal,
            paidAmount,
            String(bill.status || 'unpaid'),
            String(bill.createdByUserId || ''),
            String(bill.createdByUserName || ''),
            trashedAt,
            JSON.stringify(bill),
            updatedAt
          ]
        );
      }
    }

    // Helper for generic entity arrays stored in company_records
    const upsertRecordArray = async (entityType, list) => {
      if (!Array.isArray(list)) return;
      for (const item of list) {
        if (!item || !item.id) continue;
        const ts = Number(item.updatedAt || item.createdAt || now);
        if (isDeleted(entityType, item.id, ts)) continue;
        await this.execute(
          `INSERT INTO company_records (company_id, entity_type, record_id, payload_json, updated_at, deleted_at)
           VALUES (?, ?, ?, ?, ?, 0)
           ON CONFLICT (company_id, entity_type, record_id) DO UPDATE SET
             payload_json = excluded.payload_json,
             updated_at = excluded.updated_at,
             deleted_at = 0`,
          [companyId, entityType, String(item.id), JSON.stringify(item), ts]
        );
      }
    };

    await upsertRecordArray('profile', payload.profiles);
    await upsertRecordArray('client', payload.clients);
    await upsertRecordArray('product', payload.products);
    await upsertRecordArray('raw_material', payload.rawMaterials);
    await upsertRecordArray('purchase', payload.purchases);
    await upsertRecordArray('expense', payload.expenses);
    await upsertRecordArray('receipt', payload.receipts);
    await upsertRecordArray('cash', payload.cashEntries);
    await upsertRecordArray('recurring', payload.recurring);

    // Sync users ONLY when pushed by an ADMIN (prevents Staff/Manager privilege escalation)
    if (isAdmin && Array.isArray(payload.users)) {
      const currentUsers = await this.listCompanyUsers(companyId, false);
      let activeCount = currentUsers.length;
      const existingById = new Map(currentUsers.map((u) => [u.id, u]));

      for (const u of payload.users) {
        if (!u || !u.id || !u.username) continue;
        const ts = Number(u.updatedAt || u.createdAt || now);
        if (isDeleted('user', u.id, ts)) continue;
        const cleanUsername = String(u.username).trim().toLowerCase();
        const existing = existingById.get(u.id);
        // Respect company max_users license limit for newly created users from mobile
        if (!existing && activeCount >= Number(company.max_users || 10)) continue;
        // Skip overwriting newer SQL Web Admin Panel edits with older mobile copies
        if (existing && Number(existing.updated_at || 0) > ts) continue;

        const cleanRole = ['ADMIN', 'MANAGER', 'USER'].includes(String(u.role).toUpperCase())
          ? String(u.role).toUpperCase()
          : 'USER';

        await this.execute(
          `INSERT INTO company_users (
            id, company_id, username, display_name, role, password_hash, password_salt,
            aadhar_number, permissions_json, commission_slabs_json, commission_mode, active, created_at, updated_at, deleted_at
          ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)
          ON CONFLICT (id) DO UPDATE SET
            username = excluded.username,
            display_name = excluded.display_name,
            role = excluded.role,
            password_hash = CASE WHEN excluded.password_hash != '' THEN excluded.password_hash ELSE company_users.password_hash END,
            password_salt = CASE WHEN excluded.password_salt != '' THEN excluded.password_salt ELSE company_users.password_salt END,
            aadhar_number = excluded.aadhar_number,
            permissions_json = excluded.permissions_json,
            commission_slabs_json = excluded.commission_slabs_json,
            commission_mode = excluded.commission_mode,
            active = excluded.active,
            updated_at = excluded.updated_at,
            deleted_at = 0
          WHERE company_users.company_id = excluded.company_id`,
          [
            String(u.id),
            companyId,
            cleanUsername,
            String(u.displayName || cleanUsername),
            cleanRole,
            String(u.passwordHash || ''),
            String(u.passwordSalt || ''),
            String(u.aadharNumber || ''),
            JSON.stringify(u.permissions || defaultPermissionsForRole(cleanRole)),
            JSON.stringify(Array.isArray(u.commissionSlabs) ? u.commissionSlabs : []),
            String(u.commissionMode || 'flat_slab'),
            u.active === false ? 0 : 1,
            Number(u.createdAt || now),
            ts
          ]
        );
        if (!existing) activeCount += 1;
      }
    }

    // Update meta & company sync revision
    const nextRev = Math.max(Number(company.sync_revision || 0) + 1, Number(payload.revision || 0), 1);
    await this.execute(
      `INSERT INTO company_meta (company_id, number_settings_json, stock_alert_settings_json, deleted_ids_json, last_modified_by, updated_at)
       VALUES (?, ?, ?, ?, ?, ?)
       ON CONFLICT (company_id) DO UPDATE SET
         number_settings_json = excluded.number_settings_json,
         stock_alert_settings_json = excluded.stock_alert_settings_json,
         deleted_ids_json = excluded.deleted_ids_json,
         last_modified_by = excluded.last_modified_by,
         updated_at = excluded.updated_at`,
      [
        companyId,
        JSON.stringify(payload.numberSettings || safeJsonParse(metaRow?.number_settings_json, {})),
        JSON.stringify(payload.stockAlertSettings || safeJsonParse(metaRow?.stock_alert_settings_json, {})),
        JSON.stringify(mergedDeleted),
        String(callerUsername || payload.lastModifiedBy || ''),
        now
      ]
    );
    await this.execute(
      'UPDATE companies SET sync_revision = ?, last_synced_at = ?, updated_at = ? WHERE id = ?',
      [nextRev, now, now, companyId]
    );

    return { revision: nextRev, updatedAt: now };
  }

  // ---- Commercial Analytics & Live Company Data for Web Admin Panel ----
  async getOverviewStats() {
    const [companies, users, invoices, recentLogs] = await Promise.all([
      this.queryOne(
        `SELECT COUNT(*) AS total,
                SUM(CASE WHEN license_status = 'ACTIVE' THEN 1 ELSE 0 END) AS active_count,
                SUM(CASE WHEN license_status != 'ACTIVE' THEN 1 ELSE 0 END) AS inactive_count
         FROM companies`
      ),
      this.queryOne('SELECT COUNT(*) AS total FROM company_users WHERE deleted_at = 0'),
      this.queryOne(
        `SELECT COUNT(*) AS total_bills,
                COALESCE(SUM(CASE WHEN status != 'cancelled' THEN grand_total ELSE 0 END), 0) AS total_revenue,
                COALESCE(SUM(CASE WHEN status != 'cancelled' THEN paid_amount ELSE 0 END), 0) AS total_paid
         FROM company_invoices WHERE deleted_at = 0 AND trashed_at = 0`
      ),
      this.listRecentAuditLogs(20)
    ]);

    return {
      driver: this.driver,
      totalCompanies: Number(companies?.total || 0),
      activeCompanies: Number(companies?.active_count || 0),
      inactiveCompanies: Number(companies?.inactive_count || 0),
      totalUsers: Number(users?.total || 0),
      totalBills: Number(invoices?.total_bills || 0),
      totalRevenue: Number(invoices?.total_revenue || 0),
      totalPaid: Number(invoices?.total_paid || 0),
      recentLogs
    };
  }

  async getCompanyBills(companyId, limit = 100) {
    const rows = await this.queryAll(
      `SELECT id, invoice_number, invoice_type, invoice_date, client_name,
              grand_total, tax_total, paid_amount, status, created_by_user_name, updated_at
       FROM company_invoices
       WHERE company_id = ? AND deleted_at = 0 AND trashed_at = 0
       ORDER BY invoice_date DESC, updated_at DESC
       LIMIT ?`,
      [companyId, Number(limit)]
    );
    return rows.map((r) => ({
      ...r,
      grand_total: Number(r.grand_total || 0),
      tax_total: Number(r.tax_total || 0),
      paid_amount: Number(r.paid_amount || 0),
      updated_at: Number(r.updated_at || 0)
    }));
  }

  async getCompanyStats(companyId) {
    const [inv, rec] = await Promise.all([
      this.queryOne(
        `SELECT COUNT(*) AS bill_count,
                COALESCE(SUM(CASE WHEN status != 'cancelled' THEN grand_total ELSE 0 END), 0) AS total_sales,
                COALESCE(SUM(CASE WHEN status != 'cancelled' THEN paid_amount ELSE 0 END), 0) AS total_paid,
                COALESCE(SUM(CASE WHEN status != 'cancelled' THEN tax_total ELSE 0 END), 0) AS total_tax
         FROM company_invoices WHERE company_id = ? AND deleted_at = 0 AND trashed_at = 0`,
        [companyId]
      ),
      this.queryAll(
        `SELECT entity_type, COUNT(*) AS cnt
         FROM company_records
         WHERE company_id = ? AND deleted_at = 0
         GROUP BY entity_type`,
        [companyId]
      )
    ]);
    const counts = {};
    for (const r of rec) counts[r.entity_type] = Number(r.cnt || 0);
    return {
      billCount: Number(inv?.bill_count || 0),
      totalSales: Number(inv?.total_sales || 0),
      totalPaid: Number(inv?.total_paid || 0),
      totalTax: Number(inv?.total_tax || 0),
      clientCount: counts.client || 0,
      productCount: counts.product || 0,
      purchaseCount: counts.purchase || 0,
      expenseCount: counts.expense || 0
    };
  }
}

module.exports = {
  SqlDatabase,
  hashPasswordPbkdf2,
  verifyPasswordPbkdf2,
  defaultPermissionsForRole,
  normalizeCompanyCode
};
