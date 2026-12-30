import assert from 'node:assert/strict';
import { test } from 'node:test';
import { DAY, LIMITS, MINUTE, createService } from '../../worker/src/service.js';

export const guardianA = { uid: 'guardian-a', provider: 'google.com', name: 'Ibu Sari' };
export const guardianB = { uid: 'guardian-b', provider: 'google.com', name: 'Pak Budi' };
const secret = 'test-only-secret-with-enough-length';
const rejects = (promise, code) => assert.rejects(promise, { code });

/** The same scenarios run against memory and against the Firestore emulator. */
export function serviceSuite(label, newStore) {
  const scenario = (name, body) => test(`${label}: ${name}`, async () => {
    const store = await newStore();
    let time = Date.parse('2026-12-29T07:00:00Z');
    let next = 100_000;
    const service = createService({
      store,
      secret,
      now: () => time,
      newCode: () => String(next++),
      mintToken: async (uid) => `token-for-${uid}`,
    });
    const pair = async (guardian, client = 'home') => {
      await service.enrollGuardian(guardian);
      const { code } = await service.createInvitation(guardian);
      const device = await service.acceptInvitation({ code, deviceName: 'HP Naya' }, client);
      return { ...device, user: { uid: `device_${device.deviceId}`, provider: 'custom' } };
    };
    await body({ service, store, pair, wait: (ms) => { time += ms; } });
  });

  scenario('pairing binds one new identity to one device', async ({ service, store, pair }) => {
    const { familyId } = await service.enrollGuardian(guardianA);
    const device = await pair(guardianA);
    assert.equal(device.result, 'VALID');
    assert.equal(device.familyId, familyId);
    assert.equal(device.token, `token-for-${device.user.uid}`);
    const member = await store.read(`families/${familyId}/members/${device.user.uid}`);
    assert.equal(member.role, 'CHILD');
    assert.equal(member.deviceId, device.deviceId);
  });

  scenario('enrolling twice keeps one family, and families differ', async ({ service }) => {
    const first = await service.enrollGuardian(guardianA);
    assert.deepEqual(await service.enrollGuardian(guardianA), first);
    assert.notEqual((await service.enrollGuardian(guardianB)).familyId, first.familyId);
  });

  scenario('a code works once', async ({ service }) => {
    await service.enrollGuardian(guardianA);
    const { code } = await service.createInvitation(guardianA);
    assert.deepEqual(
      await service.inspectInvitation({ code }, 'home'),
      { result: 'VALID', guardianName: 'Ibu Sari' },
    );
    assert.equal((await service.acceptInvitation({ code }, 'home')).result, 'VALID');
    assert.deepEqual(await service.acceptInvitation({ code }, 'home'), { result: 'INVALID' });
  });

  scenario('two phones cannot use the same code at once', async ({ service }) => {
    await service.enrollGuardian(guardianA);
    const { code } = await service.createInvitation(guardianA);
    const results = await Promise.all([
      service.acceptInvitation({ code }, 'x'), service.acceptInvitation({ code }, 'y'),
    ]);
    assert.deepEqual(results.map((it) => it.result).sort(), ['INVALID', 'VALID']);
  });

  scenario('a code expires after ten minutes', async ({ service, wait }) => {
    await service.enrollGuardian(guardianA);
    const { code } = await service.createInvitation(guardianA);
    wait(10 * MINUTE);
    assert.deepEqual(await service.acceptInvitation({ code }, 'home'), { result: 'EXPIRED' });
  });

  scenario('a new code replaces the old one', async ({ service }) => {
    await service.enrollGuardian(guardianA);
    const old = await service.createInvitation(guardianA);
    await service.createInvitation(guardianA);
    assert.deepEqual(await service.inspectInvitation(old, 'home'), { result: 'INVALID' });
  });

  scenario('guessing locks the client, even for the right code', async ({ service, wait }) => {
    await service.enrollGuardian(guardianA);
    const { code } = await service.createInvitation(guardianA);
    for (let i = 0; i < LIMITS.failuresPerClient; i++) {
      assert.equal((await service.inspectInvitation({ code: `90000${i}` }, 'bad')).result, 'INVALID');
    }
    assert.equal((await service.acceptInvitation({ code }, 'bad')).result, 'TOO_MANY_ATTEMPTS');
    assert.equal((await service.inspectInvitation({ code }, 'home')).result, 'VALID');
    wait(LIMITS.window);
    assert.equal((await service.inspectInvitation({ code: '900009' }, 'bad')).result, 'INVALID');
  });

  scenario('guessing from many addresses is limited too', async ({ service }) => {
    for (let i = 0; i < LIMITS.failuresOverall; i++) {
      await service.inspectInvitation({ code: '900000' }, `client-${i}`);
    }
    const { result } = await service.inspectInvitation({ code: '900000' }, 'one-more');
    assert.equal(result, 'TOO_MANY_ATTEMPTS');
  });

  scenario('a child phone cannot act as guardian', async ({ service, pair }) => {
    const { user, deviceId } = await pair(guardianA);
    const disguised = { ...user, provider: 'google.com' };
    for (const caller of [user, disguised]) {
      await rejects(service.enrollGuardian(caller), 'FORBIDDEN');
      await rejects(service.createInvitation(caller), 'FORBIDDEN');
      await rejects(service.revokeDevice(caller, { deviceId }), 'FORBIDDEN');
      await rejects(service.createUnlinkCode(caller, { deviceId }), 'FORBIDDEN');
      await rejects(service.savePolicy(caller, { deviceId, policy: { version: 1 } }), 'FORBIDDEN');
    }
  });

  scenario('a guardian cannot touch another family', async ({ service, pair }) => {
    const { deviceId } = await pair(guardianA);
    await service.enrollGuardian(guardianB);
    await rejects(service.revokeDevice(guardianB, { deviceId }), 'NOT_FOUND');
    await rejects(service.createUnlinkCode(guardianB, { deviceId }), 'NOT_FOUND');
    await rejects(service.savePolicy(guardianB, { deviceId, policy: { version: 1 } }), 'NOT_FOUND');
  });

  scenario('someone who never enrolled can do nothing', async ({ service }) => {
    await rejects(service.createInvitation(guardianA), 'FORBIDDEN');
    await rejects(service.unlinkSelf(guardianA, { code: '100000' }), 'FORBIDDEN');
    await rejects(service.enrollGuardian({ uid: 'x', provider: 'anonymous' }), 'FORBIDDEN');
  });

  scenario('a child unlinks only with the current code', async ({ service, store, pair, wait }) => {
    const { user, deviceId, familyId } = await pair(guardianA);
    const denied = { result: 'NOT_AUTHORIZED' };
    assert.deepEqual(await service.unlinkSelf(user, { code: '555555' }), denied);
    const old = await service.createUnlinkCode(guardianA, { deviceId });
    wait(10 * MINUTE);
    assert.deepEqual(await service.unlinkSelf(user, old), denied);
    const fresh = await service.createUnlinkCode(guardianA, { deviceId });
    assert.deepEqual(await service.unlinkSelf(user, fresh), { result: 'REVOKED' });
    const member = await store.read(`families/${familyId}/members/${user.uid}`);
    assert.equal(member.status, 'REVOKED');
    // A lost response must not leave the phone stuck.
    assert.deepEqual(await service.unlinkSelf(user, fresh), { result: 'REVOKED' });
  });

  scenario('unlink codes cannot be guessed or used on a sibling', async ({ service, pair }) => {
    const first = await pair(guardianA);
    const second = await pair(guardianA);
    const code = await service.createUnlinkCode(guardianA, { deviceId: first.deviceId });
    for (let i = 0; i < LIMITS.failuresPerClient; i++) {
      assert.equal((await service.unlinkSelf(second.user, code)).result, 'NOT_AUTHORIZED');
    }
    const right = await service.createUnlinkCode(guardianA, { deviceId: second.deviceId });
    assert.equal((await service.unlinkSelf(second.user, right)).result, 'NOT_AUTHORIZED');
    assert.equal((await service.unlinkSelf(first.user, code)).result, 'REVOKED');
  });

  scenario('a guardian can revoke a lost phone', async ({ service, store, pair }) => {
    const { user, deviceId, familyId } = await pair(guardianA);
    assert.deepEqual(await service.revokeDevice(guardianA, { deviceId }), { result: 'REVOKED' });
    const member = await store.read(`families/${familyId}/members/${user.uid}`);
    assert.equal(member.status, 'REVOKED');
    await rejects(service.revokeDevice(guardianA, { deviceId }), 'NOT_FOUND');
  });

  scenario('rules are validated and versioned', async ({ service, store, pair }) => {
    const { deviceId, familyId } = await pair(guardianA);
    const save = (policy) => service.savePolicy(guardianA, { deviceId, policy });
    const good = { version: 1, dailyLimitMinutes: 120, bedtimeStart: '21:00', bedtimeEnd: '05:30' };
    assert.deepEqual(await save(good), { version: 1 });
    await rejects(save(good), 'CONFLICT');
    for (const bad of [
      { dailyLimitMinutes: 5 }, { dailyLimitMinutes: '120' }, { bedtimeStart: '25:00' },
      { bedtimeEnd: null }, { bedtimeEnd: '21:00' }, { version: 0 },
    ]) await rejects(save({ ...good, version: 2, ...bad }), 'INVALID_INPUT');
    const saved = await store.read(`families/${familyId}/devices/${deviceId}/policies/current`);
    assert.equal(saved.dailyLimitMinutes, 120);
  });

  scenario('odd ids and codes are refused before any lookup', async ({ service }) => {
    await service.enrollGuardian(guardianA);
    for (const deviceId of ['../../guardian-b', 'a/b', '', null, 5]) {
      await rejects(service.revokeDevice(guardianA, { deviceId }), 'INVALID_INPUT');
    }
    for (const code of ['12345', '1234567', 'abcdef', '１２３４５６', 123456, undefined]) {
      await rejects(service.inspectInvitation({ code }, 'home'), 'INVALID_INPUT');
    }
  });

  scenario('a family has a device limit, and unlinking frees a place', async ({ service, pair }) => {
    const devices = [];
    for (let i = 0; i < LIMITS.devicesPerFamily; i++) devices.push(await pair(guardianA));
    await rejects(pair(guardianA), 'DEVICE_LIMIT');
    await service.revokeDevice(guardianA, devices[0]);
    assert.equal((await pair(guardianA)).result, 'VALID');
  });

  scenario('cleanup removes only expired records', async ({ service, store, wait }) => {
    await service.enrollGuardian(guardianA);
    const { code } = await service.createInvitation(guardianA);
    await service.deleteExpired();
    assert.equal((await service.inspectInvitation({ code }, 'home')).result, 'VALID');
    wait(11 * MINUTE);
    await service.deleteExpired();
    assert.equal((await service.inspectInvitation({ code }, 'home')).result, 'INVALID');
  });

  const app = (packageName, foregroundMs, name = packageName) => ({ packageName, name, foregroundMs });

  scenario('a phone reports usage for itself only', async ({ service, store, pair }) => {
    const { user, familyId, deviceId } = await pair(guardianA);
    const day = { date: '2026-12-29', apps: [app('com.game', 5 * MINUTE, 'Game Balok')] };
    const path = `families/${familyId}/devices/${deviceId}/usageDays/2026-12-29`;
    assert.deepEqual(await service.saveUsage(user, { ...day, deviceId: 'x', extra: 1 }), { result: 'SAVED' });
    // A later upload of the same day replaces it.
    day.apps[0].foregroundMs = 9 * MINUTE;
    await service.saveUsage(user, day);
    const saved = await store.read(path);
    assert.deepEqual(saved.apps, day.apps);
    assert.deepEqual(Object.keys(saved).sort(), ['apps', 'date', 'expiresAt', 'receivedAt']);
    await rejects(service.saveUsage(guardianA, day), 'FORBIDDEN');
    await rejects(service.saveUsage({ uid: 'device_x', provider: 'custom' }, day), 'FORBIDDEN');
    await service.revokeDevice(guardianA, { deviceId });
    await rejects(service.saveUsage(user, day), 'FORBIDDEN');
  });

  scenario('usage is validated', async ({ service, pair }) => {
    const { user } = await pair(guardianA);
    const good = { date: '2026-12-29', apps: [] };
    assert.equal((await service.saveUsage(user, good)).result, 'SAVED');
    for (const bad of [
      { date: '2026-12-31' }, { date: '2026-12-01' }, { date: '2026-02-30' }, { date: '../x' },
      { date: 20261229 }, { date: undefined }, { apps: null }, { apps: [null] },
      { apps: [app('a/b', 1)] }, { apps: [app('a', -1)] }, { apps: [app('a', 1.5)] },
      { apps: [app('a', 26 * 60 * MINUTE)] }, { apps: [app('a', 1), app('a', 2)] },
      { apps: Array.from({ length: LIMITS.appsPerDay + 1 }, (_, i) => app(`a${i}`, 1)) },
    ]) await rejects(service.saveUsage(user, { ...good, ...bad }), 'INVALID_INPUT');
  });

  scenario('usage and history disappear after 30 days', async ({ service, store, pair, wait }) => {
    const { user, familyId, deviceId } = await pair(guardianA);
    const device = `families/${familyId}/devices/${deviceId}`;
    await service.saveUsage(user, { date: '2026-12-29', apps: [app('com.game', 1)] });
    const left = async () => [
      (await store.list(`${device}/usageDays`)).length, (await store.list(`${device}/auditEvents`)).length,
    ];
    wait(29 * DAY);
    await service.deleteExpired();
    assert.deepEqual(await left(), [1, 1]);
    wait(2 * DAY);
    await service.deleteExpired();
    assert.deepEqual(await left(), [0, 0]);
    assert.ok(await store.read(device));
  });

  scenario('deleting an account removes the whole family and nothing else', async ({ service, store, pair }) => {
    const first = await pair(guardianA);
    const second = await pair(guardianA);
    const other = await pair(guardianB);
    const day = { date: '2026-12-29', apps: [app('com.game', 1)] };
    for (const { user } of [first, second, other]) await service.saveUsage(user, day);
    const { code } = await service.createInvitation(guardianA);
    await service.createUnlinkCode(guardianA, { deviceId: first.deviceId });
    await rejects(service.deleteFamily(first.user), 'FORBIDDEN');

    assert.deepEqual(await service.deleteFamily(guardianA), { result: 'DELETED' });
    const { familyId, deviceId } = first;
    for (const path of [
      `families/${familyId}`, `families/${familyId}/members/${guardianA.uid}`,
      `families/${familyId}/devices/${deviceId}`,
      `families/${familyId}/devices/${deviceId}/usageDays/2026-12-29`,
      `families/${familyId}/devices/${second.deviceId}/usageDays/2026-12-29`,
      `unlinkCodes/${deviceId}`, `principals/${first.user.uid}`, `principals/${guardianA.uid}`,
    ]) assert.equal(await store.read(path), null, path);
    assert.deepEqual(await store.list(`families/${familyId}/devices/${deviceId}/auditEvents`), []);
    assert.equal((await service.inspectInvitation({ code }, 'home')).result, 'INVALID');
    await rejects(service.saveUsage(first.user, day), 'FORBIDDEN');
    // The child phone must be able to return to the start.
    assert.deepEqual(await service.unlinkSelf(first.user, {}), { result: 'REVOKED' });

    assert.equal((await service.saveUsage(other.user, day)).result, 'SAVED');
    assert.deepEqual(await service.deleteFamily(guardianA), { result: 'DELETED' });
    assert.notEqual((await service.enrollGuardian(guardianA)).familyId, familyId);
  });

  scenario('an interrupted deletion stays closed and can be repeated', async ({ service, store, pair }) => {
    const { familyId, deviceId } = await pair(guardianA);
    const { deleteTree } = store;
    store.deleteTree = async () => { throw new Error('store down'); };
    await assert.rejects(service.deleteFamily(guardianA), /store down/);
    store.deleteTree = deleteTree;
    await rejects(service.createInvitation(guardianA), 'FORBIDDEN');
    await rejects(service.enrollGuardian(guardianA), 'DELETION_PENDING');
    assert.ok(await store.read(`families/${familyId}/devices/${deviceId}`));
    assert.deepEqual(await service.deleteFamily(guardianA), { result: 'DELETED' });
    assert.equal(await store.read(`families/${familyId}/devices/${deviceId}`), null);
  });
}
