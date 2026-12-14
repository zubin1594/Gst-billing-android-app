# GST Billing — PHP + MySQL Commercial Admin Panel & Sync Server

100% Pure **PHP 7.4/8.x + MySQL / MariaDB** multi-company SaaS Admin Panel and Android Sync Server. Works directly on **Hostinger (hPanel), cPanel, GoDaddy, Bluehost, Plesk, or any Cloud VPS** — no Node.js or SSH needed!

## Files to Upload (`cloud-hosting/php-mysql-admin/`)

| File | Purpose |
| --- | --- |
| `index.php` | Commercial Multi-Tenant Web Admin Panel UI |
| `api.php` | Super Admin APIs (Companies, Licenses, Users, Live Bills, Audit Logs) |
| `sync.php` | Android App Login & Real-Time Company Sync Endpoint |
| `db.php` | PDO MySQL multi-tenant database engine, PBKDF2-SHA256 & signed tokens |
| `schema.sql` | MySQL database tables (auto-runs on first visit OR import in phpMyAdmin) |
| `config.sample.php` | Rename to `config.php` and fill your MySQL DB details |
| `.htaccess` | Passes `Authorization` header to PHP & blocks public access to `config.php` / `db.php` / `schema.sql` |

---

## Step-by-Step Hosting Setup (cPanel / Hostinger hPanel)

### Step 1: MySQL Database Banayein
1. Apne Hosting Control Panel (**cPanel → MySQL® Database Wizard** ya **Hostinger hPanel → Databases → Management**) mein jayein.
2. Naya **Database Name** banayein (e.g., `u12345_gstbilling`).
3. Naya **MySQL Username** aur strong **Password** banayein aur us user ko **ALL PRIVILEGES** assign karein.
4. *(Optional)* **phpMyAdmin** khol kar apna database select karein → **Import** tab → `schema.sql` upload karke **Go** dabayein. *(Agar import na bhi karein, `db.php` first visit par saare 8 tables automatically bana dega!)*

### Step 2: Files Upload Karein
1. **File Manager** kholein → `public_html` ke andar ek naya folder banayein: `gst-admin` (ya apna subdomain folder jaise `admin.yourdomain.com`).
2. `cloud-hosting/php-mysql-admin/` ke saare **7 files** us folder mein upload karein (make sure hidden `.htaccess` file bhi upload ho!).
3. `config.sample.php` ko rename/copy karke **`config.php`** banayein.
4. `config.php` ko Edit karein aur apni MySQL details daalein:
   ```php
   'DB_HOST' => 'localhost',
   'DB_PORT' => '3306',
   'DB_NAME' => 'u12345_gstbilling',
   'DB_USER' => 'u12345_gstuser',
   'DB_PASS' => 'your-strong-mysql-password',
   ```
   *(Optional: `SUPER_ADMIN_PASSWORD` khali chhod dein — first time browser kholne par aap khud apna Super Admin password set kar paayenge!)*
5. Ensure **HTTPS (SSL)** is enabled on your domain (free Let's Encrypt SSL in cPanel/Hostinger).

### Step 3: Web Admin Panel Setup & Pehli Company Banayein
1. Phone ya laptop Chrome mein kholein: `https://yourdomain.com/gst-admin/`
2. **First-Time Super Admin Setup** screen aayegi → apna strong Super Admin password (min 8 characters) set karein.
3. **+ New Company** button dabayein:
   - **Company Name**: e.g., `Apex Traders Pvt Ltd`
   - **Company Code**: e.g., `APEX01` *(Play Store users yahi code app mein daalenge)*
   - **License Plan / Max Users / Expiry Date**: set karein
   - **Initial Company Admin**: Admin ka Username & Password set karein.
4. Company ke andar jaakar **Team Users → + Add User** se jitne chahe **Manager** aur **Staff** accounts banayein.

### Step 4: Android App / Play Store APK Connect Karein
1. Web Admin Panel ke top box se **Copy Sync URL** dabayein (e.g., `https://yourdomain.com/gst-admin/sync.php`).
2. GitHub repo → **Settings → Secrets and variables → Actions → Variables** mein jayein:
   - **`DEFAULT_SYNC_SERVER_URL`** = `https://yourdomain.com/gst-admin/sync.php`
   - *(Commercial Play Store build ke liye `DEFAULT_SYNC_WORKSPACE_ID` khali chhod dein taaki har company apna Company Code daal sake.)*
3. GitHub Actions se fresh APK/AAB build karein.
4. Ab koi bhi customer jab app kholega:
   - Role select karega (**Admin / Manager / Staff**)
   - **Company Code** (`APEX01`), **Username**, aur **Password** daalega
   - **Sign In** tap karte hi saare products, clients, users aur bills MySQL se automatically sync ho jayenge!
