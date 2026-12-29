import { SignJWT, createRemoteJWKSet, importPKCS8, jwtVerify } from 'jose';

const FIREBASE_KEYS =
  'https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com';
const CUSTOM_TOKEN_AUDIENCE =
  'https://identitytoolkit.googleapis.com/google.identity.identitytoolkit.v1.IdentityToolkit';
const OAUTH = 'https://oauth2.googleapis.com/token';

/** Verifies a Firebase ID token. Returns null for anything that is not valid right now. */
export function createVerifier(projectId, keys = createRemoteJWKSet(new URL(FIREBASE_KEYS))) {
  return async (token) => {
    try {
      const { payload } = await jwtVerify(token, keys, {
        algorithms: ['RS256'],
        issuer: `https://securetoken.google.com/${projectId}`,
        audience: projectId,
        requiredClaims: ['sub', 'exp', 'iat', 'auth_time'],
      });
      if (!payload.sub || payload.auth_time > Date.now() / 1000 + 60) return null;
      return {
        uid: payload.sub, provider: payload.firebase?.sign_in_provider, name: payload.name,
      };
    } catch (error) {
      // A key server outage is our problem, not a bad token.
      if (error.code === 'ERR_JWKS_TIMEOUT' || !error.code) throw error;
      return null;
    }
  };
}

export function createSigner({ clientEmail, privateKey }) {
  const key = importPKCS8(privateKey, 'RS256');
  const sign = async (claims, audience, seconds) => new SignJWT(claims)
    .setProtectedHeader({ alg: 'RS256', typ: 'JWT' })
    .setIssuer(clientEmail)
    .setSubject(clientEmail)
    .setAudience(audience)
    .setIssuedAt()
    .setExpirationTime(`${seconds}s`)
    .sign(await key);

  let cached = { token: null, until: 0 };
  return {
    /** Exchanged once by the phone right after pairing, so a short life is enough. */
    mintToken: (uid) => sign({ uid }, CUSTOM_TOKEN_AUDIENCE, 300),

    async accessToken() {
      if (Date.now() < cached.until) return cached.token;
      const assertion = await sign({ scope: 'https://www.googleapis.com/auth/datastore' }, OAUTH, 3600);
      const response = await fetch(OAUTH, {
        method: 'POST',
        body: new URLSearchParams({
          grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer', assertion,
        }),
      });
      if (!response.ok) throw new Error(`Token endpoint answered ${response.status}`);
      const { access_token: token, expires_in: life } = await response.json();
      cached = { token, until: Date.now() + (life - 300) * 1000 };
      return token;
    },
  };
}
