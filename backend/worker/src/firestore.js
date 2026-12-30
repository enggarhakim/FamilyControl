/** Minimal Firestore REST client with optimistic retries. Workers cannot run the Admin SDK. */
const encode = (value) => {
  if (value === null) return { nullValue: null };
  if (value instanceof Date) return { timestampValue: value.toISOString() };
  if (Number.isInteger(value)) return { integerValue: String(value) };
  if (typeof value === 'string') return { stringValue: value };
  if (typeof value === 'boolean') return { booleanValue: value };
  if (Array.isArray(value)) return { arrayValue: { values: value.map(encode) } };
  if (Object.getPrototypeOf(value ?? 0) === Object.prototype) {
    return { mapValue: { fields: mapValues(value, encode) } };
  }
  throw new TypeError('Unsupported Firestore value');
};

const decode = (value) => {
  if ('timestampValue' in value) return new Date(value.timestampValue);
  if ('integerValue' in value) return Number(value.integerValue);
  if ('stringValue' in value) return value.stringValue;
  if ('booleanValue' in value) return value.booleanValue;
  if ('arrayValue' in value) return (value.arrayValue.values ?? []).map(decode);
  if ('mapValue' in value) return mapValues(value.mapValue.fields ?? {}, decode);
  return null;
};

const mapValues = (object, change) =>
  Object.fromEntries(Object.entries(object).map(([key, value]) => [key, change(value)]));

const BATCH = 300;

export class FirestoreStore {
  constructor({ projectId, accessToken, origin = 'https://firestore.googleapis.com' }) {
    this.root = `projects/${projectId}/databases/(default)/documents`;
    this.origin = origin;
    this.accessToken = accessToken;
  }

  async request(path, body) {
    const response = await fetch(`${this.origin}/v1/${path}`, {
      method: body ? 'POST' : 'GET',
      headers: {
        authorization: `Bearer ${await this.accessToken()}`,
        'content-type': 'application/json',
      },
      body: body && JSON.stringify(body),
      signal: AbortSignal.timeout(10_000),
    });
    if (response.ok) return response.json();
    await response.body?.cancel();
    // The body can contain document data, so it is neither logged nor passed on.
    const error = new Error(`Firestore answered ${response.status}`);
    error.status = response.status;
    throw error;
  }

  async run(action) {
    for (let attempt = 1; ; attempt++) {
      try {
        return await this.attempt(action);
      } catch (error) {
        if (error.status !== 409 || error.code || attempt === 5) throw error;
        await new Promise((done) => setTimeout(done, 20 * 2 ** attempt * Math.random()));
      }
    }
  }

  async attempt(action) {
    const { transaction } = await this.request(`${this.root}:beginTransaction`, {});
    const name = (path) => `${this.root}/${path}`;
    const writes = [];
    const write = (path, data, extra) =>
      writes.push({ update: { name: name(path), fields: mapValues(data, encode) }, ...extra });
    try {
      const result = await action({
        get: async (path) => {
          // The emulator never answers a plain GET that carries a transaction; batchGet works on both.
          const [{ found }] = await this.request(`${this.root}:batchGet`, {
            documents: [name(path)], transaction,
          });
          return found ? mapValues(found.fields ?? {}, decode) : null;
        },
        set: (path, data) => write(path, data),
        create: (path, data) => write(path, data, { currentDocument: { exists: false } }),
        update: (path, data) => write(path, data, {
          updateMask: { fieldPaths: Object.keys(data) },
          currentDocument: { exists: true },
        }),
        delete: (path) => writes.push({ delete: name(path) }),
      });
      await this.request(`${this.root}:commit`, { transaction, writes });
      return result;
    } catch (error) {
      await this.request(`${this.root}:rollback`, { transaction }).catch(() => {});
      throw error;
    }
  }

  /** Direct children of a collection. Callers know that these collections are small. */
  async list(collection) {
    const split = collection.lastIndexOf('/');
    const rows = await this.query(collection.slice(0, split), {
      from: [{ collectionId: collection.slice(split + 1) }],
    });
    return rows.map(({ name, fields }) => ({
      id: name.slice(name.lastIndexOf('/') + 1), data: mapValues(fields ?? {}, decode),
    }));
  }

  async deleteAll(paths) {
    if (paths.length) await this.batchDelete(paths.map((path) => ({ delete: `${this.root}/${path}` })));
  }

  /** Deletes a document and everything below it, the document itself last. */
  async deleteTree(path) {
    for (;;) {
      const below = await this.query(path, {
        from: [{ allDescendants: true }],
        select: { fields: [{ fieldPath: '__name__' }] },
        limit: BATCH,
      });
      if (!below.length) break;
      await this.batchDelete(below.map(({ name }) => ({ delete: name })));
    }
    await this.deleteAll([path]);
  }

  async query(parent, structuredQuery) {
    const base = parent ? `${this.root}/${parent}` : this.root;
    const rows = await this.request(`${base}:runQuery`, { structuredQuery });
    return rows.filter((row) => row.document).map((row) => row.document);
  }

  /** batchWrite answers 200 even when single writes fail. */
  async batchDelete(writes) {
    const { status = [] } = await this.request(`${this.root}:batchWrite`, { writes });
    if (status.some(({ code }) => code)) throw new Error('Firestore refused a deletion');
  }

  /** Collections can sit below any document, which needs `firestore.indexes.json`. */
  async deleteExpired(collectionId, before) {
    // Bounded, because the free plan limits the requests per run. The rest waits a day.
    for (let round = 0; round < 4; round++) {
      if (await this.deleteExpiredBatch(collectionId, before) < BATCH) return;
    }
  }

  async deleteExpiredBatch(collectionId, before) {
    const rows = await this.query('', {
      from: [{ collectionId, allDescendants: true }],
      where: {
        fieldFilter: {
          field: { fieldPath: 'expiresAt' }, op: 'LESS_THAN', value: encode(before),
        },
      },
      limit: BATCH,
    });
    // The precondition keeps a document that was renewed after the query.
    const writes = rows.map(({ name, updateTime }) => ({
      delete: name, currentDocument: { updateTime },
    }));
    if (writes.length) await this.request(`${this.root}:batchWrite`, { writes });
    return rows.length;
  }
}
