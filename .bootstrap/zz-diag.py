import os
os.remove('backend/tests/emulator/rules.test.js')
open('backend/tests/emulator/service.test.js', 'w').write(r'''
const root = 'http://127.0.0.1:8080/v1/projects/demo-family-guard/databases/(default)/documents';
const call = async (label, method, url, body) => {
  const start = Date.now();
  let out;
  try {
    const r = await fetch(url, { method, signal: AbortSignal.timeout(8000), headers: { authorization: 'Bearer owner', 'content-type': 'application/json' }, body: body && JSON.stringify(body) });
    out = [r.status, (await r.text()).replace(/\s+/g, ' ').slice(0, 220)];
  } catch (e) { out = ['HANG', e.name, String(e.cause ?? '')]; }
  console.log('DIAG', label, Date.now() - start, 'ms', ...out);
  try { return JSON.parse(out[1]); } catch { return {}; }
};
const name = 'projects/demo-family-guard/databases/(default)/documents/';
const w = (p, exists) => ({ update: { name: name + p, fields: { a: { stringValue: 'x' } } }, ...(exists === undefined ? {} : { currentDocument: { exists } }) });
await call('A clear', 'DELETE', 'http://127.0.0.1:8080/emulator/v1/projects/demo-family-guard/databases/(default)/documents');
await call('B get missing, no tx', 'GET', `${root}/t/1`);
await call('C commit, no tx', 'POST', `${root}:commit`, { writes: [w('t/0')] });
let { transaction: t } = await call('D begin', 'POST', `${root}:beginTransaction`, {});
await call('E get missing, tx query', 'GET', `${root}/t/1?${new URLSearchParams({ transaction: t })}`);
await call('F batchGet missing, tx', 'POST', `${root}:batchGet`, { documents: [name + 't/1'], transaction: t });
await call('G commit create, tx', 'POST', `${root}:commit`, { transaction: t, writes: [w('t/1', false)] });
({ transaction: t } = await call('H begin rw', 'POST', `${root}:beginTransaction`, { options: { readWrite: {} } }));
await call('I batchGet existing, tx', 'POST', `${root}:batchGet`, { documents: [name + 't/1'], transaction: t });
await call('J commit update, tx', 'POST', `${root}:commit`, { transaction: t, writes: [w('t/1', true)] });
await call('K clear again', 'DELETE', 'http://127.0.0.1:8080/emulator/v1/projects/demo-family-guard/databases/(default)/documents');
process.exit(1);
''')
