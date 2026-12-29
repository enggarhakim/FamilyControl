import { createSigner, createVerifier } from './auth.js';
import { FirestoreStore } from './firestore.js';
import { createHandler } from './http.js';
import { createService } from './service.js';

let app;

function start(env) {
  const { client_email: clientEmail, private_key: privateKey } = JSON.parse(env.SERVICE_ACCOUNT);
  const { mintToken, accessToken } = createSigner({ clientEmail, privateKey });
  const store = new FirestoreStore({ projectId: env.FIREBASE_PROJECT_ID, accessToken });
  const service = createService({ store, secret: env.CODE_SECRET, mintToken });
  const verifyIdToken = createVerifier(env.FIREBASE_PROJECT_ID);
  return { service, handle: createHandler({ service, verifyIdToken }) };
}

export default {
  fetch: (request, env) => (app ??= start(env)).handle(request),
  scheduled: (_event, env, context) =>
    context.waitUntil((app ??= start(env)).service.deleteExpired()),
};
