import { test } from 'node:test';
import assert from 'node:assert/strict';

import {
  computeUpdatedFieldClocks,
  mergeObjectFields,
  mergeBackupSnapshots
} from './sync-merge.js';
import { uploadDriveBackup } from './crypto-drive.js';
import { store } from './state.js';

const NOW = 1_767_000_000_000;
const DAY_MS = 86_400_000;

function baseSnap(overrides = {}) {
  return {
    app: 'LedgeKit',
    version: 4,
    schemaVersion: 13,
    exportedAt: NOW - 10_000,
    syncDeviceId: 'web_base',
    syncFieldClocks: {},
    wallets: [],
    categories: [],
    transactions: [],
    budgets: [],
    goals: [],
    associatedTitles: [],
    vaultOrders: [],
    weightTracker: { version: 2, heightCm: 172, targetKg: 70, entries: [] },
    recurringBills: [],
    splitBills: [],
    mileage: { profiles: [], entries: [], vehicles: [], logs: [] },
    businessKhataInventory: { khataEntries: [], inventoryItems: [] },
    debtManager: [],
    ...overrides
  };
}

test('two-round tx ID collision: remote re-indexed with bItem != null does not merge unrelated records or duplicate', () => {
  const tx1 = { id: 1, type: 'EXPENSE', amountPaise: 1000, dateMillis: 1000, title: 'Tea', note: '' };
  const txX = { id: 2, type: 'EXPENSE', amountPaise: 5000, dateMillis: 2000, title: 'Lunch', note: '' };
  const txY = { id: 2, type: 'EXPENSE', amountPaise: 9000, dateMillis: 3000, title: 'Cab', note: '' };
  const txXRemote = { ...txX, id: 3, note: 'Updated on remote' };

  const base = baseSnap({ transactions: [tx1, txX] });
  const local = baseSnap({ transactions: [tx1, txX], syncDeviceId: 'web_a' });
  const remote = baseSnap({ transactions: [tx1, txY, txXRemote], syncDeviceId: 'android_b' });

  const merged = mergeBackupSnapshots(base, remote, local, { nowMs: NOW });
  assert.equal(merged.transactions.length, 3);
  assert.deepEqual(
    merged.transactions.map((t) => ({ id: t.id, title: t.title, amountPaise: t.amountPaise, note: t.note })),
    [
      { id: 2, title: 'Cab', amountPaise: 9000, note: '' },
      { id: 3, title: 'Lunch', amountPaise: 5000, note: 'Updated on remote' },
      { id: 1, title: 'Tea', amountPaise: 1000, note: '' }
    ]
  );
});

test('two-round tx ID collision: local re-indexed symmetrically preserves all three transactions', () => {
  const tx1 = { id: 1, type: 'EXPENSE', amountPaise: 1000, dateMillis: 1000, title: 'Tea', note: '' };
  const txX = { id: 2, type: 'EXPENSE', amountPaise: 5000, dateMillis: 2000, title: 'Lunch', note: '' };
  const txY = { id: 2, type: 'EXPENSE', amountPaise: 9000, dateMillis: 3000, title: 'Cab', note: '' };
  const txXLocal = { ...txX, id: 3, note: 'Edited locally' };

  const base = baseSnap({ transactions: [tx1, txX] });
  const remote = baseSnap({ transactions: [tx1, txX], syncDeviceId: 'android_b' });
  const local = baseSnap({ transactions: [tx1, txY, txXLocal], syncDeviceId: 'web_a' });

  const merged = mergeBackupSnapshots(base, remote, local, { nowMs: NOW });
  assert.equal(merged.transactions.length, 3);
  const titles = merged.transactions.map((t) => t.title).sort();
  assert.deepEqual(titles, ['Cab', 'Lunch', 'Tea']);
  const lunch = merged.transactions.find((t) => t.title === 'Lunch');
  assert.equal(lunch.note, 'Edited locally');
  assert.equal(new Set(merged.transactions.map((t) => t.id)).size, 3);
});

test('two-round tx ID collision: normal edit of same tx does not duplicate', () => {
  const tx1 = { id: 1, type: 'EXPENSE', amountPaise: 1000, dateMillis: 1000, title: 'Tea', note: '' };
  const tx2 = { id: 2, type: 'EXPENSE', amountPaise: 5000, dateMillis: 2000, title: 'Coffee', note: '' };
  const tx2Edited = { ...tx2, amountPaise: 6500 };

  const base = baseSnap({ transactions: [tx1, tx2] });
  const local = baseSnap({ transactions: [tx1, tx2], syncDeviceId: 'web_a' });
  const remote = baseSnap({
    transactions: [tx1, tx2Edited],
    syncDeviceId: 'android_b',
    syncFieldClocks: { 'transactions:2': { amountPaise: NOW - 500 } }
  });

  const merged = mergeBackupSnapshots(base, remote, local, { nowMs: NOW });
  assert.equal(merged.transactions.length, 2);
  const coffee = merged.transactions.find((t) => t.id === 2);
  assert.equal(coffee.amountPaise, 6500);
});

test('extractRecordMap includes mileage.profiles and mileage.entries for field clocks (N3)', () => {
  const prev = baseSnap({
    mileage: {
      profiles: [{ id: 'mp1', name: 'Activa', tankLiters: 5 }],
      entries: [{ id: 'me1', dateMillis: 1000, odometerKm: 1200, liters: 3 }],
      vehicles: [],
      logs: []
    }
  });
  const next = baseSnap({
    mileage: {
      profiles: [{ id: 'mp1', name: 'Activa', tankLiters: 6 }],
      entries: [{ id: 'me1', dateMillis: 1000, odometerKm: 1250, liters: 3 }],
      vehicles: [],
      logs: []
    }
  });

  const clocks = computeUpdatedFieldClocks(prev, next, {}, NOW);
  assert.equal(clocks['mileage.profiles:activa']?.tankLiters, NOW);
  assert.equal(clocks['mileage.entries:me1']?.odometerKm, NOW);
});

test('weightTracker.persons performs 3-way deletion-aware merge', () => {
  const base = baseSnap({ weightTracker: { version: 2, heightCm: 172, targetKg: 70, persons: ['Alice', 'Bob'], entries: [] } });
  const local = baseSnap({ weightTracker: { version: 2, heightCm: 172, targetKg: 70, persons: ['Alice', 'Cara'], entries: [] } });
  const remote = baseSnap({ weightTracker: { version: 2, heightCm: 172, targetKg: 70, persons: ['Alice', 'Bob', 'Dan'], entries: [] } });

  const merged = mergeBackupSnapshots(base, remote, local, { nowMs: NOW });
  assert.deepEqual(merged.weightTracker.persons.sort(), ['Alice', 'Cara', 'Dan']);
});

test('unstamped local exportedAt=now does not overwrite explicitly clocked remote edit (#4)', () => {
  const olderClock = NOW - 60_000;
  const remote = baseSnap({
    exportedAt: NOW - 30_000,
    syncDeviceId: 'android_b',
    syncFieldClocks: { 'wallets:1': { name: olderClock } },
    wallets: [{ id: 1, name: 'HDFC Salary', initialBalancePaise: 10000 }]
  });
  const local = baseSnap({
    exportedAt: NOW,
    syncDeviceId: 'web_a',
    syncFieldClocks: {},
    wallets: [{ id: 1, name: 'HDFC Old', initialBalancePaise: 10000 }]
  });

  const merged = mergeBackupSnapshots(null, remote, local, { nowMs: NOW });
  assert.equal(merged.wallets[0].name, 'HDFC Salary');
  assert.equal(merged.syncFieldClocks['wallets:1'].name, olderClock);
});

test('future clock skew > 24h is clamped to now instead of propagating (#4)', () => {
  const farFuture = NOW + 10 * DAY_MS;
  const recentClock = NOW - 1_000;
  const remote = baseSnap({
    exportedAt: farFuture,
    syncDeviceId: 'android_b',
    syncFieldClocks: { 'wallets:1': { name: farFuture } },
    wallets: [{ id: 1, name: 'Skewed', initialBalancePaise: 10000 }]
  });
  const local = baseSnap({
    exportedAt: NOW,
    syncDeviceId: 'web_a',
    syncFieldClocks: { 'wallets:1': { name: recentClock } },
    wallets: [{ id: 1, name: 'Valid', initialBalancePaise: 10000 }]
  });

  const merged = mergeBackupSnapshots(null, remote, local, { nowMs: NOW });
  assert.equal(merged.exportedAt, NOW);
  assert.equal(merged.syncFieldClocks['wallets:1'].name, NOW);

  // Explicit field test: remote far-future clock clamped to NOW beats older valid clock NOW-1000,
  // while exportedAt and stored clock never exceed NOW.
  const fieldOnly = mergeObjectFields(
    null,
    { id: 1, name: 'Skewed' },
    { id: 1, name: 'Valid' },
    farFuture,
    NOW,
    true,
    {
      recordKey: 'wallets:1',
      remoteClocks: { 'wallets:1': { name: farFuture } },
      localClocks: { 'wallets:1': { name: recentClock } },
      mergedClocks: {},
      remoteDeviceId: 'android_b',
      localDeviceId: 'web_a',
      nowMs: NOW
    }
  );
  assert.equal(fieldOnly.name, 'Skewed');
});

test('deepEqual is recursive and key-order independent (#17c)', () => {
  const prev = baseSnap({
    splitBills: [{ id: 's1', name: 'Trip', meta: { a: 1, b: { x: 10, y: 20 } } }]
  });
  const next = baseSnap({
    splitBills: [{ id: 's1', name: 'Trip', meta: { b: { y: 20, x: 10 }, a: 1 } }]
  });

  const clocks = computeUpdatedFieldClocks(prev, next, {}, NOW);
  assert.equal(clocks['splitBills:s1'], undefined);

  // Also ensure 3-way merge recognizes no real change when only key order changed
  const base = { id: 1, meta: { a: 1, b: 2 } };
  const local = { id: 1, meta: { b: 2, a: 1 } };
  const remote = { id: 1, meta: { a: 1, b: 99 } };
  const merged = mergeObjectFields(base, remote, local, NOW, NOW + 500, true, {
    recordKey: 'splitBills:1',
    remoteClocks: { 'splitBills:1': { meta: NOW } },
    localClocks: { 'splitBills:1': { meta: NOW + 500 } },
    mergedClocks: {},
    nowMs: NOW + 1000
  });
  assert.deepEqual(merged.meta, { a: 1, b: 99 });
});

test('syncPaiseMirror updates amountPaise when only amount changed (#17b)', () => {
  const base = { id: 1, amountPaise: 10000, amount: 100 };
  const remote = { id: 1, amountPaise: 10000, amount: 100 };
  const local = { id: 1, amountPaise: 10000, amount: 150.25 };

  const mergedWithBase = mergeObjectFields(base, remote, local, NOW - 1000, NOW, true, {
    recordKey: 'transactions:1',
    remoteClocks: {},
    localClocks: {},
    mergedClocks: {},
    nowMs: NOW
  });
  assert.equal(mergedWithBase.amount, 150.25);
  assert.equal(mergedWithBase.amountPaise, 15025);

  const mergedNoBase = mergeObjectFields(null, remote, local, NOW - 1000, NOW, true, {
    recordKey: 'transactions:1',
    remoteClocks: {},
    localClocks: {},
    mergedClocks: {},
    nowMs: NOW
  });
  assert.equal(mergedNoBase.amount, 150.25);
  assert.equal(mergedNoBase.amountPaise, 15025);

  // Both changed: newer amount clock wins over older amountPaise clock
  const mergedClockWin = mergeObjectFields(
    null,
    { id: 1, amountPaise: 12000, amount: 120 },
    { id: 1, amountPaise: 10000, amount: 250 },
    NOW - 500,
    NOW,
    true,
    {
      recordKey: 'transactions:1',
      remoteClocks: { 'transactions:1': { amountPaise: NOW - 500, amount: NOW - 500 } },
      localClocks: { 'transactions:1': { amountPaise: NOW - 1000, amount: NOW } },
      mergedClocks: {},
      nowMs: NOW
    }
  );
  assert.equal(mergedClockWin.amount, 250);
  assert.equal(mergedClockWin.amountPaise, 25000);
});

test('empty-string clearing without base respects explicit newer clock (#17a)', () => {
  const ctxClear = {
    recordKey: 'transactions:1',
    remoteClocks: { 'transactions:1': { note: NOW - 5_000 } },
    localClocks: { 'transactions:1': { note: NOW - 1_000 } },
    mergedClocks: {},
    nowMs: NOW
  };
  const cleared = mergeObjectFields(
    null,
    { id: 1, note: 'Old note' },
    { id: 1, note: '' },
    NOW - 5_000,
    NOW - 1_000,
    true,
    ctxClear
  );
  assert.equal(cleared.note, '');
  assert.equal(ctxClear.mergedClocks['transactions:1'].note, NOW - 1_000);

  // Unstamped empty string must NOT clear an explicitly clocked value
  const kept = mergeObjectFields(
    null,
    { id: 1, note: 'Keep me' },
    { id: 1, note: '' },
    NOW - 5_000,
    NOW,
    true,
    {
      recordKey: 'transactions:1',
      remoteClocks: { 'transactions:1': { note: NOW - 5_000 } },
      localClocks: {},
      mergedClocks: {},
      nowMs: NOW
    }
  );
  assert.equal(kept.note, 'Keep me');
});

test('mergeDebtManager matches renamed persons by sharedIds intersection (#19)', () => {
  const base = baseSnap({
    debtManager: [
      { id: 'dp_1', name: 'Alice', phone: '111', entries: [{ id: 'e1', kind: 'GAVE', amountPaise: 1000, dateMillis: 1000 }] }
    ]
  });
  const remote = baseSnap({
    syncDeviceId: 'android_b',
    syncFieldClocks: { 'debtManager:alicia': { name: NOW - 500 } },
    debtManager: [
      {
        id: 'dp_1',
        name: 'Alicia',
        phone: '111',
        entries: [
          { id: 'e1', kind: 'GAVE', amountPaise: 1000, dateMillis: 1000 },
          { id: 'e2', kind: 'GAVE', amountPaise: 2000, dateMillis: 2000 }
        ]
      }
    ]
  });
  const local = baseSnap({
    syncDeviceId: 'web_a',
    syncFieldClocks: { 'debtManager:alice': { phone: NOW - 1000 } },
    debtManager: [
      {
        id: 'dp_1',
        name: 'Alice',
        phone: '999',
        entries: [
          { id: 'e1', kind: 'GAVE', amountPaise: 1000, dateMillis: 1000 },
          { id: 'e3', kind: 'SETTLE_RECEIVED', amountPaise: 500, dateMillis: 3000 }
        ]
      }
    ]
  });

  const merged = mergeBackupSnapshots(base, remote, local, { nowMs: NOW });
  assert.equal(merged.debtManager.length, 1);
  assert.equal(merged.debtManager[0].id, 'dp_1');
  assert.equal(merged.debtManager[0].name, 'Alicia');
  assert.equal(merged.debtManager[0].phone, '999');
  assert.deepEqual(
    merged.debtManager[0].entries.map((e) => e.id).sort(),
    ['e1', 'e2', 'e3']
  );
});

test('state.js getDebtPersonStats uses netPrincipal matching Android (#18)', () => {
  const mixed = store.getDebtPersonStats({
    entries: [
      { kind: 'GAVE', amountPaise: 100000 },
      { kind: 'BORROWED', amountPaise: 60000 },
      { kind: 'SETTLE_RECEIVED', amountPaise: 10000 }
    ]
  });
  assert.equal(mixed.net, 30000);
  assert.equal(mixed.remaining, 30000);
  assert.equal(mixed.principal, 40000); // |100000 - 60000|, NOT max(100000, 60000)
  assert.equal(mixed.settled, 10000);
  assert.equal(mixed.pct, 25);

  const offsetting = store.getDebtPersonStats({
    entries: [
      { kind: 'GAVE', amountPaise: 50000 },
      { kind: 'BORROWED', amountPaise: 50000 }
    ]
  });
  assert.equal(offsetting.net, 0);
  assert.equal(offsetting.principal, 50000);
  assert.equal(offsetting.settled, 50000);
  assert.equal(offsetting.pct, 100);
});

test('uploadDriveBackup detects concurrent first-upload duplicates and cleans up loser (N1)', async () => {
  const originalFetch = globalThis.fetch;
  try {
    // Case 1: newer duplicate created -> deletes created file and throws DRIVE_REVISION_CONFLICT
    const calls = [];
    let listCount = 0;
    globalThis.fetch = async (url, init = {}) => {
      const method = init.method || 'GET';
      calls.push({ url, method });
      if (method === 'GET') {
        listCount += 1;
        if (listCount === 1) return new Response(JSON.stringify({ files: [] }), { status: 200 });
        return new Response(
          JSON.stringify({
            files: [
              { id: 'file_new', modifiedTime: '2026-12-28T08:00:02Z' },
              { id: 'file_old', modifiedTime: '2026-12-28T08:00:01Z' }
            ]
          }),
          { status: 200 }
        );
      }
      if (method === 'POST') {
        return new Response(JSON.stringify({ id: 'file_new' }), { status: 200 });
      }
      if (method === 'DELETE') {
        return new Response('', { status: 204 });
      }
      throw new Error(`Unexpected request: ${method} ${url}`);
    };

    await assert.rejects(
      () => uploadDriveBackup('tok', '{}'),
      (err) => err.code === 'DRIVE_REVISION_CONFLICT'
    );
    assert.ok(calls.some((c) => c.method === 'DELETE' && c.url.endsWith('/file_new')));

    // Case 2: our file is the older canonical file -> does NOT delete it, still throws conflict
    const calls2 = [];
    let listCount2 = 0;
    globalThis.fetch = async (url, init = {}) => {
      const method = init.method || 'GET';
      calls2.push({ url, method });
      if (method === 'GET') {
        listCount2 += 1;
        if (listCount2 === 1) return new Response(JSON.stringify({ files: [] }), { status: 200 });
        return new Response(
          JSON.stringify({
            files: [
              { id: 'file_other_new', modifiedTime: '2026-12-28T08:00:05Z' },
              { id: 'file_mine_old', modifiedTime: '2026-12-28T08:00:01Z' }
            ]
          }),
          { status: 200 }
        );
      }
      if (method === 'POST') {
        return new Response(JSON.stringify({ id: 'file_mine_old' }), { status: 200 });
      }
      throw new Error(`Unexpected request: ${method} ${url}`);
    };

    await assert.rejects(
      () => uploadDriveBackup('tok', '{}'),
      (err) => err.code === 'DRIVE_REVISION_CONFLICT'
    );
    assert.equal(calls2.some((c) => c.method === 'DELETE'), false);

    // Case 3: post-create list fails transiently -> returns created result
    let listCount3 = 0;
    globalThis.fetch = async (url, init = {}) => {
      const method = init.method || 'GET';
      if (method === 'GET') {
        listCount3 += 1;
        if (listCount3 === 1) return new Response(JSON.stringify({ files: [] }), { status: 200 });
        return new Response('boom', { status: 503 });
      }
      if (method === 'POST') {
        return new Response(JSON.stringify({ id: 'file_ok' }), { status: 200 });
      }
      throw new Error(`Unexpected request: ${method} ${url}`);
    };

    const res = await uploadDriveBackup('tok', '{}');
    assert.equal(res.id, 'file_ok');
  } finally {
    globalThis.fetch = originalFetch;
  }
});
