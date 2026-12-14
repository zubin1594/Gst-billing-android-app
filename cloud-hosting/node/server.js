#!/usr/bin/env node
/**
 * Zero-dependency Node.js Multi-User Cloud Sync & Auth Server for GST Billing CRM Android App.
 * Requires Node.js 18+.
 *
 * Features:
 * - POST /sync?action=login&workspace=<id> (or POST /login?workspace=<id>):
 *     Verifies Admin / Manager / Staff username + password (PBKDF2-HMAC-SHA256)
 *     against the workspace's saved team users, enforces role + active status,
 *     and returns a signed workspace session token (never exposes master SYNC_API_KEY).
 * - GET /sync?workspace=<id>:
 *     Returns synced workspace snapshot (accepts master SYNC_API_KEY or signed session token).
 *     Strips other users' password hashes when accessed by non-Admin roles.
 * - POST /sync?workspace=<id>:
 *     Saves merged workspace snapshot atomically.
 *     When pushed by Manager/Staff, preserves authoritative server users[] so non-Admins
 *     cannot escalate roles or alter Admin passwords while all bills & records sync across everyone.
 * - GET /health:
 *     Health check endpoint for Render / Railway / Uptime monitors.
 *
 * Usage:
 *   SYNC_API_KEY="your-strong-secret-key" PORT=8787 node server.js
 */

const http = require('http');
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

const PORT = Number(process.env.PORT || 8787);
const HOST = process.env.HOST || '0.0.0.0';
const API_KEY = (process.env.SYNC_API_KEY || '').trim();
const DATA_DIR = path.resolve(process.env.DATA_DIR || path.join(__dirname, 'data'));
const MAX_BODY_BYTES = Number(process.env.MAX_PAYLOAD_BYTES || 10 * 1024 * 1024);
const SESSION_TTL_MS = Number(process.env.SESSION_TTL_DAYS || 30) * 24 * 60 * 60 * 1000;
const WORKSPACE_RE = /^[a-zA-Z0-9_-]{3,40}$/;

// PBKDF2 parameters matching Android PasswordUtils.kt
const PBKDF2_ITERATIONS = 100000;
const PBKDF2_KEYLEN = 32;
const PBKDF2_DIGEST = 'sha256';

// In-memory brute-force rate limiter for /login (10 failed tries per 15 min per IP+workspace)
const LOGIN_WINDOW_MS = 15 * 60 * 1000;
const MAX_FAILED_LOGINS = 10;
const failedLoginMap = new Map();

if (API_KEY.length < 12) {
  console.error('ERROR: Set SYNC_API_KEY environment variable (minimum 12 characters).');
  process.exit(1);
}

fs.mkdirSync(DATA_DIR, { recursive: true });

function safeEqual(a, b) {
  const bufA = Buffer.from(String(a), 'utf8');
  const bufB = Buffer.from(String(b), 'utf8');
  if (bufA.length !== bufB.length) return false;
  return crypto.timingSafeEqual(bufA, bufB);
}

function sendJson(res, status, obj) {
  const body = JSON.stringify(obj);
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'X-Content-Type-Options': 'nosniff',
    'Cache-Control': 'no-store'
  });
  res.end(body);
}

function resolveWorkspaceFile(workspace) {
  const safeName = `${workspace}.json`;
  const resolved = path.resolve(DATA_DIR, safeName);
  if (!resolved.startsWith(DATA_DIR + path.sep)) {
    throw new Error('Invalid workspace path');
  }
  return resolved;
}

function readJsonBody(req, res, onParsed) {
  const chunks = [];
  let total = 0;
  let aborted = false;

  req.on('data', (chunk) => {
    if (aborted) return;
    total += chunk.length;
    if (total > MAX_BODY_BYTES) {
      aborted = true;
      sendJson(res, 413, { ok: false, message: 'Payload exceeds size limit' });
      req.destroy();
      return;
    }
    chunks.push(chunk);
  });

  req.on('end', () => {
    if (aborted) return;
    try {
      const bodyStr = Buffer.concat(chunks).toString('utf8');
      const payload = JSON.parse(bodyStr);
      if (!payload || typeof payload !== 'object' || Array.isArray(payload)) {
        return sendJson(res, 400, { ok: false, message: 'Invalid JSON payload' });
      }
      onParsed(payload);
    } catch {
      return sendJson(res, 400, { ok: false, message: 'Malformed JSON body' });
    }
  });
}

function base64UrlEncode(bufOrStr) {
  const buf = Buffer.isBuffer(bufOrStr) ? bufOrStr : Buffer.from(String(bufOrStr), 'utf8');
  return buf.toString('base64').replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/g, '');
}

function base64UrlDecodeToString(str) {
  const padded = str.replace(/-/g, '+').replace(/_/g, '/') + '==='.slice((str.length + 3) % 4);
  return Buffer.from(padded, 'base64').toString('utf8');
}

function signSessionToken(payloadObj) {
  const encodedPayload = base64UrlEncode(JSON.stringify(payloadObj));
  const signingInput = `gst1.${encodedPayload}`;
  const sig = crypto.createHmac('sha256', API_KEY).update(signingInput).digest();
  return `${signingInput}.${base64UrlEncode(sig)}`;
}

function verifySessionToken(token, expectedWorkspace) {
  if (typeof token !== 'string' || !token.startsWith('gst1.')) return null;
  const parts = token.split('.');
  if (parts.length !== 3 || parts[0] !== 'gst1') return null;

  const signingInput = `gst1.${parts[1]}`;
  const expectedSig = base64UrlEncode(
    crypto.createHmac('sha256', API_KEY).update(signingInput).digest()
  );
  if (!safeEqual(parts[2], expectedSig)) return null;

  try {
    const payload = JSON.parse(base64UrlDecodeToString(parts[1]));
    if (!payload || typeof payload !== 'object') return null;
    if (payload.ws !== expectedWorkspace) return null;
    if (typeof payload.exp !== 'number' || Date.now() > payload.exp) return null;
    if (!payload.uid || !payload.role) return null;
    return payload;
  } catch {
    return null;
  }
}

function verifyPbkdf2Password(plainPassword, expectedHashBase64, saltBase64) {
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

function loadWorkspaceSnapshot(targetFile) {
  if (!fs.existsSync(targetFile)) return null;
  try {
    const raw = fs.readFileSync(targetFile, 'utf8');
    const parsed = JSON.parse(raw);
    return parsed && typeof parsed === 'object' && !Array.isArray(parsed) ? parsed : null;
  } catch {
    return null;
  }
}

function sanitizeSnapshotForRole(snapshot, callerRole, callerUserId) {
  if (callerRole === 'ADMIN') return snapshot;
  const clone = { ...snapshot };
  if (Array.isArray(snapshot.users)) {
    clone.users = snapshot.users.map((u) => {
      if (u && u.id === callerUserId) return u;
      return {
        ...u,
        passwordHash: '',
        passwordSalt: ''
      };
    });
  }
  return clone;
}

function getClientIp(req) {
  const fwd = String(req.headers['x-forwarded-for'] || '').split(',')[0].trim();
  return fwd || req.socket?.remoteAddress || 'unknown';
}

function checkRateLimit(key) {
  const now = Date.now();
  const entry = failedLoginMap.get(key);
  if (!entry) return true;
  if (now > entry.resetAt) {
    failedLoginMap.delete(key);
    return true;
  }
  return entry.count < MAX_FAILED_LOGINS;
}

function recordFailedLogin(key) {
  const now = Date.now();
  const entry = failedLoginMap.get(key);
  if (!entry || now > entry.resetAt) {
    failedLoginMap.set(key, { count: 1, resetAt: now + LOGIN_WINDOW_MS });
  } else {
    entry.count += 1;
  }
}

function clearFailedLogins(key) {
  failedLoginMap.delete(key);
}

function authenticateSyncRequest(req, workspace, existingSnapshot) {
  const auth = String(req.headers.authorization || '').trim();
  const match = auth.match(/^Bearer\s+(\S+)$/i);
  if (!match) {
    return { ok: false, status: 401, message: 'Missing Bearer authorization token' };
  }
  const token = match[1];

  // Option 1: Master SYNC_API_KEY (full Admin access)
  if (safeEqual(token, API_KEY)) {
    return { ok: true, isMasterKey: true, role: 'ADMIN', userId: '' };
  }

  // Option 2: Signed per-user session token (gst1.<payload>.<sig>)
  const session = verifySessionToken(token, workspace);
  if (!session) {
    return { ok: false, status: 403, message: 'Invalid or expired session token. Please sign in again.' };
  }

  // Re-verify active status and current role against latest server snapshot
  if (existingSnapshot && Array.isArray(existingSnapshot.users)) {
    const liveUser = existingSnapshot.users.find((u) => u && u.id === session.uid);
    if (!liveUser || liveUser.active === false) {
      return { ok: false, status: 403, message: 'Your account has been disabled or removed by Admin.' };
    }
    return { ok: true, isMasterKey: false, role: liveUser.role || session.role, userId: liveUser.id };
  }

  return { ok: true, isMasterKey: false, role: session.role, userId: session.uid };
}

function roleDisplayName(role) {
  if (role === 'ADMIN') return 'Admin / Owner';
  if (role === 'MANAGER') return 'Manager';
  return 'Staff User';
}

const server = http.createServer((req, res) => {
  const parsedUrl = new URL(req.url || '/', `http://${req.headers.host || 'localhost'}`);
  const pathname = parsedUrl.pathname;

  if (req.method === 'GET' && pathname === '/health') {
    return sendJson(res, 200, { ok: true, service: 'gst-billing-sync', status: 'healthy' });
  }

  const isLoginPath = pathname === '/login' || parsedUrl.searchParams.get('action') === 'login';
  const isSyncPath = pathname === '/sync' || pathname === '/sync.php' || pathname === '/';

  if (!isLoginPath && !isSyncPath) {
    return sendJson(res, 404, { ok: false, message: 'Endpoint not found. Use /sync or /login' });
  }

  const workspace = String(
    parsedUrl.searchParams.get('workspace') || req.headers['x-sync-workspace'] || 'default-workspace'
  ).trim();
  if (!WORKSPACE_RE.test(workspace)) {
    return sendJson(res, 400, {
      ok: false,
      message: 'Invalid workspace ID (3-40 letters, numbers, _ or -)'
    });
  }

  let targetFile;
  try {
    targetFile = resolveWorkspaceFile(workspace);
  } catch {
    return sendJson(res, 400, { ok: false, message: 'Invalid workspace path' });
  }

  // ---- Team / Admin Credential Login Endpoint ----
  if (isLoginPath) {
    if (req.method !== 'POST') {
      return sendJson(res, 405, { ok: false, message: 'Use POST for login.' });
    }

    const rateKey = `${getClientIp(req)}::${workspace}`;
    if (!checkRateLimit(rateKey)) {
      return sendJson(res, 429, {
        ok: false,
        message: 'Too many failed login attempts. Please wait 15 minutes and try again.'
      });
    }

    return readJsonBody(req, res, (body) => {
      const username = String(body.username || '').trim().toLowerCase();
      const password = String(body.password || '');
      const requestedRole = String(body.role || '').trim().toUpperCase();

      if (!username || !password) {
        return sendJson(res, 400, { ok: false, message: 'Username and password are required.' });
      }

      const snapshot = loadWorkspaceSnapshot(targetFile);
      if (!snapshot || !Array.isArray(snapshot.users) || snapshot.users.length === 0) {
        return sendJson(res, 404, {
          ok: false,
          message: 'Workspace not found on server. Ask Admin to enable Cloud Sync and tap Sync Now first.'
        });
      }

      const user = snapshot.users.find(
        (u) => u && typeof u.username === 'string' && u.username.trim().toLowerCase() === username
      );

      if (!user) {
        recordFailedLogin(rateKey);
        return sendJson(res, 401, { ok: false, message: 'Invalid username or password.' });
      }

      if (user.active === false) {
        return sendJson(res, 403, { ok: false, message: 'This account has been disabled by Admin.' });
      }

      if (!user.passwordHash || !user.passwordSalt) {
        return sendJson(res, 403, {
          ok: false,
          message: 'Password is not set on this account. Ask Admin to set a password in Team & Users.'
        });
      }

      if (!verifyPbkdf2Password(password, user.passwordHash, user.passwordSalt)) {
        recordFailedLogin(rateKey);
        return sendJson(res, 401, { ok: false, message: 'Invalid username or password.' });
      }

      const actualRole = String(user.role || 'USER').toUpperCase();
      if (requestedRole && ['ADMIN', 'MANAGER', 'USER'].includes(requestedRole) && actualRole !== requestedRole) {
        return sendJson(res, 403, {
          ok: false,
          message: `This account is registered as ${roleDisplayName(actualRole)}, not ${roleDisplayName(requestedRole)}. Please choose the ${roleDisplayName(actualRole)} tab.`
        });
      }

      clearFailedLogins(rateKey);

      const now = Date.now();
      const sessionToken = signSessionToken({
        ws: workspace,
        uid: user.id,
        u: user.username,
        role: actualRole,
        iat: now,
        exp: now + SESSION_TTL_MS
      });

      const sanitized = sanitizeSnapshotForRole(snapshot, actualRole, user.id);

      return sendJson(res, 200, {
        ok: true,
        token: sessionToken,
        workspace,
        user: {
          id: user.id,
          username: user.username,
          displayName: user.displayName || user.username,
          role: actualRole
        },
        revision: Number(snapshot.revision || 1),
        updatedAt: Number(snapshot.exportedAt || now),
        message: `Signed in as ${user.displayName || user.username} (${roleDisplayName(actualRole)})`,
        data: sanitized
      });
    });
  }

  // ---- Authenticated Sync Endpoints (GET / POST) ----
  const existingSnapshot = loadWorkspaceSnapshot(targetFile);
  const authResult = authenticateSyncRequest(req, workspace, existingSnapshot);
  if (!authResult.ok) {
    return sendJson(res, authResult.status, { ok: false, message: authResult.message });
  }

  if (req.method === 'GET') {
    if (!existingSnapshot) {
      return sendJson(res, 404, { ok: false, message: 'Workspace not initialized yet' });
    }
    const sanitized = sanitizeSnapshotForRole(existingSnapshot, authResult.role, authResult.userId);
    return sendJson(res, 200, {
      ok: true,
      revision: Number(existingSnapshot.revision || 1),
      updatedAt: Number(existingSnapshot.exportedAt || Date.now()),
      message: 'Workspace synced',
      data: sanitized
    });
  }

  if (req.method === 'POST') {
    return readJsonBody(req, res, (payload) => {
      try {
        const currentRev = existingSnapshot ? Number(existingSnapshot.revision || 0) : 0;

        // Protect authoritative user accounts when non-Admin (Manager/Staff) pushes billing changes
        if (authResult.role !== 'ADMIN' && existingSnapshot) {
          if (Array.isArray(existingSnapshot.users)) {
            payload.users = existingSnapshot.users;
          }
          const incomingDeleted =
            payload.deletedIds && typeof payload.deletedIds === 'object' ? { ...payload.deletedIds } : {};
          // Remove any non-Admin attempts to delete user accounts and keep Admin's user tombstones
          Object.keys(incomingDeleted).forEach((k) => {
            if (k.startsWith('user:')) delete incomingDeleted[k];
          });
          if (existingSnapshot.deletedIds && typeof existingSnapshot.deletedIds === 'object') {
            Object.entries(existingSnapshot.deletedIds).forEach(([k, v]) => {
              if (k.startsWith('user:')) incomingDeleted[k] = v;
            });
          }
          payload.deletedIds = incomingDeleted;
        }

        const nextRev = Math.max(currentRev + 1, Number(payload.revision || 0), 1);
        payload.revision = nextRev;
        payload.exportedAt = Date.now();

        const tmpFile = `${targetFile}.tmp.${crypto.randomBytes(4).toString('hex')}`;
        fs.writeFileSync(tmpFile, JSON.stringify(payload), { encoding: 'utf8', mode: 0o600 });
        fs.renameSync(tmpFile, targetFile);

        return sendJson(res, 200, {
          ok: true,
          revision: nextRev,
          updatedAt: payload.exportedAt,
          message: `Synced rev #${nextRev}`
        });
      } catch {
        return sendJson(res, 500, { ok: false, message: 'Failed to save workspace snapshot' });
      }
    });
  }

  return sendJson(res, 405, { ok: false, message: 'Method not allowed. Use GET or POST.' });
});

server.listen(PORT, HOST, () => {
  console.log(`GST Billing Cloud Sync server listening on http://${HOST}:${PORT}/sync`);
});
