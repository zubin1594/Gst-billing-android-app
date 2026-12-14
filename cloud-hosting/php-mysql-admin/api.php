<?php
/**
 * Super Admin REST API Router for GST Billing Commercial PHP + MySQL Admin Panel.
 * Uses explicit `?route=...` actions with GET/POST so it works reliably on all
 * cPanel / Hostinger / Plesk shared hostings without ModSecurity PUT/DELETE blocks.
 */

require_once __DIR__ . '/db.php';

const GST_MAX_ADMIN_BYTES = 1048576; // 1 MB
const GST_ALLOWED_ROLES = ['ADMIN', 'MANAGER', 'USER'];
const GST_ALLOWED_STATUSES = ['ACTIVE', 'SUSPENDED', 'EXPIRED'];
const GST_ALLOWED_PLANS = ['TRIAL', 'STARTER', 'PRO', 'ENTERPRISE'];

try {
    $cfg = gst_load_config();
    $repo = new GstSqlRepo($cfg);
    $sessionSecret = $repo->getSessionSecret();
} catch (Throwable $e) {
    gst_send_json(500, ['ok' => false, 'message' => $e->getMessage()]);
}

$method = strtoupper((string) ($_SERVER['REQUEST_METHOD'] ?? 'GET'));
$route = trim((string) ($_GET['route'] ?? ''));

if ($method === 'OPTIONS') {
    gst_apply_security_headers();
    http_response_code(204);
    exit;
}

if ($route === 'health') {
    gst_send_json(200, [
        'ok' => true,
        'service' => 'gst-billing-php-mysql-admin',
        'driver' => 'mysql',
        'timestamp' => gst_now_ms(),
    ]);
}

// ---- Super Admin Auth Routes ----
if ($route === 'super_status' && $method === 'GET') {
    $sa = $repo->getSuperAdminConfig();
    gst_send_json(200, [
        'ok' => true,
        'needsClaim' => (bool) $sa['needsClaim'],
        'envConfigured' => (bool) $sa['envConfigured'],
        'driver' => 'mysql',
    ]);
}

if ($route === 'super_claim' && $method === 'POST') {
    if (!$repo->checkRateLimit('sa-claim:' . gst_get_client_ip())) {
        gst_send_json(429, ['ok' => false, 'message' => 'Too many attempts. Please wait 15 minutes.']);
    }
    $sa = $repo->getSuperAdminConfig();
    if (!$sa['needsClaim']) {
        gst_send_json(409, ['ok' => false, 'message' => 'Super Admin password is already configured. Please sign in.']);
    }
    $body = gst_read_json_body(GST_MAX_ADMIN_BYTES);
    $password = (string) ($body['password'] ?? '');
    if (strlen($password) < 8) {
        gst_send_json(400, ['ok' => false, 'message' => 'Super Admin password must be at least 8 characters.']);
    }
    $hashed = gst_hash_password_pbkdf2($password);
    $repo->setSystemSetting('super_admin_hash', $hashed['hashBase64']);
    $repo->setSystemSetting('super_admin_salt', $hashed['saltBase64']);
    $repo->addAuditLog('', 'super-admin', 'SUPER_ADMIN_CLAIMED', 'Initial Super Admin password created');

    $now = gst_now_ms();
    $token = gst_sign_token('sa1', [
        'scope' => 'super-admin',
        'iat' => $now,
        'exp' => $now + GST_SUPER_ADMIN_TOKEN_TTL_MS,
    ], $sessionSecret);

    gst_send_json(201, [
        'ok' => true,
        'token' => $token,
        'driver' => 'mysql',
        'message' => 'Super Admin password configured successfully.',
    ]);
}

if ($route === 'super_login' && $method === 'POST') {
    if (!$repo->checkRateLimit('sa-login:' . gst_get_client_ip())) {
        gst_send_json(429, ['ok' => false, 'message' => 'Too many login attempts. Please wait 15 minutes.']);
    }
    $sa = $repo->getSuperAdminConfig();
    if ($sa['needsClaim']) {
        gst_send_json(409, ['ok' => false, 'message' => 'Super Admin password is not set yet. Complete first-run setup.']);
    }
    $body = gst_read_json_body(GST_MAX_ADMIN_BYTES);
    $password = (string) ($body['password'] ?? '');
    if ($password === '') {
        gst_send_json(400, ['ok' => false, 'message' => 'Enter Super Admin password.']);
    }

    $valid = $sa['envConfigured']
        ? gst_timing_safe_string_eq($password, (string) $sa['envPass'])
        : gst_verify_password_pbkdf2($password, (string) $sa['storedHash'], (string) $sa['storedSalt']);

    if (!$valid) {
        gst_send_json(401, ['ok' => false, 'message' => 'Invalid Super Admin password.']);
    }

    $now = gst_now_ms();
    $token = gst_sign_token('sa1', [
        'scope' => 'super-admin',
        'iat' => $now,
        'exp' => $now + GST_SUPER_ADMIN_TOKEN_TTL_MS,
    ], $sessionSecret);

    gst_send_json(200, [
        'ok' => true,
        'token' => $token,
        'driver' => 'mysql',
        'message' => 'Signed in as Super Admin',
    ]);
}

// ---- Guard All Admin Management Routes ----
$token = gst_get_bearer_token();
$claims = gst_verify_token($token, 'sa1', $sessionSecret);
if (!$claims || ($claims['scope'] ?? '') !== 'super-admin') {
    gst_send_json(401, ['ok' => false, 'message' => 'Super Admin authentication required.']);
}

try {
    if ($route === 'overview' && $method === 'GET') {
        gst_send_json(200, ['ok' => true, 'overview' => $repo->getOverviewStats()]);
    }

    if ($route === 'audit_logs' && $method === 'GET') {
        $limit = (int) ($_GET['limit'] ?? 80);
        gst_send_json(200, ['ok' => true, 'logs' => $repo->listRecentAuditLogs($limit)]);
    }

    if ($route === 'companies' && $method === 'GET') {
        gst_send_json(200, ['ok' => true, 'companies' => $repo->listCompanies()]);
    }

    if ($route === 'company_create' && $method === 'POST') {
        $body = gst_read_json_body(GST_MAX_ADMIN_BYTES);
        $companyCode = gst_normalize_company_code((string) ($body['companyCode'] ?? ''));
        $companyName = trim((string) ($body['companyName'] ?? ''));

        if (!preg_match(GST_COMPANY_CODE_REGEX, $companyCode)) {
            gst_send_json(400, ['ok' => false, 'message' => 'Company Code must be 3–40 characters (letters, numbers, _ or -).']);
        }
        if (strlen($companyName) < 2) {
            gst_send_json(400, ['ok' => false, 'message' => 'Company Name is required.']);
        }
        if ($repo->getCompanyByCode($companyCode)) {
            gst_send_json(409, ['ok' => false, 'message' => 'Company Code "' . strtoupper($companyCode) . '" already exists.']);
        }

        $planName = strtoupper((string) ($body['planName'] ?? 'PRO'));
        if (!in_array($planName, GST_ALLOWED_PLANS, true)) $planName = 'PRO';
        $licenseStatus = strtoupper((string) ($body['licenseStatus'] ?? 'ACTIVE'));
        if (!in_array($licenseStatus, GST_ALLOWED_STATUSES, true)) $licenseStatus = 'ACTIVE';

        $initAdminUser = strtolower(preg_replace('/\s+/', '', trim((string) ($body['adminUsername'] ?? ''))));
        $initAdminPass = (string) ($body['adminPassword'] ?? '');
        $initAdminName = trim((string) ($body['adminDisplayName'] ?? ($body['ownerName'] ?? 'Company Admin')));
        if ($initAdminUser !== '' && strlen($initAdminUser) < 3) {
            gst_send_json(400, ['ok' => false, 'message' => 'Initial Admin username must be at least 3 characters.']);
        }
        if ($initAdminUser !== '' && strlen($initAdminPass) < 4) {
            gst_send_json(400, ['ok' => false, 'message' => 'Initial Admin password must be at least 4 characters.']);
        }

        $company = $repo->createCompany([
            'companyCode' => $companyCode,
            'companyName' => $companyName,
            'gstin' => $body['gstin'] ?? '',
            'ownerName' => $body['ownerName'] ?? '',
            'ownerPhone' => $body['ownerPhone'] ?? '',
            'ownerEmail' => $body['ownerEmail'] ?? '',
            'planName' => $planName,
            'licenseStatus' => $licenseStatus,
            'licenseExpiresAt' => (int) ($body['licenseExpiresAt'] ?? 0),
            'maxUsers' => (int) ($body['maxUsers'] ?? 10),
        ]);

        $createdAdmin = null;
        if ($initAdminUser !== '' && $initAdminPass !== '') {
            $createdAdmin = $repo->createOrUpdateCompanyUser($company['id'], [
                'displayName' => $initAdminName !== '' ? $initAdminName : 'Company Admin',
                'username' => $initAdminUser,
                'password' => $initAdminPass,
                'role' => 'ADMIN',
                'active' => true,
            ]);
        }

        $repo->addAuditLog(
            $company['id'],
            'super-admin',
            'COMPANY_CREATED',
            'Created ' . $company['company_name'] . ' (' . strtoupper($company['company_code']) . ') [' . $planName . ']'
        );

        $fresh = $repo->getCompanyById($company['id']);
        $fresh['user_count'] = $createdAdmin ? 1 : 0;
        $fresh['bill_count'] = 0;
        $fresh['total_billed'] = 0;

        gst_send_json(201, [
            'ok' => true,
            'company' => $repo->sanitizeCompany($fresh),
            'initialAdmin' => $createdAdmin ? $repo->sanitizeUserForAdmin($createdAdmin) : null,
        ]);
    }

    // Company-scoped routes
    $companyId = trim((string) ($_GET['id'] ?? ''));
    if ($companyId === '') {
        gst_send_json(404, ['ok' => false, 'message' => 'Unknown API route or missing company ID.']);
    }
    $company = $repo->getCompanyById($companyId);
    if (!$company) {
        gst_send_json(404, ['ok' => false, 'message' => 'Company not found.']);
    }

    if ($route === 'company_update' && ($method === 'POST' || $method === 'PUT')) {
        $body = gst_read_json_body(GST_MAX_ADMIN_BYTES);
        $updates = [];
        if (array_key_exists('companyName', $body)) {
            if (strlen(trim((string) $body['companyName'])) < 2) {
                gst_send_json(400, ['ok' => false, 'message' => 'Company Name must be at least 2 characters.']);
            }
            $updates['companyName'] = $body['companyName'];
        }
        foreach (['gstin', 'ownerName', 'ownerPhone', 'ownerEmail', 'licenseExpiresAt', 'maxUsers'] as $f) {
            if (array_key_exists($f, $body)) $updates[$f] = $body[$f];
        }
        if (array_key_exists('planName', $body)) {
            $p = strtoupper((string) $body['planName']);
            if (!in_array($p, GST_ALLOWED_PLANS, true)) {
                gst_send_json(400, ['ok' => false, 'message' => 'Invalid plan name.']);
            }
            $updates['planName'] = $p;
        }
        if (array_key_exists('licenseStatus', $body)) {
            $s = strtoupper((string) $body['licenseStatus']);
            if (!in_array($s, GST_ALLOWED_STATUSES, true)) {
                gst_send_json(400, ['ok' => false, 'message' => 'Invalid license status.']);
            }
            $updates['licenseStatus'] = $s;
        }

        $updated = $repo->updateCompany($companyId, $updates);
        $repo->addAuditLog(
            $companyId,
            'super-admin',
            'COMPANY_UPDATED',
            'Updated ' . $updated['company_name'] . ' (' . $updated['license_status'] . ', ' . $updated['plan_name'] . ', max ' . $updated['max_users'] . ' users)'
        );
        gst_send_json(200, ['ok' => true, 'company' => $repo->sanitizeCompany($updated)]);
    }

    if ($route === 'company_delete' && ($method === 'POST' || $method === 'DELETE')) {
        $repo->deleteCompany($companyId);
        $repo->addAuditLog(
            $companyId,
            'super-admin',
            'COMPANY_DELETED',
            'Deleted ' . $company['company_name'] . ' (' . strtoupper($company['company_code']) . ')'
        );
        gst_send_json(200, ['ok' => true, 'message' => 'Company deleted.']);
    }

    if ($route === 'company_users' && $method === 'GET') {
        $rows = $repo->listCompanyUsers($companyId, false);
        gst_send_json(200, ['ok' => true, 'users' => array_map([$repo, 'sanitizeUserForAdmin'], $rows)]);
    }

    if ($route === 'user_create' && $method === 'POST') {
        $body = gst_read_json_body(GST_MAX_ADMIN_BYTES);
        $role = strtoupper((string) ($body['role'] ?? 'USER'));
        if (!in_array($role, GST_ALLOWED_ROLES, true)) {
            gst_send_json(400, ['ok' => false, 'message' => 'Role must be ADMIN, MANAGER, or USER.']);
        }
        $saved = $repo->createOrUpdateCompanyUser($companyId, [
            'displayName' => $body['displayName'] ?? ($body['username'] ?? ''),
            'username' => $body['username'] ?? '',
            'password' => $body['password'] ?? '',
            'role' => $role,
            'aadharNumber' => $body['aadharNumber'] ?? '',
            'active' => !isset($body['active']) || (bool) $body['active'],
        ]);
        $repo->addAuditLog(
            $companyId,
            'super-admin',
            'USER_CREATED',
            'Added ' . $saved['username'] . ' (' . gst_role_label($saved['role']) . ') to ' . strtoupper($company['company_code'])
        );
        gst_send_json(201, ['ok' => true, 'user' => $repo->sanitizeUserForAdmin($saved)]);
    }

    if ($route === 'user_update' && ($method === 'POST' || $method === 'PUT')) {
        $userId = trim((string) ($_GET['userId'] ?? ''));
        $existingUser = $userId !== '' ? $repo->findUserById($companyId, $userId) : null;
        if (!$existingUser) {
            gst_send_json(404, ['ok' => false, 'message' => 'User not found in this company.']);
        }
        $body = gst_read_json_body(GST_MAX_ADMIN_BYTES);
        $role = isset($body['role']) ? strtoupper((string) $body['role']) : strtoupper((string) $existingUser['role']);
        if (!in_array($role, GST_ALLOWED_ROLES, true)) {
            gst_send_json(400, ['ok' => false, 'message' => 'Invalid role.']);
        }
        $saved = $repo->createOrUpdateCompanyUser($companyId, [
            'id' => $userId,
            'displayName' => array_key_exists('displayName', $body) ? $body['displayName'] : $existingUser['display_name'],
            'username' => array_key_exists('username', $body) ? $body['username'] : $existingUser['username'],
            'password' => (string) ($body['password'] ?? ''),
            'role' => $role,
            'aadharNumber' => array_key_exists('aadharNumber', $body) ? $body['aadharNumber'] : $existingUser['aadhar_number'],
            'active' => array_key_exists('active', $body) ? (bool) $body['active'] : (((int) $existingUser['active']) !== 0),
        ]);
        $repo->addAuditLog(
            $companyId,
            'super-admin',
            'USER_UPDATED',
            'Updated ' . $saved['username'] . ' (' . gst_role_label($saved['role']) . ', ' . (((int) $saved['active']) !== 0 ? 'Active' : 'Disabled') . ')'
        );
        gst_send_json(200, ['ok' => true, 'user' => $repo->sanitizeUserForAdmin($saved)]);
    }

    if ($route === 'user_delete' && ($method === 'POST' || $method === 'DELETE')) {
        $userId = trim((string) ($_GET['userId'] ?? ''));
        $existingUser = $userId !== '' ? $repo->findUserById($companyId, $userId) : null;
        if (!$existingUser) {
            gst_send_json(404, ['ok' => false, 'message' => 'User not found.']);
        }
        $repo->deleteCompanyUser($companyId, $userId);
        $repo->addAuditLog(
            $companyId,
            'super-admin',
            'USER_DELETED',
            'Removed ' . $existingUser['username'] . ' from ' . strtoupper($company['company_code'])
        );
        gst_send_json(200, ['ok' => true, 'message' => 'User removed and synced.']);
    }

    if ($route === 'company_bills' && $method === 'GET') {
        $limit = (int) ($_GET['limit'] ?? 150);
        gst_send_json(200, ['ok' => true, 'bills' => $repo->getCompanyBills($companyId, $limit)]);
    }

    if ($route === 'company_stats' && $method === 'GET') {
        gst_send_json(200, ['ok' => true, 'stats' => $repo->getCompanyStats($companyId)]);
    }

    gst_send_json(404, ['ok' => false, 'message' => 'API route not found.']);
} catch (InvalidArgumentException $e) {
    gst_send_json(400, ['ok' => false, 'message' => $e->getMessage()]);
} catch (Throwable $e) {
    gst_send_json(500, ['ok' => false, 'message' => 'Server error while processing request.']);
}
