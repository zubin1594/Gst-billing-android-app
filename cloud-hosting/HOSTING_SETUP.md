# Self-Hosted Cloud Sync Setup Guide

Upload **either** the PHP files (for cPanel / Hostinger / GoDaddy / shared hosting) **or** the Node.js server (for VPS / Render / Railway / DigitalOcean).

---

## Option A: Shared / cPanel PHP Hosting (Recommended & Easiest)

Upload these 3 files from `cloud-hosting/php/` into a folder on your hosting (for example `/public_html/gst-sync/`):

1. `sync.php`
2. `.htaccess`
3. `config.sample.php` → rename it to **`config.php`** on your server

Then:
1. Open `config.php` and replace `SYNC_API_KEY` with a strong random secret key (e.g. 24+ characters).
2. Ensure HTTPS (SSL) is active on your domain.
3. The server will automatically create a protected `data/` subfolder (blocked from direct browser downloads by `.htaccess`).
4. In the Android app (**Settings → Cloud Sync**), enter:
   - **Sync Server URL:** `https://yourdomain.com/gst-sync/sync.php`
   - **Workspace ID:** e.g. `my-company-01` (same ID on every user/admin phone)
   - **Secret API Key:** the exact key from `config.php`
   - Turn on **Enable Cloud Sync** & **Auto-sync**, then tap **Sync Now**.

---

## Option B: Node.js / VPS Cloud Hosting

Upload `cloud-hosting/node/server.js` (zero npm dependencies, requires Node.js 18+).

Run behind HTTPS (Nginx / Caddy / Cloudflare):
```bash
SYNC_API_KEY="your-strong-secret-key-here" PORT=8787 node server.js
```

In the Android app (**Settings → Cloud Sync**), enter:
- **Sync Server URL:** `https://sync.yourdomain.com/sync`
- **Workspace ID:** e.g. `my-company-01`
- **Secret API Key:** the exact `SYNC_API_KEY` value
