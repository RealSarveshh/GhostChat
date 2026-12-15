# GhostChat Permanent Room API Worker

This Worker exposes the Permanent Room API and stores room registry records in
a Durable Object. The Cloudflare Pages Functions layer proxies `/api/room/*`
to this Worker through a service binding.

Deploy from the repository root with:

```bash
npx wrangler deploy --config cloudflare-worker/wrangler.toml
```

The GitHub Actions workflow handles this automatically.
