<?php
declare(strict_types=1);

/**
 * Self-Hosted Cloud Sync API (PHP 8.0+) for GST Billing CRM Android App.
 *
 * Upload this folder's files to your web hosting (e.g. /public_html/gst-sync/):
 *   1. sync.php
 *   2. .htaccess
 *   3. Rename config.sample.php -> config.php and set a strong SYNC_API_KEY
 */

header('Content-Type: application/json; charset=utf-8');
header('X-Content-Type-Options: nosniff');
header('Cache-Control: no-store, no-cache, must-revalidate');

function respond(int $status, array $payload): never {
    http_response_code($status);
    echo json_encode($payload, JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE);
    exit;
}

$configFile = __DIR__ . '/config.php';
if (!is_file($configFile)) {
    respond(500, ['ok' => false, 'message' => 'Server not configured: copy config.sample.php to config.php and set SYNC_API_KEY.']);
}
require_once $configFile;

if (!defined('SYNC_API_KEY') || !is_string(SYNC_API_KEY) || strlen(trim(SYNC_API_KEY)) < 12) {
    respond(500, ['ok' => false, 'message' => 'SYNC_API_KEY in config.php must be at least 12 characters.']);
}

$maxBytes = defined('MAX_PAYLOAD_BYTES') ? (int) MAX_PAYLOAD_BYTES : (10 * 1024 * 1024);

// Extract Bearer token (supports Apache, Nginx, LiteSpeed, CGI/FastCGI)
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
if (!hash_equals(trim(SYNC_API_KEY), $providedToken)) {
    respond(403, ['ok' => false, 'message' => 'Invalid API key.']);
}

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

if ($method === 'GET') {
    if (!is_file($targetFile)) {
        respond(404, ['ok' => false, 'message' => 'Workspace not initialized yet.']);
    }
    $fp = fopen($lockFile, 'c+');
    if ($fp === false) {
        respond(500, ['ok' => false, 'message' => 'Could not acquire read lock.']);
    }
    flock($fp, LOCK_SH);
    $raw = file_get_contents($targetFile);
    flock($fp, LOCK_UN);
    fclose($fp);

    $decoded = is_string($raw) ? json_decode($raw, true) : null;
    if (!is_array($decoded)) {
        respond(500, ['ok' => false, 'message' => 'Stored workspace data is corrupted.']);
    }

    respond(200, [
        'ok' => true,
        'revision' => (int)($decoded['revision'] ?? 1),
        'updatedAt' => (int)($decoded['exportedAt'] ?? (time() * 1000)),
        'message' => 'Workspace synced',
        'data' => $decoded,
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
    if (is_file($targetFile)) {
        $existingRaw = file_get_contents($targetFile);
        $existing = is_string($existingRaw) ? json_decode($existingRaw, true) : null;
        if (is_array($existing)) {
            $currentRev = (int)($existing['revision'] ?? 0);
        }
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
