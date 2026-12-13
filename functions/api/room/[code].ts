import { Env, json, initDb } from "../../_lib/db";

// GET /api/room/:code -> { peerId, online, createdAt }
export const onRequestGet = async ({ params, env }: { params: { code: string }; env: Env }) => {
  const bad = await initDb(env);
  if (bad) return bad;
  const room: any = await env.DB.prepare("SELECT * FROM rooms WHERE code = ?1").bind(params.code).first();
  if (!room) return json({ error: "not_found" }, 404);
  return json({
    peerId: room.peer_id,
    online: Date.now() - room.updated_at < 45000,
    createdAt: room.created_at,
  });
};

// DELETE /api/room/:code { creatorToken }
export const onRequestDelete = async ({ params, request, env }: { params: { code: string }; request: Request; env: Env }) => {
  const bad = await initDb(env);
  if (bad) return bad;
  const body: any = await request.json().catch(() => ({}));
  const room: any = await env.DB.prepare("SELECT creator_token FROM rooms WHERE code = ?1").bind(params.code).first();
  if (!room) return json({ ok: true });
  if (room.creator_token !== body?.creatorToken) return json({ error: "unauthorized" }, 403);
  await env.DB.prepare("DELETE FROM rooms WHERE code = ?1").bind(params.code).run();
  return json({ ok: true });
};
