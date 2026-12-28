/**
 * LedgeKit Silent Per-Field LWW-Map CRDT 3-Way Backup Merger
 * - Zero conflict popups:
 *   - Different fields changed on local vs remote -> both changes are merged.
 *   - Same field changed on both -> exact per-field millisecond timestamp wins
 *     (deterministic deviceId tie-breaker on exact millisecond ties), while all
 *     other changed fields on the same record still merge.
 *   - Additions on both devices -> both kept (colliding new integer IDs re-indexed).
 *   - Deletions relative to lastSyncedBase -> respected without resurrecting deleted items.
 */

const LS_BASE_SNAPSHOT_KEY = 'ledgekit_drive_base_snapshot_v1';
const LS_OBSERVED_SNAPSHOT_KEY = 'ledgekit_drive_observed_snapshot_v1';
const LS_FIELD_CLOCKS_KEY = 'ledgekit_drive_field_clocks_v1';
const LS_DEVICE_ID_KEY = 'ledgekit_sync_device_id_v1';

function safeStorageGet(key) {
  try {
    return typeof localStorage !== 'undefined' ? localStorage.getItem(key) : null;
  } catch {
    return null;
  }
}

function safeStorageSet(key, val) {
  try {
    if (typeof localStorage !== 'undefined') localStorage.setItem(key, val);
  } catch {
    // Ignore quota errors on very large ledgers
  }
}

export function getOrCreateDeviceId() {
  let id = safeStorageGet(LS_DEVICE_ID_KEY);
  if (!id) {
    const rand = Math.random().toString(36).slice(2, 10);
    id = `web_${Date.now().toString(36)}_${rand}`;
    safeStorageSet(LS_DEVICE_ID_KEY, id);
  }
  return id;
}

export function loadBaseSnapshot() {
  try {
    const raw = safeStorageGet(LS_BASE_SNAPSHOT_KEY);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

export function loadFieldClocks() {
  try {
    const raw = safeStorageGet(LS_FIELD_CLOCKS_KEY);
    return raw ? JSON.parse(raw) : {};
  } catch {
    return {};
  }
}

export function saveFieldClocks(clocks) {
  safeStorageSet(LS_FIELD_CLOCKS_KEY, JSON.stringify(clocks || {}));
}

export function saveBaseSnapshot(snapshotObj) {
  if (!snapshotObj) return;
  const serialized = JSON.stringify(snapshotObj);
  safeStorageSet(LS_BASE_SNAPSHOT_KEY, serialized);
  safeStorageSet(LS_OBSERVED_SNAPSHOT_KEY, serialized);
  if (snapshotObj.syncFieldClocks && typeof snapshotObj.syncFieldClocks === 'object') {
    saveFieldClocks(snapshotObj.syncFieldClocks);
  }
}

const MAX_FUTURE_CLOCK_SKEW_MS = 86_400_000; // 24 hours

function clampClockTs(ts, nowMs = Date.now()) {
  const n = Number(ts || 0);
  if (!Number.isFinite(n) || n <= 0) return 0;
  return n > nowMs + MAX_FUTURE_CLOCK_SKEW_MS ? nowMs : n;
}

function deepEqual(a, b) {
  if (a === b) return true;
  if (a == null || b == null) return a == null && b == null;
  if (typeof a !== typeof b) return false;
  if (typeof a !== 'object') return false;
  if (Array.isArray(a) || Array.isArray(b)) {
    if (!Array.isArray(a) || !Array.isArray(b)) return false;
    if (a.length !== b.length) return false;
    for (let i = 0; i < a.length; i++) {
      if (!deepEqual(a[i], b[i])) return false;
    }
    return true;
  }
  const keysA = Object.keys(a);
  const keysB = Object.keys(b);
  if (keysA.length !== keysB.length) return false;
  for (const k of keysA) {
    if (!Object.prototype.hasOwnProperty.call(b, k)) return false;
    if (!deepEqual(a[k], b[k])) return false;
  }
  return true;
}

function isEmptyVal(v) {
  return v === undefined || v === null || v === '';
}

function pickLatestField(remoteVal, localVal, remoteTs, localTs, remoteDeviceId, localDeviceId, preferLocalOnTie) {
  if (localTs > remoteTs) return { val: localVal, ts: localTs };
  if (remoteTs > localTs) return { val: remoteVal, ts: remoteTs };
  if (localDeviceId && remoteDeviceId && localDeviceId !== remoteDeviceId) {
    return localDeviceId > remoteDeviceId
      ? { val: localVal, ts: localTs }
      : { val: remoteVal, ts: remoteTs };
  }
  return preferLocalOnTie
    ? { val: localVal, ts: localTs }
    : { val: remoteVal, ts: remoteTs };
}

function idKey(x) {
  return String(x?.id ?? '');
}

function titleKey(x) {
  return String(x?.keyword || x?.title || x?.id || '').toLowerCase();
}

function vaultKey(o) {
  return String(o?.canonicalId || o?.rawId || o?.orderId || o?.id || '');
}

function weightEntryKey(e) {
  return String(e?.id || e?.dateMillis || '');
}

function profileNameKey(p) {
  return String(p?.name || '').trim().toLowerCase() || String(p?.id || '');
}

function mileageEntryKey(e) {
  return String(e?.id || `${e?.dateMillis || 0}_${e?.odometerKm || 0}`);
}

function debtPersonKey(p) {
  return String(p?.name || '').trim().toLowerCase() || String(p?.id || '');
}

/**
 * Extracts a flat map of recordKey -> object for all synced collections so
 * per-field timestamps can be stamped consistently across Web and Android.
 */
function extractRecordMap(snap) {
  const map = new Map();
  if (!snap || typeof snap !== 'object') return map;

  const addList = (prefix, list, keyFn) => {
    for (const item of list || []) {
      const k = keyFn(item);
      if (k) map.set(`${prefix}:${k}`, item);
    }
  };

  addList('wallets', snap.wallets, idKey);
  addList('categories', snap.categories, idKey);
  addList('transactions', snap.transactions, idKey);
  addList('budgets', snap.budgets, idKey);
  addList('goals', snap.goals, idKey);
  addList('associatedTitles', snap.associatedTitles, titleKey);
  addList('vaultOrders', snap.vaultOrders, vaultKey);
  addList('recurringBills', snap.recurringBills, idKey);
  addList('splitBills', snap.splitBills, idKey);

  if (snap.weightTracker) {
    map.set('weightTracker:meta', {
      version: snap.weightTracker.version,
      heightCm: snap.weightTracker.heightCm,
      targetKg: snap.weightTracker.targetKg
    });
    addList('weightTracker.profiles', snap.weightTracker.profiles, profileNameKey);
    addList('weightTracker.entries', snap.weightTracker.entries, weightEntryKey);
  }
  if (snap.mileage) {
    addList('mileage.profiles', snap.mileage.profiles, profileNameKey);
    addList('mileage.entries', snap.mileage.entries, mileageEntryKey);
    addList('mileage.vehicles', snap.mileage.vehicles, idKey);
    addList('mileage.logs', snap.mileage.logs, idKey);
  }
  if (snap.businessKhataInventory) {
    addList('khata.entries', snap.businessKhataInventory.khataEntries, idKey);
    addList('khata.inventory', snap.businessKhataInventory.inventoryItems, idKey);
  }
  for (const person of snap.debtManager || []) {
    const pk = debtPersonKey(person);
    if (!pk) continue;
    const meta = { ...person };
    delete meta.entries;
    map.set(`debtManager:${pk}`, meta);
    for (const entry of person.entries || []) {
      const ek = String(entry?.id || '');
      if (ek) map.set(`debtManager:${pk}:entry:${ek}`, entry);
    }
  }
  return map;
}

/**
 * Pure diff helper: compares prevSnapshot vs nextSnapshot and stamps `nowMs`
 * onto every changed or newly added field in `clocks`.
 */
export function computeUpdatedFieldClocks(prevSnapshot, nextSnapshot, existingClocks = {}, nowMs = Date.now()) {
  const clocks = {};
  for (const [rk, fields] of Object.entries(existingClocks || {})) {
    if (fields && typeof fields === 'object') clocks[rk] = { ...fields };
  }
  const prevMap = extractRecordMap(prevSnapshot);
  const nextMap = extractRecordMap(nextSnapshot);

  for (const [rk, nextObj] of nextMap.entries()) {
    const prevObj = prevMap.get(rk);
    if (!prevObj) {
      if (prevSnapshot) {
        const fc = clocks[rk] || {};
        for (const f of Object.keys(nextObj || {})) {
          fc[f] = nowMs;
        }
        clocks[rk] = fc;
      }
      continue;
    }
    const keys = new Set([...Object.keys(prevObj || {}), ...Object.keys(nextObj || {})]);
    for (const f of keys) {
      if (!deepEqual(prevObj[f], nextObj[f])) {
        if (!clocks[rk]) clocks[rk] = {};
        clocks[rk][f] = nowMs;
      }
    }
  }

  // Prune clocks for records that no longer exist
  for (const rk of Object.keys(clocks)) {
    if (!nextMap.has(rk)) delete clocks[rk];
  }
  return clocks;
}

/**
 * Records exact millisecond per-field timestamps whenever local state mutates.
 */
export function recordLocalFieldChanges(currentSnapshot, nowMs = Date.now()) {
  if (!currentSnapshot) return loadFieldClocks();
  let prev = null;
  try {
    const raw = safeStorageGet(LS_OBSERVED_SNAPSHOT_KEY) || safeStorageGet(LS_BASE_SNAPSHOT_KEY);
    prev = raw ? JSON.parse(raw) : null;
  } catch {
    prev = null;
  }
  const updated = computeUpdatedFieldClocks(prev, currentSnapshot, loadFieldClocks(), nowMs);
  saveFieldClocks(updated);
  safeStorageSet(LS_OBSERVED_SNAPSHOT_KEY, JSON.stringify(currentSnapshot));
  return updated;
}

/**
 * Attaches current syncFieldClocks + syncDeviceId to an outgoing snapshot object.
 */
export function attachSyncMetadata(snapshotObj, nowMs = Date.now()) {
  const clocks = recordLocalFieldChanges(snapshotObj, nowMs);
  return {
    ...snapshotObj,
    syncDeviceId: snapshotObj?.syncDeviceId || getOrCreateDeviceId(),
    syncFieldClocks: clocks
  };
}

/**
 * Field-level 3-way LWW-Map CRDT merge of a single record object.
 */
function syncPaiseMirror(out, paiseKey, rupeesKey, baseObj, remoteObj, localObj, mergedFieldMap) {
  const hasPaise = typeof out[paiseKey] === 'number' && Number.isFinite(out[paiseKey]);
  const hasRupees =
    Object.prototype.hasOwnProperty.call(out, rupeesKey) &&
    typeof out[rupeesKey] === 'number' &&
    Number.isFinite(out[rupeesKey]);
  if (!hasPaise && !hasRupees) return;
  if (hasPaise && !Object.prototype.hasOwnProperty.call(out, rupeesKey)) return;
  if (hasRupees && !Object.prototype.hasOwnProperty.call(out, paiseKey)) return;

  const paiseChanged = baseObj && Object.prototype.hasOwnProperty.call(baseObj, paiseKey)
    ? !deepEqual(out[paiseKey], baseObj[paiseKey])
    : !deepEqual(remoteObj?.[paiseKey], localObj?.[paiseKey]);
  const rupeesChanged = baseObj && Object.prototype.hasOwnProperty.call(baseObj, rupeesKey)
    ? !deepEqual(out[rupeesKey], baseObj[rupeesKey])
    : !deepEqual(remoteObj?.[rupeesKey], localObj?.[rupeesKey]);

  if (rupeesChanged && !paiseChanged) {
    out[paiseKey] = Math.round(out[rupeesKey] * 100);
    return;
  }
  if (paiseChanged && !rupeesChanged) {
    out[rupeesKey] = Number((out[paiseKey] / 100).toFixed(2));
    return;
  }
  const pTs = Number(mergedFieldMap[paiseKey] || 0);
  const rTs = Number(mergedFieldMap[rupeesKey] || 0);
  if (rTs > pTs && hasRupees) {
    out[paiseKey] = Math.round(out[rupeesKey] * 100);
  } else if (hasPaise) {
    out[rupeesKey] = Number((out[paiseKey] / 100).toFixed(2));
  }
}

export function mergeObjectFields(
  baseObj,
  remoteObj,
  localObj,
  remoteTs,
  localTs,
  preferLocalOnTie = true,
  clockCtx = null
) {
  if (!remoteObj) return localObj ? { ...localObj } : null;
  if (!localObj) return { ...remoteObj };

  const nowMs = clockCtx?.nowMs || Date.now();
  const recRemoteTs = clampClockTs(remoteObj.updatedAt || remoteObj.dateMillis || remoteTs || 0, nowMs);
  const recLocalTs = clampClockTs(localObj.updatedAt || localObj.dateMillis || localTs || 0, nowMs);
  const rFieldMap = clockCtx?.remoteClocks?.[clockCtx.remoteRecordKey || clockCtx.recordKey] || {};
  const lFieldMap = clockCtx?.localClocks?.[clockCtx.localRecordKey || clockCtx.recordKey] || {};
  const mergedFieldMap = {};

  const keys = new Set([...Object.keys(remoteObj), ...Object.keys(localObj)]);
  const out = {};

  for (const k of keys) {
    const rVal = remoteObj[k];
    const lVal = localObj[k];
    const rClock = clampClockTs(rFieldMap[k], nowMs);
    const lClock = clampClockTs(lFieldMap[k], nowMs);
    // Conservative unstamped fallback: if one side has an explicit field clock (> 0),
    // treat the unstamped side as 0 so exportedAt = now cannot overwrite an explicit edit.
    const rFieldTs = rClock > 0 ? rClock : (lClock > 0 ? 0 : recRemoteTs);
    const lFieldTs = lClock > 0 ? lClock : (rClock > 0 ? 0 : recLocalTs);

    if (deepEqual(rVal, lVal)) {
      out[k] = lVal;
      const maxTs = Math.max(rClock, lClock);
      if (maxTs > 0) mergedFieldMap[k] = maxTs;
      continue;
    }

    if (baseObj && Object.prototype.hasOwnProperty.call(baseObj, k)) {
      const bVal = baseObj[k];
      const lChanged = !deepEqual(lVal, bVal);
      const rChanged = !deepEqual(rVal, bVal);
      if (lChanged && !rChanged) {
        out[k] = lVal;
        const ts = lClock > 0 ? lClock : recLocalTs;
        if (ts > 0) mergedFieldMap[k] = ts;
      } else if (rChanged && !lChanged) {
        out[k] = rVal;
        const ts = rClock > 0 ? rClock : recRemoteTs;
        if (ts > 0) mergedFieldMap[k] = ts;
      } else {
        const picked = pickLatestField(
          rVal,
          lVal,
          rFieldTs,
          lFieldTs,
          clockCtx?.remoteDeviceId || '',
          clockCtx?.localDeviceId || '',
          preferLocalOnTie
        );
        out[k] = picked.val;
        if (picked.ts > 0) mergedFieldMap[k] = picked.ts;
      }
    } else {
      const rHasExplicitNewerEmpty = rVal === '' && rClock > 0 && rClock > lFieldTs;
      const lHasExplicitNewerEmpty = lVal === '' && lClock > 0 && lClock > rFieldTs;
      if (rHasExplicitNewerEmpty) {
        out[k] = rVal;
        mergedFieldMap[k] = rClock;
      } else if (lHasExplicitNewerEmpty) {
        out[k] = lVal;
        mergedFieldMap[k] = lClock;
      } else if (isEmptyVal(rVal) && !isEmptyVal(lVal)) {
        out[k] = lVal;
        if (lFieldTs > 0) mergedFieldMap[k] = lFieldTs;
      } else if (isEmptyVal(lVal) && !isEmptyVal(rVal)) {
        out[k] = rVal;
        if (rFieldTs > 0) mergedFieldMap[k] = rFieldTs;
      } else {
        const picked = pickLatestField(
          rVal,
          lVal,
          rFieldTs,
          lFieldTs,
          clockCtx?.remoteDeviceId || '',
          clockCtx?.localDeviceId || '',
          preferLocalOnTie
        );
        out[k] = picked.val;
        if (picked.ts > 0) mergedFieldMap[k] = picked.ts;
      }
    }
  }

  if (clockCtx?.mergedClocks && clockCtx.recordKey && Object.keys(mergedFieldMap).length > 0) {
    clockCtx.mergedClocks[clockCtx.recordKey] = mergedFieldMap;
  }

  // Keep synced amount <-> amountPaise pairs consistent from whichever side changed or won
  syncPaiseMirror(out, 'amountPaise', 'amount', baseObj, remoteObj, localObj, mergedFieldMap);
  syncPaiseMirror(out, 'initialBalancePaise', 'initialBalance', baseObj, remoteObj, localObj, mergedFieldMap);
  syncPaiseMirror(out, 'limitAmountPaise', 'limitAmount', baseObj, remoteObj, localObj, mergedFieldMap);
  syncPaiseMirror(out, 'targetAmountPaise', 'targetAmount', baseObj, remoteObj, localObj, mergedFieldMap);
  syncPaiseMirror(out, 'savedAmountPaise', 'savedAmount', baseObj, remoteObj, localObj, mergedFieldMap);

  return out;
}

function copySingleSideClock(sourceClocks, mergedClocks, recordKey, newKey = recordKey, nowMs = 0) {
  const src = sourceClocks?.[recordKey];
  if (!src) return;
  if (!nowMs) {
    mergedClocks[newKey] = { ...src };
    return;
  }
  const copy = {};
  for (const [k, v] of Object.entries(src)) {
    const clamped = clampClockTs(v, nowMs);
    if (clamped > 0) copy[k] = clamped;
  }
  if (Object.keys(copy).length > 0) mergedClocks[newKey] = copy;
}

/**
 * Generic 3-way keyed collection merge with deletion awareness via base.
 */
function mergeKeyedList(baseList, remoteList, localList, keyFn, remoteTs, localTs, preferLocalOnTie, prefix, ctx) {
  const bMap = new Map((baseList || []).map((x) => [keyFn(x), x]));
  const rMap = new Map((remoteList || []).map((x) => [keyFn(x), x]));
  const lMap = new Map((localList || []).map((x) => [keyFn(x), x]));

  const allKeys = new Set([...rMap.keys(), ...lMap.keys()]);
  const merged = [];

  for (const k of allKeys) {
    const bItem = bMap.get(k) || null;
    const rItem = rMap.get(k) || null;
    const lItem = lMap.get(k) || null;
    const recordKey = `${prefix}:${k}`;

    if (rItem && lItem) {
      merged.push(
        mergeObjectFields(bItem, rItem, lItem, remoteTs, localTs, preferLocalOnTie, { ...ctx, recordKey })
      );
    } else if (lItem && !rItem) {
      if (!bItem) {
        merged.push({ ...lItem });
        copySingleSideClock(ctx.localClocks, ctx.mergedClocks, recordKey, recordKey, ctx.nowMs);
      }
    } else if (rItem && !lItem) {
      if (!bItem) {
        merged.push({ ...rItem });
        copySingleSideClock(ctx.remoteClocks, ctx.mergedClocks, recordKey, recordKey, ctx.nowMs);
      }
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
 * 3-way transaction merge with order-independent two-round ID collision resolution.
 */
function mergeTransactions(baseList, remoteList, localList, remoteTs, localTs, preferLocalOnTie, ctx) {
  const bMap = new Map((baseList || []).map((t) => [String(t.id), t]));
  const rMap = new Map((remoteList || []).map((t) => [String(t.id), t]));
  const lMap = new Map((localList || []).map((t) => [String(t.id), t]));

  let maxId = 0;
  for (const t of [...(baseList || []), ...(remoteList || []), ...(localList || [])]) {
    const n = Number(t.id);
    if (Number.isFinite(n) && n > maxId) maxId = n;
  }

  const allKeys = new Set([...rMap.keys(), ...lMap.keys()]);
  const localToRemote = new Map();
  const remoteToLocal = new Map();

  // Round 1: pair local items (including bItem != null when same-ID remote is an unrelated record)
  for (const [lk, lItem] of lMap.entries()) {
    const bItem = bMap.get(lk) || null;
    const sameIdRemote = rMap.get(lk) || null;
    const sameIdMismatch = Boolean(sameIdRemote && !sameTxIdentity(sameIdRemote, lItem));
    if (sameIdRemote && !sameIdMismatch) continue;
    if (bItem && !sameIdMismatch) continue;
    for (const [rk, rItem] of rMap.entries()) {
      if (rk === lk || remoteToLocal.has(rk) || lMap.has(rk)) continue;
      if (sameTxIdentity(rItem, lItem)) {
        localToRemote.set(lk, rk);
        remoteToLocal.set(rk, lk);
        break;
      }
    }
  }

  // Round 2: symmetric pairing when local re-indexed IDs (e.g. remote=[1,2:X], local=[1,2:Y,3:X])
  for (const [rk, rItem] of rMap.entries()) {
    if (remoteToLocal.has(rk)) continue;
    const bItem = bMap.get(rk) || null;
    const sameIdLocal = lMap.get(rk) || null;
    const sameIdMismatch = Boolean(sameIdLocal && !sameTxIdentity(sameIdLocal, rItem));
    if (sameIdLocal && !sameIdMismatch) continue;
    if (bItem && !sameIdMismatch) continue;
    for (const [lk, lItem] of lMap.entries()) {
      if (lk === rk || localToRemote.has(lk) || rMap.has(lk)) continue;
      if (sameTxIdentity(lItem, rItem)) {
        localToRemote.set(lk, rk);
        remoteToLocal.set(rk, lk);
        break;
      }
    }
  }

  const merged = [];
  for (const k of allKeys) {
    const bItem = bMap.get(k) || null;
    const rItem = rMap.get(k) || null;
    const lItem = lMap.get(k) || null;
    const recordKey = `transactions:${k}`;

    if (remoteToLocal.has(k)) {
      const matchedLk = remoteToLocal.get(k);
      const matchedL = lMap.get(matchedLk);
      const matchedB = bMap.get(matchedLk) || bItem || null;
      const alignedBase = matchedB ? { ...matchedB, id: rItem.id } : null;
      merged.push(
        mergeObjectFields(alignedBase, rItem, { ...matchedL, id: rItem.id }, remoteTs, localTs, preferLocalOnTie, {
          ...ctx,
          recordKey,
          remoteRecordKey: recordKey,
          localRecordKey: `transactions:${matchedLk}`
        })
      );
      if (lItem && !localToRemote.has(k) && (!bItem || !sameTxIdentity(lItem, bItem))) {
        maxId += 1;
        merged.push({ ...lItem, id: maxId });
        copySingleSideClock(ctx.localClocks, ctx.mergedClocks, recordKey, `transactions:${maxId}`, ctx.nowMs);
      }
      continue;
    }

    if (localToRemote.has(k)) {
      if (rItem && (!bItem || !sameTxIdentity(rItem, bItem))) {
        merged.push({ ...rItem });
        copySingleSideClock(ctx.remoteClocks, ctx.mergedClocks, recordKey, recordKey, ctx.nowMs);
      }
      continue;
    }

    if (rItem && lItem) {
      if (bItem || sameTxIdentity(rItem, lItem)) {
        merged.push(
          mergeObjectFields(bItem, rItem, lItem, remoteTs, localTs, preferLocalOnTie, { ...ctx, recordKey })
        );
      } else {
        merged.push({ ...lItem });
        copySingleSideClock(ctx.localClocks, ctx.mergedClocks, recordKey, recordKey, ctx.nowMs);
        maxId += 1;
        merged.push({ ...rItem, id: maxId });
        copySingleSideClock(ctx.remoteClocks, ctx.mergedClocks, recordKey, `transactions:${maxId}`, ctx.nowMs);
      }
    } else if (lItem && !rItem) {
      if (!bItem) {
        merged.push({ ...lItem });
        copySingleSideClock(ctx.localClocks, ctx.mergedClocks, recordKey, recordKey, ctx.nowMs);
      }
    } else if (rItem && !lItem) {
      if (!bItem) {
        merged.push({ ...rItem });
        copySingleSideClock(ctx.remoteClocks, ctx.mergedClocks, recordKey, recordKey, ctx.nowMs);
      }
    }
  }

  merged.sort((a, b) => (b.dateMillis || 0) - (a.dateMillis || 0));
  return merged;
}

/**
 * 3-way Debt Manager merge: people by shared ID intersection (matching Android),
 * falling back to normalized name; nested entries by UUID.
 */
function mergeDebtManager(basePeople, remotePeople, localPeople, remoteTs, localTs, preferLocalOnTie, ctx) {
  const remoteIds = new Set(
    (remotePeople || []).map((p) => String(p?.id ?? '').trim()).filter(Boolean)
  );
  const localIds = new Set(
    (localPeople || []).map((p) => String(p?.id ?? '').trim()).filter(Boolean)
  );
  const sharedIds = new Set([...remoteIds].filter((id) => localIds.has(id)));
  const normKey = (p) => {
    const idVal = String(p?.id ?? '').trim();
    if (idVal && sharedIds.has(idVal)) return `id:${idVal}`;
    return debtPersonKey(p);
  };

  const bMap = new Map((basePeople || []).map((p) => [normKey(p), p]));
  const rMap = new Map((remotePeople || []).map((p) => [normKey(p), p]));
  const lMap = new Map((localPeople || []).map((p) => [normKey(p), p]));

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
        preferLocalOnTie,
        `debtManager:${k}:entry`,
        ctx
      ).sort((a, b) => (b.dateMillis || 0) - (a.dateMillis || 0));

      if (mergedEntries.length > 0) {
        const remoteNameKey = `debtManager:${debtPersonKey(rP)}`;
        const localNameKey = `debtManager:${debtPersonKey(lP)}`;
        const recordKey = `debtManager:${k}`;
        const meta = mergeObjectFields(
          bP ? { ...bP, entries: undefined } : null,
          { ...rP, entries: undefined },
          { ...lP, entries: undefined },
          remoteTs,
          localTs,
          preferLocalOnTie,
          {
            ...ctx,
            recordKey,
            remoteRecordKey: ctx.remoteClocks?.[recordKey] ? recordKey : remoteNameKey,
            localRecordKey: ctx.localClocks?.[recordKey] ? recordKey : localNameKey
          }
        );
        delete meta.entries;
        merged.push({ ...meta, entries: mergedEntries });
      }
    } else if (lP && !rP) {
      const srcKey = `debtManager:${ctx.localClocks?.[`debtManager:${k}`] ? k : debtPersonKey(lP)}`;
      if (!bP) {
        merged.push({ ...lP, entries: [...(lP.entries || [])] });
        copySingleSideClock(ctx.localClocks, ctx.mergedClocks, srcKey, `debtManager:${k}`, ctx.nowMs);
        for (const e of lP.entries || []) {
          copySingleSideClock(ctx.localClocks, ctx.mergedClocks, `debtManager:${k}:entry:${e.id}`, `debtManager:${k}:entry:${e.id}`, ctx.nowMs);
        }
      } else {
        const bEntryIds = new Set((bP.entries || []).map((e) => String(e.id)));
        const newLocalEntries = (lP.entries || []).filter((e) => !bEntryIds.has(String(e.id)));
        if (newLocalEntries.length > 0) {
          merged.push({ ...lP, entries: newLocalEntries });
          for (const e of newLocalEntries) {
            copySingleSideClock(ctx.localClocks, ctx.mergedClocks, `debtManager:${k}:entry:${e.id}`, `debtManager:${k}:entry:${e.id}`, ctx.nowMs);
          }
        }
      }
    } else if (rP && !lP) {
      const srcKey = `debtManager:${ctx.remoteClocks?.[`debtManager:${k}`] ? k : debtPersonKey(rP)}`;
      if (!bP) {
        merged.push({ ...rP, entries: [...(rP.entries || [])] });
        copySingleSideClock(ctx.remoteClocks, ctx.mergedClocks, srcKey, `debtManager:${k}`, ctx.nowMs);
        for (const e of rP.entries || []) {
          copySingleSideClock(ctx.remoteClocks, ctx.mergedClocks, `debtManager:${k}:entry:${e.id}`, `debtManager:${k}:entry:${e.id}`, ctx.nowMs);
        }
      } else {
        const bEntryIds = new Set((bP.entries || []).map((e) => String(e.id)));
        const newRemoteEntries = (rP.entries || []).filter((e) => !bEntryIds.has(String(e.id)));
        if (newRemoteEntries.length > 0) {
          merged.push({ ...rP, entries: newRemoteEntries });
          for (const e of newRemoteEntries) {
            copySingleSideClock(ctx.remoteClocks, ctx.mergedClocks, `debtManager:${k}:entry:${e.id}`, `debtManager:${k}:entry:${e.id}`, ctx.nowMs);
          }
        }
      }
    }
  }

  return merged;
}

/**
 * Merges a full LedgeKit backup snapshot (remote + local + optional base) silently
 * using Per-Field LWW-Map CRDT clocks.
 */
export function mergeBackupSnapshots(baseRaw, remoteRaw, localRaw, { preferLocalOnTie = true, nowMs = Date.now() } = {}) {
  if (!remoteRaw) return localRaw;
  if (!localRaw) return remoteRaw;

  const remoteTs = clampClockTs(remoteRaw.exportedAt, nowMs);
  const localTs = clampClockTs(localRaw.exportedAt || nowMs, nowMs);
  const base = baseRaw || null;

  const ctx = {
    remoteClocks: remoteRaw.syncFieldClocks || {},
    localClocks: localRaw.syncFieldClocks || loadFieldClocks() || {},
    mergedClocks: {},
    remoteDeviceId: String(remoteRaw.syncDeviceId || ''),
    localDeviceId: String(localRaw.syncDeviceId || getOrCreateDeviceId()),
    nowMs
  };

  const bPersons = new Set((base?.weightTracker?.persons || []).filter(Boolean));
  const rPersons = new Set((remoteRaw.weightTracker?.persons || []).filter(Boolean));
  const lPersons = new Set((localRaw.weightTracker?.persons || []).filter(Boolean));
  const wtPersons = [...new Set([...rPersons, ...lPersons])].filter((name) => {
    const inR = rPersons.has(name), inL = lPersons.has(name), inB = bPersons.has(name);
    return (inR && inL) || (!inB && (inR || inL));
  });
  const wtProfiles = mergeKeyedList(
    base?.weightTracker?.profiles || [],
    remoteRaw.weightTracker?.profiles || [],
    localRaw.weightTracker?.profiles || [],
    profileNameKey,
    remoteTs,
    localTs,
    preferLocalOnTie,
    'weightTracker.profiles',
    ctx
  );
  const mergedWeight = {
    ...(mergeObjectFields(
      base?.weightTracker ? { version: base.weightTracker.version, heightCm: base.weightTracker.heightCm, targetKg: base.weightTracker.targetKg } : null,
      remoteRaw.weightTracker ? { version: remoteRaw.weightTracker.version, heightCm: remoteRaw.weightTracker.heightCm, targetKg: remoteRaw.weightTracker.targetKg } : null,
      localRaw.weightTracker ? { version: localRaw.weightTracker.version, heightCm: localRaw.weightTracker.heightCm, targetKg: localRaw.weightTracker.targetKg } : null,
      remoteTs,
      localTs,
      preferLocalOnTie,
      { ...ctx, recordKey: 'weightTracker:meta' }
    ) || { heightCm: 172, targetKg: 70 }),
    ...(wtPersons.length ? { persons: wtPersons } : {}),
    ...(wtProfiles.length ? { profiles: wtProfiles } : {}),
    entries: mergeKeyedList(
      base?.weightTracker?.entries || [],
      remoteRaw.weightTracker?.entries || [],
      localRaw.weightTracker?.entries || [],
      weightEntryKey,
      remoteTs,
      localTs,
      preferLocalOnTie,
      'weightTracker.entries',
      ctx
    )
  };

  const mergedMileage = {
    profiles: mergeKeyedList(
      base?.mileage?.profiles || [],
      remoteRaw.mileage?.profiles || [],
      localRaw.mileage?.profiles || [],
      profileNameKey,
      remoteTs,
      localTs,
      preferLocalOnTie,
      'mileage.profiles',
      ctx
    ),
    entries: mergeKeyedList(
      base?.mileage?.entries || [],
      remoteRaw.mileage?.entries || [],
      localRaw.mileage?.entries || [],
      mileageEntryKey,
      remoteTs,
      localTs,
      preferLocalOnTie,
      'mileage.entries',
      ctx
    ),
    vehicles: mergeKeyedList(
      base?.mileage?.vehicles || [],
      remoteRaw.mileage?.vehicles || [],
      localRaw.mileage?.vehicles || [],
      idKey,
      remoteTs,
      localTs,
      preferLocalOnTie,
      'mileage.vehicles',
      ctx
    ),
    logs: mergeKeyedList(
      base?.mileage?.logs || [],
      remoteRaw.mileage?.logs || [],
      localRaw.mileage?.logs || [],
      idKey,
      remoteTs,
      localTs,
      preferLocalOnTie,
      'mileage.logs',
      ctx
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
      preferLocalOnTie,
      'khata.entries',
      ctx
    ),
    inventoryItems: mergeKeyedList(
      base?.businessKhataInventory?.inventoryItems || [],
      remoteRaw.businessKhataInventory?.inventoryItems || [],
      localRaw.businessKhataInventory?.inventoryItems || [],
      idKey,
      remoteTs,
      localTs,
      preferLocalOnTie,
      'khata.inventory',
      ctx
    )
  };

  return {
    app: 'LedgeKit',
    version: Math.max(Number(remoteRaw.version || 4), Number(localRaw.version || 4)),
    schemaVersion: Math.max(Number(remoteRaw.schemaVersion || 13), Number(localRaw.schemaVersion || 13)),
    exportedAt: clampClockTs(Math.max(remoteTs, localTs, nowMs), nowMs),
    syncDeviceId: ctx.localDeviceId,
    syncFieldClocks: ctx.mergedClocks,
    wallets: mergeKeyedList(base?.wallets, remoteRaw.wallets, localRaw.wallets, idKey, remoteTs, localTs, preferLocalOnTie, 'wallets', ctx),
    categories: mergeKeyedList(base?.categories, remoteRaw.categories, localRaw.categories, idKey, remoteTs, localTs, preferLocalOnTie, 'categories', ctx),
    transactions: mergeTransactions(base?.transactions, remoteRaw.transactions, localRaw.transactions, remoteTs, localTs, preferLocalOnTie, ctx),
    budgets: mergeKeyedList(base?.budgets, remoteRaw.budgets, localRaw.budgets, idKey, remoteTs, localTs, preferLocalOnTie, 'budgets', ctx),
    goals: mergeKeyedList(base?.goals, remoteRaw.goals, localRaw.goals, idKey, remoteTs, localTs, preferLocalOnTie, 'goals', ctx),
    associatedTitles: mergeKeyedList(base?.associatedTitles, remoteRaw.associatedTitles, localRaw.associatedTitles, titleKey, remoteTs, localTs, preferLocalOnTie, 'associatedTitles', ctx),
    vaultOrders: mergeKeyedList(base?.vaultOrders, remoteRaw.vaultOrders, localRaw.vaultOrders, vaultKey, remoteTs, localTs, preferLocalOnTie, 'vaultOrders', ctx),
    weightTracker: mergedWeight,
    recurringBills: mergeKeyedList(base?.recurringBills, remoteRaw.recurringBills, localRaw.recurringBills, idKey, remoteTs, localTs, preferLocalOnTie, 'recurringBills', ctx),
    splitBills: mergeKeyedList(base?.splitBills, remoteRaw.splitBills, localRaw.splitBills, idKey, remoteTs, localTs, preferLocalOnTie, 'splitBills', ctx),
    mileage: mergedMileage,
    businessKhataInventory: mergedKhata,
    debtManager: mergeDebtManager(base?.debtManager, remoteRaw.debtManager, localRaw.debtManager, remoteTs, localTs, preferLocalOnTie, ctx)
  };
}
