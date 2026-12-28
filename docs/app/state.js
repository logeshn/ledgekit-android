import { recordLocalFieldChanges } from './sync-merge.js';
/**
 * LedgeKit Local-First Store, Analytics Engine, Ask LedgeKit Query Engine,
 * and Statement Importer with Same-Day Exact / ±₹10 Match Detection.
 */

const LS_SNAPSHOT_KEY = 'ledgekit_web_local_snapshot_v1';
const LS_THEME_KEY = 'ledgekit_web_theme';
const LS_INCOME_ENABLED_KEY = 'ledgekit_income_tracking_enabled';
const LS_DEBT_IN_TRACKER_KEY = 'ledgekit_debt_in_expense_tracker';

export const CATEGORY_EMOJI = {
  food: '🍽️', dining: '🍽️', dinner: '🍛', lunch: '🍱', breakfast: '🥞',
  snacks: '🍪', coffee: '☕', tea: '🍵', sweets: '🍰', groceries: '🛒',
  transport: '🚆', transportation: '🚆', train: '🚄', fuel: '⛽', petrol: '⛽',
  bike: '🛵', metro: '🚇', cab: '🚕', rent: '🏠', housing: '🏠',
  shopping: '🛍️', electronics: '📱', accessories: '⌚', dress: '👕',
  utilities: '⚡', electricity: '⚡', internet: '🌐', mobile: '📶',
  health: '🏥', medical: '💊', gym: '🏋️', entertainment: '🎬', movies: '🎬',
  salary: '💰', income: '💵', cashback: '🎁', business: '🏪', kulfi: '🍦',
  education: '📚', travel: '✈️', bills: '🧾', transfer: '⇄', other: '🏷️'
};

export function iconForCategory(cat) {
  if (!cat) return '🏷️';
  const key = (cat.iconKey || cat.name || '').toLowerCase();
  if (/\p{Emoji}/u.test(cat.iconKey || '') && !/^[a-z0-9_ -]+$/i.test(cat.iconKey || '')) {
    return cat.iconKey;
  }
  for (const [k, emoji] of Object.entries(CATEGORY_EMOJI)) {
    if (key.includes(k)) return emoji;
  }
  return '🏷️';
}

export function formatINR(paise, symbol = '₹', showSign = false) {
  const num = Number(paise || 0) / 100;
  const abs = Math.abs(num);
  const formatted = new Intl.NumberFormat('en-IN', {
    minimumFractionDigits: abs % 1 === 0 ? 0 : 2,
    maximumFractionDigits: 2
  }).format(abs);
  if (showSign) {
    return (num < 0 ? '-' : num > 0 ? '+' : '') + symbol + formatted;
  }
  return (num < 0 ? '-' : '') + symbol + formatted;
}

export function formatDateShort(ms) {
  return new Date(ms).toLocaleDateString('en-IN', {
    day: '2-digit', month: 'short', year: 'numeric'
  });
}

export function formatDateTime(ms) {
  return new Date(ms).toLocaleString('en-IN', {
    day: '2-digit', month: 'short', year: 'numeric',
    hour: '2-digit', minute: '2-digit', hour12: true
  });
}

export function localDayKey(ms) {
  const d = new Date(ms);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

export function extractTags(note) {
  if (!note) return [];
  const matches = note.match(/#([a-zA-Z0-9_]+)/g) || [];
  return [...new Set(matches.map((m) => m.slice(1).toLowerCase()))];
}

export function normalizeSnapshot(raw) {
  const src = raw && typeof raw === 'object' ? raw : {};
  const wallets = (src.wallets || []).map((w, idx) => ({
    id: Number(w.id ?? idx + 1),
    name: String(w.name || `Account ${idx + 1}`),
    currencySymbol: w.currencySymbol || '₹',
    initialBalancePaise: Number(
      w.initialBalancePaise ?? Math.round(Number(w.initialBalance || 0) * 100)
    ),
    colorHex: w.colorHex ?? 0xFF2F66E8
  }));
  const categories = (src.categories || []).map((c, idx) => ({
    id: Number(c.id ?? idx + 1),
    name: String(c.name || 'Other'),
    parentCategoryId: c.parentCategoryId != null ? Number(c.parentCategoryId) : null,
    iconKey: c.iconKey || c.name || 'other',
    colorHex: c.colorHex ?? 0xFF2F66E8,
    isIncome: Boolean(c.isIncome)
  }));
  const transactions = (src.transactions || []).map((t, idx) => ({
    id: Number(t.id ?? idx + 1),
    walletId: Number(t.walletId ?? wallets[0]?.id ?? 1),
    toWalletId: t.toWalletId != null ? Number(t.toWalletId) : null,
    categoryId: Number(t.categoryId ?? categories[0]?.id ?? 1),
    title: String(t.title || 'Untitled'),
    note: String(t.note || ''),
    amountPaise: Math.abs(
      Number(t.amountPaise ?? Math.round(Math.abs(Number(t.amount || 0)) * 100))
    ),
    type: String(t.type || 'EXPENSE').toUpperCase(),
    dateMillis: Number(t.dateMillis || Date.now()),
    isPaid: t.isPaid !== false,
    isRecurring: Boolean(t.isRecurring),
    recurringDays: Number(t.recurringDays || 0),
    sourceOrderId: t.sourceOrderId || null,
    recurringAnchorDay: t.recurringAnchorDay ?? null
  }));
  const budgets = (src.budgets || []).map((b, idx) => ({
    id: Number(b.id ?? idx + 1),
    name: String(b.name || 'Monthly Budget'),
    limitAmountPaise: Number(
      b.limitAmountPaise ?? Math.round(Number(b.limitAmount || 0) * 100)
    ),
    categoryId: b.categoryId != null ? Number(b.categoryId) : null,
    walletId: b.walletId != null ? Number(b.walletId) : null,
    periodDays: Number(b.periodDays || 30),
    colorHex: b.colorHex ?? 0xFF2F66E8
  }));
  const goals = (src.goals || []).map((g, idx) => ({
    id: Number(g.id ?? idx + 1),
    name: String(g.name || 'Goal'),
    targetAmountPaise: Number(
      g.targetAmountPaise ?? Math.round(Number(g.targetAmount || 0) * 100)
    ),
    savedAmountPaise: Number(
      g.savedAmountPaise ?? Math.round(Number(g.savedAmount || 0) * 100)
    ),
    colorHex: g.colorHex ?? 0xFF16A34A
  }));

  return {
    app: 'LedgeKit',
    version: 4,
    schemaVersion: 11,
    exportedAt: Number(src.exportedAt || Date.now()),
    wallets,
    categories,
    transactions,
    budgets,
    goals,
    associatedTitles: Array.isArray(src.associatedTitles) ? src.associatedTitles : [],
    vaultOrders: Array.isArray(src.vaultOrders) ? src.vaultOrders : [],
    weightTracker: src.weightTracker || { heightCm: 172, targetKg: 70, entries: [] },
    recurringBills: Array.isArray(src.recurringBills) ? src.recurringBills : [],
    splitBills: Array.isArray(src.splitBills) ? src.splitBills : [],
    mileage: src.mileage || { vehicles: [], logs: [] },
    businessKhataInventory: src.businessKhataInventory || { khataEntries: [], inventoryItems: [] },
    debtManager: Array.isArray(src.debtManager) ? src.debtManager : []
  };
}

export function serializeBackupJson(data) {
  const payload = {
    app: 'LedgeKit',
    version: 4,
    schemaVersion: 11,
    exportedAt: Date.now(),
    wallets: data.wallets.map((w) => ({
      ...w,
      initialBalance: Number((w.initialBalancePaise / 100).toFixed(2))
    })),
    categories: data.categories,
    transactions: data.transactions.map((t) => ({
      ...t,
      amount: Number((t.amountPaise / 100).toFixed(2))
    })),
    budgets: data.budgets.map((b) => ({
      ...b,
      limitAmount: Number((b.limitAmountPaise / 100).toFixed(2))
    })),
    goals: data.goals.map((g) => ({
      ...g,
      targetAmount: Number((g.targetAmountPaise / 100).toFixed(2)),
      savedAmount: Number((g.savedAmountPaise / 100).toFixed(2))
    })),
    associatedTitles: data.associatedTitles,
    vaultOrders: data.vaultOrders,
    weightTracker: data.weightTracker,
    recurringBills: data.recurringBills,
    splitBills: data.splitBills,
    mileage: data.mileage,
    businessKhataInventory: data.businessKhataInventory,
    debtManager: data.debtManager || []
  };
  return JSON.stringify(payload, null, 2);
}

/* ---------------- Reactive App Store ---------------- */

class LedgeKitStore {
  constructor() {
    this.listeners = new Set();
    this.route = 'home';
    this.selectedWalletId = 'all';
    this.homeCategoryId = 'all';
    this.homeTag = 'all';
    this.homeSort = 'newest'; // newest | oldest | high | low
    this.activityPeriod = 'monthly'; // daily | weekly | monthly | yearly | all
    this.activitySelectedDay = localDayKey(Date.now());
    this.activityCategoryId = 'all';
    this.activitySearch = '';
    this.insightsRange = 'this_month'; // this_month | last_month | 3_months | this_year | all
    this.insightsTab = 'overview'; // overview | trends | items | ov_items
    this.expandedTreeIds = new Set();
    this.orderVaultPlatform = 'all';
    this.orderVaultSearch = '';
    this.orderVaultTab = 'orders'; // orders | insights
    this.debtFilter = 'all'; // all | owe_me | i_owe | settled
    this.debtSearch = '';
    this.importCandidates = [];
    this.importMeta = {
      sourceLabel: '',
      fileName: '',
      filter: 'ALL', // ALL | NEW | EXPENSE | INCOME | DUPLICATES
      ignoreIncome: false,
      ignoreExpense: false,
      showPasteBox: false,
      pendingFile: null
    };

    // Drive session state (in-memory token only, zero server)
    this.drive = {
      connected: false,
      accessToken: null,
      email: '',
      name: '',
      lastSyncMillis: 0,
      dirty: false,
      passphrase: '',
      encryptedRemote: false,
      dataSource: 'empty' // empty | local | demo | drive
    };

    this.data = this.loadLocalCache() || normalizeSnapshot({});
    if (this.data.transactions.length > 0 || this.data.wallets.length > 0) {
      this.drive.dataSource = 'local';
    }
  }

  subscribe(fn) {
    this.listeners.add(fn);
    return () => this.listeners.delete(fn);
  }

  notify() {
    this.listeners.forEach((fn) => fn(this));
  }

  loadLocalCache() {
    try {
      const raw = localStorage.getItem(LS_SNAPSHOT_KEY);
      return raw ? normalizeSnapshot(JSON.parse(raw)) : null;
    } catch {
      return null;
    }
  }

  persistLocal(markDirty = true) {
    if (markDirty) {
      this.drive.dirty = true;
      try {
        recordLocalFieldChanges(this.data);
      } catch {
        // Non-fatal clock tracking error
      }
    }
    try {
      localStorage.setItem(LS_SNAPSHOT_KEY, JSON.stringify(this.data));
    } catch {
      // Ignore quota errors on very large datasets
    }
    this.notify();
  }

  clearLocalData() {
    try {
      localStorage.removeItem(LS_SNAPSHOT_KEY);
      localStorage.removeItem('ledgekit_web_snapshot_v1');
    } catch {}
    this.data = normalizeSnapshot({});
    this.drive.dataSource = 'empty';
    this.drive.dirty = false;
    this.selectedWalletId = 'all';
    this.homeCategoryId = 'all';
    this.homeTag = 'all';
    this.notify();
  }

  replaceData(newRaw, source = 'drive') {
    this.data = normalizeSnapshot(newRaw);
    this.drive.dataSource = source;
    this.drive.dirty = source === 'local';
    if (source === 'drive') this.drive.lastSyncMillis = Date.now();
    this.selectedWalletId = 'all';
    try {
      localStorage.setItem(LS_SNAPSHOT_KEY, JSON.stringify(this.data));
    } catch {}
    this.notify();
  }

  setRoute(route, syncHash = true) {
    this.route = route;
    if (syncHash && typeof window !== 'undefined' && window.location.hash !== `#${route}`) {
      try { window.location.hash = `#${route}`; } catch {}
    }
    this.notify();
    const mv = document.getElementById('mainView');
    if (mv) mv.scrollTop = 0;
    window.scrollTo({ top: 0, behavior: 'instant' });
  }

  getTheme() {
    return localStorage.getItem(LS_THEME_KEY) || 'light';
  }

  toggleTheme() {
    const next = this.getTheme() === 'dark' ? 'light' : 'dark';
    localStorage.setItem(LS_THEME_KEY, next);
    document.documentElement.setAttribute('data-theme', next);
    this.notify();
  }

  isIncomeTrackingEnabled() {
    const raw = localStorage.getItem(LS_INCOME_ENABLED_KEY);
    return raw === null ? true : raw === 'true';
  }

  setIncomeTrackingEnabled(enabled) {
    localStorage.setItem(LS_INCOME_ENABLED_KEY, enabled ? 'true' : 'false');
    if (!enabled) {
      this.importMeta.ignoreIncome = true;
      if (this.importMeta.filter === 'INCOME') this.importMeta.filter = 'ALL';
      this.importCandidates = (this.importCandidates || []).map((c) =>
        c.type === 'INCOME' ? { ...c, selected: false } : c
      );
    } else {
      this.importMeta.ignoreIncome = false;
    }
    this.notify();
  }

  isDebtInExpenseTrackerEnabled() {
    return localStorage.getItem(LS_DEBT_IN_TRACKER_KEY) === 'true';
  }

  setDebtInExpenseTrackerEnabled(enabled) {
    localStorage.setItem(LS_DEBT_IN_TRACKER_KEY, enabled ? 'true' : 'false');
    this.notify();
  }

  getDebtPersonStats(person) {
    let totalGave = 0;
    let totalBorrowed = 0;
    let settledReceived = 0;
    let settledPaid = 0;
    (person.entries || []).forEach((e) => {
      const amt = Number(e.amountPaise || 0);
      if (e.kind === 'GAVE') totalGave += amt;
      else if (e.kind === 'BORROWED') totalBorrowed += amt;
      else if (e.kind === 'SETTLE_RECEIVED') settledReceived += amt;
      else if (e.kind === 'SETTLE_PAID') settledPaid += amt;
    });
    const net = (totalGave - settledReceived) - (totalBorrowed - settledPaid);
    const remaining = Math.abs(net);
    const netPrincipal = Math.abs(totalGave - totalBorrowed);
    const principal = netPrincipal > 0 ? netPrincipal : Math.max(totalGave, totalBorrowed);
    const settled = Math.min(principal, Math.max(0, principal - remaining));
    const pct = principal > 0 ? Math.min(100, Math.floor((settled * 100) / principal)) : 100;
    return { totalGave, totalBorrowed, settledReceived, settledPaid, net, remaining, principal, settled, pct };
  }

  getDebtGlobalTotals() {
    let toReceive = 0;
    let toPay = 0;
    let oweMeCount = 0;
    let iOweCount = 0;
    let settledCount = 0;
    (this.data.debtManager || []).forEach((p) => {
      const s = this.getDebtPersonStats(p);
      if (s.net > 0) { toReceive += s.net; oweMeCount++; }
      else if (s.net < 0) { toPay += Math.abs(s.net); iOweCount++; }
      else settledCount++;
    });
    return { toReceive, toPay, net: toReceive - toPay, oweMeCount, iOweCount, settledCount };
  }

  addDebtRecord({ personId = null, name, phone = '', kind = 'GAVE', amountPaise, note = '', dateMillis = Date.now(), walletId = null }) {
    const cleanName = String(name || '').trim();
    const amt = Math.round(Number(amountPaise || 0));
    if (!cleanName || amt <= 0) return;
    if (!Array.isArray(this.data.debtManager)) this.data.debtManager = [];
    const colors = [0xFF2563EB, 0xFF059669, 0xFF7C3AED, 0xFFD97706, 0xFFDB2777, 0xFF0891B2];
    const entry = {
      id: `de_${Date.now()}_${Math.floor(Math.random() * 1000)}`,
      kind,
      amountPaise: amt,
      note: String(note || '').trim(),
      dateMillis: Number(dateMillis || Date.now()),
      linkedWalletId: walletId ? Number(walletId) : null
    };
    let person = this.data.debtManager.find((p) => (personId && p.id === personId) || p.name.toLowerCase() === cleanName.toLowerCase());
    if (person) {
      if (!person.phone && phone) person.phone = String(phone).trim();
      person.entries = [entry, ...(person.entries || [])];
    } else {
      person = {
        id: `dp_${Date.now()}`,
        name: cleanName,
        phone: String(phone || '').trim(),
        fromContacts: false,
        colorHex: colors[this.data.debtManager.length % colors.length],
        entries: [entry]
      };
      this.data.debtManager.unshift(person);
    }
    if (this.isDebtInExpenseTrackerEnabled() && walletId) {
      const cat = this.data.categories.find((c) => !c.isIncome) || this.data.categories[0];
      this.saveTransaction({
        walletId: Number(walletId),
        categoryId: cat ? cat.id : 1,
        title: `${kind === 'GAVE' ? 'Lent to' : 'Borrowed from'} ${person.name}`,
        note: entry.note || `[Loan: ${person.name}]`,
        amountPaise: amt,
        type: kind === 'GAVE' ? 'LENT' : 'BORROWED',
        dateMillis: entry.dateMillis,
        isPaid: true
      });
      return;
    }
    this.persistLocal(true);
  }

  settleDebtPerson(personId, amountPaise, note = '', dateMillis = Date.now()) {
    const person = (this.data.debtManager || []).find((p) => p.id === personId);
    if (!person) return;
    const stats = this.getDebtPersonStats(person);
    if (stats.net === 0) return;
    const amt = Math.min(stats.remaining, Math.round(Number(amountPaise || 0)));
    if (amt <= 0) return;
    const kind = stats.net > 0 ? 'SETTLE_RECEIVED' : 'SETTLE_PAID';
    const defNote = amt >= stats.remaining ? 'Full settlement' : 'Partial settlement';
    person.entries = [{
      id: `de_${Date.now()}_${Math.floor(Math.random() * 1000)}`,
      kind,
      amountPaise: amt,
      note: String(note || '').trim() || defNote,
      dateMillis: Number(dateMillis || Date.now())
    }, ...(person.entries || [])];
    this.persistLocal(true);
  }

  importDebtPeople(rawPayload, replace = false) {
    const incoming = Array.isArray(rawPayload)
      ? rawPayload
      : (Array.isArray(rawPayload?.debtManager)
        ? rawPayload.debtManager
        : (Array.isArray(rawPayload?.people) ? rawPayload.people : []));
    if (!incoming.length) return { peopleCount: 0, entryCount: 0 };
    const validKinds = new Set(['GAVE', 'BORROWED', 'SETTLE_RECEIVED', 'SETTLE_PAID']);
    const colors = [0xFF2563EB, 0xFF059669, 0xFF7C3AED, 0xFFD97706, 0xFFDB2777, 0xFF0891B2];
    const cleanIncoming = [];
    let entryCount = 0;
    incoming.forEach((p, idx) => {
      const name = String(p?.name || '').trim();
      if (!name) return;
      const entries = (Array.isArray(p.entries) ? p.entries : [])
        .map((e, eIdx) => {
          const kind = validKinds.has(e?.kind) ? e.kind : 'GAVE';
          const amountPaise = Math.round(Number(e?.amountPaise || 0));
          if (amountPaise <= 0) return null;
          return {
            id: String(e?.id || `de_imp_${Date.now()}_${idx}_${eIdx}`),
            kind,
            amountPaise,
            note: String(e?.note || '').trim(),
            dateMillis: Number(e?.dateMillis || Date.now()),
            linkedWalletId: e?.linkedWalletId ? Number(e.linkedWalletId) : null
          };
        })
        .filter(Boolean);
      entryCount += entries.length;
      cleanIncoming.push({
        id: String(p?.id || `dp_imp_${Date.now()}_${idx}`),
        name,
        phone: String(p?.phone || '').trim(),
        fromContacts: Boolean(p?.fromContacts),
        colorHex: Number(p?.colorHex || colors[idx % colors.length]),
        entries
      });
    });

    if (replace || !Array.isArray(this.data.debtManager)) {
      this.data.debtManager = cleanIncoming;
    } else {
      const byName = new Map();
      this.data.debtManager.forEach((p) => byName.set(p.name.toLowerCase(), { ...p, entries: [...(p.entries || [])] }));
      cleanIncoming.forEach((inc) => {
        const key = inc.name.toLowerCase();
        const existing = byName.get(key);
        if (!existing) {
          byName.set(key, inc);
        } else {
          if (!existing.phone && inc.phone) existing.phone = inc.phone;
          const byId = new Map(existing.entries.map((e) => [e.id, e]));
          inc.entries.forEach((e) => {
            byId.set(e.id, e);
          });
          existing.entries = Array.from(byId.values());
          existing.entries.sort((a, b) => (b.dateMillis || 0) - (a.dateMillis || 0));
        }
      });
      this.data.debtManager = Array.from(byName.values());
    }
    this.persistLocal(true);
    return { peopleCount: cleanIncoming.length, entryCount };
  }

  deleteDebtEntry(personId, entryId) {
    const list = this.data.debtManager || [];
    const idx = list.findIndex((p) => p.id === personId);
    if (idx < 0) return;
    list[idx].entries = (list[idx].entries || []).filter((e) => e.id !== entryId);
    if (list[idx].entries.length === 0) list.splice(idx, 1);
    this.persistLocal(true);
  }

  getWalletSpentPaise(walletId, includeFuture = false) {
    const now = Date.now();
    return this.data.transactions.reduce((acc, tx) => {
      if (!includeFuture && tx.dateMillis > now) return acc;
      if (tx.type === 'EXPENSE' && (walletId === 'all' || Number(tx.walletId) === Number(walletId))) {
        return acc + tx.amountPaise;
      }
      return acc;
    }, 0);
  }

  /* ---- Derived Ledger Helpers ---- */

  getWalletMap() {
    return new Map(this.data.wallets.map((w) => [w.id, w]));
  }

  getCategoryMap() {
    return new Map(this.data.categories.map((c) => [c.id, c]));
  }

  getCategoryDisplay(catId) {
    const map = this.getCategoryMap();
    const c = map.get(Number(catId));
    if (!c) return 'Uncategorized';
    const parent = c.parentCategoryId ? map.get(c.parentCategoryId) : null;
    return parent ? `${parent.name} › ${c.name}` : c.name;
  }

  getWalletBalancePaise(walletId, includeFuture = false) {
    const w = this.data.wallets.find((x) => x.id === walletId);
    const now = Date.now();
    let bal = w ? w.initialBalancePaise : 0;
    for (const tx of this.data.transactions) {
      if (!includeFuture && tx.dateMillis > now) continue;
      const debtOn = this.isDebtInExpenseTrackerEnabled();
      if (tx.type === 'INCOME' && tx.walletId === walletId) bal += tx.amountPaise;
      else if (tx.type === 'EXPENSE' && tx.walletId === walletId) bal -= tx.amountPaise;
      else if (debtOn && tx.type === 'BORROWED' && tx.walletId === walletId) bal += tx.amountPaise;
      else if (debtOn && tx.type === 'LENT' && tx.walletId === walletId) bal -= tx.amountPaise;
      else if (tx.type === 'TRANSFER') {
        if (tx.walletId === walletId) bal -= tx.amountPaise;
        if (tx.toWalletId === walletId) bal += tx.amountPaise;
      }
    }
    return bal;
  }

  getLentBorrowedTotals() {
    const khata = this.data.businessKhataInventory?.khataEntries || [];
    let lent = 0;
    let borrowed = 0;
    for (const k of khata) {
      const amt = Number(k.amountPaise || 0);
      const kind = String(k.type || k.direction || '').toUpperCase();
      if (kind.includes('LENT') || kind.includes('RECEIVE') || kind.includes('CREDIT')) lent += amt;
      else if (kind.includes('BORROW') || kind.includes('PAY') || kind.includes('DEBT')) borrowed += amt;
    }
    return { lent, borrowed };
  }

  getTotalBalancePaise() {
    return this.data.wallets.reduce((acc, w) => acc + this.getWalletBalancePaise(w.id), 0);
  }

  getFilteredTransactions(walletId = this.selectedWalletId) {
    const incOn = this.isIncomeTrackingEnabled();
    const debtOn = this.isDebtInExpenseTrackerEnabled();
    return this.data.transactions
      .filter((t) => {
        if (!incOn && t.type === 'INCOME') return false;
        if (!debtOn && (t.type === 'LENT' || t.type === 'BORROWED')) return false;
        return walletId === 'all' || t.walletId === Number(walletId) || t.toWalletId === Number(walletId);
      })
      .sort((a, b) => b.dateMillis - a.dateMillis);
  }

  getNextId(list) {
    return list.reduce((m, x) => Math.max(m, Number(x.id || 0)), 0) + 1;
  }

  /* ---- CRUD Mutations ---- */

  saveTransaction(tx) {
    const list = [...this.data.transactions];
    if (tx.id) {
      const idx = list.findIndex((x) => x.id === tx.id);
      if (idx >= 0) list[idx] = { ...list[idx], ...tx };
      else list.push(tx);
    } else {
      list.push({ ...tx, id: this.getNextId(list) });
    }
    this.data.transactions = list;
    this.persistLocal(true);
  }

  deleteTransaction(id) {
    this.data.transactions = this.data.transactions.filter((t) => t.id !== Number(id));
    this.persistLocal(true);
  }

  saveWallet(wallet) {
    const list = [...this.data.wallets];
    if (wallet.id) {
      const idx = list.findIndex((w) => w.id === wallet.id);
      if (idx >= 0) list[idx] = { ...list[idx], ...wallet };
    } else {
      list.push({ ...wallet, id: this.getNextId(list), currencySymbol: '₹', colorHex: 0xFF2F66E8 });
    }
    this.data.wallets = list;
    this.persistLocal(true);
  }

  deleteWallet(id) {
    this.data.wallets = this.data.wallets.filter((w) => w.id !== Number(id));
    this.persistLocal(true);
  }

  saveCategory(cat) {
    const list = [...this.data.categories];
    if (cat.id) {
      const idx = list.findIndex((c) => c.id === cat.id);
      if (idx >= 0) list[idx] = { ...list[idx], ...cat };
    } else {
      list.push({ ...cat, id: this.getNextId(list), colorHex: 0xFF2F66E8 });
    }
    this.data.categories = list;
    this.persistLocal(true);
  }

  saveBudget(budget) {
    const list = [...this.data.budgets];
    if (budget.id) {
      const idx = list.findIndex((b) => b.id === budget.id);
      if (idx >= 0) list[idx] = { ...list[idx], ...budget };
    } else {
      list.push({ ...budget, id: this.getNextId(list), colorHex: 0xFF2F66E8 });
    }
    this.data.budgets = list;
    this.persistLocal(true);
  }

  deleteBudget(id) {
    this.data.budgets = this.data.budgets.filter((b) => b.id !== Number(id));
    this.persistLocal(true);
  }

  saveGoal(goal) {
    const list = [...this.data.goals];
    if (goal.id) {
      const idx = list.findIndex((g) => g.id === goal.id);
      if (idx >= 0) list[idx] = { ...list[idx], ...goal };
    } else {
      list.push({ ...goal, id: this.getNextId(list), colorHex: 0xFF16A34A });
    }
    this.data.goals = list;
    this.persistLocal(true);
  }

  contributeToGoal(id, deltaPaise) {
    const targetId = Number(id);
    const add = Number(deltaPaise || 0);
    if (!add) return;
    this.data.goals = this.data.goals.map((g) =>
      g.id === targetId
        ? { ...g, savedAmountPaise: Math.max(0, Number(g.savedAmountPaise || 0) + add) }
        : g
    );
    this.persistLocal(true);
  }

  deleteGoal(id) {
    this.data.goals = this.data.goals.filter((g) => g.id !== Number(id));
    this.persistLocal(true);
  }

  updateWeightProfile(heightCm, targetKg) {
    this.data.weightTracker = {
      ...(this.data.weightTracker || { entries: [] }),
      heightCm: Number(heightCm),
      targetKg: Number(targetKg)
    };
    this.persistLocal(true);
  }

  addWeightEntry(weightKg, note = '') {
    const entries = [...(this.data.weightTracker?.entries || [])];
    entries.unshift({ id: Date.now(), dateMillis: Date.now(), weightKg: Number(weightKg), note });
    this.data.weightTracker = { ...(this.data.weightTracker || { heightCm: 172, targetKg: 70 }), entries };
    this.persistLocal(true);
  }

  deleteWeightEntry(id) {
    const entries = (this.data.weightTracker?.entries || []).filter((e) => String(e.id) !== String(id));
    this.data.weightTracker = { ...(this.data.weightTracker || { heightCm: 172, targetKg: 70 }), entries };
    this.persistLocal(true);
  }

  addFuelLog(odometerKm, liters, costPaise, vehicleName = 'Primary Vehicle') {
    const logs = [...(this.data.mileage?.logs || [])];
    logs.unshift({ id: Date.now(), dateMillis: Date.now(), odometerKm: Number(odometerKm), liters: Number(liters), costPaise: Number(costPaise), vehicleName });
    this.data.mileage = { ...(this.data.mileage || { vehicles: [] }), logs };
    this.persistLocal(true);
  }

  deleteFuelLog(id) {
    const logs = (this.data.mileage?.logs || []).filter((l) => String(l.id) !== String(id));
    this.data.mileage = { ...(this.data.mileage || { vehicles: [] }), logs };
    this.persistLocal(true);
  }

  addRecurringBill(bill) {
    const list = [...(this.data.recurringBills || [])];
    list.push({ id: String(Date.now()), ...bill });
    this.data.recurringBills = list;
    this.persistLocal(true);
  }

  deleteRecurringBill(id) {
    this.data.recurringBills = (this.data.recurringBills || []).filter((b) => String(b.id) !== String(id));
    this.persistLocal(true);
  }

  addSplitGroup(name, members) {
    const list = [...(this.data.splitBills || [])];
    list.push({ id: String(Date.now()), name, members, expenses: [] });
    this.data.splitBills = list;
    this.persistLocal(true);
  }

  addSplitExpense(groupId, title, paidBy, amountPaise) {
    this.data.splitBills = (this.data.splitBills || []).map((g) => {
      if (String(g.id) !== String(groupId)) return g;
      return {
        ...g,
        settled: false,
        expenses: [
          { id: String(Date.now()), title, paidBy, amountPaise, dateMillis: Date.now() },
          ...(g.expenses || [])
        ]
      };
    });
    this.persistLocal(true);
  }

  deleteSplitGroup(id) {
    this.data.splitBills = (this.data.splitBills || []).filter((g) => String(g.id) !== String(id));
    this.persistLocal(true);
  }

  settleSplitGroup(id) {
    this.data.splitBills = (this.data.splitBills || []).map((g) =>
      String(g.id) === String(id) ? { ...g, settled: !g.settled } : g
    );
    this.persistLocal(true);
  }

  deleteSplitExpense(groupId, expId) {
    this.data.splitBills = (this.data.splitBills || []).map((g) => {
      if (String(g.id) !== String(groupId)) return g;
      return { ...g, expenses: (g.expenses || []).filter((e) => String(e.id) !== String(expId)) };
    });
    this.persistLocal(true);
  }

  /* ---- Statement Text Parser + Same-Day Exact / ±₹10 Match Reconciler ---- */

  parseStatementAndReconcile(rawText) {
    const lines = rawText.split(/\r?\n/).map((l) => l.trim()).filter(Boolean);
    const parsed = [];
    const amountRe = /(?:₹|rs\.?|inr)\s*([0-9,]+(?:\.[0-9]{1,2})?)/i;
    const refRe = /(?:ref|utr|rrn|txn)[:#\s-]*([a-z0-9]{6,20})/i;
    const dateRe = /(\d{1,2}\s+[A-Za-z]{3,9}\s*,?\s*\d{4}|\d{4}-\d{2}-\d{2}|\d{1,2}\/\d{1,2}\/\d{4})/;

    lines.forEach((line, idx) => {
      const mAmt = line.match(amountRe);
      if (!mAmt) return;
      const amountPaise = Math.round(parseFloat(mAmt[1].replace(/,/g, '')) * 100);
      if (!amountPaise || amountPaise <= 0) return;
      const isIncome = /\b(credited|received|refund|cashback|salary|\+)\b/i.test(line);
      const mRef = line.match(refRe);
      const mDate = line.match(dateRe);
      const parsedDate = mDate ? Date.parse(mDate[1].replace(/,/g, '')) : Date.now();
      const dateMillis = Number.isNaN(parsedDate) ? Date.now() : parsedDate;
      const cleanTitle = line
        .replace(amountRe, '')
        .replace(refRe, '')
        .replace(dateRe, '')
        .replace(/[|•\-–]+/g, ' ')
        .trim()
        .slice(0, 48) || 'UPI / Bank Entry';

      const entryRef = mRef ? mRef[1].toLowerCase() : null;
      const dayKey = localDayKey(dateMillis);
      const type = isIncome ? 'INCOME' : 'EXPENSE';

      // Match strictly on same calendar day within ±₹10 (1000 paise), ignoring distinct refs
      let matchedTx = null;
      let matchStatus = 'NEW';
      let matchReason = '';

      if (entryRef) {
        matchedTx = this.data.transactions.find(
          (t) =>
            (t.sourceOrderId || '').toLowerCase().includes(entryRef) ||
            (t.note || '').toLowerCase().includes(entryRef)
        );
        if (matchedTx) {
          matchStatus = 'DUPLICATE_REFERENCE';
          matchReason = `Matching ref • ${matchedTx.title}`;
        }
      }

      if (!matchedTx) {
        const sameDayNear = this.data.transactions
          .filter((t) => {
            if (t.type !== type) return false;
            if (localDayKey(t.dateMillis) !== dayKey) return false;
            if (Math.abs(t.amountPaise - amountPaise) > 1000) return false;
            if (entryRef) {
              const txRef = (t.note || '').match(refRe)?.[1]?.toLowerCase();
              if (txRef && txRef !== entryRef) return false;
            }
            return true;
          })
          .sort((a, b) => Math.abs(a.amountPaise - amountPaise) - Math.abs(b.amountPaise - amountPaise));

        if (sameDayNear.length > 0) {
          matchedTx = sameDayNear[0];
          const diff = amountPaise - matchedTx.amountPaise;
          matchStatus = 'POSSIBLE_DUPLICATE';
          matchReason =
            diff === 0
              ? `Same day & exact amount • ${matchedTx.title}`
              : `Same day (${diff > 0 ? '+' : '-'}${formatINR(Math.abs(diff))}) • ${matchedTx.title}`;
        }
      }

      parsed.push({
        id: `imp_${Date.now()}_${idx}`,
        title: cleanTitle,
        amountPaise,
        type,
        dateMillis,
        referenceId: mRef ? mRef[1] : '',
        rawLine: line,
        walletId: this.data.wallets[0]?.id ?? 1,
        categoryId: this.data.categories.find((c) => c.isIncome === isIncome)?.id ?? 1,
        matchStatus,
        matchReason,
        matchedTx,
        selected: matchStatus === 'NEW'
      });
    });

    this.importCandidates = parsed;
    this.notify();
    return parsed;
  }

  guessCategoryId(title, type = 'EXPENSE') {
    const isIncome = type === 'INCOME';
    const cats = (this.data.categories || []).filter((c) => Boolean(c.isIncome) === isIncome);
    if (!cats.length) return this.data.categories[0]?.id ?? 1;
    const t = String(title || '').toLowerCase();
    const rules = [
      [/swiggy|zomato|dinner|lunch|breakfast|biryani|dosa|food|restaurant|hotel|bakery|tea|coffee|cafe|juice|snack|pizza|burger/, /dinner|food|snack|coffee|juice|street|dining|restaurant/],
      [/irctc|train|railway|metro|uber|ola|rapido|auto|bus|flight|petrol|fuel|diesel|hpcl|iocl|bpcl|fastag/, /train|fuel|transport|travel|petrol|bike|cab/],
      [/amazon|flipkart|myntra|ajio|meesho|nykaa|dmart|mart|supermarket|grocery|blinkit|zepto|instamart|bigbasket|jiomart/, /grocer|shop|market|order/],
      [/rent|house|electricity|eb|tneb|water|gas|jio|airtel|vi |broadband|wifi|recharge|bill/, /rent|house|bill|utilit|recharge/],
      [/pharmacy|medical|hospital|doctor|clinic|apollo|medplus|1mg|lab/, /health|medical|pharmacy/],
      [/movie|bookmyshow|pvr|inox|netflix|spotify|youtube|prime|hotstar/, /movie|entertain|subscrip/],
      [/salary|stipend|dividend|interest|refund|cashback/, /salary|income|refund|other/]
    ];
    for (const [kwRe, catRe] of rules) {
      if (kwRe.test(t)) {
        const hit = cats.find((c) => catRe.test((c.name || '').toLowerCase()));
        if (hit) return hit.id;
      }
    }
    return cats[0].id;
  }

  /* ---- Ask LedgeKit Local Natural-Language Query Engine ---- */

  askLedgeKit(query) {
    const q = (query || '').trim().toLowerCase();
    if (!q) return null;
    const catMap = this.getCategoryMap();
    const now = new Date();
    const startOfMonth = new Date(now.getFullYear(), now.getMonth(), 1).getTime();

    let pool = this.getFilteredTransactions();
    let scopeLabel = 'All time';
    if (q.includes('this month') || q.includes('month')) {
      pool = pool.filter((t) => t.dateMillis >= startOfMonth);
      scopeLabel = 'This month';
    } else if (q.includes('today')) {
      const todayKey = localDayKey(Date.now());
      pool = pool.filter((t) => localDayKey(t.dateMillis) === todayKey);
      scopeLabel = 'Today';
    } else if (q.includes('week')) {
      pool = pool.filter((t) => t.dateMillis >= Date.now() - 7 * 86400000);
      scopeLabel = 'Last 7 days';
    }

    const keywords = q
      .replace(/how much|did i|spend|spent|total|this month|today|week|show|find|what|is|my|on|for|in|the/g, ' ')
      .trim()
      .split(/\s+/)
      .filter((w) => w.length >= 2);

    const matched = keywords.length
      ? pool.filter((t) => {
          const cat = catMap.get(t.categoryId);
          const parent = cat?.parentCategoryId ? catMap.get(cat.parentCategoryId) : null;
          const hay = `${t.title} ${t.note} ${cat?.name || ''} ${parent?.name || ''}`.toLowerCase();
          return keywords.every((kw) => hay.includes(kw));
        })
      : pool;

    const expensePaise = matched.filter((t) => t.type === 'EXPENSE').reduce((s, t) => s + t.amountPaise, 0);
    const incomePaise = this.isIncomeTrackingEnabled() ? matched.filter((t) => t.type === 'INCOME').reduce((s, t) => s + t.amountPaise, 0) : 0;
    const biggest = matched.filter((t) => t.type === 'EXPENSE').sort((a, b) => b.amountPaise - a.amountPaise)[0] || null;

    return {
      query,
      scopeLabel,
      count: matched.length,
      expensePaise,
      incomePaise,
      biggest,
      matches: matched.slice(0, 12)
    };
  }

}

export const store = new LedgeKitStore();
