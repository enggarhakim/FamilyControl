import assert from 'node:assert/strict';
import { test } from 'node:test';
import { SignJWT, createLocalJWKSet, decodeJwt, exportJWK, exportPKCS8, generateKeyPair } from 'jose';
import { createSigner, createVerifier } from '../../worker/src/auth.js';
import { clientKey, createHandler } from '../../worker/src/http.js';
import { createService } from '../../worker/src/service.js';
import { MemoryStore } from '../support/memory-store.js';

const projectId = 'demo-family-guard';
const { publicKey, privateKey } = await generateKeyPair('RS256', { extractable: true });
const other = await generateKeyPair('RS256');
const jwk = { ...await exportJWK(publicKey), kid: 'k1', alg: 'RS256' };
const verifyIdToken = createVerifier(projectId, createLocalJWKSet({ keys: [jwk] }));
const now = () => Math.floor(Date.now() / 1000);

const idToken = (claims = {}, key = privateKey) => new SignJWT({
  iss: `https://securetoken.google.com/${projectId}`,
  aud: projectId,
  sub: 'guardian-a',
  name: 'Ibu Sari',
  auth_time: now() - 5,
  iat: now() - 5,
  exp: now() + 600,
  firebase: { sign_in_provider: 'google.com' },
  ...claims,
}).setProtectedHeader({ alg: 'RS256', kid: 'k1' }).sign(key);

const service = createService({
  store: new MemoryStore(), secret: 'x'.repeat(32), mintToken: async () => 'token',
});
const logged = [];
const handle = createHandler({ service, verifyIdToken, log: (...line) => logged.push(line) });
const post = (path, body, token) => handle(new Request(`https://api.test${path}`, {
  method: 'POST',
  body: typeof body === 'string' ? body : JSON.stringify(body ?? {}),
  headers: token ? { authorization: `Bearer ${token}` } : {},
}));

test('a valid guardian token enrolls and issues a code', async () => {
  const token = await idToken();
  assert.equal((await post('/v1/guardian/enroll', {}, token)).status, 200);
  const response = await post('/v1/invitations/create', {}, token);
  assert.equal(response.headers.get('cache-control'), 'no-store');
  assert.match((await response.json()).code, /^[0-9]{6}$/);
});

test('bad tokens are refused', async () => {
  const unsigned = `${btoa('{"alg":"none"}')}.${btoa(JSON.stringify(decodeJwt(await idToken())))}.`;
  const bad = {
    missing: undefined,
    unsigned,
    garbage: 'abc',
    'wrong key': await idToken({}, other.privateKey),
    expired: await idToken({ exp: now() - 10 }),
    'other project': await idToken({ aud: 'another-project' }),
    'other issuer': await idToken({ iss: 'https://securetoken.google.com/another-project' }),
    'no subject': await idToken({ sub: '' }),
  };
  for (const [name, token] of Object.entries(bad)) {
    assert.equal((await post('/v1/invitations/create', {}, token)).status, 401, name);
  }
});

test('unknown paths, methods and bodies are refused', async () => {
  assert.equal((await post('/v1/unknown')).status, 404);
  assert.equal((await post('/constructor')).status, 404);
  assert.equal((await handle(new Request('https://api.test/v1/guardian/enroll'))).status, 405);
  assert.equal((await post('/v1/invitations/inspect', 'not json')).status, 400);
  assert.equal((await post('/v1/invitations/inspect', 'null')).status, 400);
  assert.equal((await post('/v1/invitations/inspect', { code: '1'.repeat(3000) })).status, 400);
});

test('only usage uploads may be large', async () => {
  const apps = Array.from({ length: 100 }, (_, i) => ({
    packageName: `com.example.app${i}`, name: 'x'.repeat(60), foregroundMs: 86_400_000,
  }));
  const token = await idToken();
  // 403: the body was accepted and a guardian is not a child phone.
  assert.equal((await post('/v1/self/usage', { date: '2026-12-29', apps }, token)).status, 403);
  assert.equal((await post('/v1/devices/policy', { apps }, token)).status, 400);
  assert.equal((await post('/v1/self/usage', 'x'.repeat(50_000), token)).status, 400);
});

test('an internal failure reveals and logs no input', async () => {
  const failing = createHandler({
    service: { ...service, inspectInvitation: async () => { throw new Error('store down'); } },
    verifyIdToken,
    log: (...line) => logged.push(line),
  });
  const response = await failing(new Request('https://api.test/v1/invitations/inspect', {
    method: 'POST', body: '{"code":"482913"}',
  }));
  assert.deepEqual([response.status, await response.json()], [500, { error: 'INTERNAL' }]);
  assert.ok(!JSON.stringify(logged).includes('482913'));
});

test('device tokens are short-lived and name only the device identity', async () => {
  const signer = createSigner({
    clientEmail: 'worker@test', privateKey: await exportPKCS8(privateKey),
  });
  const claims = decodeJwt(await signer.mintToken('device_1'));
  assert.equal(claims.uid, 'device_1');
  assert.equal(claims.exp - claims.iat, 300);
});

test('rate limits group an IPv6 network', () => {
  assert.equal(clientKey('203.0.113.9'), '203.0.113.9');
  assert.equal(clientKey('2001:db8:1:2:aaaa::1'), clientKey('2001:0db8:1:2:bbbb:0:0:9'));
  assert.notEqual(clientKey('2001:db8:1:2::1'), clientKey('2001:db8:1:3::1'));
  assert.equal(clientKey(null), 'unknown');
});
