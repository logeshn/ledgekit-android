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
    addList('weightTracker.profiles', snap.weightTracker.profiles, (p) => String(p?.name || '').trim().toLowerCase() || String(p?.id || ''));
    addList('weightTracker.entries', snap.weightTracker.entries, weightEntryKey);
  }
  if (snap.mileage) {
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

  const recRemoteTs = Number(remoteObj.updatedAt || remoteObj.dateMillis || remoteTs || 0);
  const recLocalTs = Number(localObj.updatedAt || localObj.dateMillis || localTs || 0);
  const rFieldMap = clockCtx?.remoteClocks?.[clockCtx.recordKey] || {};
  const lFieldMap = clockCtx?.localClocks?.[clockCtx.recordKey] || {};
  const mergedFieldMap = {};

  const keys = new Set([...Object.keys(remoteObj), ...Object.keys(localObj)]);
  const out = {};

  for (const k of keys) {
    const rVal = remoteObj[k];
    const lVal = localObj[k];
    const rFieldTs = Number(rFieldMap[k] || recRemoteTs);
    const lFieldTs = Number(lFieldMap[k] || recLocalTs);

    if (deepEqual(rVal, lVal)) {
      out[k] = lVal;
      const maxTs = Math.max(Number(rFieldMap[k] || 0), Number(lFieldMap[k] || 0));
      if (maxTs > 0) mergedFieldMap[k] = maxTs;
      continue;
    }

    if (baseObj && Object.prototype.hasOwnProperty.call(baseObj, k)) {
      const bVal = baseObj[k];
      const lChanged = !deepEqual(lVal, bVal);
      const rChanged = !deepEqual(rVal, bVal);
      if (lChanged && !rChanged) {
        out[k] = lVal;
        mergedFieldMap[k] = lFieldTs;
      } else if (rChanged && !lChanged) {
        out[k] = rVal;
        mergedFieldMap[k] = rFieldTs;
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
        mergedFieldMap[k] = picked.ts;
      }
    } else {
      if (isEmptyVal(rVal) && !isEmptyVal(lVal)) {
        out[k] = lVal;
        mergedFieldMap[k] = lFieldTs;
      } else if (isEmptyVal(lVal) && !isEmptyVal(rVal)) {
        out[k] = rVal;
        mergedFieldMap[k] = rFieldTs;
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
        mergedFieldMap[k] = picked.ts;
      }
    }
  }

  if (clockCtx?.mergedClocks && clockCtx.recordKey && Object.keys(mergedFieldMap).length > 0) {
    clockCtx.mergedClocks[clockCtx.recordKey] = mergedFieldMap;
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

function copySingleSideClock(sourceClocks, mergedClocks, recordKey, newKey = recordKey) {
  if (sourceClocks?.[recordKey]) {
    mergedClocks[newKey] = { ...sourceClocks[recordKey] };
  }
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
        copySingleSideClock(ctx.localClocks, ctx.mergedClocks, recordKey);
      }
    } else if (rItem && !lItem) {
      if (!bItem) {
        merged.push({ ...rItem });
        copySingleSideClock(ctx.remoteClocks, ctx.mergedClocks, recordKey);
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
  for (const [lk, lItem] of lMap.entries()) {
    const bItem = bMap.get(lk) || null;
    const sameIdRemote = rMap.get(lk) || null;
    if (bItem || (sameIdRemote && sameTxIdentity(sameIdRemote, lItem))) continue;
    for (const [rk, rItem] of rMap.entries()) {
      if (rk === lk || remoteToLocal.has(rk) || lMap.has(rk)) continue;
      if (sameTxIdentity(rItem, lItem)) {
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
      merged.push(
        mergeObjectFields(null, rItem, { ...matchedL, id: rItem.id }, remoteTs, localTs, preferLocalOnTie, {
          ...ctx,
          recordKey
        })
      );
      continue;
    }

    if (localToRemote.has(k)) {
      if (rItem && !bItem) {
        merged.push({ ...rItem });
        copySingleSideClock(ctx.remoteClocks, ctx.mergedClocks, recordKey);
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
        copySingleSideClock(ctx.localClocks, ctx.mergedClocks, recordKey);
        maxId += 1;
        merged.push({ ...rItem, id: maxId });
        copySingleSideClock(ctx.remoteClocks, ctx.mergedClocks, recordKey, `transactions:${maxId}`);
      }
    } else if (lItem && !rItem) {
      if (!bItem) {
        merged.push({ ...lItem });
        copySingleSideClock(ctx.localClocks, ctx.mergedClocks, recordKey);
      }
    } else if (rItem && !lItem) {
      if (!bItem) {
        merged.push({ ...rItem });
        copySingleSideClock(ctx.remoteClocks, ctx.mergedClocks, recordKey);
      }
    }
  }

  merged.sort((a, b) => (b.dateMillis || 0) - (a.dateMillis || 0));
  return merged;
}

/**
 * 3-way Debt Manager merge: people by normalized name, nested entries by UUID.
 */
function mergeDebtManager(basePeople, remotePeople, localPeople, remoteTs, localTs, preferLocalOnTie, ctx) {
  const bMap = new Map((basePeople || []).map((p) => [debtPersonKey(p), p]));
  const rMap = new Map((remotePeople || []).map((p) => [debtPersonKey(p), p]));
  const lMap = new Map((localPeople || []).map((p) => [debtPersonKey(p), p]));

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
        const meta = mergeObjectFields(
          bP ? { ...bP, entries: undefined } : null,
          { ...rP, entries: undefined },
          { ...lP, entries: undefined },
          remoteTs,
          localTs,
          preferLocalOnTie,
          { ...ctx, recordKey: `debtManager:${k}` }
        );
        delete meta.entries;
        merged.push({ ...meta, entries: mergedEntries });
      }
    } else if (lP && !rP) {
      if (!bP) {
        merged.push({ ...lP, entries: [...(lP.entries || [])] });
        copySingleSideClock(ctx.localClocks, ctx.mergedClocks, `debtManager:${k}`);
        for (const e of lP.entries || []) {
          copySingleSideClock(ctx.localClocks, ctx.mergedClocks, `debtManager:${k}:entry:${e.id}`);
        }
      } else {
        const bEntryIds = new Set((bP.entries || []).map((e) => String(e.id)));
        const newLocalEntries = (lP.entries || []).filter((e) => !bEntryIds.has(String(e.id)));
        if (newLocalEntries.length > 0) {
          merged.push({ ...lP, entries: newLocalEntries });
          for (const e of newLocalEntries) {
            copySingleSideClock(ctx.localClocks, ctx.mergedClocks, `debtManager:${k}:entry:${e.id}`);
          }
        }
      }
    } else if (rP && !lP) {
      if (!bP) {
        merged.push({ ...rP, entries: [...(rP.entries || [])] });
        copySingleSideClock(ctx.remoteClocks, ctx.mergedClocks, `debtManager:${k}`);
        for (const e of rP.entries || []) {
          copySingleSideClock(ctx.remoteClocks, ctx.mergedClocks, `debtManager:${k}:entry:${e.id}`);
        }
      } else {
        const bEntryIds = new Set((bP.entries || []).map((e) => String(e.id)));
        const newRemoteEntries = (rP.entries || []).filter((e) => !bEntryIds.has(String(e.id)));
        if (newRemoteEntries.length > 0) {
          merged.push({ ...rP, entries: newRemoteEntries });
          for (const e of newRemoteEntries) {
            copySingleSideClock(ctx.remoteClocks, ctx.mergedClocks, `debtManager:${k}:entry:${e.id}`);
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
export function mergeBackupSnapshots(baseRaw, remoteRaw, localRaw, { preferLocalOnTie = true } = {}) {
  if (!remoteRaw) return localRaw;
  if (!localRaw) return remoteRaw;

  const remoteTs = Number(remoteRaw.exportedAt || 0);
  const localTs = Number(localRaw.exportedAt || Date.now());
  const base = baseRaw || null;

  const ctx = {
    remoteClocks: remoteRaw.syncFieldClocks || {},
    localClocks: localRaw.syncFieldClocks || loadFieldClocks() || {},
    mergedClocks: {},
    remoteDeviceId: String(remoteRaw.syncDeviceId || ''),
    localDeviceId: String(localRaw.syncDeviceId || getOrCreateDeviceId())
  };

  const profileNameKey = (p) => String(p?.name || '').trim().toLowerCase() || String(p?.id || '');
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

  const mileageEntryKey = (e) => String(e?.id || `${e?.dateMillis || 0}_${e?.odometerKm || 0}`);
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
    exportedAt: Math.max(remoteTs, localTs, Date.now()),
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
