

/* ---------------- Debt Manager View ---------------- */

export function renderDebtView() {
  const debtOn = store.isDebtInExpenseTrackerEnabled();
  const people = store.data.debtManager || [];
  const totals = store.getDebtGlobalTotals();
  const q = (store.debtSearch || '').trim().toLowerCase();
  const filter = store.debtFilter || 'all';

  const filtered = people
    .map((p) => ({ person: p, stats: store.getDebtPersonStats(p) }))
    .filter(({ person, stats }) => {
      if (filter === 'owe_me' && stats.net <= 0) return false;
      if (filter === 'i_owe' && stats.net >= 0) return false;
      if (filter === 'settled' && stats.net !== 0) return false;
      if (q && !(person.name + ' ' + (person.phone || '')).toLowerCase().includes(q)) return false;
      return true;
    })
    .sort((a, b) => Math.abs(b.stats.net) - Math.abs(a.stats.net));

  const netSign = totals.net > 0 ? '+' : totals.net < 0 ? '-' : '';
  const netColor = totals.net > 0 ? 'var(--success)' : totals.net < 0 ? 'var(--error)' : 'var(--text-primary)';

  return `
    <div class="card">
      <div class="card-header">
        <div>
          <h2 class="card-title">Debt Manager (Lend &amp; Borrow)</h2>
          <div class="card-sub">
            ${debtOn
              ? '<strong>Included in Expense Tracker:</strong> Lent &amp; borrowed entries also count in monthly balance and Home.'
              : '<strong>Isolated Mode:</strong> Excluded from monthly balance, Home, and Activity.'}
          </div>
        </div>
        <div style="display:flex; gap:8px; flex-wrap:wrap;">
          <button type="button" class="stmt-toggle-chip ${debtOn ? 'active' : 'ignore-active'}" data-action="toggle-debt-in-tracker">
            ${debtOn ? 'Expense Tracker: ON' : 'Expense Tracker: OFF'}
          </button>
          <button type="button" class="btn btn-secondary" data-action="import-debt-json">Import JSON</button>
          <button type="button" class="btn btn-secondary" data-action="export-debt-json">Export JSON</button>
          <button type="button" class="btn btn-primary" data-action="open-add-debt">+ Add Record</button>
        </div>
      </div>

      <div class="lent-grid" style="grid-template-columns:repeat(auto-fit, minmax(170px, 1fr)); margin-top:8px;">
        <div class="lent-card">
          <div class="lent-top"><span>Net Position</span></div>
          <div class="lent-val" style="color:${netColor}">${netSign}${formatINR(Math.abs(totals.net))}</div>
        </div>
        <div class="lent-card">
          <div class="lent-top"><span>I Gave (To Receive)</span><span style="color:var(--success)">${totals.oweMeCount}</span></div>
          <div class="lent-val" style="color:var(--success)">${formatINR(totals.toReceive)}</div>
        </div>
        <div class="lent-card">
          <div class="lent-top"><span>I Borrowed (To Pay)</span><span style="color:var(--error)">${totals.iOweCount}</span></div>
          <div class="lent-val" style="color:var(--error)">${formatINR(totals.toPay)}</div>
        </div>
      </div>
    </div>

    <div class="card">
      <div style="display:flex; gap:10px; flex-wrap:wrap; align-items:center; justify-content:space-between; margin-bottom:14px;">
        <input type="search" class="input" id="debtSearchInput" style="max-width:300px;" placeholder="Search person or phone…" value="${esc(store.debtSearch || '')}" />
        <div style="display:flex; gap:6px; flex-wrap:wrap;">
          <button type="button" class="chip ${filter === 'all' ? 'active' : ''}" data-action="set-debt-filter" data-filter="all">All (${people.length})</button>
          <button type="button" class="chip ${filter === 'owe_me' ? 'active' : ''}" data-action="set-debt-filter" data-filter="owe_me">Owe me (${totals.oweMeCount})</button>
          <button type="button" class="chip ${filter === 'i_owe' ? 'active' : ''}" data-action="set-debt-filter" data-filter="i_owe">I owe (${totals.iOweCount})</button>
          <button type="button" class="chip ${filter === 'settled' ? 'active' : ''}" data-action="set-debt-filter" data-filter="settled">Settled (${totals.settledCount})</button>
        </div>
      </div>

      ${filtered.length === 0 ? `
        <div style="text-align:center; padding:32px 16px; color:var(--text-secondary);">
          No lend or borrow records yet. Click <strong>+ Add Record</strong> or <strong>Import JSON</strong>.
        </div>
      ` : `
        <div style="display:flex; flex-direction:column; gap:10px;">
          ${filtered.map(({ person, stats }) => {
            const isSettled = stats.net === 0;
            const isOweMe = stats.net > 0;
            const amtColor = isSettled ? 'var(--text-secondary)' : (isOweMe ? 'var(--success)' : 'var(--error)');
            const dirLbl = isSettled ? 'All settled' : (isOweMe ? 'Owes you' : 'You owe');
            return `
              <div style="padding:14px; border-radius:14px; border:1px solid var(--border-subtle); background:var(--surface-secondary);">
                <div style="display:flex; justify-content:space-between; align-items:center; gap:12px; flex-wrap:wrap;">
                  <div>
                    <strong style="font-size:15px;">${esc(person.name)}</strong>
                    <div style="font-size:12px; color:var(--text-secondary);">${esc(person.phone || 'Manual entry')} • ${(person.entries || []).length} records • Settled ${stats.pct}%</div>
                  </div>
                  <div style="text-align:right;">
                    <div style="font-size:16px; font-weight:800; color:${amtColor};">${isSettled ? '₹0' : formatINR(stats.remaining)}</div>
                    <div style="font-size:11.5px; color:var(--text-secondary);">${dirLbl}</div>
                  </div>
                </div>
                <div style="display:flex; gap:8px; margin-top:10px; flex-wrap:wrap;">
                  ${!isSettled ? `<button type="button" class="btn btn-primary" data-action="open-settle-debt" data-id="${esc(person.id)}">Settle (Partial / Full)</button>` : ''}
                  <button type="button" class="btn btn-secondary" data-action="open-add-debt" data-id="${esc(person.id)}">+ Gave / Borrowed</button>
                  <button type="button" class="btn btn-secondary" data-action="open-debt-history" data-id="${esc(person.id)}">History</button>
                </div>
              </div>
            `;
          }).join('')}
        </div>
      `}
    </div>
  `;
}
