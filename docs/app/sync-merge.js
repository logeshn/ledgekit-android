/**
 * LedgeKit Silent 3-Way Field-Level LWW Backup Merger
 * - Zero conflict popups:
 *   - Different fields changed on local vs remote -> both changes are merged.
 *   - Same field changed on both -> latest timestamp wins (or preferLocalOnTie).
 *   - Additions on both devices -> both kept (colliding new integer IDs re-indexed).
 *   - Deletions relative to lastSyncedBase -> respected without resurrecting deleted items.
 */

const LS_BASE_SNAPSHOT_KEY = 'ledgekit_drive_base_snapshot_v1';

export function loadBaseSnapshot() {
  try {
    const raw = localStorage.getItem(LS_BASE_SNAPSHOT_KEY);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

export function saveBaseSnapshot(snapshotObj) {
  try {
    localStorage.setItem(LS_BASE_SNAPSHOT_KEY, JSON.stringify(snapshotObj));
  } catch {
    // Ignore quota errors on very large ledgers
  }
}

function deepEqual(a, b) {
  if (a === b) return true;
  if (a == null || b == null) return a == null && b == null;
  if (typeof a !== typeof b) return false;
  if (typeof a !== 'object') return false;
  return JSON.stringify(a) === JSON.stringify(b);
}

function isEmptyVal(v) {
  return v === undefined || v === null || v === '';
}

function pickLatest(remoteVal, localVal, remoteTs, localTs, preferLocalOnTie) {
  if (localTs > remoteTs) return localVal;
  if (remoteTs > localTs) return remoteVal;
  return preferLocalOnTie ? localVal : remoteVal;
}

/**
 * Field-level 3-way merge of a single record object.
 * Different fields modified on each side are merged together;
 * if the exact same field was modified on both sides, the later write overrides it.
 */
export function mergeObjectFields(baseObj, remoteObj, localObj, remoteTs, localTs, preferLocalOnTie = true) {
  if (!remoteObj) return localObj ? { ...localObj } : null;
  if (!localObj) return { ...remoteObj };

  const recRemoteTs = Number(remoteObj.updatedAt || remoteObj.dateMillis || remoteTs || 0);
  const recLocalTs = Number(localObj.updatedAt || localObj.dateMillis || localTs || 0);

  const keys = new Set([...Object.keys(remoteObj), ...Object.keys(localObj)]);
  const out = {};

  for (const k of keys) {
    const rVal = remoteObj[k];
    const lVal = localObj[k];
    if (deepEqual(rVal, lVal)) {
      out[k] = lVal;
      continue;
    }
    if (baseObj && Object.prototype.hasOwnProperty.call(baseObj, k)) {
      const bVal = baseObj[k];
      const lChanged = !deepEqual(lVal, bVal);
      const rChanged = !deepEqual(rVal, bVal);
      if (lChanged && !rChanged) {
        out[k] = lVal;
      } else if (rChanged && !lChanged) {
        out[k] = rVal;
      } else {
        out[k] = pickLatest(rVal, lVal, recRemoteTs, recLocalTs, preferLocalOnTie);
      }
    } else {
      if (isEmptyVal(rVal) && !isEmptyVal(lVal)) out[k] = lVal;
      else if (isEmptyVal(lVal) && !isEmptyVal(rVal)) out[k] = rVal;
      else out[k] = pickLatest(rVal, lVal, recRemoteTs, recLocalTs, preferLocalOnTie);
    }
  }

  // Keep synced amount <-> amountPaise pairs consistent
  if (typeof out.amountPaise === 'number' && Object.prototype.hasOwnProperty.call(out, 'amount')) {
    out.amount = Number((out.amountPaise / 100).toFixed(2));
  }
  if (typeof out.initialBalancePaise === 'number' && Object.prototype.hasOwnProperty.call(out, 'initialBalance')) {
    out.initialBalance = Number((out.initialBalancePaise / 100).toFixed(2));
  }
  if (typeof out.limitAmountPaise === 'number' && Object.prototype.hasOwnProperty.call(out, 'limitAmount')) {
    out.limitAmount = Number((out.limitAmountPaise / 100).toFixed(2));
  }
  if (typeof out.targetAmountPaise === 'number' && Object.prototype.hasOwnProperty.call(out, 'targetAmount')) {
    out.targetAmount = Number((out.targetAmountPaise / 100).toFixed(2));
  }
  if (typeof out.savedAmountPaise === 'number' && Object.prototype.hasOwnProperty.call(out, 'savedAmount')) {
    out.savedAmount = Number((out.savedAmountPaise / 100).toFixed(2));
  }

  return out;
}

/**
 * Generic 3-way keyed collection merge with deletion awareness via base.
 */
function mergeKeyedList(baseList, remoteList, localList, keyFn, remoteTs, localTs, preferLocalOnTie) {
  const bMap = new Map((baseList || []).map((x) => [keyFn(x), x]));
  const rMap = new Map((remoteList || []).map((x) => [keyFn(x), x]));
  const lMap = new Map((localList || []).map((x) => [keyFn(x), x]));

  const allKeys = new Set([...rMap.keys(), ...lMap.keys()]);
  const merged = [];

  for (const k of allKeys) {
    const bItem = bMap.get(k) || null;
    const rItem = rMap.get(k) || null;
    const lItem = lMap.get(k) || null;

    if (rItem && lItem) {
      merged.push(mergeObjectFields(bItem, rItem, lItem, remoteTs, localTs, preferLocalOnTie));
    } else if (lItem && !rItem) {
      // Only keep if it wasn't deleted by remote
      if (!bItem) merged.push({ ...lItem });
    } else if (rItem && !lItem) {
      // Only keep if it wasn't deleted by local
      if (!bItem) merged.push({ ...rItem });
    }
  }
  return merged;
}

function sameTxIdentity(a, b) {
  if (!a || !b) return false;
  if (a.sourceOrderId && b.sourceOrderId && a.sourceOrderId === b.sourceOrderId) return true;
  return (
    a.type === b.type &&
    Number(a.amountPaise || 0) === Number(b.amountPaise || 0) &&
    Number(a.dateMillis || 0) === Number(b.dateMillis || 0) &&
    String(a.title || '').trim().toLowerCase() === String(b.title || '').trim().toLowerCase()
  );
}

/**
 * 3-way transaction merge with auto-increment ID collision resolution.
 */
function mergeTransactions(baseList, remoteList, localList, remoteTs, localTs, preferLocalOnTie) {
  const bMap = new Map((baseList || []).map((t) => [String(t.id), t]));
  const rMap = new Map((remoteList || []).map((t) => [String(t.id), t]));
  const lMap = new Map((localList || []).map((t) => [String(t.id), t]));

  let maxId = 0;
  for (const t of [...(baseList || []), ...(remoteList || []), ...(localList || [])]) {
    const n = Number(t.id);
    if (Number.isFinite(n) && n > maxId) maxId = n;
  }

  const allKeys = new Set([...rMap.keys(), ...lMap.keys()]);
  const merged = [];

  for (const k of allKeys) {
    const bItem = bMap.get(k) || null;
    const rItem = rMap.get(k) || null;
    const lItem = lMap.get(k) || null;

    if (rItem && lItem) {
      if (bItem || sameTxIdentity(rItem, lItem)) {
        merged.push(mergeObjectFields(bItem, rItem, lItem, remoteTs, localTs, preferLocalOnTie));
      } else {
        // Two different new transactions created offline with the same auto-increment ID
        merged.push({ ...lItem });
        maxId += 1;
        merged.push({ ...rItem, id: maxId });
      }
    } else if (lItem && !rItem) {
      if (!bItem) merged.push({ ...lItem });
    } else if (rItem && !lItem) {
      if (!bItem) merged.push({ ...rItem });
    }
  }

  merged.sort((a, b) => (b.dateMillis || 0) - (a.dateMillis || 0));
  return merged;
}

/**
 * 3-way Debt Manager merge: people by normalized name, nested entries by UUID.
 */
function mergeDebtManager(basePeople, remotePeople, localPeople, remoteTs, localTs, preferLocalOnTie) {
  const norm = (p) => String(p?.name || '').trim().toLowerCase() || String(p?.id || '');
  const bMap = new Map((basePeople || []).map((p) => [norm(p), p]));
  const rMap = new Map((remotePeople || []).map((p) => [norm(p), p]));
  const lMap = new Map((localPeople || []).map((p) => [norm(p), p]));

  const allKeys = new Set([...rMap.keys(), ...lMap.keys()]);
  const merged = [];

  for (const k of allKeys) {
    const bP = bMap.get(k) || null;
    const rP = rMap.get(k) || null;
    const lP = lMap.get(k) || null;

    if (rP && lP) {
      const mergedEntries = mergeKeyedList(
        bP?.entries || [],
        rP.entries || [],
        lP.entries || [],
        (e) => String(e.id),
        remoteTs,
        localTs,
        preferLocalOnTie
      ).sort((a, b) => (b.dateMillis || 0) - (a.dateMillis || 0));

      if (mergedEntries.length > 0) {
        const meta = mergeObjectFields(
          bP ? { ...bP, entries: undefined } : null,
          { ...rP, entries: undefined },
          { ...lP, entries: undefined },
          remoteTs,
          localTs,
          preferLocalOnTie
        );
        delete meta.entries;
        merged.push({ ...meta, entries: mergedEntries });
      }
    } else if (lP && !rP) {
      if (!bP) {
        merged.push({ ...lP, entries: [...(lP.entries || [])] });
      } else {
        // Keep only entries added locally after remote deleted the person
        const bEntryIds = new Set((bP.entries || []).map((e) => String(e.id)));
        const newLocalEntries = (lP.entries || []).filter((e) => !bEntryIds.has(String(e.id)));
        if (newLocalEntries.length > 0) merged.push({ ...lP, entries: newLocalEntries });
      }
    } else if (rP && !lP) {
      if (!bP) {
        merged.push({ ...rP, entries: [...(rP.entries || [])] });
      } else {
        const bEntryIds = new Set((bP.entries || []).map((e) => String(e.id)));
        const newRemoteEntries = (rP.entries || []).filter((e) => !bEntryIds.has(String(e.id)));
        if (newRemoteEntries.length > 0) merged.push({ ...rP, entries: newRemoteEntries });
      }
    }
  }

  return merged;
}

/**
 * Merges a full LedgeKit backup snapshot (remote + local + optional base) silently.
 */
export function mergeBackupSnapshots(baseRaw, remoteRaw, localRaw, { preferLocalOnTie = true } = {}) {
  if (!remoteRaw) return localRaw;
  if (!localRaw) return remoteRaw;

  const remoteTs = Number(remoteRaw.exportedAt || 0);
  const localTs = Number(localRaw.exportedAt || Date.now());
  const base = baseRaw || null;

  const idKey = (x) => String(x?.id ?? '');
  const titleKey = (x) => String(x?.keyword || x?.title || x?.id || '').toLowerCase();

  const mergedWeight = {
    ...(mergeObjectFields(
      base?.weightTracker ? { heightCm: base.weightTracker.heightCm, targetKg: base.weightTracker.targetKg } : null,
      remoteRaw.weightTracker ? { heightCm: remoteRaw.weightTracker.heightCm, targetKg: remoteRaw.weightTracker.targetKg } : null,
      localRaw.weightTracker ? { heightCm: localRaw.weightTracker.heightCm, targetKg: localRaw.weightTracker.targetKg } : null,
      remoteTs,
      localTs,
      preferLocalOnTie
    ) || { heightCm: 172, targetKg: 70 }),
    entries: mergeKeyedList(
      base?.weightTracker?.entries || [],
      remoteRaw.weightTracker?.entries || [],
      localRaw.weightTracker?.entries || [],
      (e) => String(e.id || e.dateMillis),
      remoteTs,
      localTs,
      preferLocalOnTie
    )
  };

  const mergedMileage = {
    vehicles: mergeKeyedList(
      base?.mileage?.vehicles || [],
      remoteRaw.mileage?.vehicles || [],
      localRaw.mileage?.vehicles || [],
      idKey,
      remoteTs,
      localTs,
      preferLocalOnTie
    ),
    logs: mergeKeyedList(
      base?.mileage?.logs || [],
      remoteRaw.mileage?.logs || [],
      localRaw.mileage?.logs || [],
      idKey,
      remoteTs,
      localTs,
      preferLocalOnTie
    )
  };

  const mergedKhata = {
    khataEntries: mergeKeyedList(
      base?.businessKhataInventory?.khataEntries || [],
      remoteRaw.businessKhataInventory?.khataEntries || [],
      localRaw.businessKhataInventory?.khataEntries || [],
      idKey,
      remoteTs,
      localTs,
      preferLocalOnTie
    ),
    inventoryItems: mergeKeyedList(
      base?.businessKhataInventory?.inventoryItems || [],
      remoteRaw.businessKhataInventory?.inventoryItems || [],
      localRaw.businessKhataInventory?.inventoryItems || [],
      idKey,
      remoteTs,
      localTs,
      preferLocalOnTie
    )
  };

  return {
    app: 'LedgeKit',
    version: Math.max(Number(remoteRaw.version || 4), Number(localRaw.version || 4)),
    schemaVersion: Math.max(Number(remoteRaw.schemaVersion || 11), Number(localRaw.schemaVersion || 11)),
    exportedAt: Math.max(remoteTs, localTs, Date.now()),
    wallets: mergeKeyedList(base?.wallets, remoteRaw.wallets, localRaw.wallets, idKey, remoteTs, localTs, preferLocalOnTie),
    categories: mergeKeyedList(base?.categories, remoteRaw.categories, localRaw.categories, idKey, remoteTs, localTs, preferLocalOnTie),
    transactions: mergeTransactions(base?.transactions, remoteRaw.transactions, localRaw.transactions, remoteTs, localTs, preferLocalOnTie),
    budgets: mergeKeyedList(base?.budgets, remoteRaw.budgets, localRaw.budgets, idKey, remoteTs, localTs, preferLocalOnTie),
    goals: mergeKeyedList(base?.goals, remoteRaw.goals, localRaw.goals, idKey, remoteTs, localTs, preferLocalOnTie),
    associatedTitles: mergeKeyedList(base?.associatedTitles, remoteRaw.associatedTitles, localRaw.associatedTitles, titleKey, remoteTs, localTs, preferLocalOnTie),
    vaultOrders: mergeKeyedList(base?.vaultOrders, remoteRaw.vaultOrders, localRaw.vaultOrders, (o) => String(o.orderId || o.id), remoteTs, localTs, preferLocalOnTie),
    weightTracker: mergedWeight,
    recurringBills: mergeKeyedList(base?.recurringBills, remoteRaw.recurringBills, localRaw.recurringBills, idKey, remoteTs, localTs, preferLocalOnTie),
    splitBills: mergeKeyedList(base?.splitBills, remoteRaw.splitBills, localRaw.splitBills, idKey, remoteTs, localTs, preferLocalOnTie),
    mileage: mergedMileage,
    businessKhataInventory: mergedKhata,
    debtManager: mergeDebtManager(base?.debtManager, remoteRaw.debtManager, localRaw.debtManager, remoteTs, localTs, preferLocalOnTie)
  };
}
