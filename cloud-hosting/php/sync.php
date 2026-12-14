<?php
declare(strict_types=1);

/**
 * Self-Hosted Multi-User Cloud Sync & Auth API (PHP 8.0+) for GST Billing CRM Android App.
 *
 * Upload this folder's files to your web hosting (e.g. /public_html/gst-sync/):
 *   1. sync.php
 *   2. .htaccess
 *   3. Rename config.sample.php -> config.php and set a strong SYNC_API_KEY
 *
 * Supports:
 * - POST sync.php?action=login&workspace=<id>  (Admin / Manager / Staff username + password login)
 * - GET  sync.php?workspace=<id>               (Pull synced workspace using master key or signed session token)
 * - POST sync.php?workspace=<id>               (Push merged workspace; protects users[] for non-Admin tokens)
 */

header('Content-Type: application/json; charset=utf-8');
header('X-Content-Type-Options: nosniff');
header('Cache-Control: no-store, no-cache, must-revalidate');

function respond(int $status, array $payload): never {
    http_response_code($status);
    echo json_encode($payload, JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE);
    exit;
}

function base64url_encode(string $data): string {
    return rtrim(strtr(base64_encode($data), '+/', '-_'), '=');
}

function base64url_decode_str(string $data): string|false {
    $pad = strlen($data) % 4;
    if ($pad > 0) {
        $data .= str_repeat('=', 4 - $pad);
    }
    return base64_decode(strtr($data, '-_', '+/'), true);
}

function sign_session_token(array $payload, string $secret): string {
    $encoded = base64url_encode((string)json_encode($payload, JSON_UNESCAPED_SLASHES));
    $input = 'gst1.' . $encoded;
    $sig = hash_hmac('sha256', $input, $secret, true);
    return $input . '.' . base64url_encode($sig);
}

function verify_session_token(string $token, string $expectedWorkspace, string $secret): ?array {
    if (!str_starts_with($token, 'gst1.')) {
        return null;
    }
    $parts = explode('.', $token);
    if (count($parts) !== 3 || $parts[0] !== 'gst1') {
        return null;
    }
    $input = 'gst1.' . $parts[1];
    $expectedSig = base64url_encode(hash_hmac('sha256', $input, $secret, true));
    if (!hash_equals($expectedSig, $parts[2])) {
        return null;
    }
    $rawPayload = base64url_decode_str($parts[1]);
    if ($rawPayload === false) {
        return null;
    }
    $payload = json_decode($rawPayload, true);
    if (!is_array($payload)) {
        return null;
    }
    if (($payload['ws'] ?? '') !== $expectedWorkspace) {
        return null;
    }
    $nowMs = (int)(microtime(true) * 1000);
    if (!isset($payload['exp']) || $nowMs > (int)$payload['exp']) {
        return null;
    }
    if (empty($payload['uid']) || empty($payload['role'])) {
        return null;
    }
    return $payload;
}

function verify_pbkdf2_password(string $plainPassword, string $expectedHashBase64, string $saltBase64): bool {
    if ($expectedHashBase64 === '' || $saltBase64 === '') {
        return false;
    }
    $salt = base64_decode($saltBase64, true);
    $expected = base64_decode($expectedHashBase64, true);
    if ($salt === false || $expected === false) {
        return false;
    }
    $actual = hash_pbkdf2('sha256', $plainPassword, $salt, 100000, 32, true);
    return hash_equals($expected, $actual);
}

function sanitize_snapshot_for_role(array $snapshot, string $role, string $callerUserId): array {
    if ($role === 'ADMIN') {
        return $snapshot;
    }
    if (isset($snapshot['users']) && is_array($snapshot['users'])) {
        foreach ($snapshot['users'] as &$u) {
            if (is_array($u) && (($u['id'] ?? '') !== $callerUserId)) {
                $u['passwordHash'] = '';
                $u['passwordSalt'] = '';
            }
        }
        unset($u);
    }
    return $snapshot;
}

function role_display_name(string $role): string {
    return match ($role) {
        'ADMIN' => 'Admin / Owner',
        'MANAGER' => 'Manager',
        default => 'Staff User',
    };
}

$configFile = __DIR__ . '/config.php';
if (!is_file($configFile)) {
    respond(500, ['ok' => false, 'message' => 'Server not configured: copy config.sample.php to config.php and set SYNC_API_KEY.']);
}
require_once $configFile;

if (!defined('SYNC_API_KEY') || !is_string(SYNC_API_KEY) || strlen(trim(SYNC_API_KEY)) < 12) {
    respond(500, ['ok' => false, 'message' => 'SYNC_API_KEY in config.php must be at least 12 characters.']);
}

$masterSecret = trim(SYNC_API_KEY);
$maxBytes = defined('MAX_PAYLOAD_BYTES') ? (int) MAX_PAYLOAD_BYTES : (10 * 1024 * 1024);
$sessionTtlMs = 30 * 24 * 60 * 60 * 1000;

// Validate workspace ID strictly to prevent path traversal
$workspace = $_GET['workspace'] ?? $_SERVER['HTTP_X_SYNC_WORKSPACE'] ?? 'default-workspace';
$workspace = trim((string)$workspace);
if (!preg_match('/^[a-zA-Z0-9_-]{3,40}$/', $workspace)) {
    respond(400, ['ok' => false, 'message' => 'Invalid workspace ID. Use 3-40 letters, numbers, _ or -.']);
}

$dataDir = __DIR__ . '/data';
if (!is_dir($dataDir) && !mkdir($dataDir, 0750, true)) {
    respond(500, ['ok' => false, 'message' => 'Failed to create data directory. Check folder permissions.']);
}

$realDataDir = realpath($dataDir);
if ($realDataDir === false) {
    respond(500, ['ok' => false, 'message' => 'Data directory unavailable.']);
}

$targetFile = $realDataDir . DIRECTORY_SEPARATOR . basename($workspace) . '.json';
$lockFile = $realDataDir . DIRECTORY_SEPARATOR . basename($workspace) . '.lock';
$method = strtoupper($_SERVER['REQUEST_METHOD'] ?? 'GET');
$action = strtolower(trim((string)($_GET['action'] ?? '')));

// Helper to load existing workspace snapshot under shared lock
$readSnapshot = function () use ($targetFile, $lockFile): ?array {
    if (!is_file($targetFile)) {
        return null;
    }
    $fp = fopen($lockFile, 'c+');
    if ($fp === false) {
        return null;
    }
    flock($fp, LOCK_SH);
    $raw = file_get_contents($targetFile);
    flock($fp, LOCK_UN);
    fclose($fp);
    $decoded = is_string($raw) ? json_decode($raw, true) : null;
    return is_array($decoded) ? $decoded : null;
};

// ---- Team / Admin Credential Login (?action=login) ----
if ($action === 'login') {
    if ($method !== 'POST') {
        respond(405, ['ok' => false, 'message' => 'Use POST for login.']);
    }

    // Simple file-backed brute-force rate limit (10 failed attempts / 15 min per IP + workspace)
    $clientIp = (string)($_SERVER['REMOTE_ADDR'] ?? 'unknown');
    $rateFile = $realDataDir . DIRECTORY_SEPARATOR . '.rl_' . hash('sha256', $clientIp . '::' . $workspace) . '.json';
    $nowSec = time();
    $rateState = ['count' => 0, 'resetAt' => $nowSec + 900];
    if (is_file($rateFile)) {
        $rlDecoded = json_decode((string)file_get_contents($rateFile), true);
        if (is_array($rlDecoded) && (int)($rlDecoded['resetAt'] ?? 0) > $nowSec) {
            $rateState = $rlDecoded;
        }
    }
    if ((int)$rateState['count'] >= 10) {
        respond(429, ['ok' => false, 'message' => 'Too many failed login attempts. Please wait 15 minutes and try again.']);
    }

    $rawBody = file_get_contents('php://input', false, null, 0, 65536);
    $body = is_string($rawBody) ? json_decode($rawBody, true) : null;
    if (!is_array($body)) {
        respond(400, ['ok' => false, 'message' => 'Invalid JSON request body.']);
    }

    $username = strtolower(trim((string)($body['username'] ?? '')));
    $password = (string)($body['password'] ?? '');
    $requestedRole = strtoupper(trim((string)($body['role'] ?? '')));

    if ($username === '' || $password === '') {
        respond(400, ['ok' => false, 'message' => 'Username and password are required.']);
    }

    $snapshot = $readSnapshot();
    if ($snapshot === null || !isset($snapshot['users']) || !is_array($snapshot['users']) || count($snapshot['users']) === 0) {
        respond(404, ['ok' => false, 'message' => 'Workspace not found on server. Ask Admin to enable Cloud Sync and tap Sync Now first.']);
    }

    $matchedUser = null;
    foreach ($snapshot['users'] as $u) {
        if (is_array($u) && strtolower(trim((string)($u['username'] ?? ''))) === $username) {
            $matchedUser = $u;
            break;
        }
    }

    $recordFailure = function () use ($rateFile, &$rateState): void {
        $rateState['count'] = (int)$rateState['count'] + 1;
        @file_put_contents($rateFile, json_encode($rateState), LOCK_EX);
    };

    if ($matchedUser === null) {
        $recordFailure();
        respond(401, ['ok' => false, 'message' => 'Invalid username or password.']);
    }

    if (isset($matchedUser['active']) && $matchedUser['active'] === false) {
        respond(403, ['ok' => false, 'message' => 'This account has been disabled by Admin.']);
    }

    $hash = (string)($matchedUser['passwordHash'] ?? '');
    $salt = (string)($matchedUser['passwordSalt'] ?? '');
    if ($hash === '' || $salt === '') {
        respond(403, ['ok' => false, 'message' => 'Password is not set on this account. Ask Admin to set a password in Team & Users.']);
    }

    if (!verify_pbkdf2_password($password, $hash, $salt)) {
        $recordFailure();
        respond(401, ['ok' => false, 'message' => 'Invalid username or password.']);
    }

    $actualRole = strtoupper((string)($matchedUser['role'] ?? 'USER'));
    if ($requestedRole !== '' && in_array($requestedRole, ['ADMIN', 'MANAGER', 'USER'], true) && $actualRole !== $requestedRole) {
        respond(403, [
            'ok' => false,
            'message' => 'This account is registered as ' . role_display_name($actualRole) . ', not ' . role_display_name($requestedRole) . '. Please choose the ' . role_display_name($actualRole) . ' tab.',
        ]);
    }

    @unlink($rateFile);

    $nowMs = (int)(microtime(true) * 1000);
    $userId = (string)($matchedUser['id'] ?? '');
    $displayName = (string)($matchedUser['displayName'] ?? $username);
    $sessionToken = sign_session_token([
        'ws' => $workspace,
        'uid' => $userId,
        'u' => (string)($matchedUser['username'] ?? $username),
        'role' => $actualRole,
        'iat' => $nowMs,
        'exp' => $nowMs + $sessionTtlMs,
    ], $masterSecret);

    $sanitized = sanitize_snapshot_for_role($snapshot, $actualRole, $userId);

    respond(200, [
        'ok' => true,
        'token' => $sessionToken,
        'workspace' => $workspace,
        'user' => [
            'id' => $userId,
            'username' => (string)($matchedUser['username'] ?? $username),
            'displayName' => $displayName,
            'role' => $actualRole,
        ],
        'revision' => (int)($snapshot['revision'] ?? 1),
        'updatedAt' => (int)($snapshot['exportedAt'] ?? $nowMs),
        'message' => 'Signed in as ' . $displayName . ' (' . role_display_name($actualRole) . ')',
        'data' => $sanitized,
    ]);
}

// ---- Authenticate Sync Requests (Master SYNC_API_KEY or Signed Session Token) ----
$authHeader = $_SERVER['HTTP_AUTHORIZATION']
    ?? $_SERVER['REDIRECT_HTTP_AUTHORIZATION']
    ?? '';
if ($authHeader === '' && function_exists('apache_request_headers')) {
    $headers = apache_request_headers();
    foreach ($headers as $k => $v) {
        if (strtolower((string)$k) === 'authorization') {
            $authHeader = (string)$v;
            break;
        }
    }
}

if (!preg_match('/^Bearer\s+(\S+)$/i', trim($authHeader), $matches)) {
    respond(401, ['ok' => false, 'message' => 'Missing Bearer authorization token.']);
}

$providedToken = $matches[1];
$existingSnapshot = $readSnapshot();
$callerRole = 'ADMIN';
$callerUserId = '';

if (!hash_equals($masterSecret, $providedToken)) {
    $session = verify_session_token($providedToken, $workspace, $masterSecret);
    if ($session === null) {
        respond(403, ['ok' => false, 'message' => 'Invalid or expired session token. Please sign in again.']);
    }
    $callerRole = strtoupper((string)$session['role']);
    $callerUserId = (string)$session['uid'];

    if ($existingSnapshot !== null && isset($existingSnapshot['users']) && is_array($existingSnapshot['users'])) {
        $liveUser = null;
        foreach ($existingSnapshot['users'] as $u) {
            if (is_array($u) && (($u['id'] ?? '') === $callerUserId)) {
                $liveUser = $u;
                break;
            }
        }
        if ($liveUser === null || (isset($liveUser['active']) && $liveUser['active'] === false)) {
            respond(403, ['ok' => false, 'message' => 'Your account has been disabled or removed by Admin.']);
        }
        $callerRole = strtoupper((string)($liveUser['role'] ?? $callerRole));
    }
}

if ($method === 'GET') {
    if ($existingSnapshot === null) {
        respond(404, ['ok' => false, 'message' => 'Workspace not initialized yet.']);
    }
    $sanitized = sanitize_snapshot_for_role($existingSnapshot, $callerRole, $callerUserId);

    respond(200, [
        'ok' => true,
        'revision' => (int)($existingSnapshot['revision'] ?? 1),
        'updatedAt' => (int)($existingSnapshot['exportedAt'] ?? (time() * 1000)),
        'message' => 'Workspace synced',
        'data' => $sanitized,
    ]);
}

if ($method === 'POST') {
    $contentLength = (int)($_SERVER['CONTENT_LENGTH'] ?? 0);
    if ($contentLength > $maxBytes) {
        respond(413, ['ok' => false, 'message' => 'Payload exceeds maximum allowed size.']);
    }

    $rawBody = file_get_contents('php://input', false, null, 0, $maxBytes + 1);
    if (!is_string($rawBody) || $rawBody === '') {
        respond(400, ['ok' => false, 'message' => 'Empty request body.']);
    }
    if (strlen($rawBody) > $maxBytes) {
        respond(413, ['ok' => false, 'message' => 'Payload exceeds maximum allowed size.']);
    }

    $payload = json_decode($rawBody, true);
    if (!is_array($payload)) {
        respond(400, ['ok' => false, 'message' => 'Invalid JSON payload.']);
    }

    $fp = fopen($lockFile, 'c+');
    if ($fp === false) {
        respond(500, ['ok' => false, 'message' => 'Could not acquire write lock.']);
    }
    flock($fp, LOCK_EX);

    $currentRev = 0;
    $existing = null;
    if (is_file($targetFile)) {
        $existingRaw = file_get_contents($targetFile);
        $decodedExisting = is_string($existingRaw) ? json_decode($existingRaw, true) : null;
        if (is_array($decodedExisting)) {
            $existing = $decodedExisting;
            $currentRev = (int)($existing['revision'] ?? 0);
        }
    }

    // Protect authoritative user accounts when non-Admin (Manager/Staff) pushes billing changes
    if ($callerRole !== 'ADMIN' && is_array($existing)) {
        if (isset($existing['users']) && is_array($existing['users'])) {
            $payload['users'] = $existing['users'];
        }
        $incomingDeleted = (isset($payload['deletedIds']) && is_array($payload['deletedIds'])) ? $payload['deletedIds'] : [];
        foreach (array_keys($incomingDeleted) as $k) {
            if (str_starts_with((string)$k, 'user:')) {
                unset($incomingDeleted[$k]);
            }
        }
        if (isset($existing['deletedIds']) && is_array($existing['deletedIds'])) {
            foreach ($existing['deletedIds'] as $k => $v) {
                if (str_starts_with((string)$k, 'user:')) {
                    $incomingDeleted[$k] = $v;
                }
            }
        }
        $payload['deletedIds'] = $incomingDeleted;
    }

    $incomingRev = (int)($payload['revision'] ?? 0);
    $nextRev = max($currentRev + 1, $incomingRev, 1);
    $payload['revision'] = $nextRev;
    $payload['exportedAt'] = (int)(microtime(true) * 1000);

    $encoded = json_encode($payload, JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE);
    if (!is_string($encoded)) {
        flock($fp, LOCK_UN);
        fclose($fp);
        respond(500, ['ok' => false, 'message' => 'Failed to encode JSON.']);
    }

    // Atomic temp-file write
    $tmpFile = $targetFile . '.tmp.' . bin2hex(random_bytes(4));
    $written = file_put_contents($tmpFile, $encoded, LOCK_EX);
    if ($written === false || !rename($tmpFile, $targetFile)) {
        @unlink($tmpFile);
        flock($fp, LOCK_UN);
        fclose($fp);
        respond(500, ['ok' => false, 'message' => 'Failed to save workspace snapshot.']);
    }

    flock($fp, LOCK_UN);
    fclose($fp);

    respond(200, [
        'ok' => true,
        'revision' => $nextRev,
        'updatedAt' => $payload['exportedAt'],
        'message' => 'Synced rev #' . $nextRev,
    ]);
}

respond(405, ['ok' => false, 'message' => 'Method not allowed. Use GET or POST.']);
