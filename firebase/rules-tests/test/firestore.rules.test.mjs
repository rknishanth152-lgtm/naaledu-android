// Naaledu — Firestore Security Rules emulator suite.
// Run from the repo root:
//   firebase emulators:exec --only firestore "npm --prefix firebase/rules-tests test"
//
// Cast: Son = Owner of Our Farm (Farm A), Amma = Member of Farm A,
//       Uncle = Owner of Farm B (must never touch Farm A), Cousin = new user joining via invite.

import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { dirname, resolve } from 'node:path';
import {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} from '@firebase/rules-unit-testing';
import {
  doc,
  getDoc,
  getDocs,
  setDoc,
  updateDoc,
  deleteDoc,
  collection,
  writeBatch,
  deleteField,
  Bytes,
} from 'firebase/firestore';

const here = dirname(fileURLToPath(import.meta.url));
const RULES = readFileSync(resolve(here, '../../firestore.rules'), 'utf8');
const PROJECT_ID = process.env.GCLOUD_PROJECT || 'demo-naaledu';

const FARM_A = 'farmA';
const FARM_B = 'farmB';
const SON = 'sonUid';
const AMMA = 'ammaUid';
const UNCLE = 'uncleUid';
const COUSIN = 'cousinUid';

const W1 = 'w1';
const W2 = 'w2';
const GROUP = 'g1';
const WEEK_START = '2026-12-06';
const WEEK_END = '2026-12-12';
const LOCKED_DATE = '2026-12-07';
const OPEN_DATE = '2026-12-14';
const SETTLEMENT_ID = `${WEEK_START}_${WEEK_END}_${W1}`;
const T0 = 1765000000000; // fixed 13-digit epoch ms used in docs

let env;

// ---------------------------------------------------------------- payload builders

const farmDoc = (id, ownerUid, name) => ({
  id, name, ownerUid, settleDay: 'SATURDAY', createdAtEpochMs: T0,
});
const memberDoc = (farmId, uid, role, extra = {}) => ({
  uid, farmId, displayName: uid.replace('Uid', ''), role, joinedAtEpochMs: T0, ...extra,
});
const membershipDoc = (farmId, role) => ({
  farmId, farmName: 'Our Farm', role, joinedAtEpochMs: T0,
});
const groupDoc = (farmId, id, name = 'Paddy crew') => ({
  id, farmId, name, color: 'TEAL', active: true,
});
const workerDoc = (farmId, id, wage = 45000, groupId = GROUP) => ({
  id, farmId, name: `Worker ${id}`, gender: 'WOMAN', groupId,
  dailyWagePaise: wage, status: 'ACTIVE', photoVersion: 0,
});
const wageHistoryId = (workerId, validFrom, createdMs = T0) => `${workerId}_${validFrom}_${createdMs}`;
const wageHistoryDoc = (farmId, workerId, wage, validFrom, createdMs = T0) => ({
  id: wageHistoryId(workerId, validFrom, createdMs), farmId, workerId,
  dailyWagePaise: wage, validFrom,
});
const markOf = (mark) => ({ mark, atEpochMs: T0 });
const attendanceMerge = (farmId, workerId, date, uid, mark) => ({
  farmId, workerId, date, marks: { [uid]: markOf(mark) },
});
const moneyDoc = (farmId, id, workerId, date, addedByUid, overrides = {}) => ({
  id, farmId, workerId, date, type: 'ADVANCE', amountPaise: 20000,
  reason: null, note: null, addedByUid, addedAtEpochMs: T0, deleted: false, ...overrides,
});
const settlementDoc = (farmId, status, paidByUid, overrides = {}) => ({
  id: SETTLEMENT_ID, farmId, workerId: W1, weekStart: WEEK_START, weekEnd: WEEK_END,
  wagesPaise: 270000, extrasPaise: 0, cutsPaise: 0, advancesPaise: 20000,
  carriedInPaise: 0, adjustmentPaise: 0, paidAmountPaise: 250000, carriedOutPaise: 0,
  status, paymentMode: 'CASH',
  paidByUid: status === 'NEW' ? null : paidByUid,
  paidAtEpochMs: status === 'NEW' ? null : T0,
  ...overrides,
});
const weekDates = () => {
  const out = {};
  for (let d = 6; d <= 12; d++) out[`2026-12-${String(d).padStart(2, '0')}`] = SETTLEMENT_ID;
  return out;
};
const lockDoc = (farmId, workerId, lockedDates) => ({
  farmId, workerId, lockedDates, updatedAtEpochMs: T0,
});
const photoDoc = (farmId, workerId, size) => ({
  farmId, workerId, version: 1,
  photoBytes: Bytes.fromUint8Array(new Uint8Array(size).fill(7)),
  updatedAtEpochMs: T0,
});
const inviteDoc = (code, farmId, createdAtEpochMs, expiresAtEpochMs) => ({
  code, farmId, farmName: 'Our Farm', createdByUid: SON,
  createdAtEpochMs, expiresAtEpochMs, used: false,
});

// ---------------------------------------------------------------- contexts

const as = (uid) => env.authenticatedContext(uid).firestore();
const anon = () => env.unauthenticatedContext().firestore();
const son = () => as(SON);
const amma = () => as(AMMA);
const uncle = () => as(UNCLE);
const cousin = () => as(COUSIN);

const farmPath = (farmId, ...rest) => ['farms', farmId, ...rest].join('/');

async function seed(fn) {
  await env.withSecurityRulesDisabled(async (ctx) => fn(ctx.firestore()));
}

// ---------------------------------------------------------------- lifecycle

before(async () => {
  env = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules: RULES },
  });
});

after(async () => {
  if (env) await env.cleanup();
});

beforeEach(async () => {
  await env.clearFirestore();
  const now = Date.now();
  await seed(async (db) => {
    // Farm A: Son (Owner) + Amma (Member)
    await setDoc(doc(db, farmPath(FARM_A)), farmDoc(FARM_A, SON, 'Our Farm'));
    await setDoc(doc(db, farmPath(FARM_A, 'members', SON)), memberDoc(FARM_A, SON, 'OWNER'));
    await setDoc(doc(db, farmPath(FARM_A, 'members', AMMA)), memberDoc(FARM_A, AMMA, 'MEMBER'));
    await setDoc(doc(db, `users/${SON}/memberships/${FARM_A}`), membershipDoc(FARM_A, 'OWNER'));
    await setDoc(doc(db, `users/${AMMA}/memberships/${FARM_A}`), membershipDoc(FARM_A, 'MEMBER'));
    await setDoc(doc(db, farmPath(FARM_A, 'groups', GROUP)), groupDoc(FARM_A, GROUP));
    await setDoc(doc(db, farmPath(FARM_A, 'workers', W1)), workerDoc(FARM_A, W1, 45000));
    await setDoc(doc(db, farmPath(FARM_A, 'workerWageHistory', wageHistoryId(W1, '2026-11-01'))),
      wageHistoryDoc(FARM_A, W1, 45000, '2026-11-01'));
    await setDoc(doc(db, farmPath(FARM_A, 'workerPhotos', W1)), photoDoc(FARM_A, W1, 1024));
    await setDoc(doc(db, farmPath(FARM_A, 'attendance', `${OPEN_DATE}_${W1}`)),
      attendanceMerge(FARM_A, W1, OPEN_DATE, SON, 'PRESENT'));
    await setDoc(doc(db, farmPath(FARM_A, 'moneyEntries', 'm-seed')),
      moneyDoc(FARM_A, 'm-seed', W1, OPEN_DATE, SON));
    // W1's week 06..12 Dec is PAID and locked.
    await setDoc(doc(db, farmPath(FARM_A, 'settlements', SETTLEMENT_ID)), settlementDoc(FARM_A, 'PAID', SON));
    await setDoc(doc(db, farmPath(FARM_A, 'workerLocks', W1)), lockDoc(FARM_A, W1, weekDates()));
    await setDoc(doc(db, farmPath(FARM_A, 'attendance', `${LOCKED_DATE}_${W1}`)),
      attendanceMerge(FARM_A, W1, LOCKED_DATE, SON, 'PRESENT'));
    await setDoc(doc(db, farmPath(FARM_A, 'moneyEntries', 'm-locked')),
      moneyDoc(FARM_A, 'm-locked', W1, LOCKED_DATE, AMMA));

    // Farm B: Uncle (Owner)
    await setDoc(doc(db, farmPath(FARM_B)), farmDoc(FARM_B, UNCLE, 'Uncle Farm'));
    await setDoc(doc(db, farmPath(FARM_B, 'members', UNCLE)), memberDoc(FARM_B, UNCLE, 'OWNER'));

    // Invites for Farm A
    await setDoc(doc(db, 'invites/123456'), inviteDoc('123456', FARM_A, now - 60_000, now + 23 * 3600_000));
    await setDoc(doc(db, 'invites/654321'),
      inviteDoc('654321', FARM_A, now - 25 * 3600_000, now - 3600_000)); // expired 1h ago
  });
});

// =================================================================== 1. Unauthenticated

describe('Unauthenticated access', () => {
  const readPaths = [
    farmPath(FARM_A),
    farmPath(FARM_A, 'members', SON),
    farmPath(FARM_A, 'workers', W1),
    farmPath(FARM_A, 'workerPhotos', W1),
    farmPath(FARM_A, 'workerWageHistory', wageHistoryId(W1, '2026-11-01')),
    farmPath(FARM_A, 'attendance', `${OPEN_DATE}_${W1}`),
    farmPath(FARM_A, 'moneyEntries', 'm-seed'),
    farmPath(FARM_A, 'settlements', SETTLEMENT_ID),
    farmPath(FARM_A, 'workerLocks', W1),
    `users/${SON}/memberships/${FARM_A}`,
    'invites/123456',
  ];
  for (const p of readPaths) {
    it(`denies get ${p}`, async () => {
      await assertFails(getDoc(doc(anon(), p)));
    });
  }

  it('denies list of farms/{A}/workers', async () => {
    await assertFails(getDocs(collection(anon(), farmPath(FARM_A, 'workers'))));
  });

  it('denies creating a farm', async () => {
    await assertFails(setDoc(doc(anon(), farmPath('farmX')), farmDoc('farmX', 'nobody', 'X')));
  });

  it('denies writing a worker', async () => {
    await assertFails(setDoc(doc(anon(), farmPath(FARM_A, 'workers', 'wX')), workerDoc(FARM_A, 'wX')));
  });

  it('denies writing attendance', async () => {
    await assertFails(setDoc(doc(anon(), farmPath(FARM_A, 'attendance', `${OPEN_DATE}_${W2}`)),
      attendanceMerge(FARM_A, W2, OPEN_DATE, 'anon', 'PRESENT')));
  });

  it('denies arbitrary top-level collections', async () => {
    await assertFails(setDoc(doc(anon(), 'misc/x'), { a: 1 }));
  });
});

// =================================================================== 2. Cross-farm isolation

describe('Cross-farm isolation (Uncle of Farm B vs Our Farm A)', () => {
  const getPaths = {
    farm: farmPath(FARM_A),
    member: farmPath(FARM_A, 'members', SON),
    group: farmPath(FARM_A, 'groups', GROUP),
    worker: farmPath(FARM_A, 'workers', W1),
    workerPhoto: farmPath(FARM_A, 'workerPhotos', W1),
    workerWageHistory: farmPath(FARM_A, 'workerWageHistory', wageHistoryId(W1, '2026-11-01')),
    attendance: farmPath(FARM_A, 'attendance', `${OPEN_DATE}_${W1}`),
    moneyEntry: farmPath(FARM_A, 'moneyEntries', 'm-seed'),
    settlement: farmPath(FARM_A, 'settlements', SETTLEMENT_ID),
    workerLock: farmPath(FARM_A, 'workerLocks', W1),
    membershipOfSon: `users/${SON}/memberships/${FARM_A}`,
  };
  for (const [name, p] of Object.entries(getPaths)) {
    it(`denies get ${name}`, async () => {
      await assertFails(getDoc(doc(uncle(), p)));
    });
  }

  const listCols = ['members', 'groups', 'workers', 'workerPhotos', 'workerWageHistory', 'workerGroupHistory',
    'attendance', 'attendanceConflicts', 'moneyEntries', 'settlements', 'workerLocks'];
  for (const c of listCols) {
    it(`denies list farms/A/${c}`, async () => {
      await assertFails(getDocs(collection(uncle(), farmPath(FARM_A, c))));
    });
  }

  it('denies writing a worker', async () => {
    await assertFails(setDoc(doc(uncle(), farmPath(FARM_A, 'workers', 'wU')), workerDoc(FARM_A, 'wU')));
  });

  it('denies creating a worker + wage history batch', async () => {
    const db = uncle();
    const b = writeBatch(db);
    b.set(doc(db, farmPath(FARM_A, 'workers', 'wU')), workerDoc(FARM_A, 'wU', 50000));
    b.set(doc(db, farmPath(FARM_A, 'workerWageHistory', wageHistoryId('wU', OPEN_DATE))),
      wageHistoryDoc(FARM_A, 'wU', 50000, OPEN_DATE));
    await assertFails(b.commit());
  });

  it('denies appending workerWageHistory', async () => {
    await assertFails(setDoc(doc(uncle(), farmPath(FARM_A, 'workerWageHistory', wageHistoryId(W1, OPEN_DATE))),
      wageHistoryDoc(FARM_A, W1, 99900, OPEN_DATE)));
  });

  it('denies uploading/overwriting a workerPhoto', async () => {
    await assertFails(setDoc(doc(uncle(), farmPath(FARM_A, 'workerPhotos', W1)), photoDoc(FARM_A, W1, 2048)));
  });

  it('denies marking attendance', async () => {
    await assertFails(setDoc(doc(uncle(), farmPath(FARM_A, 'attendance', `${OPEN_DATE}_${W1}`)),
      attendanceMerge(FARM_A, W1, OPEN_DATE, UNCLE, 'ABSENT'), { merge: true }));
  });

  it('denies adding a money entry', async () => {
    await assertFails(setDoc(doc(uncle(), farmPath(FARM_A, 'moneyEntries', 'mU')),
      moneyDoc(FARM_A, 'mU', W1, OPEN_DATE, UNCLE)));
  });

  it('denies editing a group', async () => {
    await assertFails(updateDoc(doc(uncle(), farmPath(FARM_A, 'groups', GROUP)), { name: 'Hijacked' }));
  });

  it('denies voiding a settlement', async () => {
    await assertFails(updateDoc(doc(uncle(), farmPath(FARM_A, 'settlements', SETTLEMENT_ID)), { status: 'VOIDED' }));
  });

  it('denies joining Farm A as a member without an invite', async () => {
    await assertFails(setDoc(doc(uncle(), farmPath(FARM_A, 'members', UNCLE)), memberDoc(FARM_A, UNCLE, 'MEMBER')));
  });

  it('denies creating an invite for Farm A', async () => {
    const now = Date.now();
    const inv = { ...inviteDoc('111222', FARM_A, now, now + 3600_000), createdByUid: UNCLE };
    await assertFails(setDoc(doc(uncle(), 'invites/111222'), inv));
  });

  it('still allows Uncle to read his own Farm B', async () => {
    await assertSucceeds(getDoc(doc(uncle(), farmPath(FARM_B))));
  });
});

// =================================================================== 3. Per-worker wage RBAC

describe('Per-worker wage RBAC', () => {
  it('Member CAN create a new worker with initial dailyWagePaise + first wage history in one batch', async () => {
    const db = amma();
    const b = writeBatch(db);
    b.set(doc(db, farmPath(FARM_A, 'workers', W2)), workerDoc(FARM_A, W2, 50000));
    b.set(doc(db, farmPath(FARM_A, 'workerWageHistory', wageHistoryId(W2, OPEN_DATE))),
      wageHistoryDoc(FARM_A, W2, 50000, OPEN_DATE));
    await assertSucceeds(b.commit());
  });

  it('Member CANNOT write a first history row whose wage differs from the new worker', async () => {
    const db = amma();
    const b = writeBatch(db);
    b.set(doc(db, farmPath(FARM_A, 'workers', W2)), workerDoc(FARM_A, W2, 50000));
    b.set(doc(db, farmPath(FARM_A, 'workerWageHistory', wageHistoryId(W2, OPEN_DATE))),
      wageHistoryDoc(FARM_A, W2, 90000, OPEN_DATE));
    await assertFails(b.commit());
  });

  it('Member CANNOT create a worker with a zero wage', async () => {
    await assertFails(setDoc(doc(amma(), farmPath(FARM_A, 'workers', W2)), workerDoc(FARM_A, W2, 0)));
  });

  it('Member CAN edit dailyWagePaise and append workerWageHistory on an existing worker (mid-week wage change)', async () => {
    const db = amma();
    const b = writeBatch(db);
    b.update(doc(db, farmPath(FARM_A, 'workers', W1)), { dailyWagePaise: 60000 });
    b.set(doc(db, farmPath(FARM_A, 'workerWageHistory', wageHistoryId(W1, OPEN_DATE, T0 + 2))),
      wageHistoryDoc(FARM_A, W1, 60000, OPEN_DATE, T0 + 2));
    await assertSucceeds(b.commit());
  });

  it('Member CAN edit non-wage fields on an existing worker', async () => {
    await assertSucceeds(updateDoc(doc(amma(), farmPath(FARM_A, 'workers', W1)), { status: 'NOT_COMING' }));
  });

  it('Member CANNOT write a wage history row for a non-existent worker without creating that worker', async () => {
    await assertFails(setDoc(doc(amma(), farmPath(FARM_A, 'workerWageHistory', wageHistoryId('w-ghost', OPEN_DATE))),
      wageHistoryDoc(FARM_A, 'w-ghost', 60000, OPEN_DATE)));
  });

  it('Member CANNOT write a zero or negative wage on an existing worker', async () => {
    await assertFails(updateDoc(doc(amma(), farmPath(FARM_A, 'workers', W1)), { dailyWagePaise: 0 }));
    await assertFails(updateDoc(doc(amma(), farmPath(FARM_A, 'workers', W1)), { dailyWagePaise: -500 }));
  });

  it('Owner CAN edit a worker wage and append workerWageHistory', async () => {
    const db = son();
    const b = writeBatch(db);
    b.update(doc(db, farmPath(FARM_A, 'workers', W1)), { dailyWagePaise: 70000 });
    b.set(doc(db, farmPath(FARM_A, 'workerWageHistory', wageHistoryId(W1, OPEN_DATE, T0 + 1))),
      wageHistoryDoc(FARM_A, W1, 70000, OPEN_DATE, T0 + 1));
    await assertSucceeds(b.commit());
  });

  it('Nobody can edit or standalone-delete a workerWageHistory row while worker still exists', async () => {
    const p = farmPath(FARM_A, 'workerWageHistory', wageHistoryId(W1, '2026-11-01'));
    await assertFails(updateDoc(doc(son(), p), { dailyWagePaise: 1 }));
    await assertFails(deleteDoc(doc(son(), p)));
    await assertFails(deleteDoc(doc(amma(), p)));
  });

  it('Hard-deleting a newly registered worker deletes worker + wageHistory + groupHistory + photo in one batch', async () => {
    const ghId = 'gh-new-w2';
    const whId = wageHistoryId(W2, OPEN_DATE, T0 + 5);
    await seed(async (db) => {
      await setDoc(doc(db, farmPath(FARM_A, 'workers', W2)), workerDoc(FARM_A, W2, 50000, GROUP));
      await setDoc(doc(db, farmPath(FARM_A, 'workerWageHistory', whId)), wageHistoryDoc(FARM_A, W2, 50000, OPEN_DATE, T0 + 5));
      await setDoc(doc(db, farmPath(FARM_A, 'workerGroupHistory', ghId)), {
        farmId: FARM_A, workerId: W2, groupId: GROUP, gender: 'WOMAN', validFrom: OPEN_DATE,
      });
      await setDoc(doc(db, farmPath(FARM_A, 'workerPhotos', W2)), photoDoc(FARM_A, W2, 512));
    });

    const db = amma();
    const b = writeBatch(db);
    b.delete(doc(db, farmPath(FARM_A, 'workers', W2)));
    b.delete(doc(db, farmPath(FARM_A, 'workerWageHistory', whId)));
    b.delete(doc(db, farmPath(FARM_A, 'workerGroupHistory', ghId)));
    b.delete(doc(db, farmPath(FARM_A, 'workerPhotos', W2)));
    await assertSucceeds(b.commit());
  });

  it('Soft-deleting an existing worker (preserving ledger history) works cleanly for legacy docs without deleted field', async () => {
    await assertSucceeds(updateDoc(doc(amma(), farmPath(FARM_A, 'workers', W1)), {
      deleted: true,
      deletedAtEpochMs: T0 + 99,
      status: 'NOT_COMING',
      groupId: null,
    }));
  });

  it('Cross-farm Uncle CANNOT hard-delete or soft-delete a worker on Farm A', async () => {
    await assertFails(deleteDoc(doc(uncle(), farmPath(FARM_A, 'workers', W1))));
    await assertFails(updateDoc(doc(uncle(), farmPath(FARM_A, 'workers', W1)), {
      deleted: true,
      deletedAtEpochMs: T0 + 99,
      status: 'NOT_COMING',
      groupId: null,
    }));
  });

  it('Rejects a wage history id that does not match {workerId}_{validFrom}_{13-digit ms}', async () => {
    const bad = { ...wageHistoryDoc(FARM_A, W1, 70000, OPEN_DATE), id: 'oops' };
    await assertFails(setDoc(doc(son(), farmPath(FARM_A, 'workerWageHistory', 'oops')), bad));
  });
});

// =================================================================== 4. General RBAC

describe('General RBAC — Member (Amma)', () => {
  it('CAN mark attendance (own marks key)', async () => {
    await assertSucceeds(setDoc(doc(amma(), farmPath(FARM_A, 'attendance', `${OPEN_DATE}_${W1}`)),
      attendanceMerge(FARM_A, W1, OPEN_DATE, AMMA, 'HALF'), { merge: true }));
  });

  it('CAN add a money entry', async () => {
    await assertSucceeds(setDoc(doc(amma(), farmPath(FARM_A, 'moneyEntries', 'm-amma')),
      moneyDoc(FARM_A, 'm-amma', W1, OPEN_DATE, AMMA, { type: 'EXTRA', reason: 'OVERTIME' })));
  });

  it('CANNOT add a money entry attributed to someone else', async () => {
    await assertFails(setDoc(doc(amma(), farmPath(FARM_A, 'moneyEntries', 'm-spoof')),
      moneyDoc(FARM_A, 'm-spoof', W1, OPEN_DATE, SON)));
  });

  it('CAN upload a workerPhoto <= 64 KB', async () => {
    await assertSucceeds(setDoc(doc(amma(), farmPath(FARM_A, 'workerPhotos', W1)), photoDoc(FARM_A, W1, 40 * 1024)));
  });

  it('CAN create the first Settlement as PAID with its worker lock (offline WriteBatch shape)', async () => {
    await seed(async (db) => {
      await deleteDoc(doc(db, farmPath(FARM_A, 'settlements', SETTLEMENT_ID)));
      await deleteDoc(doc(db, farmPath(FARM_A, 'workerLocks', W1)));
    });
    const db = amma();
    const b = writeBatch(db);
    b.set(doc(db, farmPath(FARM_A, 'settlements', SETTLEMENT_ID)), settlementDoc(FARM_A, 'PAID', AMMA));
    b.set(doc(db, farmPath(FARM_A, 'workerLocks', W1)), lockDoc(FARM_A, W1, weekDates()), { merge: true });
    await assertSucceeds(b.commit());
  });

  it('CANNOT create a Settlement as PAID on behalf of someone else', async () => {
    await seed(async (db) => deleteDoc(doc(db, farmPath(FARM_A, 'settlements', SETTLEMENT_ID))));
    await assertFails(setDoc(doc(amma(), farmPath(FARM_A, 'settlements', SETTLEMENT_ID)),
      settlementDoc(FARM_A, 'PAID', SON)));
  });

  it('CANNOT write a Settlement with negative or absurd paise (bounds)', async () => {
    await seed(async (db) => setDoc(doc(db, farmPath(FARM_A, 'settlements', SETTLEMENT_ID)),
      settlementDoc(FARM_A, 'VOIDED', SON)));
    const ref = doc(amma(), farmPath(FARM_A, 'settlements', SETTLEMENT_ID));
    await assertFails(setDoc(ref, settlementDoc(FARM_A, 'PAID', AMMA, { paidAmountPaise: -100 })));
    await assertFails(setDoc(ref, settlementDoc(FARM_A, 'PAID', AMMA, { wagesPaise: 1000000001 })));
    await assertFails(setDoc(ref, settlementDoc(FARM_A, 'PAID', AMMA, { adjustmentPaise: -1000000001 })));
    await assertFails(setDoc(ref, settlementDoc(FARM_A, 'PAID', AMMA, { extrasPaise: 12.5 })));
  });

  it('CAN write a Settlement with a negative adjustment inside the bound', async () => {
    await seed(async (db) => setDoc(doc(db, farmPath(FARM_A, 'settlements', SETTLEMENT_ID)),
      settlementDoc(FARM_A, 'VOIDED', SON)));
    await assertSucceeds(setDoc(doc(amma(), farmPath(FARM_A, 'settlements', SETTLEMENT_ID)),
      settlementDoc(FARM_A, 'PAID', AMMA, { adjustmentPaise: -5000 })));
  });

  it('CAN re-settle VOIDED -> PAID', async () => {
    await seed(async (db) => setDoc(doc(db, farmPath(FARM_A, 'settlements', SETTLEMENT_ID)),
      settlementDoc(FARM_A, 'VOIDED', SON)));
    await assertSucceeds(setDoc(doc(amma(), farmPath(FARM_A, 'settlements', SETTLEMENT_ID)),
      settlementDoc(FARM_A, 'PAID', AMMA, { paidAmountPaise: 240000 })));
  });

  it('CAN edit a Group name and colour (without archiving)', async () => {
    await assertSucceeds(updateDoc(doc(amma(), farmPath(FARM_A, 'groups', GROUP)), { name: 'Cotton crew', color: 'BRONZE' }));
  });

  it('CAN create an active Group', async () => {
    await assertSucceeds(setDoc(doc(amma(), farmPath(FARM_A, 'groups', 'g2')), groupDoc(FARM_A, 'g2')));
  });

  it('CANNOT archive (soft-delete) a Group', async () => {
    await assertFails(updateDoc(doc(amma(), farmPath(FARM_A, 'groups', GROUP)), { active: false }));
  });

  it('CAN void a PAID Settlement and unlock its dates in workerLocks (Un-mark Paid)', async () => {
    const db = amma();
    const b = writeBatch(db);
    b.update(doc(db, farmPath(FARM_A, 'settlements', SETTLEMENT_ID)), { status: 'VOIDED' });
    const deletes = Object.fromEntries(Object.keys(weekDates()).map((d) => [d, deleteField()]));
    b.set(doc(db, farmPath(FARM_A, 'workerLocks', W1)),
      { farmId: FARM_A, workerId: W1, lockedDates: deletes, updatedAtEpochMs: T0 + 1 }, { merge: true });
    await assertSucceeds(b.commit());
  });

  it('CANNOT change amounts while voiding a PAID Settlement', async () => {
    await assertFails(updateDoc(doc(amma(), farmPath(FARM_A, 'settlements', SETTLEMENT_ID)),
      { status: 'VOIDED', paidAmountPaise: 1 }));
  });

  it('CANNOT double-pay a PAID Settlement', async () => {
    await assertFails(setDoc(doc(amma(), farmPath(FARM_A, 'settlements', SETTLEMENT_ID)),
      settlementDoc(FARM_A, 'PAID', AMMA)));
  });

  it('CANNOT remove a member', async () => {
    await seed(async (db) => setDoc(doc(db, farmPath(FARM_A, 'members', COUSIN)), memberDoc(FARM_A, COUSIN, 'MEMBER')));
    await assertFails(deleteDoc(doc(amma(), farmPath(FARM_A, 'members', COUSIN))));
  });

  it('CANNOT escalate her own role to OWNER', async () => {
    await assertFails(updateDoc(doc(amma(), farmPath(FARM_A, 'members', AMMA)), { role: 'OWNER' }));
  });

  it('CAN unlock a date in workerLocks on Un-mark Paid', async () => {
    await assertSucceeds(updateDoc(doc(amma(), farmPath(FARM_A, 'workerLocks', W1)),
      { [`lockedDates.${LOCKED_DATE}`]: deleteField(), updatedAtEpochMs: T0 + 1 }));
  });

  it('CANNOT repoint a locked date to another settlement id', async () => {
    await assertFails(updateDoc(doc(amma(), farmPath(FARM_A, 'workerLocks', W1)),
      { [`lockedDates.${LOCKED_DATE}`]: 'something-else', updatedAtEpochMs: T0 + 1 }));
  });

  it('CAN add new dates to workerLocks', async () => {
    await assertSucceeds(updateDoc(doc(amma(), farmPath(FARM_A, 'workerLocks', W1)),
      { [`lockedDates.2026-12-13`]: 'next-week', updatedAtEpochMs: T0 + 1 }));
  });
});

describe('General RBAC — Owner (Son)', () => {
  it('CAN edit a Group', async () => {
    await assertSucceeds(updateDoc(doc(son(), farmPath(FARM_A, 'groups', GROUP)), { name: 'Cotton crew' }));
  });

  it('CAN create a Group', async () => {
    await assertSucceeds(setDoc(doc(son(), farmPath(FARM_A, 'groups', 'g2')), groupDoc(FARM_A, 'g2')));
  });

  it('CAN void a PAID Settlement and remove its dates from workerLocks (Un-mark Paid)', async () => {
    const db = son();
    const b = writeBatch(db);
    b.update(doc(db, farmPath(FARM_A, 'settlements', SETTLEMENT_ID)), { status: 'VOIDED' });
    const deletes = Object.fromEntries(Object.keys(weekDates()).map((d) => [d, deleteField()]));
    b.set(doc(db, farmPath(FARM_A, 'workerLocks', W1)),
      { farmId: FARM_A, workerId: W1, lockedDates: deletes, updatedAtEpochMs: T0 + 1 }, { merge: true });
    await assertSucceeds(b.commit());
  });

  it('CANNOT change amounts while voiding', async () => {
    await assertFails(updateDoc(doc(son(), farmPath(FARM_A, 'settlements', SETTLEMENT_ID)),
      { status: 'VOIDED', paidAmountPaise: 1 }));
  });

  it('CANNOT double-pay a PAID Settlement either', async () => {
    await assertFails(setDoc(doc(son(), farmPath(FARM_A, 'settlements', SETTLEMENT_ID)),
      settlementDoc(FARM_A, 'PAID', SON)));
  });

  it('CAN remove a member', async () => {
    await assertSucceeds(deleteDoc(doc(son(), farmPath(FARM_A, 'members', AMMA))));
  });

  it('CANNOT remove himself (the Owner)', async () => {
    await assertFails(deleteDoc(doc(son(), farmPath(FARM_A, 'members', SON))));
  });

  it('CAN delete a worker', async () => {
    await assertSucceeds(deleteDoc(doc(son(), farmPath(FARM_A, 'workers', W1))));
  });

  it('Member CAN delete a worker in her own farm', async () => {
    await assertSucceeds(deleteDoc(doc(amma(), farmPath(FARM_A, 'workers', W1))));
  });
});

// =================================================================== 5. workerPhotos guard

describe('workerPhotos 64 KB Blob guard', () => {
  it('ALLOWS a Blob of exactly 65,536 bytes by a member', async () => {
    await assertSucceeds(setDoc(doc(amma(), farmPath(FARM_A, 'workerPhotos', W1)), photoDoc(FARM_A, W1, 65536)));
  });

  it('DENIES a Blob of 65,537 bytes', async () => {
    await assertFails(setDoc(doc(amma(), farmPath(FARM_A, 'workerPhotos', W1)), photoDoc(FARM_A, W1, 65537)));
  });

  it('DENIES a 200 KB Blob even for the Owner', async () => {
    await assertFails(setDoc(doc(son(), farmPath(FARM_A, 'workerPhotos', W1)), photoDoc(FARM_A, W1, 200 * 1024)));
  });

  it('DENIES photoBytes stored as a string instead of bytes', async () => {
    await assertFails(setDoc(doc(amma(), farmPath(FARM_A, 'workerPhotos', W1)),
      { ...photoDoc(FARM_A, W1, 10), photoBytes: 'not-bytes' }));
  });

  it('DENIES a photo doc for a mismatched workerId', async () => {
    await assertFails(setDoc(doc(amma(), farmPath(FARM_A, 'workerPhotos', W2)), photoDoc(FARM_A, W1, 1024)));
  });
});

// =================================================================== 6. Non-destructive attendance

describe('Non-destructive attendance marks', () => {
  const ref = (db) => doc(db, farmPath(FARM_A, 'attendance', `${OPEN_DATE}_${W1}`));

  it('Member CANNOT overwrite another member\'s key inside marks', async () => {
    await assertFails(setDoc(ref(amma()), attendanceMerge(FARM_A, W1, OPEN_DATE, SON, 'ABSENT'), { merge: true }));
  });

  it('Member CANNOT delete another member\'s key inside marks', async () => {
    await assertFails(updateDoc(ref(amma()), { [`marks.${SON}`]: deleteField() }));
  });

  it('Member CANNOT replace the whole marks map', async () => {
    await assertFails(updateDoc(ref(amma()), { marks: { [AMMA]: markOf('PRESENT') } }));
  });

  it('Member CAN write only marks.{ownUid}', async () => {
    await assertSucceeds(updateDoc(ref(amma()), { [`marks.${AMMA}`]: markOf('ABSENT') }));
  });

  it('Member CANNOT write an invalid mark value', async () => {
    await assertFails(updateDoc(ref(amma()), { [`marks.${AMMA}`]: { mark: 'OVERTIME', atEpochMs: T0 } }));
  });

  it('Member CANNOT create a new attendance doc carrying someone else\'s mark', async () => {
    await assertFails(setDoc(doc(amma(), farmPath(FARM_A, 'attendance', `${OPEN_DATE}_${W2}`)),
      attendanceMerge(FARM_A, W2, OPEN_DATE, SON, 'PRESENT')));
  });

  it('Member CAN write a resolution signed by herself', async () => {
    await assertSucceeds(setDoc(ref(amma()), {
      farmId: FARM_A, workerId: W1, date: OPEN_DATE,
      resolution: { mark: 'HALF', resolvedByUid: AMMA, resolvedAtEpochMs: T0 + 5 },
    }, { merge: true }));
  });

  it('Member CANNOT write a resolution signed as someone else', async () => {
    await assertFails(updateDoc(ref(amma()),
      { resolution: { mark: 'HALF', resolvedByUid: SON, resolvedAtEpochMs: T0 + 5 } }));
  });

  it('Member CANNOT change marks and resolution in the same write', async () => {
    await assertFails(updateDoc(ref(amma()), {
      [`marks.${AMMA}`]: markOf('HALF'),
      resolution: { mark: 'HALF', resolvedByUid: AMMA, resolvedAtEpochMs: T0 + 5 },
    }));
  });

  it('Nobody can delete an attendance doc', async () => {
    await assertFails(deleteDoc(ref(son())));
  });
});

// =================================================================== 7. Locked week enforcement

describe('Locked week enforcement (workerLocks)', () => {
  const lockedRef = (db) => doc(db, farmPath(FARM_A, 'attendance', `${LOCKED_DATE}_${W1}`));

  it('DENIES Member editing attendance on a locked date', async () => {
    await assertFails(setDoc(lockedRef(amma()),
      attendanceMerge(FARM_A, W1, LOCKED_DATE, AMMA, 'HALF'), { merge: true }));
  });

  it('DENIES the Owner editing attendance on a locked date too', async () => {
    await assertFails(setDoc(lockedRef(son()),
      attendanceMerge(FARM_A, W1, LOCKED_DATE, SON, 'ABSENT'), { merge: true }));
  });

  it('DENIES creating new attendance on another locked date of that week', async () => {
    await assertFails(setDoc(doc(amma(), farmPath(FARM_A, 'attendance', `2026-12-08_${W1}`)),
      attendanceMerge(FARM_A, W1, '2026-12-08', AMMA, 'PRESENT')));
  });

  it('DENIES adding a money entry on a locked date', async () => {
    await assertFails(setDoc(doc(amma(), farmPath(FARM_A, 'moneyEntries', 'm-new-locked')),
      moneyDoc(FARM_A, 'm-new-locked', W1, LOCKED_DATE, AMMA)));
  });

  it('DENIES soft-deleting a money entry on a locked date', async () => {
    await assertFails(updateDoc(doc(amma(), farmPath(FARM_A, 'moneyEntries', 'm-locked')), { deleted: true }));
  });

  it('ALLOWS another worker on the same date (lock is per worker)', async () => {
    await assertSucceeds(setDoc(doc(amma(), farmPath(FARM_A, 'attendance', `${LOCKED_DATE}_${W2}`)),
      attendanceMerge(FARM_A, W2, LOCKED_DATE, AMMA, 'PRESENT')));
  });

  it('ALLOWS edits again once the Owner voids the settlement and removes the date', async () => {
    const sdb = son();
    const b = writeBatch(sdb);
    b.update(doc(sdb, farmPath(FARM_A, 'settlements', SETTLEMENT_ID)), { status: 'VOIDED' });
    b.update(doc(sdb, farmPath(FARM_A, 'workerLocks', W1)),
      { [`lockedDates.${LOCKED_DATE}`]: deleteField(), updatedAtEpochMs: T0 + 1 });
    await assertSucceeds(b.commit());

    await assertSucceeds(setDoc(lockedRef(amma()),
      attendanceMerge(FARM_A, W1, LOCKED_DATE, AMMA, 'HALF'), { merge: true }));
    await assertSucceeds(setDoc(doc(amma(), farmPath(FARM_A, 'moneyEntries', 'm-after-void')),
      moneyDoc(FARM_A, 'm-after-void', W1, LOCKED_DATE, AMMA)));
    await assertSucceeds(updateDoc(doc(amma(), farmPath(FARM_A, 'moneyEntries', 'm-locked')), { deleted: true }));
  });
});

// =================================================================== 8. 24h invites

describe('24-hour invite security', () => {
  function joinBatch(db, code, role) {
    const b = writeBatch(db);
    b.set(doc(db, farmPath(FARM_A, 'members', COUSIN)), memberDoc(FARM_A, COUSIN, role, { inviteCode: code }));
    b.set(doc(db, `users/${COUSIN}/memberships/${FARM_A}`), membershipDoc(FARM_A, role));
    b.update(doc(db, `invites/${code}`), { used: true, usedByUid: COUSIN, usedAtEpochMs: Date.now() });
    return b;
  }

  it('DENIES list on /invites', async () => {
    await assertFails(getDocs(collection(cousin(), 'invites')));
  });

  it('ALLOWS an authenticated user to get an invite by its exact 6-digit code', async () => {
    await assertSucceeds(getDoc(doc(cousin(), 'invites/123456')));
  });

  it('Unexpired invite lets a new user join as MEMBER', async () => {
    await assertSucceeds(joinBatch(cousin(), '123456', 'MEMBER').commit());
  });

  it('DENIES escalation: joining with role OWNER via an invite', async () => {
    await assertFails(joinBatch(cousin(), '123456', 'OWNER').commit());
  });

  it('DENIES joining without redeeming the invite in the same batch', async () => {
    const db = cousin();
    const b = writeBatch(db);
    b.set(doc(db, farmPath(FARM_A, 'members', COUSIN)), memberDoc(FARM_A, COUSIN, 'MEMBER', { inviteCode: '123456' }));
    await assertFails(b.commit());
  });

  it('DENIES an expired invite (> 24h)', async () => {
    await assertFails(joinBatch(cousin(), '654321', 'MEMBER').commit());
  });

  it('DENIES re-using an invite that was already redeemed', async () => {
    await assertSucceeds(joinBatch(cousin(), '123456', 'MEMBER').commit());
    const db = as('secondCousinUid');
    const b = writeBatch(db);
    b.set(doc(db, farmPath(FARM_A, 'members', 'secondCousinUid')),
      memberDoc(FARM_A, 'secondCousinUid', 'MEMBER', { inviteCode: '123456' }));
    b.update(doc(db, 'invites/123456'), { used: true, usedByUid: 'secondCousinUid', usedAtEpochMs: Date.now() });
    await assertFails(b.commit());
  });

  it('DENIES creating an invite valid for more than 24h', async () => {
    const now = Date.now();
    await assertFails(setDoc(doc(son(), 'invites/222333'), inviteDoc('222333', FARM_A, now, now + 25 * 3600_000)));
  });

  it('ALLOWS a farm member to create a 24h invite', async () => {
    const now = Date.now();
    await assertSucceeds(setDoc(doc(son(), 'invites/222333'), inviteDoc('222333', FARM_A, now, now + 24 * 3600_000)));
  });
});

// =================================================================== 9. Optional groupId & membership

describe('Optional worker groupId & group assignment', () => {
  it('Member CAN create a worker with groupId: null + initial wage & group history in one batch', async () => {
    const db = amma();
    const b = writeBatch(db);
    b.set(doc(db, farmPath(FARM_A, 'workers', W2)), workerDoc(FARM_A, W2, 50000, null));
    b.set(doc(db, farmPath(FARM_A, 'workerWageHistory', wageHistoryId(W2, OPEN_DATE))),
      wageHistoryDoc(FARM_A, W2, 50000, OPEN_DATE));
    b.set(doc(db, farmPath(FARM_A, 'workerGroupHistory', 'gh-w2')), {
      farmId: FARM_A, workerId: W2, groupId: null, gender: 'WOMAN', validFrom: OPEN_DATE,
    });
    await assertSucceeds(b.commit());
  });

  it('Member CAN create a worker with groupId omitted', async () => {
    const payload = workerDoc(FARM_A, W2, 50000, null);
    delete payload.groupId;
    await assertSucceeds(setDoc(doc(amma(), farmPath(FARM_A, 'workers', W2)), payload));
  });

  it('DENIES creating a worker with empty string, numeric, or oversized groupId', async () => {
    await assertFails(setDoc(doc(amma(), farmPath(FARM_A, 'workers', W2)), workerDoc(FARM_A, W2, 50000, '')));
    await assertFails(setDoc(doc(amma(), farmPath(FARM_A, 'workers', W2)), workerDoc(FARM_A, W2, 50000, 123)));
    await assertFails(setDoc(doc(amma(), farmPath(FARM_A, 'workers', W2)),
      workerDoc(FARM_A, W2, 50000, 'g'.repeat(129))));
  });

  it('Member CAN assign an ungrouped worker to a group without changing their wage', async () => {
    await seed(async (db) => setDoc(doc(db, farmPath(FARM_A, 'workers', W2)), workerDoc(FARM_A, W2, 50000, null)));
    await assertSucceeds(updateDoc(doc(amma(), farmPath(FARM_A, 'workers', W2)), { groupId: GROUP }));
  });

  it('Member CAN remove a worker from a group (groupId: null) without changing their wage', async () => {
    await assertSucceeds(updateDoc(doc(amma(), farmPath(FARM_A, 'workers', W1)), { groupId: null }));
  });

  it('Member CAN update groupId and dailyWagePaise together with valid wage bounds', async () => {
    await assertSucceeds(updateDoc(doc(amma(), farmPath(FARM_A, 'workers', W1)), {
      groupId: null,
      dailyWagePaise: 90000,
    }));
  });

  it('Owner CAN archive a group and unassign its workers (groupId: null) in one batch', async () => {
    const db = son();
    const b = writeBatch(db);
    b.update(doc(db, farmPath(FARM_A, 'groups', GROUP)), { active: false });
    b.update(doc(db, farmPath(FARM_A, 'workers', W1)), { groupId: null });
    await assertSucceeds(b.commit());
  });

  it('Member CANNOT archive a group even while unassigning workers', async () => {
    const db = amma();
    const b = writeBatch(db);
    b.update(doc(db, farmPath(FARM_A, 'groups', GROUP)), { active: false });
    b.update(doc(db, farmPath(FARM_A, 'workers', W1)), { groupId: null });
    await assertFails(b.commit());
  });

  it('Cross-farm Uncle CANNOT create an ungrouped worker or edit groupId on Farm A', async () => {
    await assertFails(setDoc(doc(uncle(), farmPath(FARM_A, 'workers', 'wU')), workerDoc(FARM_A, 'wU', 50000, null)));
    await assertFails(updateDoc(doc(uncle(), farmPath(FARM_A, 'workers', W1)), { groupId: null }));
  });
});

// =================================================================== 10. Mixed-role two-farm isolation

describe('Two-farm mixed-role isolation (Son = OWNER of Farm A & MEMBER of Farm B)', () => {
  const WB1 = 'wb1';
  const WB2 = 'wb2';
  const GB1 = 'gb1';
  const SETTLE_B = `${WEEK_START}_${WEEK_END}_${WB1}`;

  beforeEach(async () => {
    // Give Son a MEMBER role on Farm B while keeping Son as OWNER of Farm A.
    await seed(async (db) => {
      await setDoc(doc(db, farmPath(FARM_B, 'members', SON)), memberDoc(FARM_B, SON, 'MEMBER'));
      await setDoc(doc(db, `users/${SON}/memberships/${FARM_B}`), membershipDoc(FARM_B, 'MEMBER'));
      await setDoc(doc(db, farmPath(FARM_B, 'groups', GB1)), groupDoc(FARM_B, GB1));
      await setDoc(doc(db, farmPath(FARM_B, 'workers', WB1)), workerDoc(FARM_B, WB1, 50000, GB1));
      await setDoc(doc(db, farmPath(FARM_B, 'settlements', SETTLE_B)),
        settlementDoc(FARM_B, 'PAID', UNCLE, { id: SETTLE_B, workerId: WB1 }));
      await setDoc(doc(db, farmPath(FARM_B, 'workerLocks', WB1)), {
        farmId: FARM_B, workerId: WB1, lockedDates: { [LOCKED_DATE]: SETTLE_B }, updatedAtEpochMs: 1000,
      });
    });
  });

  it('Son CAN perform Owner actions on Farm A (create group, change wage, void settlement)', async () => {
    await assertSucceeds(setDoc(doc(son(), farmPath(FARM_A, 'groups', 'gNew')), groupDoc(FARM_A, 'gNew')));
    await assertSucceeds(updateDoc(doc(son(), farmPath(FARM_A, 'workers', W1)), { dailyWagePaise: 62000 }));
    await assertSucceeds(updateDoc(doc(son(), farmPath(FARM_A, 'settlements', SETTLEMENT_ID)), { status: 'VOIDED' }));
  });

  it('Son CAN create/edit groups and change wages as a MEMBER of Farm B, but CANNOT archive Farm B groups', async () => {
    await assertSucceeds(setDoc(doc(son(), farmPath(FARM_B, 'groups', 'gNewB')), groupDoc(FARM_B, 'gNewB')));
    await assertSucceeds(updateDoc(doc(son(), farmPath(FARM_B, 'groups', GB1)), { name: 'Paddy Team' }));
    await assertFails(updateDoc(doc(son(), farmPath(FARM_B, 'groups', GB1)), { active: false }));
    await assertSucceeds(updateDoc(doc(son(), farmPath(FARM_B, 'workers', WB1)), { dailyWagePaise: 55000 }));
    await assertSucceeds(setDoc(doc(son(), farmPath(FARM_B, 'workerWageHistory', wageHistoryId(WB1, OPEN_DATE, T0 + 10))),
      wageHistoryDoc(FARM_B, WB1, 55000, OPEN_DATE, T0 + 10)));
  });

  it('Uncle (non-member of Farm A) CANNOT create or edit groups on Farm A', async () => {
    await assertFails(setDoc(doc(uncle(), farmPath(FARM_A, 'groups', 'gHack')), groupDoc(FARM_A, 'gHack')));
    await assertFails(updateDoc(doc(uncle(), farmPath(FARM_A, 'groups', GROUP)), { name: 'Hijacked' }));
  });

  it('Son CAN un-mark paid (void settlement + unlock workerLocks) as a MEMBER of Farm B, but CANNOT remove members', async () => {
    await assertSucceeds(updateDoc(doc(son(), farmPath(FARM_B, 'settlements', SETTLE_B)), { status: 'VOIDED' }));
    await assertSucceeds(updateDoc(doc(son(), farmPath(FARM_B, 'workerLocks', WB1)), {
      [`lockedDates.${LOCKED_DATE}`]: deleteField(), updatedAtEpochMs: 2000,
    }));
    await assertFails(deleteDoc(doc(son(), farmPath(FARM_B, 'members', UNCLE))));
  });

  it('Uncle (non-member of Farm A) CANNOT void Farm A settlements or unlock Farm A workerLocks', async () => {
    await assertFails(updateDoc(doc(uncle(), farmPath(FARM_A, 'settlements', SETTLEMENT_ID)), { status: 'VOIDED' }));
    await assertFails(updateDoc(doc(uncle(), farmPath(FARM_A, 'workerLocks', W1)), {
      [`lockedDates.${LOCKED_DATE}`]: deleteField(), updatedAtEpochMs: 2000,
    }));
  });

  it('Son CAN still perform normal Member actions on Farm B (mark attendance, add money, add worker with starting wage)', async () => {
    const db = son();
    await assertSucceeds(setDoc(doc(db, farmPath(FARM_B, 'attendance', `${OPEN_DATE}_${WB1}`)), {
      farmId: FARM_B, workerId: WB1, date: OPEN_DATE,
      marks: { [SON]: { mark: 'PRESENT', atEpochMs: 5000 } },
    }));
    await assertSucceeds(setDoc(doc(db, farmPath(FARM_B, 'moneyEntries', 'mb-new')), {
      id: 'mb-new', farmId: FARM_B, workerId: WB1, date: OPEN_DATE, type: 'EXTRA',
      amountPaise: 10000, reason: 'BONUS', note: null, addedByUid: SON, addedAtEpochMs: 5000, deleted: false,
    }));
    const b = writeBatch(db);
    b.set(doc(db, farmPath(FARM_B, 'workers', WB2)), workerDoc(FARM_B, WB2, 48000, null));
    b.set(doc(db, farmPath(FARM_B, 'workerWageHistory', wageHistoryId(WB2, OPEN_DATE))),
      wageHistoryDoc(FARM_B, WB2, 48000, OPEN_DATE));
    await assertSucceeds(b.commit());
  });
});

// =================================================================== 11. 28-worker batch incident regression

describe('28-worker past-date attendance batch regression (zero workerLocks, zero settlements)', () => {
  const FARM_28 = 'farm28';
  const PAST_DATE = '2026-12-14';
  const WORKER_IDS = Array.from({ length: 28 }, (_, i) => `worker_${String(i + 1).padStart(2, '0')}`);

  function chunkIds(ids, size) {
    const out = [];
    for (let i = 0; i < ids.length; i += size) out.push(ids.slice(i, i + size));
    return out;
  }

  beforeEach(async () => {
    await seed(async (db) => {
      await setDoc(doc(db, `farms/${FARM_28}`), farmDoc(FARM_28, SON, 'Big Farm'));
      await setDoc(doc(db, farmPath(FARM_28, 'members', SON)), memberDoc(FARM_28, SON, 'OWNER'));
      await setDoc(doc(db, farmPath(FARM_28, 'members', AMMA)), memberDoc(FARM_28, AMMA, 'MEMBER'));
      // Intentionally seed ZERO workerLocks and ZERO settlements, matching live farm zuiZctrcXDblTjlMsgDe.
      for (const wid of WORKER_IDS) {
        await setDoc(doc(db, farmPath(FARM_28, 'workers', wid)), workerDoc(FARM_28, wid, 45000, null));
      }
    });
  });

  it('rejects a single unchunked 28-worker WriteBatch (reproducing the 20-read rule cap)', async () => {
    const db = son();
    const batch = writeBatch(db);
    for (const wid of WORKER_IDS) {
      batch.set(
        doc(db, farmPath(FARM_28, 'attendance', `${PAST_DATE}_${wid}`)),
        attendanceMerge(FARM_28, wid, PAST_DATE, SON, 'PRESENT'),
        { merge: true },
      );
    }
    await assertFails(batch.commit());
  });

  it('saves all 28 workers on past date 2026-12-14 cleanly in <=8-worker chunks with 0 errors', async () => {
    const db = son();
    const chunks = chunkIds(WORKER_IDS, 8);
    if (chunks.map((c) => c.length).join(',') !== '8,8,8,4') {
      throw new Error(`Expected chunk sizes 8,8,8,4; got ${chunks.map((c) => c.length)}`);
    }

    for (const chunk of chunks) {
      const batch = writeBatch(db);
      for (const wid of chunk) {
        batch.set(
          doc(db, farmPath(FARM_28, 'attendance', `${PAST_DATE}_${wid}`)),
          attendanceMerge(FARM_28, wid, PAST_DATE, SON, 'PRESENT'),
          { merge: true },
        );
      }
      await assertSucceeds(batch.commit());
    }

    const snap = await assertSucceeds(getDocs(collection(db, `farms/${FARM_28}/attendance`)));
    if (snap.size !== 28) {
      throw new Error(`Expected 28 attendance docs for ${PAST_DATE}, got ${snap.size}`);
    }
  });

  it('updates all 28 docs a second time (same Owner + second Member) cleanly in 8-worker chunks', async () => {
    const ownerDb = son();
    const memberDb = amma();
    const chunks = chunkIds(WORKER_IDS, 8);

    // 1. Initial create by Owner (28 workers)
    for (const chunk of chunks) {
      const batch = writeBatch(ownerDb);
      for (const wid of chunk) {
        batch.set(
          doc(ownerDb, farmPath(FARM_28, 'attendance', `${PAST_DATE}_${wid}`)),
          attendanceMerge(FARM_28, wid, PAST_DATE, SON, 'PRESENT'),
          { merge: true },
        );
      }
      await assertSucceeds(batch.commit());
    }

    // 2. Update all 28 docs again by same Owner (e.g., changing half to HALF with newer timestamp)
    for (const chunk of chunks) {
      const batch = writeBatch(ownerDb);
      for (const wid of chunk) {
        batch.set(
          doc(ownerDb, farmPath(FARM_28, 'attendance', `${PAST_DATE}_${wid}`)),
          { farmId: FARM_28, workerId: wid, date: PAST_DATE, marks: { [SON]: { mark: 'HALF', atEpochMs: T0 + 5000 } } },
          { merge: true },
        );
      }
      await assertSucceeds(batch.commit());
    }

    // 3. Second family member (Amma) merges her own marks across all 28 docs
    for (const chunk of chunks) {
      const batch = writeBatch(memberDb);
      for (const wid of chunk) {
        batch.set(
          doc(memberDb, farmPath(FARM_28, 'attendance', `${PAST_DATE}_${wid}`)),
          { farmId: FARM_28, workerId: wid, date: PAST_DATE, marks: { [AMMA]: { mark: 'PRESENT', atEpochMs: T0 + 9000 } } },
          { merge: true },
        );
      }
      await assertSucceeds(batch.commit());
    }

    // Verify all 28 docs contain both Owner and Member marks intact
    const sample = await assertSucceeds(getDoc(doc(ownerDb, farmPath(FARM_28, 'attendance', `${PAST_DATE}_${WORKER_IDS[27]}`))));
    const marks = sample.data()?.marks;
    if (marks?.[SON]?.mark !== 'HALF' || marks?.[AMMA]?.mark !== 'PRESENT') {
      throw new Error(`Expected both SON=HALF and AMMA=PRESENT, got ${JSON.stringify(marks)}`);
    }
  });

  it('denies malformed empty marks map cleanly on attendance create without runtime crash', async () => {
    const db = son();
    await assertFails(
      setDoc(doc(db, farmPath(FARM_28, 'attendance', `${PAST_DATE}_${WORKER_IDS[0]}`)), {
        farmId: FARM_28,
        workerId: WORKER_IDS[0],
        date: PAST_DATE,
        marks: {},
      }),
    );
  });
});

// =================================================================== 12. Full End-to-End Owner & Member CRUD Regression

describe('Full End-to-End Core Workflow Regression (Owner & Family Member)', () => {
  const ACTORS = [
    { label: 'Owner (Son)', uid: SON, db: () => son(), isOwner: true },
    { label: 'Family Member (Amma)', uid: AMMA, db: () => amma(), isOwner: false },
  ];

  function chunkIds(ids, size) {
    const out = [];
    for (let i = 0; i < ids.length; i += size) out.push(ids.slice(i, i + size));
    return out;
  }

  for (const actor of ACTORS) {
    describe(`As ${actor.label}`, () => {
      it('adds new worker WITH group + wageHistory + groupHistory + <=64KB photo', async () => {
        const db = actor.db();
        const wid = `w_grp_${actor.uid}`;
        const whId = wageHistoryId(wid, OPEN_DATE, T0 + 100);
        const b = writeBatch(db);
        b.set(doc(db, farmPath(FARM_A, 'workers', wid)), workerDoc(FARM_A, wid, 55000, GROUP));
        b.set(doc(db, farmPath(FARM_A, 'workerWageHistory', whId)), wageHistoryDoc(FARM_A, wid, 55000, OPEN_DATE, T0 + 100));
        b.set(doc(db, farmPath(FARM_A, 'workerGroupHistory', `gh_${wid}`)), {
          farmId: FARM_A, workerId: wid, groupId: GROUP, gender: 'WOMAN', validFrom: OPEN_DATE,
        });
        await assertSucceeds(b.commit());

        const pb = writeBatch(db);
        pb.set(doc(db, farmPath(FARM_A, 'workerPhotos', wid)), photoDoc(FARM_A, wid, 32 * 1024));
        pb.update(doc(db, farmPath(FARM_A, 'workers', wid)), { photoVersion: 1 });
        await assertSucceeds(pb.commit());
      });

      it('adds new worker WITHOUT group (groupId: null) + wageHistory + no photo', async () => {
        const db = actor.db();
        const wid = `w_nogrp_${actor.uid}`;
        const whId = wageHistoryId(wid, OPEN_DATE, T0 + 101);
        const b = writeBatch(db);
        b.set(doc(db, farmPath(FARM_A, 'workers', wid)), workerDoc(FARM_A, wid, 48000, null));
        b.set(doc(db, farmPath(FARM_A, 'workerWageHistory', whId)), wageHistoryDoc(FARM_A, wid, 48000, OPEN_DATE, T0 + 101));
        await assertSucceeds(b.commit());
      });

      it('edits worker (name, group, photo, active/NOT_COMING) and changes daily wage mid-week with baseline row', async () => {
        const db = actor.db();
        // Edit name, gender, group, status
        await assertSucceeds(updateDoc(doc(db, farmPath(FARM_A, 'workers', W1)), {
          name: 'Selvi Updated',
          gender: 'WOMAN',
          groupId: null,
          status: 'NOT_COMING',
        }));
        await assertSucceeds(updateDoc(doc(db, farmPath(FARM_A, 'workers', W1)), {
          groupId: GROUP,
          status: 'ACTIVE',
        }));
        // Update worker photo
        const pb = writeBatch(db);
        pb.set(doc(db, farmPath(FARM_A, 'workerPhotos', W1)), { ...photoDoc(FARM_A, W1, 16 * 1024), version: 2 });
        pb.update(doc(db, farmPath(FARM_A, 'workers', W1)), { photoVersion: 2 });
        await assertSucceeds(pb.commit());

        // Mid-week daily wage change with optional prior-day baseline preservation row (matches FarmRepositoryImpl)
        const wb = writeBatch(db);
        wb.update(doc(db, farmPath(FARM_A, 'workers', W1)), { dailyWagePaise: 52500 });
        wb.set(
          doc(db, farmPath(FARM_A, 'workerWageHistory', wageHistoryId(W1, '2026-12-15', T0 + 200))),
          wageHistoryDoc(FARM_A, W1, 45000, '2026-12-15', T0 + 200),
        );
        wb.set(
          doc(db, farmPath(FARM_A, 'workerWageHistory', wageHistoryId(W1, '2026-12-16', T0 + 201))),
          wageHistoryDoc(FARM_A, W1, 52500, '2026-12-16', T0 + 201),
        );
        await assertSucceeds(wb.commit());
      });

      it('hard-deletes a newly registered worker (worker + wageHistory + groupHistory + photo) AND soft-deletes an existing worker with history', async () => {
        const db = actor.db();
        const wid = `w_harddel_${actor.uid}`;
        const whId = wageHistoryId(wid, OPEN_DATE, T0 + 300);
        const ghId = `gh_harddel_${actor.uid}`;
        await seed(async (sdb) => {
          await setDoc(doc(sdb, farmPath(FARM_A, 'workers', wid)), { ...workerDoc(FARM_A, wid, 45000, GROUP), photoVersion: 1 });
          await setDoc(doc(sdb, farmPath(FARM_A, 'workerWageHistory', whId)), wageHistoryDoc(FARM_A, wid, 45000, OPEN_DATE, T0 + 300));
          await setDoc(doc(sdb, farmPath(FARM_A, 'workerGroupHistory', ghId)), {
            farmId: FARM_A, workerId: wid, groupId: GROUP, gender: 'WOMAN', validFrom: OPEN_DATE,
          });
          await setDoc(doc(sdb, farmPath(FARM_A, 'workerPhotos', wid)), photoDoc(FARM_A, wid, 1024));
        });

        // Hard-delete batch
        const hb = writeBatch(db);
        hb.delete(doc(db, farmPath(FARM_A, 'workers', wid)));
        hb.delete(doc(db, farmPath(FARM_A, 'workerWageHistory', whId)));
        hb.delete(doc(db, farmPath(FARM_A, 'workerGroupHistory', ghId)));
        hb.delete(doc(db, farmPath(FARM_A, 'workerPhotos', wid)));
        await assertSucceeds(hb.commit());

        // Soft-delete existing worker W1 (preserving ledger history)
        await assertSucceeds(updateDoc(doc(db, farmPath(FARM_A, 'workers', W1)), {
          deleted: true,
          deletedAtEpochMs: T0 + 305,
          status: 'NOT_COMING',
          groupId: null,
        }));
      });

      it('creates & edits group, assigns 30 workers in <=8-worker chunks, removes a worker, and respects Owner-only group archive', async () => {
        const db = actor.db();
        const gid = `grp_30_${actor.uid}`;
        const workerIds = Array.from({ length: 30 }, (_, i) => `gw_${actor.uid}_${String(i + 1).padStart(2, '0')}`);
        await seed(async (sdb) => {
          for (const wid of workerIds) {
            await setDoc(doc(sdb, farmPath(FARM_A, 'workers', wid)), workerDoc(FARM_A, wid, 45000, null));
          }
        });

        // Create & edit group
        await assertSucceeds(setDoc(doc(db, farmPath(FARM_A, 'groups', gid)), groupDoc(FARM_A, gid, 'Harvest Crew')));
        await assertSucceeds(updateDoc(doc(db, farmPath(FARM_A, 'groups', gid)), { name: 'Paddy Harvest', color: 'ORCHID' }));

        // Chunked assign of 30 workers (8, 8, 8, 6)
        for (const chunk of chunkIds(workerIds, 8)) {
          const b = writeBatch(db);
          for (const wid of chunk) {
            b.update(doc(db, farmPath(FARM_A, 'workers', wid)), { groupId: gid });
          }
          await assertSucceeds(b.commit());
        }

        // Remove 1 worker from group
        await assertSucceeds(updateDoc(doc(db, farmPath(FARM_A, 'workers', workerIds[0])), { groupId: null }));

        // Chunked delete/archive group with remaining 29 workers (Owner allowed, Member denied)
        const remaining = workerIds.slice(1);
        const chunks = chunkIds(remaining, 8);
        if (actor.isOwner) {
          for (let idx = 0; idx < chunks.length; idx++) {
            const b = writeBatch(db);
            if (idx === 0) b.update(doc(db, farmPath(FARM_A, 'groups', gid)), { active: false });
            for (const wid of chunks[idx]) {
              b.update(doc(db, farmPath(FARM_A, 'workers', wid)), { groupId: null });
            }
            await assertSucceeds(b.commit());
          }
          const archivedGroup = await assertSucceeds(getDoc(doc(db, farmPath(FARM_A, 'groups', gid))));
          const preservedWorker = await assertSucceeds(getDoc(doc(db, farmPath(FARM_A, 'workers', remaining[28]))));
          if (archivedGroup.data()?.active !== false || preservedWorker.data()?.groupId !== null) {
            throw new Error('Expected archived group and ungrouped preserved worker');
          }
        } else {
          const b = writeBatch(db);
          b.update(doc(db, farmPath(FARM_A, 'groups', gid)), { active: false });
          for (const wid of chunks[0]) {
            b.update(doc(db, farmPath(FARM_A, 'workers', wid)), { groupId: null });
          }
          await assertFails(b.commit());
        }
      });

      it('saves 28-worker attendance on Today (2026-12-15) and Past Date (2026-12-14) in <=8-worker chunks while skipping locked workers', async () => {
        const db = actor.db();
        const today = '2026-12-15';
        const past = '2026-12-14';
        const ids = Array.from({ length: 28 }, (_, i) => `att28_${actor.uid}_${String(i + 1).padStart(2, '0')}`);
        const lockedIds = [ids[0], ids[1]];
        const unlockedIds = ids.slice(2);

        await seed(async (sdb) => {
          for (const wid of ids) {
            await setDoc(doc(sdb, farmPath(FARM_A, 'workers', wid)), workerDoc(FARM_A, wid, 45000, null));
          }
          // Lock 2 workers on past date (simulating already-paid workers)
          for (const wid of lockedIds) {
            await setDoc(
              doc(sdb, farmPath(FARM_A, 'workerLocks', wid)),
              lockDoc(FARM_A, wid, { [past]: `2026-12-13_2026-12-19_${wid}` }),
            );
          }
        });

        // Today: all 28 workers unlocked -> 8,8,8,4 chunks
        for (const chunk of chunkIds(ids, 8)) {
          const b = writeBatch(db);
          for (const wid of chunk) {
            b.set(
              doc(db, farmPath(FARM_A, 'attendance', `${today}_${wid}`)),
              attendanceMerge(FARM_A, wid, today, actor.uid, 'PRESENT'),
              { merge: true },
            );
          }
          await assertSucceeds(b.commit());
        }

        // Past date: skip the 2 locked workers -> 26 unlocked workers in 8,8,8,2 chunks
        for (const chunk of chunkIds(unlockedIds, 8)) {
          const b = writeBatch(db);
          for (const wid of chunk) {
            b.set(
              doc(db, farmPath(FARM_A, 'attendance', `${past}_${wid}`)),
              attendanceMerge(FARM_A, wid, past, actor.uid, 'HALF'),
              { merge: true },
            );
          }
          await assertSucceeds(b.commit());
        }

        // Locked workers remain protected on past date
        await assertFails(
          setDoc(
            doc(db, farmPath(FARM_A, 'attendance', `${past}_${lockedIds[0]}`)),
            attendanceMerge(FARM_A, lockedIds[0], past, actor.uid, 'PRESENT'),
            { merge: true },
          ),
        );
      });

      it('adds Extra/Cut/Advance money entries, voids a mistaken entry on unlocked week, and blocks locked week', async () => {
        const db = actor.db();
        const extraId = `m_extra_${actor.uid}`;
        const cutId = `m_cut_${actor.uid}`;
        const advId = `m_adv_${actor.uid}`;

        await assertSucceeds(setDoc(doc(db, farmPath(FARM_A, 'moneyEntries', extraId)),
          moneyDoc(FARM_A, extraId, W1, OPEN_DATE, actor.uid, { type: 'EXTRA', reason: 'OVERTIME', amountPaise: 15000 })));
        await assertSucceeds(setDoc(doc(db, farmPath(FARM_A, 'moneyEntries', cutId)),
          moneyDoc(FARM_A, cutId, W1, OPEN_DATE, actor.uid, { type: 'CUT', reason: 'CAME_LATE', amountPaise: 5000, note: '30m late' })));
        await assertSucceeds(setDoc(doc(db, farmPath(FARM_A, 'moneyEntries', advId)),
          moneyDoc(FARM_A, advId, W1, OPEN_DATE, actor.uid, { type: 'ADVANCE', reason: 'FAMILY_NEED', amountPaise: 50000 })));

        // Void mistaken Cut entry on unlocked week
        await assertSucceeds(updateDoc(doc(db, farmPath(FARM_A, 'moneyEntries', cutId)), { deleted: true }));

        // Locked week: both add and void are denied
        await assertFails(setDoc(doc(db, farmPath(FARM_A, 'moneyEntries', `m_lk_${actor.uid}`)),
          moneyDoc(FARM_A, `m_lk_${actor.uid}`, W1, LOCKED_DATE, actor.uid, { type: 'EXTRA', amountPaise: 10000 })));
        await assertFails(updateDoc(doc(db, farmPath(FARM_A, 'moneyEntries', 'm-locked')), { deleted: true }));
      });

      it('completes full Weekly Pay cycle: Mark Paid -> Locked Deny -> Un-mark Paid -> Edit -> Re-mark Paid', async () => {
        const db = actor.db();
        const wCycle = `w_cycle_${actor.uid}`;
        const wStart = '2026-12-13';
        const wEnd = '2026-12-19';
        const cycleSettleId = `${wStart}_${wEnd}_${wCycle}`;
        const cycleDates = {};
        for (let d = 13; d <= 19; d++) cycleDates[`2026-12-${String(d).padStart(2, '0')}`] = cycleSettleId;

        await seed(async (sdb) => {
          await setDoc(doc(sdb, farmPath(FARM_A, 'workers', wCycle)), workerDoc(FARM_A, wCycle, 50000, GROUP));
        });

        // 1. Mark Paid (settlement + workerLocks)
        const payBatch = writeBatch(db);
        payBatch.set(
          doc(db, farmPath(FARM_A, 'settlements', cycleSettleId)),
          settlementDoc(FARM_A, 'PAID', actor.uid, {
            id: cycleSettleId, workerId: wCycle, weekStart: wStart, weekEnd: wEnd,
            wagesPaise: 250000, advancesPaise: 0, paidAmountPaise: 250000,
          }),
        );
        payBatch.set(doc(db, farmPath(FARM_A, 'workerLocks', wCycle)), lockDoc(FARM_A, wCycle, cycleDates));
        await assertSucceeds(payBatch.commit());

        // 2. While locked, attendance & money writes fail
        await assertFails(setDoc(
          doc(db, farmPath(FARM_A, 'attendance', `2026-12-14_${wCycle}`)),
          attendanceMerge(FARM_A, wCycle, '2026-12-14', actor.uid, 'PRESENT'),
        ));
        await assertFails(setDoc(
          doc(db, farmPath(FARM_A, 'moneyEntries', `m_lkc_${actor.uid}`)),
          moneyDoc(FARM_A, `m_lkc_${actor.uid}`, wCycle, '2026-12-14', actor.uid),
        ));

        // 3. Un-mark Paid (void settlement + unlock dates in workerLocks)
        const unmarkBatch = writeBatch(db);
        unmarkBatch.update(doc(db, farmPath(FARM_A, 'settlements', cycleSettleId)), { status: 'VOIDED' });
        unmarkBatch.set(doc(db, farmPath(FARM_A, 'workerLocks', wCycle)), lockDoc(FARM_A, wCycle, {}));
        await assertSucceeds(unmarkBatch.commit());

        // 4. Edit attendance & add money on unlocked week
        await assertSucceeds(setDoc(
          doc(db, farmPath(FARM_A, 'attendance', `2026-12-14_${wCycle}`)),
          attendanceMerge(FARM_A, wCycle, '2026-12-14', actor.uid, 'PRESENT'),
        ));
        await assertSucceeds(setDoc(
          doc(db, farmPath(FARM_A, 'moneyEntries', `m_ed_${actor.uid}`)),
          moneyDoc(FARM_A, `m_ed_${actor.uid}`, wCycle, '2026-12-14', actor.uid, { type: 'EXTRA', amountPaise: 10000 }),
        ));

        // 5. Re-mark Paid (VOIDED -> PAID + re-lock dates)
        const repayBatch = writeBatch(db);
        repayBatch.set(
          doc(db, farmPath(FARM_A, 'settlements', cycleSettleId)),
          settlementDoc(FARM_A, 'PAID', actor.uid, {
            id: cycleSettleId, workerId: wCycle, weekStart: wStart, weekEnd: wEnd,
            wagesPaise: 250000, extrasPaise: 10000, advancesPaise: 0, paidAmountPaise: 260000,
          }),
        );
        repayBatch.set(doc(db, farmPath(FARM_A, 'workerLocks', wCycle)), lockDoc(FARM_A, wCycle, cycleDates));
        await assertSucceeds(repayBatch.commit());
      });

      it('reads and updates legacy pre-existing Firestore documents lacking optional fields (deleted, groupId, lastClosedWeekEnd)', async () => {
        const db = actor.db();
        const legacyWid = `w_legacy_${actor.uid}`;
        await seed(async (sdb) => {
          // Legacy worker doc: omits groupId, deleted, deletedAtEpochMs
          await setDoc(doc(sdb, farmPath(FARM_A, 'workers', legacyWid)), {
            id: legacyWid,
            farmId: FARM_A,
            name: 'Legacy Worker',
            gender: 'MAN',
            dailyWagePaise: 40000,
            status: 'ACTIVE',
            photoVersion: 0,
          });
          // Legacy money doc: omits reason & note
          await setDoc(doc(sdb, farmPath(FARM_A, 'moneyEntries', `m_leg_${actor.uid}`)), {
            id: `m_leg_${actor.uid}`,
            farmId: FARM_A,
            workerId: legacyWid,
            date: OPEN_DATE,
            type: 'EXTRA',
            amountPaise: 5000,
            addedByUid: SON,
            addedAtEpochMs: T0,
            deleted: false,
          });
        });

        await assertSucceeds(getDoc(doc(db, farmPath(FARM_A, 'workers', legacyWid))));
        await assertSucceeds(updateDoc(doc(db, farmPath(FARM_A, 'workers', legacyWid)), { name: 'Legacy Renamed' }));
        await assertSucceeds(updateDoc(doc(db, farmPath(FARM_A, 'moneyEntries', `m_leg_${actor.uid}`)), { deleted: true }));
      });
    });
  }
});
