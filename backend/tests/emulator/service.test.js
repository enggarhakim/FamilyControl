import { FirestoreStore } from '../../worker/src/firestore.js';
import { serviceSuite } from '../support/service-suite.js';

const projectId = 'demo-family-guard';
const origin = 'http://127.0.0.1:8080';

serviceSuite('firestore', async () => {
  const cleared = await fetch(
    `${origin}/emulator/v1/projects/${projectId}/databases/(default)/documents`,
    { method: 'DELETE' },
  );
  if (!cleared.ok) throw new Error('Could not clear the emulator');
  // "owner" is the emulator's administrator. It means nothing on a real project.
  const store = new FirestoreStore({ projectId, origin, accessToken: async () => 'owner' });
  store.read = (path) => store.run((tx) => tx.get(path));
  return store;
});
