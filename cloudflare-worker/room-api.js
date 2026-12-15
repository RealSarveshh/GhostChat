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
  constructor(state) { this.state = state; }
  async fetch(request) {
    const url = new URL(request.url);
    const method = request.method.toUpperCase();
    if (method === "OPTIONS") return new Response(null, { headers: cors });
    const parts = url.pathname.split("/").filter(Boolean);

    if (parts.length === 2 && parts[0] === "room" && parts[1] === "create" && method === "POST") {
      const body = await request.json().catch(() => null);
      if (!validPeerId(body?.peerId)) return json({ error: "bad_request" }, 400);
      for (let i = 0; i < 8; i++) {
        const code = `${pick(ADJ)}-${pick(NOUN)}-${crypto.randomUUID().replace(/-/g, "").slice(0, 4)}`;
        const existing = await this.state.storage.get(`room:${code}`);
        if (existing) continue;
        const now = Date.now();
        const room = { code, peerId: body.peerId, creatorToken: crypto.randomUUID(), createdAt: now, updatedAt: now };
        await this.state.storage.put(`room:${code}`, room);
        return json({ code, creatorToken: room.creatorToken, createdAt: now });
      }
      return json({ error: "could_not_allocate_code" }, 500);
    }

    if (parts.length >= 2 && parts[0] === "room") {
      const code = parts[1];
      const key = `room:${code}`;
      const room = await this.state.storage.get(key);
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
        return json({ peerId: room.peerId, online: Date.now() - room.updatedAt < 45000, createdAt: room.createdAt });
      }
      if (parts.length === 2 && method === "DELETE") {
        if (!room) return json({ ok: true });
        const body = await request.json().catch(() => ({}));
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

export default {
  async fetch(request, env) {
    const id = env.ROOM_REGISTRY.idFromName("global-room-registry");
    return env.ROOM_REGISTRY.get(id).fetch(request);
  },
};
