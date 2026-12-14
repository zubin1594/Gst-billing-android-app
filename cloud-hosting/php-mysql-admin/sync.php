<?php
/**
 * Mobile App Login & Real-Time Multi-Tenant MySQL Sync Endpoint.
 *
 * Compatible directly with the GST Billing Android app:
 * - POST sync.php?action=login&workspace=<COMPANY_CODE>  -> Verify license + PBKDF2 password, return signed token + live MySQL data
 * - GET  sync.php?workspace=<COMPANY_CODE>               -> Pull latest company bundle from MySQL
 * - POST sync.php?workspace=<COMPANY_CODE>               -> Push & merge mobile changes (bills, clients, products, etc.) into MySQL
 */

require_once __DIR__ . '/db.php';

try {
    $cfg = gst_load_config();
    $repo = new GstSqlRepo($cfg);
    $sessionSecret = $repo->getSessionSecret();
    $maxSyncBytes = (int) ($cfg['MAX_PAYLOAD_BYTES'] ?? (10 * 1024 * 1024));
    $masterSyncKey = trim((string) ($cfg['SYNC_API_KEY'] ?? ''));
} catch (Throwable $e) {
    gst_send_json(500, ['ok' => false, 'message' => $e->getMessage()]);
}

$method = strtoupper((string) ($_SERVER['REQUEST_METHOD'] ?? 'GET'));
$action = strtolower(trim((string) ($_GET['action'] ?? '')));

if ($method === 'OPTIONS') {
    gst_apply_security_headers();
    http_response_code(204);
    exit;
}

// Resolve Company Code (workspace)
$rawWorkspace = (string) ($_GET['workspace'] ?? ($_SERVER['HTTP_X_SYNC_WORKSPACE'] ?? ''));

// ---- 1. MOBILE LOGIN (Admin / Manager / Staff) ----
if ($method === 'POST' && $action === 'login') {
    if (!$repo->checkRateLimit('mobile-login:' . gst_get_client_ip())) {
        gst_send_json(429, ['ok' => false, 'message' => 'Too many login attempts. Please wait 15 minutes and try again.']);
    }

    $body = gst_read_json_body(1048576);
    if (trim($rawWorkspace) === '') {
        $rawWorkspace = (string) ($body['companyCode'] ?? ($body['workspace'] ?? ''));
    }
    $companyCode = gst_normalize_company_code($rawWorkspace);

    if (!preg_match(GST_COMPANY_CODE_REGEX, $companyCode)) {
        gst_send_json(400, ['ok' => false, 'message' => 'Invalid Company Code format (use 3–40 letters, numbers, _ or -).']);
    }

    $username = strtolower(trim((string) ($body['username'] ?? '')));
    $password = (string) ($body['password'] ?? '');
    $expectedRole = strtoupper(trim((string) ($body['role'] ?? '')));

    if ($username === '' || $password === '') {
        gst_send_json(400, ['ok' => false, 'message' => 'Enter both Username and Password.']);
    }

    $company = $repo->getCompanyByCode($companyCode);
    if (!$company) {
        gst_send_json(404, [
            'ok' => false,
            'message' => 'Company Code "' . strtoupper($companyCode) . '" not found. Ask your Admin for the correct code.',
        ]);
    }

    $licenseErr = $repo->checkCompanyLicense($company);
    if ($licenseErr !== null) {
        gst_send_json(403, ['ok' => false, 'message' => $licenseErr]);
    }

    $userRow = $repo->findUserByUsername($company['id'], $username);
    if (!$userRow) {
        gst_send_json(401, ['ok' => false, 'message' => 'Invalid username or password.']);
    }

    if (((int) $userRow['active']) === 0) {
        gst_send_json(403, ['ok' => false, 'message' => 'This account is disabled. Contact your Company Admin.']);
    }

    if (!gst_verify_password_pbkdf2($password, (string) $userRow['password_hash'], (string) $userRow['password_salt'])) {
        gst_send_json(401, ['ok' => false, 'message' => 'Invalid username or password.']);
    }

    $userRole = strtoupper((string) ($userRow['role'] ?? 'USER'));
    if ($expectedRole !== '' && in_array($expectedRole, ['ADMIN', 'MANAGER', 'USER'], true) && $userRole !== $expectedRole) {
        gst_send_json(403, [
            'ok' => false,
            'message' => 'This account is registered as ' . gst_role_label($userRole) . ', not ' . gst_role_label($expectedRole) . '. Switch role tab and try again.',
        ]);
    }

    $now = gst_now_ms();
    $token = gst_sign_token('gst1', [
        'cid' => $company['id'],
        'ws' => $company['company_code'],
        'uid' => $userRow['id'],
        'u' => $userRow['username'],
        'role' => $userRole,
        'iat' => $now,
        'exp' => $now + GST_MOBILE_TOKEN_TTL_MS,
    ], $sessionSecret);

    $bundle = $repo->buildCompanyBundle($company['id'], $userRole, $userRow['id']);
    $repo->addAuditLog(
        $company['id'],
        $userRow['username'] . ' (' . gst_role_label($userRole) . ')',
        'MOBILE_LOGIN',
        'Signed in to ' . strtoupper($company['company_code'])
    );

    gst_send_json(200, [
        'ok' => true,
        'token' => $token,
        'workspace' => $company['company_code'],
        'companyName' => $company['company_name'],
        'user' => [
            'id' => $userRow['id'],
            'username' => $userRow['username'],
            'displayName' => $userRow['display_name'],
            'role' => $userRole,
        ],
        'revision' => (int) ($company['sync_revision'] ?? 1),
        'updatedAt' => (int) ($company['last_synced_at'] ?: $now),
        'message' => 'Signed in to ' . $company['company_name'] . ' as ' . $userRow['display_name'],
        'data' => $bundle,
    ]);
}

// ---- 2. AUTHENTICATE SYNC CALL (GET / POST) ----
$companyCode = gst_normalize_company_code($rawWorkspace);
if (!preg_match(GST_COMPANY_CODE_REGEX, $companyCode)) {
    gst_send_json(400, ['ok' => false, 'message' => 'Invalid Company Code.']);
}

$company = $repo->getCompanyByCode($companyCode);
if (!$company) {
    gst_send_json(404, ['ok' => false, 'message' => 'Company Code "' . strtoupper($companyCode) . '" not found.']);
}

$licenseErr = $repo->checkCompanyLicense($company);
if ($licenseErr !== null) {
    gst_send_json(403, ['ok' => false, 'message' => $licenseErr]);
}

$token = gst_get_bearer_token();
if ($token === '') {
    gst_send_json(401, ['ok' => false, 'message' => 'Authorization token missing. Please sign in again.']);
}

$ctx = null;
if (strpos($token, 'gst1.') === 0) {
    $claims = gst_verify_token($token, 'gst1', $sessionSecret);
    if (!$claims || ($claims['cid'] ?? '') !== $company['id'] || ($claims['ws'] ?? '') !== $company['company_code']) {
        gst_send_json(401, ['ok' => false, 'message' => 'Session expired or invalid for this company. Please sign in again.']);
    }
    $userRow = $repo->findUserById($company['id'], (string) ($claims['uid'] ?? ''));
    if (!$userRow || ((int) $userRow['active']) === 0) {
        gst_send_json(403, ['ok' => false, 'message' => 'Your account has been disabled or removed by Admin.']);
    }
    $ctx = [
        'role' => strtoupper((string) ($userRow['role'] ?? 'USER')),
        'userId' => (string) $userRow['id'],
        'username' => (string) $userRow['username'],
    ];
} elseif ($masterSyncKey !== '' && gst_timing_safe_string_eq($token, $masterSyncKey)) {
    $ctx = [
        'role' => 'ADMIN',
        'userId' => '',
        'username' => 'master-sync-key',
    ];
} else {
    gst_send_json(401, ['ok' => false, 'message' => 'Invalid session token. Please sign in again.']);
}

// ---- 3. PULL SNAPSHOT (GET) ----
if ($method === 'GET') {
    $bundle = $repo->buildCompanyBundle($company['id'], $ctx['role'], $ctx['userId']);
    gst_send_json(200, [
        'ok' => true,
        'revision' => (int) ($company['sync_revision'] ?? 1),
        'updatedAt' => (int) ($company['last_synced_at'] ?: $company['updated_at'] ?: gst_now_ms()),
        'message' => 'Synced ' . $company['company_name'],
        'data' => $bundle,
    ]);
}

// ---- 4. PUSH & MERGE SNAPSHOT (POST) ----
if ($method === 'POST') {
    $payload = gst_read_json_body($maxSyncBytes);
    try {
        $result = $repo->mergeAndSaveCompanyBundle($company['id'], $payload, $ctx['role'], $ctx['username']);
        $billCount = isset($payload['bills']) && is_array($payload['bills']) ? count($payload['bills']) : 0;
        $repo->addAuditLog(
            $company['id'],
            $ctx['username'] . ' (' . gst_role_label($ctx['role']) . ')',
            'SYNC_PUSH',
            'Rev #' . $result['revision'] . ' (' . $billCount . ' bills)'
        );
        gst_send_json(200, [
            'ok' => true,
            'revision' => $result['revision'],
            'updatedAt' => $result['updatedAt'],
            'message' => 'Synced rev #' . $result['revision'],
        ]);
    } catch (Throwable $e) {
        gst_send_json(500, ['ok' => false, 'message' => 'Failed to save synced company data.']);
    }
}

gst_send_json(405, ['ok' => false, 'message' => 'Method not allowed.']);
