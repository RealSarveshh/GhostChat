const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, DELETE, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type",
  "Content-Type": "application/json",
  "Cache-Control": "no-store",
};

const ADJ = ["amber","violet","shadow","quiet","misty","ember","hollow","silver","pale","dusk","faint","drift","echo","frost","ash","wisp"];
const NOUN = ["fox","owl","wolf","raven","moth","crow","lynx","hare","wren","stag","moon","comet","reef","cave","veil"];
const pick = (items) => items[Math.floor(Math.random() * items.length)];
const json = (data, status = 200) => new Response(JSON.stringify(data), { status, headers: cors });

export class RoomRegistry {
  constructor(state) {
    this.state = state;
    this.state.storage.sql.exec(
      "CREATE TABLE IF NOT EXISTS signals (seq INTEGER PRIMARY KEY AUTOINCREMENT, dst TEXT NOT NULL, payload TEXT NOT NULL, created INTEGER NOT NULL)"
    );
    this.state.storage.sql.exec("CREATE INDEX IF NOT EXISTS idx_signals_dst ON signals (dst, seq)");
  }

  async fetch(request) {
    const url = new URL(request.url);
    const method = request.method.toUpperCase();
    if (method === "OPTIONS") return new Response(null, { headers: cors });
    const parts = url.pathname.split("/").filter(Boolean);
    // Apps call /api/...; the Pages proxy strips /api. Accept both.
    if (parts[0] === "api") parts.shift();

    if (parts.length === 1 && parts[0] === "health" && method === "GET") return json({ ok: true });

    if (parts.length === 2 && parts[0] === "signal" && parts[1] === "send" && method === "POST") {
      const body = await request.json().catch(() => null);
      if (!validPeerId(body?.dst) || typeof body?.payload !== "string" || body.payload.length > 32768) {
        return json({ error: "bad_request" }, 400);
      }
      const now = Date.now();
      this.state.storage.sql.exec("DELETE FROM signals WHERE created < ?", now - 5 * 60 * 1000);
      this.state.storage.sql.exec("INSERT INTO signals (dst, payload, created) VALUES (?, ?, ?)", body.dst, body.payload, now);
      return json({ ok: true });
    }

    if (parts.length === 2 && parts[0] === "signal" && parts[1] === "poll" && method === "GET") {
      const peer = url.searchParams.get("id");
      if (!validPeerId(peer)) return json({ error: "bad_id" }, 400);
      const after = Number(url.searchParams.get("after") || 0) || 0;
      const wait = Math.min(Math.max(Number(url.searchParams.get("wait") ?? 15) || 0, 0), 15);
      const deadline = Date.now() + wait * 1000;
      for (;;) {
        const rows = this.state.storage.sql
          .exec("SELECT seq, payload FROM signals WHERE dst = ? AND seq > ? ORDER BY seq LIMIT 50", peer, after)
          .toArray();
        if (rows.length || Date.now() >= deadline) {
          return json({ last: rows.length ? rows[rows.length - 1].seq : after, messages: rows.map((r) => r.payload) });
        }
        await new Promise((resolve) => setTimeout(resolve, 1000));
      }
    }

    if (parts.length === 2 && parts[0] === "room" && parts[1] === "create" && method === "POST") {
      const body = await request.json().catch(() => null);
      if (!validPeerId(body?.peerId)) return json({ error: "bad_request" }, 400);
      for (let i = 0; i < 8; i++) {
        const code = `${pick(ADJ)}-${pick(NOUN)}-${crypto.randomUUID().replace(/-/g, "").slice(0, 4)}`;
        const existing = await this.state.storage.get(`room:${code}`);
        if (existing) continue;
        const now = Date.now();
        // ttlHours 0 (or missing) means permanent.
        const ttl = Math.min(Math.max(Number(body.ttlHours) || 0, 0), 168);
        const expiresAt = ttl ? now + ttl * 3600000 : null;
        const room = { expiresAt, code, peerId: body.peerId, creatorToken: crypto.randomUUID(), createdAt: now, updatedAt: now };
        await this.state.storage.put(`room:${code}`, room);
        return json({ code, creatorToken: room.creatorToken, createdAt: now, expiresAt });
      }
      return json({ error: "could_not_allocate_code" }, 500);
    }

    if (parts.length >= 2 && parts[0] === "room") {
      const code = parts[1];
      const key = `room:${code}`;
      let room = await this.state.storage.get(key);
      if (room?.expiresAt && Date.now() > room.expiresAt) {
        await this.state.storage.delete(key);
        room = undefined;
      }
      if (parts.length === 3 && parts[2] === "register" && method === "POST") {
        const body = await request.json().catch(() => null);
        if (!room) return json({ error: "not_found" }, 404);
        if (!validPeerId(body?.peerId) || typeof body?.creatorToken !== "string") return json({ error: "bad_request" }, 400);
        if (room.creatorToken !== body.creatorToken) return json({ error: "unauthorized" }, 403);
        room.peerId = body.peerId;
        room.updatedAt = Date.now();
        await this.state.storage.put(key, room);
        return json({ ok: true });
      }
      if (parts.length === 2 && method === "GET") {
        if (!room) return json({ error: "not_found" }, 404);
        return json({ peerId: room.peerId, online: Date.now() - room.updatedAt < 45000, createdAt: room.createdAt, expiresAt: room.expiresAt ?? null });
      }
      if (parts.length === 2 && method === "DELETE") {
        if (!room) return json({ ok: true });
        const body = await request.json().catch(() => null);
        if (room.creatorToken !== body?.creatorToken) return json({ error: "unauthorized" }, 403);
        await this.state.storage.delete(key);
        return json({ ok: true });
      }
    }
    return json({ error: "not_found" }, 404);
  }
}

function validPeerId(value) {
  return typeof value === "string" && /^[A-Za-z0-9_-]{4,64}$/.test(value);
}

// The code is limited to letters, digits and hyphens above, so it is safe in HTML.
function invitePage(code) {
  return new Response(`<!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>GhostChat invite</title>
<body style="background:#0C1117;color:#EAF2F7;font-family:sans-serif;text-align:center;padding:48px 20px">
<h2>GhostChat invite</h2><p style="font-size:24px;color:#83E0B7">${code}</p>
<p><a style="color:#83E0B7;font-size:20px" href="ghostchat://join/${code}">Open in GhostChat</a></p>
<p>If the app does not open, copy the code and paste it in the app.</p>`,
    { headers: { "Content-Type": "text/html; charset=utf-8" } });
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") return new Response(null, { headers: cors });
    const invite = new URL(request.url).pathname.match(/^\/invite\/([A-Za-z0-9-]{4,64})$/);
    if (invite) return invitePage(invite[1]);
    const id = env.ROOM_REGISTRY.idFromName("global-room-registry");
    return env.ROOM_REGISTRY.get(id).fetch(request);
  },
};
