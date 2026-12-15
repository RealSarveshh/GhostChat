# GhostChat one-click Cloudflare deployment

The frontend is a static Next.js export on Cloudflare Pages. Permanent Room
requests are served by a Cloudflare Worker backed by a Durable Object SQLite
storage class. Pages Functions proxy `/api/room/*` to the Worker using a
Cloudflare service binding, so the browser does not need a backend URL.

## One-time GitHub setup

In the GitHub repository, open **Settings → Secrets and variables → Actions**
and add these repository secrets:

- `CLOUDFLARE_API_TOKEN`: token with Workers Scripts (Edit), Pages (Edit), and
  account access needed to deploy Durable Objects.
- `CLOUDFLARE_ACCOUNT_ID`: your Cloudflare account ID.

Create the API token in Cloudflare Dashboard → My Profile → API Tokens. Do not
put the token in source code or commit it.

## Deploy

Push to `main`, or open **Actions → Deploy GhostChat → Run workflow**.
The workflow deploys the Durable Object Worker first, builds the frontend,
then deploys the Pages site and Pages Functions.

The first run creates the Pages project `ghostchat` if it does not already
exist. Your site will be `https://ghostchat.pages.dev` unless Cloudflare
assigns a different project URL.

## Local build

```bash
npm ci
npm run build
```

## Architecture notes

- Permanent room codes and creator tokens are stored in the Worker Durable
  Object's persistent storage.
- Messages and files are not stored by this backend; chat data continues to
  travel over the app's peer-to-peer data channel.
- The public PeerJS endpoint remains the current signaling fallback. This
  Worker is specifically the permanent-room registry backend.
