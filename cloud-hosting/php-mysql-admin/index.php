<?php
header('Content-Type: text/html; charset=utf-8');
header('Cache-Control: no-cache');
header('X-Content-Type-Options: nosniff');
header('X-Frame-Options: DENY');
header('Referrer-Policy: no-referrer');
header("Content-Security-Policy: default-src 'self'; style-src 'self' 'unsafe-inline'; script-src 'self' 'unsafe-inline'; img-src 'self' data:; connect-src 'self'; base-uri 'none'; frame-ancestors 'none'");
?><!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>GST Billing — PHP + MySQL Commercial Admin Panel</title>
  <style>
    :root {
      --bg: #0b1120;
      --surface: #111827;
      --surface-2: #1a2336;
      --border: #263249;
      --text: #f1f5f9;
      --muted: #94a3b8;
      --primary: #3b82f6;
      --primary-hover: #2563eb;
      --green: #10b981;
      --amber: #f59e0b;
      --red: #ef4444;
      --purple: #8b5cf6;
      --radius: 14px;
    }
    * { box-sizing: border-box; margin: 0; padding: 0; }
    body {
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Inter, sans-serif;
      background: var(--bg);
      color: var(--text);
      line-height: 1.45;
      min-height: 100vh;
      -webkit-font-smoothing: antialiased;
    }
    button, input, select {
      font-family: inherit;
      font-size: 14px;
    }
    .container {
      max-width: 1120px;
      margin: 0 auto;
      padding: 16px;
    }
    .hidden { display: none !important; }

    .auth-wrap {
      min-height: 100vh;
      display: flex;
      align-items: center;
      justify-content: center;
      padding: 20px;
    }
    .auth-card {
      width: 100%;
      max-width: 440px;
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: 18px;
      padding: 28px 24px;
      box-shadow: 0 20px 50px rgba(0, 0, 0, 0.45);
    }
    .brand-pill {
      display: inline-flex;
      align-items: center;
      gap: 8px;
      background: rgba(59, 130, 246, 0.14);
      color: #93c5fd;
      border: 1px solid rgba(59, 130, 246, 0.35);
      border-radius: 999px;
      padding: 5px 12px;
      font-size: 12px;
      font-weight: 600;
      margin-bottom: 14px;
    }
    .auth-card h1 { font-size: 22px; margin-bottom: 6px; }
    .auth-card p { color: var(--muted); font-size: 13px; margin-bottom: 18px; }

    .topbar {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: 12px;
      padding: 14px 18px;
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: var(--radius);
      margin-bottom: 16px;
    }
    .topbar-left h1 {
      font-size: 18px;
      font-weight: 700;
      display: flex;
      align-items: center;
      gap: 8px;
      flex-wrap: wrap;
    }
    .topbar-left p { font-size: 12px; color: var(--muted); margin-top: 2px; }
    .topbar-actions { display: flex; gap: 8px; flex-wrap: wrap; }

    .badge {
      display: inline-flex;
      align-items: center;
      padding: 3px 9px;
      border-radius: 999px;
      font-size: 11px;
      font-weight: 700;
      letter-spacing: 0.3px;
      text-transform: uppercase;
      white-space: nowrap;
    }
    .badge-blue { background: rgba(59,130,246,0.16); color: #93c5fd; border: 1px solid rgba(59,130,246,0.35); }
    .badge-green { background: rgba(16,185,129,0.16); color: #6ee7b7; border: 1px solid rgba(16,185,129,0.35); }
    .badge-amber { background: rgba(245,158,11,0.16); color: #fcd34d; border: 1px solid rgba(245,158,11,0.35); }
    .badge-red { background: rgba(239,68,68,0.16); color: #fca5a5; border: 1px solid rgba(239,68,68,0.35); }
    .badge-purple { background: rgba(139,92,246,0.18); color: #c4b5fd; border: 1px solid rgba(139,92,246,0.35); }
    .badge-muted { background: rgba(148,163,184,0.14); color: #cbd5e1; border: 1px solid rgba(148,163,184,0.28); }

    .btn {
      display: inline-flex;
      align-items: center;
      justify-content: center;
      gap: 6px;
      padding: 9px 14px;
      border-radius: 10px;
      border: 1px solid var(--border);
      background: var(--surface-2);
      color: var(--text);
      font-weight: 600;
      cursor: pointer;
      transition: background 0.15s;
      min-height: 38px;
    }
    .btn:hover { background: #233049; }
    .btn:disabled { opacity: 0.55; cursor: not-allowed; }
    .btn-primary { background: var(--primary); border-color: var(--primary); color: #fff; }
    .btn-primary:hover { background: var(--primary-hover); }
    .btn-danger { background: rgba(239,68,68,0.14); border-color: rgba(239,68,68,0.4); color: #fca5a5; }
    .btn-danger:hover { background: rgba(239,68,68,0.24); }
    .btn-success { background: rgba(16,185,129,0.15); border-color: rgba(16,185,129,0.4); color: #6ee7b7; }
    .btn-sm { padding: 6px 10px; font-size: 12px; min-height: 32px; border-radius: 8px; }
    .btn-full { width: 100%; }

    .card {
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: var(--radius);
      padding: 16px;
      margin-bottom: 16px;
    }
    .kpi-grid {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(175px, 1fr));
      gap: 12px;
      margin-bottom: 16px;
    }
    .kpi-card {
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: var(--radius);
      padding: 14px 16px;
    }
    .kpi-label { font-size: 12px; color: var(--muted); margin-bottom: 6px; }
    .kpi-value { font-size: 22px; font-weight: 800; letter-spacing: -0.3px; }
    .kpi-sub { font-size: 11px; color: var(--muted); margin-top: 4px; }

    .endpoint-box {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: 10px;
      background: linear-gradient(135deg, rgba(59,130,246,0.12), rgba(16,185,129,0.08));
      border: 1px solid rgba(59,130,246,0.32);
      border-radius: var(--radius);
      padding: 14px 16px;
      margin-bottom: 16px;
    }
    .endpoint-url {
      font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
      font-size: 13px;
      color: #bfdbfe;
      word-break: break-all;
      margin-top: 4px;
    }

    .tabs { display: flex; gap: 8px; flex-wrap: wrap; margin-bottom: 14px; }
    .tab-btn {
      padding: 8px 14px;
      border-radius: 10px;
      border: 1px solid var(--border);
      background: var(--surface);
      color: var(--muted);
      font-weight: 600;
      cursor: pointer;
    }
    .tab-btn.active {
      background: rgba(59,130,246,0.18);
      border-color: var(--primary);
      color: #fff;
    }

    .toolbar {
      display: flex;
      flex-wrap: wrap;
      gap: 10px;
      align-items: center;
      justify-content: space-between;
      margin-bottom: 14px;
    }
    .toolbar-left { display: flex; flex-wrap: wrap; gap: 8px; flex: 1; min-width: 220px; }

    .field { margin-bottom: 12px; }
    .field label { display: block; font-size: 12px; font-weight: 600; color: #cbd5e1; margin-bottom: 5px; }
    .input, .select {
      width: 100%;
      background: var(--bg);
      color: var(--text);
      border: 1px solid var(--border);
      border-radius: 10px;
      padding: 10px 12px;
      outline: none;
    }
    .input:focus, .select:focus { border-color: var(--primary); }
    .form-grid {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(210px, 1fr));
      gap: 12px;
    }

    .company-list { display: grid; gap: 12px; }
    .company-item {
      background: var(--surface-2);
      border: 1px solid var(--border);
      border-radius: 12px;
      padding: 14px 16px;
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: 12px;
    }
    .company-title-row { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; margin-bottom: 4px; }
    .company-name { font-size: 16px; font-weight: 700; }
    .company-meta { font-size: 12px; color: var(--muted); display: flex; flex-wrap: wrap; gap: 12px; margin-top: 6px; }
    .code-chip {
      font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
      font-size: 12px;
      font-weight: 700;
      background: rgba(59,130,246,0.16);
      color: #93c5fd;
      border: 1px dashed rgba(59,130,246,0.45);
      padding: 2px 8px;
      border-radius: 7px;
      cursor: pointer;
    }

    .table-wrap { overflow-x: auto; }
    table { width: 100%; border-collapse: collapse; font-size: 13px; }
    th, td { text-align: left; padding: 10px; border-bottom: 1px solid var(--border); white-space: nowrap; }
    th { color: var(--muted); font-size: 11px; text-transform: uppercase; letter-spacing: 0.4px; }

    .modal-backdrop {
      position: fixed;
      inset: 0;
      background: rgba(2, 6, 23, 0.78);
      display: flex;
      align-items: center;
      justify-content: center;
      padding: 16px;
      z-index: 1000;
    }
    .modal-card {
      width: 100%;
      max-width: 560px;
      max-height: 92vh;
      overflow-y: auto;
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: 16px;
      padding: 20px;
    }
    .modal-header { display: flex; align-items: center; justify-content: space-between; margin-bottom: 14px; }
    .modal-header h2 { font-size: 18px; }
    .modal-footer { display: flex; justify-content: flex-end; gap: 8px; margin-top: 16px; }
    .divider { border: none; border-top: 1px solid var(--border); margin: 14px 0; }
    .section-subtitle { font-size: 13px; font-weight: 700; color: #93c5fd; margin-bottom: 10px; }

    .alert { padding: 10px 12px; border-radius: 10px; font-size: 13px; margin-bottom: 12px; }
    .alert-error { background: rgba(239,68,68,0.14); border: 1px solid rgba(239,68,68,0.4); color: #fecaca; }
    .alert-info { background: rgba(59,130,246,0.12); border: 1px solid rgba(59,130,246,0.35); color: #bfdbfe; }
    .toast {
      position: fixed;
      bottom: 20px;
      right: 20px;
      background: #0f172a;
      color: #fff;
      border: 1px solid var(--primary);
      border-radius: 12px;
      padding: 12px 16px;
      font-size: 13px;
      font-weight: 600;
      box-shadow: 0 12px 30px rgba(0,0,0,0.45);
      z-index: 2000;
      max-width: 360px;
    }
    .empty-state { text-align: center; padding: 28px 16px; color: var(--muted); font-size: 13px; }
  </style>
</head>
<body>

  <!-- AUTH / FIRST-RUN SETUP VIEW -->
  <div id="authView" class="auth-wrap">
    <div class="auth-card">
      <div class="brand-pill">GST Billing SaaS • PHP + MySQL Panel</div>
      <h1 id="authTitle">Super Admin Sign In</h1>
      <p id="authSubtitle">Manage licensed companies, create Admin/Manager/Staff accounts, and monitor live synced invoices.</p>

      <div id="authError" class="alert alert-error hidden"></div>

      <form id="authForm">
        <div class="field">
          <label for="superPassword" id="passwordLabel">Super Admin Password</label>
          <input id="superPassword" type="password" class="input" placeholder="Enter strong password" required autocomplete="current-password" />
        </div>
        <div class="field hidden" id="confirmPasswordWrap">
          <label for="superPasswordConfirm">Confirm Super Admin Password</label>
          <input id="superPasswordConfirm" type="password" class="input" placeholder="Re-enter password (min 8 chars)" autocomplete="new-password" />
        </div>
        <button id="authSubmitBtn" type="submit" class="btn btn-primary btn-full">Sign In</button>
      </form>
    </div>
  </div>

  <!-- MAIN ADMIN DASHBOARD -->
  <div id="appView" class="container hidden">
    <header class="topbar">
      <div class="topbar-left">
        <h1>
          GST Billing Admin Panel
          <span class="badge badge-blue">PHP + MySQL</span>
        </h1>
        <p>Commercial Multi-Company Licensing, User Provisioning &amp; Live Mobile Sync</p>
      </div>
      <div class="topbar-actions">
        <button id="refreshBtn" class="btn btn-sm" type="button">Refresh</button>
        <button id="logoutBtn" class="btn btn-sm btn-danger" type="button">Sign Out</button>
      </div>
    </header>

    <div class="endpoint-box">
      <div>
        <div style="font-size:12px;font-weight:700;color:#93c5fd;">MOBILE APP SYNC SERVER URL</div>
        <div id="syncEndpointDisplay" class="endpoint-url"></div>
        <div style="font-size:11px;color:var(--muted);margin-top:4px;">
          Bake this URL into your Play Store APK (<code>DEFAULT_SYNC_SERVER_URL</code>) so customers only enter <strong>Company Code + Username + Password</strong>.
        </div>
      </div>
      <button id="copySyncUrlBtn" class="btn btn-sm btn-primary" type="button">Copy Sync URL</button>
    </div>

    <!-- OVERVIEW VIEW -->
    <div id="mainListView">
      <div class="kpi-grid" id="kpiGrid"></div>

      <div class="tabs">
        <button id="tabCompanies" class="tab-btn active" type="button">Companies</button>
        <button id="tabLogs" class="tab-btn" type="button">Activity Log</button>
      </div>

      <div id="companiesSection" class="card">
        <div class="toolbar">
          <div class="toolbar-left">
            <input id="companySearch" type="search" class="input" style="max-width:280px;" placeholder="Search company, code, GSTIN, owner..." />
            <select id="statusFilter" class="select" style="max-width:160px;">
              <option value="ALL">All Licenses</option>
              <option value="ACTIVE">Active</option>
              <option value="SUSPENDED">Suspended</option>
              <option value="EXPIRED">Expired</option>
            </select>
          </div>
          <button id="openCreateCompanyBtn" class="btn btn-primary" type="button">+ New Company</button>
        </div>
        <div id="companyList" class="company-list"></div>
      </div>

      <div id="logsSection" class="card hidden">
        <div style="font-weight:700;margin-bottom:10px;">Recent Platform &amp; Sync Activity</div>
        <div class="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Time</th>
                <th>Company</th>
                <th>Actor</th>
                <th>Event</th>
                <th>Details</th>
              </tr>
            </thead>
            <tbody id="logsTableBody"></tbody>
          </table>
        </div>
      </div>
    </div>

    <!-- COMPANY DETAIL VIEW -->
    <div id="companyDetailView" class="hidden">
      <div class="card">
        <div class="toolbar" style="margin-bottom:8px;">
          <div style="display:flex;align-items:center;gap:10px;flex-wrap:wrap;">
            <button id="backToCompaniesBtn" class="btn btn-sm" type="button">&larr; All Companies</button>
            <h2 id="detailCompanyName" style="font-size:19px;"></h2>
            <span id="detailCompanyCode" class="code-chip" title="Tap to copy Company Code"></span>
            <span id="detailLicenseBadge" class="badge"></span>
          </div>
          <div style="display:flex;gap:8px;flex-wrap:wrap;">
            <button id="toggleSuspendBtn" class="btn btn-sm" type="button"></button>
            <button id="deleteCompanyBtn" class="btn btn-sm btn-danger" type="button">Delete Company</button>
          </div>
        </div>
        <div id="detailCompanySub" style="font-size:12px;color:var(--muted);"></div>
      </div>

      <div class="tabs">
        <button id="detailTabUsers" class="tab-btn active" type="button">Team Users (Auto-Sync)</button>
        <button id="detailTabBills" class="tab-btn" type="button">Live Synced Bills</button>
        <button id="detailTabLicense" class="tab-btn" type="button">License &amp; Settings</button>
      </div>

      <div id="detailUsersPanel" class="card">
        <div class="alert alert-info">
          Users added or updated here are saved directly in MySQL and work immediately on the Android app. Share the <strong>Company Code + Role + Username + Password</strong> with staff to sign in instantly.
        </div>
        <div class="toolbar">
          <div id="detailUserQuotaText" style="font-size:13px;font-weight:600;"></div>
          <button id="openAddUserBtn" class="btn btn-primary btn-sm" type="button">+ Add User</button>
        </div>
        <div class="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Name</th>
                <th>Username</th>
                <th>Role</th>
                <th>Status</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody id="detailUsersBody"></tbody>
          </table>
        </div>
      </div>

      <div id="detailBillsPanel" class="card hidden">
        <div class="kpi-grid" id="companyStatsGrid"></div>
        <div class="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Invoice #</th>
                <th>Date</th>
                <th>Client</th>
                <th>Created By</th>
                <th>Total</th>
                <th>Status</th>
              </tr>
            </thead>
            <tbody id="detailBillsBody"></tbody>
          </table>
        </div>
      </div>

      <div id="detailLicensePanel" class="card hidden">
        <form id="editCompanyForm">
          <div class="form-grid">
            <div class="field">
              <label for="editCompanyName">Company Name</label>
              <input id="editCompanyName" class="input" required />
            </div>
            <div class="field">
              <label for="editGstin">GSTIN</label>
              <input id="editGstin" class="input" placeholder="22AAAAA0000A1Z5" />
            </div>
            <div class="field">
              <label for="editOwnerName">Owner Name</label>
              <input id="editOwnerName" class="input" />
            </div>
            <div class="field">
              <label for="editOwnerPhone">Owner Phone</label>
              <input id="editOwnerPhone" class="input" />
            </div>
            <div class="field">
              <label for="editOwnerEmail">Owner Email</label>
              <input id="editOwnerEmail" type="email" class="input" />
            </div>
            <div class="field">
              <label for="editPlan">Plan</label>
              <select id="editPlan" class="select">
                <option value="TRIAL">TRIAL</option>
                <option value="STARTER">STARTER</option>
                <option value="PRO">PRO</option>
                <option value="ENTERPRISE">ENTERPRISE</option>
              </select>
            </div>
            <div class="field">
              <label for="editLicenseStatus">License Status</label>
              <select id="editLicenseStatus" class="select">
                <option value="ACTIVE">ACTIVE</option>
                <option value="SUSPENDED">SUSPENDED</option>
                <option value="EXPIRED">EXPIRED</option>
              </select>
            </div>
            <div class="field">
              <label for="editMaxUsers">Max Users Quota</label>
              <input id="editMaxUsers" type="number" min="1" max="500" class="input" required />
            </div>
            <div class="field">
              <label for="editExpiryDate">License Expiry Date (Optional)</label>
              <input id="editExpiryDate" type="date" class="input" />
            </div>
          </div>
          <div style="margin-top:12px;">
            <button type="submit" class="btn btn-primary">Save License &amp; Company Settings</button>
          </div>
        </form>
      </div>
    </div>
  </div>

  <!-- MODAL: CREATE COMPANY -->
  <div id="createCompanyModal" class="modal-backdrop hidden">
    <div class="modal-card">
      <div class="modal-header">
        <h2>Register New Company</h2>
        <button id="closeCreateCompanyBtn" class="btn btn-sm" type="button">Close</button>
      </div>
      <div id="createCompanyError" class="alert alert-error hidden"></div>
      <form id="createCompanyForm">
        <div class="form-grid">
          <div class="field">
            <label for="newCompanyName">Company Name *</label>
            <input id="newCompanyName" class="input" placeholder="e.g. Apex Traders Pvt Ltd" required />
          </div>
          <div class="field">
            <label for="newCompanyCode">Company Code * (for app login)</label>
            <input id="newCompanyCode" class="input" placeholder="e.g. APEX01" required />
          </div>
          <div class="field">
            <label for="newGstin">GSTIN</label>
            <input id="newGstin" class="input" placeholder="Optional" />
          </div>
          <div class="field">
            <label for="newOwnerName">Owner Name</label>
            <input id="newOwnerName" class="input" placeholder="Optional" />
          </div>
          <div class="field">
            <label for="newOwnerPhone">Owner Phone</label>
            <input id="newOwnerPhone" class="input" placeholder="Optional" />
          </div>
          <div class="field">
            <label for="newPlan">License Plan</label>
            <select id="newPlan" class="select">
              <option value="PRO">PRO</option>
              <option value="TRIAL">TRIAL</option>
              <option value="STARTER">STARTER</option>
              <option value="ENTERPRISE">ENTERPRISE</option>
            </select>
          </div>
          <div class="field">
            <label for="newMaxUsers">Max Users Allowed</label>
            <input id="newMaxUsers" type="number" min="1" max="500" value="10" class="input" required />
          </div>
          <div class="field">
            <label for="newExpiryDate">License Expiry Date (Optional)</label>
            <input id="newExpiryDate" type="date" class="input" />
          </div>
        </div>

        <hr class="divider" />
        <div class="section-subtitle">Initial Company Admin Login (Recommended)</div>
        <div class="form-grid">
          <div class="field">
            <label for="newAdminName">Admin Full Name</label>
            <input id="newAdminName" class="input" placeholder="e.g. Rajesh Sharma" />
          </div>
          <div class="field">
            <label for="newAdminUsername">Admin Username</label>
            <input id="newAdminUsername" class="input" placeholder="e.g. admin" />
          </div>
          <div class="field">
            <label for="newAdminPassword">Admin Password (min 4 chars)</label>
            <input id="newAdminPassword" type="password" class="input" placeholder="Set password" />
          </div>
        </div>

        <div class="modal-footer">
          <button id="cancelCreateCompanyBtn" class="btn" type="button">Cancel</button>
          <button type="submit" class="btn btn-primary">Create Company</button>
        </div>
      </form>
    </div>
  </div>

  <!-- MODAL: CREATE / EDIT USER -->
  <div id="userModal" class="modal-backdrop hidden">
    <div class="modal-card">
      <div class="modal-header">
        <h2 id="userModalTitle">Add Team User</h2>
        <button id="closeUserModalBtn" class="btn btn-sm" type="button">Close</button>
      </div>
      <div id="userModalError" class="alert alert-error hidden"></div>
      <form id="userForm">
        <input id="editUserId" type="hidden" />
        <div class="form-grid">
          <div class="field">
            <label for="userDisplayName">Full Name *</label>
            <input id="userDisplayName" class="input" placeholder="e.g. Amit Verma" required />
          </div>
          <div class="field">
            <label for="userUsername">Login Username *</label>
            <input id="userUsername" class="input" placeholder="e.g. amit_staff" required />
          </div>
          <div class="field">
            <label for="userRole">Role *</label>
            <select id="userRole" class="select">
              <option value="USER">Staff (USER)</option>
              <option value="MANAGER">Manager</option>
              <option value="ADMIN">Company Admin</option>
            </select>
          </div>
          <div class="field">
            <label for="userPassword" id="userPasswordLabel">Password * (min 4 chars)</label>
            <input id="userPassword" type="password" class="input" placeholder="Enter password" />
          </div>
          <div class="field">
            <label for="userAadhar">Aadhar / Staff ID (Optional)</label>
            <input id="userAadhar" class="input" placeholder="Optional" />
          </div>
          <div class="field">
            <label for="userActive">Account Status</label>
            <select id="userActive" class="select">
              <option value="true">Active (Can Login &amp; Sync)</option>
              <option value="false">Disabled (Blocked)</option>
            </select>
          </div>
        </div>
        <div class="modal-footer">
          <button id="cancelUserModalBtn" class="btn" type="button">Cancel</button>
          <button type="submit" class="btn btn-primary">Save User</button>
        </div>
      </form>
    </div>
  </div>

  <div id="toast" class="toast hidden"></div>

  <script>
    (() => {
      'use strict';

      // Auth token stays in JS memory only (never localStorage or sessionStorage)
      let adminToken = '';
      let needsClaim = false;
      let companiesCache = [];
      let overviewCache = null;
      let selectedCompanyId = '';
      let selectedCompanyUsers = [];
      let toastTimer = null;

      const basePath = window.location.pathname.replace(/\/[^/]*$/, '');
      const syncEndpointUrl = `${window.location.origin}${basePath}/sync.php`;
      const apiBase = `${window.location.origin}${basePath}/api.php`;

      const $ = (id) => document.getElementById(id);

      function el(tag, props = {}, children = []) {
        const node = document.createElement(tag);
        for (const [key, val] of Object.entries(props)) {
          if (val === undefined || val === null) continue;
          if (key === 'className') node.className = val;
          else if (key === 'textContent') node.textContent = String(val);
          else if (key === 'style' && typeof val === 'string') node.style.cssText = val;
          else if (key.startsWith('on') && typeof val === 'function') {
            node.addEventListener(key.slice(2).toLowerCase(), val);
          } else {
            node.setAttribute(key, String(val));
          }
        }
        for (const child of children) {
          if (child === null || child === undefined) continue;
          node.appendChild(typeof child === 'string' ? document.createTextNode(child) : child);
        }
        return node;
      }

      function clearNode(node) {
        while (node.firstChild) node.removeChild(node.firstChild);
      }

      function showToast(msg) {
        const t = $('toast');
        t.textContent = msg;
        t.classList.remove('hidden');
        if (toastTimer) clearTimeout(toastTimer);
        toastTimer = setTimeout(() => t.classList.add('hidden'), 3200);
      }

      function formatInr(amount) {
        const n = Number(amount || 0);
        try { return '₹' + n.toLocaleString('en-IN', { maximumFractionDigits: 2 }); }
        catch { return '₹' + n.toFixed(2); }
      }

      function formatDateTime(ts) {
        if (!ts) return '—';
        try {
          return new Date(Number(ts)).toLocaleString('en-IN', {
            day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit'
          });
        } catch { return '—'; }
      }

      function formatDateOnly(ts) {
        if (!ts) return 'No expiry';
        try { return new Date(Number(ts)).toISOString().slice(0, 10); }
        catch { return '—'; }
      }

      function roleLabel(role) {
        const r = String(role || 'USER').toUpperCase();
        if (r === 'ADMIN') return 'Admin';
        if (r === 'MANAGER') return 'Manager';
        return 'Staff';
      }

      function roleBadgeClass(role) {
        const r = String(role || 'USER').toUpperCase();
        if (r === 'ADMIN') return 'badge badge-purple';
        if (r === 'MANAGER') return 'badge badge-blue';
        return 'badge badge-muted';
      }

      function statusBadgeClass(status) {
        const s = String(status || '').toUpperCase();
        if (s === 'ACTIVE' || s === 'PAID') return 'badge badge-green';
        if (s === 'SUSPENDED' || s === 'PARTIAL') return 'badge badge-amber';
        return 'badge badge-red';
      }

      async function copyText(text, successMsg) {
        try {
          await navigator.clipboard.writeText(text);
          showToast(successMsg || 'Copied to clipboard');
        } catch {
          showToast('Copy failed — please select and copy manually');
        }
      }

      function routeUrl(route, params = {}) {
        const qs = new URLSearchParams({ route, ...params });
        return `${apiBase}?${qs.toString()}`;
      }

      async function apiFetch(route, params = {}, options = {}) {
        const headers = { ...(options.headers || {}) };
        if (adminToken) {
          headers['Authorization'] = `Bearer ${adminToken}`;
          headers['X-Auth-Token'] = adminToken;
        }
        if (options.body && !headers['Content-Type']) {
          headers['Content-Type'] = 'application/json';
        }
        const res = await fetch(routeUrl(route, params), { ...options, headers });
        const data = await res.json().catch(() => ({ ok: false, message: `HTTP ${res.status}` }));
        if (res.status === 401 && adminToken) {
          adminToken = '';
          $('appView').classList.add('hidden');
          $('authView').classList.remove('hidden');
          showAuthError('Session expired. Please sign in again.');
          throw new Error('Session expired');
        }
        if (!res.ok || !data.ok) {
          throw new Error(data.message || `Request failed (HTTP ${res.status})`);
        }
        return data;
      }

      function showAuthError(msg) {
        const box = $('authError');
        if (!msg) {
          box.classList.add('hidden');
          box.textContent = '';
        } else {
          box.textContent = msg;
          box.classList.remove('hidden');
        }
      }

      async function init() {
        $('syncEndpointDisplay').textContent = syncEndpointUrl;
        try {
          const res = await fetch(routeUrl('super_status'));
          const status = await res.json();
          if (!res.ok || !status.ok) {
            showAuthError(status.message || 'Database connection failed. Check config.php.');
            return;
          }
          needsClaim = Boolean(status.needsClaim);
          if (needsClaim) {
            $('authTitle').textContent = 'First-Time Super Admin Setup';
            $('authSubtitle').textContent = 'Create your master Super Admin password (min 8 characters) to lock this PHP + MySQL Admin Panel.';
            $('passwordLabel').textContent = 'Create Super Admin Password';
            $('confirmPasswordWrap').classList.remove('hidden');
            $('authSubmitBtn').textContent = 'Create Password & Open Panel';
          } else {
            $('authTitle').textContent = 'Super Admin Sign In';
            $('authSubtitle').textContent = 'Manage licensed companies, Admin/Manager/Staff users, and live synced bills.';
            $('passwordLabel').textContent = 'Super Admin Password';
            $('confirmPasswordWrap').classList.add('hidden');
            $('authSubmitBtn').textContent = 'Sign In';
          }
        } catch {
          showAuthError('Cannot reach api.php. Ensure api.php, db.php, and config.php are uploaded in the same folder.');
        }
      }

      $('authForm').addEventListener('submit', async (e) => {
        e.preventDefault();
        showAuthError('');
        const password = $('superPassword').value;
        if (needsClaim) {
          const confirmVal = $('superPasswordConfirm').value;
          if (password.length < 8) return showAuthError('Password must be at least 8 characters.');
          if (password !== confirmVal) return showAuthError('Passwords do not match.');
        }

        const btn = $('authSubmitBtn');
        btn.disabled = true;
        try {
          const route = needsClaim ? 'super_claim' : 'super_login';
          const res = await fetch(routeUrl(route), {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ password })
          });
          const data = await res.json();
          if (!res.ok || !data.ok) {
            throw new Error(data.message || 'Authentication failed');
          }
          adminToken = data.token;
          needsClaim = false;
          $('superPassword').value = '';
          $('superPasswordConfirm').value = '';
          $('authView').classList.add('hidden');
          $('appView').classList.remove('hidden');
          await loadDashboard();
        } catch (err) {
          showAuthError(err.message);
        } finally {
          btn.disabled = false;
        }
      });

      $('logoutBtn').addEventListener('click', () => {
        adminToken = '';
        selectedCompanyId = '';
        $('appView').classList.add('hidden');
        $('authView').classList.remove('hidden');
        showAuthError('');
        init();
      });

      $('copySyncUrlBtn').addEventListener('click', () => {
        copyText(syncEndpointUrl, 'Sync Server URL copied');
      });

      $('refreshBtn').addEventListener('click', async () => {
        if (selectedCompanyId) await openCompanyDetail(selectedCompanyId);
        else await loadDashboard();
        showToast('Refreshed from MySQL database');
      });

      $('tabCompanies').addEventListener('click', () => {
        $('tabCompanies').classList.add('active');
        $('tabLogs').classList.remove('active');
        $('companiesSection').classList.remove('hidden');
        $('logsSection').classList.add('hidden');
      });

      $('tabLogs').addEventListener('click', async () => {
        $('tabLogs').classList.add('active');
        $('tabCompanies').classList.remove('active');
        $('logsSection').classList.remove('hidden');
        $('companiesSection').classList.add('hidden');
        await loadAuditLogs();
      });

      async function loadDashboard() {
        const [ovRes, cmpRes] = await Promise.all([
          apiFetch('overview'),
          apiFetch('companies')
        ]);
        overviewCache = ovRes.overview;
        companiesCache = cmpRes.companies || [];
        renderKpis(overviewCache);
        renderCompanies();
      }

      function renderKpis(ov) {
        const grid = $('kpiGrid');
        clearNode(grid);
        if (!ov) return;
        const cards = [
          { label: 'Total Companies', value: String(ov.totalCompanies), sub: `${ov.activeCompanies} Active • ${ov.inactiveCompanies} Inactive` },
          { label: 'Licensed Users', value: String(ov.totalUsers), sub: 'Admin, Manager & Staff' },
          { label: 'Synced Bills', value: String(ov.totalBills), sub: 'Across all companies' },
          { label: 'Total Billed Volume', value: formatInr(ov.totalRevenue), sub: `Collected: ${formatInr(ov.totalPaid)}` }
        ];
        for (const c of cards) {
          grid.appendChild(
            el('div', { className: 'kpi-card' }, [
              el('div', { className: 'kpi-label', textContent: c.label }),
              el('div', { className: 'kpi-value', textContent: c.value }),
              el('div', { className: 'kpi-sub', textContent: c.sub })
            ])
          );
        }
      }

      function renderCompanies() {
        const wrap = $('companyList');
        clearNode(wrap);
        const q = ($('companySearch').value || '').trim().toLowerCase();
        const stFilter = $('statusFilter').value || 'ALL';

        const filtered = companiesCache.filter((c) => {
          if (stFilter !== 'ALL' && c.licenseStatus !== stFilter) return false;
          if (!q) return true;
          return (
            c.companyName.toLowerCase().includes(q) ||
            c.companyCode.toLowerCase().includes(q) ||
            (c.gstin || '').toLowerCase().includes(q) ||
            (c.ownerName || '').toLowerCase().includes(q)
          );
        });

        if (filtered.length === 0) {
          wrap.appendChild(
            el('div', {
              className: 'empty-state',
              textContent: companiesCache.length === 0
                ? 'No companies yet. Click "+ New Company" to create your first licensed company and Admin account.'
                : 'No companies match your search or license filter.'
            })
          );
          return;
        }

        for (const c of filtered) {
          const upperCode = c.companyCode.toUpperCase();
          const codeBadge = el('span', {
            className: 'code-chip',
            textContent: upperCode,
            title: 'Copy Company Code',
            onClick: () => copyText(upperCode, `Company Code ${upperCode} copied`)
          });

          const metaRow = el('div', { className: 'company-meta' }, [
            el('span', { textContent: `Users: ${c.userCount} / ${c.maxUsers}` }),
            el('span', { textContent: `Bills: ${c.billCount}` }),
            el('span', { textContent: `Volume: ${formatInr(c.totalBilled)}` }),
            el('span', { textContent: `Expiry: ${formatDateOnly(c.licenseExpiresAt)}` }),
            c.gstin ? el('span', { textContent: `GSTIN: ${c.gstin}` }) : null
          ]);

          const leftCol = el('div', {}, [
            el('div', { className: 'company-title-row' }, [
              el('span', { className: 'company-name', textContent: c.companyName }),
              codeBadge,
              el('span', { className: 'badge badge-blue', textContent: c.planName }),
              el('span', { className: statusBadgeClass(c.licenseStatus), textContent: c.licenseStatus })
            ]),
            metaRow
          ]);

          const rightCol = el('div', { style: 'display:flex;gap:8px;flex-wrap:wrap;' }, [
            el('button', {
              className: 'btn btn-primary btn-sm',
              type: 'button',
              textContent: 'Manage Users & Bills',
              onClick: () => openCompanyDetail(c.id)
            })
          ]);

          wrap.appendChild(el('div', { className: 'company-item' }, [leftCol, rightCol]));
        }
      }

      $('companySearch').addEventListener('input', renderCompanies);
      $('statusFilter').addEventListener('change', renderCompanies);

      async function loadAuditLogs() {
        const res = await apiFetch('audit_logs', { limit: '80' });
        const tbody = $('logsTableBody');
        clearNode(tbody);
        const logs = res.logs || [];
        if (logs.length === 0) {
          tbody.appendChild(el('tr', {}, [el('td', { colSpan: 5, className: 'empty-state', textContent: 'No activity logged yet.' })]));
          return;
        }
        for (const item of logs) {
          tbody.appendChild(
            el('tr', {}, [
              el('td', { textContent: formatDateTime(item.created_at) }),
              el('td', { textContent: item.company_code ? `${item.company_name} (${item.company_code.toUpperCase()})` : 'System' }),
              el('td', { textContent: item.actor || 'system' }),
              el('td', {}, [el('span', { className: 'badge badge-blue', textContent: item.action })]),
              el('td', { textContent: item.details || '' })
            ])
          );
        }
      }

      function closeCreateCompanyModal() {
        $('createCompanyModal').classList.add('hidden');
        $('createCompanyError').classList.add('hidden');
      }

      $('openCreateCompanyBtn').addEventListener('click', () => {
        $('createCompanyForm').reset();
        $('newMaxUsers').value = '10';
        $('createCompanyError').classList.add('hidden');
        $('createCompanyModal').classList.remove('hidden');
      });
      $('closeCreateCompanyBtn').addEventListener('click', closeCreateCompanyModal);
      $('cancelCreateCompanyBtn').addEventListener('click', closeCreateCompanyModal);

      $('newCompanyName').addEventListener('input', () => {
        const codeField = $('newCompanyCode');
        if (codeField.dataset.touched === '1') return;
        const suggested = ($('newCompanyName').value || '')
          .toUpperCase()
          .replace(/[^A-Z0-9]+/g, '')
          .slice(0, 10);
        if (suggested.length >= 3) codeField.value = suggested + '01';
      });
      $('newCompanyCode').addEventListener('input', () => {
        $('newCompanyCode').dataset.touched = '1';
      });

      $('createCompanyForm').addEventListener('submit', async (e) => {
        e.preventDefault();
        const errBox = $('createCompanyError');
        errBox.classList.add('hidden');
        const expiryStr = $('newExpiryDate').value;
        const licenseExpiresAt = expiryStr ? new Date(`${expiryStr}T23:59:59Z`).getTime() : 0;
        try {
          const res = await apiFetch('company_create', {}, {
            method: 'POST',
            body: JSON.stringify({
              companyName: $('newCompanyName').value.trim(),
              companyCode: $('newCompanyCode').value.trim(),
              gstin: $('newGstin').value.trim(),
              ownerName: $('newOwnerName').value.trim(),
              ownerPhone: $('newOwnerPhone').value.trim(),
              planName: $('newPlan').value,
              maxUsers: Number($('newMaxUsers').value || 10),
              licenseExpiresAt,
              adminDisplayName: $('newAdminName').value.trim(),
              adminUsername: $('newAdminUsername').value.trim(),
              adminPassword: $('newAdminPassword').value
            })
          });
          delete $('newCompanyCode').dataset.touched;
          closeCreateCompanyModal();
          await loadDashboard();
          showToast(`Company "${res.company.companyName}" created!`);
          await openCompanyDetail(res.company.id);
        } catch (err) {
          errBox.textContent = err.message;
          errBox.classList.remove('hidden');
        }
      });

      function setDetailTab(tab) {
        $('detailTabUsers').classList.toggle('active', tab === 'users');
        $('detailTabBills').classList.toggle('active', tab === 'bills');
        $('detailTabLicense').classList.toggle('active', tab === 'license');
        $('detailUsersPanel').classList.toggle('hidden', tab !== 'users');
        $('detailBillsPanel').classList.toggle('hidden', tab !== 'bills');
        $('detailLicensePanel').classList.toggle('hidden', tab !== 'license');
      }

      $('detailTabUsers').addEventListener('click', () => setDetailTab('users'));
      $('detailTabBills').addEventListener('click', () => setDetailTab('bills'));
      $('detailTabLicense').addEventListener('click', () => setDetailTab('license'));

      $('backToCompaniesBtn').addEventListener('click', async () => {
        selectedCompanyId = '';
        $('companyDetailView').classList.add('hidden');
        $('mainListView').classList.remove('hidden');
        await loadDashboard();
      });

      async function openCompanyDetail(companyId) {
        selectedCompanyId = companyId;
        const [cmpRes, usersRes, billsRes, statsRes] = await Promise.all([
          apiFetch('companies'),
          apiFetch('company_users', { id: companyId }),
          apiFetch('company_bills', { id: companyId, limit: '150' }),
          apiFetch('company_stats', { id: companyId })
        ]);
        companiesCache = cmpRes.companies || [];
        const company = companiesCache.find((c) => c.id === companyId);
        if (!company) return showToast('Company not found');
        selectedCompanyUsers = usersRes.users || [];

        $('mainListView').classList.add('hidden');
        $('companyDetailView').classList.remove('hidden');

        const upperCode = company.companyCode.toUpperCase();
        $('detailCompanyName').textContent = company.companyName;
        $('detailCompanyCode').textContent = upperCode;
        $('detailCompanyCode').onclick = () => copyText(upperCode, `Company Code ${upperCode} copied`);

        const licBadge = $('detailLicenseBadge');
        licBadge.className = statusBadgeClass(company.licenseStatus);
        licBadge.textContent = `${company.planName} • ${company.licenseStatus}`;

        $('detailCompanySub').textContent =
          `Sync Rev #${company.syncRevision} • Last synced: ${formatDateTime(company.lastSyncedAt)} • Expiry: ${formatDateOnly(company.licenseExpiresAt)}${company.gstin ? ` • GSTIN: ${company.gstin}` : ''}`;

        const toggleBtn = $('toggleSuspendBtn');
        if (company.licenseStatus === 'ACTIVE') {
          toggleBtn.className = 'btn btn-sm btn-danger';
          toggleBtn.textContent = 'Suspend License';
        } else {
          toggleBtn.className = 'btn btn-sm btn-success';
          toggleBtn.textContent = 'Activate License';
        }

        $('detailUserQuotaText').textContent = `Team Members: ${selectedCompanyUsers.length} / ${company.maxUsers} allowed`;
        renderCompanyUsers(company, selectedCompanyUsers);
        renderCompanyBills(statsRes.stats, billsRes.bills || []);
        populateEditCompanyForm(company);
      }

      function renderCompanyUsers(company, users) {
        const tbody = $('detailUsersBody');
        clearNode(tbody);
        if (users.length === 0) {
          tbody.appendChild(
            el('tr', {}, [
              el('td', { colSpan: 5, className: 'empty-state', textContent: 'No users yet. Click "+ Add User" to create an Admin, Manager, or Staff login.' })
            ])
          );
          return;
        }
        for (const u of users) {
          const inviteMsg =
            `GST Billing Login (${company.companyName})\n` +
            `Role: ${roleLabel(u.role)}\n` +
            `Company Code: ${company.companyCode.toUpperCase()}\n` +
            `Username: ${u.username}\n` +
            `Server URL: ${syncEndpointUrl}\n` +
            `(Ask Admin for your password)`;

          const actions = el('div', { style: 'display:flex;gap:6px;flex-wrap:wrap;' }, [
            el('button', { className: 'btn btn-sm', type: 'button', textContent: 'Edit / Password', onClick: () => openUserModal(u) }),
            el('button', { className: 'btn btn-sm', type: 'button', textContent: 'Copy Invite', onClick: () => copyText(inviteMsg, `Login invite copied for ${u.username}`) }),
            el('button', { className: 'btn btn-sm btn-danger', type: 'button', textContent: 'Remove', onClick: () => removeUser(u) })
          ]);

          tbody.appendChild(
            el('tr', {}, [
              el('td', { textContent: u.displayName }),
              el('td', { textContent: u.username }),
              el('td', {}, [el('span', { className: roleBadgeClass(u.role), textContent: roleLabel(u.role) })]),
              el('td', {}, [el('span', { className: u.active ? 'badge badge-green' : 'badge badge-red', textContent: u.active ? 'Active' : 'Disabled' })]),
              el('td', {}, [actions])
            ])
          );
        }
      }

      function renderCompanyBills(stats, bills) {
        const grid = $('companyStatsGrid');
        clearNode(grid);
        if (stats) {
          const items = [
            { label: 'Bills', value: String(stats.billCount), sub: `${stats.clientCount} Clients • ${stats.productCount} Products` },
            { label: 'Total Sales', value: formatInr(stats.totalSales), sub: `Paid: ${formatInr(stats.totalPaid)}` },
            { label: 'Total GST Tax', value: formatInr(stats.totalTax), sub: `${stats.purchaseCount} Purchases • ${stats.expenseCount} Expenses` }
          ];
          for (const it of items) {
            grid.appendChild(
              el('div', { className: 'kpi-card' }, [
                el('div', { className: 'kpi-label', textContent: it.label }),
                el('div', { className: 'kpi-value', textContent: it.value }),
                el('div', { className: 'kpi-sub', textContent: it.sub })
              ])
            );
          }
        }
        const tbody = $('detailBillsBody');
        clearNode(tbody);
        if (bills.length === 0) {
          tbody.appendChild(
            el('tr', {}, [
              el('td', { colSpan: 6, className: 'empty-state', textContent: 'No synced bills yet. Bills created by Admin, Manager, or Staff on mobile will appear here automatically.' })
            ])
          );
          return;
        }
        for (const b of bills) {
          tbody.appendChild(
            el('tr', {}, [
              el('td', { textContent: b.invoice_number || b.id }),
              el('td', { textContent: b.invoice_date || '—' }),
              el('td', { textContent: b.client_name || 'Walk-in' }),
              el('td', { textContent: b.created_by_user_name || '—' }),
              el('td', { textContent: formatInr(b.grand_total) }),
              el('td', {}, [el('span', { className: statusBadgeClass(b.status), textContent: b.status || 'unpaid' })])
            ])
          );
        }
      }

      function populateEditCompanyForm(c) {
        $('editCompanyName').value = c.companyName || '';
        $('editGstin').value = c.gstin || '';
        $('editOwnerName').value = c.ownerName || '';
        $('editOwnerPhone').value = c.ownerPhone || '';
        $('editOwnerEmail').value = c.ownerEmail || '';
        $('editPlan').value = c.planName || 'PRO';
        $('editLicenseStatus').value = c.licenseStatus || 'ACTIVE';
        $('editMaxUsers').value = String(c.maxUsers || 10);
        $('editExpiryDate').value = c.licenseExpiresAt ? formatDateOnly(c.licenseExpiresAt) : '';
      }

      $('toggleSuspendBtn').addEventListener('click', async () => {
        const company = companiesCache.find((c) => c.id === selectedCompanyId);
        if (!company) return;
        const nextStatus = company.licenseStatus === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE';
        try {
          await apiFetch('company_update', { id: selectedCompanyId }, {
            method: 'POST',
            body: JSON.stringify({ licenseStatus: nextStatus })
          });
          await openCompanyDetail(selectedCompanyId);
          showToast(`License set to ${nextStatus}`);
        } catch (err) {
          showToast(err.message);
        }
      });

      $('deleteCompanyBtn').addEventListener('click', async () => {
        const company = companiesCache.find((c) => c.id === selectedCompanyId);
        if (!company) return;
        if (!window.confirm(`Permanently delete "${company.companyName}" and ALL its users and synced bills?`)) return;
        try {
          await apiFetch('company_delete', { id: selectedCompanyId }, { method: 'POST' });
          selectedCompanyId = '';
          $('companyDetailView').classList.add('hidden');
          $('mainListView').classList.remove('hidden');
          await loadDashboard();
          showToast('Company deleted');
        } catch (err) {
          showToast(err.message);
        }
      });

      $('editCompanyForm').addEventListener('submit', async (e) => {
        e.preventDefault();
        if (!selectedCompanyId) return;
        const expiryStr = $('editExpiryDate').value;
        const licenseExpiresAt = expiryStr ? new Date(`${expiryStr}T23:59:59Z`).getTime() : 0;
        try {
          await apiFetch('company_update', { id: selectedCompanyId }, {
            method: 'POST',
            body: JSON.stringify({
              companyName: $('editCompanyName').value.trim(),
              gstin: $('editGstin').value.trim(),
              ownerName: $('editOwnerName').value.trim(),
              ownerPhone: $('editOwnerPhone').value.trim(),
              ownerEmail: $('editOwnerEmail').value.trim(),
              planName: $('editPlan').value,
              licenseStatus: $('editLicenseStatus').value,
              maxUsers: Number($('editMaxUsers').value || 10),
              licenseExpiresAt
            })
          });
          await openCompanyDetail(selectedCompanyId);
          showToast('Company license settings saved');
        } catch (err) {
          showToast(err.message);
        }
      });

      function openUserModal(existingUser = null) {
        $('userModalError').classList.add('hidden');
        if (existingUser) {
          $('userModalTitle').textContent = `Edit User (${existingUser.username})`;
          $('editUserId').value = existingUser.id;
          $('userDisplayName').value = existingUser.displayName || '';
          $('userUsername').value = existingUser.username || '';
          $('userRole').value = existingUser.role || 'USER';
          $('userPassword').value = '';
          $('userPasswordLabel').textContent = 'Reset Password (leave blank to keep current)';
          $('userAadhar').value = existingUser.aadharNumber || '';
          $('userActive').value = existingUser.active ? 'true' : 'false';
        } else {
          $('userModalTitle').textContent = 'Add Team User';
          $('editUserId').value = '';
          $('userForm').reset();
          $('userRole').value = 'USER';
          $('userActive').value = 'true';
          $('userPasswordLabel').textContent = 'Password * (min 4 chars)';
        }
        $('userModal').classList.remove('hidden');
      }

      function closeUserModal() { $('userModal').classList.add('hidden'); }

      $('openAddUserBtn').addEventListener('click', () => openUserModal(null));
      $('closeUserModalBtn').addEventListener('click', closeUserModal);
      $('cancelUserModalBtn').addEventListener('click', closeUserModal);

      $('userForm').addEventListener('submit', async (e) => {
        e.preventDefault();
        const errBox = $('userModalError');
        errBox.classList.add('hidden');
        const userId = $('editUserId').value.trim();
        const payload = {
          displayName: $('userDisplayName').value.trim(),
          username: $('userUsername').value.trim(),
          role: $('userRole').value,
          password: $('userPassword').value,
          aadharNumber: $('userAadhar').value.trim(),
          active: $('userActive').value === 'true'
        };
        try {
          if (userId) {
            await apiFetch('user_update', { id: selectedCompanyId, userId }, {
              method: 'POST',
              body: JSON.stringify(payload)
            });
            showToast('User updated in MySQL');
          } else {
            await apiFetch('user_create', { id: selectedCompanyId }, {
              method: 'POST',
              body: JSON.stringify(payload)
            });
            showToast('User created — ready for instant mobile login!');
          }
          closeUserModal();
          await openCompanyDetail(selectedCompanyId);
        } catch (err) {
          errBox.textContent = err.message;
          errBox.classList.remove('hidden');
        }
      });

      async function removeUser(user) {
        if (!window.confirm(`Remove user "${user.displayName}" (${user.username})? They will be blocked on next sync.`)) return;
        try {
          await apiFetch('user_delete', { id: selectedCompanyId, userId: user.id }, { method: 'POST' });
          await openCompanyDetail(selectedCompanyId);
          showToast(`Removed ${user.username}`);
        } catch (err) {
          showToast(err.message);
        }
      }

      init();
    })();
  </script>
</body>
</html>
