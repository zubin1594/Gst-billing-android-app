<?php
declare(strict_types=1);

/**
 * Copy this file to config.php on your cloud hosting and replace
 * the placeholder below with your own strong random secret (24+ chars).
 * Enter the exact same Secret API Key in the Android app under Settings -> Cloud Sync.
 */
define('SYNC_API_KEY', 'REPLACE_WITH_YOUR_STRONG_SECRET_KEY_MIN_16_CHARS');

// Maximum JSON backup payload size (default 10 MB)
define('MAX_PAYLOAD_BYTES', 10 * 1024 * 1024);
