# GST Billing — Commercial Multi-Tenant SQL Admin Panel & Sync Server

A production-ready **Company-Based Commercial SaaS Admin Panel + Mobile Sync Backend** designed for publishing and licensing the GST Billing Android app on Google Play Store at scale.

## Key Capabilities

- **Multi-Company (Multi-Tenant) SQL Architecture**: Every company has its own isolated **Company Code** (e.g. `APEX01`), users, bills, products, raw materials, clients, purchases, expenses, and cashbooks.
- **PostgreSQL + Zero-Config SQLite**:
  - Set `DATABASE_URL` to use **PostgreSQL** (Render Managed Postgres, Supabase, Neon, Railway, AWS RDS) for commercial Play Store scale.
  - Leave `DATABASE_URL` empty to run on Node.js built-in SQLite (`node:sqlite`) for quick testing or single-server hosting.
- **Commercial License Management**:
  - Assign plans (`TRIAL`, `STARTER`, `PRO`, `ENTERPRISE`), `max_users` seat limits, and license expiry dates per company.
  - Instantly **Suspend / Activate** a company license from the Web Admin Panel — mobile logins and syncs are blocked immediately.
- **Zero-Confusion Mobile Login**:
  - Users you create in the SQL Admin Panel (`Admin`, `Manager`, `Staff`) work immediately on any Android phone.
  - Bake your server URL once into the Play Store APK via `DEFAULT_SYNC_SERVER_URL`, so customers only type **Company Code + Username + Password** (no server URL or secret key needed!).
  - Every bill created by Admin, Manager, or Staff automatically syncs across all devices of that company AND appears live in the SQL Admin Panel.

---

## 1-Click Deployment on Render (Phone-Friendly, No PC Needed)

1. Push this repository to **GitHub**.
2. Open **[render.com](https://render.com)** on your phone Chrome browser and sign in with GitHub.
3. Tap **New + → Blueprint** (or **New + → Web Service**):
   - **Blueprint (Recommended — auto-creates PostgreSQL + Web Admin Panel)**:
     - Select your GitHub repo and point it to `cloud-hosting/sql-admin-panel/render.yaml`.
     - Render automatically creates a PostgreSQL database and links `DATABASE_URL` + `SESSION_SECRET`.
   - **Manual Web Service**:
     - **Root Directory**: `cloud-hosting/sql-admin-panel`
     - **Build Command**: `npm install`
     - **Start Command**: `node server.js`
     - **Environment Variables**:
       - `DATABASE_URL`: *(Your PostgreSQL connection string from Render/Neon/Supabase)*
       - `SUPER_ADMIN_PASSWORD`: *(Your strong Super Admin password, min 8 chars — optional, or set it on first visit in the browser)*
       - `SESSION_SECRET`: *(Any random 32+ character string)*
4. Open your live Render URL (e.g. `https://gst-billing-sql-admin.onrender.com`) in Chrome:
   - Set/enter your **Super Admin Password**.
   - Click **+ New Company** → enter Company Name, Company Code (e.g. `APEX01`), Max Users, and the initial **Company Admin** username & password.
   - Add **Manager** and **Staff** accounts inside that company.

---

## Connect Your Play Store / Commercial Android APK (Zero Setup for Customers)

In your GitHub repository:
1. Go to **Settings → Secrets and variables → Actions → Variables**.
2. Add variable:
   - **`DEFAULT_SYNC_SERVER_URL`** = `https://your-render-app.onrender.com/sync`
   *(Leave `DEFAULT_SYNC_WORKSPACE_ID` blank for commercial Play Store builds so every company types their own Company Code!)*
3. Re-run the **Build APK** GitHub Action (or build a Play Store AAB).

Now whenever any customer installs the app from the Play Store:
1. They tap **Admin**, **Manager**, or **Staff**.
2. Enter their **Company Code** (e.g. `APEX01`), **Username**, and **Password**.
3. Tap **Sign In** — all their company products, clients, users, and bills sync automatically!

---

## API Overview

| Endpoint | Purpose |
| --- | --- |
| `GET /` | Commercial Web Admin Panel UI |
| `GET /health` | Health & active SQL engine check |
| `POST /sync?action=login&workspace=<CODE>` | Mobile Admin / Manager / Staff login (verifies license + PBKDF2 password, returns signed session token + company data) |
| `GET /sync?workspace=<CODE>` | Mobile pull latest SQL company data |
| `POST /sync?workspace=<CODE>` | Mobile push & merge bills/data into SQL tables |
| `/api/admin/*` | Super Admin company, license, user & live bill management APIs |
