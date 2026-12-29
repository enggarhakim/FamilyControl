/** Minimal Firestore REST client with optimistic retries. Workers cannot run the Admin SDK. */
const encode = (value) => {
  if (value === null) return { nullValue: null };
  if (value instanceof Date) return { timestampValue: value.toISOString() };
  if (Number.isInteger(value)) return { integerValue: String(value) };
  if (typeof value === 'string') return { stringValue: value };
  if (typeof value === 'boolean') return { booleanValue: value };
  throw new TypeError('Unsupported Firestore value');
};

const decode = (value) => {
  if ('timestampValue' in value) return new Date(value.timestampValue);
  if ('integerValue' in value) return Number(value.integerValue);
  if ('stringValue' in value) return value.stringValue;
  if ('booleanValue' in value) return value.booleanValue;
  return null;
};

const mapValues = (object, change) =>
  Object.fromEntries(Object.entries(object).map(([key, value]) => [key, change(value)]));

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

  async deleteExpired(collectionId, before) {
    const rows = await this.request(`${this.root}:runQuery`, {
      structuredQuery: {
        from: [{ collectionId }],
        where: {
          fieldFilter: {
            field: { fieldPath: 'expiresAt' }, op: 'LESS_THAN', value: encode(before),
          },
        },
        limit: 200,
      },
    });
    // The precondition keeps a document that was renewed after the query.
    const writes = rows.filter((row) => row.document).map(({ document }) => ({
      delete: document.name, currentDocument: { updateTime: document.updateTime },
    }));
    if (writes.length) await this.request(`${this.root}:batchWrite`, { writes });
  }
}
