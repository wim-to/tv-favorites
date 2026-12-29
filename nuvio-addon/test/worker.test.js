import { test } from "node:test";
import assert from "node:assert/strict";
import worker, { route } from "../src/worker.js";
import { AccessDenied, HouseholdReader, sameText } from "../src/firebase.js";

test("routes", () => {
  assert.deepEqual(route(["manifest.json"]), { resource: "manifest" });
  assert.deepEqual(route(["catalog", "movie", "all.json"]), { resource: "catalog", id: "all", laterPage: false });
  assert.deepEqual(route(["catalog", "movie", "all", "skip=100.json"]), { resource: "catalog", id: "all", laterPage: true });
  assert.deepEqual(route(["stream", "movie", "tvfav%3Aabc.json"]), { resource: "stream", id: "tvfav:abc", laterPage: false });
  // Installs from before the "favorites" type still ask for "movie".
  assert.deepEqual(route(["catalog", "favorites", "all.json"]), { resource: "catalog", id: "all", laterPage: false });
  assert.equal(route(["catalog", "movie", "all"]), null);
  assert.equal(route(["other", "movie", "x.json"]), null);
  assert.equal(route([]), null);
  // A "%" that starts no valid code used to stop the Worker with an error.
  assert.equal(route(["stream", "movie", "tvfav%zz.json"]), null);
  assert.equal(route(["catalog", "movie", "all", "skip=%E0%A4%A.json"]), null);
});

/** A fake Firebase: one household "H" with key "K"; members can list its favorites. */
function fakeFirebase() {
  const members = new Set();
  const calls = [];
  const kvStore = new Map();
  const kv = {
    get: async (k, type) => (kvStore.has(k) ? (type === "json" ? JSON.parse(kvStore.get(k)) : kvStore.get(k)) : null),
    put: async (k, v) => kvStore.set(k, v),
    delete: async (k) => kvStore.delete(k),
  };
  const reply = (status, body) => new Response(body === undefined ? null : JSON.stringify(body), { status });
  const fetch = async (url, init = {}) => {
    calls.push(`${init.method ?? "GET"} ${url.replace(/\?key=.*/, "")}`);
    if (url.includes("accounts:signUp")) return reply(200, { localId: "worker", idToken: "id1", refreshToken: "r1", expiresIn: "3600" });
    if (url.includes("securetoken")) return reply(200, { id_token: "id2", refresh_token: "r1", expires_in: "3600" });
    const authorized = init.headers?.authorization?.startsWith("Bearer id");
    if (!authorized) return reply(401, {});
    if (init.method === "POST" && url.includes("/members?documentId=worker")) {
      const key = JSON.parse(init.body).fields.key.stringValue;
      if (!url.includes("/households/H/") || key !== "K") return reply(403, {});
      if (members.has("worker")) return reply(409, {});
      members.add("worker");
      return reply(200, {});
    }
    if (!members.has("worker") || !url.includes("/households/H/")) return reply(403, {});
    if (url.endsWith("/members/worker")) return reply(200, { fields: { key: { stringValue: "K" } } });
    if (url.includes("/favorites")) {
      return url.includes("pageToken")
        ? reply(200, { documents: [{ name: "x/f2", fields: {} }] })
        : reply(200, { documents: [{ name: "x/f1", fields: {} }], nextPageToken: "p2" });
    }
    if (url.endsWith("/settings/groups")) return reply(200, { fields: { order: { arrayValue: { values: [{ stringValue: "vtmgo" }] } } } });
    return reply(404, {});
  };
  return { fetch, kv, calls, kvStore };
}

test("the reader signs in once, joins with the key, and reads every page", async () => {
  const fb = fakeFirebase();
  const reader = new HouseholdReader({ apiKey: "k", projectId: "tv-favorites", kv: fb.kv, fetch: fb.fetch });
  const result = await reader.read({ householdId: "H", joinKey: "K" });
  assert.deepEqual(result.documents.map((d) => d.name), ["x/f1", "x/f2"]);
  assert.deepEqual(result.order, ["vtmgo"]);
  assert.equal(fb.calls.filter((c) => c.includes("signUp")).length, 1);
  assert.equal(fb.calls.filter((c) => c.startsWith("POST") && c.includes("/members")).length, 1);
  assert.deepEqual(JSON.parse(fb.kvStore.get("identity")), { uid: "worker", refreshToken: "r1" });

  // Already a member: no second join.
  await reader.read({ householdId: "H", joinKey: "K" });
  assert.equal(fb.calls.filter((c) => c.startsWith("POST") && c.includes("/members")).length, 1);
});

test("a list without an end is not read to the end", async () => {
  const fb = fakeFirebase();
  const page = JSON.stringify({ documents: Array.from({ length: 300 }, (_, i) => ({ name: `x/${i}`, fields: {} })), nextPageToken: "more" });
  let pages = 0;
  const fetch = async (url, init) => {
    if (!url.includes("/favorites")) return fb.fetch(url, init);
    pages += 1;
    return new Response(page, { status: 200 });
  };
  const reader = new HouseholdReader({ apiKey: "k", projectId: "tv-favorites", kv: fb.kv, fetch });
  const result = await reader.read({ householdId: "H", joinKey: "K" });
  assert.equal(pages, 10);
  assert.equal(result.documents.length, 3000);
});

test("a list with huge descriptions is refused before it fills the memory", async () => {
  const fb = fakeFirebase();
  const page = JSON.stringify({ documents: [{ name: "x/1", fields: { description: { stringValue: "a".repeat(5_000_000) } } }], nextPageToken: "more" });
  const fetch = async (url, init) => (url.includes("/favorites") ? new Response(page, { status: 200 }) : fb.fetch(url, init));
  const reader = new HouseholdReader({ apiKey: "k", projectId: "tv-favorites", kv: fb.kv, fetch });
  await assert.rejects(reader.read({ householdId: "H", joinKey: "K" }), /too large/);
});

test("a wrong key gives no access", async () => {
  const fb = fakeFirebase();
  const reader = new HouseholdReader({ apiKey: "k", projectId: "tv-favorites", kv: fb.kv, fetch: fb.fetch });
  await assert.rejects(reader.read({ householdId: "H", joinKey: "wrong" }), AccessDenied);
  await assert.rejects(reader.read({ householdId: "Other", joinKey: "K" }), AccessDenied);
});

test("a wrong key gives no access once the add-on is a member", async () => {
  const fb = fakeFirebase();
  const reader = new HouseholdReader({ apiKey: "k", projectId: "tv-favorites", kv: fb.kv, fetch: fb.fetch });
  await reader.read({ householdId: "H", joinKey: "K" });
  const before = fb.calls.length;
  await assert.rejects(reader.read({ householdId: "H", joinKey: "wrong" }), AccessDenied);
  await assert.rejects(reader.read({ householdId: "H", joinKey: "" }), AccessDenied);
  // Refused before anything of the list is read.
  assert.equal(fb.calls.slice(before).some((c) => c.includes("/favorites") || c.includes("/settings/")), false);
  // The right key still works.
  assert.equal((await reader.read({ householdId: "H", joinKey: "K" })).documents.length, 2);
});

test("a wrong key gives no access when another request joined in between", async () => {
  const fb = fakeFirebase();
  // The add-on became a member between this request's look and its own join: the join is answered "exists".
  let looks = 0;
  const fetch = async (url, init = {}) => {
    if (url.endsWith("/members/worker") && looks++ === 0) return new Response("{}", { status: 403 });
    if (init.method === "POST" && url.includes("/members?documentId=worker")) {
      await fb.fetch(url, { ...init, body: JSON.stringify({ fields: { key: { stringValue: "K" } } }) });
      return new Response("{}", { status: 409 });
    }
    return fb.fetch(url, init);
  };
  const reader = new HouseholdReader({ apiKey: "k", projectId: "tv-favorites", kv: fb.kv, fetch });
  await assert.rejects(reader.read({ householdId: "H", joinKey: "wrong" }), AccessDenied);
  assert.equal(fb.calls.some((c) => c.includes("/favorites")), false);
  looks = 0;
  assert.equal((await reader.read({ householdId: "H", joinKey: "K" })).documents.length, 2);
});

test("keys are compared whole", () => {
  assert.equal(sameText("abc", "abc"), true);
  assert.equal(sameText("abc", "abd"), false);
  assert.equal(sameText("abc", "abcd"), false);
  assert.equal(sameText("", "abc"), false);
  assert.equal(sameText(undefined, undefined), false);
});

test("a stored identity is reused after a restart", async () => {
  const fb = fakeFirebase();
  await fb.kv.put("identity", JSON.stringify({ uid: "worker", refreshToken: "r1" }));
  const reader = new HouseholdReader({ apiKey: "k", projectId: "tv-favorites", kv: fb.kv, fetch: fb.fetch });
  await reader.read({ householdId: "H", joinKey: "K" });
  assert.equal(fb.calls.filter((c) => c.includes("signUp")).length, 0);
  assert.equal(fb.calls.filter((c) => c.includes("securetoken")).length, 1);
});

test("without an API key the reader refuses to start", () => {
  assert.throws(() => new HouseholdReader({ apiKey: "", projectId: "p", kv: {} }));
});

test("a busy or failing sign-in server doesn't cost the add-on its identity", async () => {
  for (const [status, kept] of [[429, true], [503, true], [400, false], [401, false]]) {
    const fb = fakeFirebase();
    await fb.kv.put("identity", JSON.stringify({ uid: "worker", refreshToken: "r1" }));
    const fetch = async (url, init) => (url.includes("securetoken") ? new Response("{}", { status }) : fb.fetch(url, init));
    const reader = new HouseholdReader({ apiKey: "k", projectId: "tv-favorites", kv: fb.kv, fetch });
    await assert.rejects(reader.read({ householdId: "H", joinKey: "K" }));
    assert.equal(fb.kvStore.has("identity"), kept, `status ${status}`);
  }
});

test("a token is never used with another identity's id", async () => {
  const fb = fakeFirebase();
  const reader = new HouseholdReader({ apiKey: "k", projectId: "tv-favorites", kv: fb.kv, fetch: fb.fetch });
  await reader.read({ householdId: "H", joinKey: "K" });
  // Another copy of the Worker stored its own identity at the same moment.
  await fb.kv.put("identity", JSON.stringify({ uid: "someone-else", refreshToken: "r2" }));
  fb.calls.length = 0;
  await reader.read({ householdId: "H", joinKey: "K" });
  assert.ok(!fb.calls.some((c) => c.includes("someone-else")));
});

test("too many requests from one address are refused before anything is read", async () => {
  const env = { LIMITER: { limit: async ({ key }) => ({ success: key !== "1.2.3.4" }) } };
  const address = `https://x/${"H".repeat(24)}~${"K".repeat(32)}/manifest.json`;
  const response = await worker.fetch(new Request(address, { headers: { "cf-connecting-ip": "1.2.3.4" } }), env);
  assert.equal(response.status, 429);
});
