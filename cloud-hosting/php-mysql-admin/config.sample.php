<?php
/**
 * GST Billing Commercial PHP + MySQL Admin Panel Configuration.
 *
 * SETUP:
 * 1. Rename/copy this file to `config.php` in the same folder on your hosting.
 * 2. Fill in your MySQL database details from cPanel / Hostinger hPanel / Plesk.
 * 3. NEVER share or commit `config.php` publicly.
 */

if (isset($_SERVER['SCRIPT_FILENAME']) && basename($_SERVER['SCRIPT_FILENAME']) === basename(__FILE__)) {
    http_response_code(403);
    exit('Forbidden');
}

return [
    // MySQL Database Credentials (from cPanel -> MySQL Databases or Hostinger -> Databases)
    'DB_HOST' => 'localhost',
    'DB_PORT' => '3306',
    'DB_NAME' => '',
    'DB_USER' => '',
    'DB_PASS' => '',

    // Optional: Hard-lock Super Admin Password here (min 8 chars).
    // Leave empty '' to set your Super Admin password directly from the browser on first visit!
    'SUPER_ADMIN_PASSWORD' => '',

    // Optional: Random 32+ character secret for signing login tokens.
    // Leave empty '' to auto-generate and store securely in MySQL on first run.
    'SESSION_SECRET' => '',

    // Optional: Master API key (only if you want legacy master-key sync in Settings).
    'SYNC_API_KEY' => '',

    // Maximum incoming sync JSON payload size in bytes (default 10 MB)
    'MAX_PAYLOAD_BYTES' => 10 * 1024 * 1024,
];
