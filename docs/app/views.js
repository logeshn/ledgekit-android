import {
  store,
  formatINR,
  formatDateShort,
  formatDateTime,
  localDayKey,
  extractTags
} from './state.js';
import { getSavedOAuthClientId } from './crypto-drive.js';
import { icon, categoryBadge, categoryInlineIcon, googleDriveLogo, googleGLogo, platformLogoBadge } from './icons.js';

export function esc(str) {
  return String(str ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

function getMonthRange(offsetMonths = 0) {
  const now = new Date();
  const start = new Date(now.getFullYear(), now.getMonth() + offsetMonths, 1).getTime();
  const end = new Date(now.getFullYear(), now.getMonth() + offsetMonths + 1, 1).getTime();
  return { start, end };
}

function renderTxRow(tx, walletMap, catMap) {
  const w = walletMap.get(tx.walletId);
  const c = catMap.get(tx.categoryId);
  const parent = c?.parentCategoryId ? catMap.get(c.parentCategoryId) : null;
  const sym = w?.currencySymbol || '₹';
  const cls = tx.type === 'INCOME' ? 'inc' : tx.type === 'TRANSFER' ? 'trn' : 'exp';
  const prefix = tx.type === 'INCOME' ? '+' : tx.type === 'TRANSFER' ? '⇄ ' : '-';
  const tags = extractTags(tx.note).map((t) => `#${t}`).join(' ');
  return `
    <div class="tx-row" data-edit-tx="${tx.id}">
      ${categoryBadge(c, parent, 40)}
      <div class="tx-body">
        <div class="tx-title">${esc(tx.title)}</div>
        <div class="tx-meta">${esc(store.getCategoryDisplay(tx.categoryId))} • ${esc(w?.name || 'Account')} • ${esc(formatDateTime(tx.dateMillis))}${tags ? ' • ' + esc(tags) : ''}</div>
      </div>
      <div class="tx-amount-pill ${cls}">${prefix}${formatINR(tx.amountPaise, sym)}</div>
    </div>
  `;
}

function renderGroupedTransactions(txs, walletMap, catMap, limit = 60, groupByDay = true) {
  if (!txs.length) {
    return `<div class="empty-state"><h3>No transactions in this view</h3><p>Add an entry or connect your Google Drive vault to load your ledger.</p></div>`;
  }
  const sliced = txs.slice(0, limit);
  if (!groupByDay) {
    return `<div class="day-group">${sliced.map((t) => renderTxRow(t, walletMap, catMap)).join('')}</div>`;
  }
  const groups = new Map();
  for (const tx of sliced) {
    const key = localDayKey(tx.dateMillis);
    if (!groups.has(key)) groups.set(key, []);
    groups.get(key).push(tx);
  }
  let html = '';
  for (const [, list] of groups.entries()) {
    const dayLabel = new Date(list[0].dateMillis).toLocaleDateString('en-IN', {
      weekday: 'long', day: 'numeric', month: 'long', year: 'numeric'
    });
    const dayNet = list.reduce(
      (sum, t) => sum + (t.type === 'INCOME' ? t.amountPaise : t.type === 'EXPENSE' ? -t.amountPaise : 0),
      0
    );
    html += `
      <div class="day-group">
        <div class="day-header">
          <span>${esc(dayLabel)}</span>
          <span class="num">${formatINR(dayNet, '₹', true)}</span>
        </div>
        ${list.map((t) => renderTxRow(t, walletMap, catMap)).join('')}
      </div>
    `;
  }
  return html;
}

/* =========================== 1. HOME VIEW =========================== */
export function renderHomeView() {
  const wallets = store.data.wallets;
  const walletMap = store.getWalletMap();
  const catMap = store.getCategoryMap();
  const allTxs = store.getFilteredTransactions();

  if (wallets.length === 0 && allTxs.length === 0) {
    return `
      <div class="card empty-vault-hero">
        <div class="empty-vault-lockup">
          <img src="./logo.png" alt="LedgeKit" class="empty-vault-logo" />
          <span class="empty-vault-link" aria-hidden="true">${icon('sync', 16)}</span>
          <span class="empty-vault-drive">${googleDriveLogo(28)}</span>
        </div>
        <h2 style="margin:0 0 8px; font-size:24px; letter-spacing:-0.025em;">Your private LedgeKit vault, right in the browser</h2>
        <p style="margin:0 auto 22px; max-width:560px; color:var(--text-secondary); font-size:14px;">
          Zero servers and zero client data stored by us. Connect your Google Account to sync
          <code>ledgekit-backup.json</code> directly from your private <code>appDataFolder</code>,
          import a local backup, or start recording transactions immediately.
        </p>
        <div style="display:flex; gap:10px; justify-content:center; flex-wrap:wrap;">
          <button class="btn btn-primary" data-action="open-drive-modal">
            <span class="g-btn-ic">${googleGLogo(15)}</span> Connect Google Drive
          </button>
          <button class="btn btn-tonal" data-action="open-local-import">${icon('upload', 16)} Import local .json backup</button>
          <button class="btn btn-outline" data-action="open-add-tx">${icon('plus', 16)} Add first transaction</button>
        </div>
      </div>
    `;
  }

  const incOn = store.isIncomeTrackingEnabled();
  const totalBal = incOn ? store.getTotalBalancePaise() : store.getWalletSpentPaise('all');
  const { start: monthStart, end: monthEnd } = getMonthRange(0);
  const now = Date.now();
  const { lent, borrowed } = store.getLentBorrowedTotals();

  const monthlyBudget = store.data.budgets.find((b) => b.categoryId == null) || store.data.budgets[0];
  const monthExpenses = allTxs
    .filter((t) => {
      if (t.type !== 'EXPENSE' || t.dateMillis < monthStart || t.dateMillis >= monthEnd || t.dateMillis > now) return false;
      if (monthlyBudget && monthlyBudget.categoryId != null) {
        const c = catMap.get(t.categoryId);
        return t.categoryId === monthlyBudget.categoryId || c?.parentCategoryId === monthlyBudget.categoryId;
      }
      return true;
    })
    .reduce((s, t) => s + t.amountPaise, 0);
  const limitPaise = monthlyBudget ? monthlyBudget.limitAmountPaise : 3000000;
  const leftPaise = Math.max(0, limitPaise - monthExpenses);
  const pct = limitPaise > 0 ? Math.min(100, Math.round((monthExpenses / limitPaise) * 100)) : 0;
  const daysInMonth = new Date(new Date().getFullYear(), new Date().getMonth() + 1, 0).getDate();
  const daysLeft = Math.max(1, daysInMonth - new Date().getDate() + 1);
  const dailySafe = Math.round(leftPaise / daysLeft);
  const ringOffset = Math.round(188.5 - (188.5 * pct) / 100);
  const budgetStatusClass = pct >= 100 ? 'pill-error' : pct >= 80 ? 'pill-warning' : 'pill-success';
  const budgetStatusText = pct >= 100 ? 'Over budget' : pct >= 80 ? 'Watch pace' : 'On track';

  const upcoming = allTxs.filter((t) => t.dateMillis > now).sort((a, b) => a.dateMillis - b.dateMillis);
  const recentPool = allTxs.filter((t) => t.dateMillis <= now);

  const parentCats = store.data.categories.filter((c) => !c.parentCategoryId && !c.isIncome);
  const tagCounts = new Map();
  recentPool.forEach((t) => extractTags(t.note).forEach((tg) => tagCounts.set(tg, (tagCounts.get(tg) || 0) + 1)));
  const topTags = [...tagCounts.entries()].sort((a, b) => b[1] - a[1]).slice(0, 8);

  let feed = recentPool.filter((t) => {
    if (store.homeCategoryId !== 'all') {
      const c = catMap.get(t.categoryId);
      const target = Number(store.homeCategoryId);
      if (t.categoryId !== target && c?.parentCategoryId !== target) return false;
    }
    if (store.homeTag !== 'all' && !extractTags(t.note).includes(store.homeTag)) return false;
    return true;
  });

  if (store.homeSort === 'oldest') feed = [...feed].sort((a, b) => a.dateMillis - b.dateMillis);
  else if (store.homeSort === 'high') feed = [...feed].sort((a, b) => b.amountPaise - a.amountPaise);
  else if (store.homeSort === 'low') feed = [...feed].sort((a, b) => a.amountPaise - b.amountPaise);

  const walletCards = `
    <button class="wallet-card ${store.selectedWalletId === 'all' ? 'selected' : ''}" data-select-wallet="all">
      <div class="wallet-card-top">
        <span class="wallet-name">All Wallets</span>
        <span class="wallet-dot" style="background:var(--primary)"></span>
      </div>
      <div class="wallet-balance ${!incOn ? '' : (totalBal < 0 ? 'neg' : 'pos')}">${incOn ? formatINR(totalBal) : formatINR(totalBal)}</div>
      <div class="wallet-count">${incOn ? store.data.transactions.length + (store.data.transactions.length === 1 ? ' entry' : ' entries') : 'Total spent (expense-only)'}</div>
    </button>
    ${wallets.map((w) => {
      const bal = incOn ? store.getWalletBalancePaise(w.id) : store.getWalletSpentPaise(w.id);
      const cnt = store.data.transactions.filter((t) => (incOn || t.type !== 'INCOME') && (t.walletId === w.id || t.toWalletId === w.id)).length;
      return `
        <button class="wallet-card ${String(store.selectedWalletId) === String(w.id) ? 'selected' : ''}" data-select-wallet="${w.id}">
          <div class="wallet-card-top">
            <span class="wallet-name">${esc(w.name)}</span>
            <span class="wallet-dot" style="background:var(--border-strong)"></span>
          </div>
          <div class="wallet-balance ${bal < 0 ? 'neg' : 'pos'}">${formatINR(bal, w.currencySymbol)}</div>
          <div class="wallet-count">${cnt} ${cnt === 1 ? 'entry' : 'entries'}</div>
        </button>
      `;
    }).join('')}
  `;

  return `
    <!-- Quick Utility Actions -->
    <div class="chip-row">
      <button class="chip" data-action="open-accounts-modal">${icon('wallet', 14)} Manage Accounts</button>
      <button class="chip" data-action="open-categories-modal">${icon('folder', 14)} Categories</button>
      <button class="chip" data-goto="sync">${icon('upload', 14)} Import Statement</button>
      <button class="chip" data-action="open-add-tx">${icon('plus', 14)} New Transaction</button>
    </div>

    <!-- Wallet Strip -->
    <div class="wallet-strip">${walletCards}</div>

    <!-- Desktop 2-Column Bento: Monthly Budget Hero + Lent/Borrowed & Net Balance Sparkline -->
    <div class="bento-home">
      <div class="card card-interactive" data-action="open-month-insights">
        <div class="card-header" style="margin-bottom:8px;">
          <div>
            <h2 class="card-title">${esc(monthlyBudget?.name || 'Monthly budget')}</h2>
            <div class="card-sub">Click to open this month's Insights</div>
          </div>
          <span class="pill ${budgetStatusClass}">${budgetStatusText}</span>
        </div>
        <div class="budget-hero">
          <div>
            <div class="budget-amount num">${formatINR(monthExpenses)}</div>
            <div class="budget-meta">of ${formatINR(limitPaise)} • Left ${formatINR(leftPaise)}</div>
            <div class="budget-segments">
              ${[0, 1, 2, 3, 4].map((i) => {
                const segPct = Math.max(0, Math.min(100, (pct - i * 20) * 5));
                const fillCls = pct >= 100 ? 'over' : pct >= 80 ? 'warn' : '';
                return `<div class="budget-seg"><div class="budget-seg-fill ${fillCls}" style="width:${segPct}%"></div></div>`;
              }).join('')}
            </div>
            <div class="budget-allowance-bar">
              <div>
                <div style="font-size:12px; color:var(--text-tertiary);">Daily allowance • ${daysLeft} days left</div>
                <div style="font-size:14.5px; font-weight:800;" class="num">${formatINR(dailySafe)}/day safe spend</div>
              </div>
              <button class="btn btn-primary btn-sm" data-goto="activity" onclick="event.stopPropagation()">Activity</button>
            </div>
          </div>
          <div class="ring-wrap" aria-label="${pct}% of budget spent">
            <svg width="78" height="78" viewBox="0 0 72 72">
              <circle cx="36" cy="36" r="30" fill="none" stroke="var(--surface-subtle)" stroke-width="6"></circle>
              <circle cx="36" cy="36" r="30" fill="none" stroke="${pct >= 100 ? 'var(--error)' : 'var(--primary)'}" stroke-width="6" stroke-linecap="round"
                stroke-dasharray="188.5" stroke-dashoffset="${ringOffset}" transform="rotate(-90 36 36)"></circle>
            </svg>
            <span class="ring-label">${pct}%</span>
          </div>
        </div>
      </div>

      <div class="bento-right">
        <div class="lent-grid">
          <div class="lent-card card-interactive" data-goto="networth">
            <div class="lent-top">
              <span>Lent</span>
              <span class="pill pill-success">To receive</span>
            </div>
            <div class="lent-val" style="color:var(--success)">${formatINR(lent)}</div>
          </div>
          <div class="lent-card card-interactive" data-goto="networth">
            <div class="lent-top">
              <span>Borrowed</span>
              <span class="pill pill-error">To pay</span>
            </div>
            <div class="lent-val" style="color:var(--error)">${formatINR(borrowed)}</div>
          </div>
        </div>

        <div class="card card-interactive" style="padding:14px 16px; flex:1;" data-goto="insights">
          <div style="display:flex; justify-content:space-between; align-items:baseline; gap:8px;">
            <span style="font-size:13.5px; font-weight:700; color:var(--text-secondary);">Net balance</span>
            <strong class="num" style="font-size:16px;">${formatINR(totalBal)}</strong>
          </div>
          <div class="sparkline-box"><canvas id="homeNetSparkline"></canvas></div>
        </div>
      </div>
    </div>

    ${upcoming.length ? `
      <div class="card">
        <div class="card-header">
          <h3 class="card-title">Upcoming (${upcoming.length})</h3>
          <span class="pill pill-error num">-${formatINR(upcoming.reduce((s, t) => s + t.amountPaise, 0))}</span>
        </div>
        <div style="display:flex; flex-direction:column; gap:8px;">
          ${upcoming.slice(0, 5).map((t) => renderTxRow(t, walletMap, catMap)).join('')}
        </div>
      </div>
    ` : ''}

    <!-- Recent Activity Filters + Sort + Feed -->
    <div>
      <div class="card-header" style="margin-bottom:10px; flex-wrap:wrap;">
        <h2 class="card-title" style="font-size:17px;">Recent activity</h2>
        <div style="display:flex; gap:8px; align-items:center;">
          <select class="wallet-select" id="homeSortSelect" aria-label="Sort transactions">
            <option value="newest" ${store.homeSort === 'newest' ? 'selected' : ''}>Date: Newest ↓</option>
            <option value="oldest" ${store.homeSort === 'oldest' ? 'selected' : ''}>Date: Oldest ↑</option>
            <option value="high" ${store.homeSort === 'high' ? 'selected' : ''}>Amount: High → Low</option>
            <option value="low" ${store.homeSort === 'low' ? 'selected' : ''}>Amount: Low → High</option>
          </select>
          <button class="btn btn-tonal btn-sm" data-goto="insights">${icon('insights', 14)} Insights</button>
        </div>
      </div>
      <div class="chip-row" style="margin-bottom:8px;">
        <button class="chip ${store.homeCategoryId === 'all' ? 'primary-active' : ''}" data-home-cat="all">All</button>
        ${parentCats.map((c) => `
          <button class="chip ${String(store.homeCategoryId) === String(c.id) ? 'primary-active' : ''}" data-home-cat="${c.id}">
            ${categoryInlineIcon(c, null, 14)} ${esc(c.name)}
          </button>
        `).join('')}
      </div>
      ${topTags.length ? `
        <div class="chip-row" style="margin-bottom:12px;">
          <button class="chip ${store.homeTag === 'all' ? 'active' : ''}" data-home-tag="all">All Tags</button>
          ${topTags.map(([tg, cnt]) => `
            <button class="chip ${store.homeTag === tg ? 'active' : ''}" data-home-tag="${esc(tg)}">#${esc(tg)} (${cnt})</button>
          `).join('')}
        </div>
      ` : ''}
      ${renderGroupedTransactions(feed, walletMap, catMap, 45, store.homeSort === 'newest' || store.homeSort === 'oldest')}
    </div>
  `;
}

/* =========================== 2. ACTIVITY VIEW =========================== */
export function renderActivityView() {
  const walletMap = store.getWalletMap();
  const catMap = store.getCategoryMap();
  const baseTxs = store.getFilteredTransactions();

  const today = new Date();
  const weekDays = [];
  const activeDaySet = new Set(baseTxs.map((t) => localDayKey(t.dateMillis)));
  for (let i = 6; i >= 0; i--) {
    const d = new Date(today.getFullYear(), today.getMonth(), today.getDate() - i);
    const key = localDayKey(d.getTime());
    weekDays.push({
      key,
      name: d.toLocaleDateString('en-IN', { weekday: 'short' }),
      num: d.getDate(),
      has: activeDaySet.has(key)
    });
  }

  const now = new Date();
  const q = (store.activitySearch || '').trim().toLowerCase();
  const filtered = baseTxs.filter((t) => {
    if (store.activityCategoryId !== 'all') {
      const c = catMap.get(t.categoryId);
      const target = Number(store.activityCategoryId);
      if (t.categoryId !== target && c?.parentCategoryId !== target) return false;
    }
    if (q) {
      const hay = `${t.title} ${t.note} ${store.getCategoryDisplay(t.categoryId)}`.toLowerCase();
      if (!hay.includes(q)) return false;
    }
    if (store.activityPeriod === 'daily') return localDayKey(t.dateMillis) === store.activitySelectedDay;
    if (store.activityPeriod === 'weekly') return t.dateMillis >= Date.now() - 7 * 86400000;
    if (store.activityPeriod === 'monthly') {
      const d = new Date(t.dateMillis);
      return d.getFullYear() === now.getFullYear() && d.getMonth() === now.getMonth();
    }
    if (store.activityPeriod === 'yearly') return new Date(t.dateMillis).getFullYear() === now.getFullYear();
    return true;
  });

  const exp = filtered.filter((t) => t.type === 'EXPENSE').reduce((s, t) => s + t.amountPaise, 0);
  const inc = filtered.filter((t) => t.type === 'INCOME').reduce((s, t) => s + t.amountPaise, 0);
  const net = inc - exp;

  return `
    <div class="card">
      <div class="card-header">
        <div>
          <h2 class="card-title">${now.toLocaleDateString('en-IN', { month: 'long', year: 'numeric' })}</h2>
          <div class="card-sub">${filtered.length} matching ${filtered.length === 1 ? 'entry' : 'entries'}</div>
        </div>
        <button class="btn btn-tonal btn-sm" data-action="activity-show-insights">${icon('insights', 14)} Show Insights</button>
      </div>
      <div class="week-strip">
        ${weekDays.map((d) => `
          <button class="week-day ${store.activityPeriod === 'daily' && store.activitySelectedDay === d.key ? 'selected' : ''}" data-pick-day="${d.key}">
            <span class="week-day-name">${d.name}</span>
            <span class="week-day-num">${d.num}</span>
            <span class="week-dot ${d.has ? 'has' : ''}"></span>
          </button>
        `).join('')}
      </div>
    </div>

    <div style="display:flex; align-items:center; justify-content:space-between; gap:10px; flex-wrap:wrap;">
      <div class="segmented">
        ${['daily', 'weekly', 'monthly', 'yearly', 'all'].map((p) => `
          <button class="seg-btn ${store.activityPeriod === p ? 'active' : ''}" data-act-period="${p}">
            ${p.charAt(0).toUpperCase() + p.slice(1)}
          </button>
        `).join('')}
      </div>
      <div style="display:flex; gap:8px; flex-wrap:wrap; flex:1; justify-content:flex-end;">
        <input class="input" id="activitySearchInput" style="max-width:220px; padding:7px 11px;" placeholder="Filter title or #tag…" value="${esc(store.activitySearch)}" />
        <select class="wallet-select" id="activityCatFilter" aria-label="Filter by category">
          <option value="all">All Categories</option>
          ${store.data.categories.map((c) => `
            <option value="${c.id}" ${String(store.activityCategoryId) === String(c.id) ? 'selected' : ''}>
              ${esc(store.getCategoryDisplay(c.id))}
            </option>
          `).join('')}
        </select>
      </div>
    </div>

    <div class="summary-strip">
      <div><div class="summary-lbl">Expenses</div><div class="summary-val" style="color:var(--error)">${exp > 0 ? '-' : ''}${formatINR(exp)}</div></div>
      <div><div class="summary-lbl">Income</div><div class="summary-val" style="color:var(--success)">+${formatINR(inc)}</div></div>
      <div><div class="summary-lbl">Net</div><div class="summary-val">${formatINR(net, '₹', true)}</div></div>
    </div>

    ${renderGroupedTransactions(filtered, walletMap, catMap, 120)}
  `;
}

/* =========================== 3. BUDGETS & GOALS VIEW =========================== */
export function renderBudgetsView() {
  const { start, end } = getMonthRange(0);
  const catMap = store.getCategoryMap();
  const monthTxs = store.getFilteredTransactions().filter(
    (t) => t.type === 'EXPENSE' && t.dateMillis >= start && t.dateMillis < end
  );

  const budgetsHtml = store.data.budgets.length
    ? store.data.budgets.map((b) => {
        const spent = monthTxs
          .filter((t) => {
            if (b.walletId && t.walletId !== b.walletId) return false;
            if (!b.categoryId) return true;
            const c = catMap.get(t.categoryId);
            return t.categoryId === b.categoryId || c?.parentCategoryId === b.categoryId;
          })
          .reduce((s, t) => s + t.amountPaise, 0);
        const pct = b.limitAmountPaise > 0 ? Math.min(100, Math.round((spent / b.limitAmountPaise) * 100)) : 0;
        const left = Math.max(0, b.limitAmountPaise - spent);
        const barColor = pct >= 100 ? 'var(--error)' : pct >= 80 ? 'var(--warning)' : 'var(--primary)';
        return `
          <div class="card">
            <div class="card-header">
              <div>
                <h3 class="card-title">${esc(b.name)}</h3>
                <div class="card-sub">${b.categoryId ? esc(store.getCategoryDisplay(b.categoryId)) : 'All categories'} • ${b.periodDays}d cycle</div>
              </div>
              <div style="display:flex; gap:6px;"><button class="btn btn-outline btn-sm" data-edit-budget="${b.id}">Edit</button><button class="btn btn-outline btn-sm" data-del-budget="${b.id}">Remove</button></div>
            </div>
            <div style="display:flex; justify-content:space-between; align-items:baseline; margin-bottom:8px;">
              <strong style="font-size:20px;" class="num">${formatINR(spent)}</strong>
              <span style="font-size:13px; color:var(--text-secondary);" class="num">of ${formatINR(b.limitAmountPaise)} (${pct}%)</span>
            </div>
            <div class="progress-track"><div class="progress-fill" style="width:${pct}%; background:${barColor}"></div></div>
            <div style="margin-top:8px; font-size:12.5px; color:var(--text-secondary);">Remaining: <strong class="num">${formatINR(left)}</strong></div>
          </div>
        `;
      }).join('')
    : `<div class="empty-state"><h3>No budgets yet</h3><p>Create a monthly or category budget to track your safe daily spend.</p></div>`;

  const goalsHtml = store.data.goals.length
    ? store.data.goals.map((g) => {
        const pct = g.targetAmountPaise > 0 ? Math.min(100, Math.round((g.savedAmountPaise / g.targetAmountPaise) * 100)) : 0;
        return `
          <div class="card">
            <div class="card-header">
              <h3 class="card-title">${esc(g.name)}</h3>
              <span class="pill pill-success">${pct}%</span>
            </div>
            <div style="display:flex; justify-content:space-between; margin-bottom:8px; font-size:13.5px;">
              <strong class="num">${formatINR(g.savedAmountPaise)}</strong>
              <span style="color:var(--text-secondary);" class="num">Target ${formatINR(g.targetAmountPaise)}</span>
            </div>
            <div class="progress-track"><div class="progress-fill" style="width:${pct}%; background:var(--success)"></div></div>
            <div style="display:flex; gap:8px; margin-top:12px;">
              <button class="btn btn-tonal btn-sm" data-contrib-goal="${g.id}">${icon('plus', 13)} Contribute</button>
              <button class="btn btn-outline btn-sm" data-edit-goal="${g.id}">Edit</button><button class="btn btn-outline btn-sm" data-del-goal="${g.id}">Remove</button>
            </div>
          </div>
        `;
      }).join('')
    : `<div class="empty-state"><h3>No savings goals</h3><p>Track milestones like home construction, emergency fund, or travel.</p></div>`;

  return `
    <div class="card-header">
      <h2 class="card-title" style="font-size:18px;">Monthly Budgets</h2>
      <button class="btn btn-primary btn-sm" data-action="open-budget-modal">${icon('plus', 14)} Add Budget</button>
    </div>
    <div class="grid-2">${budgetsHtml}</div>

    <div class="card-header" style="margin-top:10px;">
      <h2 class="card-title" style="font-size:18px;">Savings Goals</h2>
      <button class="btn btn-tonal btn-sm" data-action="open-goal-modal">${icon('plus', 14)} Add Goal</button>
    </div>
    <div class="grid-2">${goalsHtml}</div>
  `;
}

/* =========================== 4. INSIGHTS VIEW =========================== */
export function getInsightsFilteredTxs() {
  const base = store.getFilteredTransactions();
  const now = new Date();
  if (store.insightsRange === 'this_month') {
    const { start, end } = getMonthRange(0);
    return base.filter((t) => t.dateMillis >= start && t.dateMillis < end);
  }
  if (store.insightsRange === 'last_month') {
    const { start, end } = getMonthRange(-1);
    return base.filter((t) => t.dateMillis >= start && t.dateMillis < end);
  }
  if (store.insightsRange === '3_months') {
    const start = new Date(now.getFullYear(), now.getMonth() - 2, 1).getTime();
    return base.filter((t) => t.dateMillis >= start);
  }
  if (store.insightsRange === 'this_year') {
    const start = new Date(now.getFullYear(), 0, 1).getTime();
    return base.filter((t) => t.dateMillis >= start);
  }
  return base;
}

export function renderInsightsView() {
  const txs = getInsightsFilteredTxs();
  const catMap = store.getCategoryMap();
  const expenses = txs.filter((t) => t.type === 'EXPENSE');
  const income = txs.filter((t) => t.type === 'INCOME');
  const totalExp = expenses.reduce((s, t) => s + t.amountPaise, 0);
  const totalInc = income.reduce((s, t) => s + t.amountPaise, 0);

  const parentMap = new Map();
  for (const tx of expenses) {
    const cat = catMap.get(tx.categoryId);
    const parent = cat?.parentCategoryId ? catMap.get(cat.parentCategoryId) : cat;
    const pId = parent?.id ?? 0;
    if (!parentMap.has(pId)) {
      parentMap.set(pId, {
        id: pId,
        cat: parent,
        name: parent?.name || 'Uncategorized',
        total: 0,
        count: 0,
        children: new Map()
      });
    }
    const pNode = parentMap.get(pId);
    pNode.total += tx.amountPaise;
    pNode.count += 1;

    const childKey = cat && cat.parentCategoryId ? cat.id : `direct_${pId}`;
    const childName = cat && cat.parentCategoryId ? cat.name : `${pNode.name} (General)`;
    if (!pNode.children.has(childKey)) {
      pNode.children.set(childKey, { cat, parent, name: childName, total: 0, count: 0 });
    }
    const cNode = pNode.children.get(childKey);
    cNode.total += tx.amountPaise;
    cNode.count += 1;
  }
  const treeNodes = [...parentMap.values()].sort((a, b) => b.total - a.total);
  const palette = ['#2F66E8', '#16A34A', '#F59E0B', '#EF4444', '#8B5CF6', '#0EA5E9', '#EC4899'];

  let bodyHtml = '';
  if (store.insightsTab === 'overview') {
    bodyHtml = `
      <div class="card">
        <div class="card-header">
          <div>
            <h3 class="card-title">Spend composition</h3>
            <div class="card-sub">${expenses.length} expenses across ${treeNodes.length} parent categories</div>
          </div>
          <div style="display:flex; gap:6px;">
            <button class="btn btn-outline btn-sm" data-action="tree-expand-all">Expand all</button>
            <button class="btn btn-outline btn-sm" data-action="tree-collapse-all">Collapse all</button>
          </div>
        </div>
        <div style="display:flex; height:12px; border-radius:999px; overflow:hidden; background:var(--surface-subtle); margin-bottom:16px;">
          ${treeNodes.slice(0, 7).map((n, i) => {
            const w = totalExp > 0 ? (n.total / totalExp) * 100 : 0;
            return `<div style="width:${w.toFixed(2)}%; background:${palette[i % palette.length]}" title="${esc(n.name)}: ${formatINR(n.total)}"></div>`;
          }).join('')}
        </div>
        ${treeNodes.length ? treeNodes.map((n, i) => {
          const pct = totalExp > 0 ? Math.round((n.total / totalExp) * 100) : 0;
          const color = palette[i % palette.length];
          const isOpen = store.expandedTreeIds.has(n.id);
          const children = [...n.children.values()].sort((a, b) => b.total - a.total);
          const avg = n.count > 0 ? Math.round(n.total / n.count) : 0;
          return `
            <div class="tree-item">
              <div class="tree-parent" data-toggle-tree="${n.id}">
                ${categoryBadge(n.cat, null, 38)}
                <div style="flex:1; min-width:0;">
                  <div style="display:flex; justify-content:space-between; gap:8px;">
                    <strong>${esc(n.name)} <span style="font-size:12px; color:var(--text-tertiary); font-weight:600;">(${n.count})</span></strong>
                    <strong class="num">${formatINR(n.total)} <span style="font-size:12px; color:var(--text-tertiary); font-weight:600;">${pct}%</span></strong>
                  </div>
                  <div class="tree-bar-track"><div class="tree-bar-fill" style="width:${pct}%; background:${color}"></div></div>
                </div>
                <span style="color:var(--text-tertiary);">${icon(isOpen ? 'chevronDown' : 'chevronRight', 16)}</span>
              </div>
              ${isOpen ? `
                <div class="tree-children">
                  ${children.map((c) => {
                    const cPct = n.total > 0 ? Math.round((c.total / n.total) * 100) : 0;
                    return `
                      <div class="tree-child-row">
                        <div style="display:flex; align-items:center; gap:9px;">
                          ${categoryBadge(c.cat, c.parent, 30)}
                          <div>
                            <div style="font-size:13.5px; font-weight:700;">${esc(c.name)}</div>
                            <div style="font-size:11.5px; color:var(--text-tertiary);">${c.count} tx • ${cPct}% of ${esc(n.name)}</div>
                          </div>
                        </div>
                        <strong class="num" style="font-size:13.5px;">${formatINR(c.total)}</strong>
                      </div>
                    `;
                  }).join('')}
                  <div class="tree-footer">
                    <span>Avg ${formatINR(avg)} / tx</span>
                    <button class="btn btn-tonal btn-sm" data-inspect-cat="${n.id}">Inspect all ${n.count} tx ${icon('chevronRight', 13)}</button>
                  </div>
                </div>
              ` : ''}
            </div>
          `;
        }).join('') : `<div class="empty-state"><h3>No expenses in this range</h3><p>Switch the period above or add transactions.</p></div>`}
      </div>
    `;
  } else if (store.insightsTab === 'trends') {
    bodyHtml = `
      <div class="card">
        <div class="card-header">
          <div>
            <h3 class="card-title">Monthly cashflow trend</h3>
            <div class="card-sub">Income vs. Expense across recent months</div>
          </div>
        </div>
        <div class="chart-box"><canvas id="insightsTrendChart"></canvas></div>
      </div>
    `;
  } else if (store.insightsTab === 'items') {
    const merchantMap = new Map();
    for (const tx of expenses) {
      const k = tx.title.trim();
      const cur = merchantMap.get(k) || { name: k, total: 0, count: 0 };
      cur.total += tx.amountPaise;
      cur.count += 1;
      merchantMap.set(k, cur);
    }
    const topMerchants = [...merchantMap.values()].sort((a, b) => b.total - a.total).slice(0, 25);
    bodyHtml = `
      <div class="card">
        <div class="card-header">
          <h3 class="card-title">Top merchants &amp; titles</h3>
          <span class="pill pill-neutral">${topMerchants.length} shown</span>
        </div>
        <div style="display:flex; flex-direction:column; gap:8px;">
          ${topMerchants.map((m) => `
            <div class="tx-row" style="cursor:default;">
              <div class="tx-body">
                <div class="tx-title">${esc(m.name)}</div>
                <div class="tx-meta">${m.count} ${m.count === 1 ? 'transaction' : 'transactions'} • Avg ${formatINR(Math.round(m.total / m.count))}</div>
              </div>
              <div class="tx-amount-pill exp">-${formatINR(m.total)}</div>
            </div>
          `).join('') || '<p style="color:var(--text-tertiary)">No items in this range.</p>'}
        </div>
      </div>
    `;
  } else {
    // OrderVault Items Tree (parsed from itemsSummary across all OrderVault orders)
    const orders = store.data.vaultOrders || [];
    const itemMap = new Map();
    orders.forEach((o) => {
      const parts = String(o.itemsSummary || '').split(/[,;•]+/).map((s) => s.replace(/^\d+\s*x\s*/i, '').trim()).filter((s) => s.length >= 2);
      if (!parts.length) return;
      const share = Math.round(Number(o.amountPaise || 0) / parts.length);
      parts.forEach((p) => {
        const key = p.toLowerCase();
        const cur = itemMap.get(key) || { name: p, count: 0, total: 0, platforms: new Set() };
        cur.count += 1;
        cur.total += share;
        if (o.platform) cur.platforms.add(o.platform);
        itemMap.set(key, cur);
      });
    });
    const topItems = [...itemMap.values()].sort((a, b) => b.count - a.count || b.total - a.total).slice(0, 30);
    bodyHtml = `
      <div class="card">
        <div class="card-header">
          <div>
            <h3 class="card-title">OrderVault Items Breakdown</h3>
            <div class="card-sub">Most frequently ordered items across ${orders.length} captured orders</div>
          </div>
        </div>
        <div style="display:flex; flex-direction:column; gap:8px;">
          ${topItems.map((it) => `
            <div class="tx-row" style="cursor:default;">
              <div class="tx-body">
                <div class="tx-title">${esc(it.name)}</div>
                <div class="tx-meta">Ordered ${it.count}× • ${esc([...it.platforms].join(', '))}</div>
              </div>
              <div class="tx-amount-pill exp">~${formatINR(it.total)}</div>
            </div>
          `).join('') || '<p style="color:var(--text-tertiary)">No item summaries available yet.</p>'}
        </div>
      </div>
    `;
  }

  return `
    <div style="display:flex; justify-content:space-between; align-items:center; gap:10px; flex-wrap:wrap;">
      <div class="chip-row">
        ${[
          ['this_month', 'This Month'],
          ['last_month', 'Last Month'],
          ['3_months', '3 Months'],
          ['this_year', 'This Year'],
          ['all', 'All Time']
        ].map(([k, lbl]) => `
          <button class="chip ${store.insightsRange === k ? 'active' : ''}" data-ins-range="${k}">${lbl}</button>
        `).join('')}
      </div>
      <div class="segmented">
        ${[['overview', 'Overview Tree'], ['trends', 'Trends'], ['items', 'Merchants'], ['ov_items', 'Items Tree']].map(([k, lbl]) => `
          <button class="seg-btn ${store.insightsTab === k ? 'active' : ''}" data-ins-tab="${k}">${lbl}</button>
        `).join('')}
      </div>
    </div>

    <div class="summary-strip">
      <div><div class="summary-lbl">Total Spent</div><div class="summary-val" style="color:var(--error)">${totalExp > 0 ? '-' : ''}${formatINR(totalExp)}</div></div>
      <div><div class="summary-lbl">Total Income</div><div class="summary-val" style="color:var(--success)">+${formatINR(totalInc)}</div></div>
      <div><div class="summary-lbl">Savings</div><div class="summary-val">${formatINR(totalInc - totalExp, '₹', true)}</div></div>
    </div>

    ${bodyHtml}
  `;
}

/* =========================== 5. ORDERVAULT VIEW =========================== */
export function renderOrderVaultView() {
  const orders = store.data.vaultOrders || [];
  const platforms = ['all', ...new Set(orders.map((o) => o.platform).filter(Boolean))];
  const q = store.orderVaultSearch.toLowerCase();
  const filtered = orders
    .filter((o) => store.orderVaultPlatform === 'all' || o.platform === store.orderVaultPlatform)
    .filter((o) => !q || `${o.restaurant} ${o.itemsSummary} ${o.platform} ${o.district || ''}`.toLowerCase().includes(q))
    .sort((a, b) => (b.dateMillis || 0) - (a.dateMillis || 0));

  const totalPaise = filtered.reduce((s, o) => s + Number(o.amountPaise || 0), 0);
  const avgPaise = filtered.length ? Math.round(totalPaise / filtered.length) : 0;

  let bodyHtml = '';
  if (store.orderVaultTab === 'insights') {
    const byPlat = new Map();
    const byRest = new Map();
    filtered.forEach((o) => {
      const p = o.platform || 'Other';
      const cp = byPlat.get(p) || { name: p, total: 0, count: 0 };
      cp.total += Number(o.amountPaise || 0);
      cp.count += 1;
      byPlat.set(p, cp);

      const r = o.restaurant || 'Merchant';
      const cr = byRest.get(r) || { name: r, total: 0, count: 0 };
      cr.total += Number(o.amountPaise || 0);
      cr.count += 1;
      byRest.set(r, cr);
    });
    const platList = [...byPlat.values()].sort((a, b) => b.total - a.total);
    const restList = [...byRest.values()].sort((a, b) => b.total - a.total).slice(0, 15);
    bodyHtml = `
      <div class="grid-2">
        <div class="card">
          <div class="card-header"><h3 class="card-title">Spend by Platform</h3></div>
          <div style="display:flex; flex-direction:column; gap:12px;">
            ${platList.map((p) => {
              const pct = totalPaise > 0 ? Math.round((p.total / totalPaise) * 100) : 0;
              return `
                <div>
                  <div style="display:flex; justify-content:space-between; font-size:13.5px; margin-bottom:4px;">
                    <strong>${esc(p.name)} <span style="color:var(--text-tertiary); font-weight:600;">(${p.count})</span></strong>
                    <strong class="num">${formatINR(p.total)} (${pct}%)</strong>
                  </div>
                  <div class="progress-track"><div class="progress-fill" style="width:${pct}%"></div></div>
                </div>
              `;
            }).join('')}
          </div>
        </div>
        <div class="card">
          <div class="card-header"><h3 class="card-title">Top Merchants / Restaurants</h3></div>
          <div style="display:flex; flex-direction:column; gap:8px;">
            ${restList.map((r) => `
              <div style="display:flex; justify-content:space-between; padding:7px 0; border-bottom:1px solid var(--border); font-size:13.5px;">
                <span>${esc(r.name)} <span style="color:var(--text-tertiary);">(${r.count})</span></span>
                <strong class="num">${formatINR(r.total)}</strong>
              </div>
            `).join('')}
          </div>
        </div>
      </div>
    `;
  } else {
    bodyHtml = `
      <div style="display:flex; flex-direction:column; gap:10px;">
        ${filtered.length ? filtered.slice(0, 80).map((o) => `
          <div class="card" style="padding:14px 16px;">
            <div style="display:flex; justify-content:space-between; gap:12px; align-items:flex-start;">
              <div style="display:flex; gap:12px; align-items:flex-start; min-width:0;">
                ${platformLogoBadge(o.platform || 'Order', 38)}
                <div style="min-width:0;">
                  <div style="display:flex; align-items:center; gap:8px; flex-wrap:wrap;">
                    <span class="pill pill-primary">${esc(o.platform || 'Order')}</span>
                    <strong>${esc(o.restaurant || 'Merchant')}</strong>
                    ${o.district ? `<span class="pill pill-neutral">${esc(o.district)}</span>` : ''}
                  </div>
                  <div style="font-size:13px; color:var(--text-secondary); margin-top:6px;">${esc(o.itemsSummary || 'Order details captured via LedgeKit Android')}</div>
                  <div style="font-size:11.5px; color:var(--text-tertiary); margin-top:4px;">${formatDateTime(o.dateMillis || Date.now())} • ${esc(o.status || 'Delivered')}</div>
                </div>
              </div>
              <div class="tx-amount-pill exp">${formatINR(o.amountPaise || 0)}</div>
            </div>
          </div>
        `).join('') : `<div class="empty-state"><h3>No OrderVault records</h3><p>Sync from Google Drive after capturing Zomato, Swiggy, Amazon, Zepto, or Pluxee orders on LedgeKit Android.</p></div>`}
      </div>
    `;
  }

  return `
    <div style="display:flex; justify-content:space-between; align-items:center; gap:10px; flex-wrap:wrap;">
      <div class="segmented">
        <button class="seg-btn ${store.orderVaultTab === 'orders' ? 'active' : ''}" data-ov-tab="orders">Orders (${filtered.length})</button>
        <button class="seg-btn ${store.orderVaultTab === 'insights' ? 'active' : ''}" data-ov-tab="insights">Platform Insights</button>
      </div>
      <input class="input" id="ovSearchInput" style="max-width:260px; padding:8px 12px;" placeholder="Search items or restaurant…" value="${esc(store.orderVaultSearch)}" />
    </div>

    <div class="summary-strip">
      <div><div class="summary-lbl">Orders</div><div class="summary-val">${filtered.length}</div></div>
      <div><div class="summary-lbl">Total Spend</div><div class="summary-val" style="color:var(--error)">${formatINR(totalPaise)}</div></div>
      <div><div class="summary-lbl">Avg Order</div><div class="summary-val">${formatINR(avgPaise)}</div></div>
    </div>

    <div class="chip-row">
      ${platforms.map((p) => `
        <button class="chip ${store.orderVaultPlatform === p ? 'active' : ''}" data-ov-platform="${esc(p)}">
          ${p === 'all' ? 'All Platforms' : esc(p)}
        </button>
      `).join('')}
    </div>

    ${bodyHtml}
  `;
}

/* =========================== 6. RECURRING BILLS VIEW =========================== */
export function renderRecurringView() {
  const bills = store.data.recurringBills || [];
  const monthlyTotal = bills.reduce((s, b) => s + Math.round((Number(b.amountPaise || 0) * 30) / Math.max(1, Number(b.cycleDays || 30))), 0);
  return `
    <div class="card-header">
      <div>
        <h2 class="card-title" style="font-size:18px;">Recurring Bills &amp; Subscriptions</h2>
        <div class="card-sub">Estimated monthly commitment: <strong class="num">${formatINR(monthlyTotal)}</strong></div>
      </div>
      <button class="btn btn-primary btn-sm" data-action="open-recurring-modal">${icon('plus', 14)} Add Bill</button>
    </div>
    <div class="grid-2">
      ${bills.length ? bills.map((b) => `
        <div class="card">
          <div class="card-header">
            <div>
              <h3 class="card-title">${esc(b.name)}</h3>
              <div class="card-sub">Every ${b.cycleDays || 30} days • Next due ${formatDateShort(b.nextDueMillis || Date.now())}</div>
            </div>
            <strong class="num" style="font-size:17px; color:var(--error);">${formatINR(b.amountPaise || 0)}</strong>
          </div>
          <div style="display:flex; gap:8px;">
            <button class="btn btn-tonal btn-sm" data-pay-bill="${esc(b.id)}">Mark Paid (Log Tx)</button>
            <button class="btn btn-outline btn-sm" data-del-bill="${esc(b.id)}">Delete</button>
          </div>
        </div>
      `).join('') : `<div class="empty-state"><h3>No recurring bills</h3><p>Add rent, broadband, or EMI schedules to track upcoming cashflow.</p></div>`}
    </div>
  `;
}

/* =========================== 7. SPLIT BILLS VIEW =========================== */
export function renderSplitView() {
  const groups = store.data.splitBills || [];
  return `
    <div class="card-header">
      <div>
        <h2 class="card-title" style="font-size:18px;">Split Bills</h2>
        <div class="card-sub">Track shared trips, outings, and roommate expenses</div>
      </div>
      <button class="btn btn-primary btn-sm" data-action="open-split-group-modal">${icon('plus', 14)} New Group</button>
    </div>
    <div style="display:flex; flex-direction:column; gap:14px;">
      ${groups.length ? groups.map((g) => {
        const members = g.members || [];
        const expenses = g.expenses || [];
        const total = expenses.reduce((s, e) => s + Number(e.amountPaise || 0), 0);
        const share = members.length ? Math.round(total / members.length) : 0;
        const paidBy = new Map(members.map((m) => [m, 0]));
        expenses.forEach((e) => paidBy.set(e.paidBy, (paidBy.get(e.paidBy) || 0) + Number(e.amountPaise || 0)));
        return `
          <div class="card">
            <div class="card-header">
              <div>
                <h3 class="card-title">${esc(g.name)}</h3>
                <div class="card-sub">${members.length} members • Total ${formatINR(total)} (${formatINR(share)}/person)</div>
              </div>
              <div style="display:flex; gap:6px; flex-wrap:wrap; align-items:center;">
                ${g.settled ? '<span class="pill pill-success">Settled</span>' : ''}
                <button class="btn btn-tonal btn-sm" data-add-split-exp="${esc(g.id)}">${icon('plus', 14)} Add Expense</button>
                <button class="btn btn-outline btn-sm" data-settle-split="${esc(g.id)}">${g.settled ? 'Reopen' : 'Settle'}</button>
                <button class="icon-btn" data-del-split="${esc(g.id)}" title="Delete group">${icon('trash', 15)}</button>
              </div>
            </div>
            <div class="chip-row" style="margin-bottom:12px;">
              ${members.map((m) => {
                const net = (paidBy.get(m) || 0) - share;
                return `<span class="pill ${net >= 0 ? 'pill-success' : 'pill-error'}">${esc(m)}: ${formatINR(net, '₹', true)}</span>`;
              }).join('')}
            </div>
            <div style="display:flex; flex-direction:column; gap:6px;">
              ${expenses.map((e) => `
                <div class="tx-row" style="cursor:default; padding:10px 12px;">
                  <div class="tx-body">
                    <div class="tx-title" style="font-size:13.5px;">${esc(e.title)}</div>
                    <div class="tx-meta">Paid by ${esc(e.paidBy)} • ${formatDateShort(e.dateMillis || Date.now())}</div>
                  </div>
                  <div style="display:flex; align-items:center; gap:8px;">
                    <strong class="num">${formatINR(e.amountPaise)}</strong>
                    <button class="icon-btn" data-del-split-exp="${esc(g.id)}:${esc(e.id)}" title="Delete expense">${icon('trash', 14)}</button>
                  </div>
                </div>
              `).join('') || '<div style="font-size:13px; color:var(--text-tertiary);">No expenses added yet.</div>'}
            </div>
          </div>
        `;
      }).join('') : `<div class="empty-state"><h3>No split groups yet</h3><p>Create a group to split bills cleanly without a cloud account.</p></div>`}
    </div>
  `;
}

/* =========================== 8. NET WORTH & KHATA VIEW =========================== */
export function renderNetWorthView() {
  const totalNet = store.getTotalBalancePaise();
  const khata = store.data.businessKhataInventory?.khataEntries || [];
  const inv = store.data.businessKhataInventory?.inventoryItems || [];
  return `
    <div class="card">
      <div class="card-header">
        <div>
          <h2 class="card-title">Combined Net Worth</h2>
          <div class="card-sub">Live sum across all ${store.data.wallets.length} accounts (excluding future upcoming entries)</div>
        </div>
        <button class="btn btn-outline btn-sm" data-action="open-accounts-modal">${icon('wallet', 14)} Manage Accounts</button>
      </div>
      <div style="font-size:32px; font-weight:800; letter-spacing:-0.03em;" class="num">${formatINR(totalNet)}</div>
      <div class="wallet-strip" style="margin-top:16px;">
        ${store.data.wallets.map((w) => {
          const bal = store.getWalletBalancePaise(w.id);
          return `
            <div class="wallet-card" style="cursor:default;">
              <div class="wallet-name">${esc(w.name)}</div>
              <div class="wallet-balance ${bal < 0 ? 'neg' : 'pos'}">${formatINR(bal, w.currencySymbol)}</div>
              <div class="wallet-count">Opening: ${formatINR(w.initialBalancePaise, w.currencySymbol)}</div>
            </div>
          `;
        }).join('')}
      </div>
    </div>

    <div class="grid-2">
      <div class="card">
        <div class="card-header"><h3 class="card-title">Business Khata (${khata.length})</h3></div>
        ${khata.length ? khata.slice(0, 15).map((k) => `
          <div style="display:flex; justify-content:space-between; padding:8px 0; border-bottom:1px solid var(--border);">
            <span>${esc(k.partyName || k.name || 'Party')}</span>
            <strong class="num">${formatINR(k.amountPaise || 0)}</strong>
          </div>
        `).join('') : `<p style="color:var(--text-tertiary); font-size:13.5px;">No Khata entries in this backup.</p>`}
      </div>
      <div class="card">
        <div class="card-header"><h3 class="card-title">Business Inventory (${inv.length})</h3></div>
        ${inv.length ? inv.slice(0, 15).map((i) => `
          <div style="display:flex; justify-content:space-between; padding:8px 0; border-bottom:1px solid var(--border);">
            <span>${esc(i.name || 'Item')} (${i.quantity ?? 0})</span>
            <strong class="num">${formatINR(i.unitPricePaise || 0)}</strong>
          </div>
        `).join('') : `<p style="color:var(--text-tertiary); font-size:13.5px;">No inventory items in this backup.</p>`}
      </div>
    </div>
  `;
}

/* =========================== 9. WEIGHT & FUEL TOOLS VIEW =========================== */
export function renderToolsView() {
  const wt = store.data.weightTracker || { heightCm: 173, targetKg: 70, entries: [] };
  const entries = wt.entries || [];
  const latest = entries[0];
  const hM = (Number(wt.heightCm) || 173) / 100;
  const bmi = latest ? (Number(latest.weightKg) / (hM * hM)).toFixed(1) : '—';

  const logs = store.data.mileage?.logs || [];
  let kmPerL = '—';
  let costPerKm = '—';
  if (logs.length >= 2) {
    const dist = Math.abs(logs[0].odometerKm - logs[1].odometerKm);
    if (dist > 0 && logs[0].liters > 0) {
      kmPerL = (dist / logs[0].liters).toFixed(1) + ' km/L';
      costPerKm = formatINR(Math.round(logs[0].costPaise / dist)) + '/km';
    }
  }

  return `
    <div class="grid-2">
      <div class="card">
        <div class="card-header">
          <div>
            <h2 class="card-title">Weight &amp; BMI Tracker</h2>
            <div class="card-sub">Height ${wt.heightCm || 173} cm • Target ${wt.targetKg || 70} kg</div>
          </div>
          <div style="display:flex; gap:6px; flex-wrap:wrap;">
            <button class="btn btn-outline btn-sm" data-action="open-weight-profile-modal">Edit Target</button>
            <button class="btn btn-primary btn-sm" data-action="open-weight-modal">${icon('plus', 14)} Log Weight</button>
          </div>
        </div>
        <div class="summary-strip" style="margin-bottom:14px;">
          <div><div class="summary-lbl">Latest</div><div class="summary-val">${latest ? latest.weightKg + ' kg' : '—'}</div></div>
          <div><div class="summary-lbl">BMI</div><div class="summary-val">${bmi}</div></div>
          <div><div class="summary-lbl">Logs</div><div class="summary-val">${entries.length}</div></div>
        </div>
        <div style="display:flex; flex-direction:column; gap:6px;">
          ${entries.slice(0, 8).map((e) => `
            <div style="display:flex; justify-content:space-between; padding:8px 10px; border-radius:10px; background:var(--surface-secondary);">
              <span>${formatDateShort(e.dateMillis)}${e.note ? ' • ' + esc(e.note) : ''}</span>
              <div style="display:flex; align-items:center; gap:8px;">
                <strong class="num">${e.weightKg} kg</strong>
                <button class="icon-btn" data-del-weight="${esc(e.id)}" title="Delete weight log">${icon('trash', 14)}</button>
              </div>
            </div>
          `).join('') || '<p style="color:var(--text-tertiary); font-size:13px;">No weight logs yet.</p>'}
        </div>
      </div>

      <div class="card">
        <div class="card-header">
          <div>
            <h2 class="card-title">Fuel &amp; Mileage Calculator</h2>
            <div class="card-sub">Real-world efficiency &amp; running cost</div>
          </div>
          <button class="btn btn-tonal btn-sm" data-action="open-fuel-modal">${icon('plus', 14)} Log Fill-up</button>
        </div>
        <div class="summary-strip" style="margin-bottom:14px;">
          <div><div class="summary-lbl">Mileage</div><div class="summary-val">${kmPerL}</div></div>
          <div><div class="summary-lbl">Cost / km</div><div class="summary-val">${costPerKm}</div></div>
          <div><div class="summary-lbl">Fill-ups</div><div class="summary-val">${logs.length}</div></div>
        </div>
        <div style="display:flex; flex-direction:column; gap:6px;">
          ${logs.slice(0, 8).map((l) => `
            <div style="display:flex; justify-content:space-between; padding:8px 10px; border-radius:10px; background:var(--surface-secondary);">
              <span>${formatDateShort(l.dateMillis)} • ${l.odometerKm} km (${l.liters} L)</span>
              <div style="display:flex; align-items:center; gap:8px;">
                <strong class="num">${formatINR(l.costPaise)}</strong>
                <button class="icon-btn" data-del-fuel="${esc(l.id)}" title="Delete fuel log">${icon('trash', 14)}</button>
              </div>
            </div>
          `).join('') || '<p style="color:var(--text-tertiary); font-size:13px;">No fuel logs yet.</p>'}
        </div>
      </div>
    </div>
  `;
}

/* =========================== 10. IMPORT & GOOGLE DRIVE SYNC VIEW =========================== */
export function renderSyncView() {
  const clientId = getSavedOAuthClientId();
  const d = store.drive;
  const candidates = store.importCandidates || [];
  const selectedCount = candidates.filter((c) => c.selected).length;

  const incOn = store.isIncomeTrackingEnabled();
  return `
    <div class="card">
      <div class="card-header">
        <div>
          <h2 class="card-title">App Mode &amp; Preferences</h2>
          <div class="card-sub">Turn off Income Tracking to run LedgeKit as a <strong>100% Pure Expense Tracker</strong>. Your historical income records stay safely preserved in backups.</div>
        </div>
        <button type="button" class="stmt-toggle-chip ${incOn ? 'active' : 'ignore-active'}" data-action="toggle-income-tracking">
          ${incOn ? 'Income Tracking: ON' : 'Pure Expense Mode'}
        </button>
      </div>
    </div>

    <div class="card">
      <div class="card-header">
        <div>
          <h2 class="card-title" style="display:flex; align-items:center; gap:8px;">${googleDriveLogo(20)} Google Drive Vault (Zero-Server Sync)</h2>
          <div class="card-sub">Reads &amp; writes <code>ledgekit-backup.json</code> directly from your private Google Drive <code>appDataFolder</code>.</div>
        </div>
        <span class="pill ${d.connected ? 'pill-success' : 'pill-warning'}">${d.connected ? 'Connected' : (d.lastEmail ? 'Cached locally' : 'Not connected')}</span>
      </div>

      ${d.connected ? `
        <div style="display:flex; justify-content:space-between; align-items:center; gap:12px; flex-wrap:wrap; padding:12px 14px; border-radius:14px; background:var(--surface-secondary); margin-bottom:14px;">
          <div>
            <strong>${esc(d.name)}</strong> <span style="color:var(--text-tertiary); font-size:13px;">(${esc(d.email)})</span>
            <div style="font-size:12px; color:var(--text-secondary);">
              Last synced: ${d.lastSyncMillis ? formatDateTime(d.lastSyncMillis) : 'Not synced yet'}
              ${d.dirty ? ' • <strong style="color:var(--warning)">Unsaved local edits</strong>' : ' • Up to date'}
            </div>
          </div>
          <div style="display:flex; gap:8px; flex-wrap:wrap;">
            <button class="btn btn-tonal btn-sm" data-action="drive-pull">${icon('download', 14)} Pull from Drive</button>
            <button class="btn btn-primary btn-sm" data-action="drive-push">${icon('upload', 14)} Push to Drive</button>
            <button class="btn btn-outline btn-sm" data-action="drive-disconnect">Disconnect</button>
          </div>
        </div>
      ` : `
        <div style="display:flex; flex-direction:column; gap:12px; margin-bottom:14px;">
          ${d.lastEmail ? `
            <div style="font-size:12.5px; color:var(--text-secondary);">
              Showing local browser cache from <strong>${esc(d.lastEmail)}</strong>${d.lastSyncMillis ? ` (last synced ${formatDateTime(d.lastSyncMillis)})` : ''}. Reconnect to pull or push changes.
            </div>
          ` : ''}
          <button class="btn btn-primary" style="align-self:flex-start; padding:11px 20px;" data-action="drive-connect">
            <span class="g-btn-ic">${googleGLogo(15)}</span>
            ${d.lastEmail ? 'Reconnect Google Account' : 'Continue with Google Account'}
          </button>
          ${!clientId ? `
            <div style="font-size:12.5px; color:var(--text-secondary);">Web OAuth Client ID is not configured.</div>
          ` : ''}
        </div>
      `}

      <div class="grid-4" style="margin-bottom:14px;">
        <div class="lent-card"><div class="summary-lbl">Transactions</div><div class="lent-val">${store.data.transactions.length}</div></div>
        <div class="lent-card"><div class="summary-lbl">Wallets</div><div class="lent-val">${store.data.wallets.length}</div></div>
        <div class="lent-card"><div class="summary-lbl">Categories</div><div class="lent-val">${store.data.categories.length}</div></div>
        <div class="lent-card"><div class="summary-lbl">OrderVault</div><div class="lent-val">${store.data.vaultOrders.length}</div></div>
      </div>

      <div style="display:flex; gap:10px; flex-wrap:wrap; padding-top:12px; border-top:1px solid var(--border);">
        <button class="btn btn-outline btn-sm" data-action="open-local-import">${icon('upload', 14)} Import local .json</button>
        <button class="btn btn-outline btn-sm" data-action="export-json">${icon('download', 14)} Download .json</button>
        <button class="btn btn-outline btn-sm" data-action="export-csv">${icon('download', 14)} Export .csv</button>
        <button class="btn btn-outline btn-sm" style="color:var(--danger);" data-action="clear-local-cache">${icon('trash', 14)} Clear local cache</button>
      </div>
    </div>

    <div class="card">
      <div class="card-header">
        <div>
          <h2 class="card-title">Import Statements</h2>
          <div class="card-sub">Upload PDF (including password-protected), Excel (.xlsx), CSV, HTML, or paste UPI/bank text — 100% parsed locally in your browser.</div>
        </div>
        <div style="display:flex; gap:6px; align-items:center;">
          <button class="stmt-icon-btn" type="button" title="Paste statement or UPI SMS" data-action="stmt-toggle-paste">${icon('clipboard', 16)}</button>
          <button class="stmt-icon-btn" type="button" title="Upload PDF / CSV / Excel statement" data-action="stmt-pick-file">${icon('upload', 16)}</button>
          <input type="file" id="statementFileInput" accept=".pdf,.csv,.tsv,.xlsx,.xls,.txt,.html,.htm" style="display:none;" />
        </div>
      </div>

      ${!candidates.length ? `
        <div class="stmt-dropzone" id="statementDropZone" data-action="stmt-pick-file">
          <div class="stmt-drop-ic">${icon('file', 22)}</div>
          <div style="font-size:14.5px; font-weight:700; color:var(--text-primary);">Drop a bank, credit card, or UPI statement here</div>
          <div style="font-size:12.5px; color:var(--text-secondary); margin:4px 0 14px;">Supports Google Pay, PhonePe, Paytm, BHIM, HDFC, ICICI, SBI, Axis, Kotak, Pluxee, CRED (PDF, XLSX, CSV, TXT, HTML)</div>
          <div style="display:flex; gap:8px; justify-content:center; flex-wrap:wrap;">
            <span class="btn btn-primary btn-sm">${icon('upload', 14)} Choose Statement File</span>
            <button class="btn btn-outline btn-sm" type="button" data-action="stmt-toggle-paste">${icon('clipboard', 14)} Paste Text / UPI SMS</button>
          </div>
        </div>
      ` : ''}

      ${(store.importMeta.showPasteBox || !candidates.length) && store.importMeta.showPasteBox ? `
        <div style="margin-top:14px; padding-top:14px; border-top:1px solid var(--border);">
          <div class="field">
            <textarea class="textarea" id="statementPasteBox" placeholder="Paste UPI SMS, bank statement lines, or CSV rows, e.g.&#10;20 Dec 2026 KONGU ₹35 Ref: 130235786587&#10;20 Dec 2026 Swiggy Dinner ₹275 Ref: 9988776655"></textarea>
          </div>
          <div style="display:flex; gap:8px; flex-wrap:wrap;">
            <button class="btn btn-primary btn-sm" type="button" data-action="parse-statement">${icon('sparkles', 14)} Scan &amp; Reconcile</button>
            <button class="btn btn-outline btn-sm" type="button" data-action="stmt-toggle-paste">Hide Paste Box</button>
          </div>
        </div>
      ` : ''}

      ${(() => {
        if (!candidates.length) return '';
        const meta = store.importMeta;
        const wMap = store.getWalletMap();
        const newCount = candidates.filter((c) => c.matchStatus === 'NEW').length;
        const existingCount = candidates.filter((c) => c.matchStatus === 'POSSIBLE_DUPLICATE' || c.matchStatus === 'NEAR_MATCH' || c.matchStatus === 'DUPLICATE_REFERENCE').length;
        const incomeCount = candidates.filter((c) => c.type === 'INCOME').length;
        const expenseCount = candidates.filter((c) => c.type === 'EXPENSE').length;

        const visible = candidates.filter((c) => {
          if ((meta.ignoreIncome || !store.isIncomeTrackingEnabled()) && c.type === 'INCOME') return false;
          if (meta.ignoreExpense && c.type === 'EXPENSE') return false;
          if (meta.filter === 'NEW') return c.matchStatus === 'NEW';
          if (meta.filter === 'EXPENSE') return c.type === 'EXPENSE';
          if (meta.filter === 'INCOME') return c.type === 'INCOME';
          if (meta.filter === 'DUPLICATES') return c.matchStatus === 'POSSIBLE_DUPLICATE' || c.matchStatus === 'NEAR_MATCH' || c.matchStatus === 'DUPLICATE_REFERENCE';
          return true;
        });

        const visibleNewCount = visible.filter((c) => c.matchStatus === 'NEW').length;
        const selectedItems = candidates.filter((c) => c.selected && !(meta.ignoreIncome && c.type === 'INCOME') && !(meta.ignoreExpense && c.type === 'EXPENSE'));
        const selectedTotalPaise = selectedItems.reduce((s, c) => s + (c.type === 'INCOME' ? c.amountPaise : -c.amountPaise), 0);

        const statusBadge = (c) => {
          if (c.matchStatus === 'NEW') return '<span class="pill pill-success">Ready</span>';
          if (c.matchStatus === 'MERGED') return '<span class="pill pill-success">Merged</span>';
          if (c.matchStatus === 'IGNORED') return '<span class="pill">Ignored</span>';
          if (c.matchStatus === 'DUPLICATE_REFERENCE') return '<span class="pill pill-warning">Duplicate Ref</span>';
          if (c.matchStatus === 'NEAR_MATCH') return '<span class="pill pill-warning">±₹10 match</span>';
          return '<span class="pill pill-warning">Possible duplicate</span>';
        };

        return `
          <div class="stmt-summary-banner">
            <div class="stmt-summary-top">
              <div class="stmt-summary-title">${esc(meta.sourceLabel || 'Statement')} • ${candidates.length} found</div>
              <div style="display:flex; gap:10px; align-items:center;">
                <button class="btn btn-outline btn-sm" type="button" data-action="stmt-pick-file">Change File</button>
                <button class="btn btn-outline btn-sm" type="button" data-action="stmt-clear-all">Reset</button>
              </div>
            </div>
            <div class="stmt-pills-row">
              <span class="pill pill-success">${newCount} New</span>
              <span class="pill pill-warning">${existingCount} Existing</span>
            </div>
          </div>

          <div class="stmt-section-lbl">Apply account to all selected (or click edit on any row)</div>
          <div class="stmt-controls-row">
            ${store.data.wallets.map((w) => {
              const allOnThis = selectedItems.length > 0 && selectedItems.every((c) => Number(c.walletId) === Number(w.id));
              return `<button type="button" class="stmt-toggle-chip ${allOnThis ? 'active' : ''}" data-stmt-wallet="${w.id}">${esc(w.name)}</button>`;
            }).join('')}
          </div>

          <div class="stmt-controls-row">
            ${store.isIncomeTrackingEnabled() ? `<button type="button" class="stmt-toggle-chip ${meta.ignoreIncome ? 'ignore-active' : ''}" data-action="stmt-toggle-ignore-income">Ignore Income (${incomeCount})</button>` : `<span class="pill pill-warning">Pure Expense Mode • Auto-skipping ${incomeCount} credit(s)</span>`}
            <button type="button" class="stmt-toggle-chip ${meta.ignoreExpense ? 'ignore-active' : ''}" data-action="stmt-toggle-ignore-expense">Ignore Expense (${expenseCount})</button>
          </div>

          <div class="stmt-controls-row">
            ${[
              ['ALL', `All (${candidates.length})`],
              ['NEW', `Ready to Add (${newCount})`],
              ['EXPENSE', `Expenses (${expenseCount})`],
              ...(store.isIncomeTrackingEnabled() ? [['INCOME', `Income (${incomeCount})`]] : []),
              ['DUPLICATES', `Review / Dupes (${existingCount})`]
            ].map(([k, lbl]) => `
              <button type="button" class="stmt-toggle-chip ${meta.filter === k ? 'active' : ''}" data-stmt-filter="${k}">${lbl}</button>
            `).join('')}
          </div>

          <div class="stmt-controls-row" style="padding-bottom:6px;">
            <button type="button" class="btn btn-tonal btn-sm" data-action="stmt-select-new">Select New (${visibleNewCount})</button>
            <button type="button" class="btn btn-outline btn-sm" data-action="stmt-bulk-tag" ${selectedItems.length === 0 ? 'disabled' : ''}>${icon('tag', 13)} Tag (${selectedItems.length})</button>
            <button type="button" class="btn btn-outline btn-sm" data-action="stmt-clear-selection">Clear</button>
          </div>

          <div style="display:flex; flex-direction:column; gap:10px;">
            ${visible.length ? visible.map((c) => {
              const wName = wMap.get(Number(c.walletId))?.name || 'Wallet';
              const catName = store.getCategoryDisplay(c.categoryId);
              const isMatched = Boolean(c.matchedTx) && (c.matchStatus === 'POSSIBLE_DUPLICATE' || c.matchStatus === 'NEAR_MATCH' || c.matchStatus === 'DUPLICATE_REFERENCE');
              return `
                <div class="stmt-row-card ${c.selected ? 'selected' : ''} ${c.matchStatus === 'IGNORED' ? 'ignored' : ''}">
                  <div class="stmt-row-top">
                    <input type="checkbox" ${c.selected ? 'checked' : ''} data-toggle-imp="${c.id}" style="width:18px; height:18px; margin-top:3px; accent-color:var(--accent); cursor:pointer;" />
                    <div class="stmt-row-main">
                      <div class="stmt-row-title">${esc(c.title)}</div>
                      <div class="stmt-row-date">${formatDateTime(c.dateMillis)}</div>
                    </div>
                    <div class="stmt-row-amt">
                      <div class="stmt-row-amt-val ${c.type === 'INCOME' ? 'inc' : 'exp'}">${c.type === 'INCOME' ? '+' : '-'}${formatINR(c.amountPaise)}</div>
                      <div class="stmt-row-amt-sub">${c.type === 'INCOME' ? 'Income' : 'Expense'}</div>
                    </div>
                  </div>
                  <div class="stmt-row-mid">
                    <div class="stmt-row-cat">${esc(wName)} • ${esc(catName)}</div>
                    <div class="stmt-row-actions">
                      ${statusBadge(c)}
                      ${isMatched ? `<button type="button" class="btn btn-sm" style="background:var(--surface-warning); color:var(--warning); border-color:rgba(180,83,9,0.35);" data-review-imp="${c.id}">Review</button>` : ''}
                      <button type="button" class="stmt-icon-btn" title="Split into multiple categories" data-split-imp="${c.id}">${icon('split', 14)}</button>
                      <button type="button" class="stmt-icon-btn" title="Edit transaction" data-edit-imp="${c.id}">${icon('edit', 14)}</button>
                    </div>
                  </div>
                  ${(c.note || c.matchReason) ? `
                    <div class="stmt-row-meta">${esc([c.note, c.matchReason].filter(Boolean).join(' • '))}</div>
                  ` : ''}
                </div>
              `;
            }).join('') : `
              <div class="empty-state" style="padding:24px;">No statement rows match the current filter.</div>
            `}
          </div>

          <div class="stmt-sticky-bar">
            <div>
              <div style="font-size:14px; font-weight:800; color:var(--text-primary);">${selectedItems.length} selected</div>
              <div style="font-size:12px; color:var(--text-secondary);">Net Total: ${selectedTotalPaise >= 0 ? '' : '-'}${formatINR(Math.abs(selectedTotalPaise))}</div>
            </div>
            <button type="button" class="btn btn-primary" data-action="commit-statement" ${selectedItems.length === 0 ? 'disabled' : ''}>
              ${icon('check', 16)} Add (${selectedItems.length})
            </button>
          </div>
        `;
      })()}
    </div>
  `;
}



/* ---------------- Debt Manager View ---------------- */

const DM_AVATAR_PALETTE = [
  '#2F5FE8', '#0B6B4C', '#8A4B08', '#5B3FB8',
  '#0F766E', '#B45309', '#BE185D', '#4338CA'
];

function dmInitials(name) {
  const parts = String(name || '').trim().split(/\s+/).filter(Boolean);
  if (!parts.length) return '?';
  const a = parts[0][0] || '';
  const b = parts[1]?.[0] || parts[0][1] || '';
  return (a + b).toUpperCase();
}

function dmAvatarColor(person, idx) {
  if (person && person.colorHex && /^#[0-9a-fA-F]{6}$/.test(String(person.colorHex))) {
    return person.colorHex;
  }
  const s = String(person?.name || '');
  let h = idx || 0;
  for (let i = 0; i < s.length; i++) h = (h * 31 + s.charCodeAt(i)) >>> 0;
  return DM_AVATAR_PALETTE[h % DM_AVATAR_PALETTE.length];
}

function dmSvg(name, size = 18) {
  const paths = {
    gear: '<path d="M4 7h10M18 7h2M4 17h2M10 17h10"/><circle cx="16" cy="7" r="2"/><circle cx="8" cy="17" r="2"/>',
    search: '<circle cx="11" cy="11" r="6"/><path d="M20 20l-4-4"/>',
    ur: '<path d="M7 17L17 7M8 7h9v9"/>',
    dl: '<path d="M17 7L7 17M16 17H7V8"/>',
    check: '<path d="M5 12.5l4.5 4.5L19 7"/>',
    plus: '<path d="M12 5v14M5 12h14"/>',
    clock: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>'
  };
  const sw = name === 'check' ? '2.4' : '2';
  return `<svg width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="${sw}" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${paths[name] || ''}</svg>`;
}

export function renderDebtView() {
  const people = store.data.debtManager || [];
  const totals = store.getDebtGlobalTotals();
  const q = (store.debtSearch || '').trim().toLowerCase();
  const filter = store.debtFilter || 'all';
  const viewMode = store.debtViewMode || 'people';
  const txFilter = store.debtTxFilter || 'all';
  const txSortDesc = store.debtTxSortDesc !== false;
  const activeCount = totals.oweMeCount + totals.iOweCount;
  const totalEntryCount = people.reduce((acc, p) => acc + (p.entries || []).length, 0);

  const flatTxAll = people.flatMap((p) => (p.entries || []).map((e) => ({ person: p, entry: e })));
  const flatTxFiltered = flatTxAll
    .filter(({ person, entry }) => {
      if (txFilter === 'gave' && entry.kind !== 'GAVE') return false;
      if (txFilter === 'borrowed' && entry.kind !== 'BORROWED') return false;
      if (txFilter === 'settled' && entry.kind !== 'SETTLE_RECEIVED' && entry.kind !== 'SETTLE_PAID') return false;
      if (q && !(person.name + ' ' + (person.phone || '') + ' ' + (entry.note || '')).toLowerCase().includes(q)) return false;
      return true;
    })
    .sort((a, b) => txSortDesc ? ((b.entry.dateMillis || 0) - (a.entry.dateMillis || 0)) : ((a.entry.dateMillis || 0) - (b.entry.dateMillis || 0)));

  let txSumGave = 0, txSumBor = 0, txSumSet = 0;
  flatTxFiltered.forEach(({ entry }) => {
    if (entry.kind === 'GAVE') txSumGave += Number(entry.amountPaise || 0);
    else if (entry.kind === 'BORROWED') txSumBor += Number(entry.amountPaise || 0);
    else txSumSet += Number(entry.amountPaise || 0);
  });

  const fmtTxDateShort = (ms) => {
    const d = new Date(ms || Date.now());
    const today = new Date();
    const yest = new Date();
    yest.setDate(today.getDate() - 1);
    const same = (a, b) => a.getFullYear() === b.getFullYear() && a.getMonth() === b.getMonth() && a.getDate() === b.getDate();
    if (same(d, today)) return 'Today';
    if (same(d, yest)) return 'Yesterday';
    return d.toLocaleDateString('en-GB', { day: '2-digit', month: 'short', year: 'numeric' });
  };
  const fmtTxTime12 = (ms) => {
    const d = new Date(ms || Date.now());
    let h = d.getHours();
    const m = String(d.getMinutes()).padStart(2, '0');
    const ap = h >= 12 ? 'PM' : 'AM';
    h = h % 12 === 0 ? 12 : h % 12;
    return `${String(h).padStart(2, '0')}:${m} ${ap}`;
  };

  const filtered = people
    .map((p, idx) => ({ person: p, stats: store.getDebtPersonStats(p), idx }))
    .filter(({ person, stats }) => {
      if (filter === 'owe_me' && stats.net <= 0) return false;
      if (filter === 'i_owe' && stats.net >= 0) return false;
      if (filter === 'settled' && stats.net !== 0) return false;
      if (q && !(person.name + ' ' + (person.phone || '')).toLowerCase().includes(q)) return false;
      return true;
    })
    .sort((a, b) => Math.abs(b.stats.net) - Math.abs(a.stats.net));

  const netSign = totals.net > 0 ? '+' : totals.net < 0 ? '-' : '';
  const netCls = totals.net > 0 ? 'pos' : totals.net < 0 ? 'neg' : 'zero';
  const oweMeSub = totals.oweMeCount === 1 ? '1 person owes you' : `${totals.oweMeCount} people owe you`;
  const iOweSub = totals.iOweCount === 1 ? 'You owe 1 person' : `You owe ${totals.iOweCount} people`;

  const emptyText = filter === 'i_owe'
    ? 'You do not owe anyone right now.'
    : filter === 'settled'
      ? 'No settled records yet.'
      : q
        ? 'No one matches that search.'
        : 'No lend or borrow records yet. Tap Add record or open Debt settings to import.';

  return `
    <div class="dm-root">
      <div class="dm-topbar">
        <h2 class="dm-sg dm-topbar-title">Debt manager</h2>
        <button type="button" class="dm-iconbtn" data-action="open-debt-settings" aria-label="Debt settings" title="Debt settings (Expense Tracker, Import & Export)">
          ${dmSvg('gear', 22)}
        </button>
      </div>

      <div class="dm-hero">
        <div class="dm-hero-top">
          <span class="dm-lab">Net debt position</span>
          <span class="dm-active-pill">${activeCount} active</span>
        </div>
        <div class="dm-sg dm-hero-net ${netCls}">${netSign}${formatINR(Math.abs(totals.net))}</div>
        <div class="dm-stat-row">
          <div class="dm-stat-box gave">
            <div class="dm-stat-head">${dmSvg('ur', 16)}<span>I gave</span></div>
            <div class="dm-sg dm-stat-val">${formatINR(totals.toReceive)}</div>
            <div class="dm-stat-sub">${oweMeSub}</div>
          </div>
          <div class="dm-stat-box bor">
            <div class="dm-stat-head">${dmSvg('dl', 16)}<span>I borrowed</span></div>
            <div class="dm-sg dm-stat-val">${formatINR(totals.toPay)}</div>
            <div class="dm-stat-sub">${iOweSub}</div>
          </div>
        </div>
      </div>

      <div class="dm-view-switch" role="tablist" aria-label="Debt Manager view mode">
        <button type="button" class="dm-view-tab ${viewMode === 'people' ? 'on' : ''}" data-action="set-debt-view" data-view="people" aria-pressed="${viewMode === 'people'}">
          <span>People</span><span class="dm-tab-badge">${people.length}</span>
        </button>
        <button type="button" class="dm-view-tab ${viewMode === 'transactions' ? 'on' : ''}" data-action="set-debt-view" data-view="transactions" aria-pressed="${viewMode === 'transactions'}">
          <span>Transactions</span><span class="dm-tab-badge">${totalEntryCount}</span>
        </button>
      </div>

      ${viewMode === 'transactions' ? `
        <div class="dm-tx-stats">
          <div class="dm-tx-stat-card">
            <span class="dm-tx-stat-label">Gave</span>
            <span class="dm-sg dm-tx-stat-val pos">${formatINR(txSumGave)}</span>
          </div>
          <div class="dm-tx-stat-card">
            <span class="dm-tx-stat-label">Borrowed</span>
            <span class="dm-sg dm-tx-stat-val neg">${formatINR(txSumBor)}</span>
          </div>
          <div class="dm-tx-stat-card">
            <span class="dm-tx-stat-label">Settled</span>
            <span class="dm-sg dm-tx-stat-val">${formatINR(txSumSet)}</span>
          </div>
        </div>

        <div class="dm-search-sort-row">
          <div class="dm-search-wrap" style="flex:1;">
            <span class="dm-search-ic">${dmSvg('search', 20)}</span>
            <input type="search" class="dm-field dm-search-input" id="debtSearchInput" placeholder="Search person or note" value="${esc(store.debtSearch || '')}" aria-label="Search person or note" />
          </div>
          <button type="button" class="dm-sort-btn" data-action="toggle-debt-tx-sort" title="Toggle chronological sort order">
            <span>${txSortDesc ? '↓ Newest' : '↑ Oldest'}</span>
          </button>
        </div>

        <div class="dm-chips" role="tablist" aria-label="Filter transactions">
          <button type="button" class="dm-fchip ${txFilter === 'all' ? 'on' : ''}" data-action="set-debt-tx-filter" data-filter="all">All</button>
          <button type="button" class="dm-fchip ${txFilter === 'gave' ? 'on' : ''}" data-action="set-debt-tx-filter" data-filter="gave">I gave</button>
          <button type="button" class="dm-fchip ${txFilter === 'borrowed' ? 'on' : ''}" data-action="set-debt-tx-filter" data-filter="borrowed">I borrowed</button>
          <button type="button" class="dm-fchip ${txFilter === 'settled' ? 'on' : ''}" data-action="set-debt-tx-filter" data-filter="settled">Settled</button>
        </div>

        <div class="dm-tx-meta-bar">
          <span>${flatTxFiltered.length} ${flatTxFiltered.length === 1 ? 'entry' : 'entries'} · Flat list</span>
          <span>Date &amp; time ${txSortDesc ? '↓' : '↑'}</span>
        </div>

        ${flatTxFiltered.length === 0 ? `
          <div class="dm-empty">No matching transactions.</div>
        ` : `
          <div class="dm-tx-flat-card">
            ${flatTxFiltered.map(({ person, entry }) => {
              const isGave = entry.kind === 'GAVE';
              const isBor = entry.kind === 'BORROWED';
              const cls = isGave ? 'gave' : isBor ? 'borrowed' : 'settled';
              const pill = isGave ? 'Gave' : isBor ? 'Borrowed' : 'Settled';
              const icon = isGave ? dmSvg('ur', 18) : isBor ? dmSvg('dl', 18) : dmSvg('check', 18);
              const sign = isGave ? '+' : isBor ? '−' : '';
              const dateShort = fmtTxDateShort(entry.dateMillis);
              const timeStr = fmtTxTime12(entry.dateMillis);
              const sub = entry.note ? `${dateShort} · ${esc(entry.note)}` : dateShort;
              return `
                <div class="dm-tx-row" data-action="open-debt-history" data-id="${esc(person.id)}">
                  <div class="dm-tx-badge ${cls}">${icon}</div>
                  <div class="dm-tx-main">
                    <div class="dm-tx-top">
                      <span class="dm-tx-name">${esc(person.name)}</span>
                      <span class="dm-tx-pill ${cls}">${pill}</span>
                    </div>
                    <div class="dm-tx-sub">${sub}</div>
                  </div>
                  <div class="dm-tx-right">
                    <span class="dm-sg dm-tx-amt ${cls}">${sign}${formatINR(entry.amountPaise || 0)}</span>
                    <span class="dm-tx-clock">${timeStr}</span>
                  </div>
                </div>
              `;
            }).join('')}
          </div>
        `}
      ` : `
        <div class="dm-search-wrap">
          <span class="dm-search-ic">${dmSvg('search', 20)}</span>
          <input type="search" class="dm-field dm-search-input" id="debtSearchInput" placeholder="Search person or phone" value="${esc(store.debtSearch || '')}" aria-label="Search person or phone" />
        </div>

        <div class="dm-chips" role="tablist" aria-label="Filter debts">
          <button type="button" class="dm-fchip ${filter === 'all' ? 'on' : ''}" data-action="set-debt-filter" data-filter="all" aria-pressed="${filter === 'all'}">
            All <span class="dm-fchip-cnt">${people.length}</span>
          </button>
          <button type="button" class="dm-fchip ${filter === 'owe_me' ? 'on' : ''}" data-action="set-debt-filter" data-filter="owe_me" aria-pressed="${filter === 'owe_me'}">
            Owe me <span class="dm-fchip-cnt">${totals.oweMeCount}</span>
          </button>
          <button type="button" class="dm-fchip ${filter === 'i_owe' ? 'on' : ''}" data-action="set-debt-filter" data-filter="i_owe" aria-pressed="${filter === 'i_owe'}">
            I owe <span class="dm-fchip-cnt">${totals.iOweCount}</span>
          </button>
          <button type="button" class="dm-fchip ${filter === 'settled' ? 'on' : ''}" data-action="set-debt-filter" data-filter="settled" aria-pressed="${filter === 'settled'}">
            Settled ${totals.settledCount > 0 ? `<span class="dm-fchip-cnt">${totals.settledCount}</span>` : ''}
          </button>
        </div>

        ${filtered.length === 0 ? `
          <div class="dm-empty">${esc(emptyText)}</div>
        ` : `
          <div class="dm-list">
            ${filtered.map(({ person, stats, idx }) => {
              const isSettled = stats.net === 0;
              const isOweMe = stats.net > 0;
              const amtCls = isSettled ? 'zero' : (isOweMe ? 'pos' : 'neg');
              const dirLbl = isSettled ? 'All settled' : (isOweMe ? 'Owes you' : 'You owe');
              const recCount = (person.entries || []).length;
              const recLbl = recCount === 1 ? '1 record' : `${recCount} records`;
              const subText = `${person.phone ? esc(person.phone) : 'Manual entry'} · ${recLbl}`;
              const col = dmAvatarColor(person, idx);
              const ini = dmInitials(person.name);
              return `
                <div class="dm-person-card">
                  <div class="dm-person-head" data-action="open-debt-history" data-id="${esc(person.id)}">
                    <div class="dm-sg dm-avatar" style="background:${col}">${esc(ini)}</div>
                    <div class="dm-person-info">
                      <div class="dm-person-name">${esc(person.name)}</div>
                      <div class="dm-person-sub">${subText}</div>
                    </div>
                    <div class="dm-person-amt-col">
                      <div class="dm-sg dm-person-amt ${amtCls}">${isSettled ? '₹0' : formatINR(stats.remaining)}</div>
                      <div class="dm-person-dir">${dirLbl}</div>
                    </div>
                  </div>
                  <div>
                    <div class="dm-prog-meta">
                      <span>Settled ${formatINR(stats.settled)} of ${formatINR(stats.principal)}</span>
                      <span class="dm-prog-pct">${stats.pct}%</span>
                    </div>
                    <div class="dm-prog-track">
                      <div class="dm-prog-fill ${isSettled ? 'settled' : ''}" style="width:${stats.pct}%"></div>
                    </div>
                  </div>
                  <div class="dm-card-actions">
                    ${!isSettled ? `<button type="button" class="dm-btn pri" style="flex:1.2" data-action="open-settle-debt" data-id="${esc(person.id)}">${dmSvg('check', 16)}<span>Settle</span></button>` : ''}
                    <button type="button" class="dm-btn" style="flex:1" data-action="open-add-debt" data-id="${esc(person.id)}">${dmSvg('plus', 16)}<span>Entry</span></button>
                    <button type="button" class="dm-btn" style="flex:1" data-action="open-debt-history" data-id="${esc(person.id)}">${dmSvg('clock', 16)}<span>History</span></button>
                  </div>
                </div>
              `;
            }).join('')}
          </div>
        `}
      `}

      <button type="button" class="dm-fab" data-action="open-add-debt">
        ${dmSvg('plus', 20)}<span>Add record</span>
      </button>
    </div>
  `;
}
