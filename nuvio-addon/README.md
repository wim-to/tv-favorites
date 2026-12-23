# TV Favorites for Nuvio

A small add-on that shows your TV Favorites as rows in [Nuvio](https://nuvio.tv) (it also works
in Stremio) and opens them in the streaming service's own app. It's an addition: TV Favorites'
own TV screens and home screen rows stay as they are.

## Using it
1. Pair the TV and the phone (the add-on reads the shared list).
2. Get your address: on the TV, **TV Favorites › Settings › Nuvio add-on** (scan the code with
   your phone to copy it), or on the phone, **Settings › Nuvio add-on** (share or copy).
3. In Nuvio, add it under add-ons. Rows "All - Favorites" and one per service ("Netflix - Favorites") appear.
4. Choose a show, then **TV Favorites**: TV Favorites on the TV opens it in the service's app.
   (It's the only source, so the TV needs TV Favorites installed.)

The address holds the same key as the TV's pairing code: anyone with it can see and change the
list, and it never changes. Only add it on your own devices.

## How it works
A Cloudflare Worker (`src/worker.js`) answering the Stremio add-on protocol:

| Path | Answer |
|---|---|
| `/<household>~<key>/manifest.json` | The add-on, with a catalog "All" and one per service |
| `/<household>~<key>/catalog/favorites/<all or s-service>.json` | The favorites, in your order |
| `/<household>~<key>/meta/favorites/tvfav:<id>.json` | One favorite |
| `/<household>~<key>/stream/favorites/tvfav:<id>.json` | How to open it (`tvfavorites://open…`) |

It signs in to Firebase anonymously once (kept in KV) and joins the household with the key, as a
phone does (`firebase/firestore.rules`). It only reads, and it checks the key in the address on
every request (it stays a member, so membership alone proves nothing about the caller). One IP
address can make 300 requests a minute (`LIMITER` in `wrangler.toml`). `src/addon.js` builds the answers,
`src/firebase.js` reads Firestore over REST, `src/services.json` has the service names (checked
against the app by `NuvioAddonTest`).

## Developing
```sh
node --test
```
```sh
npm ci --ignore-scripts
npx wrangler dev
```
The add-on itself uses no packages. `package.json` only names the deploy tool (wrangler), and
`package-lock.json` records the exact version of everything that tool pulls in, so a deploy
always runs the same code. Dependabot proposes updates.
`wrangler dev` needs `FIREBASE_API_KEY` in `.dev.vars` (never commit it).

## Deploying
Automatic: `.github/workflows/nuvio-addon.yml` tests and deploys on every change in this folder
on `main`. It needs two repository secrets (Settings › Secrets and variables › Actions):
- `CLOUDFLARE_API_TOKEN`: a Cloudflare API token from the template **Edit Cloudflare Workers**.
- `CLOUDFLARE_ACCOUNT_ID`: the account id (Cloudflare dashboard › Workers & Pages, right side).
  It must be the account that holds the `wim.to` zone: the add-on is served at
  `https://tvfavorites.wim.to` (a custom domain in `wrangler.toml`; `workers.dev` is off).

`FIREBASE_API_KEY` (already there for the app) is passed on to the Worker as a secret. The KV
namespace for the add-on's identity is `tv-favorites-nuvio-identity` in the wim.to account; its id
is in `wrangler.toml`. In another account, create a namespace and put its id there.
