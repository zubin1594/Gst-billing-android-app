<?php
/**
 * Shared MySQL (PDO) Database, PBKDF2 Auth, Signed Tokens & Multi-Tenant Sync Engine.
 * Compatible with PHP 7.4+ / 8.x and MySQL 5.7+ / 8.0+ / MariaDB 10.3+ on cPanel / Hostinger / Plesk.
 */

if (isset($_SERVER['SCRIPT_FILENAME']) && basename($_SERVER['SCRIPT_FILENAME']) === basename(__FILE__)) {
    http_response_code(403);
    exit('Forbidden');
}

const GST_PBKDF2_ITERATIONS = 100000;
const GST_PBKDF2_KEYLEN = 32;
const GST_COMPANY_CODE_REGEX = '/^[a-zA-Z0-9_-]{3,40}$/';
const GST_SUPER_ADMIN_TOKEN_TTL_MS = 43200000;     // 12 hours
const GST_MOBILE_TOKEN_TTL_MS = 2592000000;        // 30 days
const GST_RATE_WINDOW_MS = 900000;                 // 15 minutes
const GST_RATE_MAX_ATTEMPTS = 20;

function gst_now_ms(): int {
    return (int) round(microtime(true) * 1000);
}

function gst_random_hex(int $bytes): string {
    return bin2hex(random_bytes($bytes));
}

function gst_normalize_company_code(string $code): string {
    return strtolower(trim($code));
}

function gst_role_label(string $role): string {
    $r = strtoupper($role);
    if ($r === 'ADMIN') return 'Admin';
    if ($r === 'MANAGER') return 'Manager';
    return 'Staff';
}

function gst_timing_safe_string_eq(string $a, string $b): bool {
    return hash_equals(hash('sha256', $a, true), hash('sha256', $b, true));
}

function gst_base64url_encode(string $data): string {
    return rtrim(strtr(base64_encode($data), '+/', '-_'), '=');
}

function gst_base64url_decode(string $str) {
    $norm = strtr($str, '-_', '+/');
    $rem = strlen($norm) % 4;
    if ($rem > 0) {
        $norm .= str_repeat('=', 4 - $rem);
    }
    return base64_decode($norm, true);
}

/**
 * PBKDF2-HMAC-SHA256 matching Android PasswordUtils.kt (100,000 iterations, 32-byte key).
 */
function gst_hash_password_pbkdf2(string $plainPassword): array {
    $salt = random_bytes(16);
    $derived = hash_pbkdf2('sha256', $plainPassword, $salt, GST_PBKDF2_ITERATIONS, GST_PBKDF2_KEYLEN, true);
    return [
        'hashBase64' => base64_encode($derived),
        'saltBase64' => base64_encode($salt),
    ];
}

function gst_verify_password_pbkdf2(string $plainPassword, string $expectedHashB64, string $saltB64): bool {
    if ($expectedHashB64 === '' || $saltB64 === '') {
        return false;
    }
    $salt = base64_decode($saltB64, true);
    $expected = base64_decode($expectedHashB64, true);
    if ($salt === false || $expected === false || strlen($expected) === 0) {
        return false;
    }
    $actual = hash_pbkdf2('sha256', $plainPassword, $salt, GST_PBKDF2_ITERATIONS, GST_PBKDF2_KEYLEN, true);
    return hash_equals($expected, $actual);
}

function gst_sign_token(string $prefix, array $payload, string $secret): string {
    $encodedPayload = gst_base64url_encode(json_encode($payload, JSON_UNESCAPED_SLASHES));
    $dataToSign = $prefix . '.' . $encodedPayload;
    $sig = hash_hmac('sha256', $dataToSign, $secret, true);
    return $dataToSign . '.' . gst_base64url_encode($sig);
}

function gst_verify_token(string $token, string $expectedPrefix, string $secret): ?array {
    if ($token === '') return null;
    $parts = explode('.', $token);
    if (count($parts) !== 3 || $parts[0] !== $expectedPrefix) {
        return null;
    }
    $dataToSign = $parts[0] . '.' . $parts[1];
    $expectedSig = hash_hmac('sha256', $dataToSign, $secret, true);
    $actualSig = gst_base64url_decode($parts[2]);
    if ($actualSig === false || !hash_equals($expectedSig, $actualSig)) {
        return null;
    }
    $rawPayload = gst_base64url_decode($parts[1]);
    if ($rawPayload === false) return null;
    $decoded = json_decode($rawPayload, true);
    if (!is_array($decoded)) return null;
    if ((int) ($decoded['exp'] ?? 0) < gst_now_ms()) {
        return null;
    }
    return $decoded;
}

function gst_default_permissions_for_role(string $role): array {
    $r = strtoupper($role);
    if ($r === 'ADMIN') {
        return [
            'canCreateBills' => true,
            'canEditBills' => true,
            'canDeleteBills' => true,
            'canViewExportInvoices' => true,
            'canManageClientsProducts' => true,
            'canManagePurchasesExpenses' => true,
            'canViewCashAndBank' => true,
            'canViewProfitAndLoss' => true,
            'canViewGstAndReports' => true,
            'canManageSettings' => true,
        ];
    }
    if ($r === 'MANAGER') {
        return [
            'canCreateBills' => true,
            'canEditBills' => true,
            'canDeleteBills' => true,
            'canViewExportInvoices' => true,
            'canManageClientsProducts' => true,
            'canManagePurchasesExpenses' => true,
            'canViewCashAndBank' => true,
            'canViewProfitAndLoss' => false,
            'canViewGstAndReports' => true,
            'canManageSettings' => false,
        ];
    }
    return [
        'canCreateBills' => true,
        'canEditBills' => true,
        'canDeleteBills' => false,
        'canViewExportInvoices' => true,
        'canManageClientsProducts' => true,
        'canManagePurchasesExpenses' => true,
        'canViewCashAndBank' => false,
        'canViewProfitAndLoss' => false,
        'canViewGstAndReports' => true,
        'canManageSettings' => false,
    ];
}

function gst_apply_security_headers(): void {
    header('X-Content-Type-Options: nosniff');
    header('X-Frame-Options: DENY');
    header('Referrer-Policy: no-referrer');
}

function gst_send_json(int $statusCode, array $payload): void {
    http_response_code($statusCode);
    gst_apply_security_headers();
    header('Content-Type: application/json; charset=utf-8');
    header('Cache-Control: no-store');
    echo json_encode($payload, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    exit;
}

function gst_read_json_body(int $maxBytes): array {
    $contentLength = isset($_SERVER['CONTENT_LENGTH']) ? (int) $_SERVER['CONTENT_LENGTH'] : 0;
    if ($contentLength > $maxBytes) {
        gst_send_json(413, ['ok' => false, 'message' => 'Payload too large.']);
    }
    $raw = file_get_contents('php://input');
    if ($raw === false) {
        return [];
    }
    if (strlen($raw) > $maxBytes) {
        gst_send_json(413, ['ok' => false, 'message' => 'Payload too large.']);
    }
    $trimmed = trim($raw);
    if ($trimmed === '') {
        return [];
    }
    $decoded = json_decode($trimmed, true);
    if (!is_array($decoded)) {
        gst_send_json(400, ['ok' => false, 'message' => 'Invalid JSON payload.']);
    }
    return $decoded;
}

function gst_get_client_ip(): string {
    if (!empty($_SERVER['HTTP_X_FORWARDED_FOR'])) {
        $parts = explode(',', (string) $_SERVER['HTTP_X_FORWARDED_FOR']);
        return trim($parts[0]);
    }
    return (string) ($_SERVER['REMOTE_ADDR'] ?? 'unknown');
}

function gst_get_bearer_token(): string {
    $auth = '';
    if (!empty($_SERVER['HTTP_AUTHORIZATION'])) {
        $auth = (string) $_SERVER['HTTP_AUTHORIZATION'];
    } elseif (!empty($_SERVER['REDIRECT_HTTP_AUTHORIZATION'])) {
        $auth = (string) $_SERVER['REDIRECT_HTTP_AUTHORIZATION'];
    } elseif (function_exists('apache_request_headers')) {
        $headers = apache_request_headers();
        if (is_array($headers)) {
            foreach ($headers as $k => $v) {
                if (strtolower((string) $k) === 'authorization') {
                    $auth = (string) $v;
                    break;
                }
            }
        }
    }
    $auth = trim($auth);
    if (stripos($auth, 'bearer ') === 0) {
        return trim(substr($auth, 7));
    }
    // Fallback header for hosts where Apache strips Authorization
    if (!empty($_SERVER['HTTP_X_AUTH_TOKEN'])) {
        return trim((string) $_SERVER['HTTP_X_AUTH_TOKEN']);
    }
    return '';
}

function gst_load_config(): array {
    $cfgPath = __DIR__ . '/config.php';
    if (!is_file($cfgPath)) {
        throw new RuntimeException('config.php not found. Copy config.sample.php to config.php and enter your MySQL database credentials.');
    }
    $cfg = require $cfgPath;
    if (!is_array($cfg)) {
        throw new RuntimeException('config.php must return a PHP array.');
    }
    if (trim((string) ($cfg['DB_NAME'] ?? '')) === '' || trim((string) ($cfg['DB_USER'] ?? '')) === '') {
        throw new RuntimeException('MySQL DB_NAME or DB_USER is empty in config.php.');
    }
    return $cfg;
}

class GstSqlRepo {
    /** @var PDO */
    public $pdo;
    /** @var array */
    public $cfg;

    public function __construct(array $cfg) {
        $this->cfg = $cfg;
        $host = trim((string) ($cfg['DB_HOST'] ?? 'localhost'));
        $port = trim((string) ($cfg['DB_PORT'] ?? '3306'));
        $dbName = trim((string) ($cfg['DB_NAME'] ?? ''));
        $user = (string) ($cfg['DB_USER'] ?? '');
        $pass = (string) ($cfg['DB_PASS'] ?? '');

        $dsn = "mysql:host={$host};port={$port};dbname={$dbName};charset=utf8mb4";
        $this->pdo = new PDO($dsn, $user, $pass, [
            PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
            PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
            PDO::ATTR_EMULATE_PREPARES => false,
        ]);

        $this->ensureSchema();
    }

    private function ensureSchema(): void {
        try {
            $stmt = $this->pdo->query("SHOW TABLES LIKE 'companies'");
            $exists = $stmt && $stmt->fetchColumn();
            if ($exists) {
                return;
            }
        } catch (Throwable $e) {
            // Proceed to run schema.sql
        }

        $schemaFile = __DIR__ . '/schema.sql';
        if (!is_file($schemaFile)) {
            throw new RuntimeException('schema.sql file is missing.');
        }
        $sql = file_get_contents($schemaFile);
        if ($sql === false) {
            throw new RuntimeException('Could not read schema.sql.');
        }
        // Strip SQL line comments and execute each CREATE TABLE statement
        $lines = preg_split('/\r\n|\r|\n/', $sql);
        $clean = [];
        foreach ($lines as $line) {
            $t = trim($line);
            if ($t === '' || strpos($t, '--') === 0) continue;
            $clean[] = $line;
        }
        $statements = array_filter(array_map('trim', explode(';', implode("\n", $clean))));
        foreach ($statements as $st) {
            if ($st !== '') {
                $this->pdo->exec($st);
            }
        }
    }

    // ---- System Settings & Secrets ----
    public function getSystemSetting(string $key): ?string {
        $st = $this->pdo->prepare('SELECT setting_value FROM system_settings WHERE setting_key = ?');
        $st->execute([$key]);
        $val = $st->fetchColumn();
        return $val === false ? null : (string) $val;
    }

    public function setSystemSetting(string $key, string $value): void {
        $st = $this->pdo->prepare(
            'INSERT INTO system_settings (setting_key, setting_value, updated_at)
             VALUES (?, ?, ?)
             ON DUPLICATE KEY UPDATE setting_value = VALUES(setting_value), updated_at = VALUES(updated_at)'
        );
        $st->execute([$key, $value, gst_now_ms()]);
    }

    public function getSessionSecret(): string {
        $fromCfg = trim((string) ($this->cfg['SESSION_SECRET'] ?? ''));
        if (strlen($fromCfg) >= 16) return $fromCfg;
        $fromKey = trim((string) ($this->cfg['SYNC_API_KEY'] ?? ''));
        if (strlen($fromKey) >= 16) return $fromKey;

        $stored = $this->getSystemSetting('session_signing_secret');
        if ($stored !== null && strlen($stored) >= 32) {
            return $stored;
        }
        $fresh = gst_random_hex(32);
        $this->setSystemSetting('session_signing_secret', $fresh);
        return $fresh;
    }

    public function getSuperAdminConfig(): array {
        $envPass = trim((string) ($this->cfg['SUPER_ADMIN_PASSWORD'] ?? ''));
        if (strlen($envPass) >= 6) {
            return ['envConfigured' => true, 'needsClaim' => false, 'envPass' => $envPass];
        }
        $storedHash = $this->getSystemSetting('super_admin_hash');
        $storedSalt = $this->getSystemSetting('super_admin_salt');
        if ($storedHash !== null && $storedHash !== '' && $storedSalt !== null && $storedSalt !== '') {
            return [
                'envConfigured' => false,
                'needsClaim' => false,
                'storedHash' => $storedHash,
                'storedSalt' => $storedSalt,
            ];
        }
        return ['envConfigured' => false, 'needsClaim' => true];
    }

    // ---- Rate Limiting (MySQL-backed) ----
    public function checkRateLimit(string $bucketKey): bool {
        $now = gst_now_ms();
        $cutoff = $now - GST_RATE_WINDOW_MS;
        $del = $this->pdo->prepare('DELETE FROM rate_limits WHERE attempted_at < ?');
        $del->execute([$cutoff]);

        $cntStmt = $this->pdo->prepare('SELECT COUNT(*) FROM rate_limits WHERE bucket_key = ? AND attempted_at >= ?');
        $cntStmt->execute([$bucketKey, $cutoff]);
        $count = (int) $cntStmt->fetchColumn();
        if ($count >= GST_RATE_MAX_ATTEMPTS) {
            return false;
        }

        $ins = $this->pdo->prepare('INSERT INTO rate_limits (bucket_key, attempted_at) VALUES (?, ?)');
        $ins->execute([$bucketKey, $now]);
        return true;
    }

    // ---- Audit Logs ----
    public function addAuditLog(string $companyId, string $actor, string $action, string $details = ''): void {
        $st = $this->pdo->prepare(
            'INSERT INTO audit_logs (id, company_id, actor, action, details, created_at)
             VALUES (?, ?, ?, ?, ?, ?)'
        );
        $st->execute([
            'aud_' . gst_random_hex(8),
            $companyId,
            $actor !== '' ? $actor : 'system',
            $action,
            $details,
            gst_now_ms(),
        ]);
    }

    public function listRecentAuditLogs(int $limit = 60): array {
        $safeLimit = max(1, min(200, $limit));
        $st = $this->pdo->prepare(
            'SELECT a.id, a.company_id, a.actor, a.action, a.details, a.created_at, c.company_code, c.company_name
             FROM audit_logs a
             LEFT JOIN companies c ON c.id = a.company_id
             ORDER BY a.created_at DESC
             LIMIT ?'
        );
        $st->bindValue(1, $safeLimit, PDO::PARAM_INT);
        $st->execute();
        $rows = $st->fetchAll();
        foreach ($rows as &$r) {
            $r['created_at'] = (int) ($r['created_at'] ?? 0);
        }
        return $rows;
    }

    // ---- Companies ----
    public function getCompanyById(string $id): ?array {
        $st = $this->pdo->prepare('SELECT * FROM companies WHERE id = ?');
        $st->execute([$id]);
        $row = $st->fetch();
        return $row ?: null;
    }

    public function getCompanyByCode(string $companyCode): ?array {
        $norm = gst_normalize_company_code($companyCode);
        if ($norm === '') return null;
        $st = $this->pdo->prepare('SELECT * FROM companies WHERE company_code = ?');
        $st->execute([$norm]);
        $row = $st->fetch();
        return $row ?: null;
    }

    public function listCompanies(): array {
        $sql = "SELECT c.*,
                (SELECT COUNT(*) FROM company_users u WHERE u.company_id = c.id AND u.deleted_at = 0) AS user_count,
                (SELECT COUNT(*) FROM company_invoices i WHERE i.company_id = c.id AND i.deleted_at = 0 AND i.trashed_at = 0) AS bill_count,
                (SELECT COALESCE(SUM(i.grand_total), 0) FROM company_invoices i WHERE i.company_id = c.id AND i.deleted_at = 0 AND i.trashed_at = 0 AND i.status != 'cancelled') AS total_billed
                FROM companies c
                ORDER BY c.created_at DESC";
        $rows = $this->pdo->query($sql)->fetchAll();
        return array_map([$this, 'sanitizeCompany'], $rows);
    }

    public function sanitizeCompany(array $c): array {
        return [
            'id' => (string) $c['id'],
            'companyCode' => (string) $c['company_code'],
            'companyName' => (string) $c['company_name'],
            'gstin' => (string) ($c['gstin'] ?? ''),
            'ownerName' => (string) ($c['owner_name'] ?? ''),
            'ownerPhone' => (string) ($c['owner_phone'] ?? ''),
            'ownerEmail' => (string) ($c['owner_email'] ?? ''),
            'planName' => (string) ($c['plan_name'] ?? 'PRO'),
            'licenseStatus' => (string) ($c['license_status'] ?? 'ACTIVE'),
            'licenseExpiresAt' => (int) ($c['license_expires_at'] ?? 0),
            'maxUsers' => (int) ($c['max_users'] ?? 10),
            'syncRevision' => (int) ($c['sync_revision'] ?? 1),
            'lastSyncedAt' => (int) ($c['last_synced_at'] ?? 0),
            'createdAt' => (int) ($c['created_at'] ?? 0),
            'updatedAt' => (int) ($c['updated_at'] ?? 0),
            'userCount' => (int) ($c['user_count'] ?? 0),
            'billCount' => (int) ($c['bill_count'] ?? 0),
            'totalBilled' => (float) ($c['total_billed'] ?? 0),
        ];
    }

    public function createCompany(array $input): array {
        $code = gst_normalize_company_code((string) ($input['companyCode'] ?? ''));
        $id = 'cmp_' . gst_random_hex(6);
        $now = gst_now_ms();

        $st = $this->pdo->prepare(
            'INSERT INTO companies (
                id, company_code, company_name, gstin, owner_name, owner_phone, owner_email,
                plan_name, license_status, license_expires_at, max_users, sync_revision, last_synced_at, created_at, updated_at
             ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?, ?, ?)'
        );
        $st->execute([
            $id,
            $code,
            trim((string) ($input['companyName'] ?? '')),
            strtoupper(trim((string) ($input['gstin'] ?? ''))),
            trim((string) ($input['ownerName'] ?? '')),
            trim((string) ($input['ownerPhone'] ?? '')),
            trim((string) ($input['ownerEmail'] ?? '')),
            strtoupper((string) ($input['planName'] ?? 'PRO')),
            strtoupper((string) ($input['licenseStatus'] ?? 'ACTIVE')),
            (int) ($input['licenseExpiresAt'] ?? 0),
            max(1, min(500, (int) ($input['maxUsers'] ?? 10))),
            $now,
            $now,
            $now,
        ]);

        // Seed initial BusinessProfile record
        $profile = [
            'id' => 'bp_' . $id,
            'businessName' => trim((string) ($input['companyName'] ?? '')),
            'gstin' => strtoupper(trim((string) ($input['gstin'] ?? ''))),
            'phone' => trim((string) ($input['ownerPhone'] ?? '')),
            'email' => trim((string) ($input['ownerEmail'] ?? '')),
            'isActive' => true,
        ];
        $recSt = $this->pdo->prepare(
            'INSERT INTO company_records (company_id, entity_type, record_id, payload_json, updated_at, deleted_at)
             VALUES (?, ?, ?, ?, ?, 0)
             ON DUPLICATE KEY UPDATE payload_json = VALUES(payload_json), updated_at = VALUES(updated_at), deleted_at = 0'
        );
        $recSt->execute([$id, 'profile', $profile['id'], json_encode($profile, JSON_UNESCAPED_UNICODE), $now]);

        $metaSt = $this->pdo->prepare(
            'INSERT INTO company_meta (company_id, number_settings_json, stock_alert_settings_json, deleted_ids_json, last_modified_by, updated_at)
             VALUES (?, ?, ?, ?, ?, ?)
             ON DUPLICATE KEY UPDATE updated_at = VALUES(updated_at)'
        );
        $metaSt->execute([$id, '{}', '{}', '{}', 'super-admin', $now]);

        return $this->getCompanyById($id);
    }

    public function updateCompany(string $id, array $updates): ?array {
        $existing = $this->getCompanyById($id);
        if (!$existing) return null;

        $st = $this->pdo->prepare(
            'UPDATE companies SET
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
             WHERE id = ?'
        );
        $st->execute([
            isset($updates['companyName']) ? trim((string) $updates['companyName']) : $existing['company_name'],
            isset($updates['gstin']) ? strtoupper(trim((string) $updates['gstin'])) : $existing['gstin'],
            isset($updates['ownerName']) ? trim((string) $updates['ownerName']) : $existing['owner_name'],
            isset($updates['ownerPhone']) ? trim((string) $updates['ownerPhone']) : $existing['owner_phone'],
            isset($updates['ownerEmail']) ? trim((string) $updates['ownerEmail']) : $existing['owner_email'],
            isset($updates['planName']) ? strtoupper((string) $updates['planName']) : $existing['plan_name'],
            isset($updates['licenseStatus']) ? strtoupper((string) $updates['licenseStatus']) : $existing['license_status'],
            isset($updates['licenseExpiresAt']) ? (int) $updates['licenseExpiresAt'] : (int) $existing['license_expires_at'],
            isset($updates['maxUsers']) ? max(1, min(500, (int) $updates['maxUsers'])) : (int) $existing['max_users'],
            gst_now_ms(),
            $id,
        ]);

        return $this->getCompanyById($id);
    }

    public function deleteCompany(string $id): int {
        $this->pdo->prepare('DELETE FROM company_invoices WHERE company_id = ?')->execute([$id]);
        $this->pdo->prepare('DELETE FROM company_records WHERE company_id = ?')->execute([$id]);
        $this->pdo->prepare('DELETE FROM company_users WHERE company_id = ?')->execute([$id]);
        $this->pdo->prepare('DELETE FROM company_meta WHERE company_id = ?')->execute([$id]);
        $st = $this->pdo->prepare('DELETE FROM companies WHERE id = ?');
        $st->execute([$id]);
        return $st->rowCount();
    }

    public function checkCompanyLicense(?array $company): ?string {
        if (!$company) {
            return 'Company code not found. Contact your administrator.';
        }
        $status = strtoupper((string) ($company['license_status'] ?? 'ACTIVE'));
        if ($status === 'SUSPENDED') {
            return 'License for "' . $company['company_name'] . '" is suspended. Contact support to reactivate.';
        }
        if ($status === 'EXPIRED') {
            return 'License for "' . $company['company_name'] . '" has expired. Please renew to continue syncing.';
        }
        $exp = (int) ($company['license_expires_at'] ?? 0);
        if ($exp > 0 && gst_now_ms() > $exp) {
            return 'License for "' . $company['company_name'] . '" expired on ' . gmdate('Y-m-d', (int) floor($exp / 1000)) . '. Please renew.';
        }
        return null;
    }

    // ---- Company Users ----
    public function sanitizeUserForAdmin(array $row): array {
        return [
            'id' => (string) $row['id'],
            'companyId' => (string) $row['company_id'],
            'username' => (string) $row['username'],
            'displayName' => (string) $row['display_name'],
            'role' => strtoupper((string) ($row['role'] ?? 'USER')),
            'aadharNumber' => (string) ($row['aadhar_number'] ?? ''),
            'active' => ((int) $row['active']) !== 0,
            'createdAt' => (int) ($row['created_at'] ?? 0),
            'updatedAt' => (int) ($row['updated_at'] ?? 0),
        ];
    }

    public function rowToAppUser(array $row, bool $includeSecrets): array {
        $perms = json_decode((string) ($row['permissions_json'] ?? ''), true);
        if (!is_array($perms)) {
            $perms = gst_default_permissions_for_role((string) $row['role']);
        }
        $slabs = json_decode((string) ($row['commission_slabs_json'] ?? '[]'), true);
        if (!is_array($slabs)) $slabs = [];

        return [
            'id' => (string) $row['id'],
            'displayName' => (string) $row['display_name'],
            'username' => (string) $row['username'],
            'aadharNumber' => (string) ($row['aadhar_number'] ?? ''),
            'passwordHash' => $includeSecrets ? (string) ($row['password_hash'] ?? '') : '',
            'passwordSalt' => $includeSecrets ? (string) ($row['password_salt'] ?? '') : '',
            'role' => strtoupper((string) ($row['role'] ?? 'USER')),
            'permissions' => $perms,
            'commissionSlabs' => array_values($slabs),
            'commissionMode' => (string) ($row['commission_mode'] ?? 'flat_slab'),
            'active' => ((int) $row['active']) !== 0,
            'createdAt' => (int) ($row['created_at'] ?? 0),
            'updatedAt' => (int) ($row['updated_at'] ?? 0),
        ];
    }

    public function listCompanyUsers(string $companyId, bool $includeDeleted = false): array {
        $sql = $includeDeleted
            ? 'SELECT * FROM company_users WHERE company_id = ? ORDER BY created_at ASC'
            : "SELECT * FROM company_users WHERE company_id = ? AND deleted_at = 0 ORDER BY CASE WHEN role = 'ADMIN' THEN 0 WHEN role = 'MANAGER' THEN 1 ELSE 2 END, display_name ASC";
        $st = $this->pdo->prepare($sql);
        $st->execute([$companyId]);
        return $st->fetchAll();
    }

    public function findUserByUsername(string $companyId, string $username): ?array {
        $clean = strtolower(trim($username));
        $st = $this->pdo->prepare('SELECT * FROM company_users WHERE company_id = ? AND username = ? AND deleted_at = 0');
        $st->execute([$companyId, $clean]);
        $row = $st->fetch();
        return $row ?: null;
    }

    public function findUserById(string $companyId, string $userId): ?array {
        $st = $this->pdo->prepare('SELECT * FROM company_users WHERE company_id = ? AND id = ? AND deleted_at = 0');
        $st->execute([$companyId, $userId]);
        $row = $st->fetch();
        return $row ?: null;
    }

    public function createOrUpdateCompanyUser(string $companyId, array $input): array {
        $company = $this->getCompanyById($companyId);
        if (!$company) {
            throw new InvalidArgumentException('Company not found.');
        }

        $cleanUsername = strtolower(preg_replace('/\s+/', '', trim((string) ($input['username'] ?? ''))));
        if (strlen($cleanUsername) < 3) {
            throw new InvalidArgumentException('Username must be at least 3 characters.');
        }

        $rawRole = strtoupper((string) ($input['role'] ?? 'USER'));
        $cleanRole = in_array($rawRole, ['ADMIN', 'MANAGER', 'USER'], true) ? $rawRole : 'USER';

        $existingList = $this->listCompanyUsers($companyId, false);
        $userId = trim((string) ($input['id'] ?? ''));
        if ($userId === '') {
            $userId = 'usr_' . gst_random_hex(5);
        }

        $existing = null;
        foreach ($existingList as $u) {
            if ($u['id'] === $userId) {
                $existing = $u;
            } elseif (strtolower((string) $u['username']) === $cleanUsername) {
                throw new InvalidArgumentException('Username "' . $cleanUsername . '" already exists in this company.');
            }
        }

        if (!$existing && count($existingList) >= (int) ($company['max_users'] ?? 10)) {
            throw new InvalidArgumentException(
                'User limit reached (' . $company['max_users'] . ' max users on ' . $company['plan_name'] . ' plan). Increase max users in Company settings.'
            );
        }

        $hash = $existing ? (string) $existing['password_hash'] : '';
        $salt = $existing ? (string) $existing['password_salt'] : '';
        $password = (string) ($input['password'] ?? '');
        if (trim($password) !== '') {
            if (strlen($password) < 4) {
                throw new InvalidArgumentException('Password must be at least 4 characters.');
            }
            $hashed = gst_hash_password_pbkdf2($password);
            $hash = $hashed['hashBase64'];
            $salt = $hashed['saltBase64'];
        } elseif (!$existing) {
            throw new InvalidArgumentException('Password (min 4 characters) is required for a new user.');
        }

        $now = gst_now_ms();
        $perms = $existing && strtoupper((string) $existing['role']) === $cleanRole
            ? (json_decode((string) $existing['permissions_json'], true) ?: gst_default_permissions_for_role($cleanRole))
            : gst_default_permissions_for_role($cleanRole);

        $displayName = trim((string) ($input['displayName'] ?? ''));
        if ($displayName === '') $displayName = $cleanUsername;
        $activeInt = (!isset($input['active']) || $input['active']) ? 1 : 0;

        $st = $this->pdo->prepare(
            'INSERT INTO company_users (
                id, company_id, username, display_name, role, password_hash, password_salt,
                aadhar_number, permissions_json, commission_slabs_json, commission_mode, active, created_at, updated_at, deleted_at
             ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)
             ON DUPLICATE KEY UPDATE
                username = VALUES(username),
                display_name = VALUES(display_name),
                role = VALUES(role),
                password_hash = VALUES(password_hash),
                password_salt = VALUES(password_salt),
                aadhar_number = VALUES(aadhar_number),
                permissions_json = VALUES(permissions_json),
                active = VALUES(active),
                updated_at = VALUES(updated_at),
                deleted_at = 0'
        );
        $st->execute([
            $userId,
            $companyId,
            $cleanUsername,
            $displayName,
            $cleanRole,
            $hash,
            $salt,
            trim((string) ($input['aadharNumber'] ?? '')),
            json_encode($perms, JSON_UNESCAPED_UNICODE),
            $existing ? (string) $existing['commission_slabs_json'] : '[]',
            $existing ? (string) $existing['commission_mode'] : 'flat_slab',
            $activeInt,
            $existing ? (int) $existing['created_at'] : $now,
            $now,
        ]);

        $this->clearMetaTombstone($companyId, 'user:' . $userId);
        $this->bumpCompanyRevision($companyId);

        return $this->findUserById($companyId, $userId);
    }

    public function deleteCompanyUser(string $companyId, string $userId): void {
        $now = gst_now_ms();
        $st = $this->pdo->prepare('UPDATE company_users SET deleted_at = ?, active = 0, updated_at = ? WHERE company_id = ? AND id = ?');
        $st->execute([$now, $now, $companyId, $userId]);
        $this->recordMetaTombstone($companyId, 'user:' . $userId, $now);
        $this->bumpCompanyRevision($companyId);
    }

    public function bumpCompanyRevision(string $companyId): void {
        $st = $this->pdo->prepare('UPDATE companies SET sync_revision = sync_revision + 1, updated_at = ? WHERE id = ?');
        $st->execute([gst_now_ms(), $companyId]);
    }

    public function recordMetaTombstone(string $companyId, string $key, int $ts): void {
        $st = $this->pdo->prepare('SELECT deleted_ids_json FROM company_meta WHERE company_id = ?');
        $st->execute([$companyId]);
        $raw = $st->fetchColumn();
        $map = is_string($raw) ? (json_decode($raw, true) ?: []) : [];
        $map[$key] = $ts;
        $up = $this->pdo->prepare(
            'INSERT INTO company_meta (company_id, number_settings_json, stock_alert_settings_json, deleted_ids_json, last_modified_by, updated_at)
             VALUES (?, ?, ?, ?, ?, ?)
             ON DUPLICATE KEY UPDATE deleted_ids_json = VALUES(deleted_ids_json), updated_at = VALUES(updated_at)'
        );
        $up->execute([$companyId, '{}', '{}', json_encode((object) $map), 'admin-panel', gst_now_ms()]);
    }

    public function clearMetaTombstone(string $companyId, string $key): void {
        $st = $this->pdo->prepare('SELECT deleted_ids_json FROM company_meta WHERE company_id = ?');
        $st->execute([$companyId]);
        $raw = $st->fetchColumn();
        if (!is_string($raw)) return;
        $map = json_decode($raw, true);
        if (is_array($map) && array_key_exists($key, $map)) {
            unset($map[$key]);
            $up = $this->pdo->prepare('UPDATE company_meta SET deleted_ids_json = ?, updated_at = ? WHERE company_id = ?');
            $up->execute([json_encode((object) $map), gst_now_ms(), $companyId]);
        }
    }

    // ---- Assemble Live BackupBundle Directly from MySQL Tables ----
    public function buildCompanyBundle(string $companyId, string $callerRole = 'ADMIN', string $callerUserId = ''): ?array {
        $company = $this->getCompanyById($companyId);
        if (!$company) return null;

        $userRows = $this->listCompanyUsers($companyId, false);

        $invSt = $this->pdo->prepare('SELECT payload_json FROM company_invoices WHERE company_id = ? AND deleted_at = 0');
        $invSt->execute([$companyId]);
        $bills = [];
        while ($row = $invSt->fetch()) {
            $parsed = json_decode((string) $row['payload_json'], true);
            if (is_array($parsed)) $bills[] = $parsed;
        }

        $recSt = $this->pdo->prepare('SELECT entity_type, payload_json FROM company_records WHERE company_id = ? AND deleted_at = 0');
        $recSt->execute([$companyId]);
        $byType = [
            'profile' => [],
            'client' => [],
            'product' => [],
            'raw_material' => [],
            'purchase' => [],
            'expense' => [],
            'receipt' => [],
            'cash' => [],
            'recurring' => [],
        ];
        while ($row = $recSt->fetch()) {
            $t = (string) $row['entity_type'];
            if (isset($byType[$t])) {
                $parsed = json_decode((string) $row['payload_json'], true);
                if (is_array($parsed)) $byType[$t][] = $parsed;
            }
        }

        $metaSt = $this->pdo->prepare('SELECT * FROM company_meta WHERE company_id = ?');
        $metaSt->execute([$companyId]);
        $metaRow = $metaSt->fetch() ?: null;

        $isAdmin = strtoupper($callerRole) === 'ADMIN';
        $users = [];
        foreach ($userRows as $u) {
            $users[] = $this->rowToAppUser($u, $isAdmin || $u['id'] === $callerUserId);
        }

        $numberSettings = $metaRow ? json_decode((string) $metaRow['number_settings_json'], true) : null;
        if (!is_array($numberSettings) || empty($numberSettings)) {
            $numberSettings = [
                'format' => 'branded',
                'brandPrefix' => '',
                'nonGstPrefix' => 'NGST',
                'separator' => '/',
                'showFinYear' => true,
                'startNumber' => 1,
                'padDigits' => 4,
            ];
        }
        $stockAlertSettings = $metaRow ? json_decode((string) $metaRow['stock_alert_settings_json'], true) : null;
        if (!is_array($stockAlertSettings) || empty($stockAlertSettings)) {
            $stockAlertSettings = ['enabled' => true, 'threshold' => 5];
        }
        $deletedIds = $metaRow ? json_decode((string) $metaRow['deleted_ids_json'], true) : null;
        if (!is_array($deletedIds)) $deletedIds = [];

        return [
            'version' => '2.0.0-crm-android',
            'revision' => (int) ($company['sync_revision'] ?? 1),
            'exportedAt' => (int) ($company['last_synced_at'] ?: $company['updated_at'] ?: gst_now_ms()),
            'lastModifiedBy' => (string) ($metaRow['last_modified_by'] ?? ''),
            'profiles' => array_values($byType['profile']),
            'bills' => array_values($bills),
            'clients' => array_values($byType['client']),
            'products' => array_values($byType['product']),
            'purchases' => array_values($byType['purchase']),
            'expenses' => array_values($byType['expense']),
            'receipts' => array_values($byType['receipt']),
            'cashEntries' => array_values($byType['cash']),
            'recurring' => array_values($byType['recurring']),
            'users' => array_values($users),
            'rawMaterials' => array_values($byType['raw_material']),
            'deletedIds' => (object) $deletedIds,
            'numberSettings' => $numberSettings,
            'stockAlertSettings' => $stockAlertSettings,
        ];
    }

    // ---- Merge & Save Incoming Mobile Sync Bundle into MySQL Tables ----
    public function mergeAndSaveCompanyBundle(string $companyId, array $payload, string $callerRole = 'USER', string $callerUsername = ''): array {
        $company = $this->getCompanyById($companyId);
        if (!$company) {
            throw new RuntimeException('Company not found.');
        }

        $now = gst_now_ms();
        $isAdmin = strtoupper($callerRole) === 'ADMIN';

        $metaSt = $this->pdo->prepare('SELECT * FROM company_meta WHERE company_id = ?');
        $metaSt->execute([$companyId]);
        $metaRow = $metaSt->fetch() ?: null;

        $mergedDeleted = $metaRow ? (json_decode((string) $metaRow['deleted_ids_json'], true) ?: []) : [];
        if (isset($payload['deletedIds']) && is_array($payload['deletedIds'])) {
            foreach ($payload['deletedIds'] as $k => $ts) {
                $key = (string) $k;
                if (!$isAdmin && strpos($key, 'user:') === 0) continue;
                $numTs = (int) $ts;
                if ($numTs > (int) ($mergedDeleted[$key] ?? 0)) {
                    $mergedDeleted[$key] = $numTs;
                }
            }
        }

        $isDeleted = function (string $prefix, string $id, int $itemTs = 0) use ($mergedDeleted): bool {
            $delTs = (int) ($mergedDeleted[$prefix . ':' . $id] ?? 0);
            if ($delTs <= 0) return false;
            return $itemTs <= 0 || $delTs >= $itemTs;
        };

        $allowedRecordTypes = ['profile', 'client', 'product', 'raw_material', 'purchase', 'expense', 'receipt', 'cash', 'recurring'];

        // Apply deletions
        foreach ($mergedDeleted as $k => $ts) {
            $sep = strpos((string) $k, ':');
            if ($sep === false || $sep <= 0) continue;
            $prefix = substr((string) $k, 0, $sep);
            $recId = substr((string) $k, $sep + 1);
            $numTs = (int) $ts;
            if ($prefix === 'bill') {
                $this->pdo->prepare(
                    'UPDATE company_invoices SET deleted_at = ?, updated_at = ? WHERE company_id = ? AND id = ? AND updated_at <= ?'
                )->execute([$numTs, $now, $companyId, $recId, $numTs]);
            } elseif ($prefix === 'user' && $isAdmin) {
                $this->pdo->prepare(
                    'UPDATE company_users SET deleted_at = ?, active = 0, updated_at = ? WHERE company_id = ? AND id = ? AND updated_at <= ?'
                )->execute([$numTs, $now, $companyId, $recId, $numTs]);
            } elseif (in_array($prefix, $allowedRecordTypes, true)) {
                $this->pdo->prepare(
                    'UPDATE company_records SET deleted_at = ?, updated_at = ? WHERE company_id = ? AND entity_type = ? AND record_id = ? AND updated_at <= ?'
                )->execute([$numTs, $now, $companyId, $prefix, $recId, $numTs]);
            }
        }

        // Upsert Invoices (tenant-ownership checked before update)
        if (isset($payload['bills']) && is_array($payload['bills'])) {
            $checkInv = $this->pdo->prepare('SELECT company_id, updated_at FROM company_invoices WHERE id = ?');
            $insertInv = $this->pdo->prepare(
                'INSERT INTO company_invoices (
                    id, company_id, invoice_number, invoice_type, invoice_date, client_name,
                    grand_total, tax_total, paid_amount, status, created_by_user_id, created_by_user_name,
                    trashed_at, payload_json, updated_at, deleted_at
                 ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)'
            );
            $updateInv = $this->pdo->prepare(
                'UPDATE company_invoices SET
                    invoice_number = ?, invoice_type = ?, invoice_date = ?, client_name = ?,
                    grand_total = ?, tax_total = ?, paid_amount = ?, status = ?,
                    trashed_at = ?, payload_json = ?, updated_at = ?, deleted_at = 0
                 WHERE id = ? AND company_id = ?'
            );

            foreach ($payload['bills'] as $bill) {
                if (!is_array($bill) || empty($bill['id'])) continue;
                $billId = (string) $bill['id'];
                $updatedAt = (int) ($bill['updatedAt'] ?? $bill['createdAt'] ?? $now);
                if ($isDeleted('bill', $billId, $updatedAt)) continue;

                $totals = is_array($bill['totals'] ?? null) ? $bill['totals'] : [];
                $grandTotal = (float) ($totals['grandTotal'] ?? 0);
                $taxTotal = (float) ($totals['totalTax'] ?? 0);
                $paidAmount = (float) ($bill['paidAmount'] ?? 0);
                $trashedAt = (int) ($bill['trashedAt'] ?? 0);
                $jsonStr = json_encode($bill, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);

                $checkInv->execute([$billId]);
                $existingInv = $checkInv->fetch();
                if ($existingInv) {
                    // Strictly prevent cross-tenant overwrite & respect newer updated_at
                    if ($existingInv['company_id'] !== $companyId) continue;
                    if ((int) $existingInv['updated_at'] > $updatedAt) continue;
                    $updateInv->execute([
                        (string) ($bill['invoiceNumber'] ?? ''),
                        (string) ($bill['invoiceType'] ?? 'tax-invoice'),
                        (string) ($bill['invoiceDate'] ?? ''),
                        (string) ($bill['clientName'] ?? ''),
                        $grandTotal,
                        $taxTotal,
                        $paidAmount,
                        (string) ($bill['status'] ?? 'unpaid'),
                        $trashedAt,
                        $jsonStr,
                        $updatedAt,
                        $billId,
                        $companyId,
                    ]);
                } else {
                    $insertInv->execute([
                        $billId,
                        $companyId,
                        (string) ($bill['invoiceNumber'] ?? ''),
                        (string) ($bill['invoiceType'] ?? 'tax-invoice'),
                        (string) ($bill['invoiceDate'] ?? ''),
                        (string) ($bill['clientName'] ?? ''),
                        $grandTotal,
                        $taxTotal,
                        $paidAmount,
                        (string) ($bill['status'] ?? 'unpaid'),
                        (string) ($bill['createdByUserId'] ?? ''),
                        (string) ($bill['createdByUserName'] ?? ''),
                        $trashedAt,
                        $jsonStr,
                        $updatedAt,
                    ]);
                }
            }
        }

        // Upsert Generic Entity Arrays
        $upsertRecord = $this->pdo->prepare(
            'INSERT INTO company_records (company_id, entity_type, record_id, payload_json, updated_at, deleted_at)
             VALUES (?, ?, ?, ?, ?, 0)
             ON DUPLICATE KEY UPDATE payload_json = VALUES(payload_json), updated_at = VALUES(updated_at), deleted_at = 0'
        );
        $recordMap = [
            'profile' => $payload['profiles'] ?? null,
            'client' => $payload['clients'] ?? null,
            'product' => $payload['products'] ?? null,
            'raw_material' => $payload['rawMaterials'] ?? null,
            'purchase' => $payload['purchases'] ?? null,
            'expense' => $payload['expenses'] ?? null,
            'receipt' => $payload['receipts'] ?? null,
            'cash' => $payload['cashEntries'] ?? null,
            'recurring' => $payload['recurring'] ?? null,
        ];
        foreach ($recordMap as $entityType => $list) {
            if (!is_array($list)) continue;
            foreach ($list as $item) {
                if (!is_array($item) || empty($item['id'])) continue;
                $recId = (string) $item['id'];
                $ts = (int) ($item['updatedAt'] ?? $item['createdAt'] ?? $now);
                if ($isDeleted($entityType, $recId, $ts)) continue;
                $upsertRecord->execute([
                    $companyId,
                    $entityType,
                    $recId,
                    json_encode($item, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES),
                    $ts,
                ]);
            }
        }

        // Sync users ONLY when pushed by ADMIN
        if ($isAdmin && isset($payload['users']) && is_array($payload['users'])) {
            $currentUsers = $this->listCompanyUsers($companyId, false);
            $activeCount = count($currentUsers);
            $checkUserOwner = $this->pdo->prepare('SELECT company_id, updated_at, password_hash, password_salt FROM company_users WHERE id = ?');

            foreach ($payload['users'] as $u) {
                if (!is_array($u) || empty($u['id']) || empty($u['username'])) continue;
                $uid = (string) $u['id'];
                $ts = (int) ($u['updatedAt'] ?? $u['createdAt'] ?? $now);
                if ($isDeleted('user', $uid, $ts)) continue;

                $checkUserOwner->execute([$uid]);
                $existingRow = $checkUserOwner->fetch();
                if ($existingRow && $existingRow['company_id'] !== $companyId) continue;
                if ($existingRow && (int) $existingRow['updated_at'] > $ts) continue;
                if (!$existingRow && $activeCount >= (int) ($company['max_users'] ?? 10)) continue;

                $cleanUsername = strtolower(trim((string) $u['username']));
                $rawRole = strtoupper((string) ($u['role'] ?? 'USER'));
                $cleanRole = in_array($rawRole, ['ADMIN', 'MANAGER', 'USER'], true) ? $rawRole : 'USER';
                $pwdHash = (string) ($u['passwordHash'] ?? '');
                $pwdSalt = (string) ($u['passwordSalt'] ?? '');
                if ($existingRow && $pwdHash === '') $pwdHash = (string) $existingRow['password_hash'];
                if ($existingRow && $pwdSalt === '') $pwdSalt = (string) $existingRow['password_salt'];

                $perms = is_array($u['permissions'] ?? null) ? $u['permissions'] : gst_default_permissions_for_role($cleanRole);
                $slabs = is_array($u['commissionSlabs'] ?? null) ? $u['commissionSlabs'] : [];
                $activeInt = (isset($u['active']) && $u['active'] === false) ? 0 : 1;

                if ($existingRow) {
                    $this->pdo->prepare(
                        'UPDATE company_users SET
                            username = ?, display_name = ?, role = ?, password_hash = ?, password_salt = ?,
                            aadhar_number = ?, permissions_json = ?, commission_slabs_json = ?,
                            commission_mode = ?, active = ?, updated_at = ?, deleted_at = 0
                         WHERE id = ? AND company_id = ?'
                    )->execute([
                        $cleanUsername,
                        (string) ($u['displayName'] ?? $cleanUsername),
                        $cleanRole,
                        $pwdHash,
                        $pwdSalt,
                        (string) ($u['aadharNumber'] ?? ''),
                        json_encode($perms, JSON_UNESCAPED_UNICODE),
                        json_encode(array_values($slabs), JSON_UNESCAPED_UNICODE),
                        (string) ($u['commissionMode'] ?? 'flat_slab'),
                        $activeInt,
                        $ts,
                        $uid,
                        $companyId,
                    ]);
                } else {
                    try {
                        $this->pdo->prepare(
                            'INSERT INTO company_users (
                                id, company_id, username, display_name, role, password_hash, password_salt,
                                aadhar_number, permissions_json, commission_slabs_json, commission_mode, active, created_at, updated_at, deleted_at
                             ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)'
                        )->execute([
                            $uid,
                            $companyId,
                            $cleanUsername,
                            (string) ($u['displayName'] ?? $cleanUsername),
                            $cleanRole,
                            $pwdHash,
                            $pwdSalt,
                            (string) ($u['aadharNumber'] ?? ''),
                            json_encode($perms, JSON_UNESCAPED_UNICODE),
                            json_encode(array_values($slabs), JSON_UNESCAPED_UNICODE),
                            (string) ($u['commissionMode'] ?? 'flat_slab'),
                            $activeInt,
                            (int) ($u['createdAt'] ?? $now),
                            $ts,
                        ]);
                        $activeCount++;
                    } catch (PDOException $e) {
                        // Skip duplicate username conflict gracefully
                    }
                }
            }
        }

        $nextRev = max(((int) ($company['sync_revision'] ?? 0)) + 1, (int) ($payload['revision'] ?? 0), 1);
        $numJson = isset($payload['numberSettings'])
            ? json_encode($payload['numberSettings'], JSON_UNESCAPED_UNICODE)
            : ($metaRow ? (string) $metaRow['number_settings_json'] : '{}');
        $stockJson = isset($payload['stockAlertSettings'])
            ? json_encode($payload['stockAlertSettings'], JSON_UNESCAPED_UNICODE)
            : ($metaRow ? (string) $metaRow['stock_alert_settings_json'] : '{}');

        $this->pdo->prepare(
            'INSERT INTO company_meta (company_id, number_settings_json, stock_alert_settings_json, deleted_ids_json, last_modified_by, updated_at)
             VALUES (?, ?, ?, ?, ?, ?)
             ON DUPLICATE KEY UPDATE
               number_settings_json = VALUES(number_settings_json),
               stock_alert_settings_json = VALUES(stock_alert_settings_json),
               deleted_ids_json = VALUES(deleted_ids_json),
               last_modified_by = VALUES(last_modified_by),
               updated_at = VALUES(updated_at)'
        )->execute([
            $companyId,
            $numJson,
            $stockJson,
            json_encode((object) $mergedDeleted),
            $callerUsername !== '' ? $callerUsername : (string) ($payload['lastModifiedBy'] ?? ''),
            $now,
        ]);

        $this->pdo->prepare('UPDATE companies SET sync_revision = ?, last_synced_at = ?, updated_at = ? WHERE id = ?')
            ->execute([$nextRev, $now, $now, $companyId]);

        return ['revision' => $nextRev, 'updatedAt' => $now];
    }

    // ---- Analytics & Live Company Data ----
    public function getOverviewStats(): array {
        $c = $this->pdo->query(
            "SELECT COUNT(*) AS total,
                    SUM(CASE WHEN license_status = 'ACTIVE' THEN 1 ELSE 0 END) AS active_count,
                    SUM(CASE WHEN license_status != 'ACTIVE' THEN 1 ELSE 0 END) AS inactive_count
             FROM companies"
        )->fetch() ?: [];

        $u = $this->pdo->query('SELECT COUNT(*) AS total FROM company_users WHERE deleted_at = 0')->fetch() ?: [];

        $inv = $this->pdo->query(
            "SELECT COUNT(*) AS total_bills,
                    COALESCE(SUM(CASE WHEN status != 'cancelled' THEN grand_total ELSE 0 END), 0) AS total_revenue,
                    COALESCE(SUM(CASE WHEN status != 'cancelled' THEN paid_amount ELSE 0 END), 0) AS total_paid
             FROM company_invoices WHERE deleted_at = 0 AND trashed_at = 0"
        )->fetch() ?: [];

        return [
            'driver' => 'mysql',
            'totalCompanies' => (int) ($c['total'] ?? 0),
            'activeCompanies' => (int) ($c['active_count'] ?? 0),
            'inactiveCompanies' => (int) ($c['inactive_count'] ?? 0),
            'totalUsers' => (int) ($u['total'] ?? 0),
            'totalBills' => (int) ($inv['total_bills'] ?? 0),
            'totalRevenue' => (float) ($inv['total_revenue'] ?? 0),
            'totalPaid' => (float) ($inv['total_paid'] ?? 0),
            'recentLogs' => $this->listRecentAuditLogs(20),
        ];
    }

    public function getCompanyBills(string $companyId, int $limit = 150): array {
        $safeLimit = max(1, min(300, $limit));
        $st = $this->pdo->prepare(
            'SELECT id, invoice_number, invoice_type, invoice_date, client_name,
                    grand_total, tax_total, paid_amount, status, created_by_user_name, updated_at
             FROM company_invoices
             WHERE company_id = ? AND deleted_at = 0 AND trashed_at = 0
             ORDER BY invoice_date DESC, updated_at DESC
             LIMIT ?'
        );
        $st->bindValue(1, $companyId, PDO::PARAM_STR);
        $st->bindValue(2, $safeLimit, PDO::PARAM_INT);
        $st->execute();
        $rows = $st->fetchAll();
        foreach ($rows as &$r) {
            $r['grand_total'] = (float) ($r['grand_total'] ?? 0);
            $r['tax_total'] = (float) ($r['tax_total'] ?? 0);
            $r['paid_amount'] = (float) ($r['paid_amount'] ?? 0);
            $r['updated_at'] = (int) ($r['updated_at'] ?? 0);
        }
        return $rows;
    }

    public function getCompanyStats(string $companyId): array {
        $st1 = $this->pdo->prepare(
            "SELECT COUNT(*) AS bill_count,
                    COALESCE(SUM(CASE WHEN status != 'cancelled' THEN grand_total ELSE 0 END), 0) AS total_sales,
                    COALESCE(SUM(CASE WHEN status != 'cancelled' THEN paid_amount ELSE 0 END), 0) AS total_paid,
                    COALESCE(SUM(CASE WHEN status != 'cancelled' THEN tax_total ELSE 0 END), 0) AS total_tax
             FROM company_invoices WHERE company_id = ? AND deleted_at = 0 AND trashed_at = 0"
        );
        $st1->execute([$companyId]);
        $inv = $st1->fetch() ?: [];

        $st2 = $this->pdo->prepare(
            'SELECT entity_type, COUNT(*) AS cnt
             FROM company_records
             WHERE company_id = ? AND deleted_at = 0
             GROUP BY entity_type'
        );
        $st2->execute([$companyId]);
        $counts = [];
        foreach ($st2->fetchAll() as $r) {
            $counts[(string) $r['entity_type']] = (int) $r['cnt'];
        }

        return [
            'billCount' => (int) ($inv['bill_count'] ?? 0),
            'totalSales' => (float) ($inv['total_sales'] ?? 0),
            'totalPaid' => (float) ($inv['total_paid'] ?? 0),
            'totalTax' => (float) ($inv['total_tax'] ?? 0),
            'clientCount' => (int) ($counts['client'] ?? 0),
            'productCount' => (int) ($counts['product'] ?? 0),
            'purchaseCount' => (int) ($counts['purchase'] ?? 0),
            'expenseCount' => (int) ($counts['expense'] ?? 0),
        ];
    }
}
