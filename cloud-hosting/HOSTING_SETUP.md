# Multi-User Cloud Sync & Team Login Server Setup Guide

This backend lets **Admin**, **Manager**, and **Staff** phones stay connected to the same workspace so **every bill created by Admin, Manager, or Staff automatically syncs across all devices**—while keeping Admin-only screens locked behind Admin login.

You only need **ONE** of the two options below.

---

## Option A: Free Hosting on Render.com (No PC Needed — Works from Phone + GitHub)

1. Push this project to your **GitHub repository**.
2. Open [https://render.com](https://render.com) in Chrome on your phone and sign in with **GitHub**.
3. Tap **New + → Web Service** and choose your GitHub repository.
4. Set these exact fields:
   - **Root Directory:** `cloud-hosting/node`
   - **Runtime:** `Node`
   - **Build Command:** *(leave empty)*
   - **Start Command:** `npm start`
   - **Instance Type:** `Free` (or Starter with Persistent Disk if you want data to survive restarts—note: on Free tier without disk, Render resets local files on redeploy, so for production business use, attach a Persistent Disk mounted at `/var/data` with `DATA_DIR=/var/data` OR use Option B cPanel PHP hosting).
5. Under **Environment Variables**, add:
   - `SYNC_API_KEY` = any strong secret password (at least 16 characters, e.g. `MyBizSync#2026SecretKey99`)
6. Tap **Create Web Service** and wait ~1 minute. Render will give you a live URL like:
   `https://gst-billing-sync.onrender.com`
   Your **Sync Server URL** is:
   `https://gst-billing-sync.onrender.com/sync`

---

## Option B: Shared / cPanel PHP Hosting (Hostinger / GoDaddy / Namecheap — Best for Permanent Storage)

Upload these 3 files from `cloud-hosting/php/` into a folder on your hosting (for example `/public_html/gst-sync/`):

1. `sync.php`
2. `.htaccess`
3. `config.sample.php` → rename it to **`config.php`** on your server

Then:
1. Open `config.php` and replace `SYNC_API_KEY` with a strong random secret key (16+ characters).
2. Ensure HTTPS (SSL) is enabled on your domain.
3. Your **Sync Server URL** is:
   `https://yourdomain.com/gst-sync/sync.php`

---

## Step 2: Connect Admin Phone & Create Manager / Staff Accounts

1. Open the Android app on the **Admin phone**.
2. On the start screen, select **Admin** → complete **New Business Setup** (set your Admin username & password).
3. Go to **Settings & Sync → Cloud Sync (Multi-User Hosting)**:
   - **Sync Server URL:** `https://...` (from Option A or B)
   - **Workspace ID:** e.g. `my-shop-01`
   - **Secret API Key:** the exact `SYNC_API_KEY` from your server
   - Turn on **Enable Cloud Sync** & **Auto-sync**, then tap **Sync Now**.
4. Go to **Team & Users** → tap **Add User / Admin**:
   - Choose **Manager** or **Staff**
   - Enter their **Full Name**, **Username (Login ID)**, and **Password**
   - Tap **Create User** (automatically syncs to your server!).
5. Tap **Copy / Share Team Link Code** in **Team & Users** (or Settings) and send it to your Manager/Staff on WhatsApp along with their Username & Password. *(The Team Link Code never exposes your master Secret API Key!)*

---

## Step 3: Login on Manager / Staff Phones (Automatic Sync!)

1. Install the same APK on the Manager or Staff phone.
2. On the start screen, they tap **Manager** or **Staff** (they will **never** auto-enter Admin!).
3. Paste the **Team Link Code** once (skip this step if you used Optional Step 4 below).
4. Enter the **Username** and **Password** created by Admin and tap **Sign In**.
5. The app automatically verifies their account on the server, links to the same workspace with a secure session token, and **syncs all bills across Admin, Manager, and Staff**!

---

## Optional Step 4: Zero-Setup APK for Staff (No Link Code Needed!)

If you build your APK via **GitHub Actions**, you can pre-configure your Server URL and Workspace ID so Staff/Manager phones don't even have to paste a Team Link Code:

1. In your GitHub repo, open **Settings → Secrets and variables → Actions → Variables** tab.
2. Add two **Repository Variables**:
   - `DEFAULT_SYNC_SERVER_URL` = `https://yourdomain.com/gst-sync/sync.php` (or your Render `/sync` URL)
   - `DEFAULT_SYNC_WORKSPACE_ID` = `my-shop-01`
3. Run the **Build Android APK** workflow.
4. Now when anyone installs that APK, they only tap **Admin / Manager / Staff**, type their **Username & Password**, and sign in immediately!
