# GhostChat on Cloudflare Pages (no signaling Worker)

## What changed
- The frontend is a static Next.js export hosted on Cloudflare Pages.
- WebRTC signaling uses the public PeerJS signaling endpoint (`0.peerjs.com`) automatically.
- You do **not** deploy `cloudflare-worker/` or `peerjs-server/` and do not create a Durable Object binding.
- The actual chat/file data channel is WebRTC peer-to-peer where the network permits it.

## Deploy from GitHub
1. Push this project to your GitHub repository.
2. In Cloudflare Dashboard open **Workers & Pages → Create → Pages → Connect to Git**.
3. Select the repository and branch.
4. Set:
   - Framework preset: **Next.js (Static HTML Export)** or **None**
   - Build command: `npm ci && npm run build`
   - Build output directory: `out`
   - Root directory: `/` (or the folder containing `package.json`)
5. Save and deploy. No environment variables or bindings are required for signaling.

## Important networking note
Cloudflare Pages is serving the frontend only. A static Pages deployment cannot itself provide a shared, stateful WebSocket peer registry. This version avoids a separately deployed signaling Worker by using the public PeerJS signaling service. That service is third-party infrastructure and its availability/limits are outside this repository. If you later require fully self-hosted signaling, a stateful service (for example a Durable Object-backed Worker) is technically required; a Pages-only static site cannot replace that stateful backend by itself.

## Local check
```bash
npm ci
npm run build
```
The static site is generated in `out/`.
