# GhostChat backend (single Cloudflare Worker)

Room registry + signaling in one Worker with one SQLite Durable Object.
No D1, no API token, no manual bindings.

## Deploy (next, next, deploy)

1. Push this project to a **public** GitHub repo.
2. Open this link (replace USER and REPO):
   `https://deploy.workers.cloudflare.com/?url=https://github.com/USER/REPO/tree/main/backend-reference/cloudflare-worker`
3. Sign in to Cloudflare and GitHub, keep the defaults, click **Deploy**.
4. Copy the `https://....workers.dev` URL and check that `/api/health` returns `{"ok":true}`.
5. Put the URL in `gradle.properties` as `GHOSTCHAT_BASE_URL`.

## Deploy from a computer

    npm install
    npx wrangler login
    npm run deploy

## Routes

- `POST /api/room/create`
- `GET|DELETE /api/room/:code`
- `POST /api/room/:code/register`
- `POST /api/signal/send`
- `GET /api/signal/poll?id=&after=&wait=`
- `GET /api/health`

## Edit the Privacy policy and Disclaimer

1. In Cloudflare, open the Worker → Settings → Variables and Secrets, add a secret `ADMIN_TOKEN` (long and random). Or run `npx wrangler secret put ADMIN_TOKEN`.
2. Open `https://<your-worker>.workers.dev/admin`, edit, enter the token, Save.

The app shows the new text the next time the page is opened.

`index.js` is an old PeerJS experiment and is not deployed.
