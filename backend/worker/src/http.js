import { ServiceError } from './service.js';

const MAX_BODY = 2048;
/** One day of usage: up to 100 apps. */
const MAX_USAGE_BODY = 48 * 1024;

const json = (status, body) => new Response(JSON.stringify(body), {
  status,
  headers: {
    'content-type': 'application/json',
    'cache-control': 'no-store',
    'x-content-type-options': 'nosniff',
  },
});

/** One household usually owns a whole IPv6 /64, so single addresses would not limit anything. */
export function clientKey(address) {
  if (!address?.includes(':')) return address || 'unknown';
  const [head, tail] = address.split('::');
  const start = head ? head.split(':') : [];
  const end = tail ? tail.split(':') : [];
  const groups = tail === undefined
    ? start
    : [...start, ...Array(Math.max(0, 8 - start.length - end.length)).fill('0'), ...end];
  return groups.slice(0, 4).map((group) => parseInt(group, 16).toString(16)).join(':');
}

async function readJson(request, limit) {
  const body = await request.text();
  if (body.length > limit) throw new ServiceError('INVALID_INPUT', 400);
  try {
    return body ? JSON.parse(body) : {};
  } catch {
    throw new ServiceError('INVALID_INPUT', 400);
  }
}

export function createHandler({ service, verifyIdToken, log = console.error }) {
  const open = (action) => (request, body) =>
    action(body, clientKey(request.headers.get('cf-connecting-ip')));
  const signedIn = (action) => async (request, body) => {
    const [, token] = /^Bearer (\S+)$/.exec(request.headers.get('authorization') ?? '') ?? [];
    const user = token && await verifyIdToken(token);
    if (!user) throw new ServiceError('UNAUTHENTICATED', 401);
    return action(user, body);
  };

  const routes = {
    '/v1/guardian/enroll': signedIn(service.enrollGuardian),
    '/v1/invitations/create': signedIn(service.createInvitation),
    '/v1/invitations/inspect': open(service.inspectInvitation),
    '/v1/invitations/accept': open(service.acceptInvitation),
    '/v1/devices/policy': signedIn(service.savePolicy),
    '/v1/devices/unlink-code': signedIn(service.createUnlinkCode),
    '/v1/devices/revoke': signedIn(service.revokeDevice),
    '/v1/guardian/delete': signedIn(service.deleteFamily),
    '/v1/self/usage': signedIn(service.saveUsage),
    '/v1/self/unlink': signedIn(service.unlinkSelf),
  };

  return async (request) => {
    const { pathname } = new URL(request.url);
    const route = Object.hasOwn(routes, pathname) ? routes[pathname] : null;
    if (!route) return json(404, { error: 'NOT_FOUND' });
    if (request.method !== 'POST') return json(405, { error: 'METHOD_NOT_ALLOWED' });
    const limit = pathname === '/v1/self/usage' ? MAX_USAGE_BODY : MAX_BODY;
    try {
      return json(200, await route(request, await readJson(request, limit)));
    } catch (error) {
      if (error instanceof ServiceError) return json(error.status, { error: error.code });
      // Route and message only: never codes, tokens or names.
      log(pathname, error.message);
      return json(500, { error: 'INTERNAL' });
    }
  };
}
