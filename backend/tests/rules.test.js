import { readFileSync } from 'node:fs';
import { after, before, test } from 'node:test';
import { assertFails, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import { doc, getDoc, setDoc } from 'firebase/firestore';

const paths = [
  'families/a',
  'families/a/members/guardian-a',
  'families/a/devices/child-a',
  'families/a/devices/child-a/usageDays/2026-12-29',
  'families/a/devices/child-a/policies/current',
  'families/a/auditEvents/1',
];

let env;

before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-family-guard',
    firestore: {
      host: '127.0.0.1',
      port: 8080,
      rules: readFileSync(new URL('../firestore.rules', import.meta.url), 'utf8'),
    },
  });
  // Documents exist, so a failed read is caused by the rules and not by missing data.
  await env.withSecurityRulesDisabled(async (context) => {
    for (const path of paths) await setDoc(doc(context.firestore(), path), { ok: true });
  });
});

after(() => env?.cleanup());

const clients = {
  anonymous: () => env.unauthenticatedContext(),
  'own guardian': () => env.authenticatedContext('guardian-a'),
  'other guardian': () => env.authenticatedContext('guardian-b'),
  'self-declared admin': () => env.authenticatedContext('x', { role: 'PARENT', admin: true }),
};

for (const [name, open] of Object.entries(clients)) {
  test(`${name} cannot read or write anything`, async () => {
    const db = open().firestore();
    for (const path of paths) {
      await assertFails(getDoc(doc(db, path)));
      await assertFails(setDoc(doc(db, path), { role: 'PARENT' }));
    }
  });
}
