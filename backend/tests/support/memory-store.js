/** In-memory stand-in with the same preconditions as FirestoreStore. Actions run one by one. */
export class MemoryStore {
  documents = new Map();
  queue = Promise.resolve();

  run(action) {
    const result = this.queue.then(() => this.attempt(action));
    this.queue = result.catch(() => {});
    return result;
  }

  async attempt(action) {
    const writes = [];
    const need = (path, exists) => {
      if (this.documents.has(path) !== exists) throw new Error(`Precondition failed: ${path}`);
    };
    const result = await action({
      get: async (path) => {
        if (writes.length) throw new Error('Firestore requires all reads before writes');
        return structuredClone(this.documents.get(path) ?? null);
      },
      set: (path, data) => writes.push(() => this.documents.set(path, data)),
      create: (path, data) => writes.push(() => { need(path, false); this.documents.set(path, data); }),
      update: (path, data) => writes.push(() => {
        need(path, true);
        this.documents.set(path, { ...this.documents.get(path), ...data });
      }),
      delete: (path) => writes.push(() => this.documents.delete(path)),
    });
    for (const write of writes) write();
    return result;
  }

  async read(path) {
    return this.documents.get(path) ?? null;
  }

  async list(collection) {
    return [...this.documents]
      .filter(([path]) => path.startsWith(`${collection}/`)
        && !path.slice(collection.length + 1).includes('/'))
      .map(([path, data]) => ({ id: path.slice(collection.length + 1), data }));
  }

  async deleteAll(paths) {
    for (const path of paths) this.documents.delete(path);
  }

  async deleteTree(root) {
    for (const path of [...this.documents.keys()]) {
      if (path === root || path.startsWith(`${root}/`)) this.documents.delete(path);
    }
  }

  async deleteExpired(collection, before) {
    for (const [path, data] of this.documents) {
      if (path.split('/').at(-2) === collection && data.expiresAt < before) this.documents.delete(path);
    }
  }
}
