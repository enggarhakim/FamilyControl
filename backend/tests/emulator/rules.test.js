import { readFileSync } from 'node:fs';
import { after, before, test } from 'node:test';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import {
  collection, deleteDoc, doc, getDoc, getDocs, serverTimestamp, setDoc, updateDoc,
} from 'firebase/firestore';

const deviceA = 'families/a/devices/child-a';
const seed = {
  'families/a': { ownerUid: 'guardian-a', guardianName: 'Ibu Sari' },
  'families/a/members/guardian-a': { role: 'PARENT', status: 'ACTIVE' },
  'families/a/members/device-a': { role: 'CHILD', status: 'ACTIVE', deviceId: 'child-a' },
  'families/a/members/device-sibling': { role: 'CHILD', status: 'ACTIVE', deviceId: 'sibling' },
  'families/a/members/device-revoked': { role: 'CHILD', status: 'REVOKED', deviceId: 'child-a' },
  [deviceA]: { displayName: 'HP Naya', enrollmentStatus: 'ACTIVE', batteryPercent: null, lastSeenAt: null },
  'families/a/devices/sibling': { displayName: 'HP Raka', enrollmentStatus: 'ACTIVE' },
  [`${deviceA}/policies/current`]: { version: 1 },
  [`${deviceA}/auditEvents/1`]: { type: 'DEVICE_PAIRED' },
  [`${deviceA}/usageDays/2026-12-29`]: { date: '2026-12-29', apps: [] },
  'families/b': { ownerUid: 'guardian-b' },
  'families/b/members/guardian-b': { role: 'PARENT', status: 'ACTIVE' },
  'principals/guardian-a': { role: 'PARENT' },
  'invitations/x': { familyId: 'a' },
  'unlinkCodes/child-a': { code: 'x' },
  'attempts/overall': { count: 1 },
};
const paths = Object.keys(seed);
const familyPaths = ['families/a', deviceA, `${deviceA}/policies/current`, `${deviceA}/auditEvents/1`, `${deviceA}/usageDays/2026-12-29`];

let env;
const as = (uid, claims) => env.authenticatedContext(uid, claims).firestore();
const status = (batteryPercent) => ({
  batteryPercent, usageAccess: true, lastSeenAt: serverTimestamp(),
});

before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-family-guard-rules',
    firestore: {
      host: '127.0.0.1',
      port: 8080,
      rules: readFileSync(new URL('../../firestore.rules', import.meta.url), 'utf8'),
    },
  });
  // Documents exist, so a failed read is caused by the rules and not by missing data.
  await env.withSecurityRulesDisabled(async (context) => {
    for (const path of paths) await setDoc(doc(context.firestore(), path), seed[path]);
  });
});

after(() => env?.cleanup());

const outsiders = {
  'signed-out client': () => env.unauthenticatedContext().firestore(),
  'other guardian': () => as('guardian-b'),
  'revoked phone': () => as('device-revoked'),
  'self-declared guardian': () => as('x', { role: 'PARENT', familyId: 'a', admin: true }),
};

for (const [name, open] of Object.entries(outsiders)) {
  test(`${name} cannot read family A`, async () => {
    const db = open();
    for (const path of familyPaths) await assertFails(getDoc(doc(db, path)));
    await assertFails(getDocs(collection(db, 'families/a/devices')));
    await assertFails(updateDoc(doc(db, deviceA), status(50)));
  });
}

test('a guardian reads the own family', async () => {
  const db = as('guardian-a');
  for (const path of familyPaths) await assertSucceeds(getDoc(doc(db, path)));
  await assertSucceeds(getDocs(collection(db, 'families/a/devices')));
  await assertSucceeds(getDocs(collection(db, `${deviceA}/auditEvents`)));
  await assertSucceeds(getDocs(collection(db, `${deviceA}/usageDays`)));
});

test('a child phone reads only itself', async () => {
  const db = as('device-a');
  for (const path of familyPaths) await assertSucceeds(getDoc(doc(db, path)));
  await assertFails(getDocs(collection(db, 'families/a/devices')));
  await assertFails(getDoc(doc(as('device-sibling'), deviceA)));
  await assertFails(getDoc(doc(as('device-sibling'), `${deviceA}/policies/current`)));
  await assertFails(getDocs(collection(as('device-sibling'), `${deviceA}/usageDays`)));
});

test('a child phone reports only its own status', async () => {
  const device = doc(as('device-a'), deviceA);
  await assertSucceeds(updateDoc(device, status(68)));
  await assertSucceeds(updateDoc(device, status(null)));
  await assertFails(updateDoc(device, status(101)));
  await assertFails(updateDoc(device, status('full')));
  await assertFails(updateDoc(device, { ...status(5), lastSeenAt: new Date(2030, 1) }));
  await assertFails(updateDoc(device, { ...status(5), usageAccess: 'yes' }));
  await assertFails(updateDoc(device, { ...status(5), displayName: 'x' }));
  await assertFails(updateDoc(device, { ...status(5), enrollmentStatus: 'REVOKED' }));
  await assertFails(updateDoc(doc(as('device-sibling'), deviceA), status(5)));
});

test('no client can create, change or delete records of access', async () => {
  for (const uid of ['guardian-a', 'device-a']) {
    const db = as(uid);
    for (const path of paths) {
      await assertFails(setDoc(doc(db, path), { role: 'PARENT', status: 'ACTIVE' }));
      await assertFails(deleteDoc(doc(db, path)));
    }
    await assertFails(setDoc(doc(db, `families/a/members/${uid}-2`), { role: 'PARENT' }));
    await assertFails(setDoc(doc(db, `${deviceA}/auditEvents/2`), { type: 'POLICY_CHANGED' }));
    await assertFails(setDoc(doc(db, `${deviceA}/usageDays/2026-12-30`), { date: '2026-12-30', apps: [] }));
  }
});

test('server records are closed to everyone', async () => {
  const closed = paths.filter((path) => !path.startsWith('families/'));
  for (const uid of ['guardian-a', 'device-a']) {
    for (const path of closed) await assertFails(getDoc(doc(as(uid), path)));
  }
});
