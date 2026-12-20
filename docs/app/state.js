/**
 * LedgeKit Local-First Store, Analytics Engine, Ask LedgeKit Query Engine,
 * and Statement Importer with Same-Day Exact / ±₹10 Match Detection.
 */

const LS_SNAPSHOT_KEY = 'ledgekit_web_local_snapshot_v1';
const LS_THEME_KEY = 'ledgekit_web_theme';
const LS_INCOME_ENABLED_KEY = 'ledgekit_income_tracking_enabled';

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
    businessKhataInventory: src.businessKhataInventory || { khataEntries: [], inventoryItems: [] }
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
    businessKhataInventory: data.businessKhataInventory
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
    if (markDirty) this.drive.dirty = true;
    try {
      localStorage.setItem(LS_SNAPSHOT_KEY, JSON.stringify(this.data));
    } catch {
      // Ignore quota errors on very large datasets
    }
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

  setRoute(route) {
    this.route = route;
    this.notify();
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
      if (tx.type === 'INCOME' && tx.walletId === walletId) bal += tx.amountPaise;
      else if (tx.type === 'EXPENSE' && tx.walletId === walletId) bal -= tx.amountPaise;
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
    return this.data.transactions
      .filter((t) => {
        if (!incOn && t.type === 'INCOME') return false;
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

  addWeightEntry(weightKg, note = '') {
    const entries = [...(this.data.weightTracker?.entries || [])];
    entries.unshift({ id: Date.now(), dateMillis: Date.now(), weightKg: Number(weightKg), note });
    this.data.weightTracker = { ...(this.data.weightTracker || { heightCm: 172, targetKg: 70 }), entries };
    this.persistLocal(true);
  }

  addFuelLog(odometerKm, liters, costPaise, vehicleName = 'Primary Vehicle') {
    const logs = [...(this.data.mileage?.logs || [])];
    logs.unshift({ id: Date.now(), dateMillis: Date.now(), odometerKm: Number(odometerKm), liters: Number(liters), costPaise: Number(costPaise), vehicleName });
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
        expenses: [
          { id: String(Date.now()), title, paidBy, amountPaise, dateMillis: Date.now() },
          ...(g.expenses || [])
        ]
      };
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

  /* ---- Demo Ledger Loader ---- */

  loadDemoData() {
    const now = Date.now();
    const day = 86400000;
    const demo = {
      wallets: [
        { id: 1, name: 'Expense Tracker', currencySymbol: '₹', initialBalancePaise: 8500000, colorHex: 0xFF2F66E8 },
        { id: 2, name: 'Kulfi Business', currencySymbol: '₹', initialBalancePaise: 4200000, colorHex: 0xFF16A34A }
      ],
      categories: [
        { id: 1, name: 'Food', parentCategoryId: null, iconKey: 'food', isIncome: false },
        { id: 2, name: 'Dinner', parentCategoryId: 1, iconKey: 'dinner', isIncome: false },
        { id: 3, name: 'Snacks', parentCategoryId: 1, iconKey: 'snacks', isIncome: false },
        { id: 4, name: 'Groceries', parentCategoryId: null, iconKey: 'groceries', isIncome: false },
        { id: 5, name: 'Transportation', parentCategoryId: null, iconKey: 'transport', isIncome: false },
        { id: 6, name: 'Train', parentCategoryId: 5, iconKey: 'train', isIncome: false },
        { id: 7, name: 'Fuel', parentCategoryId: 5, iconKey: 'fuel', isIncome: false },
        { id: 8, name: 'Rent', parentCategoryId: null, iconKey: 'rent', isIncome: false },
        { id: 9, name: 'Shopping', parentCategoryId: null, iconKey: 'shopping', isIncome: false },
        { id: 10, name: 'Salary', parentCategoryId: null, iconKey: 'salary', isIncome: true },
        { id: 11, name: 'Daily Sales', parentCategoryId: null, iconKey: 'kulfi', isIncome: true }
      ],
      transactions: [
        { id: 1, walletId: 1, categoryId: 2, title: 'Dinner - Karur Online Order', note: '#karur_online_order • Zomato', amountPaise: 27040, type: 'EXPENSE', dateMillis: now - day * 1, isPaid: true },
        { id: 2, walletId: 1, categoryId: 3, title: 'Butter Bun & Tea', note: 'Ref: 16073799 • Street snacks', amountPaise: 10500, type: 'EXPENSE', dateMillis: now - day * 1 - 14400000, isPaid: true },
        { id: 3, walletId: 1, categoryId: 3, title: 'Coffee - Karur', note: 'Ref: 16073812', amountPaise: 3500, type: 'EXPENSE', dateMillis: now - day * 2, isPaid: true },
        { id: 4, walletId: 1, categoryId: 7, title: 'HPCL Petrol Fill-up', note: 'Bike full tank #fuel', amountPaise: 62000, type: 'EXPENSE', dateMillis: now - day * 3, isPaid: true },
        { id: 5, walletId: 1, categoryId: 4, title: 'Zepto Weekly Groceries', note: '#online_order • Milk, fruits, oats', amountPaise: 84500, type: 'EXPENSE', dateMillis: now - day * 4, isPaid: true },
        { id: 6, walletId: 1, categoryId: 8, title: 'Karur House Rent', note: 'Monthly rent', amountPaise: 1100000, type: 'EXPENSE', dateMillis: now - day * 10, isPaid: true },
        { id: 7, walletId: 1, categoryId: 6, title: 'Chennai to Karur - Train', note: 'IRCTC booking', amountPaise: 31100, type: 'EXPENSE', dateMillis: now + day * 12, isPaid: false },
        { id: 8, walletId: 1, categoryId: 10, title: 'Monthly Salary Credit', note: 'NEFT credit', amountPaise: 9500000, type: 'INCOME', dateMillis: now - day * 14, isPaid: true },
        { id: 9, walletId: 2, categoryId: 11, title: 'Weekend Kulfi Counter Sales', note: 'Cash + UPI', amountPaise: 1450000, type: 'INCOME', dateMillis: now - day * 2, isPaid: true },
        { id: 10, walletId: 1, categoryId: 9, title: 'Amazon USB-C Cable & Case', note: '#online_order', amountPaise: 129900, type: 'EXPENSE', dateMillis: now - day * 6, isPaid: true }
      ],
      budgets: [
        { id: 1, name: 'Monthly Budget', limitAmountPaise: 3000000, categoryId: null, walletId: 1, periodDays: 30 },
        { id: 2, name: 'Food & Snacks', limitAmountPaise: 600000, categoryId: 1, walletId: 1, periodDays: 30 }
      ],
      goals: [
        { id: 1, name: 'Karur Home Construction Fund', targetAmountPaise: 150000000, savedAmountPaise: 42000000 },
        { id: 2, name: 'Emergency Reserve', targetAmountPaise: 30000000, savedAmountPaise: 18500000 }
      ],
      vaultOrders: [
        { canonicalId: 'zmt_1', platform: 'Zomato', restaurant: 'A2B Veg Restaurant', amountPaise: 27040, dateMillis: now - day * 1, itemsSummary: '2x Ghee Roast, 1x Filter Coffee', status: 'Delivered', district: 'Karur' },
        { canonicalId: 'zpt_1', platform: 'Zepto', restaurant: 'Zepto Superstore', amountPaise: 84500, dateMillis: now - day * 4, itemsSummary: 'Amul Milk, Rolled Oats, Bananas, Curd', status: 'Delivered', district: 'Chennai' },
        { canonicalId: 'amz_1', platform: 'Amazon', restaurant: 'Amazon India', amountPaise: 129900, dateMillis: now - day * 6, itemsSummary: 'Anker 60W USB-C Braided Cable', status: 'Delivered', district: 'Karur' },
        { canonicalId: 'plx_1', platform: 'Pluxee', restaurant: 'Sangeetha Veg', amountPaise: 18500, dateMillis: now - day * 5, itemsSummary: 'Pluxee Meal Card Spend', status: 'Completed', district: 'Chennai' }
      ],
      recurringBills: [
        { id: 'rb1', name: 'Karur House Rent', amountPaise: 1100000, cycleDays: 30, nextDueMillis: now + day * 11, categoryId: 8 },
        { id: 'rb2', name: 'Jio Fiber Broadband', amountPaise: 82482, cycleDays: 30, nextDueMillis: now + day * 5, categoryId: 9 },
        { id: 'rb3', name: 'Google One 200GB', amountPaise: 21000, cycleDays: 30, nextDueMillis: now + day * 18, categoryId: 9 }
      ],
      splitBills: [
        {
          id: 'sp1',
          name: 'Chennai Weekend Trip',
          members: ['Logesh', 'Arun', 'Karthik'],
          expenses: [
            { id: 'se1', title: 'Highway Fuel', paidBy: 'Logesh', amountPaise: 180000, dateMillis: now - day * 3 },
            { id: 'se2', title: 'Saravana Bhavan Dinner', paidBy: 'Arun', amountPaise: 105000, dateMillis: now - day * 2 }
          ]
        }
      ],
      weightTracker: {
        heightCm: 173,
        targetKg: 70,
        entries: [
          { id: 1, dateMillis: now - day * 1, weightKg: 73.4, note: 'Morning fasted' },
          { id: 2, dateMillis: now - day * 8, weightKg: 74.1, note: '' },
          { id: 3, dateMillis: now - day * 15, weightKg: 74.8, note: '' }
        ]
      },
      mileage: {
        vehicles: [{ name: 'Honda Activa' }],
        logs: [
          { id: 1, dateMillis: now - day * 3, odometerKm: 24580, liters: 6.1, costPaise: 62000, vehicleName: 'Honda Activa' },
          { id: 2, dateMillis: now - day * 18, odometerKm: 24295, liters: 5.9, costPaise: 60100, vehicleName: 'Honda Activa' }
        ]
      }
    };
    this.replaceData(demo, 'demo');
  }
}

export const store = new LedgeKitStore();
