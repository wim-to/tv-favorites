// Reads a household's list from Firestore over REST, as a member of that household.
//
// The add-on signs in to Firebase anonymously once (like a phone) and keeps that identity in KV.
// To read a household it joins it with the household's join key from the add-on address, which
// firebase/firestore.rules checks exactly as for a phone. It only reads; it never writes favorites.

const FIRESTORE = "https://firestore.googleapis.com/v1";
const IDENTITY_KEY = "identity";
// Far more than anyone keeps: one huge list must not use up the memory other requests share.
const MAX_FAVORITES = 3000;
const MAX_BYTES = 8 * 1024 * 1024;

export class AccessDenied extends Error {}

/** Compares two strings without stopping at the first difference. */
export function sameText(a, b) {
  if (typeof a !== "string" || typeof b !== "string") return false;
  let difference = a.length ^ b.length;
  for (let i = 0; i < Math.max(a.length, b.length); i++) difference |= (a.charCodeAt(i) || 0) ^ (b.charCodeAt(i) || 0);
  return difference === 0;
}

export class HouseholdReader {
  /**
   * @param {{apiKey: string, projectId: string, kv: KVNamespace, fetch?: typeof fetch}} options
   */
  constructor({ apiKey, projectId, kv, fetch: fetchImpl }) {
    if (!apiKey) throw new Error("FIREBASE_API_KEY is not set");
    this.apiKey = apiKey;
    this.projectId = projectId;
    this.kv = kv;
    this.fetch = fetchImpl ?? globalThis.fetch.bind(globalThis);
    /** The ID token in use, with the identity it belongs to: {uid, value, expiresAt}. */
    this.token = null;
  }

  /** The favorites (Firestore documents) and the service order of a household. */
  async read({ householdId, joinKey }) {
    // The add-on has one identity for every household it serves, and it stays a member once it has
    // joined. So being a member proves nothing about the caller: the key in the address is checked
    // on every request, against the key this identity joined with.
    const joinedWith = await this.joinedWith(householdId);
    if (joinedWith === null) {
      // Not a member yet (or the identity is new): join with the key, which the rules check.
      await this.join(householdId, joinKey);
    } else if (!sameText(joinedWith, joinKey)) {
      throw new AccessDenied("Wrong household or key");
    }
    return this.readAsMember(householdId);
  }

  /** The join key in this identity's member document, or null when it is not a member. */
  async joinedWith(householdId) {
    const { uid } = await this.session();
    let member;
    try {
      member = await this.get(`${this.documents()}/households/${householdId}/members/${encodeURIComponent(uid)}`, { allowMissing: true });
    } catch (e) {
      if (e instanceof AccessDenied) return null;
      throw e;
    }
    return member?.fields?.key?.stringValue ?? null;
  }

  async readAsMember(householdId) {
    const base = `${this.documents()}/households/${householdId}`;
    const documents = [];
    let pageToken = "";
    const budget = { left: MAX_BYTES };
    do {
      const page = await this.get(`${base}/favorites?pageSize=300${pageToken ? `&pageToken=${encodeURIComponent(pageToken)}` : ""}`, { budget });
      documents.push(...(page.documents ?? []));
      pageToken = page.nextPageToken ?? "";
    } while (pageToken && documents.length < MAX_FAVORITES);
    const groups = await this.get(`${base}/settings/groups`, { allowMissing: true });
    const order = (groups?.fields?.order?.arrayValue?.values ?? []).map((v) => v.stringValue).filter(Boolean);
    return { documents, order };
  }

  async join(householdId, joinKey) {
    const { uid } = await this.session();
    const url = `${this.documents()}/households/${householdId}/members?documentId=${encodeURIComponent(uid)}`;
    const response = await this.fetch(url, {
      method: "POST",
      headers: { authorization: `Bearer ${(await this.session()).value}`, "content-type": "application/json" },
      body: JSON.stringify({ fields: { key: { stringValue: joinKey } } }),
    });
    // Already a member (another request joined in between): the key was not checked by this
    // answer, so it is compared with the one that was joined with, as on every other request.
    if (response.status === 409) {
      const joinedWith = await this.joinedWith(householdId);
      if (joinedWith === null || !sameText(joinedWith, joinKey)) throw new AccessDenied("Wrong household or key");
      return;
    }
    if (response.status === 403 || response.status === 404) throw new AccessDenied("Wrong household or key");
    if (!response.ok) throw new Error(`Joining failed: ${response.status}`);
  }

  async get(url, { allowMissing = false, budget = { left: MAX_BYTES } } = {}) {
    const response = await this.fetch(url, { headers: { authorization: `Bearer ${(await this.session()).value}` } });
    if (response.status === 404 && allowMissing) return null;
    if (response.status === 403) throw new AccessDenied("Not a member");
    if (!response.ok) throw new Error(`Firestore answered ${response.status}`);
    return limitedJson(response, budget);
  }

  documents() {
    return `${FIRESTORE}/projects/${this.projectId}/databases/(default)/documents`;
  }

  /** The stored anonymous identity, created on first use. */
  async identity() {
    const stored = await this.kv.get(IDENTITY_KEY, "json");
    if (stored?.refreshToken && stored?.uid) return stored;
    const response = await this.fetch(`https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=${this.apiKey}`, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ returnSecureToken: true }),
    });
    if (!response.ok) throw new Error(`Anonymous sign-in failed: ${response.status}`);
    const body = await response.json();
    const identity = { uid: body.localId, refreshToken: body.refreshToken };
    await this.kv.put(IDENTITY_KEY, JSON.stringify(identity));
    this.token = { uid: identity.uid, value: body.idToken, expiresAt: Date.now() + (Number(body.expiresIn) - 60) * 1000 };
    return identity;
  }

  /**
   * The identity's uid with a Firebase ID token for it, refreshed shortly before it expires (after
   * an hour). Always taken together: the stored identity can be another copy of the Worker's.
   */
  async session() {
    if (this.token && this.token.expiresAt > Date.now()) return this.token;
    const identity = await this.identity();
    if (this.token?.uid === identity.uid && this.token.expiresAt > Date.now()) return this.token;
    const response = await this.fetch(`https://securetoken.googleapis.com/v1/token?key=${this.apiKey}`, {
      method: "POST",
      headers: { "content-type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({ grant_type: "refresh_token", refresh_token: identity.refreshToken }).toString(),
    });
    if (!response.ok) {
      this.token = null;
      // The identity was removed (or its token revoked): start again with a new one. Any other
      // answer (too busy, out of order) says nothing about the identity.
      if (response.status === 400 || response.status === 401) await this.kv.delete(IDENTITY_KEY);
      throw new Error(`Token refresh failed: ${response.status}`);
    }
    const body = await response.json();
    this.token = { uid: identity.uid, value: body.id_token, expiresAt: Date.now() + (Number(body.expires_in) - 60) * 1000 };
    return this.token;
  }
}

/** The answer as JSON, read piece by piece: it stops as soon as [budget] (bytes) is used up. */
async function limitedJson(response, budget) {
  const decoder = new TextDecoder();
  let text = "";
  for await (const chunk of response.body) {
    budget.left -= chunk.byteLength;
    if (budget.left < 0) throw new Error("The list is too large");
    text += decoder.decode(chunk, { stream: true });
  }
  return JSON.parse(text + decoder.decode());
}
