#!/usr/bin/env node
/**
 * Zero-dependency Node.js Cloud Sync Server for GST Billing CRM Android App.
 * Requires Node.js 18+.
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
const WORKSPACE_RE = /^[a-zA-Z0-9_-]{3,40}$/;

if (API_KEY.length < 12) {
  console.error('ERROR: Set SYNC_API_KEY environment variable (minimum 12 characters).');
  process.exit(1);
}

fs.mkdirSync(DATA_DIR, { recursive: true });

function safeEqual(a, b) {
  const bufA = Buffer.from(a, 'utf8');
  const bufB = Buffer.from(b, 'utf8');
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

const server = http.createServer((req, res) => {
  const parsedUrl = new URL(req.url || '/', `http://${req.headers.host || 'localhost'}`);
  if (parsedUrl.pathname !== '/sync' && parsedUrl.pathname !== '/sync.php' && parsedUrl.pathname !== '/') {
    return sendJson(res, 404, { ok: false, message: 'Endpoint not found. Use /sync' });
  }

  const auth = String(req.headers.authorization || '').trim();
  const match = auth.match(/^Bearer\s+(\S+)$/i);
  if (!match) {
    return sendJson(res, 401, { ok: false, message: 'Missing Bearer token' });
  }
  if (!safeEqual(match[1], API_KEY)) {
    return sendJson(res, 403, { ok: false, message: 'Invalid API key' });
  }

  const workspace = String(parsedUrl.searchParams.get('workspace') || req.headers['x-sync-workspace'] || 'default-workspace').trim();
  if (!WORKSPACE_RE.test(workspace)) {
    return sendJson(res, 400, { ok: false, message: 'Invalid workspace ID (3-40 letters, numbers, _ or -)' });
  }

  const targetFile = resolveWorkspaceFile(workspace);

  if (req.method === 'GET') {
    if (!fs.existsSync(targetFile)) {
      return sendJson(res, 404, { ok: false, message: 'Workspace not initialized yet' });
    }
    try {
      const raw = fs.readFileSync(targetFile, 'utf8');
      const data = JSON.parse(raw);
      return sendJson(res, 200, {
        ok: true,
        revision: Number(data.revision || 1),
        updatedAt: Number(data.exportedAt || Date.now()),
        message: 'Workspace synced',
        data
      });
    } catch {
      return sendJson(res, 500, { ok: false, message: 'Failed to read workspace snapshot' });
    }
  }

  if (req.method === 'POST') {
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

        let currentRev = 0;
        if (fs.existsSync(targetFile)) {
          try {
            const existing = JSON.parse(fs.readFileSync(targetFile, 'utf8'));
            currentRev = Number(existing.revision || 0);
          } catch {}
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
        return sendJson(res, 400, { ok: false, message: 'Malformed JSON body' });
      }
    });
    return;
  }

  return sendJson(res, 405, { ok: false, message: 'Method not allowed. Use GET or POST.' });
});

server.listen(PORT, HOST, () => {
  console.log(`GST Billing Cloud Sync server listening on http://${HOST}:${PORT}/sync`);
});
