/**
 * Commercial Multi-Tenant SQL Admin Panel & Mobile Sync Server for GST Billing.
 *
 * - Serves the SaaS Web Admin Panel at GET /
 * - Provides Super Admin REST APIs at /api/admin/*
 * - Provides Mobile App Login & Real-Time Company Sync at /sync (and /login, /sync.php)
 * - Uses PostgreSQL when DATABASE_URL is set, or built-in Node.js SQLite otherwise.
 */

const http = require('http');
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const { URL } = require('url');
const {
  SqlDatabase,
  hashPasswordPbkdf2,
  verifyPasswordPbkdf2,
  normalizeCompanyCode
} = require('./db');

const PORT = Number(process.env.PORT || 8080);
const MAX_SYNC_PAYLOAD_BYTES = Number(process.env.MAX_PAYLOAD_BYTES || 10 * 1024 * 1024);
const MAX_ADMIN_PAYLOAD_BYTES = 1 * 1024 * 1024;
const COMPANY_CODE_REGEX = /^[a-zA-Z0-9_-]{3,40}$/;
const ALLOWED_ROLES = new Set(['ADMIN', 'MANAGER', 'USER']);
const ALLOWED_STATUSES = new Set(['ACTIVE', 'SUSPENDED', 'EXPIRED']);
const ALLOWED_PLANS = new Set(['TRIAL', 'STARTER', 'PRO', 'ENTERPRISE']);

const SUPER_ADMIN_TOKEN_TTL_MS = 12 * 60 * 60 * 1000; // 12 hours
const MOBILE_TOKEN_TTL_MS = 30 * 24 * 60 * 60 * 1000; // 30 days
const RATE_WINDOW_MS = 15 * 60 * 1000; // 15 minutes
const RATE_MAX_ATTEMPTS = 20;

const PUBLIC_INDEX_PATH = path.join(__dirname, 'public', 'index.html');

// ---- Rate Limiting (in-memory sliding window with cleanup) ----
const rateBuckets = new Map();

function checkRateLimit(bucketKey) {
  const now = Date.now();
  const cutoff = now - RATE_WINDOW_MS;
  let timestamps = rateBuckets.get(bucketKey);
  if (!timestamps) {
    timestamps = [];
    rateBuckets.set(bucketKey, timestamps);
  }
  while (timestamps.length > 0 && timestamps[0] < cutoff) {
    timestamps.shift();
  }
  if (timestamps.length >= RATE_MAX_ATTEMPTS) {
    return false;
  }
  timestamps.push(now);
  // Prevent unbounded growth
  if (rateBuckets.size > 5000) {
    for (const [k, list] of rateBuckets.entries()) {
      if (list.length === 0 || list[list.length - 1] < cutoff) {
        rateBuckets.delete(k);
      }
    }
  }
  return true;
}

function getClientIp(req) {
  const xff = req.headers['x-forwarded-for'];
  if (typeof xff === 'string' && xff.trim()) {
    return xff.split(',')[0].trim();
  }
  return req.socket?.remoteAddress || 'unknown';
}

// ---- Timing-Safe Secret & Token Helpers ----
function timingSafeEqualString(a, b) {
  const hashA = crypto.createHash('sha256').update(String(a)).digest();
  const hashB = crypto.createHash('sha256').update(String(b)).digest();
  return crypto.timingSafeEqual(hashA, hashB);
}

function base64UrlEncode(bufOrStr) {
  return Buffer.from(bufOrStr)
    .toString('base64')
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/g, '');
}

function base64UrlDecode(str) {
  const normalized = String(str).replace(/-/g, '+').replace(/_/g, '/');
  const pad = normalized.length % 4 === 0 ? '' : '='.repeat(4 - (normalized.length % 4));
  return Buffer.from(normalized + pad, 'base64');
}

function signToken(prefix, payloadObj, secret) {
  const encodedPayload = base64UrlEncode(JSON.stringify(payloadObj));
  const dataToSign = `${prefix}.${encodedPayload}`;
  const sig = crypto.createHmac('sha256', secret).update(dataToSign).digest();
  return `${dataToSign}.${base64UrlEncode(sig)}`;
}

function verifyToken(token, expectedPrefix, secret) {
  if (!token || typeof token !== 'string') return null;
  const parts = token.split('.');
  if (parts.length !== 3 || parts[0] !== expectedPrefix) return null;
  const dataToSign = `${parts[0]}.${parts[1]}`;
  const expectedSig = crypto.createHmac('sha256', secret).update(dataToSign).digest();
  let actualSig;
  try {
    actualSig = base64UrlDecode(parts[2]);
  } catch {
    return null;
  }
  if (actualSig.length !== expectedSig.length || !crypto.timingSafeEqual(actualSig, expectedSig)) {
    return null;
  }
  try {
    const payload = JSON.parse(base64UrlDecode(parts[1]).toString('utf8'));
    if (!payload || typeof payload !== 'object') return null;
    if (Number(payload.exp || 0) < Date.now()) return null;
    return payload;
  } catch {
    return null;
  }
}

// ---- HTTP Helpers ----
function applySecurityHeaders(req, res) {
  res.setHeader('X-Content-Type-Options', 'nosniff');
  res.setHeader('X-Frame-Options', 'DENY');
  res.setHeader('Referrer-Policy', 'no-referrer');
  const allowedOrigin = String(process.env.CORS_ORIGIN || '').trim();
  if (allowedOrigin && req.headers.origin === allowedOrigin) {
    res.setHeader('Access-Control-Allow-Origin', allowedOrigin);
    res.setHeader('Vary', 'Origin');
    res.setHeader('Access-Control-Allow-Headers', 'Authorization, Content-Type, X-Sync-Workspace');
    res.setHeader('Access-Control-Allow-Methods', 'GET, POST, PUT, DELETE, OPTIONS');
  }
}

function sendJson(req, res, statusCode, payload) {
  applySecurityHeaders(req, res);
  const body = JSON.stringify(payload);
  res.writeHead(statusCode, {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'no-store'
  });
  res.end(body);
}

function readJsonBody(req, maxBytes) {
  return new Promise((resolve, reject) => {
    let total = 0;
    const chunks = [];
    let aborted = false;

    req.on('data', (chunk) => {
      if (aborted) return;
      total += chunk.length;
      if (total > maxBytes) {
        aborted = true;
        const err = new Error('Payload too large');
        err.statusCode = 413;
        reject(err);
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });

    req.on('end', () => {
      if (aborted) return;
      const raw = Buffer.concat(chunks).toString('utf8').trim();
      if (!raw) return resolve({});
      try {
        const parsed = JSON.parse(raw);
        if (!parsed || typeof parsed !== 'object') {
          const err = new Error('JSON body must be an object');
          err.statusCode = 400;
          return reject(err);
        }
        resolve(parsed);
      } catch {
        const err = new Error('Invalid JSON payload');
        err.statusCode = 400;
        reject(err);
      }
    });

    req.on('error', (err) => {
      if (!aborted) reject(err);
    });
  });
}

function extractBearerToken(req) {
  const auth = String(req.headers.authorization || '').trim();
  if (auth.toLowerCase().startsWith('bearer ')) {
    return auth.slice(7).trim();
  }
  return '';
}

function roleLabel(role) {
  const r = String(role || 'USER').toUpperCase();
  if (r === 'ADMIN') return 'Admin';
  if (r === 'MANAGER') return 'Manager';
  return 'Staff';
}

// ---- Main App Factory ----
async function createApp() {
  const db = new SqlDatabase();
  await db.init();

  // Resolve or generate persistent session signing secret (never hardcoded)
  let sessionSecret = String(process.env.SESSION_SECRET || process.env.SYNC_API_KEY || '').trim();
  if (!sessionSecret) {
    const storedSecret = await db.getSystemSetting('session_signing_secret');
    if (storedSecret && storedSecret.length >= 32) {
      sessionSecret = storedSecret;
    } else {
      sessionSecret = crypto.randomBytes(32).toString('hex');
      await db.setSystemSetting('session_signing_secret', sessionSecret);
    }
  }

  const masterSyncApiKey = String(process.env.SYNC_API_KEY || '').trim();

  async function getSuperAdminConfig() {
    const envPass = String(process.env.SUPER_ADMIN_PASSWORD || '').trim();
    if (envPass.length >= 6) {
      return { envConfigured: true, needsClaim: false, envPass };
    }
    const storedHash = await db.getSystemSetting('super_admin_hash');
    const storedSalt = await db.getSystemSetting('super_admin_salt');
    if (storedHash && storedSalt) {
      return { envConfigured: false, needsClaim: false, storedHash, storedSalt };
    }
    return { envConfigured: false, needsClaim: true };
  }

  function requireSuperAdmin(req, res) {
    const token = extractBearerToken(req);
    const payload = verifyToken(token, 'sa1', sessionSecret);
    if (!payload || payload.scope !== 'super-admin') {
      sendJson(req, res, 401, { ok: false, message: 'Super Admin authentication required' });
      return null;
    }
    return payload;
  }

  function sanitizeCompanyForAdmin(c) {
    return {
      id: c.id,
      companyCode: c.company_code,
      companyName: c.company_name,
      gstin: c.gstin || '',
      ownerName: c.owner_name || '',
      ownerPhone: c.owner_phone || '',
      ownerEmail: c.owner_email || '',
      planName: c.plan_name || 'PRO',
      licenseStatus: c.license_status || 'ACTIVE',
      licenseExpiresAt: Number(c.license_expires_at || 0),
      maxUsers: Number(c.max_users || 10),
      syncRevision: Number(c.sync_revision || 1),
      lastSyncedAt: Number(c.last_synced_at || 0),
      createdAt: Number(c.created_at || 0),
      updatedAt: Number(c.updated_at || 0),
      userCount: Number(c.user_count ?? 0),
      billCount: Number(c.bill_count ?? 0),
      totalBilled: Number(c.total_billed ?? 0)
    };
  }

  function sanitizeUserForAdmin(row) {
    return {
      id: row.id,
      companyId: row.company_id,
      username: row.username,
      displayName: row.display_name,
      role: String(row.role || 'USER').toUpperCase(),
      aadharNumber: row.aadhar_number || '',
      active: Number(row.active) !== 0 && row.active !== false,
      createdAt: Number(row.created_at || 0),
      updatedAt: Number(row.updated_at || 0)
    };
  }

  async function handleMobileLogin(req, res, parsedUrl) {
    const ip = getClientIp(req);
    if (!checkRateLimit(`mobile-login:${ip}`)) {
      return sendJson(req, res, 429, {
        ok: false,
        message: 'Too many login attempts. Please wait 15 minutes and try again.'
      });
    }

    const body = await readJsonBody(req, MAX_ADMIN_PAYLOAD_BYTES);
    const rawWorkspace =
      parsedUrl.searchParams.get('workspace') ||
      req.headers['x-sync-workspace'] ||
      body.companyCode ||
      body.workspace ||
      '';
    const companyCode = normalizeCompanyCode(rawWorkspace);

    if (!COMPANY_CODE_REGEX.test(companyCode)) {
      return sendJson(req, res, 400, {
        ok: false,
        message: 'Invalid Company Code format (use 3–40 letters, numbers, _ or -).'
      });
    }

    const username = String(body.username || '').trim().toLowerCase();
    const password = String(body.password || '');
    const expectedRole = String(body.role || '').trim().toUpperCase();

    if (!username || !password) {
      return sendJson(req, res, 400, { ok: false, message: 'Enter both Username and Password.' });
    }

    const company = await db.getCompanyByCode(companyCode);
    if (!company) {
      return sendJson(req, res, 404, {
        ok: false,
        message: `Company Code "${companyCode.toUpperCase()}" not found. Ask your Admin for the correct code.`
      });
    }

    const licenseErr = db.checkCompanyLicense(company);
    if (licenseErr) {
      return sendJson(req, res, 403, { ok: false, message: licenseErr });
    }

    const userRow = await db.findUserByUsername(company.id, username);
    if (!userRow) {
      return sendJson(req, res, 401, { ok: false, message: 'Invalid username or password.' });
    }

    if (Number(userRow.active) === 0 || userRow.active === false) {
      return sendJson(req, res, 403, {
        ok: false,
        message: 'This account is disabled. Contact your Company Admin.'
      });
    }

    const validPassword = verifyPasswordPbkdf2(password, userRow.password_hash, userRow.password_salt);
    if (!validPassword) {
      return sendJson(req, res, 401, { ok: false, message: 'Invalid username or password.' });
    }

    const userRole = String(userRow.role || 'USER').toUpperCase();
    if (expectedRole && ALLOWED_ROLES.has(expectedRole) && userRole !== expectedRole) {
      return sendJson(req, res, 403, {
        ok: false,
        message: `This account is registered as ${roleLabel(userRole)}, not ${roleLabel(expectedRole)}. Switch role tab and try again.`
      });
    }

    const now = Date.now();
    const token = signToken(
      'gst1',
      {
        cid: company.id,
        ws: company.company_code,
        uid: userRow.id,
        u: userRow.username,
        role: userRole,
        iat: now,
        exp: now + MOBILE_TOKEN_TTL_MS
      },
      sessionSecret
    );

    const bundle = await db.buildCompanyBundle(company.id, userRole, userRow.id);
    await db.addAuditLog(
      company.id,
      `${userRow.username} (${roleLabel(userRole)})`,
      'MOBILE_LOGIN',
      `Signed in to ${company.company_code.toUpperCase()}`
    );

    return sendJson(req, res, 200, {
      ok: true,
      token,
      workspace: company.company_code,
      companyName: company.company_name,
      user: {
        id: userRow.id,
        username: userRow.username,
        displayName: userRow.display_name,
        role: userRole
      },
      revision: Number(company.sync_revision || 1),
      updatedAt: Number(company.last_synced_at || now),
      message: `Signed in to ${company.company_name} as ${userRow.display_name}`,
      data: bundle
    });
  }

  async function authenticateMobileSync(req, res, parsedUrl) {
    const rawWorkspace =
      parsedUrl.searchParams.get('workspace') || req.headers['x-sync-workspace'] || '';
    const companyCode = normalizeCompanyCode(rawWorkspace);

    if (!COMPANY_CODE_REGEX.test(companyCode)) {
      sendJson(req, res, 400, { ok: false, message: 'Invalid Company Code.' });
      return null;
    }

    const company = await db.getCompanyByCode(companyCode);
    if (!company) {
      sendJson(req, res, 404, {
        ok: false,
        message: `Company Code "${companyCode.toUpperCase()}" not found.`
      });
      return null;
    }

    const licenseErr = db.checkCompanyLicense(company);
    if (licenseErr) {
      sendJson(req, res, 403, { ok: false, message: licenseErr });
      return null;
    }

    const token = extractBearerToken(req);
    if (!token) {
      sendJson(req, res, 401, { ok: false, message: 'Authorization token missing. Please sign in again.' });
      return null;
    }

    // 1) Check server-signed per-user mobile session token (preferred)
    if (token.startsWith('gst1.')) {
      const claims = verifyToken(token, 'gst1', sessionSecret);
      if (!claims || claims.cid !== company.id || claims.ws !== company.company_code) {
        sendJson(req, res, 401, {
          ok: false,
          message: 'Session expired or invalid for this company. Please sign in again.'
        });
        return null;
      }
      const userRow = await db.findUserById(company.id, claims.uid);
      if (!userRow || Number(userRow.active) === 0 || userRow.active === false) {
        sendJson(req, res, 403, {
          ok: false,
          message: 'Your account has been disabled or removed by Admin.'
        });
        return null;
      }
      return {
        company,
        role: String(userRow.role || 'USER').toUpperCase(),
        userId: userRow.id,
        username: userRow.username,
        displayName: userRow.display_name
      };
    }

    // 2) Optional master SYNC_API_KEY fallback (Admin level)
    if (masterSyncApiKey && timingSafeEqualString(token, masterSyncApiKey)) {
      return {
        company,
        role: 'ADMIN',
        userId: '',
        username: 'master-sync-key',
        displayName: 'Master Sync'
      };
    }

    sendJson(req, res, 401, { ok: false, message: 'Invalid session token. Please sign in again.' });
    return null;
  }

  async function handleRequest(req, res) {
    const parsedUrl = new URL(req.url || '/', `http://${req.headers.host || 'localhost'}`);
    const pathname = parsedUrl.pathname.replace(/\/+$/, '') || '/';
    const method = (req.method || 'GET').toUpperCase();

    if (method === 'OPTIONS') {
      applySecurityHeaders(req, res);
      res.writeHead(204);
      return res.end();
    }

    // ---- Public Static Web Admin Panel ----
    if (method === 'GET' && (pathname === '/' || pathname === '/index.html' || pathname === '/admin')) {
      try {
        const html = fs.readFileSync(PUBLIC_INDEX_PATH, 'utf8');
        applySecurityHeaders(req, res);
        res.setHeader(
          'Content-Security-Policy',
          "default-src 'self'; style-src 'self' 'unsafe-inline'; script-src 'self' 'unsafe-inline'; img-src 'self' data:; connect-src 'self'; base-uri 'none'; frame-ancestors 'none'"
        );
        res.writeHead(200, {
          'Content-Type': 'text/html; charset=utf-8',
          'Cache-Control': 'no-cache'
        });
        return res.end(html);
      } catch {
        return sendJson(req, res, 500, { ok: false, message: 'Admin Panel UI file missing' });
      }
    }

    if (method === 'GET' && pathname === '/health') {
      return sendJson(req, res, 200, {
        ok: true,
        service: 'gst-billing-sql-admin',
        driver: db.driver,
        timestamp: Date.now()
      });
    }

    // ---- Super Admin Auth Routes ----
    if (method === 'GET' && pathname === '/api/super-admin/status') {
      const cfg = await getSuperAdminConfig();
      return sendJson(req, res, 200, {
        ok: true,
        needsClaim: cfg.needsClaim,
        envConfigured: cfg.envConfigured,
        driver: db.driver
      });
    }

    if (method === 'POST' && pathname === '/api/super-admin/claim') {
      const ip = getClientIp(req);
      if (!checkRateLimit(`sa-claim:${ip}`)) {
        return sendJson(req, res, 429, { ok: false, message: 'Too many attempts. Try again later.' });
      }
      const cfg = await getSuperAdminConfig();
      if (!cfg.needsClaim) {
        return sendJson(req, res, 409, {
          ok: false,
          message: 'Super Admin password is already configured. Please sign in.'
        });
      }
      const body = await readJsonBody(req, MAX_ADMIN_PAYLOAD_BYTES);
      const password = String(body.password || '');
      if (password.length < 8) {
        return sendJson(req, res, 400, {
          ok: false,
          message: 'Super Admin password must be at least 8 characters.'
        });
      }
      const { hashBase64, saltBase64 } = hashPasswordPbkdf2(password);
      await db.setSystemSetting('super_admin_hash', hashBase64);
      await db.setSystemSetting('super_admin_salt', saltBase64);
      await db.addAuditLog('', 'super-admin', 'SUPER_ADMIN_CLAIMED', 'Initial Super Admin password created');

      const now = Date.now();
      const token = signToken(
        'sa1',
        { scope: 'super-admin', iat: now, exp: now + SUPER_ADMIN_TOKEN_TTL_MS },
        sessionSecret
      );
      return sendJson(req, res, 201, {
        ok: true,
        token,
        driver: db.driver,
        message: 'Super Admin password configured successfully.'
      });
    }

    if (method === 'POST' && pathname === '/api/super-admin/login') {
      const ip = getClientIp(req);
      if (!checkRateLimit(`sa-login:${ip}`)) {
        return sendJson(req, res, 429, { ok: false, message: 'Too many login attempts. Wait 15 minutes.' });
      }
      const cfg = await getSuperAdminConfig();
      if (cfg.needsClaim) {
        return sendJson(req, res, 409, {
          ok: false,
          message: 'Super Admin password is not set yet. Complete first-run setup.'
        });
      }
      const body = await readJsonBody(req, MAX_ADMIN_PAYLOAD_BYTES);
      const password = String(body.password || '');
      if (!password) {
        return sendJson(req, res, 400, { ok: false, message: 'Enter Super Admin password.' });
      }

      const valid = cfg.envConfigured
        ? timingSafeEqualString(password, cfg.envPass)
        : verifyPasswordPbkdf2(password, cfg.storedHash, cfg.storedSalt);

      if (!valid) {
        return sendJson(req, res, 401, { ok: false, message: 'Invalid Super Admin password.' });
      }

      const now = Date.now();
      const token = signToken(
        'sa1',
        { scope: 'super-admin', iat: now, exp: now + SUPER_ADMIN_TOKEN_TTL_MS },
        sessionSecret
      );
      return sendJson(req, res, 200, {
        ok: true,
        token,
        driver: db.driver,
        message: 'Signed in as Super Admin'
      });
    }

    // ---- Mobile App Sync & Auth Routes ----
    const isSyncPath =
      pathname === '/sync' ||
      pathname === '/sync.php' ||
      pathname === '/api/mobile/sync';
    const isLoginPath =
      pathname === '/login' ||
      pathname === '/api/mobile/login' ||
      (isSyncPath && method === 'POST' && String(parsedUrl.searchParams.get('action') || '').toLowerCase() === 'login');

    if (isLoginPath && method === 'POST') {
      return handleMobileLogin(req, res, parsedUrl);
    }

    if (isSyncPath && method === 'GET') {
      const ctx = await authenticateMobileSync(req, res, parsedUrl);
      if (!ctx) return;
      const bundle = await db.buildCompanyBundle(ctx.company.id, ctx.role, ctx.userId);
      return sendJson(req, res, 200, {
        ok: true,
        revision: Number(ctx.company.sync_revision || 1),
        updatedAt: Number(ctx.company.last_synced_at || ctx.company.updated_at || Date.now()),
        message: `Synced ${ctx.company.company_name}`,
        data: bundle
      });
    }

    if (isSyncPath && method === 'POST') {
      const ctx = await authenticateMobileSync(req, res, parsedUrl);
      if (!ctx) return;
      const payload = await readJsonBody(req, MAX_SYNC_PAYLOAD_BYTES);
      const result = await db.mergeAndSaveCompanyBundle(
        ctx.company.id,
        payload,
        ctx.role,
        ctx.username
      );
      await db.addAuditLog(
        ctx.company.id,
        `${ctx.username} (${roleLabel(ctx.role)})`,
        'SYNC_PUSH',
        `Rev #${result.revision} (${Array.isArray(payload.bills) ? payload.bills.length : 0} bills)`
      );
      return sendJson(req, res, 200, {
        ok: true,
        revision: result.revision,
        updatedAt: result.updatedAt,
        message: `Synced rev #${result.revision}`
      });
    }

    // ---- Protected Super Admin SaaS Management APIs ----
    if (pathname.startsWith('/api/admin/')) {
      const admin = requireSuperAdmin(req, res);
      if (!admin) return;

      if (method === 'GET' && pathname === '/api/admin/overview') {
        const overview = await db.getOverviewStats();
        return sendJson(req, res, 200, { ok: true, overview });
      }

      if (method === 'GET' && pathname === '/api/admin/audit-logs') {
        const limit = Math.min(200, Math.max(10, Number(parsedUrl.searchParams.get('limit') || 60)));
        const logs = await db.listRecentAuditLogs(limit);
        return sendJson(req, res, 200, { ok: true, logs });
      }

      if (method === 'GET' && pathname === '/api/admin/companies') {
        const list = await db.listCompanies();
        return sendJson(req, res, 200, {
          ok: true,
          companies: list.map(sanitizeCompanyForAdmin)
        });
      }

      if (method === 'POST' && pathname === '/api/admin/companies') {
        const body = await readJsonBody(req, MAX_ADMIN_PAYLOAD_BYTES);
        const companyCode = normalizeCompanyCode(body.companyCode);
        const companyName = String(body.companyName || '').trim();
        if (!COMPANY_CODE_REGEX.test(companyCode)) {
          return sendJson(req, res, 400, {
            ok: false,
            message: 'Company Code must be 3–40 characters (letters, numbers, _ or -).'
          });
        }
        if (companyName.length < 2) {
          return sendJson(req, res, 400, { ok: false, message: 'Company Name is required.' });
        }
        const existing = await db.getCompanyByCode(companyCode);
        if (existing) {
          return sendJson(req, res, 409, {
            ok: false,
            message: `Company Code "${companyCode.toUpperCase()}" already exists.`
          });
        }

        const planName = ALLOWED_PLANS.has(String(body.planName || 'PRO').toUpperCase())
          ? String(body.planName || 'PRO').toUpperCase()
          : 'PRO';
        const licenseStatus = ALLOWED_STATUSES.has(String(body.licenseStatus || 'ACTIVE').toUpperCase())
          ? String(body.licenseStatus || 'ACTIVE').toUpperCase()
          : 'ACTIVE';

        // Validate optional initial Company Admin credentials before creating company
        const initAdminUser = String(body.adminUsername || '').trim().toLowerCase().replace(/\s+/g, '');
        const initAdminPass = String(body.adminPassword || '');
        const initAdminName = String(body.adminDisplayName || body.ownerName || 'Company Admin').trim();
        if (initAdminUser && initAdminUser.length < 3) {
          return sendJson(req, res, 400, { ok: false, message: 'Initial Admin username must be at least 3 characters.' });
        }
        if (initAdminUser && initAdminPass.length < 4) {
          return sendJson(req, res, 400, { ok: false, message: 'Initial Admin password must be at least 4 characters.' });
        }

        const company = await db.createCompany({
          companyCode,
          companyName,
          gstin: body.gstin || '',
          ownerName: body.ownerName || '',
          ownerPhone: body.ownerPhone || '',
          ownerEmail: body.ownerEmail || '',
          planName,
          licenseStatus,
          licenseExpiresAt: Number(body.licenseExpiresAt || 0),
          maxUsers: Math.min(500, Math.max(1, Number(body.maxUsers || 10)))
        });

        let createdAdmin = null;
        if (initAdminUser && initAdminPass) {
          createdAdmin = await db.createOrUpdateCompanyUser(company.id, {
            displayName: initAdminName || 'Company Admin',
            username: initAdminUser,
            password: initAdminPass,
            role: 'ADMIN',
            active: true
          });
        }

        await db.addAuditLog(
          company.id,
          'super-admin',
          'COMPANY_CREATED',
          `Created ${company.company_name} (${company.company_code.toUpperCase()}) [${planName}]`
        );

        const fresh = await db.getCompanyById(company.id);
        return sendJson(req, res, 201, {
          ok: true,
          company: sanitizeCompanyForAdmin({
            ...fresh,
            user_count: createdAdmin ? 1 : 0,
            bill_count: 0,
            total_billed: 0
          }),
          initialAdmin: createdAdmin ? sanitizeUserForAdmin(createdAdmin) : null
        });
      }

      // Company-scoped routes: /api/admin/companies/:id[/users[/:userId]|/bills|/stats]
      const cmpMatch = pathname.match(/^\/api\/admin\/companies\/([^/]+)(?:\/([^/]+)(?:\/([^/]+))?)?$/);
      if (cmpMatch) {
        const companyId = decodeURIComponent(cmpMatch[1]);
        const subResource = cmpMatch[2] || '';
        const subId = cmpMatch[3] ? decodeURIComponent(cmpMatch[3]) : '';

        const company = await db.getCompanyById(companyId);
        if (!company) {
          return sendJson(req, res, 404, { ok: false, message: 'Company not found.' });
        }

        // PUT /api/admin/companies/:id
        if (!subResource && method === 'PUT') {
          const body = await readJsonBody(req, MAX_ADMIN_PAYLOAD_BYTES);
          const updates = {};
          if (body.companyName !== undefined) {
            if (String(body.companyName).trim().length < 2) {
              return sendJson(req, res, 400, { ok: false, message: 'Company Name must be at least 2 characters.' });
            }
            updates.companyName = body.companyName;
          }
          if (body.gstin !== undefined) updates.gstin = body.gstin;
          if (body.ownerName !== undefined) updates.ownerName = body.ownerName;
          if (body.ownerPhone !== undefined) updates.ownerPhone = body.ownerPhone;
          if (body.ownerEmail !== undefined) updates.ownerEmail = body.ownerEmail;
          if (body.planName !== undefined) {
            const p = String(body.planName).toUpperCase();
            if (!ALLOWED_PLANS.has(p)) {
              return sendJson(req, res, 400, { ok: false, message: 'Invalid plan name.' });
            }
            updates.planName = p;
          }
          if (body.licenseStatus !== undefined) {
            const st = String(body.licenseStatus).toUpperCase();
            if (!ALLOWED_STATUSES.has(st)) {
              return sendJson(req, res, 400, { ok: false, message: 'Invalid license status.' });
            }
            updates.licenseStatus = st;
          }
          if (body.licenseExpiresAt !== undefined) updates.licenseExpiresAt = Number(body.licenseExpiresAt || 0);
          if (body.maxUsers !== undefined) updates.maxUsers = Math.min(500, Math.max(1, Number(body.maxUsers || 10)));

          const updated = await db.updateCompany(companyId, updates);
          await db.addAuditLog(
            companyId,
            'super-admin',
            'COMPANY_UPDATED',
            `Updated ${updated.company_name} (${updated.license_status}, ${updated.plan_name}, max ${updated.max_users} users)`
          );
          return sendJson(req, res, 200, { ok: true, company: sanitizeCompanyForAdmin(updated) });
        }

        // DELETE /api/admin/companies/:id
        if (!subResource && method === 'DELETE') {
          await db.deleteCompany(companyId);
          await db.addAuditLog(
            companyId,
            'super-admin',
            'COMPANY_DELETED',
            `Deleted ${company.company_name} (${company.company_code.toUpperCase()})`
          );
          return sendJson(req, res, 200, { ok: true, message: 'Company deleted.' });
        }

        // GET /api/admin/companies/:id/users
        if (subResource === 'users' && !subId && method === 'GET') {
          const rows = await db.listCompanyUsers(companyId, false);
          return sendJson(req, res, 200, {
            ok: true,
            users: rows.map(sanitizeUserForAdmin)
          });
        }

        // POST /api/admin/companies/:id/users
        if (subResource === 'users' && !subId && method === 'POST') {
          const body = await readJsonBody(req, MAX_ADMIN_PAYLOAD_BYTES);
          const role = String(body.role || 'USER').toUpperCase();
          if (!ALLOWED_ROLES.has(role)) {
            return sendJson(req, res, 400, { ok: false, message: 'Role must be ADMIN, MANAGER, or USER.' });
          }
          try {
            const saved = await db.createOrUpdateCompanyUser(companyId, {
              displayName: body.displayName || body.username,
              username: body.username,
              password: body.password || '',
              role,
              aadharNumber: body.aadharNumber || '',
              active: body.active !== false
            });
            await db.addAuditLog(
              companyId,
              'super-admin',
              'USER_CREATED',
              `Added ${saved.username} (${roleLabel(saved.role)}) to ${company.company_code.toUpperCase()}`
            );
            return sendJson(req, res, 201, { ok: true, user: sanitizeUserForAdmin(saved) });
          } catch (err) {
            return sendJson(req, res, 400, { ok: false, message: err.message });
          }
        }

        // PUT /api/admin/companies/:id/users/:userId
        if (subResource === 'users' && subId && method === 'PUT') {
          const existingUser = await db.findUserById(companyId, subId);
          if (!existingUser) {
            return sendJson(req, res, 404, { ok: false, message: 'User not found in this company.' });
          }
          const body = await readJsonBody(req, MAX_ADMIN_PAYLOAD_BYTES);
          const role = body.role ? String(body.role).toUpperCase() : String(existingUser.role).toUpperCase();
          if (!ALLOWED_ROLES.has(role)) {
            return sendJson(req, res, 400, { ok: false, message: 'Invalid role.' });
          }
          try {
            const saved = await db.createOrUpdateCompanyUser(companyId, {
              id: subId,
              displayName: body.displayName !== undefined ? body.displayName : existingUser.display_name,
              username: body.username !== undefined ? body.username : existingUser.username,
              password: body.password || '',
              role,
              aadharNumber: body.aadharNumber !== undefined ? body.aadharNumber : existingUser.aadhar_number,
              active: body.active !== undefined ? Boolean(body.active) : Number(existingUser.active) !== 0
            });
            await db.addAuditLog(
              companyId,
              'super-admin',
              'USER_UPDATED',
              `Updated ${saved.username} (${roleLabel(saved.role)}, ${Number(saved.active) !== 0 ? 'Active' : 'Disabled'})`
            );
            return sendJson(req, res, 200, { ok: true, user: sanitizeUserForAdmin(saved) });
          } catch (err) {
            return sendJson(req, res, 400, { ok: false, message: err.message });
          }
        }

        // DELETE /api/admin/companies/:id/users/:userId
        if (subResource === 'users' && subId && method === 'DELETE') {
          const existingUser = await db.findUserById(companyId, subId);
          if (!existingUser) {
            return sendJson(req, res, 404, { ok: false, message: 'User not found.' });
          }
          await db.deleteCompanyUser(companyId, subId);
          await db.addAuditLog(
            companyId,
            'super-admin',
            'USER_DELETED',
            `Removed ${existingUser.username} from ${company.company_code.toUpperCase()}`
          );
          return sendJson(req, res, 200, { ok: true, message: 'User removed and synced.' });
        }

        // GET /api/admin/companies/:id/bills
        if (subResource === 'bills' && !subId && method === 'GET') {
          const limit = Math.min(300, Math.max(10, Number(parsedUrl.searchParams.get('limit') || 100)));
          const bills = await db.getCompanyBills(companyId, limit);
          return sendJson(req, res, 200, { ok: true, bills });
        }

        // GET /api/admin/companies/:id/stats
        if (subResource === 'stats' && !subId && method === 'GET') {
          const stats = await db.getCompanyStats(companyId);
          return sendJson(req, res, 200, { ok: true, stats });
        }
      }
    }

    return sendJson(req, res, 404, { ok: false, message: 'Endpoint not found.' });
  }

  const server = http.createServer((req, res) => {
    handleRequest(req, res).catch((err) => {
      const code = Number(err?.statusCode || 500);
      if (code >= 500) {
        console.error('[GST-SQL-Admin] Unhandled error:', err);
      }
      if (!res.headersSent) {
        sendJson(req, res, code, {
          ok: false,
          message: code >= 500 ? 'Internal server error' : String(err?.message || 'Request error')
        });
      }
    });
  });

  return { server, db };
}

if (require.main === module) {
  createApp()
    .then(({ server, db }) => {
      server.listen(PORT, '0.0.0.0', () => {
        console.log(
          `[GST Billing SQL Admin Panel] Running on port ${PORT} using ${db.driver.toUpperCase()} database`
        );
      });
    })
    .catch((err) => {
      console.error('[GST Billing SQL Admin Panel] Failed to start:', err);
      process.exit(1);
    });
}

module.exports = { createApp };
