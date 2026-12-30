/**
 * Enrollment rules. Everything here runs on the server and is the only code that may create or
 * end a family membership. Clients never write these documents.
 *
 * Paths
 *   principals/{uid}              server only: which family and role a signed-in identity has
 *   invitations/{hmac}            server only: open invitations, stored without the code
 *   unlinkCodes/{deviceId}        server only
 *   attempts/{key}                server only: rate limits
 *   families/{f}                  readable by active members
 *   families/{f}/members/{uid}    used by firestore.rules to authorize every read
 *   families/{f}/devices/{d}      plus policies/current, auditEvents/{id} and usageDays/{date}
 */
export const MINUTE = 60_000;
export const DAY = 24 * 60 * MINUTE;
export const LIMITS = {
  codeValidity: 10 * MINUTE,
  window: 15 * MINUTE,
  failuresPerClient: 5,
  // Bounds guessing from many addresses, and the writes that guessing can cause per day.
  failuresOverall: 50,
  codesPerGuardian: 20,
  devicesPerFamily: 10,
  appsPerDay: 100,
  // Usage and history are removed after this time.
  retention: 30 * DAY,
};

export class ServiceError extends Error {
  constructor(code, status) {
    super(code);
    this.code = code;
    this.status = status;
  }
}

const forbidden = () => new ServiceError('FORBIDDEN', 403);
const invalidInput = () => new ServiceError('INVALID_INPUT', 400);

const isCode = (value) => typeof value === 'string' && /^[0-9]{6}$/.test(value);
const isId = (value) => typeof value === 'string' && /^[A-Za-z0-9_-]{10,64}$/.test(value);

function text(value, max, fallback) {
  if (typeof value !== 'string') return fallback;
  return value.replace(/\p{C}/gu, '').trim().slice(0, max) || fallback;
}

function randomId() {
  return Buffer.from(crypto.getRandomValues(new Uint8Array(16))).toString('base64url');
}

function randomCode() {
  // Values above the largest multiple of a million would make some codes more likely.
  const buffer = new Uint32Array(1);
  do crypto.getRandomValues(buffer); while (buffer[0] >= 4_294_000_000);
  return String(buffer[0] % 1_000_000).padStart(6, '0');
}

const TIME = /^([01][0-9]|2[0-3]):[0-5][0-9]$/;

function readPolicy(input) {
  const { version, dailyLimitMinutes = null, bedtimeStart = null, bedtimeEnd = null } = input ?? {};
  const limitOk = dailyLimitMinutes === null
    || (Number.isInteger(dailyLimitMinutes) && dailyLimitMinutes >= 30 && dailyLimitMinutes <= 720);
  const bedtimeOk = (bedtimeStart === null && bedtimeEnd === null)
    || (TIME.test(bedtimeStart) && TIME.test(bedtimeEnd) && bedtimeStart !== bedtimeEnd);
  if (!Number.isInteger(version) || version < 1 || !limitOk || !bedtimeOk) throw invalidInput();
  return { version, dailyLimitMinutes, bedtimeStart, bedtimeEnd };
}

const DATE = /^\d{4}-\d{2}-\d{2}$/;
const PACKAGE = /^[A-Za-z0-9_.]{1,255}$/;

/** One local calendar day of app names and durations. Everything else in the input is dropped. */
function readUsageDay(input, now) {
  const { date, apps } = input ?? {};
  const start = typeof date === 'string' && DATE.test(date) ? Date.parse(`${date}T00:00:00Z`) : NaN;
  // The phone reports seven days in its own time zone, which can be a day off from UTC. The
  // round trip refuses dates that do not exist, such as 30 February.
  const dateOk = start > now - 9 * DAY && start < now + DAY
    && new Date(start).toISOString().startsWith(date);
  if (!dateOk || !Array.isArray(apps) || apps.length > LIMITS.appsPerDay) throw invalidInput();
  const seen = new Set();
  const clean = apps.map((app) => {
    const { packageName, name, foregroundMs } = app ?? {};
    // A day has 25 hours when daylight saving time ends.
    const ok = typeof packageName === 'string' && PACKAGE.test(packageName) && !seen.has(packageName)
      && Number.isInteger(foregroundMs) && foregroundMs >= 0 && foregroundMs <= 25 * 60 * MINUTE;
    if (!ok) throw invalidInput();
    seen.add(packageName);
    return { packageName, name: text(name, 60, packageName), foregroundMs };
  });
  return { date, apps: clean };
}

export function createService({ store, secret, mintToken, now = Date.now, newCode = randomCode }) {
  if (typeof secret !== 'string' || secret.length < 32) throw new Error('CODE_SECRET is too short');
  const at = (offset = 0) => new Date(now() + offset);
  const isPast = (date) => date.getTime() <= now();

  /** Six digits are easy to reverse from a plain hash, so stored keys depend on a secret. */
  async function keyed(purpose, value) {
    const bytes = new TextEncoder();
    const key = await crypto.subtle.importKey(
      'raw', bytes.encode(secret), { name: 'HMAC', hash: 'SHA-256' }, false, ['sign'],
    );
    const mac = await crypto.subtle.sign('HMAC', key, bytes.encode(`${purpose}:${value}`));
    return Buffer.from(mac).toString('base64url');
  }

  async function counter(tx, key, max) {
    const path = `attempts/${key}`;
    const saved = await tx.get(path);
    const current = saved && !isPast(saved.expiresAt) ? saved : null;
    const count = current?.count ?? 0;
    return {
      exhausted: count >= max,
      add() {
        // Reaching the limit starts a full lockout period.
        const expiresAt = !current || count + 1 >= max ? at(LIMITS.window) : current.expiresAt;
        tx.set(path, { count: count + 1, expiresAt });
      },
    };
  }

  function audit(tx, familyId, deviceId, type, actor) {
    tx.set(`families/${familyId}/devices/${deviceId}/auditEvents/${randomId()}`, {
      type, actor, at: at(), expiresAt: at(LIMITS.retention),
    });
  }

  async function guardian(tx, user) {
    const principal = await tx.get(`principals/${user.uid}`);
    if (!isGoogleUser(user) || principal?.role !== 'PARENT') throw forbidden();
    const member = await tx.get(`families/${principal.familyId}/members/${user.uid}`);
    if (member?.status !== 'ACTIVE' || member.role !== 'PARENT') throw forbidden();
    return principal;
  }

  /** The device must belong to the caller's own family. Other ids look like missing ones. */
  async function ownDevice(tx, familyId, deviceId) {
    if (!isId(deviceId)) throw invalidInput();
    const path = `families/${familyId}/devices/${deviceId}`;
    const device = await tx.get(path);
    if (device?.enrollmentStatus !== 'ACTIVE') throw new ServiceError('NOT_FOUND', 404);
    return { path, ...device };
  }

  /**
   * Removes everything stored for the family of a guardian. The principal goes last, so an
   * interrupted deletion can be repeated until nothing is left.
   */
  async function eraseFamily(user) {
    const familyId = await store.run(async (tx) => {
      const principal = await tx.get(`principals/${user.uid}`);
      if (!isGoogleUser(user) || (principal && principal.role !== 'PARENT')) throw forbidden();
      if (!principal) return null;
      const path = `families/${principal.familyId}/members/${user.uid}`;
      const member = await tx.get(path);
      if (member && !['ACTIVE', 'DELETING'].includes(member.status)) throw forbidden();
      // From here on nobody can pair, change rules or create codes for this family.
      if (member) tx.update(path, { status: 'DELETING' });
      if (principal.invitation) {
        tx.delete(`invitations/${principal.invitation}`);
        tx.update(`principals/${user.uid}`, { invitation: null });
      }
      return principal.familyId;
    });
    if (familyId) {
      const members = await store.list(`families/${familyId}/members`);
      const devices = members.filter((member) => member.data.role === 'CHILD');
      // Access of the phones ends before their data goes, so they cannot upload in between.
      await store.deleteAll(devices.flatMap(({ id, data }) => [
        `principals/${id}`, `families/${familyId}/members/${id}`, `unlinkCodes/${data.deviceId}`,
      ]));
      await store.deleteTree(`families/${familyId}`);
      await store.deleteAll([`principals/${user.uid}`]);
    }
    return { result: 'DELETED' };
  }

  function endMembership(tx, familyId, deviceId, principalUid, actor) {
    tx.update(`families/${familyId}/devices/${deviceId}`, {
      enrollmentStatus: 'REVOKED', revokedAt: at(),
    });
    tx.update(`families/${familyId}/members/${principalUid}`, { status: 'REVOKED' });
    tx.delete(`unlinkCodes/${deviceId}`);
    audit(tx, familyId, deviceId, 'DEVICE_UNLINKED', actor);
  }

  async function limitCodes(tx, uid) {
    const issued = await counter(tx, await keyed('issue', uid), LIMITS.codesPerGuardian);
    if (issued.exhausted) throw new ServiceError('TOO_MANY_ATTEMPTS', 429);
    return issued;
  }

  /** Returns the result instead of throwing, because failed guesses must still be saved. */
  async function lookup(tx, code, client) {
    if (!isCode(code)) throw invalidInput();
    const perClient = await counter(tx, await keyed('client', client), LIMITS.failuresPerClient);
    const overall = await counter(tx, 'overall', LIMITS.failuresOverall);
    if (perClient.exhausted || overall.exhausted) return { result: 'TOO_MANY_ATTEMPTS' };
    const path = `invitations/${await keyed('invitation', code)}`;
    const invitation = await tx.get(path);
    if (!invitation) {
      perClient.add();
      overall.add();
      return { result: 'INVALID' };
    }
    if (isPast(invitation.expiresAt)) return { result: 'EXPIRED' };
    return { result: 'VALID', path, invitation };
  }

  return {
    /** Creates the caller's own family on first use. Repeating it returns the same family. */
    enrollGuardian: (user) => store.run(async (tx) => {
      if (!isGoogleUser(user)) throw forbidden();
      const existing = await tx.get(`principals/${user.uid}`);
      if (existing) {
        const member = await tx.get(`families/${existing.familyId}/members/${user.uid}`);
        // Signing in again must not bring back a family that is half deleted.
        if (existing.role === 'PARENT' && member?.status !== 'ACTIVE') {
          throw new ServiceError('DELETION_PENDING', 409);
        }
        const { familyId } = await guardian(tx, user);
        const family = await tx.get(`families/${familyId}`);
        return { familyId, displayName: family.guardianName };
      }
      const familyId = randomId();
      const guardianName = text(user.name, 60, 'Orang tua');
      tx.create(`principals/${user.uid}`, { familyId, role: 'PARENT', invitation: null });
      tx.create(`families/${familyId}`, { ownerUid: user.uid, guardianName, createdAt: at() });
      tx.create(`families/${familyId}/members/${user.uid}`, {
        role: 'PARENT', status: 'ACTIVE', createdAt: at(),
      });
      return { familyId, displayName: guardianName };
    }),

    createInvitation: (user) => store.run(async (tx) => {
      const principal = await guardian(tx, user);
      const issued = await limitCodes(tx, user.uid);
      const family = await tx.get(`families/${principal.familyId}`);
      let code;
      let id;
      for (let attempt = 0; ; attempt++) {
        if (attempt === 5) throw new ServiceError('TRY_AGAIN', 503);
        code = newCode();
        id = await keyed('invitation', code);
        const taken = await tx.get(`invitations/${id}`);
        if (!taken || isPast(taken.expiresAt)) break;
      }
      // Only the newest code of a family works.
      if (principal.invitation && principal.invitation !== id) {
        tx.delete(`invitations/${principal.invitation}`);
      }
      const expiresAt = at(LIMITS.codeValidity);
      tx.set(`invitations/${id}`, {
        familyId: principal.familyId, createdBy: user.uid, guardianName: family.guardianName, expiresAt,
      });
      tx.update(`principals/${user.uid}`, { invitation: id });
      issued.add();
      return { code, guardianName: family.guardianName, expiresAt: expiresAt.toISOString() };
    }),

    inspectInvitation: (input, client) => store.run(async (tx) => {
      const { result, invitation } = await lookup(tx, input?.code, client);
      return result === 'VALID' ? { result, guardianName: invitation.guardianName } : { result };
    }),

    /** Uses up the invitation and binds a new identity to exactly one new device. */
    async acceptInvitation(input, client) {
      const accepted = await store.run(async (tx) => {
        const { result, invitation, path } = await lookup(tx, input?.code, client);
        if (result !== 'VALID') return { result };
        const { familyId } = invitation;
        const issuer = await tx.get(`families/${familyId}/members/${invitation.createdBy}`);
        if (issuer?.status !== 'ACTIVE') return { result: 'INVALID' };
        const family = await tx.get(`families/${familyId}`);
        const deviceCount = family.deviceCount ?? 0;
        if (deviceCount >= LIMITS.devicesPerFamily) throw new ServiceError('DEVICE_LIMIT', 409);

        const deviceId = randomId();
        const uid = `device_${deviceId}`;
        const displayName = text(input.deviceName, 40, 'HP anak');
        tx.delete(path);
        tx.update(`principals/${invitation.createdBy}`, { invitation: null });
        tx.update(`families/${familyId}`, { deviceCount: deviceCount + 1 });
        tx.create(`principals/${uid}`, { familyId, deviceId, role: 'CHILD' });
        tx.create(`families/${familyId}/members/${uid}`, {
          role: 'CHILD', status: 'ACTIVE', deviceId, createdAt: at(),
        });
        tx.create(`families/${familyId}/devices/${deviceId}`, {
          displayName,
          principalUid: uid,
          osVersion: text(input.osVersion, 20, 'Android'),
          batteryPercent: null,
          lastSeenAt: null,
          usageAccess: null,
          enrollmentStatus: 'ACTIVE',
          createdAt: at(),
        });
        audit(tx, familyId, deviceId, 'DEVICE_PAIRED', displayName);
        return { result, familyId, deviceId, displayName, uid };
      });
      if (accepted.result !== 'VALID') return accepted;
      const { uid, ...response } = accepted;
      return { ...response, token: await mintToken(uid) };
    },

    savePolicy: (user, input) => store.run(async (tx) => {
      const { familyId } = await guardian(tx, user);
      const device = await ownDevice(tx, familyId, input?.deviceId);
      const policy = readPolicy(input.policy);
      const saved = await tx.get(`${device.path}/policies/current`);
      // Two phones editing at once: the second one has to load the new rules first.
      if (policy.version !== (saved?.version ?? 0) + 1) throw new ServiceError('CONFLICT', 409);
      const family = await tx.get(`families/${familyId}`);
      tx.set(`${device.path}/policies/current`, { ...policy, updatedAt: at() });
      audit(tx, familyId, input.deviceId, 'POLICY_CHANGED', family.guardianName);
      return { version: policy.version };
    }),

    /** Code that lets a child phone unlink itself while the guardian is present. */
    createUnlinkCode: (user, input) => store.run(async (tx) => {
      const { familyId } = await guardian(tx, user);
      await ownDevice(tx, familyId, input?.deviceId);
      const issued = await limitCodes(tx, user.uid);
      const code = newCode();
      const expiresAt = at(LIMITS.codeValidity);
      tx.set(`unlinkCodes/${input.deviceId}`, {
        code: await keyed(`unlink:${input.deviceId}`, code), expiresAt,
      });
      issued.add();
      return { code, expiresAt: expiresAt.toISOString() };
    }),

    revokeDevice: (user, input) => store.run(async (tx) => {
      const { familyId } = await guardian(tx, user);
      const device = await ownDevice(tx, familyId, input?.deviceId);
      const family = await tx.get(`families/${familyId}`);
      endMembership(tx, familyId, input.deviceId, device.principalUid, family.guardianName);
      tx.update(`families/${familyId}`, { deviceCount: Math.max(0, (family.deviceCount ?? 0) - 1) });
      return { result: 'REVOKED' };
    }),

    deleteFamily: eraseFamily,

    /** Replaces one day. Repeating an upload changes nothing, so a phone may retry freely. */
    saveUsage: (user, input) => store.run(async (tx) => {
      const principal = await tx.get(`principals/${user.uid}`);
      if (principal?.role !== 'CHILD') throw forbidden();
      const { familyId, deviceId } = principal;
      const member = await tx.get(`families/${familyId}/members/${user.uid}`);
      if (member?.status !== 'ACTIVE') throw forbidden();
      const { date, apps } = readUsageDay(input, now());
      tx.set(`families/${familyId}/devices/${deviceId}/usageDays/${date}`, {
        date,
        apps,
        receivedAt: at(),
        expiresAt: new Date(Date.parse(`${date}T00:00:00Z`) + LIMITS.retention),
      });
      return { result: 'SAVED' };
    }),

    /** Repeating this after a lost response succeeds, because the device is already unlinked. */
    unlinkSelf: (user, input) => store.run(async (tx) => {
      const principal = await tx.get(`principals/${user.uid}`);
      // The guardian deleted the family. The phone has nothing left to unlink from.
      if (!principal && user.provider === 'custom') return { result: 'REVOKED' };
      if (principal?.role !== 'CHILD') throw forbidden();
      const { familyId, deviceId } = principal;
      const device = await tx.get(`families/${familyId}/devices/${deviceId}`);
      if (device?.enrollmentStatus !== 'ACTIVE') return { result: 'REVOKED' };
      if (!isCode(input?.code)) throw invalidInput();
      const failures = await counter(tx, await keyed('unlink', deviceId), LIMITS.failuresPerClient);
      if (failures.exhausted) return { result: 'NOT_AUTHORIZED' };
      const saved = await tx.get(`unlinkCodes/${deviceId}`);
      const matches = saved && !isPast(saved.expiresAt)
        && saved.code === await keyed(`unlink:${deviceId}`, input.code);
      if (!matches) {
        failures.add();
        return { result: 'NOT_AUTHORIZED' };
      }
      const family = await tx.get(`families/${familyId}`);
      endMembership(tx, familyId, deviceId, user.uid, device.displayName);
      tx.update(`families/${familyId}`, { deviceCount: Math.max(0, (family.deviceCount ?? 0) - 1) });
      return { result: 'REVOKED' };
    }),

    async deleteExpired() {
      for (const name of ['invitations', 'unlinkCodes', 'attempts', 'usageDays', 'auditEvents']) {
        await store.deleteExpired(name, at());
      }
    },
  };
}

/** A device identity uses a custom token, so it can never pass as a guardian. */
function isGoogleUser(user) {
  return user?.provider === 'google.com';
}
