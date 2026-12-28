import { icon, googleDriveLogo, googleGLogo } from './icons.js';
import {
  extractStatementFile,
  parseStatementText,
  reconcileStatementEntries,
  applyCategoryEdit,
  splitStatementItem,
  applyTagsToItems
} from './statement-importer.js';
import {
  store,
  formatINR,
  formatDateShort,
  formatDateTime,
  serializeBackupJson
} from './state.js';
import {
  loadBaseSnapshot,
  saveBaseSnapshot,
  mergeBackupSnapshots,
  attachSyncMetadata
} from './sync-merge.js';
import {
  getSavedOAuthClientId,
  saveOAuthClientId,
  requestGoogleAccessToken,
  fetchGoogleUserProfile,
  downloadDriveBackup,
  uploadDriveBackup,
  isPassphraseEncryptedBackup,
  decryptBackupWithPassphrase,
  encryptBackupWithPassphrase,
  triggerFileDownload,
  saveDriveSession,
  loadDriveSession,
  clearDriveSession,
  saveLastSyncMeta,
  loadLastSyncMeta,
  clearLastSyncMeta
} from './crypto-drive.js';
import {
  esc,
  renderHomeView,
  renderActivityView,
  renderBudgetsView,
  renderInsightsView,
  renderOrderVaultView,
  renderRecurringView,
  renderSplitView,
  renderNetWorthView,
  renderToolsView,
  renderDebtView,
  renderSyncView,
  getInsightsFilteredTxs
} from './views.js';

let activeChart = null;
let sparklineChart = null;

/* ---------------- Toast & Modal Helpers ---------------- */

function showToast(msg) {
  const host = document.getElementById('toastHost');
  const el = document.createElement('div');
  el.className = 'toast';
  el.textContent = msg;
  host.appendChild(el);
  setTimeout(() => el.remove(), 3400);
}

function openModal(html) {
  const host = document.getElementById('modalHost');
  host.innerHTML = `<div class="modal-card">${html}</div>`;
  host.classList.add('open');
  host.setAttribute('aria-hidden', 'false');
}

function closeModal() {
  const host = document.getElementById('modalHost');
  host.classList.remove('open');
  host.setAttribute('aria-hidden', 'true');
  host.innerHTML = '';
}

/* ---------------- Google Drive Sync Flow ---------------- */

async function connectAndPullDrive(clientIdInput) {
  const clientId = (clientIdInput || getSavedOAuthClientId()).trim();
  if (!clientId) {
    openDriveModal();
    return;
  }
  saveOAuthClientId(clientId);
  try {
    showToast('Opening Google Sign-In…');
    const token = await requestGoogleAccessToken(clientId);
    const profile = await fetchGoogleUserProfile(token);
    store.drive.connected = true;
    store.drive.accessToken = token;
    store.drive.email = profile.email;
    store.drive.name = profile.name;
    store.drive.lastEmail = profile.email;
    saveDriveSession({ accessToken: token, email: profile.email, name: profile.name });
    saveLastSyncMeta({ email: profile.email, name: profile.name, lastSyncMillis: Date.now() });
    closeModal();
    showToast(`Signed in as ${profile.email}`);
    await pullFromDrive();
  } catch (err) {
    showToast(err.message || 'Google Drive sign-in failed');
  }
}

function applyRemoteBackupMerged(remoteObj, source = 'drive') {
  const wasDirty = Boolean(store.drive.dirty);
  const d = store.data || {};
  const hasLocalData = Boolean(
    wasDirty ||
    (d.transactions && d.transactions.length > 0) ||
    (d.wallets && d.wallets.length > 0) ||
    (d.categories && d.categories.length > 0) ||
    (d.budgets && d.budgets.length > 0) ||
    (d.goals && d.goals.length > 0) ||
    (d.associatedTitles && d.associatedTitles.length > 0) ||
    (d.vaultOrders && d.vaultOrders.length > 0) ||
    (d.recurringBills && d.recurringBills.length > 0) ||
    (d.splitBills && d.splitBills.length > 0) ||
    (d.debtManager && d.debtManager.length > 0) ||
    (d.mileage && (
      (d.mileage.vehicles && d.mileage.vehicles.length > 0) ||
      (d.mileage.logs && d.mileage.logs.length > 0) ||
      (d.mileage.profiles && d.mileage.profiles.length > 0) ||
      (d.mileage.entries && d.mileage.entries.length > 0)
    )) ||
    (d.weightTracker && (
      (d.weightTracker.entries && d.weightTracker.entries.length > 0) ||
      (d.weightTracker.profiles && d.weightTracker.profiles.length > 0) ||
      (d.weightTracker.persons && d.weightTracker.persons.length > 0)
    )) ||
    (d.businessKhataInventory && (
      (d.businessKhataInventory.khataEntries && d.businessKhataInventory.khataEntries.length > 0) ||
      (d.businessKhataInventory.inventoryItems && d.businessKhataInventory.inventoryItems.length > 0)
    ))
  );
  const base = loadBaseSnapshot();
  const localObj = attachSyncMetadata(JSON.parse(serializeBackupJson(store.data)));
  const merged = hasLocalData
    ? mergeBackupSnapshots(base, remoteObj, localObj, { preferLocalOnTie: false })
    : remoteObj;
  store.replaceData(merged, source);
  if (wasDirty) {
    // Do not clear dirty or advance base snapshot until merged local edits are actually pushed
    store.drive.dirty = true;
    store.notify();
    return;
  }
  const savedSnap = JSON.parse(serializeBackupJson(store.data));
  if (merged?.syncFieldClocks) savedSnap.syncFieldClocks = merged.syncFieldClocks;
  if (merged?.syncDeviceId) savedSnap.syncDeviceId = merged.syncDeviceId;
  saveBaseSnapshot(savedSnap);
}

async function pullFromDrive() {
  if (!store.drive.accessToken) {
    openDriveModal();
    return;
  }
  try {
    showToast('Syncing & merging with Google Drive…');
    const { file, rawText } = await downloadDriveBackup(store.drive.accessToken);
    if (!file || !rawText) {
      showToast('No backup found in Drive appDataFolder yet. Push your ledger to create one.');
      store.notify();
      return;
    }
    if (isPassphraseEncryptedBackup(rawText)) {
      store.drive.encryptedRemote = true;
      if (store.drive.passphrase) {
        try {
          const plain = await decryptBackupWithPassphrase(rawText, store.drive.passphrase);
          applyRemoteBackupMerged(JSON.parse(plain), 'drive');
          saveLastSyncMeta({ email: store.drive.email, name: store.drive.name, lastSyncMillis: Date.now() });
          showToast(`Merged & synced ${store.data.transactions.length} transactions from Drive`);
          return;
        } catch {
          // Prompt for passphrase
        }
      }
      openPassphraseUnlockModal(rawText, 'drive');
      return;
    }
    store.drive.encryptedRemote = false;
    applyRemoteBackupMerged(JSON.parse(rawText), 'drive');
    saveLastSyncMeta({ email: store.drive.email, name: store.drive.name, lastSyncMillis: Date.now() });
    showToast(`Merged & synced ${store.data.transactions.length} transactions from Drive`);
  } catch (err) {
    if (String(err.message || '').includes('expired')) {
      clearDriveSession();
      store.drive.connected = false;
      store.drive.accessToken = null;
      store.notify();
    }
    showToast(err.message || 'Drive download failed');
  }
}

async function pushToDrive() {
  if (!store.drive.accessToken) {
    openDriveModal();
    return;
  }
  try {
    showToast('Merging & saving to Google Drive…');
    const maxAttempts = 3;
    for (let attempt = 0; attempt < maxAttempts; attempt++) {
      let localObj = attachSyncMetadata(JSON.parse(serializeBackupJson(store.data)));
      const base = loadBaseSnapshot();
      let expectedRevisionId = null;
      let expectedModifiedTime = null;

      // Silently pull latest remote snapshot + revision and CRDT-merge before uploading
      try {
        const { file, rawText } = await downloadDriveBackup(store.drive.accessToken);
        if (file && rawText) {
          expectedRevisionId = file.headRevisionId || null;
          expectedModifiedTime = file.modifiedTime || null;
          let remotePlain = rawText;
          if (isPassphraseEncryptedBackup(rawText)) {
            store.drive.encryptedRemote = true;
            if (!store.drive.passphrase) {
              openPassphraseUnlockModal(rawText, 'drive');
              showToast('Unlock your Drive backup passphrase first to merge safely');
              return;
            }
            remotePlain = await decryptBackupWithPassphrase(rawText, store.drive.passphrase);
          }
          const remoteObj = JSON.parse(remotePlain);
          const merged = mergeBackupSnapshots(base, remoteObj, localObj, { preferLocalOnTie: true });
          merged.syncFieldClocks = merged.syncFieldClocks || {};
          merged.syncDeviceId = merged.syncDeviceId || localObj.syncDeviceId;
          localObj = merged;
        }
      } catch (pullErr) {
        // Abort push on network/auth/decrypt error rather than overwriting Drive!
        throw pullErr;
      }

      const plainJson = JSON.stringify(localObj, null, 2);
      const payload = store.drive.passphrase
        ? await encryptBackupWithPassphrase(plainJson, store.drive.passphrase)
        : plainJson;

      try {
        await uploadDriveBackup(store.drive.accessToken, payload, {
          expectedRevisionId,
          expectedModifiedTime
        });
        // Commit merged state locally ONLY after Drive upload succeeds (NEW-02)
        store.replaceData(localObj, 'drive');
        saveBaseSnapshot(localObj);
        store.drive.dirty = false;
        store.drive.lastSyncMillis = Date.now();
        saveLastSyncMeta({ email: store.drive.email, name: store.drive.name, lastSyncMillis: store.drive.lastSyncMillis });
        store.notify();
        showToast('Merged & saved to your Google Drive');
        return;
      } catch (uploadErr) {
        if (uploadErr?.code === 'DRIVE_REVISION_CONFLICT' && attempt < maxAttempts - 1) {
          continue; // Silent optimistic-concurrency retry
        }
        throw uploadErr;
      }
    }
  } catch (err) {
    showToast(err.message || 'Drive upload failed');
  }
}

/* ---------------- Modals ---------------- */

function openPassphraseUnlockModal(rawEnvelope, source = 'drive') {
  openModal(`
    <div class="modal-header">
      <h3 class="modal-title">Unlock Encrypted Backup</h3>
      <button class="icon-btn" data-close-modal aria-label="Close">${icon('close', 16)}</button>
    </div>
    <p style="font-size:13.5px; color:var(--text-secondary); margin-top:0;">
      This backup is encrypted with PBKDF2 + AES-256-GCM (<code>ledgekit_passphrase_gcm_v1</code>).
      Decryption runs 100% locally in your browser.
    </p>
    <form id="unlockForm">
      <div class="field">
        <label for="passInput">Backup Passphrase</label>
        <input class="input" id="passInput" type="password" required minlength="6" placeholder="Enter your LedgeKit backup passphrase" autofocus />
      </div>
      <div style="display:flex; justify-content:flex-end; gap:8px;">
        <button class="btn btn-outline" type="button" data-close-modal>Cancel</button>
        <button class="btn btn-primary" type="submit">Decrypt locally</button>
      </div>
    </form>
  `);
  document.getElementById('unlockForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const pass = document.getElementById('passInput').value;
    try {
      const plain = await decryptBackupWithPassphrase(rawEnvelope, pass);
      store.drive.passphrase = pass;
      applyRemoteBackupMerged(JSON.parse(plain), source);
      closeModal();
      showToast(`Decrypted & loaded ${store.data.transactions.length} transactions`);
    } catch {
      showToast('Incorrect passphrase or corrupted backup');
    }
  });
}

function openDriveModal() {
  const clientId = getSavedOAuthClientId();
  const d = store.drive;
  openModal(`
    <div class="modal-header">
      <div class="drive-lockup-bar">
        <img src="./logo.png" alt="LedgeKit" class="drive-lockup-logo" />
        <span style="color:var(--text-tertiary); font-size:12px;">⇄</span>
        ${googleDriveLogo(20)}
        <h3 class="modal-title" style="margin-left:2px;">Google Drive Sync</h3>
      </div>
      <button class="icon-btn" data-close-modal aria-label="Close">${icon('close', 16)}</button>
    </div>
    <p style="font-size:13.5px; color:var(--text-secondary); margin-top:0;">
      LedgeKit Web has <strong>no backend server</strong>. Your browser talks directly to Google Drive's private
      <code>appDataFolder</code> to read and update <code>ledgekit-backup.json</code>.
    </p>
    ${d.connected ? `
      <div class="card" style="padding:12px 14px; margin-bottom:14px; background:var(--surface-secondary);">
        <strong>${esc(d.name)}</strong> (${esc(d.email)})
        <div style="font-size:12px; color:var(--text-secondary); margin-top:2px;">
          Last sync: ${d.lastSyncMillis ? formatDateTime(d.lastSyncMillis) : 'Never'}
        </div>
      </div>
      <div class="field">
        <label for="modalPassInput">Optional encryption passphrase (for push/pull)</label>
        <input class="input" id="modalPassInput" type="password" value="${esc(d.passphrase)}" placeholder="Leave blank for standard Drive JSON" />
      </div>
      <div style="display:flex; gap:8px; flex-wrap:wrap;">
        <button class="btn btn-tonal" id="modalPullBtn">Pull from Drive</button>
        <button class="btn btn-primary" id="modalPushBtn">Push to Drive</button>
        <button class="btn btn-outline" id="modalSignOutBtn" style="margin-left:auto;">Disconnect</button>
      </div>
    ` : `
      <form id="driveConnectForm" style="display:flex; flex-direction:column; gap:12px;">
        ${clientId ? `
          <button class="btn btn-primary btn-full" type="submit" style="height:46px;">
            <span class="g-btn-ic">${googleGLogo(15)}</span>
            Continue with Google Account
          </button>
        ` : `
          <div style="padding:12px 14px; border-radius:14px; background:var(--surface-warning); color:var(--warning); font-size:12.5px;">
            <strong>One-time owner setup required:</strong> Embed your LedgeKit Google Cloud Web OAuth Client ID (origin <code>${esc(window.location.origin)}</code>) to enable 1-click Google Account sign-in for everyone.
          </div>
          <div class="field" style="margin-bottom:0;">
            <label for="modalClientId">Public Web OAuth Client ID (one-time)</label>
            <input class="input" id="modalClientId" required value="${esc(clientId)}" placeholder="1234567890-xxxx.apps.googleusercontent.com" />
          </div>
          <button class="btn btn-primary btn-full" type="submit" style="height:44px;">
            <span class="g-btn-ic">${googleGLogo(15)}</span>
            Sign in with Google Account
          </button>
        `}
        <button class="btn btn-outline btn-full" type="button" id="modalLocalImportBtn">Import local .json backup instead</button>
      </form>
    `}
  `);

  if (d.connected) {
    document.getElementById('modalPullBtn').onclick = () => {
      store.drive.passphrase = document.getElementById('modalPassInput').value.trim();
      closeModal();
      pullFromDrive();
    };
    document.getElementById('modalPushBtn').onclick = () => {
      store.drive.passphrase = document.getElementById('modalPassInput').value.trim();
      closeModal();
      pushToDrive();
    };
    document.getElementById('modalSignOutBtn').onclick = () => {
      clearDriveSession();
      store.drive.connected = false;
      store.drive.accessToken = null;
      closeModal();
      store.notify();
      showToast('Disconnected from Google Drive');
    };
  } else {
    document.getElementById('driveConnectForm').onsubmit = (e) => {
      e.preventDefault();
      const inputEl = document.getElementById('modalClientId');
      connectAndPullDrive(inputEl ? inputEl.value : getSavedOAuthClientId());
    };
    document.getElementById('modalLocalImportBtn').onclick = () => {
      closeModal();
      openLocalImportPicker();
    };
  }
}

function openLocalImportPicker() {
  const input = document.createElement('input');
  input.type = 'file';
  input.accept = '.json,application/json';
  input.onchange = async () => {
    const file = input.files?.[0];
    if (!file) return;
    const text = await file.text();
    if (isPassphraseEncryptedBackup(text)) {
      openPassphraseUnlockModal(text, 'local');
      return;
    }
    try {
      const parsed = JSON.parse(text);
      store.replaceData(parsed, 'local');
      showToast(`Loaded ${store.data.transactions.length} transactions from ${file.name}`);
    } catch {
      showToast('Could not parse JSON backup file');
    }
  };
  input.click();
}

function openTransactionModal(existingTx = null) {
  const wallets = store.data.wallets;
  const cats = store.data.categories;
  if (!wallets.length) {
    store.saveWallet({ name: 'Expense Tracker', initialBalancePaise: 0 });
  }
  const tx = existingTx || {
    type: 'EXPENSE',
    title: '',
    amountPaise: 0,
    walletId: store.selectedWalletId !== 'all' ? Number(store.selectedWalletId) : store.data.wallets[0]?.id || 1,
    toWalletId: store.data.wallets[1]?.id || null,
    categoryId: cats[0]?.id || 1,
    dateMillis: Date.now(),
    note: ''
  };
  const isoLocal = new Date(tx.dateMillis - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 16);

  openModal(`
    <div class="modal-header">
      <h3 class="modal-title">${existingTx ? 'Edit Transaction' : 'New Transaction'}</h3>
      <button class="icon-btn" data-close-modal aria-label="Close">${icon('close', 16)}</button>
    </div>
    <form id="txForm">
      <div class="field">
        <label>Type</label>
        <div class="segmented" style="width:100%;">
          ${(store.isIncomeTrackingEnabled() ? ['EXPENSE', 'INCOME', 'TRANSFER'] : ['EXPENSE', 'TRANSFER']).map((tp) => `
            <button type="button" class="seg-btn ${tx.type === tp ? 'active' : ''}" data-tx-type="${tp}" style="flex:1;">
              ${tp.charAt(0) + tp.slice(1).toLowerCase()}
            </button>
          `).join('')}
        </div>
        <input type="hidden" id="txTypeVal" value="${tx.type}" />
      </div>
      <div class="grid-2">
        <div class="field">
          <label for="txAmount">Amount (₹)</label>
          <input class="input" id="txAmount" type="number" step="0.01" min="0.01" required value="${existingTx ? (tx.amountPaise / 100).toFixed(2) : ''}" placeholder="0.00" autofocus />
        </div>
        <div class="field">
          <label for="txDate">Date & Time</label>
          <input class="input" id="txDate" type="datetime-local" required value="${isoLocal}" />
        </div>
      </div>
      <div class="field">
        <label for="txTitle">Title / Merchant</label>
        <input class="input" id="txTitle" required value="${esc(tx.title)}" placeholder="e.g. Coffee - Karur, Swiggy Dinner" />
      </div>
      <div class="grid-2">
        <div class="field">
          <label for="txWallet" id="txWalletLabel">${tx.type === 'TRANSFER' ? 'From Account' : 'Account'}</label>
          <select class="select" id="txWallet">
            ${store.data.wallets.map((w) => `<option value="${w.id}" ${w.id === tx.walletId ? 'selected' : ''}>${esc(w.name)}</option>`).join('')}
          </select>
        </div>
        <div class="field" id="txToWalletField" style="display:${tx.type === 'TRANSFER' ? 'block' : 'none'};">
          <label for="txToWallet">To Account</label>
          <select class="select" id="txToWallet">
            ${store.data.wallets.map((w) => `<option value="${w.id}" ${w.id === tx.toWalletId ? 'selected' : ''}>${esc(w.name)}</option>`).join('')}
          </select>
        </div>
        <div class="field" id="txCategoryField" style="display:${tx.type === 'TRANSFER' ? 'none' : 'block'};">
          <label for="txCategory">Category</label>
          <select class="select" id="txCategory">
            <option value="0" ${!tx.categoryId ? 'selected' : ''}>Uncategorized</option>
            ${store.data.categories.map((c) => `<option value="${c.id}" ${c.id === tx.categoryId ? 'selected' : ''}>${esc(store.getCategoryDisplay(c.id))}</option>`).join('')}
          </select>
        </div>
      </div>
      <div class="field">
        <label for="txNote">Note & #tags</label>
        <input class="input" id="txNote" value="${esc(tx.note)}" placeholder="e.g. #online_order Ref: 12345678" />
      </div>
      <div style="display:flex; justify-content:space-between; gap:8px; margin-top:16px;">
        ${existingTx ? `<button class="btn btn-danger" type="button" id="delTxBtn">Delete</button>` : '<span></span>'}
        <div style="display:flex; gap:8px;">
          <button class="btn btn-outline" type="button" data-close-modal>Cancel</button>
          <button class="btn btn-primary" type="submit">${existingTx ? 'Save changes' : 'Add transaction'}</button>
        </div>
      </div>
    </form>
  `);

  const syncTransferFields = (tp) => {
    const isTransfer = tp === 'TRANSFER';
    const toField = document.getElementById('txToWalletField');
    const catField = document.getElementById('txCategoryField');
    const wLbl = document.getElementById('txWalletLabel');
    if (toField) toField.style.display = isTransfer ? 'block' : 'none';
    if (catField) catField.style.display = isTransfer ? 'none' : 'block';
    if (wLbl) wLbl.textContent = isTransfer ? 'From Account' : 'Account';
  };

  document.querySelectorAll('[data-tx-type]').forEach((btn) => {
    btn.onclick = () => {
      document.getElementById('txTypeVal').value = btn.dataset.txType;
      document.querySelectorAll('[data-tx-type]').forEach((b) => b.classList.toggle('active', b === btn));
      syncTransferFields(btn.dataset.txType);
    };
  });

  if (existingTx) {
    document.getElementById('delTxBtn').onclick = () => {
      if (!confirm(`Delete "${existingTx.title || 'this transaction'}"?`)) return;
      store.deleteTransaction(existingTx.id);
      closeModal();
      showToast('Transaction deleted');
    };
  }

  document.getElementById('txForm').onsubmit = (e) => {
    e.preventDefault();
    const type = document.getElementById('txTypeVal').value;
    const amountPaise = Math.round(parseFloat(document.getElementById('txAmount').value) * 100);
    if (!Number.isFinite(amountPaise) || amountPaise <= 0) {
      showToast('Enter an amount greater than 0');
      return;
    }
    const walletId = Number(document.getElementById('txWallet').value);
    const toWalletId = type === 'TRANSFER' ? Number(document.getElementById('txToWallet').value) : null;
    if (type === 'TRANSFER') {
      if (store.data.wallets.length < 2) {
        showToast('Create a second account in Manage Accounts to record transfers');
        return;
      }
      if (!toWalletId || toWalletId === walletId) {
        showToast('Choose a different destination (To Account)');
        return;
      }
    }
    store.saveTransaction({
      id: existingTx?.id,
      type,
      amountPaise,
      title: document.getElementById('txTitle').value.trim(),
      walletId,
      toWalletId,
      categoryId: type === 'TRANSFER' ? 0 : Number(document.getElementById('txCategory').value),
      dateMillis: new Date(document.getElementById('txDate').value).getTime(),
      note: document.getElementById('txNote').value.trim(),
      isPaid: true
    });
    closeModal();
    showToast(existingTx ? 'Transaction updated' : 'Transaction added');
  };
}

function openSearchModal() {
  openModal(`
    <div class="modal-header">
      <h3 class="modal-title">Ask LedgeKit & Global Search</h3>
      <button class="icon-btn" data-close-modal aria-label="Close">${icon('close', 16)}</button>
    </div>
    <div class="field">
      <input class="input" id="askInput" placeholder="Try: 'food this month', 'zomato', '#online_order', 'rent'…" autofocus />
    </div>
    <div id="askResults" style="display:flex; flex-direction:column; gap:10px;">
      <p style="font-size:13px; color:var(--text-tertiary);">Runs 100% locally over your loaded transactions.</p>
    </div>
  `);
  const input = document.getElementById('askInput');
  const resultsEl = document.getElementById('askResults');
  input.oninput = () => {
    const res = store.askLedgeKit(input.value);
    if (!res) {
      resultsEl.innerHTML = `<p style="font-size:13px; color:var(--text-tertiary);">Type any merchant, category, #tag, or period.</p>`;
      return;
    }
    resultsEl.innerHTML = `
      <div class="summary-strip">
        <div><div class="summary-lbl">Matches (${res.scopeLabel})</div><div class="summary-val">${res.count}</div></div>
        <div><div class="summary-lbl">Spent</div><div class="summary-val" style="color:var(--error)">-${formatINR(res.expensePaise)}</div></div>
        <div><div class="summary-lbl">Income</div><div class="summary-val" style="color:var(--success)">+${formatINR(res.incomePaise)}</div></div>
      </div>
      ${res.matches.map((t) => `
        <div class="tx-row" data-edit-tx="${t.id}" style="padding:10px 12px;">
          <div class="tx-body">
            <div class="tx-title" style="font-size:13.5px;">${esc(t.title)}</div>
            <div class="tx-meta">${esc(store.getCategoryDisplay(t.categoryId))} • ${formatDateTime(t.dateMillis)}</div>
          </div>
          <div class="tx-amount-pill ${t.type === 'INCOME' ? 'inc' : 'exp'}">${t.type === 'INCOME' ? '+' : '-'}${formatINR(t.amountPaise)}</div>
        </div>
      `).join('')}
    `;
  };
}

function openReviewMatchModal(impId) {
  const cand = store.importCandidates.find((c) => c.id === impId);
  if (!cand || !cand.matchedTx) return;
  const ex = cand.matchedTx;
  const diff = cand.amountPaise - ex.amountPaise;

  openModal(`
    <div class="modal-header">
      <h3 class="modal-title">Review Possible Match</h3>
      <button class="icon-btn" data-close-modal aria-label="Close">${icon('close', 16)}</button>
    </div>
    <div class="card" style="padding:12px 14px; margin-bottom:10px; background:var(--surface-secondary);">
      <span class="pill pill-primary">Incoming</span>
      <div style="display:flex; justify-content:space-between; margin-top:6px;">
        <strong>${esc(cand.title)}</strong>
        <strong class="num" style="color:var(--error)">-${formatINR(cand.amountPaise)}</strong>
      </div>
      <div style="font-size:12px; color:var(--text-secondary);">${formatDateTime(cand.dateMillis)}${cand.referenceId ? ' • Ref: ' + esc(cand.referenceId) : ''}</div>
    </div>
    <div class="card" style="padding:12px 14px; margin-bottom:12px; background:var(--surface-warning);">
      <span class="pill pill-warning">Existing in LedgeKit</span>
      <div style="display:flex; justify-content:space-between; margin-top:6px;">
        <strong>${esc(ex.title)}</strong>
        <strong class="num" style="color:var(--error)">-${formatINR(ex.amountPaise)}</strong>
      </div>
      <div style="font-size:12px; color:var(--text-secondary);">${formatDateTime(ex.dateMillis)} • ${esc(store.getCategoryDisplay(ex.categoryId))}</div>
      ${ex.note ? `<div style="font-size:12px; color:var(--text-secondary); margin-top:4px;">${esc(ex.note)}</div>` : ''}
    </div>
    ${diff !== 0 ? `
      <label style="display:flex; align-items:center; gap:8px; font-size:13px; margin-bottom:14px; cursor:pointer;">
        <input type="checkbox" id="mergeUpdateAmt" />
        Update existing amount to ${formatINR(cand.amountPaise)} on merge
      </label>
    ` : ''}
    <div style="display:flex; flex-direction:column; gap:8px;">
      <button class="btn btn-primary btn-full" id="btnMergeMatch">Merge into Existing</button>
      <div class="grid-2">
        <button class="btn btn-outline" id="btnAddNewMatch">Add New</button>
        <button class="btn btn-danger" id="btnIgnoreMatch">Ignore New</button>
      </div>
    </div>
  `);

  document.getElementById('btnMergeMatch').onclick = () => {
    const updateAmt = document.getElementById('mergeUpdateAmt')?.checked || false;
    const refPart = cand.referenceId ? `Ref: ${cand.referenceId}` : cand.rawLine.slice(0, 80);
    const nextNote = ex.note ? `${ex.note} • ${refPart}` : refPart;
    store.saveTransaction({
      ...ex,
      note: nextNote,
      amountPaise: updateAmt ? cand.amountPaise : ex.amountPaise,
      sourceOrderId: ex.sourceOrderId || (cand.referenceId ? `stmt:ref:${cand.referenceId}` : null)
    });
    store.importCandidates = store.importCandidates.filter((c) => c.id !== impId);
    closeModal();
    store.notify();
    showToast(`Merged into ${ex.title}`);
  };
  document.getElementById('btnAddNewMatch').onclick = () => {
    store.importCandidates = store.importCandidates.map((c) =>
      c.id === impId ? { ...c, matchStatus: 'NEW', matchedTx: null, matchReason: 'Marked as new', selected: true } : c
    );
    closeModal();
    store.notify();
    showToast('Marked as new — ready to add');
  };
  document.getElementById('btnIgnoreMatch').onclick = () => {
    store.importCandidates = store.importCandidates.filter((c) => c.id !== impId);
    closeModal();
    store.notify();
    showToast('Ignored incoming transaction');
  };
}

function openAccountsModal() {
  openModal(`
    <div class="modal-header">
      <h3 class="modal-title">Manage Accounts</h3>
      <button class="icon-btn" data-close-modal aria-label="Close">${icon('close', 16)}</button>
    </div>
    <form id="addWalletForm" style="display:flex; gap:8px; margin-bottom:14px; flex-wrap:wrap;">
      <input class="input" id="newWalletName" style="flex:1; min-width:140px;" required placeholder="Account Name" />
      <input class="input" id="newWalletOpen" type="number" step="0.01" style="width:120px;" value="0" placeholder="Opening ₹" />
      <button class="btn btn-primary" type="submit">Add</button>
    </form>
    <div style="display:flex; flex-direction:column; gap:8px;">
      ${store.data.wallets.map((w) => `
        <div class="card" style="padding:12px 14px; display:flex; justify-content:space-between; align-items:center;">
          <div>
            <strong>${esc(w.name)}</strong>
            <div style="font-size:12.5px; color:var(--text-secondary);">Live balance: <strong class="num">${formatINR(store.getWalletBalancePaise(w.id), w.currencySymbol)}</strong></div>
          </div>
          <div style="display:flex; gap:6px;">
            <button class="btn btn-outline btn-sm" data-edit-wallet="${w.id}">Edit</button>
            ${store.data.wallets.length > 1 ? `<button class="btn btn-danger btn-sm" data-del-wallet="${w.id}">Delete</button>` : ''}
          </div>
        </div>
      `).join('')}
    </div>
  `);
  document.getElementById('addWalletForm').onsubmit = (e) => {
    e.preventDefault();
    store.saveWallet({
      name: document.getElementById('newWalletName').value.trim(),
      initialBalancePaise: Math.round(parseFloat(document.getElementById('newWalletOpen').value || 0) * 100)
    });
    openAccountsModal();
    showToast('Account added');
  };
  document.querySelectorAll('[data-edit-wallet]').forEach((b) => {
    b.onclick = () => {
      const w = store.data.wallets.find((x) => String(x.id) === String(b.dataset.editWallet));
      if (!w) return;
      openSimpleFormModal(
        `Edit Account — ${w.name}`,
        `<div class="field"><label>Account Name</label><input class="input" name="name" required value="${esc(w.name)}" /></div>
         <div class="field"><label>Opening Balance (₹)</label><input class="input" name="opening" type="number" step="0.01" required value="${((w.initialBalancePaise || 0) / 100).toFixed(2)}" /></div>`,
        (fd) => {
          const name = fd.get('name').trim();
          if (!name) return;
          store.saveWallet({ id: w.id, name, initialBalancePaise: Math.round(parseFloat(fd.get('opening') || 0) * 100) });
          openAccountsModal();
          showToast('Account updated');
        }
      );
    };
  });
  document.querySelectorAll('[data-del-wallet]').forEach((b) => {
    b.onclick = () => {
      if (!confirm('Delete this account?')) return;
      store.deleteWallet(b.dataset.delWallet);
      openAccountsModal();
      showToast('Account deleted');
    };
  });
}

function openSimpleFormModal(title, fieldsHtml, onSubmit) {
  openModal(`
    <div class="modal-header">
      <h3 class="modal-title">${esc(title)}</h3>
      <button class="icon-btn" data-close-modal aria-label="Close">${icon('close', 16)}</button>
    </div>
    <form id="simpleModalForm">
      ${fieldsHtml}
      <div style="display:flex; justify-content:flex-end; gap:8px; margin-top:14px;">
        <button class="btn btn-outline" type="button" data-close-modal>Cancel</button>
        <button class="btn btn-primary" type="submit">Save</button>
      </div>
    </form>
  `);
  document.getElementById('simpleModalForm').onsubmit = (e) => {
    e.preventDefault();
    onSubmit(new FormData(e.target));
    closeModal();
  };
}

/* ---------------- Chart Rendering (Insights Trends) ---------------- */


function hydrateStaticIcons() {
  document.querySelectorAll('[data-icon]').forEach((el) => {
    const size = Number(el.dataset.iconSize || 18);
    el.innerHTML = icon(el.dataset.icon, size);
  });
  const openBtn = document.getElementById('openDrawerBtn');
  if (openBtn) openBtn.innerHTML = icon('menu', 18);
  const closeBtn = document.getElementById('closeDrawerBtn');
  if (closeBtn) closeBtn.innerHTML = icon('close', 17);
  const themeBtn = document.getElementById('themeToggleBtn');
  if (themeBtn) themeBtn.innerHTML = icon(store.getTheme() === 'dark' ? 'sun' : 'moon', 17);
}


/* ---------------- Statement Importer (Android Parity) ---------------- */

async function handleStatementFile(file, password = null) {
  if (!file) return;
  try {
    showToast(`Reading ${file.name} locally…`);
    const res = await extractStatementFile(file, password);
    if (res.status === 'password_required') {
      openPdfPasswordModal(file, res.wrongPassword);
      return;
    }
    const { sourceLabel, entries } = parseStatementText(res.text || '', res.fileName || file.name);
    if (!entries.length) {
      showToast('No transactions detected in this file. Try Paste Text or another export format.');
      return;
    }
    store.importMeta.sourceLabel = sourceLabel;
    store.importMeta.fileName = res.fileName || file.name;
    store.importMeta.filter = 'ALL';
    store.importMeta.ignoreIncome = !store.isIncomeTrackingEnabled();
    store.importMeta.ignoreExpense = false;
    store.importMeta.showPasteBox = false;
    store.importCandidates = reconcileStatementEntries(entries, store);
    store.notify();
    showToast(`Found ${entries.length} transaction(s) from ${sourceLabel}`);
  } catch (err) {
    showToast(err?.message || 'Could not parse statement file');
  }
}

function openPdfPasswordModal(file, wrongPassword = false) {
  openModal(`
    <div class="modal-header">
      <div class="modal-title" style="display:flex; align-items:center; gap:8px;">${icon('lock', 18)} Password-Protected PDF</div>
      <button class="icon-btn" data-close-modal aria-label="Close">${icon('close', 16)}</button>
    </div>
    <p style="font-size:13px; color:var(--text-secondary); margin:0 0 12px;">
      <strong>${esc(file.name)}</strong> is encrypted. Enter its PDF password (decrypted locally in your browser).
    </p>
    ${wrongPassword ? `<div class="pill pill-danger" style="margin-bottom:10px;">Incorrect password — please try again</div>` : ''}
    <form id="pdfPassForm">
      <div class="field">
        <label>PDF Password</label>
        <input class="input" type="password" id="pdfPassInput" required autofocus placeholder="e.g. first 4 letters of name + DDMM" />
      </div>
      <div class="modal-footer">
        <button type="button" class="btn btn-outline" data-close-modal="1">Cancel</button>
        <button type="submit" class="btn btn-primary">Unlock &amp; Scan</button>
      </div>
    </form>
  `);
  document.getElementById('pdfPassForm').onsubmit = (e) => {
    e.preventDefault();
    const pass = document.getElementById('pdfPassInput').value;
    closeModal();
    handleStatementFile(file, pass);
  };
}

function openEditImportItemModal(candId) {
  const cand = store.importCandidates.find((c) => c.id === candId);
  if (!cand) return;
  const d = new Date(cand.dateMillis);
  const localIso = new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
  const cats = store.data.categories;

  openModal(`
    <div class="modal-header">
      <div class="modal-title">Edit Statement Entry</div>
      <button class="icon-btn" data-close-modal aria-label="Close">${icon('close', 16)}</button>
    </div>
    <form id="editImpForm">
      <div class="field"><label>Title / Merchant</label><input class="input" name="title" required value="${esc(cand.title)}" /></div>
      <div class="field-row">
        <div class="field"><label>Type</label>
          <select class="select" name="type">
            <option value="EXPENSE" ${cand.type === 'EXPENSE' ? 'selected' : ''}>Expense</option>
            <option value="INCOME" ${cand.type === 'INCOME' ? 'selected' : ''}>Income</option>
          </select>
        </div>
        <div class="field"><label>Amount (₹)</label><input class="input" name="amount" type="number" step="0.01" required value="${(cand.amountPaise / 100).toFixed(2)}" /></div>
      </div>
      <div class="field-row">
        <div class="field"><label>Wallet</label>
          <select class="select" name="walletId">
            ${store.data.wallets.map((w) => `<option value="${w.id}" ${Number(w.id) === Number(cand.walletId) ? 'selected' : ''}>${esc(w.name)}</option>`).join('')}
          </select>
        </div>
        <div class="field"><label>Category</label>
          <select class="select" name="categoryId">
            ${cats.map((c) => `<option value="${c.id}" ${Number(c.id) === Number(cand.categoryId) ? 'selected' : ''}>${esc(store.getCategoryDisplay(c.id))}</option>`).join('')}
          </select>
        </div>
      </div>
      <div class="field"><label>Date &amp; Time</label><input class="input" name="date" type="datetime-local" value="${localIso}" /></div>
      <div class="field"><label>Note / #Tags</label><input class="input" name="note" value="${esc(cand.note || '')}" placeholder="Add #tags or reference note" /></div>
      ${cand.upiId ? `
        <label style="display:flex; align-items:center; gap:8px; font-size:12.5px; color:var(--text-secondary); margin:6px 0 12px; cursor:pointer;">
          <input type="checkbox" name="applyUpi" checked />
          Apply this category to other rows with UPI ID <strong>${esc(cand.upiId)}</strong>
        </label>
      ` : ''}
      <div class="modal-footer">
        <button type="button" class="btn btn-outline" data-close-modal="1">Cancel</button>
        <button type="submit" class="btn btn-primary">Save Changes</button>
      </div>
    </form>
  `);
  document.getElementById('editImpForm').onsubmit = (e) => {
    e.preventDefault();
    const fd = new FormData(e.target);
    const updated = {
      ...cand,
      title: String(fd.get('title') || '').trim() || cand.title,
      type: String(fd.get('type') || 'EXPENSE'),
      amountPaise: Math.round(Math.abs(parseFloat(fd.get('amount') || '0')) * 100),
      walletId: Number(fd.get('walletId')),
      categoryId: Number(fd.get('categoryId')),
      dateMillis: fd.get('date') ? new Date(String(fd.get('date'))).getTime() : cand.dateMillis,
      note: String(fd.get('note') || '').trim()
    };
    const applyUpi = Boolean(fd.get('applyUpi'));
    const { items, peerCount } = applyCategoryEdit(store.importCandidates, updated, applyUpi);
    store.importCandidates = items;
    closeModal();
    store.notify();
    showToast(peerCount > 0 ? `Updated entry + ${peerCount} matching UPI row(s)` : 'Entry updated');
  };
}

function openSplitImportItemModal(candId) {
  const cand = store.importCandidates.find((c) => c.id === candId);
  if (!cand) return;
  const totalRs = (cand.amountPaise / 100).toFixed(2);
  const half1 = (Math.floor(cand.amountPaise / 2) / 100).toFixed(2);
  const half2 = ((cand.amountPaise - Math.floor(cand.amountPaise / 2)) / 100).toFixed(2);
  const catOpts = store.data.categories.map((c) => `<option value="${c.id}">${esc(store.getCategoryDisplay(c.id))}</option>`).join('');

  openModal(`
    <div class="modal-header">
      <div class="modal-title">Split Statement Entry</div>
      <button class="icon-btn" data-close-modal aria-label="Close">${icon('close', 16)}</button>
    </div>
    <p style="font-size:13px; color:var(--text-secondary); margin:0 0 12px;">
      Splitting <strong>${esc(cand.title)}</strong> (${formatINR(cand.amountPaise)}) into multiple categorized transactions.
    </p>
    <form id="splitImpForm">
      <div id="splitLegsHost" style="display:flex; flex-direction:column; gap:10px;">
        <div class="stmt-compare-box split-leg">
          <div class="field-row">
            <div class="field"><label>Part 1 Title</label><input class="input leg-title" value="${esc(cand.title)} (1)" required /></div>
            <div class="field"><label>Amount (₹)</label><input class="input leg-amt" type="number" step="0.01" value="${half1}" required /></div>
          </div>
          <div class="field-row">
            <div class="field"><label>Category</label><select class="select leg-cat">${catOpts}</select></div>
            <div class="field"><label>Tags (optional)</label><input class="input leg-tags" placeholder="#tag1 #tag2" /></div>
          </div>
        </div>
        <div class="stmt-compare-box split-leg">
          <div class="field-row">
            <div class="field"><label>Part 2 Title</label><input class="input leg-title" value="${esc(cand.title)} (2)" required /></div>
            <div class="field"><label>Amount (₹)</label><input class="input leg-amt" type="number" step="0.01" value="${half2}" required /></div>
          </div>
          <div class="field-row">
            <div class="field"><label>Category</label><select class="select leg-cat">${catOpts}</select></div>
            <div class="field"><label>Tags (optional)</label><input class="input leg-tags" placeholder="#tag1 #tag2" /></div>
          </div>
        </div>
      </div>
      <div style="display:flex; justify-content:space-between; align-items:center; margin-top:10px;">
        <button type="button" class="btn btn-outline btn-sm" id="addSplitLegBtn">+ Add Part</button>
        <div id="splitRemLbl" style="font-size:12.5px; font-weight:700; color:var(--success);">Matched ₹${totalRs}</div>
      </div>
      <div class="modal-footer">
        <button type="button" class="btn btn-outline" data-close-modal="1">Cancel</button>
        <button type="submit" class="btn btn-primary">Apply Split</button>
      </div>
    </form>
  `);

  const host = document.getElementById('splitLegsHost');
  host.querySelectorAll('.leg-cat').forEach((sel) => { sel.value = String(cand.categoryId); });

  const updateRem = () => {
    const sumPaise = Array.from(host.querySelectorAll('.leg-amt')).reduce((s, el) => s + Math.round((parseFloat(el.value) || 0) * 100), 0);
    const diff = cand.amountPaise - sumPaise;
    const lbl = document.getElementById('splitRemLbl');
    lbl.textContent = diff === 0 ? `Matched ₹${totalRs}` : `Remaining: ${diff > 0 ? '' : '-'}${formatINR(Math.abs(diff))}`;
    lbl.style.color = diff === 0 ? 'var(--success)' : 'var(--warning)';
  };
  host.addEventListener('input', updateRem);
  document.getElementById('addSplitLegBtn').onclick = () => {
    const idx = host.querySelectorAll('.split-leg').length + 1;
    const div = document.createElement('div');
    div.className = 'stmt-compare-box split-leg';
    div.innerHTML = `
      <div class="field-row">
        <div class="field"><label>Part ${idx} Title</label><input class="input leg-title" value="${esc(cand.title)} (${idx})" required /></div>
        <div class="field"><label>Amount (₹)</label><input class="input leg-amt" type="number" step="0.01" value="0.00" required /></div>
      </div>
      <div class="field-row">
        <div class="field"><label>Category</label><select class="select leg-cat">${catOpts}</select></div>
        <div class="field"><label>Tags (optional)</label><input class="input leg-tags" placeholder="#tag1 #tag2" /></div>
      </div>
    `;
    div.querySelector('.leg-cat').value = String(cand.categoryId);
    host.appendChild(div);
    updateRem();
  };

  document.getElementById('splitImpForm').onsubmit = (e) => {
    e.preventDefault();
    const parts = Array.from(host.querySelectorAll('.split-leg')).map((el) => ({
      title: el.querySelector('.leg-title').value.trim(),
      amountPaise: Math.round((parseFloat(el.querySelector('.leg-amt').value) || 0) * 100),
      categoryId: Number(el.querySelector('.leg-cat').value),
      tags: el.querySelector('.leg-tags').value.split(/[\s,]+/).filter(Boolean)
    })).filter((p) => p.amountPaise > 0);
    if (parts.length < 2) {
      showToast('Enter at least 2 parts with amounts > 0');
      return;
    }
    store.importCandidates = splitStatementItem(store.importCandidates, cand.id, parts);
    closeModal();
    store.notify();
    showToast(`Split into ${parts.length} transactions`);
  };
}

function openBulkTagModal() {
  const meta = store.importMeta;
  const selectedIds = store.importCandidates
    .filter((c) => c.selected && !(meta.ignoreIncome && c.type === 'INCOME') && !(meta.ignoreExpense && c.type === 'EXPENSE'))
    .map((c) => c.id);
  if (!selectedIds.length) { showToast('Select at least one row to tag'); return; }

  const tagCounts = new Map();
  (store.data.transactions || []).forEach((t) => {
    const matches = String(t.note || '').match(/#([a-zA-Z0-9_]+)/g) || [];
    matches.forEach((m) => {
      const k = m.slice(1).toLowerCase();
      tagCounts.set(k, (tagCounts.get(k) || 0) + 1);
    });
  });
  const existingTags = [...tagCounts.entries()].sort((a, b) => b[1] - a[1]).slice(0, 18);

  openModal(`
    <div class="modal-header">
      <div class="modal-title">Tag ${selectedIds.length} Selected Entry(s)</div>
      <button class="icon-btn" data-close-modal aria-label="Close">${icon('close', 16)}</button>
    </div>
    <form id="bulkTagForm">
      <div class="field">
        <label>Tags (space or comma separated)</label>
        <input class="input" id="bulkTagInput" placeholder="#online_order #work #karur" required />
      </div>
      ${existingTags.length ? `
        <div style="margin-bottom:12px;">
          <div style="font-size:12px; color:var(--text-secondary); margin-bottom:6px;">Tap existing tags to add:</div>
          <div style="display:flex; gap:6px; flex-wrap:wrap;">
            ${existingTags.map(([t]) => `<button type="button" class="stmt-toggle-chip" data-pick-tag="${esc(t)}">#${esc(t)}</button>`).join('')}
          </div>
        </div>
      ` : ''}
      <div class="modal-footer">
        <button type="button" class="btn btn-outline" data-close-modal="1">Cancel</button>
        <button type="submit" class="btn btn-primary">Apply Tags</button>
      </div>
    </form>
  `);
  const inp = document.getElementById('bulkTagInput');
  document.getElementById('modalHost').querySelectorAll('[data-pick-tag]').forEach((btn) => {
    btn.onclick = () => {
      const t = '#' + btn.dataset.pickTag;
      if (!inp.value.includes(t)) inp.value = (inp.value + ' ' + t).trim();
    };
  });
  document.getElementById('bulkTagForm').onsubmit = (e) => {
    e.preventDefault();
    const tags = inp.value.split(/[\s,]+/).filter(Boolean);
    store.importCandidates = applyTagsToItems(store.importCandidates, selectedIds, tags);
    closeModal();
    store.notify();
    showToast(`Tagged ${selectedIds.length} transaction(s)`);
  };
}

function bindStatementUploadControls() {
  const fileInput = document.getElementById('statementFileInput');
  if (fileInput && !fileInput.dataset.bound) {
    fileInput.dataset.bound = '1';
    fileInput.onchange = (e) => {
      const f = e.target.files?.[0];
      if (f) handleStatementFile(f);
      fileInput.value = '';
    };
  }
  const dz = document.getElementById('statementDropZone');
  if (dz && !dz.dataset.bound) {
    dz.dataset.bound = '1';
    dz.addEventListener('dragover', (e) => { e.preventDefault(); dz.classList.add('dragover'); });
    dz.addEventListener('dragleave', () => dz.classList.remove('dragover'));
    dz.addEventListener('drop', (e) => {
      e.preventDefault();
      dz.classList.remove('dragover');
      const f = e.dataTransfer?.files?.[0];
      if (f) handleStatementFile(f);
    });
  }
}

function mountHomeSparklineIfNeeded() {
  if (sparklineChart) {
    sparklineChart.destroy();
    sparklineChart = null;
  }
  const canvas = document.getElementById('homeNetSparkline');
  if (!canvas || !window.Chart) return;
  const now = Date.now();
  const txs = store.getFilteredTransactions().filter((t) => t.dateMillis <= now).sort((a, b) => a.dateMillis - b.dateMillis);
  if (!txs.length) return;
  let running = store.data.wallets
    .filter((w) => store.selectedWalletId === 'all' || String(w.id) === String(store.selectedWalletId))
    .reduce((s, w) => s + w.initialBalancePaise, 0);

  const byMonth = new Map();
  txs.forEach((t) => {
    if (t.type === 'INCOME') running += t.amountPaise;
    else if (t.type === 'EXPENSE') running -= t.amountPaise;
    const d = new Date(t.dateMillis);
    const key = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
    byMonth.set(key, running / 100);
  });
  const labels = [...byMonth.keys()].slice(-12);
  const values = labels.map((k) => byMonth.get(k));
  const ctx = canvas.getContext('2d');
  const grad = ctx.createLinearGradient(0, 0, 0, 110);
  grad.addColorStop(0, 'rgba(47, 102, 232, 0.24)');
  grad.addColorStop(1, 'rgba(47, 102, 232, 0.0)');

  sparklineChart = new window.Chart(canvas, {
    type: 'line',
    data: {
      labels,
      datasets: [{
        data: values,
        borderColor: '#2F66E8',
        backgroundColor: grad,
        fill: true,
        tension: 0.32,
        pointRadius: 0,
        pointHoverRadius: 4,
        borderWidth: 2.2
      }]
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      plugins: { legend: { display: false } },
      scales: {
        x: { display: false },
        y: { display: false }
      }
    }
  });
}

function mountInsightsChartIfNeeded() {
  if (activeChart) {
    activeChart.destroy();
    activeChart = null;
  }
  const canvas = document.getElementById('insightsTrendChart');
  if (!canvas || !window.Chart) return;
  const txs = getInsightsFilteredTxs();
  const buckets = new Map();
  txs.forEach((t) => {
    const d = new Date(t.dateMillis);
    const key = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
    if (!buckets.has(key)) buckets.set(key, { exp: 0, inc: 0 });
    const b = buckets.get(key);
    if (t.type === 'EXPENSE') b.exp += t.amountPaise / 100;
    else if (t.type === 'INCOME') b.inc += t.amountPaise / 100;
  });
  const keys = [...buckets.keys()].sort().slice(-8);
  const prettyLabels = keys.map((k) => {
    const [yr, mo] = k.split('-').map(Number);
    return new Date(yr, mo - 1, 1).toLocaleDateString('en-IN', { month: 'short', year: 'numeric' });
  });
  const isDark = store.getTheme() === 'dark';
  const tickColor = isDark ? '#9B9B9B' : '#666666';
  const gridColor = isDark ? 'rgba(255, 255, 255, 0.07)' : 'rgba(15, 23, 42, 0.06)';
  activeChart = new window.Chart(canvas, {
    type: 'bar',
    data: {
      labels: prettyLabels,
      datasets: store.isIncomeTrackingEnabled() ? [
        { label: 'Income (₹)', data: keys.map((k) => Math.round(buckets.get(k).inc)), backgroundColor: isDark ? '#4ADE80' : '#16A34A', borderRadius: 8, maxBarThickness: 44 },
        { label: 'Expense (₹)', data: keys.map((k) => Math.round(buckets.get(k).exp)), backgroundColor: isDark ? '#4D82F7' : '#2F66E8', borderRadius: 8, maxBarThickness: 44 }
      ] : [
        { label: 'Expense (₹)', data: keys.map((k) => Math.round(buckets.get(k).exp)), backgroundColor: isDark ? '#4D82F7' : '#2F66E8', borderRadius: 8, maxBarThickness: 48 }
      ]
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      animation: false,
      plugins: {
        legend: { position: 'bottom', labels: { color: tickColor, usePointStyle: true, padding: 16 } },
        tooltip: {
          callbacks: {
            label: (ctx) => `${ctx.dataset.label.replace(' (₹)', '')}: ₹${Number(ctx.parsed.y || 0).toLocaleString('en-IN')}`
          }
        }
      },
      scales: {
        x: { grid: { display: false }, ticks: { color: tickColor } },
        y: {
          beginAtZero: true,
          grid: { color: gridColor },
          ticks: {
            color: tickColor,
            callback: (v) => '₹' + Number(v).toLocaleString('en-IN')
          }
        }
      }
    }
  });
}

/* ---------------- Main Render Loop ---------------- */

const ROUTE_TITLES = {
  home: 'Home',
  debt: 'Debt Manager',
  debts: 'Debt Manager',
  activity: 'Activity',
  budgets: 'Budgets & Goals',
  insights: 'Insights',
  ordervault: 'OrderVault',
  recurring: 'Recurring Bills',
  split: 'Split Bills',
  networth: 'Net Worth & Khata',
  tools: 'Weight & Fuel',
  sync: 'Import & Drive Sync'
};

function render() {
  // Update chrome
  document.getElementById('topbarDate').textContent = new Date().toLocaleDateString('en-IN', {
    weekday: 'short', day: 'numeric', month: 'short', year: 'numeric'
  });
  const hr = new Date().getHours();
  const greet = hr < 12 ? 'Good morning' : hr < 17 ? 'Good afternoon' : 'Good evening';
  document.getElementById('topbarDate').textContent = `${new Date().toLocaleDateString('en-IN', { day: 'numeric', month: 'short' })} • ${greet}`;
  document.getElementById('topbarTitle').textContent = store.route === 'home' && store.drive.name ? store.drive.name : (ROUTE_TITLES[store.route] || 'LedgeKit');
  const themeBtn = document.getElementById('themeToggleBtn');
  if (themeBtn) themeBtn.innerHTML = icon(store.getTheme() === 'dark' ? 'sun' : 'moon', 17);
  document.getElementById('navTxCount').textContent = store.data.transactions.length;
  document.getElementById('navOrderCount').textContent = store.data.vaultOrders.length;

  // Nav active states
  document.querySelectorAll('[data-route]').forEach((el) => {
    el.classList.toggle('active', el.dataset.route === store.route);
  });

  // Wallet dropdown
  const wSel = document.getElementById('globalWalletSelect');
  wSel.innerHTML = `<option value="all">All Wallets</option>` +
    store.data.wallets.map((w) => `<option value="${w.id}" ${String(store.selectedWalletId) === String(w.id) ? 'selected' : ''}>${esc(w.name)}</option>`).join('');

  // Drive status indicators
  const d = store.drive;
  const sDot = document.getElementById('sidebarDriveDot');
  const tDot = document.getElementById('topbarSyncDot');
  sDot.className = 'vault-dot ' + (d.connected ? (d.dirty ? 'dirty' : 'connected') : '');
  tDot.className = 'sync-dot ' + (d.connected ? (d.dirty ? 'dirty' : 'ok') : '');
  document.getElementById('sidebarDriveTitle').textContent = d.connected
    ? (d.dirty ? 'Unsaved changes' : 'Drive synced')
    : (d.lastEmail ? 'Cached locally' : 'Connect Google Drive');
  document.getElementById('sidebarDriveSub').textContent = d.connected
    ? d.email
    : (d.lastEmail ? `${d.lastEmail} • Reconnect` : 'Zero-server • appDataFolder');
  document.getElementById('topbarSyncLabel').textContent = d.connected
    ? (d.dirty ? 'Push' : 'Synced')
    : (d.lastEmail ? 'Reconnect' : 'Drive');

  // Status banner for dirty Drive state
  const bannerHost = document.getElementById('statusBannerHost');
  if (d.connected && d.dirty) {
    bannerHost.innerHTML = `
      <div class="drive-banner warn">
        <span style="font-size:13px; font-weight:600;">You have local edits not yet pushed to Google Drive.</span>
        <button class="btn btn-primary btn-sm" data-action="drive-push">Push to Drive now</button>
      </div>
    `;
  } else {
    bannerHost.innerHTML = '';
  }

  // Render active view
  const main = document.getElementById('mainView');
  const renderers = {
    home: renderHomeView,
    activity: renderActivityView,
    budgets: renderBudgetsView,
    insights: renderInsightsView,
    ordervault: renderOrderVaultView,
    recurring: renderRecurringView,
    split: renderSplitView,
    networth: renderNetWorthView,
    tools: renderToolsView,
    debt: renderDebtView,
    sync: renderSyncView
  };
  main.innerHTML = (renderers[store.route] || renderHomeView)();

  if (store.route === 'home') {
    mountHomeSparklineIfNeeded();
  } else if (store.route === 'insights' && store.insightsTab === 'trends') {
    mountInsightsChartIfNeeded();
  } else if (store.route === 'sync') {
    bindStatementUploadControls();
  }
  const homeSort = document.getElementById('homeSortSelect');
  if (homeSort) {
    homeSort.onchange = () => { store.homeSort = homeSort.value; store.notify(); };
  }
  const actSearch = document.getElementById('activitySearchInput');
  if (actSearch) {
    actSearch.oninput = () => { store.activitySearch = actSearch.value; store.notify(); };
  }

  // Bind dynamic view inputs
  const actCat = document.getElementById('activityCatFilter');
  if (actCat) {
    actCat.onchange = () => {
      store.activityCategoryId = actCat.value;
      store.notify();
    };
  }
  const ovSearch = document.getElementById('ovSearchInput');
  if (ovSearch) {
    ovSearch.oninput = () => {
      store.orderVaultSearch = ovSearch.value;
      store.notify();
    };
  }
}

/* ---------------- Delegated Click & Keyboard Wiring ---------------- */

function closeDrawer() {
  document.getElementById('sidebar').classList.remove('open');
  document.getElementById('drawerBackdrop').classList.remove('open');
}

document.addEventListener('click', (e) => {
  const target = e.target.closest('[data-route], [data-goto], [data-action], [data-close-modal], [data-edit-tx], [data-select-wallet], [data-home-cat], [data-home-tag], [data-pick-day], [data-act-period], [data-ins-range], [data-ins-tab], [data-toggle-tree], [data-inspect-cat], [data-ov-platform], [data-ov-tab], [data-edit-budget], [data-del-budget], [data-edit-goal], [data-contrib-goal], [data-del-goal], [data-pay-bill], [data-del-bill], [data-add-split-exp], [data-settle-split], [data-del-split], [data-del-split-exp], [data-del-weight], [data-del-fuel], [data-toggle-imp], [data-review-imp], [data-split-imp], [data-edit-imp], [data-stmt-wallet], [data-stmt-filter]');
  if (!target) {
    if (e.target.id === 'modalHost') closeModal();
    return;
  }

  if (target.hasAttribute('data-close-modal')) { closeModal(); return; }
  if (target.dataset.route) { store.setRoute(target.dataset.route); closeDrawer(); return; }
  if (target.dataset.goto) { store.setRoute(target.dataset.goto); closeDrawer(); return; }
  if (target.dataset.selectWallet) { store.selectedWalletId = target.dataset.selectWallet; store.notify(); return; }
  if (target.dataset.homeCat) { store.homeCategoryId = target.dataset.homeCat; store.notify(); return; }
  if (target.dataset.homeTag) { store.homeTag = target.dataset.homeTag; store.notify(); return; }
  if (target.dataset.pickDay) { store.activityPeriod = 'daily'; store.activitySelectedDay = target.dataset.pickDay; store.notify(); return; }
  if (target.dataset.actPeriod) { store.activityPeriod = target.dataset.actPeriod; store.notify(); return; }
  if (target.dataset.insRange) { store.insightsRange = target.dataset.insRange; store.notify(); return; }
  if (target.dataset.insTab) { store.insightsTab = target.dataset.insTab; store.notify(); return; }
  if (target.dataset.ovPlatform) { store.orderVaultPlatform = target.dataset.ovPlatform; store.notify(); return; }
  if (target.dataset.ovTab) { store.orderVaultTab = target.dataset.ovTab; store.notify(); return; }

  if (target.dataset.toggleTree) {
    const id = Number(target.dataset.toggleTree);
    if (store.expandedTreeIds.has(id)) store.expandedTreeIds.delete(id);
    else store.expandedTreeIds.add(id);
    store.notify();
    return;
  }
  if (target.dataset.inspectCat) {
    store.activityCategoryId = target.dataset.inspectCat;
    store.activityPeriod = store.insightsRange === 'this_month' ? 'monthly' : 'all';
    store.setRoute('activity');
    return;
  }
  if (target.dataset.editTx) {
    const tx = store.data.transactions.find((t) => t.id === Number(target.dataset.editTx));
    if (tx) openTransactionModal(tx);
    return;
  }
  if (target.dataset.delBudget) {
    store.deleteBudget(target.dataset.delBudget);
    showToast('Budget removed');
    return;
  }
  if (target.dataset.contribGoal) {
    const g = store.data.goals.find((x) => x.id === Number(target.dataset.contribGoal));
    if (g) {
      openSimpleFormModal(
        `Contribute to ${g.name}`,
        `<div class="field"><label>Amount to Add (₹)</label><input class="input" name="amount" type="number" step="1" min="1" required placeholder="1000" autofocus /></div>`,
        (fd) => {
          const paise = Math.round(parseFloat(fd.get('amount')) * 100);
          if (paise > 0) {
            store.contributeToGoal(g.id, paise);
            showToast(`Added ${formatINR(paise)} to ${g.name}`);
          }
        }
      );
    }
    return;
  }
  if (target.dataset.editBudget) {
    const b = store.data.budgets.find((x) => String(x.id) === String(target.dataset.editBudget));
    if (b) {
      openSimpleFormModal(
        `Edit Budget — ${b.name}`,
        `<div class="field"><label>Budget Name</label><input class="input" name="name" required value="${esc(b.name)}" /></div>
         <div class="field"><label>Monthly Limit (₹)</label><input class="input" name="limit" type="number" step="0.01" min="0.01" required value="${((b.limitAmountPaise || 0) / 100).toFixed(2)}" /></div>
         <div class="field"><label>Category</label><select class="select" name="cat"><option value="">All Categories</option>${store.data.categories.filter((c) => !c.isIncome).map((c) => `<option value="${c.id}" ${c.id === b.categoryId ? 'selected' : ''}>${esc(store.getCategoryDisplay(c.id))}</option>`).join('')}</select></div>`,
        (fd) => {
          const limitPaise = Math.round(parseFloat(fd.get('limit')) * 100);
          if (!Number.isFinite(limitPaise) || limitPaise <= 0) { showToast('Budget limit must be greater than 0'); return; }
          store.saveBudget({ id: b.id, name: fd.get('name').trim(), limitAmountPaise: limitPaise, categoryId: fd.get('cat') ? Number(fd.get('cat')) : null, periodDays: b.periodDays || 30 });
          showToast('Budget updated');
        }
      );
    }
    return;
  }
  if (target.dataset.editGoal) {
    const g = store.data.goals.find((x) => String(x.id) === String(target.dataset.editGoal));
    if (g) {
      openSimpleFormModal(
        `Edit Goal — ${g.name}`,
        `<div class="field"><label>Goal Name</label><input class="input" name="name" required value="${esc(g.name)}" /></div>
         <div class="field"><label>Target Amount (₹)</label><input class="input" name="target" type="number" step="0.01" min="0.01" required value="${((g.targetAmountPaise || 0) / 100).toFixed(2)}" /></div>
         <div class="field"><label>Saved So Far (₹)</label><input class="input" name="saved" type="number" step="0.01" min="0" value="${((g.savedAmountPaise || 0) / 100).toFixed(2)}" /></div>`,
        (fd) => {
          const targetPaise = Math.round(parseFloat(fd.get('target')) * 100);
          const savedPaise = Math.round(parseFloat(fd.get('saved') || 0) * 100);
          if (!Number.isFinite(targetPaise) || targetPaise <= 0) { showToast('Goal target must be greater than 0'); return; }
          if (!Number.isFinite(savedPaise) || savedPaise < 0) { showToast('Saved amount cannot be negative'); return; }
          store.saveGoal({ id: g.id, name: fd.get('name').trim(), targetAmountPaise: targetPaise, savedAmountPaise: savedPaise });
          showToast('Savings goal updated');
        }
      );
    }
    return;
  }
  if (target.dataset.settleSplit) {
    store.settleSplitGroup(target.dataset.settleSplit);
    showToast('Split group status updated');
    return;
  }
  if (target.dataset.delSplit) {
    if (!confirm('Delete this split group and all its expenses?')) return;
    store.deleteSplitGroup(target.dataset.delSplit);
    showToast('Split group deleted');
    return;
  }
  if (target.dataset.delSplitExp) {
    const [gid, eid] = target.dataset.delSplitExp.split(':');
    if (gid && eid) {
      store.deleteSplitExpense(gid, eid);
      showToast('Split expense removed');
    }
    return;
  }
  if (target.dataset.delWeight) {
    store.deleteWeightEntry(target.dataset.delWeight);
    showToast('Weight log deleted');
    return;
  }
  if (target.dataset.delFuel) {
    store.deleteFuelLog(target.dataset.delFuel);
    showToast('Fuel log deleted');
    return;
  }
  if (target.dataset.delGoal) {
    store.deleteGoal(target.dataset.delGoal);
    showToast('Savings goal removed');
    return;
  }
  if (target.dataset.payBill) {
    const b = store.data.recurringBills.find((x) => String(x.id) === String(target.dataset.payBill));
    if (b) {
      store.saveTransaction({
        type: 'EXPENSE',
        title: b.name,
        amountPaise: b.amountPaise,
        walletId: store.data.wallets[0]?.id || 1,
        categoryId: b.categoryId != null ? Number(b.categoryId) : 0,
        dateMillis: Date.now(),
        note: 'Paid recurring bill',
        isPaid: true
      });
      showToast(`Logged payment for ${b.name}`);
    }
    return;
  }
  if (target.dataset.delBill) {
    store.deleteRecurringBill(target.dataset.delBill);
    showToast('Recurring bill deleted');
    return;
  }
  if (target.dataset.addSplitExp) {
    const g = store.data.splitBills.find((x) => String(x.id) === String(target.dataset.addSplitExp));
    if (g) {
      openSimpleFormModal(
        `Add Expense — ${g.name}`,
        `<div class="field"><label>Title</label><input class="input" name="title" required placeholder="Dinner, Hotel, Fuel" /></div>
         <div class="field"><label>Amount (₹)</label><input class="input" name="amount" type="number" step="0.01" required /></div>
         <div class="field"><label>Paid by</label><select class="select" name="paidBy">${(g.members || []).map((m) => `<option value="${esc(m)}">${esc(m)}</option>`).join('')}</select></div>`,
        (fd) => {
          store.addSplitExpense(g.id, fd.get('title'), fd.get('paidBy'), Math.round(parseFloat(fd.get('amount')) * 100));
          showToast('Split expense added');
        }
      );
    }
    return;
  }
  if (target.dataset.toggleImp) {
    store.importCandidates = store.importCandidates.map((c) =>
      c.id === target.dataset.toggleImp ? { ...c, selected: !c.selected } : c
    );
    store.notify();
    return;
  }
  if (target.dataset.reviewImp) {
    openReviewMatchModal(target.dataset.reviewImp);
    return;
  }
  if (target.dataset.splitImp) {
    openSplitImportItemModal(target.dataset.splitImp);
    return;
  }
  if (target.dataset.editImp) {
    openEditImportItemModal(target.dataset.editImp);
    return;
  }
  if (target.dataset.stmtWallet) {
    const wid = Number(target.dataset.stmtWallet);
    const meta = store.importMeta;
    let count = 0;
    store.importCandidates = store.importCandidates.map((c) => {
      const visibleSelected = c.selected && !(meta.ignoreIncome && c.type === 'INCOME') && !(meta.ignoreExpense && c.type === 'EXPENSE');
      if (!visibleSelected) return c;
      count++;
      return { ...c, walletId: wid };
    });
    store.notify();
    if (count > 0) showToast(`Applied wallet to ${count} selected row(s)`);
    return;
  }
  if (target.dataset.stmtFilter) {
    store.importMeta.filter = target.dataset.stmtFilter;
    store.notify();
    return;
  }

  const action = target.dataset.action;
  if (!action) return;

  if (action === 'open-drive-modal') openDriveModal();
  else if (action === 'open-local-import') openLocalImportPicker();
  else if (action === 'open-add-tx') openTransactionModal();
  else if (action === 'open-month-insights') { store.insightsRange = 'this_month'; store.insightsTab = 'overview'; store.setRoute('insights'); }
  else if (action === 'activity-show-insights') { store.insightsRange = store.activityPeriod === 'yearly' ? 'this_year' : store.activityPeriod === 'all' ? 'all' : 'this_month'; store.setRoute('insights'); }
  else if (action === 'tree-expand-all') { store.data.categories.forEach((c) => store.expandedTreeIds.add(c.id)); store.expandedTreeIds.add(0); store.notify(); }
  else if (action === 'tree-collapse-all') { store.expandedTreeIds.clear(); store.notify(); }
  else if (action === 'open-accounts-modal') openAccountsModal();
  else if (action === 'open-categories-modal') {
    openSimpleFormModal(
      'Add Category',
      `<div class="field"><label>Category Name</label><input class="input" name="name" required placeholder="e.g. Coffee, Subscriptions" /></div>
       <div class="field"><label>Parent Category (optional)</label><select class="select" name="parent"><option value="">Top-level category</option>${store.data.categories.filter((c) => !c.parentCategoryId).map((c) => `<option value="${c.id}">${esc(c.name)}</option>`).join('')}</select></div>`,
      (fd) => {
        store.saveCategory({ name: fd.get('name').trim(), parentCategoryId: fd.get('parent') ? Number(fd.get('parent')) : null, iconKey: fd.get('name').trim(), isIncome: false });
        showToast('Category added');
      }
    );
  }
  else if (action === 'open-budget-modal') {
    openSimpleFormModal(
      'New Budget',
      `<div class="field"><label>Budget Name</label><input class="input" name="name" required placeholder="e.g. Monthly Budget, Food" /></div>
       <div class="field"><label>Monthly Limit (₹)</label><input class="input" name="limit" type="number" step="0.01" min="0.01" required placeholder="30000" /></div>
       <div class="field"><label>Category</label><select class="select" name="cat"><option value="">All Categories</option>${store.data.categories.filter((c) => !c.isIncome).map((c) => `<option value="${c.id}">${esc(store.getCategoryDisplay(c.id))}</option>`).join('')}</select></div>`,
      (fd) => {
        const limitPaise = Math.round(parseFloat(fd.get('limit')) * 100);
        if (!Number.isFinite(limitPaise) || limitPaise <= 0) { showToast('Budget limit must be greater than 0'); return; }
        store.saveBudget({ name: fd.get('name').trim(), limitAmountPaise: limitPaise, categoryId: fd.get('cat') ? Number(fd.get('cat')) : null, periodDays: 30 });
        showToast('Budget created');
      }
    );
  }
  else if (action === 'open-goal-modal') {
    openSimpleFormModal(
      'New Savings Goal',
      `<div class="field"><label>Goal Name</label><input class="input" name="name" required placeholder="e.g. Emergency Fund" /></div>
       <div class="field"><label>Target Amount (₹)</label><input class="input" name="target" type="number" step="0.01" min="0.01" required /></div>
       <div class="field"><label>Saved So Far (₹)</label><input class="input" name="saved" type="number" step="0.01" min="0" value="0" /></div>`,
      (fd) => {
        const targetPaise = Math.round(parseFloat(fd.get('target')) * 100);
        const savedPaise = Math.round(parseFloat(fd.get('saved') || 0) * 100);
        if (!Number.isFinite(targetPaise) || targetPaise <= 0) { showToast('Goal target must be greater than 0'); return; }
        if (!Number.isFinite(savedPaise) || savedPaise < 0) { showToast('Saved amount cannot be negative'); return; }
        store.saveGoal({ name: fd.get('name').trim(), targetAmountPaise: targetPaise, savedAmountPaise: savedPaise });
        showToast('Savings goal created');
      }
    );
  }
  else if (action === 'open-recurring-modal') {
    openSimpleFormModal(
      'New Recurring Bill',
      `<div class="field"><label>Bill Name</label><input class="input" name="name" required placeholder="e.g. House Rent, Broadband" /></div>
       <div class="field"><label>Amount (₹)</label><input class="input" name="amount" type="number" step="0.01" min="0.01" required /></div>
       <div class="field"><label>Repeat Every (Days)</label><input class="input" name="days" type="number" min="1" step="1" value="30" required /></div>
       <div class="field"><label>Category</label><select class="select" name="cat"><option value="0">Uncategorized</option>${store.data.categories.filter((c) => !c.isIncome).map((c) => `<option value="${c.id}">${esc(store.getCategoryDisplay(c.id))}</option>`).join('')}</select></div>`,
      (fd) => {
        const amountPaise = Math.round(parseFloat(fd.get('amount')) * 100);
        const days = parseInt(fd.get('days'), 10);
        if (!Number.isFinite(amountPaise) || amountPaise <= 0) { showToast('Bill amount must be greater than 0'); return; }
        if (!Number.isFinite(days) || days < 1) { showToast('Repeat interval must be at least 1 day'); return; }
        store.addRecurringBill({ name: fd.get('name').trim(), amountPaise, cycleDays: days, categoryId: Number(fd.get('cat') || 0), nextDueMillis: Date.now() + days * 86400000 });
        showToast('Recurring bill added');
      }
    );
  }
  else if (action === 'open-split-group-modal') {
    openSimpleFormModal(
      'New Split Group',
      `<div class="field"><label>Group Name</label><input class="input" name="name" required placeholder="e.g. Goa Trip" /></div>
       <div class="field"><label>Members (comma separated)</label><input class="input" name="members" required placeholder="Logesh, Arun, Karthik" /></div>`,
      (fd) => {
        const members = fd.get('members').split(',').map((s) => s.trim()).filter(Boolean);
        store.addSplitGroup(fd.get('name').trim(), members);
        showToast('Split group created');
      }
    );
  }
  else if (action === 'open-weight-profile-modal') {
    const wt = store.data.weightTracker || { heightCm: 173, targetKg: 70 };
    openSimpleFormModal(
      'Edit Height & Target Weight',
      `<div class="field"><label>Height (cm)</label><input class="input" name="heightCm" type="number" step="0.5" min="50" max="250" required value="${wt.heightCm || 173}" /></div>
       <div class="field"><label>Target Weight (kg)</label><input class="input" name="targetKg" type="number" step="0.1" min="20" max="300" required value="${wt.targetKg || 70}" /></div>`,
      (fd) => {
        const h = parseFloat(fd.get('heightCm'));
        const t = parseFloat(fd.get('targetKg'));
        if (!Number.isFinite(h) || h <= 0 || !Number.isFinite(t) || t <= 0) { showToast('Enter valid positive height and target weight'); return; }
        store.updateWeightProfile(h, t);
        showToast('Weight target updated');
      }
    );
  }
  else if (action === 'open-weight-modal') {
    openSimpleFormModal(
      'Log Weight',
      `<div class="field"><label>Weight (kg)</label><input class="input" name="kg" type="number" step="0.1" min="1" max="500" required placeholder="72.5" /></div>
       <div class="field"><label>Note</label><input class="input" name="note" placeholder="Morning fasted" /></div>`,
      (fd) => {
        const kg = parseFloat(fd.get('kg'));
        if (!Number.isFinite(kg) || kg <= 0) { showToast('Weight must be greater than 0 kg'); return; }
        store.addWeightEntry(kg, fd.get('note').trim());
        showToast('Weight logged');
      }
    );
  }
  else if (action === 'open-fuel-modal') {
    openSimpleFormModal(
      'Log Fuel Fill-up',
      `<div class="field"><label>Odometer (km)</label><input class="input" name="odo" type="number" min="0" step="0.1" required /></div>
       <div class="field"><label>Fuel (Liters)</label><input class="input" name="liters" type="number" step="0.01" min="0.01" required /></div>
       <div class="field"><label>Total Cost (₹)</label><input class="input" name="cost" type="number" step="0.01" min="0.01" required /></div>`,
      (fd) => {
        const odo = parseFloat(fd.get('odo'));
        const liters = parseFloat(fd.get('liters'));
        const costPaise = Math.round(parseFloat(fd.get('cost')) * 100);
        if (!Number.isFinite(odo) || odo < 0 || !Number.isFinite(liters) || liters <= 0 || !Number.isFinite(costPaise) || costPaise <= 0) {
          showToast('Enter valid positive fuel values');
          return;
        }
        store.addFuelLog(odo, liters, costPaise);
        showToast('Fuel fill-up logged');
      }
    );
  }
  else if (action === 'drive-connect') {
    const val = document.getElementById('oauthClientIdInput')?.value || getSavedOAuthClientId();
    connectAndPullDrive(val);
  }
  else if (action === 'drive-pull') pullFromDrive();
  else if (action === 'drive-push') pushToDrive();
  else if (action === 'drive-disconnect') {
    clearDriveSession();
    store.drive.connected = false;
    store.drive.accessToken = null;
    store.notify();
    showToast('Disconnected from Google Drive');
  }
  else if (action === 'clear-local-cache') {
    if (confirm('Clear local cached data from this browser? Your Google Drive backup is NOT affected.')) {
      clearDriveSession();
      clearLastSyncMeta();
      store.drive.connected = false;
      store.drive.accessToken = null;
      store.drive.email = '';
      store.drive.name = '';
      store.drive.lastEmail = '';
      store.drive.lastSyncMillis = null;
      store.clearLocalData();
      showToast('Cleared local browser cache');
    }
  }
  else if (action === 'export-json') {
    triggerFileDownload(`ledgekit-backup-${new Date().toISOString().slice(0, 10)}.json`, serializeBackupJson(store.data));
    showToast('Downloaded JSON backup');
  }
  else if (action === 'export-csv') {
    const rows = ['Date,Title,Type,Amount,Category,Wallet,Note'];
    const wMap = store.getWalletMap();
    store.data.transactions.forEach((t) => {
      rows.push([
        new Date(t.dateMillis).toISOString(),
        `"${t.title.replace(/"/g, '""')}"`,
        t.type,
        (t.amountPaise / 100).toFixed(2),
        `"${store.getCategoryDisplay(t.categoryId).replace(/"/g, '""')}"`,
        `"${(wMap.get(t.walletId)?.name || '').replace(/"/g, '""')}"`,
        `"${(t.note || '').replace(/"/g, '""')}"`
      ].join(','));
    });
    triggerFileDownload(`ledgekit-ledger-${new Date().toISOString().slice(0, 10)}.csv`, rows.join('\n'), 'text/csv');
    showToast('Exported CSV ledger');
  }
  else if (action === 'stmt-pick-file') {
    document.getElementById('statementFileInput')?.click();
  }
  else if (action === 'stmt-toggle-paste') {
    store.importMeta.showPasteBox = !store.importMeta.showPasteBox;
    store.notify();
  }
  else if (action === 'stmt-clear-all') {
    store.importCandidates = [];
    store.importMeta.sourceLabel = '';
    store.importMeta.fileName = '';
    store.importMeta.filter = 'ALL';
    store.importMeta.ignoreIncome = !store.isIncomeTrackingEnabled();
    store.importMeta.ignoreExpense = false;
    store.notify();
  }
  else if (action === 'toggle-debt-in-tracker') {
    const next = !store.isDebtInExpenseTrackerEnabled();
    store.setDebtInExpenseTrackerEnabled(next);
    showToast(next ? 'Debt Manager now included in Expense Tracker' : 'Debt Manager isolated from Expense Tracker');
  }
  else if (action === 'set-debt-filter') {
    store.debtFilter = target.dataset.filter || 'all';
    store.notify();
  }
  else if (action === 'set-debt-view') {
    store.debtViewMode = target.dataset.view || 'people';
    store.notify();
  }
  else if (action === 'set-debt-tx-filter') {
    store.debtTxFilter = target.dataset.filter || 'all';
    store.notify();
  }
  else if (action === 'toggle-debt-tx-sort') {
    store.debtTxSortDesc = store.debtTxSortDesc === false;
    store.notify();
  }
  else if (action === 'open-add-debt') {
    openAddDebtModal(target.dataset.id || null);
  }
  else if (action === 'open-settle-debt') {
    openSettleDebtModal(target.dataset.id);
  }
  else if (action === 'open-debt-history') {
    openDebtHistoryModal(target.dataset.id);
  }
  else if (action === 'open-debt-settings') {
    openDebtSettingsModal();
  }
  else if (action === 'export-debt-json') {
    const payload = {
      format: 'ledgekit-debt-manager',
      version: 1,
      exportedAt: new Date().toISOString(),
      debtManager: store.data.debtManager || []
    };
    triggerFileDownload(`ledgekit-debt-manager-${new Date().toISOString().slice(0, 10)}.json`, JSON.stringify(payload, null, 2), 'application/json');
    showToast('Exported Debt Manager JSON');
  }
  else if (action === 'import-debt-json') {
    triggerImportDebtJson();
  }
  else if (action === 'toggle-income-tracking') {
    const next = !store.isIncomeTrackingEnabled();
    store.setIncomeTrackingEnabled(next);
    showToast(next ? 'Income tracking turned ON' : 'Pure Expense Mode enabled — income hidden & auto-skipped');
  }
  else if (action === 'stmt-toggle-ignore-income') {
    store.importMeta.ignoreIncome = !store.importMeta.ignoreIncome;
    store.notify();
  }
  else if (action === 'stmt-toggle-ignore-expense') {
    store.importMeta.ignoreExpense = !store.importMeta.ignoreExpense;
    store.notify();
  }
  else if (action === 'stmt-select-new') {
    const meta = store.importMeta;
    store.importCandidates = store.importCandidates.map((c) => {
      if (meta.ignoreIncome && c.type === 'INCOME') return c;
      if (meta.ignoreExpense && c.type === 'EXPENSE') return c;
      return c.matchStatus === 'NEW' ? { ...c, selected: true } : c;
    });
    store.notify();
  }
  else if (action === 'stmt-clear-selection') {
    store.importCandidates = store.importCandidates.map((c) => ({ ...c, selected: false }));
    store.notify();
  }
  else if (action === 'stmt-bulk-tag') {
    openBulkTagModal();
  }
  else if (action === 'parse-statement') {
    const txt = document.getElementById('statementPasteBox')?.value || '';
    const { sourceLabel, entries } = parseStatementText(txt, 'Pasted Statement');
    if (!entries.length) {
      showToast('No transactions detected — include ₹ amounts');
      return;
    }
    store.importMeta.sourceLabel = sourceLabel;
    store.importMeta.filter = 'ALL';
    store.importMeta.ignoreIncome = !store.isIncomeTrackingEnabled();
    store.importMeta.ignoreExpense = false;
    store.importMeta.showPasteBox = false;
    store.importCandidates = reconcileStatementEntries(entries, store);
    store.notify();
    showToast(`Parsed ${entries.length} transaction(s) from ${sourceLabel}`);
  }
  else if (action === 'commit-statement') {
    const meta = store.importMeta;
    const toAdd = store.importCandidates.filter((c) =>
      c.selected && !(meta.ignoreIncome && c.type === 'INCOME') && !(meta.ignoreExpense && c.type === 'EXPENSE')
    );
    toAdd.forEach((c) => {
      store.saveTransaction({
        type: c.type,
        title: c.title,
        amountPaise: c.amountPaise,
        walletId: c.walletId,
        categoryId: c.categoryId,
        dateMillis: c.dateMillis,
        note: c.note || (c.referenceId ? `Ref: ${c.referenceId}` : c.rawLine.slice(0, 140)),
        sourceOrderId: c.referenceId ? `stmt:ref:${c.referenceId}` : null,
        isPaid: true
      });
    });
    const addedIds = new Set(toAdd.map((c) => c.id));
    store.importCandidates = store.importCandidates.filter((c) => !addedIds.has(c.id));
    store.notify();
    showToast(`Added ${toAdd.length} transaction(s) to your ledger`);
  }
});


/* ---------------- Debt Manager Modals ---------------- */

const DM_MODAL_PALETTE = [
  '#2F5FE8', '#0B6B4C', '#8A4B08', '#5B3FB8',
  '#0F766E', '#B45309', '#BE185D', '#4338CA'
];

function dmModalInitials(name) {
  const parts = String(name || '').trim().split(/\s+/).filter(Boolean);
  if (!parts.length) return '?';
  const a = parts[0][0] || '';
  const b = parts[1]?.[0] || parts[0][1] || '';
  return (a + b).toUpperCase();
}

function dmModalAvatarColor(person) {
  if (person && person.colorHex && /^#[0-9a-fA-F]{6}$/.test(String(person.colorHex))) {
    return person.colorHex;
  }
  const s = String(person?.name || '');
  let h = 0;
  for (let i = 0; i < s.length; i++) h = (h * 31 + s.charCodeAt(i)) >>> 0;
  return DM_MODAL_PALETTE[h % DM_MODAL_PALETTE.length];
}

function dmModalSvg(name, size = 18) {
  const paths = {
    ur: '<path d="M7 17L17 7M8 7h9v9"/>',
    dl: '<path d="M17 7L7 17M16 17H7V8"/>',
    check: '<path d="M5 12.5l4.5 4.5L19 7"/>',
    plus: '<path d="M12 5v14M5 12h14"/>',
    trash: '<path d="M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3"/>',
    up: '<path d="M12 16V4M7 9l5-5 5 5M5 20h14"/>',
    down: '<path d="M12 4v12M7 11l5 5 5-5M5 20h14"/>',
    warn: '<path d="M12 3l10 18H2z"/><path d="M12 10v5M12 18h.01"/>',
    info: '<circle cx="12" cy="12" r="9"/><path d="M12 11v5M12 8h.01"/>',
    close: '<path d="M18 6L6 18M6 6l12 12"/>',
    cal: '<rect x="3" y="4" width="18" height="18" rx="3"/><path d="M16 2v4M8 2v4M3 10h18"/>',
    clock: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
    contacts: '<rect x="4" y="3" width="16" height="18" rx="3"/><circle cx="12" cy="10" r="3"/><path d="M8 17c1.2-2 6.8-2 8 0"/>'
  };
  const sw = name === 'check' ? '2.4' : '2';
  return `<svg width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="${sw}" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${paths[name] || ''}</svg>`;
}

function openDebtSettingsModal() {
  let importMode = 'merge';

  const renderSettings = () => {
    const include = store.isDebtInExpenseTrackerEnabled();
    const isMerge = importMode === 'merge';
    const includeNote = include
      ? 'On · Entries count toward monthly balance and Home'
      : 'Off · Kept separate from monthly balance and Home';
    const importNote = isMerge
      ? 'Adds records from the file and keeps everything you already have. Duplicates are skipped.'
      : 'Deletes all current debt records and replaces them with the file. This cannot be undone. Export first.';
    const importLabel = isMerge ? 'Import and merge' : 'Replace everything';

    openModal(`
      <div class="dm-sheet">
        <div class="dm-handle"></div>
        <h2 class="dm-sg dm-sheet-title">Debt settings</h2>

        <div style="display:flex;align-items:center;gap:12px;padding:4px 0;">
          <div style="flex:1;min-width:0;">
            <div style="font-size:15px;font-weight:600;color:var(--dm-ink);">Include in Expense Tracker</div>
            <div style="margin-top:2px;font-size:12.5px;line-height:1.4;color:var(--dm-t2);">${includeNote}</div>
          </div>
          <button type="button" id="dmSettingsIncludeBtn" role="switch" aria-checked="${include}" aria-label="Include in Expense Tracker" style="width:64px;height:48px;border:0;background:transparent;display:flex;align-items:center;justify-content:center;cursor:pointer;">
            <span class="dm-sw ${include ? 'on' : ''}"><i></i></span>
          </button>
        </div>

        <div class="dm-divider"></div>

        <div style="display:flex;flex-direction:column;gap:10px;">
          <div class="dm-lab">Backup</div>
          <button type="button" class="dm-btn lg" id="dmSettingsExportBtn" style="justify-content:flex-start;padding:0 18px;">
            ${dmModalSvg('up', 20)}<span>Export all debts</span>
          </button>
        </div>

        <div style="display:flex;flex-direction:column;gap:10px;">
          <div class="dm-lab">Import</div>
          <div class="dm-seg2">
            <button type="button" class="gave ${isMerge ? 'on' : ''}" id="dmModeMergeBtn" aria-pressed="${isMerge}" style="min-height:48px;font-size:14px;">Merge</button>
            <button type="button" class="bor ${!isMerge ? 'on' : ''}" id="dmModeReplaceBtn" aria-pressed="${!isMerge}" style="min-height:48px;font-size:14px;">Replace all</button>
          </div>
          <div class="dm-info-row ${!isMerge ? 'danger' : ''}">
            <span style="margin-top:1px;flex:none;">${dmModalSvg('warn', 18)}</span>
            <span>${importNote}</span>
          </div>
          <button type="button" class="dm-btn lg ${isMerge ? 'pri' : 'danger'}" id="dmSettingsImportBtn">
            ${dmModalSvg('down', 20)}<span>${importLabel}</span>
          </button>
        </div>

        <button type="button" class="dm-btn lg" id="dmSettingsCloseBtn">Close</button>
      </div>
    `);

    document.getElementById('dmSettingsIncludeBtn').onclick = () => {
      const next = !store.isDebtInExpenseTrackerEnabled();
      store.setDebtInExpenseTrackerEnabled(next);
      showToast(next ? 'Debt Manager now included in Expense Tracker' : 'Debt Manager isolated from Expense Tracker');
      renderSettings();
    };
    document.getElementById('dmSettingsExportBtn').onclick = () => {
      const payload = {
        format: 'ledgekit-debt-manager',
        version: 1,
        exportedAt: new Date().toISOString(),
        debtManager: store.data.debtManager || []
      };
      triggerFileDownload(`ledgekit-debt-manager-${new Date().toISOString().slice(0, 10)}.json`, JSON.stringify(payload, null, 2), 'application/json');
      showToast('Exported Debt Manager JSON');
    };
    document.getElementById('dmModeMergeBtn').onclick = () => {
      importMode = 'merge';
      renderSettings();
    };
    document.getElementById('dmModeReplaceBtn').onclick = () => {
      importMode = 'replace';
      renderSettings();
    };
    document.getElementById('dmSettingsImportBtn').onclick = () => {
      triggerImportDebtJson(importMode === 'replace', () => closeModal());
    };
    document.getElementById('dmSettingsCloseBtn').onclick = closeModal;
  };

  renderSettings();
}

function localIsoDate(offsetDays = 0) {
  const d = new Date();
  d.setDate(d.getDate() + offsetDays);
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
}

function nowTimeParts() {
  const now = new Date();
  const h24 = now.getHours();
  return {
    hour12: h24 % 12 === 0 ? 12 : h24 % 12,
    minute: now.getMinutes(),
    ampm: h24 >= 12 ? 'PM' : 'AM'
  };
}

function formatTimeParts12(tp) {
  return `${String(tp.hour12).padStart(2, '0')}:${String(tp.minute).padStart(2, '0')} ${tp.ampm}`;
}

function combineIsoAndTimeToMillis(isoStr, tp) {
  const base = isoStr || localIsoDate(0);
  const [y, m, d] = base.split('-').map(Number);
  let h24 = tp.hour12 % 12;
  if (tp.ampm === 'PM') h24 += 12;
  return new Date(y, m - 1, d, h24, tp.minute, 0, 0).getTime();
}

function formatDebtDateMeta(isoStr) {
  const todayIso = localIsoDate(0);
  const yestIso = localIsoDate(-1);
  const target = isoStr || todayIso;
  const dt = new Date(`${target}T12:00:00`);
  const formatted = Number.isNaN(dt.getTime())
    ? target
    : dt.toLocaleDateString('en-GB', { day: '2-digit', month: 'short', year: 'numeric' });
  if (target === todayIso) return { mode: 'today', full: `Today · ${formatted}`, short: 'Today' };
  if (target === yestIso) return { mode: 'yesterday', full: `Yesterday · ${formatted}`, short: 'Yesterday' };
  return { mode: 'custom', full: formatted, short: formatted };
}

function buildDateTimeFieldHtml(prefix, todayIso, tp) {
  return `
    <div style="display:flex;flex-direction:column;gap:10px;position:relative;">
      <div class="dm-date-head">
        <label class="dm-lab" for="${prefix}DateInput">Date &amp; time</label>
        <span class="dm-date-val" id="${prefix}DateLabel"></span>
      </div>
      <div class="dm-tabs">
        <button type="button" class="dm-tab on" data-${prefix}-date-tab="today" aria-pressed="true">Today</button>
        <button type="button" class="dm-tab" data-${prefix}-date-tab="yesterday" aria-pressed="false">Yesterday</button>
        <button type="button" class="dm-tab" data-${prefix}-date-tab="custom" aria-pressed="false">${dmModalSvg('cal', 15)}<span>Pick date</span></button>
      </div>
      <input type="date" id="${prefix}DateInput" class="dm-field" value="${todayIso}" style="position:absolute;opacity:0;pointer-events:none;height:0;width:100%;bottom:0;left:0;" />
      <div class="dm-time-bar" id="${prefix}TimeBar" role="button" tabindex="0">
        <span class="dm-time-bar-left">${dmModalSvg('clock', 16)}<span>Time</span></span>
        <span class="dm-time-bar-val"><span id="${prefix}TimeVal">${formatTimeParts12(tp)}</span><span class="dm-time-edit-pill" id="${prefix}TimeEditPill">Change</span></span>
      </div>
      <div class="dm-time-drawer" id="${prefix}TimeDrawer">
        <div class="dm-time-spinners">
          <div class="dm-spinner-col">
            <button type="button" class="dm-spin-btn" id="${prefix}HrUp" aria-label="Increase hour">▲</button>
            <span class="dm-sg dm-spin-val" id="${prefix}HrVal">${String(tp.hour12).padStart(2, '0')}</span>
            <button type="button" class="dm-spin-btn" id="${prefix}HrDown" aria-label="Decrease hour">▼</button>
          </div>
          <span class="dm-sg" style="font-size:22px;font-weight:700;color:var(--dm-t2);">:</span>
          <div class="dm-spinner-col">
            <button type="button" class="dm-spin-btn" id="${prefix}MinUp" aria-label="Increase minute">▲</button>
            <span class="dm-sg dm-spin-val" id="${prefix}MinVal">${String(tp.minute).padStart(2, '0')}</span>
            <button type="button" class="dm-spin-btn" id="${prefix}MinDown" aria-label="Decrease minute">▼</button>
          </div>
          <div class="dm-ampm-col">
            <button type="button" class="dm-ampm-btn ${tp.ampm === 'AM' ? 'on' : ''}" id="${prefix}AmBtn">AM</button>
            <button type="button" class="dm-ampm-btn ${tp.ampm === 'PM' ? 'on' : ''}" id="${prefix}PmBtn">PM</button>
          </div>
        </div>
        <div class="dm-chips">
          <button type="button" class="dm-fchip" style="min-height:34px;padding:0 12px;font-size:12.5px;" data-${prefix}-time-preset="now">Now</button>
          <button type="button" class="dm-fchip" style="min-height:34px;padding:0 12px;font-size:12.5px;" data-${prefix}-time-preset="09:00">9:00 AM</button>
          <button type="button" class="dm-fchip" style="min-height:34px;padding:0 12px;font-size:12.5px;" data-${prefix}-time-preset="13:30">1:30 PM</button>
          <button type="button" class="dm-fchip" style="min-height:34px;padding:0 12px;font-size:12.5px;" data-${prefix}-time-preset="19:00">7:00 PM</button>
          <button type="button" class="dm-fchip" style="min-height:34px;padding:0 12px;font-size:12.5px;" data-${prefix}-time-preset="22:00">10:00 PM</button>
        </div>
      </div>
    </div>
  `;
}

function wireDebtDateTime(prefix, tp, onChange) {
  const input = document.getElementById(`${prefix}DateInput`);
  const label = document.getElementById(`${prefix}DateLabel`);
  const tabs = document.querySelectorAll(`[data-${prefix}-date-tab]`);
  const timeBar = document.getElementById(`${prefix}TimeBar`);
  const timeDrawer = document.getElementById(`${prefix}TimeDrawer`);
  const timeVal = document.getElementById(`${prefix}TimeVal`);
  const timeEditPill = document.getElementById(`${prefix}TimeEditPill`);
  const hrVal = document.getElementById(`${prefix}HrVal`);
  const minVal = document.getElementById(`${prefix}MinVal`);
  const amBtn = document.getElementById(`${prefix}AmBtn`);
  const pmBtn = document.getElementById(`${prefix}PmBtn`);

  const sync = () => {
    const meta = formatDebtDateMeta(input.value);
    const tStr = formatTimeParts12(tp);
    if (label) label.textContent = `${meta.full}, ${tStr}`;
    if (timeVal) timeVal.textContent = tStr;
    if (hrVal) hrVal.textContent = String(tp.hour12).padStart(2, '0');
    if (minVal) minVal.textContent = String(tp.minute).padStart(2, '0');
    if (amBtn) amBtn.classList.toggle('on', tp.ampm === 'AM');
    if (pmBtn) pmBtn.classList.toggle('on', tp.ampm === 'PM');
    tabs.forEach((btn) => {
      const active = btn.dataset[`${prefix}DateTab`] === meta.mode;
      btn.classList.toggle('on', active);
      btn.setAttribute('aria-pressed', active ? 'true' : 'false');
    });
    if (onChange) onChange(meta, tStr);
  };

  tabs.forEach((btn) => {
    btn.onclick = () => {
      const mode = btn.dataset[`${prefix}DateTab`];
      if (mode === 'today') {
        input.value = localIsoDate(0);
        sync();
      } else if (mode === 'yesterday') {
        input.value = localIsoDate(-1);
        sync();
      } else if (typeof input.showPicker === 'function') {
        try { input.showPicker(); } catch { input.focus(); input.click(); }
      } else {
        input.style.position = 'static';
        input.style.opacity = '1';
        input.style.pointerEvents = 'auto';
        input.style.height = '44px';
        input.style.marginTop = '8px';
        input.focus();
      }
    };
  });
  input.onchange = sync;

  const toggleTime = () => {
    const open = timeDrawer.classList.toggle('open');
    timeBar.classList.toggle('open', open);
    if (timeEditPill) timeEditPill.textContent = open ? 'Done' : 'Change';
  };
  timeBar.onclick = toggleTime;
  timeBar.onkeydown = (e) => {
    if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); toggleTime(); }
  };

  document.getElementById(`${prefix}HrUp`).onclick = () => { tp.hour12 = tp.hour12 === 12 ? 1 : tp.hour12 + 1; sync(); };
  document.getElementById(`${prefix}HrDown`).onclick = () => { tp.hour12 = tp.hour12 === 1 ? 12 : tp.hour12 - 1; sync(); };
  document.getElementById(`${prefix}MinUp`).onclick = () => { tp.minute = (tp.minute + 5) % 60; sync(); };
  document.getElementById(`${prefix}MinDown`).onclick = () => { tp.minute = (tp.minute + 55) % 60; sync(); };
  amBtn.onclick = () => { tp.ampm = 'AM'; sync(); };
  pmBtn.onclick = () => { tp.ampm = 'PM'; sync(); };

  document.querySelectorAll(`[data-${prefix}-time-preset]`).forEach((btn) => {
    btn.onclick = () => {
      const val = btn.dataset[`${prefix}TimePreset`];
      if (val === 'now') {
        Object.assign(tp, nowTimeParts());
      } else {
        const [h24, m] = val.split(':').map(Number);
        tp.ampm = h24 >= 12 ? 'PM' : 'AM';
        tp.hour12 = h24 % 12 === 0 ? 12 : h24 % 12;
        tp.minute = m;
      }
      sync();
    };
  });

  sync();
}

function openAddDebtModal(preselectedPersonId = null) {
  const existingPeople = store.data.debtManager || [];
  const prePerson = preselectedPersonId ? existingPeople.find((p) => p.id === preselectedPersonId) : null;
  const debtOn = store.isDebtInExpenseTrackerEnabled();
  const wallets = store.data.wallets || [];
  const todayIso = localIsoDate(0);
  const timeParts = nowTimeParts();
  const addNote = debtOn
    ? 'This entry counts toward your monthly balance and Home.'
    : 'Kept separate: this entry will not change your monthly balance or Activity.';
  const recentPeople = existingPeople.slice(0, 10);

  openModal(`
    <form id="addDebtForm" class="dm-sheet dm-sheet-sticky">
      <div class="dm-sheet-head">
        <div class="dm-handle"></div>
        <div class="dm-sheet-head-row">
          <div>
            <h2 class="dm-sg dm-sheet-title" style="font-size:24px;">New record</h2>
            <div class="dm-sheet-sub">${prePerson ? `For ${esc(prePerson.name)}` : 'Add a lend or borrow record'}</div>
          </div>
          <button type="button" class="dm-sheet-close" id="closeDebtModalBtn" aria-label="Close">${dmModalSvg('close', 20)}</button>
        </div>
      </div>

      <div class="dm-sheet-body">
        <div class="dm-seg2">
          <button type="button" class="gave on" data-debt-kind="GAVE" aria-pressed="true">${dmModalSvg('ur', 18)}<span>I gave</span></button>
          <button type="button" class="bor" data-debt-kind="BORROWED" aria-pressed="false">${dmModalSvg('dl', 18)}<span>I borrowed</span></button>
        </div>
        <input type="hidden" id="debtKindInput" value="GAVE" />

        <div style="display:flex;flex-direction:column;gap:10px;">
          <label class="dm-lab" for="debtAmountInput">Amount</label>
          <div class="dm-amt-box">
            <span class="dm-sg dm-amt-prefix">₹</span>
            <input id="debtAmountInput" type="number" inputmode="decimal" step="0.01" min="0.01" required placeholder="0" class="dm-sg dm-amt-input" style="font-size:32px;" />
          </div>
          <div style="display:flex;gap:8px;">
            ${[100, 500, 1000, 2000].map((v) => `<button type="button" class="dm-fchip" style="flex:1;padding:0 4px;" data-quick-amt="${v}">+${v}</button>`).join('')}
          </div>
        </div>

        ${prePerson ? `
          <input type="hidden" id="debtPersonName" value="${esc(prePerson.name)}" />
          <input type="hidden" id="debtPersonPhone" value="${esc(prePerson.phone || '')}" />
        ` : `
          <div style="display:flex;flex-direction:column;gap:10px;">
            <label class="dm-lab" for="debtPersonName">Person</label>
            <div class="dm-person-combo" id="debtPersonCombo">
              <div class="dm-person-input-wrap">
                <input type="text" id="debtPersonName" class="dm-field" required placeholder="Type name or pick contact" autocomplete="off" />
                <button type="button" class="dm-contact-pick-btn" id="debtPickContactBtn" aria-label="Show contacts" title="Contacts dropdown / phone picker">${dmModalSvg('contacts', 20)}</button>
              </div>
              <div class="dm-contact-dropdown" id="debtContactDropdown" role="listbox" aria-label="Contacts">
                <div class="dm-contact-dd-head">
                  <span>Contacts &amp; recent</span>
                  <span id="debtContactCount">0</span>
                </div>
                <div id="debtContactList"></div>
              </div>
            </div>
            ${recentPeople.length ? `
              <div class="dm-chips" id="debtRecentPeopleChips">
                ${recentPeople.map((p) => `<button type="button" class="dm-fchip" style="min-height:38px;padding:0 14px;font-size:13.5px;" data-recent-person="${esc(p.name)}" data-recent-phone="${esc(p.phone || '')}">${esc(p.name)}</button>`).join('')}
              </div>
            ` : ''}
            <button type="button" class="dm-phone-toggle" id="debtPhoneToggleBtn">+ Add phone number</button>
            <div id="debtPhoneWrap" style="display:none;flex-direction:column;gap:6px;">
              <label class="dm-lab" for="debtPersonPhone">Phone (optional)</label>
              <input type="tel" id="debtPersonPhone" class="dm-field" placeholder="+91 98765 43210" />
            </div>
          </div>
        `}

        ${buildDateTimeFieldHtml('debt', todayIso, timeParts)}

        <div style="display:flex;flex-direction:column;gap:8px;">
          <label class="dm-lab" for="debtNoteInput">Note or reason</label>
          <input id="debtNoteInput" class="dm-field" type="text" placeholder="Optional" />
        </div>

        ${debtOn && wallets.length ? `
          <div style="display:flex;flex-direction:column;gap:8px;">
            <label class="dm-lab" for="debtWalletSelect">Wallet (Expense tracker on)</label>
            <select id="debtWalletSelect" class="dm-field">
              <option value="">Debt Manager only</option>
              ${wallets.map((w) => `<option value="${w.id}">${esc(w.name)}</option>`).join('')}
            </select>
          </div>
        ` : ''}

        <div class="dm-info-row">
          <span style="margin-top:1px;flex:none;">${dmModalSvg('info', 18)}</span>
          <span>${addNote}</span>
        </div>
      </div>

      <div class="dm-sheet-foot">
        <div class="dm-summary-line" id="debtSummaryLine"></div>
        <div style="display:flex;gap:12px;">
          <button type="button" class="dm-btn xl" style="flex:1;" id="cancelDebtModalBtn">Cancel</button>
          <button type="submit" class="dm-btn pri xl" style="flex:1.5;" id="saveDebtModalBtn" disabled>Save record</button>
        </div>
      </div>
    </form>
  `);

  const nameInput = document.getElementById('debtPersonName');
  const phoneInput = document.getElementById('debtPersonPhone');
  const amtInput = document.getElementById('debtAmountInput');
  const kindInput = document.getElementById('debtKindInput');
  const dateInput = document.getElementById('debtDateInput');
  const summaryEl = document.getElementById('debtSummaryLine');
  const saveBtn = document.getElementById('saveDebtModalBtn');
  const phoneToggleBtn = document.getElementById('debtPhoneToggleBtn');
  const phoneWrap = document.getElementById('debtPhoneWrap');
  const contactCombo = document.getElementById('debtPersonCombo');
  const contactDropdown = document.getElementById('debtContactDropdown');
  const contactList = document.getElementById('debtContactList');
  const contactCount = document.getElementById('debtContactCount');
  const pickContactBtn = document.getElementById('debtPickContactBtn');

  const syncRecentChips = () => {
    const cur = (nameInput.value || '').trim().toLowerCase();
    document.querySelectorAll('[data-recent-person]').forEach((chip) => {
      chip.classList.toggle('on', chip.dataset.recentPerson.trim().toLowerCase() === cur && cur !== '');
    });
  };

  const updateSummaryAndState = () => {
    const who = (nameInput.value || '').trim();
    const rupees = parseFloat(amtInput.value || '0');
    const validAmt = Number.isFinite(rupees) && rupees > 0;
    const amtText = validAmt ? formatINR(Math.round(rupees * 100)) : '₹0';
    const meta = formatDebtDateMeta(dateInput.value);
    const tStr = formatTimeParts12(timeParts);
    const kind = kindInput.value;
    summaryEl.textContent = kind === 'GAVE'
      ? `You gave ${who || 'someone'} ${amtText} · ${meta.short}, ${tStr}`
      : `You borrowed from ${who || 'someone'} ${amtText} · ${meta.short}, ${tStr}`;
    saveBtn.disabled = !(who.length > 0 && validAmt);
    syncRecentChips();
  };

  const renderContactDropdown = (query = '') => {
    if (!contactList || !contactCount) return;
    const q = query.trim().toLowerCase();
    const matches = existingPeople.filter((p) =>
      !q || p.name.toLowerCase().includes(q) || (p.phone && p.phone.toLowerCase().includes(q))
    );
    contactCount.textContent = String(matches.length);
    if (!matches.length) {
      contactList.innerHTML = `<div style="padding:10px;font-size:12.5px;color:var(--dm-t2);text-align:center;">${q ? `No match — keep typing to add "${esc(query.trim())}"` : 'No saved contacts yet.'}</div>`;
      return;
    }
    contactList.innerHTML = matches.slice(0, 20).map((p) => `
      <button type="button" class="dm-contact-opt" data-dd-name="${esc(p.name)}" data-dd-phone="${esc(p.phone || '')}">
        <div style="display:flex;flex-direction:column;gap:1px;min-width:0;">
          <span class="dm-contact-opt-name">${esc(p.name)}</span>
          ${p.phone ? `<span class="dm-contact-opt-phone">${esc(p.phone)}</span>` : ''}
        </div>
        <span class="dm-contact-src-tag">Saved</span>
      </button>
    `).join('');
    contactList.querySelectorAll('.dm-contact-opt').forEach((btn) => {
      btn.onclick = () => {
        nameInput.value = btn.dataset.ddName;
        phoneInput.value = btn.dataset.ddPhone || '';
        if (btn.dataset.ddPhone && phoneToggleBtn && phoneWrap) {
          phoneToggleBtn.style.display = 'none';
          phoneWrap.style.display = 'flex';
        }
        contactDropdown.classList.remove('open');
        updateSummaryAndState();
      };
    });
  };

  document.getElementById('closeDebtModalBtn').onclick = closeModal;
  document.getElementById('cancelDebtModalBtn').onclick = closeModal;

  if (contactDropdown && contactCombo) {
    nameInput.onfocus = () => {
      if (existingPeople.length) {
        renderContactDropdown(nameInput.value);
        contactDropdown.classList.add('open');
      }
    };
    if (pickContactBtn) {
      pickContactBtn.onclick = async () => {
        if ('contacts' in navigator && typeof navigator.contacts?.select === 'function') {
          try {
            const picked = await navigator.contacts.select(['name', 'tel'], { multiple: false });
            if (picked && picked.length) {
              const cName = (picked[0].name && picked[0].name[0]) || '';
              const cTel = (picked[0].tel && picked[0].tel[0]) || '';
              if (cName) nameInput.value = cName;
              if (cTel) {
                phoneInput.value = cTel;
                if (phoneToggleBtn && phoneWrap) {
                  phoneToggleBtn.style.display = 'none';
                  phoneWrap.style.display = 'flex';
                }
              }
              contactDropdown.classList.remove('open');
              updateSummaryAndState();
              return;
            }
          } catch { /* fall back to inline dropdown */ }
        }
        const willOpen = !contactDropdown.classList.contains('open');
        if (willOpen) {
          renderContactDropdown(nameInput.value);
          contactDropdown.classList.add('open');
          nameInput.focus();
        } else {
          contactDropdown.classList.remove('open');
        }
      };
    }
    const closeOutside = (e) => {
      if (!document.body.contains(contactCombo)) {
        document.removeEventListener('click', closeOutside);
        return;
      }
      if (!contactCombo.contains(e.target)) {
        contactDropdown.classList.remove('open');
      }
    };
    document.addEventListener('click', closeOutside);
  }

  if (phoneToggleBtn && phoneWrap) {
    phoneToggleBtn.onclick = () => {
      phoneToggleBtn.style.display = 'none';
      phoneWrap.style.display = 'flex';
      phoneInput.focus();
    };
  }

  document.querySelectorAll('[data-recent-person]').forEach((chip) => {
    chip.onclick = () => {
      nameInput.value = chip.dataset.recentPerson;
      const pPhone = chip.dataset.recentPhone || '';
      phoneInput.value = pPhone;
      if (pPhone && phoneToggleBtn && phoneWrap) {
        phoneToggleBtn.style.display = 'none';
        phoneWrap.style.display = 'flex';
      }
      if (contactDropdown) contactDropdown.classList.remove('open');
      updateSummaryAndState();
    };
  });

  document.querySelectorAll('[data-debt-kind]').forEach((btn) => {
    btn.onclick = () => {
      document.querySelectorAll('[data-debt-kind]').forEach((b) => {
        b.classList.remove('on');
        b.setAttribute('aria-pressed', 'false');
      });
      btn.classList.add('on');
      btn.setAttribute('aria-pressed', 'true');
      kindInput.value = btn.dataset.debtKind;
      updateSummaryAndState();
    };
  });

  document.querySelectorAll('[data-quick-amt]').forEach((btn) => {
    btn.onclick = () => {
      const cur = parseFloat(amtInput.value || '0') || 0;
      const next = cur + Number(btn.dataset.quickAmt);
      amtInput.value = Number.isInteger(next) ? String(next) : next.toFixed(2);
      updateSummaryAndState();
    };
  });

  nameInput.oninput = () => {
    if (contactDropdown && existingPeople.length) {
      renderContactDropdown(nameInput.value);
      contactDropdown.classList.add('open');
    }
    updateSummaryAndState();
  };
  amtInput.oninput = updateSummaryAndState;
  wireDebtDateTime('debt', timeParts, updateSummaryAndState);

  document.getElementById('addDebtForm').onsubmit = (e) => {
    e.preventDefault();
    const name = nameInput.value.trim();
    const phone = phoneInput.value.trim();
    const kind = kindInput.value;
    const rupees = parseFloat(amtInput.value);
    const dateVal = dateInput.value;
    const note = document.getElementById('debtNoteInput').value.trim();
    const walletSel = document.getElementById('debtWalletSelect');
    const walletId = walletSel && walletSel.value ? Number(walletSel.value) : null;
    if (!name || !Number.isFinite(rupees) || rupees <= 0) {
      showToast('Enter a valid name and amount');
      return;
    }
    const dateMillis = combineIsoAndTimeToMillis(dateVal, timeParts);
    store.addDebtRecord({
      personId: prePerson && prePerson.name.toLowerCase() === name.toLowerCase() ? prePerson.id : null,
      name,
      phone,
      kind,
      amountPaise: Math.round(rupees * 100),
      note,
      dateMillis,
      walletId
    });
    closeModal();
    showToast(`Saved ${kind === 'GAVE' ? 'I gave' : 'I borrowed'} ${formatINR(Math.round(rupees * 100))} for ${name}`);
  };
}

function openSettleDebtModal(personId) {
  const person = (store.data.debtManager || []).find((p) => p.id === personId);
  if (!person) return;
  const stats = store.getDebtPersonStats(person);
  if (stats.remaining <= 0) {
    showToast(`${person.name} is already settled`);
    return;
  }
  const remRupees = (stats.remaining / 100).toFixed(2).replace(/\.00$/, '');
  const todayIso = localIsoDate(0);
  const timeParts = nowTimeParts();
  const sumCls = stats.net > 0 ? 'pos' : 'neg';

  openModal(`
    <form id="settleDebtForm" class="dm-sheet">
      <div class="dm-handle"></div>
      <div>
        <h2 class="dm-sg dm-sheet-title">Settle · ${esc(person.name)}</h2>
        <div class="dm-sheet-sub">${stats.net > 0 ? 'Record payment received' : 'Record payment you made'}</div>
      </div>

      <div class="dm-detail-summary ${sumCls}">
        <div class="dm-detail-kicker">${stats.net > 0 ? 'Remaining to receive' : 'Remaining to pay'}</div>
        <div class="dm-sg dm-detail-big">${formatINR(stats.remaining)}</div>
      </div>

      <div style="display:flex;gap:8px;flex-wrap:wrap;">
        <button type="button" class="dm-fchip on" style="flex:1;" data-settle-pct="100">Full</button>
        <button type="button" class="dm-fchip" style="flex:1;" data-settle-pct="75">75%</button>
        <button type="button" class="dm-fchip" style="flex:1;" data-settle-pct="50">50%</button>
        <button type="button" class="dm-fchip" style="flex:1;" data-settle-pct="25">25%</button>
      </div>

      <div style="display:flex;flex-direction:column;gap:8px;">
        <label class="dm-lab" for="settleAmountInput">Settlement amount</label>
        <div class="dm-amt-box">
          <span class="dm-sg dm-amt-prefix">₹</span>
          <input type="number" id="settleAmountInput" class="dm-sg dm-amt-input" step="0.01" min="0.01" max="${(stats.remaining / 100).toFixed(2)}" required value="${remRupees}" />
        </div>
        <div id="settleRemainingHint" style="font-size:12.5px;color:var(--dm-t2);">Remaining after settlement: ₹0 (Fully settled)</div>
      </div>

      ${buildDateTimeFieldHtml('settle', todayIso, timeParts)}

      <div style="display:flex;flex-direction:column;gap:6px;">
        <label class="dm-lab" for="settleNoteInput">Note</label>
        <input type="text" id="settleNoteInput" class="dm-field" placeholder="UPI, Cash…" />
      </div>

      <div style="display:flex;gap:12px;">
        <button type="button" class="dm-btn xl" style="flex:1;" id="cancelSettleModalBtn">Cancel</button>
        <button type="submit" class="dm-btn pri xl" style="flex:1.5;">Record settlement</button>
      </div>
    </form>
  `);

  document.getElementById('cancelSettleModalBtn').onclick = closeModal;
  wireDebtDateTime('settle', timeParts);
  const amtInput = document.getElementById('settleAmountInput');
  const hint = document.getElementById('settleRemainingHint');
  const updateHint = () => {
    const enteredPaise = Math.round((parseFloat(amtInput.value || '0') || 0) * 100);
    const left = Math.max(0, stats.remaining - enteredPaise);
    hint.textContent = left === 0
      ? 'Remaining after settlement: ₹0 (Fully settled)'
      : `Remaining after settlement: ${formatINR(left)} (Partial settlement)`;
  };
  amtInput.oninput = updateHint;
  document.querySelectorAll('[data-settle-pct]').forEach((btn) => {
    btn.onclick = () => {
      document.querySelectorAll('[data-settle-pct]').forEach((b) => b.classList.remove('on'));
      btn.classList.add('on');
      const pct = Number(btn.dataset.settlePct);
      const val = ((stats.remaining * pct) / 10000).toFixed(2).replace(/\.00$/, '');
      amtInput.value = val;
      updateHint();
    };
  });
  document.getElementById('settleDebtForm').onsubmit = (e) => {
    e.preventDefault();
    const rupees = parseFloat(amtInput.value);
    const dateVal = document.getElementById('settleDateInput').value;
    const note = document.getElementById('settleNoteInput').value.trim();
    if (!Number.isFinite(rupees) || rupees <= 0) {
      showToast('Enter a valid settlement amount');
      return;
    }
    const dateMillis = combineIsoAndTimeToMillis(dateVal, timeParts);
    store.settleDebtPerson(person.id, Math.round(rupees * 100), note, dateMillis);
    closeModal();
    showToast(`Recorded settlement of ${formatINR(Math.round(rupees * 100))} for ${person.name}`);
  };
}

function openDebtHistoryModal(personId) {
  const person = (store.data.debtManager || []).find((p) => p.id === personId);
  if (!person) return;
  const stats = store.getDebtPersonStats(person);
  const kindLabel = {
    GAVE: 'You gave',
    BORROWED: 'You borrowed',
    SETTLE_RECEIVED: 'Received',
    SETTLE_PAID: 'Paid back'
  };
  const sorted = [...(person.entries || [])].sort((a, b) => (b.dateMillis || 0) - (a.dateMillis || 0));
  const isSettled = stats.net === 0;
  const isOweMe = stats.net > 0;
  const sumCls = isSettled ? 'zero' : (isOweMe ? 'pos' : 'neg');
  const sumKicker = isSettled ? 'All settled' : (isOweMe ? 'Remaining to receive' : 'Remaining to pay');
  const recLbl = sorted.length === 1 ? '1 record' : `${sorted.length} records`;
  const subText = `${person.phone ? esc(person.phone) : 'Manual entry'} · ${recLbl}`;
  const col = dmModalAvatarColor(person);
  const ini = dmModalInitials(person.name);

  openModal(`
    <div class="dm-sheet">
      <div class="dm-handle"></div>
      <div style="display:flex;align-items:center;gap:12px;">
        <div class="dm-sg dm-avatar" style="background:${col}">${esc(ini)}</div>
        <div style="min-width:0;flex:1;">
          <h2 class="dm-sg dm-sheet-title">${esc(person.name)}</h2>
          <div class="dm-sheet-sub">${subText}</div>
        </div>
      </div>

      <div class="dm-detail-summary ${sumCls}">
        <div class="dm-detail-kicker">${sumKicker}</div>
        <div class="dm-sg dm-detail-big">${isSettled ? '₹0' : formatINR(stats.remaining)}</div>
        <div class="dm-detail-track">
          <div class="dm-detail-fill" style="width:${stats.pct}%"></div>
        </div>
        <div style="margin-top:6px;font-size:12.5px;color:var(--dm-t2);">Settled ${formatINR(stats.settled)} of ${formatINR(stats.principal)}</div>
      </div>

      <div style="display:flex;gap:10px;">
        ${!isSettled ? `<button type="button" class="dm-btn pri lg" style="flex:1;" id="dmDetailSettleBtn">${dmModalSvg('check', 18)}<span>Settle</span></button>` : ''}
        <button type="button" class="dm-btn lg" style="flex:1;" id="dmDetailAddBtn">${dmModalSvg('plus', 18)}<span>Add entry</span></button>
      </div>

      <div style="display:flex;flex-direction:column;gap:8px;">
        <div class="dm-lab">Entries</div>
        <div class="dm-entry-list">
          ${sorted.length ? sorted.map((e) => {
            const isPos = e.kind === 'GAVE' || e.kind === 'SETTLE_RECEIVED';
            return `
              <div class="dm-entry-row">
                <div style="flex:1;min-width:0;">
                  <div class="dm-entry-kind ${isPos ? 'pos' : 'neg'}">${kindLabel[e.kind] || e.kind}</div>
                  <div class="dm-entry-when">${formatDateShort(e.dateMillis)}${e.note ? ` · ${esc(e.note)}` : ''}</div>
                </div>
                <div class="dm-sg dm-entry-amt">${formatINR(e.amountPaise)}</div>
                <button type="button" class="dm-iconbtn" style="color:var(--dm-t2);" data-del-debt-entry="${esc(e.id)}" aria-label="Delete entry" title="Delete entry">
                  ${dmModalSvg('trash', 20)}
                </button>
              </div>
            `;
          }).join('') : '<div style="font-size:13.5px;color:var(--dm-t2);padding:8px 0;">No entries yet.</div>'}
        </div>
      </div>

      <button type="button" class="dm-btn lg" id="closeDebtHistBtn">Close</button>
    </div>
  `);

  document.getElementById('closeDebtHistBtn').onclick = closeModal;
  const settleBtn = document.getElementById('dmDetailSettleBtn');
  if (settleBtn) {
    settleBtn.onclick = () => openSettleDebtModal(person.id);
  }
  document.getElementById('dmDetailAddBtn').onclick = () => openAddDebtModal(person.id);
  document.querySelectorAll('[data-del-debt-entry]').forEach((btn) => {
    btn.onclick = () => {
      store.deleteDebtEntry(person.id, btn.dataset.delDebtEntry);
      const stillExists = (store.data.debtManager || []).some((p) => p.id === person.id);
      if (stillExists) openDebtHistoryModal(person.id);
      else closeModal();
      showToast('Deleted debt entry');
    };
  });
}

function triggerImportDebtJson(replaceExisting = false, onDone = null) {
  const input = document.createElement('input');
  input.type = 'file';
  input.accept = '.json,application/json';
  input.onchange = async () => {
    const file = input.files?.[0];
    if (!file) return;
    try {
      const text = await file.text();
      const parsed = JSON.parse(text);
      const res = store.importDebtPeople(parsed, replaceExisting);
      if (!res.peopleCount) {
        showToast('No debt records found in JSON file');
        return;
      }
      if (typeof onDone === 'function') onDone();
      showToast(`${replaceExisting ? 'Replaced with' : 'Imported'} ${res.peopleCount} people (${res.entryCount} entries)`);
    } catch (err) {
      showToast(`Import failed: ${err.message || 'Invalid JSON'}`);
    }
  };
  input.click();
}

/* ---------------- Bootstrap ---------------- */
document.addEventListener('input', (e) => {
  if (e.target && e.target.id === 'debtSearchInput') {
    store.debtSearch = e.target.value;
    store.notify();
    const el = document.getElementById('debtSearchInput');
    if (el) {
      el.focus();
      el.setSelectionRange(el.value.length, el.value.length);
    }
  }
});


document.documentElement.setAttribute('data-theme', store.getTheme());

document.getElementById('themeToggleBtn').onclick = () => store.toggleTheme();
document.getElementById('sidebarAddTxBtn').onclick = () => openTransactionModal();
document.getElementById('mobileAddTxBtn').onclick = () => openTransactionModal();
document.getElementById('openSearchBtn').onclick = () => openSearchModal();
document.getElementById('sidebarDriveBtn').onclick = () => openDriveModal();
document.getElementById('topbarSyncBtn').onclick = () => (store.drive.connected && store.drive.dirty ? pushToDrive() : openDriveModal());
document.getElementById('globalWalletSelect').onchange = (e) => {
  store.selectedWalletId = e.target.value;
  store.notify();
};
document.getElementById('openDrawerBtn').onclick = () => {
  document.getElementById('sidebar').classList.add('open');
  document.getElementById('drawerBackdrop').classList.add('open');
};
document.getElementById('closeDrawerBtn').onclick = closeDrawer;
document.getElementById('drawerBackdrop').onclick = closeDrawer;

document.addEventListener('keydown', (e) => {
  if (e.key === '/' && !['INPUT', 'TEXTAREA', 'SELECT'].includes(document.activeElement?.tagName)) {
    e.preventDefault();
    openSearchModal();
  } else if (e.key === 'Escape') {
    closeModal();
    closeDrawer();
  }
});

const savedSession = loadDriveSession();
const lastMeta = loadLastSyncMeta();
if (lastMeta) {
  store.drive.lastEmail = lastMeta.email || '';
  if (lastMeta.name && !store.drive.name) store.drive.name = lastMeta.name;
  if (lastMeta.lastSyncMillis) store.drive.lastSyncMillis = lastMeta.lastSyncMillis;
}
if (savedSession) {
  store.drive.connected = true;
  store.drive.accessToken = savedSession.accessToken;
  store.drive.email = savedSession.email || '';
  store.drive.name = savedSession.name || '';
  store.drive.lastEmail = savedSession.email || store.drive.lastEmail || '';
}

hydrateStaticIcons();
store.subscribe(render);
render();

// URL hash routing so browser Back/Forward navigates inside LedgeKit instead of leaving /app/
function syncRouteFromHash() {
  const raw = (window.location.hash || '').replace(/^#\/?/, '').trim();
  if (raw && Object.prototype.hasOwnProperty.call(ROUTE_TITLES, raw) && store.route !== raw) {
    store.setRoute(raw, false);
  }
}
window.addEventListener('hashchange', syncRouteFromHash);
if (window.location.hash) {
  syncRouteFromHash();
} else {
  try { history.replaceState(null, '', `#${store.route || 'home'}`); } catch {}
}
